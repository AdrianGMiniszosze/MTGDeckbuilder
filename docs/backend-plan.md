# Plan backend - estado y pendientes

- **Fecha:** 2026-12-17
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
| `B-EDITOR-OPS` | Mover carta atomico, cantidad absoluta y version/ETag | Pendiente | Media | `F-EDITOR-OPS` |
| `B-COLLECTION-EDGES` | Escape/validacion de filtros y zona horaria en coleccion | Hecho | Baja | `F-COLLECTION-EDGES` (pendiente de sesion frontend) |
| `B-SEARCH-RELEVANCE` | Relevancia fina y sugerencias `unique` opcionales | Opcional | Baja | `F-SEARCH-RELEVANCE` |
| `B-PRIVATE-LINKS` | Enlaces privados con token y enlaces externos | Pendiente post-MVP | Media | `F-PRIVATE-LINKS` |
| `B-RULES-CR` | Indice/temas de reglas CR | Aparcado (puerta legal) | Baja | `F-RULES-CR` |
| `B-WISHLIST-PLUS` | Wishlist, entitlements Plus y billing | Aparcado (legal/precio) | Baja | `F-WISHLIST-PLUS` |
| `B-SEMANTIC-AI` | Busqueda semantica/IA sobre CR | Aparcado | Baja | `F-SEMANTIC-AI` |
| `B-COLLECTION-IMPORT-EXPORT` | Import/export masivo de coleccion | Aparcado | Baja | `F-COLLECTION-IMPORT-EXPORT` |
| `B-PROD` | Gates de despliegue backend y operacion | Pendiente | Alta para release | `F-PROD` |

## MVP base implementado

- **`B-AUTH`**: JWT de acceso + refresh rotativo en cookie HttpOnly `mtg_refresh_token`,
  verificacion/reset/cambio de email y contrasena, rate limits PostgreSQL por endpoint/IP,
  bootstrap de admin opt-in, roles y bloqueo de cuentas. Decisiones D-046–D-058.
- **`B-CATALOG`**: `/cards`, `/cards/search` (color exact/within, texto por terminos,
  `commander_only`, obsoletas, `unique`), `/cards/{id}`, legalidades, rulings, impresiones,
  `/sets`, `/formats`, `/tags`, paginacion con clamping y contrato OpenAPI.
- **`B-DECKS`**: CRUD y contenido por secciones/acabados, comandantes, companion (D-083),
  validacion completa con diagnosticos, envio/revision/publicacion, notificaciones,
  carpetas privadas, portada derivada/manual, importacion de listas (`merge`/`replace`/
  `dry_run`), duplicado con copia de cartas/comandantes/companion, permisos de lectura/escritura
  y bloqueo de publicados. Decisiones D-064–D-083.
- **`B-COLLECTION`**: `/collection` privado por `uid` del JWT, identidad
  `user_id + card_id + finish + condition + language`, merge al crear, cantidad 9999,
  filtros, orden, paginacion y `Cache-Control: no-store` (D-057).
- **`B-DATA-IMPORT`**: importador Scryfall agrupado con upsert por `scryfall_id`, staging de
  rulings, migraciones inmutables V1–V23, smoke Flyway y validacion de esquema.

## Backlog MVP coordinado

Estos son los huecos reales de contrato detectados por el frontend. No bloquean el uso
normal, pero impiden paridad total o eficiencia a escala.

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
    por el de mazos.
  - `DeckSummary` expone `validation_status` nullable ademas de los contadores.
  - `400 INVALID_DECK_COMPOSITION` si `validation_status` no es valido.
- **Reglas:** misma visibilidad, permisos, `page_info` y clamping que antes; los filtros no
  son autorizacion; `name` vacio se ignora; sin filtros de validacion se conserva el
  comportamiento previo (solo `pending_review` calcula contadores).
