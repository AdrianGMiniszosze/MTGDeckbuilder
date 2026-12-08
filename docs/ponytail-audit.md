# Auditoría ponytail — repo completo

- **Fecha:** 2026-12-08
- **Alcance:** `src/main`, `src/test`, `frontend/`, `pom.xml`, `package.json`, CI, `infra` y documentación.
- **Estado:** informe de solo lectura. No se ha tocado código.
- **Cómo se midió:** lectura de los flujos principales, `git status` y `git log`, ejecución del job
  unitario (`848 tests`, 0 fallos, ~25 s), `npm test` (`44 tests` verdes), `npm run typecheck`,
  `jacoco:report jacoco:check` con el `exec` actual y revisión de los archivos de test podados en
  el commit `834259f` (D-067).

## Qué hace este repo

Una API Spring Boot para consultar el catálogo de cartas de Magic importado de Scryfall, construir
mazos con reglas reales (copias, legalidad, comandante, companion), llevar una colección privada y
autenticar usuarios con JWT corto y refresh rotado. Al lado hay una SPA React 19 tipada contra el
mismo contrato OpenAPI, todavía a medias: portada, ficha de carta y cuenta hechas; explorador,
mazos y colección pendientes. El importador es una CLI aparte que carga el catálogo completo.

**Carga asumida:** pocas réplicas de la API detrás de un proxy, decenas o pocos cientos de lectores
concurrentes sobre un catálogo de 30 000–120 000 impresiones, y una ejecución del importador por
actualización de datos. No es una red social: el pico peligroso es la búsqueda pública y una única
petición mal formada.

## Índice por los tres bloques que pediste

| Bloque | Hallazgos |
|---|---|
| 1. Código muerto, `.tsx` sin usar, dependencias y archivos borrables | 12, 13, 19, 20 |
| 2. Sobre-ingeniería y abstracciones innecesarias | 12, 14, 18 |
| 3. Bugs latentes, rutas lentas y riesgo sin tests | 1–11, 15–18 |

No hay ningún `.tsx` sin importar: todos los componentes y páginas se importan desde `main.tsx`,
`App.tsx` o una página. Lo muerto en el frontend son módulos `.ts` (hallazgo 13).

---

# Must fix

## 1. El frontend no compila y la portada se cae

(`frontend/src/api/sets.ts:L10-14`, `frontend/src/pages/LandingPage.tsx:L82-85,L130,L205-217`)

- **Qué es:** el commit `93d3418` cambió `GET /sets` de un array a `SetListResponse`
  (`{ sets, total_count, page_info }`) y regeneró `schema.d.ts`, pero no actualizó el consumidor.
- **Problema:** `npm run typecheck` falla con `TS2322` en `sets.ts:L11`, así que `npm run build` y el
  job `frontend` de CI fallarían. En ejecución, `sets.data` es un objeto y `LandingPage` hace
  `recentSets.length` y `recentSets.map(...)`: la portada lanza `TypeError` en cuanto responde
  `/sets` y `AppErrorBoundary` sustituye toda la app por la pantalla de error. `npm test` no lo
  detecta porque Vitest no comprueba tipos.
- **Arreglo:** `listSets` devuelve `SetListResponse` (o desenvuelve `.sets`) y la portada usa
  `sets.data?.sets ?? []`. Dos líneas; añade el caso a la suite de contrato del frontend.
- **Si no:** nadie puede abrir la portada y CI no puede fusionar ningún PR.

## 2. Paginación y `count` sin límites: 500 y memoria sin techo

(`contract/DeckController.java:L50-51,L70-71`, `contract/UserController.java:L42-43,L105-106`,
`contract/TagController.java:L25`, `contract/CardController.java:L295`)

- **Qué es:** `/cards` y `/sets` validan el tamaño con `PaginationConfig` (1–100), pero el resto pasa
  el valor del cliente directamente a `PageRequest.of(...)` o a un `LIMIT`.
