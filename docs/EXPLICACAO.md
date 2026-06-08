# A pirâmide de testes, na prática

Este documento é material de estudo. Ele usa o `product-service` como exemplo
concreto para explicar **o que** é a pirâmide de testes, **por que** ela tem
essa forma, e **como** cada camada se conecta a um estágio da esteira de
CI/CD no GitLab.

---

## 1. O que é a pirâmide de testes

A "pirâmide de testes" é uma forma de pensar sobre **quanto** de cada tipo de
teste você deveria ter. A ideia, popularizada por Mike Cohn, é simples: testes
mais próximos do código (unitários) são **baratos, rápidos e estáveis**, então
você deveria ter **muitos**. Testes mais próximos do sistema completo (E2E)
são **caros, lentos e frágeis**, então você deveria ter **poucos**.

```
            ▲  poucos, lentos, caros, frágeis
           ╱ ╲      E2E / smoke   (REST Assured) + performance (k6)
          ╱   ╲
         ╱     ╲    Contrato      (Spring Cloud Contract)
        ╱       ╲
       ╱         ╲  Integração    (@SpringBootTest + Testcontainers)
      ╱           ╲
     ╱─────────────╲ Unitários    (JUnit 5 + Mockito)
            ▼  muitos, rápidos, baratos, estáveis
```

### Por que a proporção importa

Imagine inverter a pirâmide: poucos unitários e muitos E2E (o chamado
"cone de sorvete", um anti-padrão). O que acontece?

- **Lentidão.** Cada teste E2E sobe o sistema inteiro. Uma suíte dominada por
  E2E leva minutos ou horas, quebrando o ciclo rápido de feedback que torna
  testes úteis durante o desenvolvimento.
- **Fragilidade.** Testes E2E dependem de rede, banco, ordem de execução,
  estado externo. Eles "piscam" (*flaky*): falham sem que nada esteja errado no
  código. Isso corrói a confiança na suíte — quando tudo falha às vezes,
  ninguém olha mais para as falhas.
- **Diagnóstico ruim.** Quando um teste unitário falha, ele aponta para uma
  função. Quando um E2E falha, o defeito pode estar em qualquer uma das dezenas
  de camadas que ele atravessa. Você ganha um "algo quebrou", não um "isto
  quebrou".

A pirâmide resolve isso colocando o **volume** de verificação onde ela é barata
e precisa, e usando as camadas superiores apenas para o que **só** elas
conseguem cobrir: a integração real entre as peças.

Um princípio operacional decorre disso: **fail fast**. Rode primeiro o que é
rápido e barato. Se um unitário quebra, nem faz sentido gastar minutos subindo
um PostgreSQL para os testes de integração. A esteira reflete exatamente essa
ordem.

---

## 2. As camadas deste projeto

### 2.1 Base — testes unitários (`ProductServiceTest`)

- **Ferramenta:** JUnit 5 + Mockito.
- **O que testa:** a lógica de negócio de `ProductService` isoladamente. O
  `ProductRepository` é **mockado** — não há banco, não há contexto Spring.
- **Por que é a base:** roda em milissegundos. No exemplo, cobrimos a criação
  válida, a busca de um produto existente e o **caminho de exceção**
  (`ProductNotFoundException` quando o id não existe). Esse último é o tipo de
  caso que é trivial cobrir com um mock (`when(repository.findById(99L))
  .thenReturn(Optional.empty())`) e caríssimo cobrir num E2E.
- **Estágio na esteira:** `test` (plugin **Surefire**, convenção `*Test`).

Por que mockar? Porque o objetivo aqui é verificar **a sua lógica**, não a do
banco nem a do framework. Isolando a unidade, uma falha aponta inequivocamente
para `ProductService`.

### 2.2 Meio — testes de integração (`ProductControllerIT`)

- **Ferramenta:** `@SpringBootTest` + `@Testcontainers` + PostgreSQL real.
- **O que testa:** o fluxo completo **controller → service → repository →
  banco**. No exemplo, fazemos um `POST /products` e em seguida um
  `GET /products/{id}`, provando que o dado foi **realmente persistido** e
  recuperado de um PostgreSQL de verdade. Também validamos o 404 e o 400.
- **Por que existe:** mocks mentem. Um repositório mockado nunca revela um erro
  de mapeamento JPA, um tipo de coluna incompatível ou uma query inválida.
  Subir um banco real (mas efêmero) pega essa classe de defeito.
- **Testcontainers:** sobe um container PostgreSQL descartável e injeta as
  credenciais no Spring via `@DynamicPropertySource` — o datasource é
  configurado **em tempo de execução** a partir do container, então não há
  banco fixo nem configuração de máquina para manter.
- **Estágio na esteira:** `integration-test` (plugin **Failsafe**, convenção
  `*IT`).

> Como há **menos** dessas verificações que de unitários, e cada uma é mais
> lenta (sobe Spring + Docker), elas ficam acima na pirâmide.

