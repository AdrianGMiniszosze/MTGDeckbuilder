# API contract - resumen para frontend

- **Fuente de verdad:** `src/main/resources/api/openapi.yml`.
- **Actualizado:** 2026-12-29.
- **Uso:** resumen operativo para el frontend. Si hay conflicto, manda `openapi.yml`.
- **Generacion:** tras cambiar el contrato, `.\mvnw.cmd generate-sources` y, en
  `frontend/`, `npm run codegen`. No editar `frontend/src/api/schema.d.ts`.

## Reglas generales

- Rutas en la raiz: `/cards`, `/decks`, `/auth`... no `/api/v1`.
- Paginacion por defecto: 20 items, pagina 0. `/sets` usa `pageSize`/`pageNumber`;
  el resto usa `pagesize`/`pagenumber`. Los valores fuera de rango se recortan
  (`pagesize` a 1..100, `pagenumber` a >=0); no devuelven `400`.
- Fechas ISO-8601. Importes decimales. UUID en `oracle_id`.
- Autenticacion: `Authorization: Bearer <access JWT>` (15 min). El refresh va en
  la cookie HttpOnly `mtg_refresh_token`, `Path=/auth`; JavaScript no la lee.
- Errores: cuerpo `ErrorResponse { success, error, message, status, path, timestamp }`.
  Los errores de dominio y de Spring MVC usan el mismo sobre; el frontend debe
  ramificar por `error`, no por `message`.
- Lecturas publicas: cartas, sets, formatos, tags y mazos publicados no privados.
  Borradores/privados: solo dueño o admin. Escrituras de mazo: dueño o admin.
- `/collection` y `/folders` son privados del llamante; ni el admin ve los de otro.

## Endpoints