- **Problema:** `GET /decks?pagesize=0` o `pagenumber=-1` lanzan `IllegalArgumentException` y
  devuelven **500**. `GET /decks?pagesize=2000000000` es público y carga en memoria la página entera
  y, con `withCards`, todas las filas de `card_deck` y sus cartas: una petición puede tumbar la
  réplica. `GET /cards/random?count=1000000` hace `ORDER BY RANDOM()` sobre todo el catálogo y
  devuelve un millón de DTOs; `count=-1` rompe el `LIMIT` de PostgreSQL.
- **Arreglo:** usar el `PaginationConfig` que ya existe en esos controladores y acotar `count` en
  `/cards/random` (por ejemplo 1–50). Rechazar `pagesize < 1` con 400 en vez de dejar que reviente.
- **Si no:** un visitante anónimo puede provocar un 500 o agotar la memoria sin autenticarse.

## 3. Toda búsqueda y el menú «Mazos» acaban en una pantalla «próximamente»

(`frontend/src/App.tsx:L20-39`, `LandingPage.tsx:L118-122`, `GlobalSearch.tsx:L102-107`,
`CardSearchCombobox.tsx:L322`)

- **Qué es:** `/explore` y `/decks` siguen renderizando `PlaceholderPage`. El contrato y el backend
  del explorador y de la biblioteca de mazos ya existen.
- **Problema:** enviar el buscador de la portada o del diálogo global navega a `/explore?name=…`,
  «Ver los N resultados» y los enlaces de set también, y el elemento «Mazos» del menú a `/decks`.
  Todos muestran «pendiente fase 15.3/16». El usuario solo puede llegar a una carta concreta por una
  sugerencia o por «carta aleatoria»; no puede ver una lista de resultados ni sus mazos.
- **Arreglo:** construir el explorador y «Mis mazos» (el plan ya está en `frontend/PLAN.md`) antes de
  rehacer el resto, o hasta entonces redirigir esos enlaces a una vista que funcione.
- **Si no:** la mitad del producto es un callejón sin salida y la nueva UI nace rota.

## 4. El filtro `keywords` se acepta y se ignora

(`contract/CardController.java:L218,L251`, `infrastructure/implement/CardRepositoryImpl.java:L119-225,L314-460`)

- **Qué es:** `/cards/search` documenta `keywords` («Search by keywords (comma-separated)») y lo copia
  a `CardSearchCriteria`, pero ni la consulta Criteria ni la nativa leen `getKeywords()`.
- **Problema:** `GET /cards/search?keywords=flying` devuelve cartas sin volar, sin avisar. Un filtro
  que no filtra es peor que un 400: el usuario cree que el resultado es correcto.
- **Arreglo:** implementarlo contra `card_keywords` (ya se importa) con un `EXISTS`/`LIKE`, o quitarlo
  del spec y del controlador. No dejarlo a medias.
- **Si no:** resultados silenciosamente erróneos en el catálogo público.

## 5. El email no se normaliza: cuentas duplicadas y login/reset que fallan

(`application/implement/UserServiceImpl.java:L77-92`, `infrastructure/UserRepository.java:L11-16`,
`db/migration/V1__baseline_schema.sql:L26`)

- **Qué es:** `users.email` es `TEXT UNIQUE`, y PostgreSQL compara mayúsculas y minúsculas. El alta y
  el login usan el valor tal cual llega.
- **Problema:** `Alice@Example.com` y `alice@example.com` se consideran direcciones distintas: se
  pueden crear dos cuentas y el `UNIQUE` no lo impide. Además, quien se registró con mayúsculas y
  escribe el email en minúsculas recibe `401` al entrar, y `POST /auth/password-reset/request` no
  envía nada. Lo mismo con `username` (`Bob` y `bob` conviven).
- **Arreglo:** normalizar `email.trim().toLowerCase(Locale.ROOT)` al crear, actualizar, cambiar y
  buscar (login/reset), y añadir una migración con `CREATE UNIQUE INDEX users_email_lower ON
  users (lower(email))`. Hacer lo mismo con el username o documentar que es sensible a mayúsculas.
