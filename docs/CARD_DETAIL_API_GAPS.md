# Ficha de carta: huecos de API y cambios necesarios

- **Fecha:** 2026-11-20
- **Estado:** implementado (2026-12-03, D-055). Ver §8 para el contrato final.
- **Relacionado:** `docs/DECISION_LOG.md` (D-053), `docs/mockups/frontend-v1.html`,
  `src/main/resources/api/openapi.yml`, `src/main/resources/db/migration/V1__baseline_schema.sql`

## 1. Para qué existe

La maqueta de la ficha de carta ya muestra imagen, reglas, legalidades, impresión actual y
rulings. Esa información se ha construido con datos locales de Scryfall
(`docs/mockups/cards-data.js`), no con el API real.

El contrato actual permite pintar la cabecera de la ficha, pero no las tres secciones que
justifican abrirla. Este documento fija qué falta, qué forma debería tener y cómo saber que
está terminado. No propone cambios de esquema: las tablas y columnas ya existen.

## 2. Qué devolvía el API antes de D-055

`GET /cards/{id}` devuelve `Card` con:

- Identidad y presentación: `id`, `card_name`, `mana_cost`, `cmc`, `color_identity`,
  `type_line`, `power`, `toughness`, `image_url`, `collector_number`, `rarity`,
  `language`.
- Texto: `card_text`, `flavor_text`.
- Relaciones: `card_set` como **id numérico**, sin nombre ni código de set.
- No devuelve `oracle_id`.

No existen endpoints públicos para:

- Legalidades por formato.
- Rulings.
- Impresiones/printings de la misma carta.

`GET /sets/{id}` solo devuelve `id` y `name`; el esquema `Set` tampoco expone `code` ni
`released_at`, aunque la tabla `sets` sí los guarda.

Además, `Card` no expone `card_faces`. Las cartas split/Room tienen `card_text` vacío y su
texto vive en las caras (`card_faces`), así que la ficha no puede pintar sus reglas sin ese
dato. El ejemplo de 32 rulings usado en la maqueta (`Ticket Booth // Tunnel of Hate`) es
precisamente una carta de este tipo.

## 3. Cambios necesarios

### 3.1 Ampliar `Card` con identidad de oracle y set

**Por qué:** la ficha necesita agrupar impresiones y mostrar el set sin una petición extra
por carta. `oracle_id` es la identidad correcta para reprints; el nombre no sirve para
deduplicar.

Añadir a `Card`:

| Campo | Tipo | Notas |
|---|---|---|
| `oracle_id` | string (uuid) | nullable si el import no lo tiene |
| `set_name` | string | procedente de `sets.name` |
| `set_code` | string | procedente de `sets.code` |
| `released_at` | string (date) | procedente de `sets.released_at` |

Alternativa aceptable: un objeto anidado `set: { id, name, code, released_at }`. Si se
elige, actualizar `CardMapper` y los tests de contrato; no duplicar ambos formatos.

`card_set` puede mantenerse por compatibilidad, pero el frontend no debería necesitar dos
llamadas para pintar “Magic 2010 · M10 #146”.

### 3.2 Legalidades

**Endpoint propuesto:** `GET /cards/{id}/legalities`

Respuesta:

```json
[
  { "format_id": 1, "format_name": "Standard", "status": "not_legal" },
  { "format_id": 2, "format_name": "Commander", "status": "legal" }
]
```

- `status` debe ser uno de `legal`, `not_legal`, `restricted`, `banned` (ya existe el
  `CHECK` en `card_legality`).
- Orden estable por `format_name` o por un `display_order` si se añade más adelante.
- Si no hay filas, devolver `[]`, no `404`.
- Lectura pública, igual que `/cards/**`.

**Decisión pendiente:** `card_legality` está keyed por `card_id` (printing), pero la
legalidad es una propiedad de la carta, no de la impresión. Confirmar si el importador
duplica filas por printing o si conviene migrar la clave a `oracle_id`. No cambiar el
esquema sin comprobar los datos importados y el impacto en `CardLegalityRepository`.

### 3.3 Rulings

**Endpoint propuesto:** `GET /cards/{id}/rulings`

Respuesta:

```json
[
  {
    "published_at": "2020-11-10",
    "source": "scryfall",
    "comment": "If you don't have a commander, Arcane Signet's ability produces no mana."
  }
]
```

- Los rulings están keyed por `oracle_id`; el endpoint recibe `id` de printing y resuelve
  el oracle internamente. Así la ficha de cualquier impresión muestra los mismos rulings.
- Orden descendente por `published_at`; si hay empate, por `source` y `comment` para que la
  respuesta sea determinista.
- Si no hay rulings, `[]`.
- No hace falta paginar: el volumen por carta es bajo. Si se quiere límite, documentarlo y
  aplicar un máximo razonable (por ejemplo 50).

### 3.4 Impresiones / sets