### 2.3 Meio/topo — testes de contrato (`contracts/*.yml` + `ContractVerifierBase`)

- **Ferramenta:** Spring Cloud Contract (lado **produtor**), contratos em
  **YAML**.
- **O que testa:** que a **forma** da resposta da API (status, headers, corpo)
  corresponde ao que foi acordado com os consumidores. O contrato
  `products_shouldReturnProduct.yml` declara que `GET /products/1` retorna
  `200` com um corpo `{id, name, price}`.
- **Como funciona aqui:** o `spring-cloud-contract-maven-plugin` lê o YAML e
  **gera** um teste JUnit 5 (`ContractVerifierTest`, que roda no Surefire) que
  estende a `ContractVerifierBase`. A base configura `RestAssuredMockMvc` com o
  controller real e o service **mockado** devolvendo o produto esperado. Se a
  API parar de cumprir o contrato, o teste gerado falha.
- **O stub publicável:** além do teste, o plugin empacota um **stub**
  (`product-service-1.0.0-stubs.jar`) com os *mappings* WireMock. Os
  **consumidores** baixam esse stub e testam contra ele, sem precisar subir o
  produtor de verdade.

#### Por que contrato é tão importante em microsserviços

Num monólito, produtor e consumidor são compilados juntos: se você muda a
assinatura de um método, o compilador acusa o chamador. Em microsserviços, o
produtor (`product-service`) e o consumidor (outro serviço) são **deploys
independentes** que se comunicam por HTTP. Não há compilador entre eles. Se o
produtor renomear `price` para `value`, nada quebra **no build** — quebra
**em produção**, no consumidor, depois do deploy.

O teste de contrato fecha essa lacuna: ele torna o acordo entre serviços
**executável e versionado**. O produtor não consegue mais quebrar o contrato
sem que sua própria suíte falhe, e o consumidor valida sua integração contra o
stub publicado, sem acoplamento de ambiente. É a forma de obter a segurança de
integração de um monólito sem abrir mão da independência dos microsserviços.

### 2.4 Topo — testes E2E / smoke (`ProductApiE2ETest`)

- **Ferramenta:** REST Assured contra uma URL configurável (`-DbaseUrl=...`).
- **O que testa:** que o serviço **implantado** está de pé e respondendo. O
  smoke do exemplo faz `GET /products` e espera `200`. É deliberadamente raso:
  o objetivo é detectar "o deploy subiu e responde?", não revalidar regra de
  negócio (isso já foi coberto embaixo, de forma barata).
- **Isolamento por tag:** marcado com `@Tag("e2e")`. O build padrão **exclui**
  essa tag (`excludedGroups=e2e` no `pom.xml`), então `mvn test` e `mvn verify`
  **não** o executam — afinal, ele precisa de um serviço de verdade no ar.
  Para rodá-lo, "desligamos" a exclusão e o selecionamos:
  `mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=...`.
- **Estágio na esteira:** roda no `deploy`, **após** o serviço subir, e só na
  branch `main`.

### 2.5 Topo (não-funcional) — performance / carga com k6 (`k6/load-test.js`)

- **Ferramenta:** k6 (script em JavaScript), executado **fora do Maven**.
- **O que testa:** não a *correção*, mas o *comportamento sob carga*. O script
  define um perfil com `stages` — **ramp-up** (sobe a 20 usuários virtuais em
  30s), **patamar** estável (mantém 20 VUs por 1m) e **ramp-down** (desce a 0
  em 10s) — exercitando `GET /products` e `GET /products/{id}`.
- **`thresholds` como portão de qualidade:** este é o conceito central. Os
  limites
  ```js
  http_req_duration: ['p(95)<500'],  // 95% das requisições < 500ms
  http_req_failed:   ['rate<0.01'],  // < 1% de erros
  ```
  não são apenas medições: se forem violados, o k6 **encerra com código de
  saída diferente de zero** e o **job falha**. Ou seja, "ficou lento demais" ou
  "começou a dar erro sob carga" passa a ser uma falha de pipeline, exatamente
  como um teste que quebrou. Performance vira um critério objetivo, não uma
  impressão.
- **Por que fora do Maven e por que raramente:** o k6 testa o serviço
  **rodando**, então só faz sentido **após o deploy**. E é caro (gera carga real
  por minutos), então **nunca** roda a cada push — apenas em pipelines
  **agendados** ou por disparo **manual**.

---

## 3. Como o `.gitlab-ci.yml` mapeia a pirâmide

Cada camada da pirâmide vira um estágio da esteira, na ordem do mais barato ao
mais caro (**fail fast**):