- **Si no:** identidades duplicadas y un fallo de soporte difícil de explicar.

---

# Should fix

## 6. La búsqueda de cartas escanea la tabla entera en cada tecla

(`infrastructure/implement/CardRepositoryImpl.java:L126-129,L324-327`, `V1__baseline_schema.sql:L271`,
`components/CardSearchCombobox.tsx:L165-171`)

- **Qué es:** el nombre se filtra con `LOWER(card_name) LIKE '%término%'`, y el índice existente es
  un B-tree sobre `card_name` (no sobre `lower()` y no sirve con comodín inicial). El combobox lanza
  además una segunda consulta «palabra completa» por término.
- **Problema:** con 100 000 impresiones, cada pulsación (tras 220 ms) recorre y ordena el catálogo
  completo, dos veces, para cada visitante anónimo. Es la ruta más caliente del producto y no usa
  ningún índice.
- **Arreglo:** `CREATE EXTENSION pg_trgm` + índice GIN `ON cards USING gin (lower(card_name)
  gin_trgm_ops)` en una migración, y dejar el `LIKE` como está. Alternativa más barata: prefijo
  (`LIKE 'término%'`), que sí usa un índice.
- **Si no:** la búsqueda será el primer cuello de botella y empeora linealmente con el catálogo.

## 7. «Carta aleatoria» ordena todo el catálogo para devolver una fila

(`CardRepositoryImpl.java:L267-307`, `LandingPage.tsx:L89-104`)

- **Qué es:** `SELECT ... FROM cards WHERE is_obsolete = false ORDER BY RANDOM() LIMIT ?`.
- **Problema:** `ORDER BY RANDOM()` calcula un número aleatorio por fila y ordena todo el resultado;
  no puede usar índice. La portada lo llama en cada visita (hasta dos veces si no hay míticas) y el
  botón «aleatoria» una vez más. Con 100 000 filas son decenas de milisegundos de CPU por visita
  anónima.
- **Arreglo:** elegir un `id` al azar en un rango (`random() * max(id)`, avanzando al siguiente no
  obsoleto) o `TABLESAMPLE SYSTEM_ROWS` con reintento. El `count ≤ 50` del hallazgo 2 evita el peor caso.
- **Si no:** coste fijo alto en la página más visitada y en cada clic del botón.

## 8. Se aceptan cantidades de carta sin techo y el entero desborda

(`application/implement/DeckServiceImpl.java:L299-337`, `V1__baseline_schema.sql:L227`)

- **Qué es:** `card_deck.quantity` solo exige `> 0`; `addCard` suma `quantity` a lo existente sin
  límite. El frontend limita a 99, la API no.
- **Problema:** `POST /decks/1/cards {"card_id":1,"quantity":2000000000}` se guarda. Al añadir una
  copia más, `quantity + 1` desborda a negativo, el `CHECK` falla y la respuesta es **500**
  (`DATA_INTEGRITY_VIOLATION`). La suma de secciones en la validación también es `int` y puede dar
  negativa, con lo que el diagnóstico diría «mazo demasiado pequeño» con el mazo lleno.
- **Arreglo:** rechazar `quantity > 9999` (o el límite que se decida) con
  `INVALID_DECK_COMPOSITION`, y usar `Math.addExact`/`long` al sumar. Una constante y un `if`.
- **Si no:** un cliente roto deja el mazo en un estado que solo se arregla borrando la fila.

## 9. El orden por rareza, fuerza y resistencia es alfabético

(`CardRepositoryImpl.java:L246-261,L463-494`)

- **Qué es:** `power` y `toughness` son `TEXT` y `rarity` se ordena como cadena.
- **Problema:** `sort_by=power` pone `10` antes que `2`; `sort_by=rarity` produce
  common, mythic, rare, uncommon, no el orden de juego. El explorador del plan ofrece esos tres
  órdenes, así que el primer usuario que los pruebe verá un resultado mal ordenado.