**Endpoint propuesto:** `GET /cards/{id}/printings?pagesize=20&pagenumber=0`

Respuesta paginada, con el mismo envoltorio que se acuerde para `/cards` (ver 4.1):

```json
{
  "items": [
    {
      "id": 123,
      "set_id": 7,
      "set_name": "Magic 2010",
      "set_code": "M10",
      "collector_number": "146",
      "released_at": "2009-07-17",
      "rarity": "common",
      "image_url": "https://..."
    }
  ],
  "total_count": 31,
  "page_info": {
    "current_page": 0,
    "page_size": 20,
    "total_pages": 2,
    "has_next_page": true,
    "has_previous_page": false
  }
}
```

- Agrupar por `cards.oracle_id`, ordenar por `sets.released_at DESC` y luego por
  `collector_number`.
- Excluir la impresión actual de la lista o marcarla con `is_current`; el frontend necesita
  saber cuál está abierta para no duplicarla.
- Si `oracle_id` es `NULL`, devolver solo la impresión actual.
- Lectura pública. No permitir escritura: los sets y cartas son de solo lectura (D-039).

### 3.5 Caras de carta

**Por qué:** las cartas split/Room y las de doble cara no tienen un `card_text` único; su
texto vive en cada cara. `Ticket Booth // Tunnel of Hate` tiene `oracle_text = null` y dos
caras con reglas distintas. Sin `card_faces`, la ficha muestra una carta vacía.

Añadir a `Card`:

```json
"card_faces": [
  {
    "name": "Ticket Booth",
    "mana_cost": "{2}{R}",
    "type_line": "Enchantment — Room",
    "oracle_text": "When you unlock this door, manifest dread. ...",
    "power": null,
    "toughness": null
  }
]
```

- Devolver `[]` para cartas normales, no `null`.
- Mantener `card_text` como resumen/concatenación si el importador ya lo rellena; el
  frontend debe preferir `card_faces` cuando existan.
- Los rulings siguen siendo de la carta completa (`oracle_id`), no de la cara.

### 3.6 Precio (opcional, no bloqueante)

`cards` ya guarda `usd`, `usd_foil`, `eur`, `tix` y `price_observed_at`, pero `Card` no los
expone. No es necesario para la ficha acordada. Si se añade, hacerlo con una decisión de
producto aparte y mostrar la fecha de observación; un precio sin fecha envejece mal.

## 4. Huecos relacionados que afectan a la misma pantalla

### 4.1 Paginación uniforme

**Resuelto.** `/cards`, `/cards/search` y `/formats/{id}/cards` devuelven
`CardSearchResponse` (`cards`, `total_count`, `page_info`); `/decks` y
`/users/{id}/decks` devuelven `DeckListResponse` (`decks`, `total_count`, `page_info`).
`page_info` usa `current_page`, `page_size`, `total_pages`, `has_next_page` y
`has_previous_page`.

### 4.2 Filtro de color

**Resuelto.** `CardRepositoryImpl` compara el conjunto exacto de identidad: normaliza
`colors` a mayúsculas, descarta duplicados y exige la misma longitud más cada color
presente. `WU` y `UW` devuelven lo mismo y `W` ya no coincide con `WU`.

### 4.3 Contenido de `CardDeck`

**Resuelto.** `CardDeck` incluye `card_name`, `mana_cost`, `cmc`, `type_line`,
`card_type`, `rarity`, `power`, `toughness`, `image_url`, `set_code`,
`collector_number`, `copies_limit` y `oracle_id`, cargados en lote por mazo.

## 5. Criterios de aceptación

- `ContractConformanceTest` sigue pasando: cada operación nueva tiene override explícito y
  controlador.
- Tests de integración con PostgreSQL/Testcontainers para:
  - carta con legalidades y sin rulings → arrays correctos;
  - carta sin legalidades ni rulings → `[]`, no error;
  - impresiones agrupadas por `oracle_id`, ordenadas y paginadas;
  - `404` para id inexistente.
- Sin N+1: una consulta por legalidades, una por rulings y una por página de impresiones.
- Campos nuevos documentados en `openapi.yml`; DTOs generados y mapeados en
  `contract/mapper` sin romper `SchemaValidationIntegrationTest`.
- Sin migración nueva: el esquema actual ya contiene `card_legality`, `card_rulings`,
  `cards.oracle_id` y `sets.code/released_at`.

## 6. Qué NO cambia

- Las cartas y sets siguen siendo de solo lectura por HTTP (D-039).
- No se introduce escritura de legalidades ni rulings desde el frontend; los llena el
  importador.
- La ficha no crea mazos. “Añadir a mazo” solo aparece si el usuario ya tiene mazos y
  reutiliza el endpoint de deck contents que se defina en 4.3.
- La maqueta puede seguir usando `docs/mockups/cards-data.js`; es un artefacto local, no
  una fuente de datos de producción.