| Metodo | Ruta | Auth | Respuesta |
|---|---|---|---|
| POST | `/auth/register` | publico | 201 sesion |
| POST | `/auth/login` | publico | 200 sesion + cookie |
| POST | `/auth/refresh` | cookie | 200 sesion + cookie rotada |
| POST | `/auth/logout` | cookie | 204 |
| POST | `/auth/verify-email` | publico | 204 |
| POST | `/auth/verify-email/resend` | publico | 202 |
| POST | `/auth/password-reset/request` | publico | 202 |
| POST | `/auth/password-reset` | publico | 204 |
| POST | `/auth/password` | bearer | 204; revoca sesiones |
| POST | `/auth/email` | bearer | 202; doble opt-in |
| POST | `/auth/email/confirm` | publico | 204 |
| GET | `/auth/me` | bearer | `User` |
| GET | `/cards` | publico | `CardSearchResponse` |
| GET | `/cards/search` | publico | `CardSearchResponse` |
| GET | `/cards/random` | publico | `Card[]` |
| GET | `/cards/{id}` | publico | `Card` |
| GET | `/cards/{id}/legalities` | publico | `CardLegality[]` |
| GET | `/cards/{id}/rulings` | publico | `CardRuling[]` |
| GET | `/cards/{id}/printings` | publico | `CardPrintingsResponse` |
| GET | `/cards/{id}/tags` | publico | `PublicCanonicalCardTag[]` (solo tags canónicos `effect`/`public`) |
| GET | `/sets?q=&pageSize=&pageNumber=` | publico | `SetListResponse` |
| GET | `/sets/{id}` | publico | `Set` |
| GET | `/formats`, `/formats/{id}` | publico | `Format` |
| GET | `/formats/{id}/cards` | publico | `CardSearchResponse` |
| GET | `/decks` | publico | `DeckListResponse` |
| GET | `/decks/summaries` | publico | `DeckSummaryListResponse` |
| GET | `/decks/{id}` | publico/dueno | `CompleteDeck` |
| POST | `/decks` | bearer | 201 `Deck` |
| PUT | `/decks/{id}` | dueno/admin | 200 `Deck` |
| DELETE | `/decks/{id}` | dueno/admin | 204 |
| GET | `/decks/{id}/validation` | publico/dueno | `DeckValidation` |
| POST | `/decks/{id}/submit` | dueno/admin | 200 `Deck`; 409 `DECK_NOT_LEGAL` si hay errores |
| POST | `/decks/{id}/review` | admin | 200 `Deck`; 403 si es propio; 409 `DECK_NOT_LEGAL` al aprobar ilegal |
| POST | `/decks/{id}/unpublish` | dueno/admin | 200 `Deck` |
| POST | `/decks/{id}/cards` | dueno/admin | 200 `Deck` |
| POST | `/decks/{id}/cards/move` | dueno/admin | 200 `Deck`; 409 `STALE_DECK_VERSION` si `If-Match` obsoleto |
| PUT | `/decks/{id}/cards/{card_id}?section=&finish=` | dueno/admin | 200 `Deck`; cantidad absoluta; 409 `STALE_DECK_VERSION` |
| DELETE | `/decks/{id}/cards/{card_id}?quantity=&section=&finish=` | dueno/admin | 200 `Deck` |
| POST | `/decks/{id}/duplicate` | lector del mazo | 201 `Deck` |
| POST | `/decks/{id}/import` | dueno/admin | 200 `DeckImportResponse` |
| POST | `/decks/{id}/import-url` | dueno/admin | 200 `DeckImportResponse`; 400 estable de URL; 409 `STALE_DECK_VERSION` |
| POST | `/decks/{id}/share-links` | dueno/admin | 201 `DeckShareLinkCreated` (token/URL solo aqui); `Cache-Control: no-store` |
| GET | `/decks/{id}/share-links` | dueno/admin | 200 `DeckShareLinkListResponse` sin token/URL |
| DELETE | `/decks/{id}/share-links/{link_id}` | dueno/admin | 204 idempotente; 404 `SHARE_LINK_NOT_FOUND` |
| GET | `/shared/decks/{token}` | publico (capacidad) | 200 `SharedDeck` saneado; 404 `SHARE_LINK_NOT_FOUND` |
| POST | `/shared/decks/{token}/copy` | bearer | 201 `Deck` copia privada draft `version=1`; 401/404 |
| PUT | `/decks/{id}/cover` | dueno/admin | 200 `Deck` |
| PUT | `/decks/{id}/companion` | dueno/admin | 200 `Deck`; 404 `CARD_NOT_FOUND` si la carta no existe |
| PUT | `/decks/{id}/folder` | dueno/admin | 200 `Deck` |
| GET | `/folders` | bearer | `Folder[]` |
| POST | `/folders` | bearer | 201 `Folder` |
| PUT | `/folders/{id}` | bearer | 200 `Folder` |
| DELETE | `/folders/{id}` | bearer | 204; 409 si no esta vacia |
| GET | `/users`, `/users/{id}` | admin/self | `User` |
| GET | `/users/{id}/decks` | self/admin | `DeckListResponse` |
| GET | `/collection` | bearer | `CollectionEntryListResponse` |
| POST | `/collection` | bearer | 201/200 `CollectionEntry` |
| PUT | `/collection/{id}` | bearer | 200 `CollectionEntry` |
| DELETE | `/collection/{id}` | bearer | 204 |

## Payloads clave

### `Card`
`id`, `card_name`, `mana_cost`, `cmc`, `color_identity`, `type_line`, `card_type`,
`rarity`, `power`, `toughness`, `loyalty`, `card_text`, `flavor_text`, `image_url`,
`art_crop_url`, `layout`, `set_name`, `set_code`, `released_at`, `collector_number`,
`language`, `oracle_id`, `copies_limit`, `is_obsolete`, `card_faces[]`.