- **Arreglo:** `CASE LOWER(rarity) WHEN 'common' THEN 0 ... END` y, para fuerza/resistencia,
  `CASE WHEN power ~ '^[0-9]+$' THEN power::int END NULLS LAST`; las cartas con `*` quedan al final.
- **Si no:** órdenes visibles que parecen aleatorios y nadie usará.

## 10. Umori marca como ilegal un mazo que sí cumple

(`application/implement/DeckValidationServiceImpl.java:L332-351`, `application/importing/CardShapeRules.java:L56-67`)

- **Qué es:** Umori exige que todas las cartas que no son tierra compartan **un** tipo. El validador
  agrupa por el texto completo `cards.card_type`, que el importador rellena como
  «Artifact Creature», no por cada tipo.
- **Problema:** un mazo con Umori, `Llanowar Elves` («Creature») y `Ornithopter` («Artifact
  Creature») es legal (comparten Creature), pero el validador ve dos cadenas distintas y añade un
  error que bloquea la publicación. Los tests usan tipos de una sola palabra, por eso no salta.
- **Arreglo:** comparar `card.getTypes()` (la colección `card_types` ya importada) con intersección
  no vacía, o al menos separar `card_type` por espacios antes de agrupar. Un test con
  «Artifact Creature» + «Creature».
- **Si no:** un companion poco común rechaza mazos legales y el usuario no puede publicar.

## 11. La ficha de carta cachea legalidades por `oracle_id` pero las pide por impresión

(`pages/CardPage.tsx:L138-148`)

- **Qué es:** `legalities` y `rulings` usan `identity = card.oracle_id ?? cardId` en la `queryKey`,
  pero el `queryFn` llama a `getCardLegalities(cardId)` con la impresión actual.
- **Problema:** al cambiar de impresión con el selector (navegación `replace` al mismo oráculo) la
  clave no cambia, así que React Query no vuelve a pedir nada y se muestran las legalidades de la
  impresión anterior. En la base, `card_legality` se importa por `card_id` (impresión), no por
  oráculo, y dos impresiones pueden diferir. Los rulings sí son por oráculo, así que solo la key de
  legalidades está mal.
- **Arreglo:** clave `['card', cardId, 'legalities']` para legalidades; mantener `identity` para
  rulings e impresiones. Los datos que se muestran son los de la carta que se está viendo.
- **Si no:** estado de legalidad incorrecto en la ficha tras cambiar de edición.

## 12. Superficie de servicios muerta: ~330 líneas que ya no llama nadie

(`application/CardService.java:L12-30`, `application/implement/CardServiceImpl.java:L62-268`,
`application/SetService.java:L7-11`, `application/FormatService.java:L38-116`,
`application/DeckValidationService.java:L38-56`)

- **Qué es:** la API dejó de escribir cartas y sets (D-039), y el editor aún no existe, pero siguen
  implementados y testeados métodos sin consumidor de producción.
- **Problema:** `CardService`: `createCard`, `updateCard`, `deleteCard`, `preserveImportFieldsWhenAbsent`,
  `getAllCards`, `searchCards`, `getCardsByFormat`, `findByCollectorNumber`, `findByNameAndSet`,
  `getCardByIdRequired`, `searchCardsByType`, `searchCardsByName`, `searchCardsAdvanced` y los alias
  `findById`/`create`. `SetService.create/update/deleteById` y `SetServiceImpl.findByName`.
  `FormatService.findByName`, `findCardsByFormatId`, `isCardLegal`, `isCardRestricted`,
  `getRestrictedCards`. `DeckValidationService.validateCardRemoval`, `getMaxAllowedQuantity`,
  `getMaxDeckSize` (el servicio de mazos duplica esas comprobaciones en línea). Solo los referencian
  los tests; se mantienen, se leen y se cubren sin que ningún usuario pueda llegar a ellos.
