# MTGDeckbuilder - Contexto tecnico para agentes

> **Historico.** Este documento se sustituyo el 2026-12-08. La fuente canonica es
> `AGENTS.md`; para decisiones y alcance, `docs/DECISION_LOG.md`; importacion,
> `docs/DATA_IMPORT.md`; reglas de mazo, `docs/DECK_VALIDATION_MODEL.md`; release,
> `docs/PRODUCTION_READINESS.md`. Lo que sigue es solo una orientacion minima.

## Capas

`contract` (controllers y mappers DTO) -> `application` (servicios y reglas de negocio)
-> `infrastructure` (entidades JPA, repositorios y mappers de entidad) -> `model` (dominio).

## Reglas que no cambian

- Flyway es la unica fuente de esquema (`src/main/resources/db/migration/`).
- `/cards` y `/sets` son de solo lectura; los datos los carga el importador.
- La politica de mazos vive en Java (`DeckValidationService`, `CompanionRules`,
  `CommanderRules`); la base de datos solo impone forma. No existe el trigger
  `check_card_quantity`.
- La paginacion es deliberadamente distinta: `/sets` usa `pageSize`/`pageNumber`;
  el resto usa `pagesize`/`pagenumber`.
- No se edita `target/` ni el codigo generado desde `openapi.yml`.

## Comandos (raiz del repo)

```powershell
.\mvnw.cmd generate-sources
.\mvnw.cmd compile
.\mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false
```

En macOS/Linux, `./mvnw`. Los tests con Testcontainers necesitan Docker y el filtro
`*IntegrationTest`; ver `AGENTS.md` para los comandos exactos.