## 7. Seguimiento de frontend

- La maqueta abre la ficha con `showModal()` y no actualiza la URL. En producción falta la
  ruta de modal, el `pushState`/`popstate` y la carga directa como página.
- `cards-data.js` debe sustituirse por las llamadas a los endpoints anteriores; no se debe
  publicar un catálogo estático de 12 cartas.
- El selector “Añadir a mazo” solo ofrece mazos en `draft`. Los publicados se excluyen para
  no revertir silenciosamente un mazo público a borrador (D-001); si el usuario quiere
  editarlo, lo hace desde el editor con confirmación.
- La acción de añadir ya tiene endpoint (`POST /decks/{id}/cards`); no hace falta inventar
  uno nuevo. El frontend necesita listar los borradores del usuario autenticado
  (`GET /decks?user_id=...&status=draft`) y refrescar la lista del mazo tras añadir.
- Si el usuario no tiene ningún borrador, el pie de “Añadir a mazo” no se renderiza. No se
  muestra “Crear mazo” desde el catálogo.
- Rulings: el endpoint devuelve la lista completa. La ficha usa una pestaña “Rulings (N)”
  solo cuando N > 0; dentro muestra la lista completa con scroll, no una vista previa de 3.
  Si N = 0 no hay pestaña ni barra de tabs. Hay cartas con 32 rulings, así que la UI no debe
  asumir un máximo de 4.
- Impresiones: `Lightning Bolt` tiene 69 impresiones. La ficha muestra la actual, cuatro
  recientes y un mosaico `+N`; debajo de cada miniatura van código, número y nombre del set.
  El mosaico abre un selector dentro del mismo diálogo con búsqueda por set o código.
  Elegir una actualiza la imagen grande sin navegar. La API debe paginar y devolver
  `image_url` por impresión.
- Legalidades: el estado no puede depender solo del color. La UI usa icono + texto
  (`✓ Legal`, `– No legal`, `⊘ Baneada`, `! Restringida`), además del tinte sutil.


## 8. Implementacion final (D-055)

### 8.1 Contrato de `Card`

`GET /cards/{id}` devuelve, ademas de los campos anteriores:

- `oracle_id` (uuid nullable)
- `set_name`, `set_code`, `released_at` (planos, sin objeto anidado)
- `card_faces` (array, `[]` para cartas normales)

`contract/mapper/CardMapper` mapea `card_faces` desde `card_faces` y calcula
`image_url` de cada cara desde `image_uris.normal`. `CardServiceImpl` carga caras, sets
y padres en lote para no introducir N+1.

### 8.2 Endpoints nuevos

Todos son publicos (`security: []`), de solo lectura y anotados con
`@RequestParam(name = "...")` en cada override.

| Endpoint | Respuesta | Sin datos | Carta inexistente |
|---|---|---|---|
| `GET /cards/{id}/legalities` | `CardLegality[]` ordenado por nombre de formato | `[]` | `404 CARD_NOT_FOUND` |
| `GET /cards/{id}/rulings` | `CardRuling[]` por `oracle_id`, fecha descendente | `[]` | `404 CARD_NOT_FOUND` |
| `GET /cards/{id}/printings?pagesize&pagenumber` | `CardPrintingsResponse` | pagina vacia | `404 CARD_NOT_FOUND` |

`GET /cards/{id}/legalities` resuelve el nombre del formato con `JOIN FETCH`.
`GET /cards/{id}/rulings` usa el `oracle_id` de la impresion; si es `NULL` devuelve
`[]`. `GET /cards/{id}/printings` agrupa por `oracle_id`, ordena por
`released_at DESC NULLS LAST` y `collector_number`, marca `is_current` y conserva la
impresion actual aunque este obsoleta.

### 8.3 Sets

`GET /sets` y `GET /sets/{id}` exponen `code` y `released_at`. El listado se ordena por
`released_at DESC NULLS LAST, name ASC` mediante `SetRepository.findAllOrdered`.

### 8.4 Envoltorios y colores

`/cards`, `/cards/search` y `/formats/{id}/cards` usan `CardSearchResponse`; `/decks` y
`/users/{id}/decks` usan `DeckListResponse`. El filtro `colors` compara conjuntos exactos
y es independiente del orden. `CardDeck` lleva el resumen de carta y se rellena con
consultas en lote (filas, cartas, sets y comandantes) por pagina de mazos, sin N+1.

### 8.5 Verificacion

- `generate-sources` + `compile` + `ContractConformanceTest`.
- Tests unitarios de controladores, servicios y mappers para legalities, rulings,
  printings, envoltorios y `CardDeck`.
- Tests de integracion con PostgreSQL/Testcontainers para orden de impresiones, `404`,
  arrays vacios y filtro de color exacto.
- Sin migracion nueva; `SchemaValidationIntegrationTest` sigue siendo la puerta de deriva.