- **Tests/aceptacion:** unitarios de servicio/controlador para filtros, escape, lotes,
  paginacion y ramas vacias; integracion HTTP/PostgreSQL para nombre literal, `%`/`_`/`\`,
  `has_issues`, `validation_status`, `include_validation`, combinaciones, permisos de
  visibilidad y conteo de consultas acotado. Suite completa y JaCoCo verdes.
- **Estado frontend pareja:** `Hecho`; `Mis mazos` consume filtros de servidor y muestra validacion agregada (D-088).

### `B-EDITOR-OPS` - Operaciones atomicas y control de concurrencia

- **Pareja:** `F-EDITOR-OPS`.
- **Problema:** mover una carta entre secciones son dos llamadas (`remove` + `add`) con
  rollback solo en cliente; la cantidad se actualiza por suma/resta; dos pestanas pueden
  pisarse con `PUT` sin deteccion.
- **Objetivo:** operaciones de editor atomicas y conflicto explicito entre pestanas.
- **Contrato propuesto (a cerrar con la sesion receptora):**
  - `POST /decks/{id}/cards/move`: mover total o cantidad de una fila identificada por
    `(card_id, section, finish)` a `(to_section, to_finish)`, con merge en destino y limite
    9999; transaccion unica; misma autorizacion y bloqueo de publicado.
  - Actualizacion de cantidad absoluta en una llamada (p. ej. `PUT` sobre la fila de carta;
    mantener `DELETE` existente para 0) con validacion de rango y limite de copias.
  - Nueva migracion para `decks.version` (o mecanismo equivalente): `Deck`/`CompleteDeck`
    exponen `version`; escrituras de mazo aceptan `If-Match`/version y responden
    `409 STALE_DECK_VERSION` si otra pestana modifico antes. No resetear portada/carpeta/
    companion ni `added_at` de filas no tocadas.
- **Reglas:** publicado sigue read-only; cambios editan revision (pending -> draft); los
  errores de negocio son 400/409, nunca 500; no duplicar reglas de validacion en SQL.
- **Tests/aceptacion:** servicio y HTTP/PostgreSQL para mover total/parcial, merge, limite,
  permisos, publicado, pending->draft, cantidad absoluta, conflicto de version y companion
  preservado; `SchemaValidationIntegrationTest` y smoke Flyway si hay migracion.
- **Estado frontend pareja:** `Parcial` (mueve con dos llamadas, stepper por delta, sin ETag).

### `B-COLLECTION-EDGES` - Bordes de coleccion — Hecho

- **Pareja:** `F-COLLECTION-EDGES` (pendiente de sesion frontend; contrato backend cerrado).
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
- **Estado frontend pareja:** `Pendiente`; el frontend actual sigue siendo compatible. La
  sesion frontend puede consumir `F-COLLECTION-EDGES` sin cambios de contrato.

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

- **`B-PRIVATE-LINKS` ↔ `F-PRIVATE-LINKS` (Fase 19):** token de enlace privado con
  caducidad/revocacion, vista de solo lectura e importar copia; adaptador Archidekt/fallback
  a texto; allowlist de dominios, proteccion SSRF, timeouts, tamano maximo y rate limit.
  Pendiente post-MVP.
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

- **`B-PROD` ↔ `F-PROD`:** los perfiles `prod`, validaciones fail-fast, migraciones, backups
  y preflight ya existen; quedan gates de entorno: hosting/region/DNS/TLS, SMTP real,
  ingress/CORS de confianza, provisionar admin y desactivar bootstrap, backups/restore
  probados, monitorizacion/actuador restringido, CI/CodeQL. Ver
  `docs/PRODUCTION_READINESS.md`; es pareja de despliegue frontend, no una feature de UI.
- **`B-DATA-IMPORT` sin pareja de UI:** su pareja son los datos/operacion; no crear pantalla
  de mantenimiento salvo peticion expresa.

## Orden recomendado

1. **`B-DECK-FILTERS` + `B-COLLECTION-EDGES`**: bajo riesgo, cierran deuda visible del
   frontend sin migracion o con cambio acotado.
2. **`B-EDITOR-OPS`**: mayor valor de uso; acordar contrato con `F-EDITOR-OPS` antes de tocar
   esquema/version.
3. **`B-SEARCH-RELEVANCE`**: solo si datos reales muestran necesidad.
4. **`B-PROD`**: en paralelo antes de cualquier despliegue publico.
5. **Post-MVP** en el orden de las puertas de `docs/IMPLEMENTATION_PLAN.md` (19 -> 20/21 ->
   22 -> coleccion masiva cuando se retome).

## Historico

La Fase 16 (duplicado, carpetas, portada derivada, `added_at`) y el companion (D-083) se
implementaron en `src/main/java/...` y se documentan en `docs/DECISION_LOG.md` (D-064,
D-065, D-071, D-083) y en commits locales; este archivo pasa a ser el plan backend vivo.
