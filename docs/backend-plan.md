# Backend plan - deck library and editor foundations

- **Fecha:** 2026-12-08
- **Estado:** implementado (duplicado, carpetas y portada/orden; tests y JaCoCo verdes)
- **Alcance:** backend de Fase 16. Sin frontend, sin cambios de UI.
- **Relacionado:** `docs/IMPLEMENTATION_PLAN.md` (Fase 16), `docs/DECISION_LOG.md`,
  `docs/api-contract.md`, `docs/DECK_VALIDATION_MODEL.md`, `AGENTS.md`.

## Goal

Dar al frontend el contrato de datos que necesita "Mis mazos" y el editor:
duplicar mazo, carpetas privadas de dos niveles, portada derivada y orden de
cartas por fecha de alta, sin romper el contrato actual.

## Architecture

Tres slices independientes y verificables:

1. **Duplicado** - endpoint aditivo sobre el modelo actual, sin migracion.
2. **Carpetas** - tabla `deck_folders` + `decks.folder_id`, recurso `/folders`
   y movimiento `PUT /decks/{id}/folder`.
3. **Portada/orden** - `decks.cover_card_id`, `cards.art_crop_url` y
   `card_deck.added_at`; la portada se resuelve y se guarda en cada mutacion.

La logica de negocio vive en `application`; la forma en PostgreSQL. Las
migraciones son `V14` (carpetas) y `V15` (portada/orden).

## Tech Stack

Java 21, Spring Boot 3.5.6, Spring Data JPA, PostgreSQL + pgvector, Flyway,
OpenAPI generator, MapStruct, JUnit 5, Mockito, Testcontainers.

## Global Constraints

- No cambiar el contrato existente: solo campos y operaciones aditivas.
- No tocar frontend.
- `openapi.yml` es la fuente de verdad; regenerar antes de compilar.
- Migraciones inmutables; una migracion nueva por slice.
- JaCoCo: 99 % lineas y >= 97 % ramas (D-067, 2026-12-08; antes 100/97,2). No bajar el suelo.
- `ContractConformanceTest` y `SchemaValidationIntegrationTest` verdes.
- Documentar la decision de comandante/cantidad solo si cambia (D-063 ya cubre
  el borrado; estos slices no cambian esa semantica).
- Carpetas y coleccion son privadas: el `user_id` sale del token, nunca de un
  parametro.

## Review Focus

- Duplicar un mazo privado ajeno debe dar 404, no filtrar su existencia.
- Duplicar un mazo publicado debe crear un borrador privado del llamante.
- Una carpeta hija no puede tener hijos (maximo dos niveles) y debe pertenecer
  al mismo usuario que el mazo.
- Borrar una carpeta con mazos o subcarpetas no puede perder datos.
- La portada con solo tierras debe caer a la primera carta, no quedar vacia.
- `PUT /decks/{id}` no debe resetear `added_at` de filas que ya existian.
- El listado de resumenes no debe introducir N+1 al resolver la portada.

## Task 1: Duplicar mazo

**Files:**
- Modify: `src/main/resources/api/openapi.yml` (path `/decks/{id}/duplicate`,
  operationId `duplicateDeck`, request `DeckCopyRequest`, 201 `Deck`, 404).
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/exception/Folder...` no.
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/DeckService.java`
  (`Deck duplicate(Long sourceDeckId, String deckName, Long ownerUserId)`).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/implement/DeckServiceImpl.java`.
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/DeckController.java`
  (`duplicateDeck(Integer id, DeckCopyRequestDTO request)`).
- Test: `src/test/java/com/deckbuilder/mtgdeckbuilder/application/DeckServiceImplTest.java`,
  `src/test/java/com/deckbuilder/mtgdeckbuilder/contract/DeckControllerTest.java`,
  `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/DeckValidationIntegrationTest.java`.

**Interfaces:**
- Consumes: `DeckService.findById`, `DeckService.create`, `DeckAccessPolicy.requireRead`,
  `CurrentActorProvider.currentActorOrNull`.
- Produces: `Deck duplicate(Long sourceDeckId, String deckName, Long ownerUserId)`.
  `DeckCopyRequest { deck_name?: string (1..100) }`.
  `POST /decks/{id}/duplicate` -> 201 `Deck`, 404 `DECK_NOT_FOUND`.

**Behavior:**
- Source read access required; hidden foreign deck -> 404.
- New deck: owner = caller, `parent_deck_id` = source, `is_private` = true,
  `status` = draft, `published_at` = null, `share_url` = null.
- Copy `format`, `description`, `tournament`, cards (card_id, quantity, section)
  and commander ids.
- Name: request value if present; else `"Copy of " + source.name`, truncated to
  100 characters.