### `CardSearchResponse`
`{ cards: Card[], total_count, page_info }`.
`page_info = { current_page, page_size, total_pages, has_next_page, has_previous_page }`.
`/cards/search` acepta `unique=true` para una impresion por `oracle_id`.
`/cards/search` acepta `colors_match=exact|within` (default `exact`): `within`
exige que la identidad de la carta sea un subconjunto de `colors`; colorless
siempre cumple. Un valor desconocido devuelve `400 INVALID_PARAMETER`.
`/cards/search` interpreta `text_contains` como terminos separados por comas
(AND): cada termino es una subcadena case-insensitive; los espacios forman una
frase (`draw a card`); los terminos vacios se ignoran; maximo 10 terminos
distintos (mas devuelve `400 INVALID_PARAMETER`); `%`, `_` y `\` son literales.
Ejemplo: `text_contains=target player, draw, discard`.
`/cards/search` acepta `commander_only=true` para quedarse solo con cartas que
pueden ser comandante: criaturas legendarias, cartas cuyo texto dice que pueden
ser tu comandante y Backgrounds (solo validas como segundo comandante).

### `SetListResponse`
`{ sets: Set[], total_count, page_info }`.
`GET /sets` acepta `q` (subcadena literal, case-insensitive, sobre nombre o
codigo; `%` y `_` son literales), `pageSize` (1..100, default 20) y `pageNumber`
(default 0). Orden: `released_at DESC NULLS LAST`, `name ASC`, `id ASC`.

### `CardDeck`
`id`, `card_id`, `deck_id`, `quantity`, `section` (`main|sideboard|maybeboard`),
`finish` (`nonfoil|foil|etched`, default `nonfoil`), `card_name`, `mana_cost`,
`cmc`, `type_line`, `card_type`, `rarity`, `power`, `toughness`, `image_url`,
`art_crop_url`, `layout`, `set_code`, `collector_number`, `copies_limit`,
`oracle_id`.
`POST /decks/{id}/cards` acepta `finish` en el cuerpo; `DELETE` lo acepta como
query param. La identidad de fila es `(card_id, section, finish)` y el límite de
copias suma todos los acabados por `oracle_id`.

### `Deck` / `CompleteDeck`
`id`, `version`, `deck_name`, `description`, `format`, `user_id`, `is_private`, `tournament`,
`share_url`, `parent_deck_id`, `folder_id`, `cover_card_id`, `cover_art_crop_url`,
`creation_date`, `last_modification`, `status`
(`draft|pending_review|published`), `commander_card_ids[]`, `companion_card_id`
(nullable, solo lectura), `deck_contents[]` (o
`main_board|side_board|maybe_board` en `CompleteDeck`) y el diagnostico
(`validation_status`, `issue_count`, `issues`). `version` es un entero positivo de solo
lectura que empieza en 1 y sube exactamente una vez por cada escritura exitosa del mazo
(`create` y `duplicate` arrancan en 1; lecturas, `dry_run` y fallos no la cambian).
`companion_card_id` solo cambia con `PUT /decks/{id}/companion`
(`DeckCompanionRequest { card_id }`; `null` lo quita): `PUT /decks/{id}` lo
conserva y `duplicate` lo copia. Cambiarlo es una edicion (pendiente -> draft,
limpia revision, conserva portada/carpeta); un publicado responde
`400 INVALID_DECK_COMPOSITION`; permisos de escritura normales (ajeno privado
404, publico ajeno 403, admin permitido).

### `DeckSummary`
`id`, `user_id`, `owner_username`, `deck_name`, `format`, `folder_id`, `cover_card_id`,
`cover_art_crop_url`, `status`, `is_private`, `creation_date`,
`last_modification`, `main_count`, `sideboard_count`, `maybeboard_count`,
`error_count`, `warning_count`, `validation_status` (`legal|illegal|unknown`,
nullable). Los contadores y el estado se rellenan en colas `pending_review`, con
`GET /decks/summaries?include_validation=true` o cuando se filtra por validacion.
`GET /decks` y `GET /decks/summaries` aceptan ademas `name` (subcadena literal
case-insensitive; `%`, `_` y `\` se escapan), `has_issues` (`true|false`) y
`validation_status` (`legal|illegal|unknown`, invalido -> `400
INVALID_DECK_COMPOSITION`). Los filtros se combinan entre si y con los existentes;
con filtro de validacion se evalua en lote y se pagina despues sin N+1.
Los filtros de validacion (`has_issues` o `validation_status`) evaluan como maximo
1000 mazos visibles tras aplicar `user_id`, `format`, `status` y `name`: hasta 1000
inclusive funciona y pagina con normalidad; si el conjunto visible supera 1000, la
peticion responde `400 INVALID_PARAMETER` con el sobre estandar (`ErrorResponse`)
sin evaluar mas de 1000 mazos. Para evitarlo, refinar los otros filtros (`name`,
`status`, `user_id`, `format`) hasta dejar el conjunto visible en 1000 o menos.

### Editor atomico y concurrencia (D-091)

- `POST /decks/{id}/cards/move` acepta `DeckCardMoveRequest`:
  `{ card_id, from_section, from_finish?, to_section, to_finish?, quantity? }`.
  `from_finish`/`to_finish` por defecto `nonfoil`; `quantity` omitida mueve toda la fila.
  En una sola transaccion mueve/fusiona en la fila destino (tope 9999) y borra el origen si
  queda vacio; conserva `added_at` de las filas implicadas y no toca otras filas, companion,
  portada, carpeta ni comandantes. Misma identidad origen/destino responde
  `400 INVALID_DECK_COMPOSITION` (no es no-op).
- `PUT /decks/{id}/cards/{card_id}?section=main&finish=nonfoil` acepta
  `DeckCardQuantityRequest { quantity }` (1..9999) y fija la cantidad absoluta de esa fila.
  `DELETE` sigue siendo la unica via de borrado. Ambas operaciones validan el limite de
  copias por `oracle_id`, sumando acabados y `main` + `sideboard` e ignorando `maybeboard`;
  al superarlo responden `400 DUPLICATE_CARD_LIMIT_EXCEEDED`.
- `If-Match` es opcional en todas las escrituras de mazo (`PUT /decks/{id}`, `DELETE
  /decks/{id}`, cartas, move, cantidad, portada, companion, carpeta, import, submit, review,
  unpublish). Acepta la version en crudo (`3`), entre comillas (`"3"`), debil (`W/"3"`) o
  `*` (sin comprobar version). Si la version no coincide responde `409
  STALE_DECK_VERSION` sin efectos parciales ni incremento de version. Un valor invalido
  responde `400 INVALID_DECK_COMPOSITION`. Omitir la cabecera mantiene compatibilidad
  last-write-wins; `import` con `dry_run=true` la ignora. El backend serializa escrituras
  concurrentes con lock de fila y compara la version dentro de la transaccion. Nota de
  codegen: el generador OpenAPI actual no expone un parametro de cabecera valido para
  `If-Match`; el cliente frontend debe enviar la cabecera manualmente junto al body/query
  de la escritura (el contrato la documenta en la descripcion global y en cada endpoint).
- Publicado sigue read-only (`400 INVALID_DECK_COMPOSITION`); `pending_review` editado
  vuelve a `draft` y limpia revision; mover a carpeta conserva el estado.
- Errores de negocio en estas rutas son 400/404/409 con `ErrorResponse` estandar, nunca 500.

### Enlaces privados, copia e importacion externa (D-092)

- `POST /decks/{id}/share-links` (dueno/admin; ajeno privado 404, publico ajeno 403;
  funciona en `draft`, `pending_review` y `published`) acepta cuerpo opcional
  `{ expires_in_days? }`. Default 30 dias; rango valido 1..maximo configurado (default
  365); fuera de rango `400 INVALID_SHARE_LINK_DATA`. Respuesta `201`:
  `{ id, token, url, created_at, expires_at }`; `token` es URL-safe CSPRNG de 32 bytes y
  `url` usa `app.private-links.share-base-url` o, si se omite, `<APP_PUBLIC_URL>/shared/decks`.
  El token y la URL solo se devuelven en esta respuesta; la BD guarda solo el SHA-256.
  `Cache-Control: no-store`.
- `GET /decks/{id}/share-links` devuelve `{ links: [{ id, created_at, expires_at,
  revoked_at, active }] }` incluyendo enlaces revocados/caducados para auditoria; nunca
  devuelve token ni URL recuperable.
- `DELETE /decks/{id}/share-links/{link_id}` revoca; `204` tambien si ya estaba revocado.
  Un `link_id` inexistente o de otro mazo responde `404 SHARE_LINK_NOT_FOUND`.
- `GET /shared/decks/{token}` es la unica ruta publica nueva y no requiere bearer. Un token
  activo devuelve una vista de solo lectura `SharedDeck`: `deck_name`, `description`,
  `tournament`, `format`, `format_name`, `owner_username` (solo username publico),
  `cover_card_id`, `cover_art_crop_url`, `commander_card_ids`, `companion_card_id`,
  `main_board`/`side_board`/`maybe_board` de `SharedCard` (`card_id`, `quantity`, `finish`,
  datos de carta/impresion y `oracle_id`) y diagnostico saneado (`validation_status`,
  `issue_count`, `issues` sin `deck_content_id`). No incluye `user_id`, `folder_id`,
  `share_url`, `version`, `parent_deck_id`, `is_private`, `status`, campos de revision,
  ids de fila internos ni datos del owner. Los cambios posteriores del mazo se reflejan
  mientras el enlace siga activo. Token inexistente/caducado/revocado/manipulado o mazo
  eliminado responden siempre `404 SHARE_LINK_NOT_FOUND`; `Cache-Control: no-store`.
- `POST /shared/decks/{token}/copy` requiere bearer (anonimo `401 UNAUTHORIZED`; token
  invalido/caducado/revocado `404 SHARE_LINK_NOT_FOUND`). Cuerpo opcional
  `{ deck_name? }` (default `"Copy of <source name>"`). Crea un mazo nuevo `draft`,
  privado, propiedad del llamante, `version = 1`, con `parent_deck_id =` mazo origen,
  copiando formato, descripcion, torneo, cartas/cantidades/secciones/acabados,
  comandantes, companion y portada (manual si la tenia y la carta sigue en la copia);
  no copia carpeta, `share_url` ni enlaces privados y no modifica el origen. Respuesta `201
  Deck`; `Cache-Control: no-store`. Repetir la copia crea mazos independientes.
- `POST /decks/{id}/import-url` (mismas reglas de auth/owner/admin que `/import`) acepta
  `{ url, mode: merge|replace, dry_run? }` e `If-Match` opcional. Solo se permite `https`
  en hosts allowlisted por `app.private-links.import.allowed-hosts` (default
  `archidekt.com`, `www.archidekt.com`), sin credenciales, puerto 443, DNS con todas sus
  IPs publicas (bloquea loopback, privadas, link-local/metadatos, CGNAT, rangos de
  documentacion, multicast y IPv6 local/mapeada), redirecciones revalidadas una a una con
  maximo configurable (default 3), timeouts de conexion/lectura (default 3s/5s) y tamano
  maximo de respuesta (default 1 MB). El adaptador Archidekt acepta URLs publicas
  `/decks/{id}` o API `/api/decks/{id}` y transforma main/sideboard/commander/companion/
  maybeboard, cantidades, impresiones `(SET) collector` y acabados al texto canonico; el
  resto (busqueda, resolucion, limites, companion, `dry_run`, `merge`/`replace`
  all-or-nothing, `pending_review -> draft`, publicado read-only, version/`If-Match`) es
  exactamente el pipeline de `POST /decks/{id}/import`. `dry_run=true` nunca escribe ni
  incrementa version; un `If-Match` obsoleto en import real responde `409
  STALE_DECK_VERSION` sin fetch. Moxfield/ManaBox y URLs de Archidekt no soportadas
  responden `400 IMPORT_URL_UNSUPPORTED` sin scrapear ni hacer fetch; el fallback es pegar
  la lista en el importador de texto. Codigos 400 estables: `INVALID_IMPORT_URL`,
  `IMPORT_URL_UNSUPPORTED`, `IMPORT_URL_FETCH_FAILED`, `IMPORT_URL_TOO_LARGE`,
  `IMPORT_URL_INVALID_CONTENT`; los codigos del pipeline de importacion se mantienen.
- Rate limit: los endpoints nuevos usan el limitador PostgreSQL/HMAC existente por IP;
  por defecto create 20/h, list 60/h, revoke 30/h, shared read 120/5m, shared copy 20/h,
  import-url 20/h (configurables en `app.security.rate-limit.*`). `429` incluye
  `Retry-After`; si el almacen no esta disponible responden `503` fail-closed. Los tags de
  metricas son el nombre del endpoint, nunca token/URL/IP.
- El campo legado `decks.share_url` no se modifica ni se usa para estos enlaces; `version`
  no se muestra en la vista compartida.

### `DeckImportRequest` / `DeckImportResponse`
Request: `{ text, mode: merge|replace, dry_run? }`. `text` es obligatorio
(maximo 100000 caracteres y 1000 lineas no vacias) y `mode` es obligatorio;
`dry_run` es `false` por defecto. Respuesta: `dry_run`, `summary`
(`lines`, `resolved`, `unresolved`, `ignored`), `issues[]`
(`{ line, text, code, message }`) y `deck` (`CompleteDeck`) solo cuando
`dry_run=false`. Los codigos por linea son `INVALID_LINE`,
`INVALID_QUANTITY`, `QUANTITY_LIMIT`, `CARD_NOT_FOUND`,
`PRINTING_NOT_FOUND`, `TOO_MANY_COMMANDERS`, `COMMANDERS_NOT_ALLOWED`,
`SIDEBOARD_NOT_ALLOWED`, `TOO_MANY_COMPANIONS` y `UNSUPPORTED_SECTION`.
`Companion`/`Compañero` (sin distinguir mayusculas) selecciona el companion:
cantidad obligatoria 1, una sola linea por lista, resolucion igual que las
cartas y nunca crea fila en `card_deck`. `merge` con linea valida lo fija o
reemplaza y sin linea valida conserva el almacenado; `replace` fija el indicado
o lo limpia si no hay seccion, y cualquier issue bloqueante mantiene el
todo-o-nada. `dry_run` calcula el mismo plan y devuelve el mismo resumen e
issues sin escribir. En `dry_run=false` la respuesta incluye `deck`
(`CompleteDeck`) con `companion_card_id` actualizado.

### `CollectionEntry`
`id`, `card_id`, `card_name`, `set_id`, `set_name`, `set_code`, `collector_number`,
`rarity`, `image_url`, `mana_cost`, `cmc`, `type_line`, `finish`, `condition`,
`language`, `quantity`, `updated_at`. Cantidad maxima por fila 9999. `GET /collection`
acepta `search` (subcadena literal case-insensitive; `%`, `_` y `\` se escapan),
`set`, `rarity`, `finish`, `condition`, `language`, `sort`
(`name|set|rarity|quantity|updated_at`) y `direction` (`asc|desc`); un filtro invalido o
un `set` inexistente responde `400 INVALID_COLLECTION_DATA` con el sobre estandar.
`updated_at` se serializa como instante ISO-8601 UTC con `Z` en `GET`, `POST` y `PUT`.
Todas las respuestas de `/collection` llevan `Cache-Control: no-store`.

### `Folder`
`id`, `user_id`, `parent_id`, `name`, `creation_date`, `last_modification`.
`parent_id` nulo es raiz; solo se permite un nivel de anidamiento.

### `ErrorResponse`
`{ error, message, status, path, timestamp }`.

## Codigos de error

| Codigo | HTTP | Cuando |
|---|---|---|
| `CARD_NOT_FOUND` | 404 | Carta inexistente |
| `SET_NOT_FOUND` | 404 | Set inexistente |
| `FORMAT_NOT_FOUND` | 404 | Formato inexistente |
| `DECK_NOT_FOUND` | 404 | Mazo inexistente u oculto |
| `DECK_NOT_LEGAL` | 409 | Publicar con errores bloqueantes |
| `STALE_DECK_VERSION` | 409 | `If-Match` obsoleto en una escritura de mazo; no escribe ni incrementa `version` |
| `SHARE_LINK_NOT_FOUND` | 404 | Token de enlace inexistente/caducado/revocado/mazo ausente o link de otro mazo |
| `INVALID_SHARE_LINK_DATA` | 400 | `expires_in_days` fuera de rango |
| `INVALID_IMPORT_URL` | 400 | URL invalida, no HTTPS, credenciales, puerto no permitido, host no allowlisted o IP privada/peligrosa |
| `IMPORT_URL_UNSUPPORTED` | 400 | Fuente no soportada (Moxfield/ManaBox u otra) o URL de Archidekt no reconocida; usar importador de texto |
| `IMPORT_URL_FETCH_FAILED` | 400 | Fallo de red/DNS/timeout/redireccion no valida/HTTP no 2xx |
| `IMPORT_URL_TOO_LARGE` | 400 | Respuesta externa supera el tamano maximo |
| `IMPORT_URL_INVALID_CONTENT` | 400 | Payload Archidekt invalido o sin cartas importables |
| `INVALID_DECK_COMPOSITION` | 400 | Seccion/cantidad/carta invalida, `If-Match` invalido, copia/misma fila o mazo publicado |
| `NOT_FOUND` | 404 | Ruta inexistente, incluida `/shared/decks/` sin token |
| `INVALID_IMPORT_TEXT` | 400 | Texto vacio, demasiado largo o con demasiadas lineas |
| `DECK_TOO_LARGE` | 400 | Mas de 250 filas importadas en un tablero |
| `IMPORT_HAS_UNRESOLVED` | 400 | `replace` con cualquier issue bloqueante (parseo, resolucion, composicion o limite); no escribe |
| `DUPLICATE_CARD_LIMIT_EXCEEDED` | 400 | Limite de copias (tambien en move y cantidad absoluta) |
| `FORMAT_VIOLATION` | 400 | Regla de formato |
| `COLLECTION_ENTRY_NOT_FOUND` | 404 | Fila de coleccion ajena/inexistente |
| `INVALID_COLLECTION_DATA` | 400 | Filtros/payload de coleccion |
| `COLLECTION_QUANTITY_LIMIT` | 400 | Supera 9999 |
| `FOLDER_NOT_FOUND` | 404 | Carpeta inexistente o de otro usuario |
| `INVALID_FOLDER_DATA` | 400 | Nombre invalido o mas de dos niveles |
| `FOLDER_NAME_CONFLICT` | 409 | Nombre repetido en el mismo nivel |
| `FOLDER_NOT_EMPTY` | 409 | La carpeta tiene mazos o subcarpetas |
| `TAG_NOT_FOUND`, `CARD_TAG_NOT_FOUND` | 404 | Tag inexistente |
| `CARD_TAG_EXISTS` | 409 | Tag duplicado |
| `INVALID_CARD_TAG` | 400 | Payload de tag |
| `CANONICAL_CARD_TAG_NOT_FOUND`, `CANONICAL_CARD_TAG_PROPOSAL_NOT_FOUND`, `CANONICAL_CARD_TAG_ASSIGNMENT_NOT_FOUND` | 404 | Recurso canónico inexistente |
| `INVALID_CANONICAL_CARD_TAG` | 400 | Payload/filtro canónico inválido |
| `CANONICAL_CARD_TAG_CONFLICT`, `CANONICAL_CARD_TAG_KEY_EXISTS` | 409 | Estado/tag key canónico incompatible o duplicado |
| `USER_NOT_FOUND` | 404 | Usuario inexistente |
| `LAST_ADMIN_CANNOT_BE_DELETED` | 409 | Eliminar el ultimo administrador |
| `INVALID_CREDENTIALS` | 401 | Login incorrecto |
| `INVALID_REFRESH_TOKEN` | 401 | Refresh invalido |
| `INVALID_CURRENT_PASSWORD` | 400 | Cambio de credenciales |
| `EMAIL_NOT_VERIFIED`, `ACCOUNT_DISABLED` | 403 | Cuenta no usable |
| `USER_ALREADY_EXISTS` | 409 | Registro duplicado |
| `RATE_LIMIT_EXCEEDED` | 429 | Incluye `Retry-After` |
| `UNAUTHORIZED` | 401 | Falta token |
| `FORBIDDEN` | 403 | Token valido sin permiso |
| `INVALID_USER_DATA` | 400 | Payload de usuario |
| `INVALID_REQUEST_BODY` | 400 | JSON invalido |
| `MISSING_REQUEST_PARAMETER` | 400 | Falta un parametro requerido |
| `MISSING_REQUEST_PART` | 400 | Falta una parte requerida del request |
| `INVALID_PARAMETER_TYPE` | 400 | Tipo de parametro incorrecto |
| `INVALID_PARAMETER` | 400 | Parametro/filtro invalido; incluye superar 1000 mazos visibles con filtros de validacion de mazos (`has_issues`/`validation_status`) |
| `VALIDATION_ERROR` | 400 | Validacion de argumentos fallida |
| `METHOD_NOT_ALLOWED` | 405 | Metodo HTTP no soportado para la ruta |
| `NOT_ACCEPTABLE` | 406 | Tipo de respuesta no aceptado |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | Tipo de contenido no soportado |
| `CONSTRAINT_VIOLATION` | 400 | FK/UNIQUE/CHECK |
| `DATA_INTEGRITY_VIOLATION` | 409 | Conflicto de integridad |
| `INTERNAL_SERVER_ERROR` | 500 | Error no esperado |

## Fase 16 implementada - notas

- Duplicar mazo copia formato, descripcion, torneo, cartas y comandantes; el
  duplicado es privado, borrador y con `parent_deck_id` al origen. Cuerpo
  opcional `DeckCopyRequest { deck_name? }`.
- Las carpetas son privadas, de dos niveles, y no afectan publicacion. Borrar
  una carpeta no borra mazos: se rechaza si no esta vacia.
- La portada es derivada (ultima carta no tierra de `main`, si no la primera) y
  se guarda en `decks.cover_card_id`; `art_crop_url` viaja en `Card` y `CardDeck`.
- `PUT /decks/{id}/cover` cuenta como edicion: en `pending_review` devuelve el
  mazo a `draft` y limpia el envio; en `published` responde `400`. Mover a
  carpeta no cambia el estado (D-077).
- La importacion solo cambia el contenido del mazo: no renombra, no cambia
  formato, descripcion ni carpeta. Un mazo publicado sigue siendo inmutable.
  `merge` conserva las filas y suma por `(card_id, section, finish)`; `replace`
  sustituye todo y no escribe si hay cualquier issue bloqueante (todo-o-nada).
  `dry_run` calcula el mismo plan que la aplicacion, incluidos los limites de
  cantidad contra las filas existentes, y nunca persiste. La resolucion
  es exacta por nombre ingles (nombre completo o cara frontal), incluye
  obsoletas; `(SET) numero` exige esa impresion y un nombre sin set/collector
  usa la impresion representativa mas reciente. Los comandantes solo se aceptan
  si el formato los requiere, maximo dos, cantidad 1 y deduplicados;
  `sideboard` se rechaza en Commander y `maybeboard` siempre vale. El texto de
  la lista nunca se registra en logs.
- Enlaces privados, vista compartida saneada, copia autenticada e importación por URL
  están implementados en Fase 19 (D-092/D-094); ver la sección de enlaces privados.

## Tags canónicos implementados

- `V26` crea almacenamiento canónico separado del legado (`tags` y `card_tag`): tags,
  claves/aliases únicos, asignaciones, propuestas y auditoría. `V27` añade evidencia Tagger
  versionada y mapeos revocables; `V28` unifica la etiqueta en inglés (`label`) y elimina
  `label_es`/`label_en`; `V29` añade snapshots, ejecuciones, recomendaciones y huecos de
  vocabulario con revisión admin.
- `/admin/card-tags/**` gestiona vocabulario, aliases/fusiones, propuestas, asignaciones,
  auditoría, evidencia Tagger, ejecuciones/recomendaciones y huecos de vocabulario; todas
  las operaciones requieren `ROLE_ADMIN`. Asignaciones se comparten por `oracle_id`; cuando
  falta, usan `card_id`. Las correcciones de admin se guardan como `source=admin` y
  `is_locked=true`; aprobar una recomendación promueve una asignación canónica.
- **Cambio de compatibilidad:** `GET /cards/{id}/tags` devuelve `PublicCanonicalCardTag[]`
  con `tag_id`, `key`, `label` (etiqueta canónica única en inglés) e `intensity`. Ya no
  devuelve `CardTag[]` (`source`, `confidence`, `model_version`); el payload público solo
  incluye asignaciones de tags activos `effect` y `public`. Los clientes que leían campos
  internos del payload deben migrar.
- Se conservan las tablas, operaciones de escritura y DTOs legacy; no se copian sus filas
  al vocabulario canónico. No hay vocabulario inicial ni agente/LLM ejecutado; el cliente
  del pipeline está desactivado por defecto.

## Companion (D-083)

- `PUT /decks/{id}/companion` acepta `{ card_id }` o `{ card_id: null }` y
  responde `200 Deck`; una carta inexistente responde `404 CARD_NOT_FOUND`.
  El backend acepta companions legales en cualquier formato; la UI decide en
  qué formatos mostrar el selector.
- La validación emite `COMPANION_RULE_VIOLATION` para carta inexistente, falta
  de habilidad `Companion`, legalidad `banned`/`not_legal`, carta presente en el
  mazo por `oracle_id`, identidad de color fuera del comandante en Commander y
  reglas oficiales de los diez companions. La falta de fila de legalidad del
  companion usa el warning existente `LEGALITY_UNKNOWN`.
- Un companion válido no cuenta como fila del mazo ni suma copias, tamaño o
  secciones. Los borradores pueden guardar companions ilegales: el diagnóstico
  lo reporta y solo bloquea publicar.
- Reglas oficiales: Lurrus, Obosh, Gyruda, Keruga, Kaheera, Jegantha, Zirda,
  Umori y Yorion; Lutri exige nombres únicos de instantáneos/conjuros y está
  prohibido como companion en Commander. Yorion exige `min_deck_size + 20`; si
  el formato tiene `max_deck_size` menor (Commander exacto de 100), la
  combinación es ilegal y se reporta `COMPANION_RULE_VIOLATION`.
- Importación: `Companion` y `Compañero` dejan de ser sección no soportada.
  Códigos estables nuevos: `TOO_MANY_COMPANIONS`; cantidad distinta de 1 usa
  `INVALID_QUANTITY`; nombres/impresiones sin resolver usan
  `CARD_NOT_FOUND`/`PRINTING_NOT_FOUND`. La sección no consume el límite de
  250 filas por tablero.