| Estágio            | Job                | Camada da pirâmide        | Comando-chave                          |
|--------------------|--------------------|---------------------------|----------------------------------------|
| `build`            | `build`            | —                         | `mvn compile`                          |
| `test`             | `unit-test`        | unitários + contrato      | `mvn test`                             |
| `integration-test` | `integration-test` | integração                | `mvn verify -Dsurefire.skip=true`      |
| `security`         | (templates GitLab) | SAST + Dependency Scan    | `include:` templates                   |
| `deploy`           | `deploy`           | E2E / smoke               | `mvn test -Dgroups=e2e -DbaseUrl=…`    |
| `performance`      | `performance`      | carga (k6)                | `k6 run … k6/load-test.js`             |

### Os portões de qualidade

- **Cobertura (JaCoCo).** O job `unit-test` gera o relatório JaCoCo e imprime a
  cobertura total no log; o GitLab a captura via `coverage:` (regex sobre a
  saída) e a exibe na merge request. É um portão de visibilidade sobre o quanto
  do código os testes exercitam.
- **Relatórios JUnit.** Tanto `unit-test` (`surefire-reports`) quanto
  `integration-test` (`failsafe-reports`) publicam `reports: junit:`. O GitLab
  então mostra, na própria MR, quais testes passaram ou falharam — sem precisar
  ler o log bruto.
- **Relatório de performance.** O job `performance` exporta o resumo do k6
  (`--summary-export`) e o publica como `reports: load_performance`.
- **Segurança.** Os templates `SAST` e `Dependency-Scanning` do GitLab entram
  via `include:` e rodam no estágio `security`, entre a integração e o deploy.

### Fail fast na prática

Os estágios rodam em sequência. Se `build` quebra, nada mais executa. Se um
unitário quebra no `test`, a esteira para **antes** de gastar tempo subindo
Docker para a integração. O feedback mais barato vem primeiro; o mais caro,
só quando os baratos já passaram.

### Regras (`rules:`) — o que NÃO roda em todo push

- **E2E** (`deploy`) só roda na branch `main`: não faz sentido fazer smoke de um
  serviço a cada push de feature branch.
- **Performance** (`performance`) só roda em pipeline **agendado**
  (`$CI_PIPELINE_SOURCE == "schedule"`) ou por disparo **manual**. É a aplicação
  direta do princípio "testes do topo são caros: use-os com parcimônia".

---

## 4. Detalhes de mecânica importantes

### Surefire (`*Test`) vs Failsafe (`*IT`)

O Maven separa testes por **convenção de nome de classe**, e cada plugin atua
numa fase diferente do ciclo de vida:

- **Surefire** roda na fase `test` e, por convenção, pega classes `*Test`. São
  os **unitários** (e os de contrato gerados). Devem ser rápidos e sempre
  verdes — se um falha, o build para antes mesmo de empacotar.
- **Failsafe** roda nas fases `integration-test`/`verify` e pega classes `*IT`.
  São os **testes de integração**. O nome "fail-safe" vem de seu desenho:
  ele separa a *execução* (`integration-test`) da *verificação*
  (`verify`), permitindo que um passo de *teardown* limpe recursos (como
  containers) **mesmo se um teste falhar**, antes de o build ser marcado como
  vermelho.

Essa separação é o que permite o comando
`mvn verify -Dsurefire.skip=true`: pular os unitários (já rodaram no estágio
anterior) e executar **apenas** a integração — sem **re-rodar** o que já passou.
Re-rodar unitários no estágio de integração seria desperdício de tempo de
esteira (uma das armadilhas a evitar).

### Por que o `docker:dind` é necessário

Testcontainers funciona **falando com um daemon Docker** para subir o
PostgreSQL. No runner do GitLab, o job roda dentro de um container — que, por
padrão, **não tem** um daemon Docker acessível. O serviço `docker:dind`
(*Docker-in-Docker*) provê esse daemon, e as variáveis `DOCKER_HOST`,
`DOCKER_TLS_CERTDIR: ""` e `TESTCONTAINERS_RYUK_DISABLED: "true"` conectam o
Testcontainers a ele. **Sem `docker:dind`, os testes de integração não têm onde
subir o container e falham** — não por defeito no código, mas por falta de
ambiente. É por isso que o `docker:dind` aparece **só** no estágio de
integração, onde é realmente necessário.

### `price` é `BigDecimal`, nunca `double`

Valores monetários em ponto flutuante binário (`double`/`float`) sofrem erros de
arredondamento (o clássico `0.1 + 0.2 != 0.3`). Por isso `Product.price` é um
`BigDecimal` de ponta a ponta — entidade, validação (`@DecimalMin`), JSON e
testes. É uma boa prática que o exemplo faz questão de não violar.

---

## 5. Resumo em uma frase

Muitos testes baratos embaixo (unitários), poucos testes caros em cima (E2E e
performance), cada camada cobrindo o que só ela consegue, e uma esteira que
roda do mais rápido ao mais lento, falhando cedo e usando portões de qualidade
(cobertura, JUnit, thresholds, segurança) para transformar "parece bom" em
"passou ou não passou".