- If the source has no cards, the duplicate has no cards.

- [ ] **Step 1:** Add the failing service test for copy of cards/commanders and
  default name.
- [ ] **Step 2:** Run `.\mvnw.cmd test -Dtest=DeckServiceImplTest -DfailIfNoTests=false`
  and confirm the new test fails to compile or fails.
- [ ] **Step 3:** Implement `duplicate` by building a `Deck` and delegating to
  `create`.
- [ ] **Step 4:** Add OpenAPI path/DTO, run `.\mvnw.cmd generate-sources`,
  implement the controller override, and add controller/HTTP tests (201, 404,
  private source owned by the caller).
- [ ] **Step 5:** Run `DeckServiceImplTest`, `DeckControllerTest`,
  `ContractConformanceTest`, `DeckValidationIntegrationTest`.
- [ ] **Step 6:** Commit (`feat(decks): duplicate a deck`).

## Task 2: Carpetas - schema and repository

**Files:**
- Create: `src/main/resources/db/migration/V14__deck_folders.sql`.
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/DeckFolderEntity.java`.
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/DeckFolderRepository.java`.
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/DeckEntity.java`
  (`folderId` column).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/model/Deck.java` (`folderId`).
- Test: `src/test/java/com/deckbuilder/mtgdeckbuilder/integration/SchemaValidationIntegrationTest.java`
  is the drift gate; add repository coverage in a new integration test.

**Schema:**
```sql
CREATE TABLE deck_folders (
    id         BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    user_id    BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    parent_id  BIGINT REFERENCES deck_folders(id) ON DELETE CASCADE,
    name       TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE NULLS NOT DISTINCT (user_id, parent_id, name)
);
ALTER TABLE decks ADD COLUMN folder_id BIGINT REFERENCES deck_folders(id) ON DELETE SET NULL;
CREATE INDEX idx_deck_folders_user_parent ON deck_folders(user_id, parent_id);
CREATE INDEX idx_decks_folder ON decks(folder_id);
```

- [ ] **Step 1:** Add the migration and entity/repository; run
  `SchemaValidationIntegrationTest` and the Flyway smoke test.
- [ ] **Step 2:** Assert `decks.folder_id` is nullable and cascades to `SET NULL`
  when a folder is deleted (repository integration test).

## Task 3: Carpetas - service, controller, contract

**Files:**
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/DeckFolderService.java`.
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/implement/DeckFolderServiceImpl.java`.
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/DeckFolderController.java`.
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/mapper/DeckFolderMapper.java`.
- Create: `src/main/java/com/deckbuilder/mtgdeckbuilder/model/DeckFolder.java`.
- Create exceptions/handlers: `FolderNotFoundException`, `InvalidFolderDataException`,
  `FolderNameConflictException`, `FolderNotEmptyException`.
- Modify: `src/main/resources/api/openapi.yml` (Folder schemas and paths).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/implement/DeckServiceImpl.java`
  (`moveToFolder`).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/DeckController.java`
  (`moveDeckToFolder`).
- Tests: unit (`DeckFolderServiceImplTest`, `DeckFolderControllerTest`,
  `DeckServiceImplTest`), integration (`FolderIntegrationTest`), contract.

