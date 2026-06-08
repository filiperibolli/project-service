# product-service

Microsserviço Java (Spring Boot) de exemplo para demonstrar a **pirâmide de
testes** e seu mapeamento em uma esteira **GitLab CI/CD**.

CRUD mínimo de produtos (`id`, `name`, `price`) com cinco camadas de teste:
unitário, integração, contrato, E2E/smoke e performance (k6).

> **Documentação:**
> - [`docs/TESTES.md`](docs/TESTES.md) — guia prático: tabela de onde está cada teste e como funciona.
> - [`docs/EXPLICACAO.md`](docs/EXPLICACAO.md) — material didático: o *porquê* de cada camada da pirâmide.

## Pré-requisitos

- **Java 21**
- **Maven** (ou o wrapper `mvn` do sistema; o projeto usa Spring Boot 3.3.x)
- **Docker** em execução — necessário **apenas** para os testes de integração
  (Testcontainers sobe um PostgreSQL real)
- **k6** — necessário apenas para os testes de performance (ou use a imagem
  `grafana/k6` como no pipeline)

## Endpoints

| Método | Rota             | Descrição        | Resposta            |
|--------|------------------|------------------|---------------------|
| POST   | `/products`      | Cria um produto  | 201 + produto       |
| GET    | `/products/{id}` | Busca por id     | 200 + produto / 404 |
| GET    | `/products`      | Lista todos      | 200 + lista         |

## Rodar a aplicação

A aplicação espera um PostgreSQL. Para subir um rapidamente:

```bash
docker run --rm -e POSTGRES_DB=products -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres -p 5432:5432 postgres:16-alpine

mvn spring-boot:run
# serviço em http://localhost:8080
```

## Rodar os testes (por camada)

> Para a tabela completa (tipo, arquivo, ferramenta e como cada teste é feito),
> veja [`docs/TESTES.md`](docs/TESTES.md).

```bash
# 1) Unitários + contrato (rápido, sem banco)
mvn test

# 2) Integração (Testcontainers — PRECISA de Docker)
mvn verify -Dsurefire.skip=true

# 3) Tudo (unitários + contrato + integração)
mvn verify

# 4) Smoke E2E contra um serviço já rodando
mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=http://localhost:8080

# 5) Performance / carga com k6 (serviço precisa estar de pé)
k6 run -e BASE_URL=http://localhost:8080 k6/load-test.js
```

> **Nota:** o teste E2E é marcado com `@Tag("e2e")` e fica **fora** do build
> padrão (`mvn test`/`mvn verify`). Por isso o `-DexcludedGroups=` é necessário
> para "desligar" a exclusão default e o `-Dgroups=e2e` para selecioná-lo.

## Artefatos gerados

- Cobertura JaCoCo: `target/site/jacoco/index.html`
- Relatórios JUnit: `target/surefire-reports/` e `target/failsafe-reports/`
- Stub de contrato publicável: `target/product-service-1.0.0-stubs.jar`

## Pipeline

O [`.gitlab-ci.yml`](.gitlab-ci.yml) executa a pirâmide nos estágios
`build → test → integration-test → security → deploy → performance`. Detalhes e
racional em [`docs/EXPLICACAO.md`](docs/EXPLICACAO.md).
