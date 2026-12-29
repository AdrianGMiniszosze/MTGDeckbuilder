# Plan backend - estado y pendientes

- **Fecha:** 2026-12-18
- **Estado:** vivo
- **Pareja frontend:** `frontend/PLAN.md`
- **Matriz de parejas:** `docs/PLAN_PAIRS.md`
- **Relacionado:** `docs/DECISION_LOG.md`, `docs/api-contract.md`, `docs/DECK_VALIDATION_MODEL.md`, `docs/PRODUCTION_READINESS.md`

## Protocolo de notificacion de pareja

Cuando se pregunte por una fase, un ID o una funcionalidad:

1. Buscar el ID/nombre en `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`.
2. Responder siempre con el par si existe: `B-... ↔ F-...`, estado backend, estado frontend y dependencia/bloqueo.
3. Si no tiene pareja, decirlo explicitamente: "Sin pareja frontend" o "Sin pareja backend".
4. Si una parte bloquea a la otra, indicar cual es el prerrequisito y que contrato falta.

Esta regla es operativa para cualquier sesion; no hace falta que el usuario pida la pareja.

## Resumen

| ID | Fase / funcionalidad | Estado | Prioridad | Pareja frontend |
|---|---|---|---|---|
| `B-AUTH` | Cuenta, auth, sesiones, tokens, rate limits | Hecho | — | `F-AUTH` |
| `B-CATALOG` | Catalogo de cartas, busqueda, ficha, sets, formatos, tags | Hecho | — | `F-HOME`, `F-EXPLORE`, `F-CARD` |
| `B-DECKS` | Mazos: contenido, validacion, revision, carpetas, portada, companion, import, duplicado | Hecho | — | `F-DECKS`, `F-EDITOR`, `F-REVIEWS`, `F-IMPORT-EXPORT` |
| `B-COLLECTION` | Coleccion privada del usuario | Hecho | — | `F-COLLECTION` |
| `B-DATA-IMPORT` | Importador Scryfall y migraciones Flyway | Hecho | — | — (alimenta todas las pantallas) |
| `B-DECK-FILTERS` | Filtros de mazos y validacion agregada en resumenes | Hecho | Baja | `F-DECKS-FILTERS` (Hecho; D-088) |
| `B-API-SCALE` | Busquedas paginadas, validacion por lotes y cuerpos JSON acotados | Hecho | Media | Sin pareja frontend |
| `B-EDITOR-OPS` | Mover carta atomico, cantidad absoluta y version/ETag | Hecho | Media | `F-EDITOR-OPS` (Hecho; D-092) |
| `B-COLLECTION-EDGES` | Escape/validacion de filtros y zona horaria en coleccion | Hecho | Baja | `F-COLLECTION-EDGES` (Hecho; D-090) |
| `B-SEARCH-RELEVANCE` | Relevancia fina y sugerencias `unique` opcionales | Opcional | Baja | `F-SEARCH-RELEVANCE` |
| `B-PRIVATE-LINKS` | Enlaces privados con token e importacion externa segura | Hecho | Media | `F-PRIVATE-LINKS` (Hecho; D-094) |
| `B-CARD-TAGS` | Etiquetado canonico de cartas (Tagger como evidencia + agente etiquetador) | Fases 1–2, revisión documental 3.1, etiqueta única (V28), pipeline/revisión API 3.2 (V29), convención de claves (V33/#63), batch (V34/#64) y siembra determinista (V35) hechos; bucle de feedback 3.4 definido, pendiente; fases 3.3 y 6 pendientes | Media | `F-CARD-TAGS` (Hecho; UI actualizada a etiqueta única, revisión 3.2 y claves con guiones bajos) |
| `B-RULES-CR` | Indice/temas de reglas CR | Aparcado (puerta legal) | Baja | `F-RULES-CR` |
| `B-WISHLIST-PLUS` | Wishlist, entitlements Plus y billing | Aparcado (legal/precio) | Baja | `F-WISHLIST-PLUS` |
| `B-SEMANTIC-AI` | Busqueda semantica/IA sobre CR | Aparcado | Baja | `F-SEMANTIC-AI` |
| `B-COLLECTION-IMPORT-EXPORT` | Import/export masivo de coleccion | Aparcado | Baja | `F-COLLECTION-IMPORT-EXPORT` |
| `B-PROD` | Gates de despliegue backend y operacion | Pendiente | Alta para release | `F-PROD` |

## MVP base implementado

- **`B-AUTH`**: JWT de acceso + refresh rotativo en cookie HttpOnly `mtg_refresh_token`,
  verificacion/reset/cambio de email y contrasena, rate limits PostgreSQL por endpoint/IP,
  bootstrap de admin opt-in, roles y bloqueo de cuentas, y entrega transaccional de correo
  con outbox (`V32`, D-102). Decisiones D-046–D-058 y D-102.
- **`B-CATALOG`**: `/cards`, `/cards/search` (color exact/within, texto por terminos,
  `commander_only`, obsoletas, `unique`), `/cards/{id}`, legalidades, rulings, impresiones,
  `/sets`, `/formats`, `/tags`, paginacion con clamping y contrato OpenAPI.
- **`B-DECKS`**: CRUD y contenido por secciones/acabados, comandantes, companion (D-083),
  validacion completa con diagnosticos, envio/revision/publicacion, notificaciones,
  carpetas privadas, portada derivada/manual, importacion de listas (`merge`/`replace`/
  `dry_run`), duplicado con copia de cartas/comandantes/companion, permisos de lectura/escritura
  y bloqueo de edits a publicados (el borrado definitivo sigue permitido). Las importaciones
  actualizan filas por delta; los reemplazos limpian comandantes ausentes de `main` o rechazan
  selecciones explícitas inconsistentes. Decisiones D-064–D-083, D-091–D-092 y D-099–D-100.
- **`B-COLLECTION`**: `/collection` privado por `uid` del JWT, identidad
  `user_id + card_id + finish + condition + language`, merge al crear, cantidad 9999,
  filtros, orden, paginacion y `Cache-Control: no-store` (D-057).
- **`B-DATA-IMPORT`**: importador Scryfall agrupado con upsert por `scryfall_id`, staging de
  rulings, migraciones inmutables V1–V35, smoke Flyway y validacion de esquema.

## Backlog MVP coordinado

Estos son los huecos reales de contrato detectados por el frontend. No bloquean el uso
normal, pero impiden paridad total o eficiencia a escala.

### `B-CARD-TAGS` - Etiquetado canonico de cartas — Fases 1–2, revisión documental 3.1, etiqueta única (V28), pipeline/revisión API 3.2 (V29), convención de claves (V33/#63) y siembra del vocabulario (V35) hechos; fases 3.3 y 6 pendientes

- **Pareja:** `F-CARD-TAGS` (Hecho; panel admin y ficha pública implementados en #25 y actualizados a etiqueta única y revisión 3.2).
- **Plan completo:** `docs/CARD_TAGGING_PLAN.md` (fases, decisiones fijas, backend/frontend y criterios de aceptacion).
- **Alcance:** vocabulario global y atomico de tags (efecto, condicion/disparador, afinidad), ingesta del bulk `oracle_tags` de Scryfall/Tagger como evidencia interna, agente etiquetador con playbook versionado y revision admin.
- **Fase 1 (backend, hecha en #24):** `V26__canonical_card_tags.sql` añade vocabulario canónico, registro único de claves/aliases, asignaciones Oracle/fallback, propuestas y auditoría, sin alterar `tags` ni `card_tag`. `/admin/card-tags/**` gestiona vocabulario, aliases/fusiones, propuestas, asignaciones y auditoría; todas las operaciones requieren `ADMIN`. `GET /cards/{id}/tags` devuelve solo tags canónicos `effect` + `public`, saneados y compartidos entre impresiones con el mismo `oracle_id`; sin Oracle usa `card_id`. Las correcciones admin quedan bloqueadas frente a futuras escrituras automáticas.
- **Fase 2 (backend, hecha en #30):** `V27__scryfall_tagger_evidence.sql` conserva snapshots locales completos e inmutables del bulk Oracle Tags, versionados e idempotentes por SHA-256. La CLI `import` acepta `--import.oracle-tags` sin requerir el bulk de cartas; evidencia se asocia por `oracle_id`, mantiene pesos/anotaciones originales y no publica snapshots parciales. Los endpoints `ADMIN` permiten consultar tags/evidencia por versión y gestionar mapeos N:M revocables; nunca crean asignaciones canónicas ni exponen Tagger en rutas públicas. Operación y atribución: `docs/DATA_IMPORT.md`.
- **Compatibilidad:** el shape de `GET /cards/{id}/tags` cambió de `CardTag[]` legado a `PublicCanonicalCardTag[]` (`tag_id`, `key`, `label`, `intensity`); V28/#55 consolidó la etiqueta canónica única en inglés y eliminó `label_es`/`label_en`. Lecturas que dependían de `source`, `confidence` o `model_version` deben migrar; esos campos no se exponen públicamente. Se mantienen las tablas y operaciones heredadas de tags (incluidas las escrituras admin); no se migraron datos antiguos al vocabulario canónico.
- **Fase 3.1 (revisión documental cerrada):** producto aprobó playbook v0.2 (`docs/card-tags-playbook-v0.2.md`, con los textos canónicos exactos en inglés de las 15 claves) y golden set v0.3 (`docs/card-tags-golden-set-v0.3.md`, vigente: 30 casos = 13 de v0.2 conservados sin cambios + 17 nuevos de borde); `docs/card-tags-golden-set-v0.2.md` queda como histórico/referencia. Son referencia documental revisable e iterable, no fixture de CI, benchmark estadístico ni autorización para ejecutar un agente/LLM.
- **Etiqueta única (hecha en #55):** `V28__canonical_card_tag_single_label.sql` renombra `label_en` a `label` y elimina `label_es` en `canonical_card_tags` y `canonical_card_tag_proposals`; contrato, admin y ficha consumen `label` en inglés (la interfaz general mantiene ES/EN).
- **Fase 3.2 (backend implementada en #56):** V29 guarda snapshots, ejecuciones, items, recomendaciones y gaps; la CLI opera aislada con cliente desactivado por defecto. La API `ADMIN` lista/revisa recomendaciones y consulta ejecuciones/gaps. Aprobar promueve una asignación canónica; rechazar solo registra revisión. Adaptador de proveedor implementado (cliente HTTP neutral OpenAI-compatible tras `tagging.model.*`, desactivado por defecto y fail-closed, más stub offline determinista); no se ha configurado proveedor ni ejecutado el pipeline contra el catálogo ni contra un LLM real. El batch V34 procesa por lotes paralelos acotados por `tagging.provider.max-concurrency`, persiste resultados en orden determinista y usa un advisory lock PostgreSQL para rechazar runs simultáneos (`TAGGING_RUN_IN_PROGRESS`) antes de escribir; `retry-failed-run-id` y `resume-run-id` son excluyentes.
- **Convención de claves (hecha en V33/#63):** todas las claves de vocabulario, aliases, propuestas y `suggested_key` usan minúsculas con guiones bajos (`^[a-z0-9]+(_[a-z0-9]+)*$`), alineadas con las 15 claves aprobadas del playbook v0.2. V33 normaliza guiones heredados y aborta si hay colisiones tras normalizar; el callback `beforeEachMigrate.sql` detecta antes colisiones cruzadas entre `canonical_card_tags.tag_key` y `canonical_card_tag_keys.alias_key`. Actualiza checks SQL, `KEY_PATTERN`, `TaggingOutputValidator`, OpenAPI/UI y tests. Un test de integración carga exactamente las 15 claves aprobadas y valida una salida con todas ellas.
- **Siembra determinista (hecha en V35):** `V35__seed_canonical_card_tags.sql` carga las 15 filas aprobadas del playbook como vocabulario canónico activo/público (`status = active`, `visibility = public`) y sus 15 claves primarias, con `INSERT ... ON CONFLICT (tag_key) DO NOTHING`, abortando si una clave existente difiere en `family`/`label`/definición/estado/visibilidad; el callback previo también aborta antes de V35 si una clave aprobada ya está registrada para otro tag, como alias o con otra clave primaria. No usa modelo/LLM ni Tagger y no crea asignaciones, aliases extra, propuestas ni gaps. Detalle en `docs/CARD_TAGGING_PLAN.md` §3.1.
- **Gates abiertos antes de modelos/piloto:** proveedor/modelo, privacidad/residencia, credenciales y presupuesto. El golden set v0.3 ya está aprobado y podrá iterarse más adelante. Detalle en `docs/CARD_TAGGING_PLAN.md` §3.1.
- **Bucle de correcciones humanas (3.4, definido, pendiente):** almacenar revisiones/correcciones del admin como feedback estructurado y ejemplos acotados en el prompt; reetiquetado dirigido con diff que respeta overrides bloqueados; promoción de patrones repetidos a regla/golden set y métricas de aceptación/regresión. Sin fine-tuning ni entrenamiento automático en esta fase; detalle en `docs/CARD_TAGGING_PLAN.md` §3.4.
- **Fases pendientes:** piloto 3.3, implementación del bucle 3.4 y Fase 6 (operación incremental/cierre). Vocabulario sembrado; no se ha ejecutado agente/LLM.
- **Fase 6 (pendiente):** documentar y verificar operación incremental, reprocesado selectivo, conservación de correcciones admin y runbook de cierre; depende de las fases 2–3.
- **Frontend (hecho en #25 y actualizado en #55/#56/#63):** panel `/card-tags` protegido por `ADMIN` y ficha `/cards/:id` con etiqueta única `label`, revisión de recomendaciones y consulta de huecos de vocabulario; formularios y ayudas usan claves con guiones bajos.
- **Fuera de esta pareja:** filtros por tag en explorador/coleccion/editor (tareas posteriores), recomendador de mazos, embeddings/pgvector y relaciones de sinergia.
- **Estado frontend pareja:** `Hecho` (panel y ficha actualizados a etiqueta única y revisión 3.2). Filtros por tag en explorador/colección/editor, recomendador, embeddings/pgvector y relaciones de sinergia siguen fuera de esta pareja.

### `B-DECK-FILTERS` - Filtros de mazos en servidor — Hecho

- **Pareja:** `F-DECKS-FILTERS` (Hecho; D-088).
- **Implementado:**
  - `GET /decks` y `GET /decks/summaries` aceptan `name` (subcadena literal
    case-insensitive; `%`, `_` y `\` se escapan con `SqlLikePattern`), `has_issues`
    (`true|false`) y `validation_status` (`legal|illegal|unknown`, sin distinguir
    mayusculas). Los filtros se combinan entre si y con `user_id`, `format` y `status`.
  - `/decks/summaries` acepta `include_validation=true` y rellena `error_count`,
    `warning_count` y `validation_status` para toda la pagina, sea cual sea el estado del
    mazo. `pending_review` sigue rellenandolos aunque no se pida el flag.
  - Si hay filtro de validacion, se evalua el conjunto visible en lote con
    `DeckValidationService.evaluateAll`, se filtra en memoria y se pagina despues; nunca se
    llama a `evaluate(id)` por mazo. El coste queda acotado por el numero de formatos y no
    por el de mazos. El escaneo de candidatos visibles (tras aplicar `user_id`, `format`,
    `status` y `name`) admite hasta 1000 mazos inclusive; con mas de 1000 visibles responde
    `400 INVALID_PARAMETER` con el sobre estandar sin evaluar mas de 1000 mazos. Para
    evitarlo hay que refinar los otros filtros (`name`, `status`, `user_id`, `format`).
    El limite, codigo de error y forma de evitarlo quedan documentados en OpenAPI,
    `docs/api-contract.md` y D-101.
  - `DeckSummary` expone `validation_status` nullable ademas de los contadores.
  - `400 INVALID_DECK_COMPOSITION` si `status` o `validation_status` no son validos.
- **Reglas:** misma visibilidad, permisos, `page_info` y clamping que antes; los filtros no
  son autorizacion; `name` vacio se ignora; sin filtros de validacion se conserva el
  comportamiento previo (solo `pending_review` calcula contadores).
- **Tests/aceptacion:** unitarios de servicio/controlador para filtros, escape, lotes,
  paginacion, borde exacto de 1000 mazos visibles y rechazo de 1001 sin evaluar mas de
  1000; integracion HTTP/PostgreSQL para nombre literal, `%`/`_`/`\`, `has_issues`,
  `validation_status`, `include_validation`, combinaciones, borde 1000/1001 con envelope
  estandar, permisos de visibilidad y conteo de consultas acotado. Suite completa y JaCoCo
  verdes.
- **Estado frontend pareja:** `Hecho`; `Mis mazos` consume filtros de servidor y muestra validacion agregada (D-088).

### `B-API-SCALE` - Busqueda y trabajo de peticion acotados — Hecho

- **Pareja:** Sin pareja frontend; no cambia el contrato visible.
- **Implementado (`#72`, D-101):**
  - Los filtros de validacion de mazos recorren candidatos visibles en paginas de 100,
    retienen solo la pagina solicitada y conservan el conteo total y el orden por id;
    el escaneo se corta a 1.000 mazos con `400 INVALID_PARAMETER` para acotar el coste.
  - `/cards/{id}/printings` filtra, ordena y pagina impresiones en PostgreSQL; solo
    carga los sets de la pagina actual.
  - Cualquier cuerpo JSON usa un parser streaming y limita la lectura a
    `app.http.max-json-body-bytes` (1.000.000 por defecto), no solo `DeckDTO`; el exceso
    devuelve `413 REQUEST_BODY_TOO_LARGE`.
  - V31 agrega indices GIN trigram para subcadenas case-insensitive en `cards.card_text`
    y `decks.deck_name`. La prueba de migracion verifica planes sobre 100.000 filas.
- **Limite:** Los filtros de validacion siguen evaluando el conjunto visible hasta el
  tope de 1.000 mazos; el trabajo por lote y la memoria retenida quedan acotados, y los
  conjuntos mayores deben estrechar filtros.

### `B-EDITOR-OPS` - Operaciones atomicas y control de concurrencia — Hecho

- **Pareja:** `F-EDITOR-OPS` (Hecho; D-092).
- **Problema:** mover una carta entre secciones son dos llamadas (`remove` + `add`) con
  rollback solo en cliente; la cantidad se actualiza por suma/resta; dos pestanas pueden
  pisarse con `PUT` sin deteccion.
- **Implementado:** (D-091)
  - `POST /decks/{id}/cards/move` con `DeckCardMoveRequest
    { card_id, from_section, from_finish?, to_section, to_finish?, quantity? }`. Mueve
    toda la fila si `quantity` se omite o solo esa cantidad; fusiona en la fila destino;
    elimina el origen cuando queda a 0; conserva `added_at` de las filas implicadas y el
    resto de filas sin tocar. Misma identidad origen/destino responde
    `400 INVALID_DECK_COMPOSITION` (no es no-op silencioso); cantidad 1..9999 y destino
    con tope 9999.
  - `PUT /decks/{id}/cards/{card_id}?section=&finish=` con `DeckCardQuantityRequest
    { quantity }` fija la cantidad absoluta 1..9999. `DELETE` sigue siendo la unica via de
    borrado. El limite de copias se valida por `oracle_id` reutilizando
    `DeckValidationService.checkCopyLimit` (suma acabados y main+sideboard, ignora
    maybeboard; `DUPLICATE_CARD_LIMIT_EXCEEDED`, 400).
  - `POST /decks/{id}/cards`, `PUT /decks/{id}`, `POST /decks` y los imports
    `merge`/`replace` aplican la misma regla al contenido propuesto. `maybeboard`
    no bloquea la edición aunque main/sideboard ya excedan el límite (D-098).
  - Los borradores mantienen permisividad para las demás reglas de formato y
    completitud: los imports continúan guardando drafts incompletos/ilegales si
    no exceden el límite de copias; `dry_run` devuelve `COPY_LIMIT` sin escribir.
  - `V24__deck_version.sql` anade `decks.version BIGINT NOT NULL DEFAULT 1` con
    `CHECK (version > 0)`. `Deck` y `CompleteDeck` exponen `version` (entero positivo).
    Cada escritura exitosa del mazo incrementa `version` exactamente una vez; `create` y
    `duplicate` arrancan en 1; fallos, `dry_run` y lecturas no la incrementan.
  - El borrado de la fila origen al mover toda la fila usa la consulta JPQL
    `deleteByDeckIdAndCardIdAndSectionAndFinish` (no `delete(entity)`, que en la API real
    dejaba la fila origen duplicada en la respuesta y en la base); el test HTTP comprueba
    el numero de filas devuelto por `deck_contents`.
  - Todas las escrituras de mazo aceptan `If-Match` opcional con la version en crudo o
    entre comillas (`3`, `"3"`, debil `W/"3"`, `*`); una version obsoleta responde
    `409 STALE_DECK_VERSION` sin escribir ni incrementar la version; un valor invalido
    devuelve `400 INVALID_DECK_COMPOSITION`. Omitirlo mantiene compatibilidad
    last-write-wins; `import` con `dry_run=true` lo ignora. Las escrituras cargan el mazo
    con lock pesimista (`findByIdForUpdate`) y comparan dentro de la transaccion, de modo
    que dos escrituras concurrentes con la misma version serializan y solo una gana.
  - Se preservan companion, portada manual/derivada, carpeta, comandantes e import
    `merge`/`replace`; publicado sigue read-only y `pending_review` vuelve a `draft`
    limpiando revision (mover carpeta conserva estado).
- **Reglas:** errores de negocio 400/404/409 con sobre estandar, nunca 500; no se duplica
  la politica de copias en SQL; los limites de fila siguen siendo 9999.
- **Tests/aceptacion:** unitarios de `DeckServiceImpl` (move total/parcial/merge/limites,
  cantidad absoluta, version nula/obsoleta/match, ramas de error), controlador
  (`If-Match` raw/quoted/weak/invalid y endpoints nuevos), validador (`checkCopyLimit`),
  mapper y exception handler; integracion HTTP/PostgreSQL de move, cantidad, limites por
  oracle, permisos, publicado, pending->draft, companion/portada/carpeta/added_at,
  `If-Match` en todas las escrituras (update, cartas, cover, companion, folder, import
  normal y dry-run, delete, move, submit, review, unpublish, delete), duplicado en
  version 1 y conflicto 409; test de concurrencia real con dos hilos y PostgreSQL;
  `SchemaValidationIntegrationTest` y `FlywayMigrationSmokeIntegrationTest` (V1–V24).
- **Estado frontend pareja:** `Hecho`; el editor consume move atomico, cantidad absoluta,
  `version`/`If-Match` y muestra `409 STALE_DECK_VERSION` traducido con «Recargar mazo»
  (D-092).

### `B-COLLECTION-EDGES` - Bordes de coleccion — Hecho

- **Pareja:** `F-COLLECTION-EDGES` (Hecho; D-090).
- **Auditoria:** el escape con `SqlLikePattern` y la validacion de `rarity`, `set`,
  `finish`, `condition`, `language`, `sort` y `direction` ya estaban implementados en
  `CollectionServiceImpl`/`CollectionEntryRepositoryImpl`; se mantuvieron sin reescribir y
  se cerraron los huecos de contrato/cobertura, especialmente `updated_at`.
- **Implementado:**
  - `search` sigue siendo literal case-insensitive sobre `cards.card_name`; se cubren
    nombres que contienen `%`, `_` y `\`, mayusculas/minusculas y busqueda vacia/espacios.
  - Filtros invalidos de `rarity`, `set` (inexistente), `finish`, `condition`, `language`,
    `sort` y `direction` devuelven `400 INVALID_COLLECTION_DATA` con el sobre estandar
    (`success`, `error`, `message`, `status`, `path`, `timestamp`) y `Cache-Control:
    no-store`; valores validos con mayusculas/espacios siguen normalizandose y combinando
    con paginacion.
  - `collection_entries.updated_at` sigue siendo `TIMESTAMPTZ` (sin migracion): la entidad
    y el dominio usan `OffsetDateTime` con `@Generated` para tomar el valor real de la BD;
    el mapper normaliza a UTC y una mixin de Jackson en `JacksonConfig` serializa
    `updated_at` como instante ISO-8601 con `Z` en `GET`, `POST` y `PUT`. `created_at`
    mantiene su tipo actual. El orden `sort=updated_at` no cambia.
- **Tests/aceptacion:** unitarios de mapper, mixin Jackson, ciclo de entidad y servicio;
  integracion HTTP/PostgreSQL con nombres que contienen comodines, normalizacion,
  combinacion de filtros, envelope de error, `no-store` y serializacion UTC en las tres
  respuestas. Suite completa y JaCoCo verdes.
- **Estado frontend pareja:** `Hecho`; `Mi coleccion` envia busqueda literal, muestra
  `INVALID_COLLECTION_DATA` traducido y separado del vacio con `Limpiar filtros`, y presenta
  `updated_at` con `Z` en hora local (D-090).

### `B-SEARCH-RELEVANCE` - Mejora opcional de busqueda

- **Pareja:** `F-SEARCH-RELEVANCE`.
- **Problema:** `/cards` devuelve impresiones por orden alfabetico; las sugerencias pueden
  agrupar en cliente con `unique=true`.
- **Objetivo opcional:** ranking de relevancia y sugerencias mas limpias sin romper filtros,
  `unique` ni paginacion.
- **Tests/aceptacion:** solo si se decide abordar; medir con datos reales y no degradar
  filtros existentes.
- **Estado frontend pareja:** `Opcional`, no bloquea MVP.

## Post-MVP y aparcado

- **`B-PRIVATE-LINKS` ↔ `F-PRIVATE-LINKS` (Fase 19):** backend **Hecho** (D-092);
  frontend **Hecho** (D-094). Implementado:
  - `POST /decks/{id}/share-links` crea un token CSPRNG URL-safe (32 bytes) y devuelve
    `token`/`url` solo una vez; en BD solo se guarda `SHA-256` (`deck_share_links`,
    `V25__deck_share_links.sql`). TTL por defecto 30 dias, maximo configurable 365;
    `GET` lista metadatos sin token/URL; `DELETE` revoca de forma idempotente.
  - `GET /shared/decks/{token}` publico sin bearer devuelve una vista saneada de solo
    lectura (sin `user_id`, `folder_id`, `share_url`, `version`, estado/revision ni ids
    internos) con cartas, comandantes, companion, portada, formato y diagnostico sanado.
    Token invalido/caducado/revocado/mazo inexistente responde siempre
    `404 SHARE_LINK_NOT_FOUND`.
  - `POST /shared/decks/{token}/copy` autenticado crea una copia privada `draft` del
    llamante con `version=1`, copiando cartas, acabados, comandantes, companion, formato,
    descripcion, torneo y portada manual; no copia carpeta ni enlaces y no modifica el
    origen. `parent_deck_id` apunta al origen.
  - `POST /decks/{id}/import-url` acepta `{ url, mode, dry_run? }` e `If-Match` opcional:
    solo hosts allowlisted (por defecto `archidekt.com`, `www.archidekt.com`), HTTPS,
    sin credenciales, puerto 443, resolucion DNS publica (bloquea loopback/privadas/
    link-local/metadatos/IPv6 local), redirecciones revalidadas, timeout de conexion/
    lectura, tamano maximo y limite de redirecciones. El adaptador Archidekt convierte
    main/sideboard/commander/companion/maybeboard, cantidades, impresiones y acabados al
    texto canonico y reutiliza el pipeline existente (`merge`/`replace`, `dry_run`,
    limites, companion, all-or-nothing, version/If-Match). Moxfield/ManaBox y hosts no
    soportados devuelven `400 IMPORT_URL_UNSUPPORTED` sin scrapear ni hacer fetch; el
    fallback es pegar la lista en el importador de texto.
  - Rate limit PostgreSQL/HMAC extendido a todos los endpoints nuevos (`429` +
    `Retry-After`, `503` fail-closed si falla el almacen); `GET /shared/decks/{token}` es
    la unica ruta publica nueva en `SecurityConfig`. Logs/errores/metricas nunca incluyen
    token, URL completa ni texto importado. `share_url` legado de `decks` no se modifica.
  - Tests unitarios (servicio, mapper, adapter, fetcher SSRF/allowlist/redirects,
    transporte HTTP JDK simulado, validador de propiedades, rate limits) e integracion
    HTTP/PostgreSQL de enlaces, vista saneada, copia independiente, import-url con
    fixtures simulados, lifecycle/permisos, rate limit y `schema`/Flyway V1-V35.
- **Estado frontend pareja:** `F-PRIVATE-LINKS` en `Hecho` (D-094); `frontend/` consume
  enlaces privados, vista `/shared/decks/:token`, copia e importación por URL con fallback
  a texto.
- **`B-RULES-CR` ↔ `F-RULES-CR` (Fase 20):** indice y temas de CR con fuentes oficiales;
  texto completo solo con permiso escrito. Aparcado por puerta legal.
- **`B-WISHLIST-PLUS` ↔ `F-WISHLIST-PLUS` (Fase 21):** wishlist y entitlements/límites de
  Plus comprobados en servidor, billing/webhooks/facturacion; mantener gratis datos de
  Scryfall, ficha, editor basico y exportacion. Aparcado por decision de precio/legal.
- **`B-SEMANTIC-AI` ↔ `F-SEMANTIC-AI` (Fase 22):** embeddings, busqueda semantica/RAG de
  reglas; requiere CR y modelo de embeddings. Aparcado.
- **`B-COLLECTION-IMPORT-EXPORT` ↔ `F-COLLECTION-IMPORT-EXPORT`:** endpoints de
  import/export masivo de coleccion desde Moxfield/Archidekt/CSV/texto. Aparcado (2026-12-16)
  hasta que la coleccion se use como inventario grande o se pida salida de datos.

## Operacion y despliegue

- **`B-PROD` ↔ `F-PROD` (ambos Pendiente):** el backend ya tiene perfil `prod`,
  validaciones fail-fast (incluidos TLS de PostgreSQL, coherencia CORS/cookie,
  URLs de share HTTPS y transporte SMTP), límites de tiempo DB/Hikari, probes de salud,
  controles de Actuator y smoke automatizado de instalación Flyway; el preflight SQL es
  una comprobación operativa manual.
  `docs/PRODUCTION_READINESS.md` separa esas protecciones de los
  gates de entorno todavía abiertos: hosting/región/DNS/TLS, secretos/SMTP, ingress y
  estrategia de rate limit tras proxy, bootstrap admin, backup/restore, monitorización,
  CI/CodeQL y smoke de staging. No equivale a aprobación de release ni requiere feature UI.
- **`B-DATA-IMPORT` sin pareja de UI:** su pareja son los datos/operacion; no crear pantalla
  de mantenimiento salvo peticion expresa.

## Orden recomendado

1. **`B-EDITOR-OPS` ↔ `F-EDITOR-OPS`**: cerrado (D-091/D-092).
2. **`B-CARD-TAGS` ↔ `F-CARD-TAGS`**: Fases 1–2 backend (#24, #30), revisión documental 3.1 (playbook v0.2 con 15 claves y textos ingleses aprobados; golden set v0.3 aprobado y vigente con 30 casos: 13 de v0.2 sin cambios + 17 nuevos de borde; v0.2 histórico/referencia), etiqueta única en V28/API/UI (#55), pipeline/revisión API 3.2 en V29 (#56), convención única de claves con guiones bajos en V33/#63, siembra determinista del vocabulario en V35 y UI del panel/ficha (#25) hechos. Siguen abiertos proveedor/modelo, privacidad/residencia, credenciales y presupuesto. El golden set v0.3 es referencia documental revisable e iterable, no fixture/benchmark ni autorización para ejecutar agente/LLM. El bucle de correcciones humanas 3.4 está definido y pendiente de implementación. Piloto 3.3 y fase 6 siguen pendientes. Vocabulario sembrado; no se ha ejecutado agente/LLM.
3. **`B-SEARCH-RELEVANCE`**: solo si datos reales muestran necesidad.
4. **`B-PROD`**: en paralelo antes de cualquier despliegue publico.
5. **Post-MVP** en el orden de las puertas de `docs/IMPLEMENTATION_PLAN.md` (19 -> 20/21 ->
   22 -> coleccion masiva cuando se retome).

## Historico

La Fase 16 (duplicado, carpetas, portada derivada, `added_at`) y el companion (D-083) se
implementaron en `src/main/java/...` y se documentan en `docs/DECISION_LOG.md` (D-064,
D-065, D-071, D-083) y en commits locales; este archivo pasa a ser el plan backend vivo.
