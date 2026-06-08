# Guia dos testes do `product-service`

Este documento resume **quais** testes existem no projeto, **onde** cada um
está e **como** é feito. Para o racional conceitual aprofundado (a teoria da
pirâmide), veja [`EXPLICACAO.md`](EXPLICACAO.md).

---

## Visão geral — tabela das 5 camadas

| # | Tipo de teste | Arquivo (onde está) | Ferramenta | Como é feito | Roda em | Quando roda |
|---|---|---|---|---|---|---|
| 1 | **Unitário** (base) | `src/test/java/com/example/products/ProductServiceTest.java` | JUnit 5 + Mockito | Testa `ProductService` com o `ProductRepository` **mockado** (`@Mock`/`@InjectMocks`). Sem Spring, sem banco. Cobre criação válida, busca existente e o caminho de exceção (`ProductNotFoundException`). | **Surefire** (`*Test`), fase `test` | Todo build (`mvn test`) |
| 2 | **Integração** (meio) | `src/test/java/com/example/products/ProductControllerIT.java` | `@SpringBootTest` + Testcontainers + PostgreSQL | Sobe o contexto Spring **completo** contra um **PostgreSQL real** (container efêmero). Datasource injetado via `@DynamicPropertySource`. Faz `POST` + `GET` provando persistência de verdade; valida 404 e 400. | **Failsafe** (`*IT`), fase `verify` | `mvn verify` (precisa de Docker) |
| 3 | **Contrato** (meio/topo) | Contrato: `src/test/resources/contracts/products_shouldReturnProduct.yml`<br>Base: `src/test/java/com/example/products/contract/ContractVerifierBase.java` | Spring Cloud Contract | O contrato **YAML** declara que `GET /products/1` → `200` + corpo. O plugin **gera** um teste JUnit que estende a base (`RestAssuredMockMvc` com controller real + service mockado) e empacota um **stub** publicável para consumidores. | **Surefire** (teste gerado `*Test`), fase `test` | Todo build (`mvn test`) |
| 4 | **E2E / smoke** (topo) | `src/test/java/com/example/products/ProductApiE2ETest.java` | REST Assured | Chamada **HTTP real** (`GET /products`) contra um serviço **já no ar**, em URL configurável (`-DbaseUrl`). Espera `200` e resposta rápida. Marcado `@Tag("e2e")`. | **Surefire**, mas **excluído** por padrão (`excludedGroups=e2e`) | Só pós-deploy: `mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=...` |
| 5 | **Performance / carga** (topo) | `k6/load-test.js` | k6 (JavaScript) | Gera carga com perfil `stages` (ramp-up 20 VUs / patamar 1m / ramp-down). Exercita `GET /products` e `/products/{id}`. `thresholds` (p95<500ms, erros<1%) funcionam como **portão**: violou → job falha. | **Fora do Maven** (imagem `grafana/k6`) | Só `schedule`/`manual` |

> **Leitura de baixo para cima = a pirâmide.** Muitos testes rápidos e baratos
> embaixo (1, 2, 3 rodam em todo build); poucos e caros em cima (4 e 5 só em
> momentos específicos).

---

## Mapeamento no pipeline (`.gitlab-ci.yml`)

| Camada | Estágio GitLab | Job | Comando-chave |
|---|---|---|---|
| Unitário + Contrato | `test` | `unit-test` | `mvn test` |
| Integração | `integration-test` | `integration-test` | `mvn verify -Dsurefire.skip=true` (+ `docker:dind`) |
| E2E / smoke | `deploy` | `deploy` | `mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=$APP_URL` |
| Performance | `performance` | `performance` | `k6 run -e BASE_URL=$APP_URL ... k6/load-test.js` |

A separação **Surefire (`*Test`) × Failsafe (`*IT`)** é o que permite rodar cada
grupo no estágio certo sem repetir trabalho (`-Dsurefire.skip=true` na
integração evita re-rodar os unitários).