- **Arreglo:** borrar los métodos y sus tests; si el editor futuro los necesita, se reintroducen con
  su caso de uso. `getCardByIdRequired` además lanza `RuntimeException` genérica, que acabaría en 500.
- **Si no:** cada refactor arrastra código que no se usa y los tests siguen dando falsa cobertura.

## 13. Módulos muertos del frontend: ~120 líneas y un test entero

(`utils/deckLibrary.ts:L23,L63,L68`, `i18n/index.ts:L56-65`, `i18n/format.ts:L4-17`,
`session/SessionProvider.tsx:L36-37,L103-107`, `model/CardSearchCriteria.java:L38-44`,
`frontend/README.md:L39-41`)

- **Qué es:** `buildDeckLibrary`, `resolveDeckCover` y `filterDecksByFolder` solo se importan desde
  `deckLibrary.test.ts`; `errorMessageKey` e `issueMessageKey` no los usa nadie (el
  `frontend/README.md` todavía dice que se usen); `formatNumber` solo aparece en su test y
  `formatDate` no se usa porque `CardPage.tsx:L270` reimplementa lo mismo; `refreshUser` se expone en
  el contexto de sesión y nunca se llama; `CardSearchCriteria.hasFilters()` no se usa.
- **Problema:** `deckLibrary.ts` y su test describen una pantalla «Mis mazos» que no existe. El
  formateador duplicado hace que arreglar fechas obligue a tocar dos sitios. El README da una
  instrucción falsa.
- **Arreglo:** borrar `deckLibrary.ts` + `deckLibrary.test.ts`, los dos helpers de i18n y
  `refreshUser`; hacer que `CardPage` use `formatDate` de `i18n/format.ts`; borrar `hasFilters`.
  En `api/decks.ts`, los tipos de carpetas/duplicado también quedan sin uso hasta que exista la
  pantalla.
- **Si no:** se reescribe el frontend arrastrando módulos que ya nadie lee.

## 14. `GlobalExceptionHandler`: 25 handlers que solo cambian dos valores

(`infrastructure/exception/GlobalExceptionHandler.java:L39-600`)

- **Qué es:** 25 métodos construyen el mismo `ErrorResponse` (success, message, error, status, path,
  timestamp) y devuelven casi siempre `ResponseEntity.status(...).body(error)`; solo unos pocos
  añaden `Set-Cookie`, `Retry-After` o `issues`.
- **Problema:** ~450 líneas repetidas. Añadir una excepción obliga a copiar el bloque, y olvidar el
  `@ExceptionHandler` nuevo hace que caiga en el 500 genérico. Los 25 mensajes son la única fuente del
  código de error.
- **Arreglo:** un `Map<Class<? extends DomainException>, Spec(status, code)>` y un único
  `@ExceptionHandler(DomainException.class)`, dejando aparte los cinco casos con headers especiales
  (`refresh`, `429`, `503`, `DeckNotLegal`, validación). El test parametrizado que ya existe sigue
  valiendo.
- **Si no:** el archivo más grande del backend sigue creciendo por copia.

## 15. Los cinco huecos de test que D-067 dejó abiertos (y ahora sin red)

(`src/test/java/.../integration/`, `docs/qa-audit.md` §3)

- **Qué es:** la poda eliminó tests tautológicos y dejó la suite en 848 casos verdes, pero no añadió
  los tests de alto valor que proponía el propio informe.
- **Problema:** siguen sin prueba con HTTP + PostgreSQL: `GET /cards/{id}` y
  `/legalities|/rulings|/printings|/random` (todo el detalle de carta que usa el frontend),
  `GET /decks/summaries` con `user_id/status/pagesize` y sus contadores, el contrato de query params
  del frontend (`pagesize` vs `pageSize`, `user_id`, `format_id`, `q`), el flujo de `SessionProvider`
  (401 → refresh → reintento → segundo 401 limpia sesión) y la concurrencia de refresh/rate limit.
  El fallo del hallazgo 1 es exactamente el tipo de rotura que ese test de contrato habría cazado: el
  esquema cambió y nada falló hasta `tsc`.