**Interfaces:**
- `GET /folders` -> `Folder[]` (caller's folders, flat, name asc).
- `POST /folders` body `{ name, parent_id? }` -> 201 `Folder`.
- `PUT /folders/{id}` body `{ name }` -> 200 `Folder`.
- `DELETE /folders/{id}` -> 204; 409 `FOLDER_NOT_EMPTY` if it has decks or children.
- `PUT /decks/{id}/folder` body `{ folder_id: integer|null }` -> 200 `Deck`.
- `Folder { id, user_id, parent_id, name, created, modified }`.
- `folder_id` added to `Deck`, `CompleteDeck`, `DeckSummary`.

**Rules:**
- Auth required; folder owner = caller; admin cannot read others' folders.
- `parent_id` must be a root folder of the same user; depth max 2.
- Name trimmed, 1..100 characters; conflict -> 409 `FOLDER_NAME_CONFLICT`.
- Moving a deck: deck write access; folder must belong to the deck owner;
  `null` moves to root; unknown/foreign folder -> 404 `FOLDER_NOT_FOUND`.
- Folder delete does not delete decks or subfolders; it rejects with
  `FOLDER_NOT_EMPTY`.

- [ ] **Step 1:** Write failing tests for create/depth/ownership/name conflict,
  move deck, delete non-empty, and 404 on foreign folders.
- [ ] **Step 2:** Implement model/service/controller/DTOs and contract; regenerate.
- [ ] **Step 3:** Run unit, `ContractConformanceTest`, `SchemaValidationIntegrationTest`,
  `FolderIntegrationTest`, and the full CI sequence.
- [ ] **Step 4:** Add D-064 (carpetas privadas de dos niveles) to `DECISION_LOG.md`.
- [ ] **Step 5:** Commit (`feat(decks): add private deck folders`).

## Task 4: Portada y orden - schema and importer

**Files:**
- Create: `src/main/resources/db/migration/V15__deck_cover_and_card_order.sql`.
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/CardEntity.java`
  (`artCropUrl`).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/CardInDeckEntity.java`
  (`addedAt`).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/model/DeckEntity.java`
  (`coverCardId`, `coverCard` association).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/importing/ScryfallCardMapper.java`
  and `docs/DATA_IMPORT.md`.
- Tests: importer unit, schema validation, smoke.

**Schema:**
```sql
ALTER TABLE cards ADD COLUMN art_crop_url TEXT;
UPDATE cards SET art_crop_url = replace(image_url, '/normal/', '/art_crop/')
WHERE image_url LIKE '%/normal/%';
ALTER TABLE decks ADD COLUMN cover_card_id BIGINT REFERENCES cards(id) ON DELETE SET NULL;
ALTER TABLE card_deck ADD COLUMN added_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE INDEX idx_decks_cover ON decks(cover_card_id);
```

- [ ] **Step 1:** Add the migration, entity fields and importer mapping; run the
  Flyway smoke and schema validation tests.
- [ ] **Step 2:** Assert old rows get `art_crop_url` and new rows prefer
  `image_uris.art_crop`.

## Task 5: Portada y orden - service and contract

**Files:**
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/model/Deck.java`,
  `model/DeckSummary.java`, `model/Deck.CardInDeck.java`.
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/application/implement/DeckServiceImpl.java`
  (`resolveCover`, `preserveAddedAt`).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/CardInDeckRepository.java`
  (cover queries).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/infrastructure/DeckRepository.java`
  (`LEFT JOIN FETCH d.coverCard` in `searchVisible`).
- Modify: `src/main/java/com/deckbuilder/mtgdeckbuilder/contract/mapper/DeckMapper.java`,
  `contract/mapper/CardMapper.java`.
- Modify: `src/main/resources/api/openapi.yml` (`art_crop_url`, `cover_card_id`,
  `cover_art_crop_url`).
- Tests: unit and integration coverage.

**Rules:**
- Cover is auto-resolved after every create/update/add/remove:
  latest non-land `main` row by `added_at desc, id desc`; else oldest `main` row
  by `added_at asc, id asc`; else null.
- `PUT /decks/{id}` preserves `added_at` by `(card_id, section)`; new rows get
  `now()`. `POST`/`PATCH` of cards keep it.
- `CardDeck` and `Card` expose `art_crop_url`.
- `Deck`, `CompleteDeck`, `DeckSummary` expose `cover_card_id` and
  `cover_art_crop_url`; `DeckSummary` resolves it with the fetch join, no extra
  query.
- Manual cover selection is out of scope; the field is derived for now.

- [ ] **Step 1:** Write failing tests for cover fallback (non-land, only lands,
  empty), `added_at` preservation, and summary cover without N+1.
- [ ] **Step 2:** Implement the repository queries, service resolution, mapper
  and contract; regenerate.
- [ ] **Step 3:** Run unit, integration, `ContractConformanceTest`,
  `SchemaValidationIntegrationTest`, smoke and JaCoCo.
- [ ] **Step 4:** Add D-065 (portada derivada y `added_at`) to `DECISION_LOG.md`.
- [ ] **Step 5:** Commit (`feat(decks): add deck cover and card order`).

## 6. Contract doc and final verification

- [x] Update `docs/api-contract.md` with the new fields/endpoints/errors.
- [x] Update `docs/IMPLEMENTATION_PLAN.md` Fase 16 status and `AGENTS.md` only
  where behavior changed.
- [x] Run the CI sequence without `clean`:
  unit, smoke, integration, `jacoco:report jacoco:check`.
- [x] Confirm `git diff --check` and no frontend changes.

**Resultado (2026-12-08):** 951 unitarios, 1 smoke, 203 integracion; JaCoCo
100 % lineas y 97,26 % ramas. `DeckFolderIntegrationTest` cubre el HTTP de
carpetas y el movimiento de mazos; `DeckServiceH2IntegrationTest` cubre
duplicado, portada, `added_at` y art crop.

**Actualizacion (2026-12-08, D-067):** la poda de tests tautologicos deja 863
casos verdes (710 unitarios + 153 integracion/smoke) y un suelo de 99 % lineas /
97 % ramas, medido en 99,28 / 97,18.