---

## Detalhe: como funcionam os testes E2E

Diferente de todos os outros, o teste E2E **não sobe nada**. Ele assume que o
serviço já está **rodando de verdade** em algum lugar (localhost, staging, um
container recém-implantado) e só faz uma chamada HTTP real para confirmar que
está vivo e respondendo.

É um **smoke test**: a metáfora vem da eletrônica — você liga o aparelho e vê se
sai fumaça. Não testa regra de negócio (isso já foi coberto barato lá embaixo na
pirâmide), só responde "o deploy subiu e a API responde?".

### O código, comentado

```java
@Tag("e2e")                                    // (1) marca para isolar
class ProductApiE2ETest {

    private static String baseUrl() {
        return System.getProperty("baseUrl", "http://localhost:8080");  // (2) URL configurável
    }

    @Test
    void serviceIsUp_listProductsReturns200() {
        RestAssured.baseURI = baseUrl();

        given()
            .when()
            .get("/products")                  // (3) chamada HTTP REAL
            .then()
            .statusCode(200)                   // (4) espera 200
            .time(lessThan(2000L));            // (5) e que responda em <2s
    }
}
```

1. **`@Tag("e2e")`** — é o que faz ele ficar **fora** do build normal. No
   `pom.xml` está definido `excludedGroups=e2e`, então `mvn test` e
   `mvn verify` **ignoram** essa classe. Faz sentido: num build comum não há um
   serviço no ar para apontar.
2. **`-DbaseUrl`** — a URL não é fixa. Por padrão é `localhost:8080`, mas você a
   sobrescreve para apontar para onde o serviço realmente está.
3. **`.get("/products")`** — aqui o REST Assured abre uma **conexão HTTP real**.
   Sem serviço no ar, dá `ConnectException: Connection refused` — prova de que
   ele de fato tenta conectar (não é mock).
4. **e 5.** As asserções: status `200` e tempo de resposta razoável.

### Como rodar isoladamente

```bash
mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=https://staging.exemplo.com
```

- `-Dgroups=e2e` → "rode só os testes com a tag e2e"
- `-DexcludedGroups=` → "desliga a exclusão padrão" (senão *exclude vence
  include* e nada roda)
- `-DbaseUrl=...` → para onde apontar

### No pipeline

O E2E roda **dentro do job `deploy`**, na ordem certa — primeiro implanta o
serviço, depois faz o smoke no que acabou de subir:

```yaml
deploy:
  stage: deploy
  script:
    - echo "Deploy do product-service..."                              # 1. sobe o serviço
    - mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=$APP_URL        # 2. smoke nele
  rules:
    - if: '$CI_COMMIT_BRANCH == "main"'                                 # só na main
```

Se o smoke falhar, você sabe que o deploy quebrou algo — antes dos usuários
descobrirem. E roda só na `main` porque não faz sentido fazer smoke de um deploy
a cada push de branch de feature.

### A diferença mental dos outros testes

| | Sobe o serviço? | Usa banco? | Quando roda |
|---|---|---|---|
| Unitário (`*Test`) | não | não (mock) | todo build |
| Integração (`*IT`) | sobe contexto Spring | sim (Testcontainers) | todo build |
| **E2E (`@Tag e2e`)** | **não — serviço já está no ar** | usa o banco real do ambiente | **só pós-deploy** |

O ponto-chave: o E2E é o único que testa **o sistema como o usuário o vê** —
pela porta da frente (HTTP), contra uma instância real. Por isso é poderoso, mas
também caro e frágil (depende de rede, ambiente, deploy), e é por isso que há
**poucos** deles no topo da pirâmide.

> O k6 (`k6/load-test.js`) é um "primo" do E2E — também bate num serviço rodando
> via HTTP — mas o foco dele é *carga/performance* (muitos usuários virtuais ao
> mesmo tempo, com `thresholds`), não *correção funcional*.
