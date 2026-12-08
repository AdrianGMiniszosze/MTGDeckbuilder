# AGENT_QUICKSTART

Guia minima para empezar en `MTGDeckbuilder`. La fuente canonica es `AGENTS.md`.

## 1) Lee primero

1. `AGENTS.md`
2. `src/main/resources/api/openapi.yml`
3. `src/main/resources/db/migration/` (Flyway; no hay scripts de bootstrap)
4. `src/main/java/com/deckbuilder/mtgdeckbuilder/application/`
5. `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/`

## 2) Mapa mental

- `contract/`: endpoints REST y mapeo de DTOs.
- `application/`: casos de uso y reglas de negocio.
- `infrastructure/`: entidades JPA, repositorios y mappers.
- `model/`: dominio.

Mantener la logica de negocio en `application`/`model`, nunca en controllers.

## 3) Comandos

```powershell
# Codegen antes de compilar si usas clases *Api/*DTO
.\mvnw.cmd generate-sources
.\mvnw.cmd compile

# Tests unitarios (sin Docker)
.\mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false
```

En macOS/Linux, `./mvnw`. Los tests `*IntegrationTest` usan Testcontainers y
necesitan Docker; ver `AGENTS.md` para los filtros y el flag `-Dapi.version`.

## 4) Reglas criticas

- El contrato vive en `src/main/resources/api/openapi.yml`; los controllers implementan
  las interfaces generadas y deben sobrescribir cada operacion (`ContractConformanceTest`).
- Flyway es la unica fuente de esquema. Las migraciones aplicadas son inmutables.
- `/cards` y `/sets` son de solo lectura; los carga el importador (`docs/DATA_IMPORT.md`).
- La politica de mazos esta en Java (`DeckValidationService`); no hay trigger
  `check_card_quantity` en la base de datos.
- Paginacion: `/sets` usa `pageSize`/`pageNumber`; el resto `pagesize`/`pagenumber`.
- No editar `target/` ni el codigo generado.

## 5) Antes de cerrar

- [ ] Contrato e implementacion alineados.
- [ ] Tests relevantes pasan.
- [ ] Sin cambios manuales en codigo generado.
- [ ] Reglas de legalidad/cantidad cubiertas en `DeckValidationService` y sus tests.