- **Arreglo:** los cinco tests de la fase 3 del QA, empezando por el contrato de query params del
  frontend y el `CardCatalogHttpIntegrationTest`. Uno por hueco, no una suite nueva.
- **Si no:** el próximo cambio de contrato vuelve a romper la UI sin que CI lo note.

## 16. El buscador de la colección no escapa `%` ni `_` y no valida filtros

(`infrastructure/implement/CollectionEntryRepositoryImpl.java:L103-130`)

- **Qué es:** `search` va a `LIKE '%...%'` sin escapar; `rarity` y `set` se aceptan tal cual. En
  `/sets` el patrón sí se escapa (`SetServiceImpl.likePattern`).
- **Problema:** `GET /collection?search=%` devuelve toda la colección, y `search=_` también. Un
  `rarity` o `set` inválido devuelve 0 filas en vez de 400, y el usuario cree que no tiene cartas.
  El plan del frontend ya lo lista como deuda; sigue abierto.
- **Arreglo:** reutilizar el escapado de sets (incluido `ESCAPE '\'`) y validar `rarity`/`set` contra
  los valores conocidos, devolviendo `INVALID_COLLECTION_DATA`.
- **Si no:** filtros que mienten y una inconsistencia entre dos endpoints parecidos.

## 17. El importador hace una llamada JDBC por fila hija

(`infrastructure/importer/CardImportDao.java:L159-165,L255-315`)

- **Qué es:** por cada carta: un upsert, un `INSERT` en `import_seen`, ocho `DELETE` y un `INSERT`
  por cada color, identidad, tipo, supertipo, subtipo, keyword, legalidad y cara, todos con
  `jdbcTemplate.update` individual. El «batch» de 500 solo agrupa la transacción. `RulingImportDao`
  sí usa `batchUpdate`.
- **Problema:** entre 25 y 40 sentencias de ida y vuelta por carta (una por legalidad de cada
  formato); con 100 000 impresiones son millones de round trips y un import que se mide en horas, no
  en minutos. Además cada carta es un `DELETE` + N `INSERT`, lo que multiplica el WAL.
- **Arreglo:** `jdbcTemplate.batchUpdate` para las tablas hijas, como ya hace rulings, y agrupar los
  `INSERT` de una misma tabla por lote. No cambia el modelo ni la idempotencia.
- **Si no:** cada actualización del catálogo bloquea la base durante horas y desincentiva reimportar.

## 18. Cada endpoint de mazo carga el mazo y luego lo vuelve a cargar para validar

(`contract/DeckController.java:L107-114,L191-203`, `application/implement/DeckValidationServiceImpl.java:L74-104`)

- **Qué es:** el controlador hace `findById` para comprobar permisos; el servicio repite `findById`
  dentro de la operación; después `validate()` vuelve a leer mazo, formato, filas, cartas y
  legalidades. En `GET /decks/{id}` son ~11 consultas para pintar una ficha.
- **Problema:** el trabajo se duplica en cada lectura y en cada escritura (añadir/quitar carta,
  publicar, mover). No rompe nada, pero el editor de mazos hará varias mutaciones por pantalla y cada
  una paga el peaje. También hay cinco copias de `pageInfo(...)` en los controladores.
- **Arreglo:** pasar la entidad ya cargada a la validación (o devolver el diagnóstico calculado por
  la mutación) y un helper único de `pageInfo` junto a `PaginationConfig`. Sin capas nuevas.
- **Si no:** latencia innecesaria y más sitios donde equivocarse al añadir un endpoint.

---

# Nice to have

## 19. Dependencias Maven redundantes

(`pom.xml:L144-148,L159-163,L89-98`)

- **Qué es:** `io.swagger.parser.v3:swagger-parser-core` no se importa en ningún sitio (la
  generación la hace el plugin); `javax.validation:validation-api:2.0.1` es la API antigua y el
  código usa `jakarta.validation`; `junit-jupiter-api` y `junit-jupiter-engine` ya vienen en
  `spring-boot-starter-test`, igual que `spring-boot-starter` viene con `starter-web`.
- **Problema:** cinco dependencias de más que se descargan, se escanean y pueden arrastrar
  versiones distintas de las gestionadas por Boot. La API `javax` convive con `jakarta` sin motivo.
- **Arreglo:** borrar las cinco; sustituir `hibernate-validator` + `validation-api` por
  `spring-boot-starter-validation` (versión gestionada) si se quiere una sola dependencia.
- **Si no:** deuda pequeña, pero cada `pom.xml` innecesario se paga en cada build y en cada CVE.

## 20. Documentación que contradice al código y duplica el plan

(`.github/copilot-instructions.md:L18-25,L79-89`, `docs/TECHNICAL_AGENT_CONTEXT.md:L3`,
`docs/AGENT_QUICKSTART.md`, `docs/SCHEMA_DESIGN.md:L3-9`, `docs/frontend-plan.md` vs `frontend/PLAN.md`)

- **Qué es:** `copilot-instructions.md` dice que hay embeddings de 1536 dimensiones, trigger
  `check_card_quantity`, `/cards` de gestión y paginación `pageSize`/`pageNumber` en todo; nada de eso
  es cierto desde V3/D-039. `TECHNICAL_AGENT_CONTEXT.md` es del 2026-05-23 y recomienda comandos
  antiguos. `SCHEMA_DESIGN.md` se declara «Fase 0». Hay dos planes de frontend con el mismo nombre.
- **Problema:** un agente o una persona nueva lee una fuente que miente y pierde tiempo, o peor,
  reintroduce una regla que se eliminó a propósito.
- **Arreglo:** dejar como canónicos `AGENTS.md`, `DECISION_LOG.md`, `DATA_IMPORT.md`,
  `DECK_VALIDATION_MODEL.md` y `PRODUCTION_READINESS.md`; borrar o reducir a un enlace los demás.
  Una sola fuente para el plan de frontend.
- **Si no:** la documentación se vuelve un pasivo y las decisiones se reabren solas.

---

## Lo que dejé fuera (12 cosas menores)

`BCrypt` dentro de la transacción de login (mantiene una conexión del pool durante el hash),
`@Data` en entidades JPA con colecciones lazy (equals/toString peligrosos), el `Cache-Control` que
solo ponen algunos handlers, `CardPrintings` marcando como «Actual» la impresión cacheada anterior,
`ResetPasswordPage` tratando cualquier 400 como token inválido, `CollectionEntry.updated_at` sin zona
horaria, `docs/mockups` (151 imágenes, 13,7 MB) que hay que decidir si se conservan para el rediseño,
`frontend/PLAN.md` vs `docs/frontend-plan.md`, `DesignSystemPage` (solo dev, se vuelve obsoleto al
rehacer la UI), `AddToDeckPanel` reutilizando estado entre cartas, `@types/node` probablemente
sobrante en el frontend, y la duplicación de `pageInfo` ya incluida en el hallazgo 18.

**Veredicto:** sano en seguridad y reglas de mazo, pero el frontend no compila ni se puede desplegar
tal como está (hallazgo 1); después, cerrar los límites de entrada (2) y los tres filtros/órdenes que
mienten (4, 9, 16).

**Lean:** ≈-800 líneas y -5 dependencias posibles (≈330 de servicios muertos, ≈450 del handler,
≈120 del frontend, más tests asociados) sin perder comportamiento.

**No comprobado:** no ejecuté la suite de integración con Docker ni el importador con un fichero real;
no leí línea a línea los 100 archivos de test, los módulos CSS ni los mappers generados; no validé el
despliegue real detrás de un proxy (el rate limit usa `getRemoteAddr`, así que con proxy todos
comparten cubo) ni el rendimiento con el catálogo cargado; no revisé `docs/mockups` ni
`docs/DECISION_LOG.md` completos.
