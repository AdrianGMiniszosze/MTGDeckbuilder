# Auditoría de la suite de tests (v2)

- **Fecha:** 2026-12-15
- **Alcance:** `src/test`, `frontend/src/**/*.test.*`, `pom.xml` (JaCoCo), `.github/workflows/ci.yml`
- **Estado:** informe de solo lectura. No se ha modificado ningún test ni código de producción.
- **Método:** lectura de los 102 archivos de test backend y 25 de frontend, conteo de casos y líneas,
  análisis de mocks/verificaciones, ejecución completa del backend (959 tests) y del frontend
  (149 tests), y medición de cobertura con JaCoCo.
- **Historial:** sustituye a la auditoría del 2026-12-08. Aquella poda se aplicó en el commit
  `834259f` (D-067) y dejó 863 tests. Desde entonces se han añadido D-070 a D-075, la búsqueda
  ampliada (`colors_match`, `commander_only`, `text_contains`), acabados de carta, portada manual,
  revisión/notificaciones, importación de listas y buena parte del frontend.

## 0. Veredicto y delta

La suite está **verde y ha mejorado mucho en cobertura de comportamiento**:

- Backend: **959 tests** (741 unitarios en 75 clases + 218 de integración/smoke en 24 clases),
  0 fallos. Cobertura **99,20 % líneas / 97,17 % ramas** (suelo 99 / 97).
- Frontend: **149 tests en 25 archivos**, 0 fallos. Se pasó de 9 archivos / 537 líneas a
  25 archivos / 4.215 líneas, con tests de páginas, sesión, contrato de query params y utilidades.
- Se cerraron los huecos más graves de la v1: catálogo HTTP (`CardCatalogHttpIntegrationTest`),
  resúmenes HTTP (`DeckSummariesHttpIntegrationTest`), contrato de query params
  (`frontend/src/api/contract.test.ts`) y sesión (`SessionProvider.test.tsx`).
- La poda de la v1 se mantuvo: no han vuelto los tests de repositorio con `@Mock`.

El problema ahora es de **duplicación vertical y volumen en las capas unitarias**:

1. **Los flujos de mazo están probados tres o cuatro veces** (servicio unitario con mocks, servicio
   contra PostgreSQL, controller con mocks y HTTP con `MockMvc`). `DeckServiceImplTest` tiene
   91 tests, 1.642 líneas y 101 `verify()`, y contiene al menos tres duplicados exactos.
2. **Los tests de controller mockean servicio y mapper**: 34 tests en `CardControllerTest`,
   37 en `DeckControllerTest`, 15 en `AuthControllerTest`, etc. Muchos afirman el DTO que devolvió
   el mapper mockeado y ahora duplican un test HTTP real.
3. **Sigue sin haber tests de concurrencia** (rotación de refresh D-046, rate limit D-050) ni
   **E2E real backend + frontend**. Las páginas de autenticación y `CardPage` no tienen tests.

---

## 1. Volumen actualizado

### 1.1 Cifras

| Métrica | Backend | Frontend |
|---|---:|---:|
| Archivos de producción | 242 (13.150 líneas) | 75 módulos (12.482 líneas) |
| Archivos de test | 102 (21.882 líneas) | 25 (4.215 líneas) |
| Clases con tests ejecutadas | 99 | 25 archivos |
| Casos ejecutados | 959 | 149 |
| Ratio líneas test / producción | 1,66 : 1 | 0,34 : 1 |

Desglose del backend:

| Tipo | Archivos | Casos | Líneas | % líneas de test |
|---|---:|---:|---:|---:|
| Unitarios con Mockito | 30 | 509 | 9.300 | 42,5 % |
| Integración real (PostgreSQL/Testcontainers, incl. smoke y `@DataJpaTest`) | 25 | 218 | 7.887 | 36,0 % |
| Sin mocks ni Spring (reglas, parsers, mappers, seguridad/config) | 47 | 232 | 4.695 | 21,5 % |

La mitad de los casos (509/959, 53 %) viven todavía en clases con `MockitoExtension`.

### 1.2 Archivos más grandes

| Archivo | Tests | Líneas | `verify()` |
|---|---:|---:|---:|
| `application/DeckServiceImplTest.java` | 91 | 1.642 | 101 |
| `integration/DeckServiceH2IntegrationTest.java` | 38 | 903 | 0 |
| `application/DeckValidationServiceTest.java` | 56 | 841 | 1 |
| `contract/CardControllerTest.java` | 34 | 792 | 32 |
| `integration/DeckValidationIntegrationTest.java` | 28 | 707 | 0 |
| `contract/DeckControllerTest.java` | 37 | 701 | 47 |
| `application/CardServiceImplTest.java` | 25 | 693 | 27 |
| `integration/FlywayMigrationSmokeIntegrationTest.java` | 2 | 646 | 0 |
| `application/UserServiceImplTest.java` | 35 | 547 | 36 |
| `integration/DeckImportIntegrationTest.java` | 32 | 536 | 0 |
| `frontend/src/pages/DeckPage.test.tsx` | 29 | 1.358 | 26 `vi.fn`/`vi.mock` |

No es una suite sobredimensionada en conjunto; el exceso está concentrado en los tests unitarios
de mazo/carta y en los tests de controller.

---

## 2. Diagnóstico de volumen

### 2.1 Duplicación vertical en el dominio de mazos

Un mismo comportamiento se valida en varias capas a la vez:

| Flujo | `DeckServiceImplTest` | `DeckServiceH2IntegrationTest` | HTTP de integración |
|---|---|---|---|
| Mazo publicado es de solo lectura | 3 tests | 1 | 1 (`DeckValidationIntegrationTest`) |
| `finish` por defecto / desconocido | 1 | 4 | 3 (`DeckValidationIntegrationTest`) |
| Enviar / aprobar / rechazar revisión | ~15 | 3 | 5 (`DeckReviewHttpIntegrationTest` + `DeckValidationIntegrationTest`) |
| Portada manual / derivada | 3 | 4 | 5 (`DeckImportIntegrationTest`), ninguno del endpoint `/cover` |
| Comandantes | 6 | 2 | 1 |
| Duplicar mazo | 9 | 0 | 1 |

Los tests HTTP y los de servicio con PostgreSQL son los que aportan señal real. Los unitarios
equivalentes solo añaden `verify()` sobre la secuencia de llamadas a repositorios.

### 2.2 Duplicados exactos dentro de `DeckServiceImplTest`

| Test a eliminar | Duplicado de |
|---|---|
| `shouldRefuseEditingPublishedDeck` ("Should refuse to edit a published deck", L964) | `shouldReturnDeckToDraft_WhenUpdating` ("Should refuse to update a published deck", L1747): mismo setup, misma excepción, mismo `never().save`. |
| `shouldRefuseAddingCardsToPublishedDeck` (L1787) | Rama de `addCard` de `shouldRefuseCardChangesOnPublishedDeck` (L978). |
| `shouldRequireNoteWhenRejectingNull` (L1192) | `shouldRequireNoteWhenRejecting` (L1224): solo cambia `null` por `"   "`. |
| `shouldValidateDeck` ("Should delegate validation to the validation service") | Delegación pura: `isSameAs(expected)` + `verify(evaluate)`. Cubierto por `DeckValidationServiceTest` y los endpoints de validación. |
| `shouldQueryVisibilityForAnonymous` + `shouldQueryVisibilityForAuthenticatedViewer` | Mismo camino con distinto actor; fusionables en un test parametrizado. |
| `shouldUpdateModificationTime_WhenAddingCard` + `_WhenRemovingCard` | Misma aserción de metadato; fusionables. |

Otros candidatos claros a podar dentro de este archivo por estar ya cubiertos en PostgreSQL/HTTP:
`shouldAddNewCardToDeck`, `shouldIncrementQuantity_WhenAddingExistingCard`,
`shouldDecreaseQuantity_WhenRemovingCard`, `shouldDeleteCard_WhenQuantityReachesZero`,
`shouldDeleteCard_WhenRemovingMoreThanAvailable`, `shouldSubmitALegalDraftForReview`,
`shouldApproveAPendingDeckAndNotifyTheOwner`, `shouldRejectAPendingDeckWithANoteAndNotifyTheOwner`,
`shouldPersistDeckContentsWhenCreatingADeck`, `shouldPersistCommandersWhenCreatingADeck`,
`shouldReplaceCommandersWhenUpdatingADeck`, `shouldPreservePrivacyWhenTheUpdateOmitsIt`,
`shouldDuplicateADeckWithItsCardsAndCommanders`. Conviene conservar las ramas de validación que no
tienen equivalente (límite por fila, secciones inválidas, truncado de nombres, nulos, reglas de
comandante, notas vacías).

### 2.3 Tests de controller que mockean servicio y mapper

| Archivo | Tests | `verify()` | Mocks | Qué duplica en HTTP |
|---|---:|---:|---:|---|
| `contract/DeckControllerTest.java` | 37 | 47 | 5 | `DeckValidationIntegrationTest`, `DeckReviewHttpIntegrationTest`, `DeckSummariesHttpIntegrationTest`, `DeckFolderIntegrationTest` |
| `contract/CardControllerTest.java` | 34 | 32 | 4 | `CardCatalogHttpIntegrationTest`, `CardTagIntegrationTest` |
| `contract/AuthControllerTest.java` | 15 | 10 | 7 | `AuthIntegrationTest` |
| `contract/UserControllerTest.java` | 12 | 12 | 6 | `SecurityIntegrationTest` (solo autorización; CRUD `/users` sigue sin HTTP) |
| `contract/FormatControllerTest.java` | 9 | 8 | 4 | No hay HTTP de `/formats` |
| `contract/SetControllerTest.java` | 7 | 7 | 2 | `SetIntegrationTest` |
| `contract/TagControllerTest.java` | 7 | 7 | 2 | No hay HTTP de `/tags` |
| `contract/CollectionControllerTest.java` | 5 | 2 | 3 | `CollectionIntegrationTest` (incluye `no-store`) |
| `contract/NotificationControllerTest.java` | 4 | 2 | 2 | `DeckReviewHttpIntegrationTest` (salvo `read-all`, ver huecos) |

Los tests de controller afirman a menudo el objeto que devolvió el mapper mock; no validan el JSON
real. Ejemplos redundantes concretos:

- `DeckControllerTest`: `shouldGetDeckById_WhenExists`, `shouldCreateDeck`,
  `shouldUpdateDeck_WhenExists`, `shouldGetDeckValidation`, `shouldSubmitDeck`, `shouldReviewDeck`,
  `shouldRefuseSelfReview`, `shouldUnpublishDeck`, `shouldRejectDeck`, `shouldReadDeckAnonymously`,
  `shouldAddCardToDeck`, `shouldRemoveCardFromDeck`, `shouldAddCardWithFinish`,
  `shouldRemoveCardWithFinish`, `shouldRejectUnknownStatusFilter`, `shouldFilterDecks`,
  `shouldForwardSummaryFilters`, `shouldListDeckSummariesWithDefaults`.
  Conservar hasta tener HTTP propio: los 3 de portada, los 2 de mover a raíz con cuerpo vacío,
  duplicado con nombre personalizado/404, borrar 204/404, `shouldGetForeignDeckAsAdmin`,
  `shouldAcceptDraftStatusFilter`, `shouldRejectUnknownSummaryStatus` y los de sección por defecto.
- `CardControllerTest`: todos los de tags (`Should list tags for card`, `Should assign a tag to a
  card`, `Should create a card tag without optional scores`, `Should update card tag when exists`,
  `Should throw exception when updating non-existent card tag`, `Should delete card tag`), los de
  detalle (`Should get card by ID when exists`, `Should throw exception when card not found`,
  `Should map every card legality status`, `Should map card rulings`,
  `Should return printings paginated with every rarity`, `Should forward the printing filter`,
  `Should default printing pagination`), `Should reject an unknown colors_match value` (ya existe
  en `CardCatalogHttpIntegrationTest`) y `Should parse text_contains into AND terms`
  (`TextSearchTermsTest` cubre el parser). Antes de borrar `Should forward the commander_only flag`
  y `Should reject more than ten text terms`, añadir esos dos casos al HTTP.
- `AuthControllerTest`: los 14 tests de login/registro/refresh/logout/verificación/reset/cambio de
  email duplican `AuthIntegrationTest`; conservar solo `fail when the authenticated user no longer
  exists` si no se cubre por HTTP. Las propiedades de la cookie ya están en `RefreshCookieServiceTest`
  y `AuthIntegrationTest`.
- `CollectionControllerTest`: los 5 tests están cubiertos por `CollectionIntegrationTest`, incluido
  `Cache-Control: no-store`; se puede borrar el archivo.
- `NotificationControllerTest`: borrar los 4 tras mover `read-all` a HTTP.

### 2.4 Tests triviales o acoplados a detalles internos

| Archivo / test | Problema |
|---|---|
| `application/NotificationServiceImplTest.shouldListNotifications` | Mockea la proyección `DeckNotificationRepository.NotificationRow` y afirma los getters mockeados; el HTTP equivalente ya valida la respuesta real. |
| `infrastructure/importer/ImportLockTest` | Afirma la secuencia exacta de llamadas JDBC (`prepareStatement`, `executeQuery`, `close`). |
| `infrastructure/security/AuthRateLimitBucketCleanupTest` | Afirma el texto exacto del `DELETE`; un reformateo rompe el test. |
| `importer/ScryfallImportRunnerTest.shouldDescribeSummary` | Afirma el `toString()` completo con 14 contadores. |
| `ContractConformanceTest` | Correcto y barato; no tocar. |
| `integration/FlywayMigrationSmokeIntegrationTest` | 2 métodos gigantes (646 líneas) con Javadoc desactualizado (dice V1-V15; ya hay V21). Funciona, pero un fallo es difícil de localizar. |
| `application/CollectionServiceImplTest` (22 tests) | `@MockitoSettings(strictness = LENIENT)` anula la detección de stubs sin usar. |
| `contract/CollectionControllerTest` (5) | Igual: `LENIENT`. También `lenient()` en `DeckControllerTest` (3), `DeckFolderControllerTest` (1), `UserControllerTest` (1) y `DeckServiceImplTest` (3). |
| `contract/DeckControllerTest` setUp | Stubs en `@BeforeEach` para todos los tests (`lenient`); oculta qué stub necesita cada test. |
| Frontend `DeckPage.test.tsx` | 29 usos de `querySelector('[class*="..."]')` acoplados a nombres de CSS Modules y 8 esperas con `setTimeout(0)`; el archivo mezcla 29 escenarios en 1.358 líneas. |
| Frontend (9 archivos) | Helper `settle()` con dos `setTimeout(0)`; esperas por tiempo en lugar de condición. |

### 2.5 Frontend: volumen sano, forma mejorable

149 tests en 25 archivos para 75 módulos es una proporción razonable. `explore.test.ts`,
`deckLibrary.test.ts`, `deckView.test.ts`, `cards.test.ts`, `deckExport.test.ts`, `contract.test.ts`,
`client.test.ts` y `SessionProvider.test.tsx` son tests de comportamiento buenos. No recomiendo
borrar tests de UI; sí dividir `DeckPage.test.tsx` por área (cabecera/lista, edición, import/export,
comandante, revisión) y sustituir los selectores por rol/texto o `data-testid`.

---

## 3. Calidad real: comportamiento vs implementación

### 3.1 Tests que pasarían con el código roto

| Test | Por qué |
|---|---|
| `CardControllerTest` (la mayoría) | `CardService` y `CardMapper` son mocks; se afirma el `CardDTO` que el test inyectó. Si el mapper real perdiera campos o el JSON cambiara, el test sigue verde. Lo cubre `CardCatalogHttpIntegrationTest`. |
| `DeckControllerTest` (la mayoría) | `DeckService`, `DeckMapper`, `DeckValidationMapper` y `DeckAccessPolicy` son mocks; afirma DTOs preparados y `verify()` de llamadas. |
| `AuthControllerTest` | Mockea `RefreshCookieService`; las propiedades reales de la cookie solo las prueba `RefreshCookieServiceTest` y el HTTP. |
| `DeckServiceImplTest` con mapper/validation mockeados | Las aserciones sobre modelos devueltos por `DeckEntityMapper` no detectan fallos del mapper; la persistencia real está en `DeckServiceH2IntegrationTest`. |
| `CardServiceImplTest` (printings/rulings/legalities) | `CardEntityMapper` y repositorios mockeados; el orden y la consulta reales solo los cubren `CardRepositorySearchIntegrationTest` y `CardCatalogHttpIntegrationTest`. |
| `NotificationServiceImplTest.shouldListNotifications` | El mock de `NotificationRow` devuelve exactamente lo que el test afirma. |
| `CollectionServiceImplTest` con `LENIENT` | Un stub que deje de usarse no hace fallar el test; se pierde la señal de test mal montado. |
| `ImportLockTest` y `AuthRateLimitBucketCleanupTest` | Prueban el guion del mock / el string SQL, no la base de datos. |

Conclusión: **los mocks de mappers y de repositorios no son un problema por sí mismos cuando la capa
HTTP/PostgreSQL equivalente existe**; el problema es mantener ambos y presentar el unitario como
prueba de contrato. La regla debe ser: unitario para reglas puras y ramas de validación; HTTP+DB
para contrato y persistencia; eliminar la capa intermedia duplicada.

### 3.2 Tests frágiles

- `DeckServiceImplTest` (101 `verify()`): `verify(searchVisible(... Pageable.ofSize(10)))`,
  `verify(cardInDeckRepository, never()).findByDeckId(...)`, `sumQuantitiesByDeckIds(List.of(...))`…
  cualquier cambio de estrategia de consulta rompe tests sin cambiar comportamiento.
- `DeckControllerTest` (47 `verify()`), `CardControllerTest` (32), `UserServiceImplTest` (36),
  `CardServiceImplTest` (27): acoplan el test a la firma interna de colaboradores.
- SQL literal y secuencia JDBC: `AuthRateLimitBucketCleanupTest`, `ImportLockTest`.
- `ScryfallImportRunnerTest.shouldDescribeSummary`: texto exacto del resumen.
- Frontend: 48 usos de `querySelector('[class*="..."]')` / `className` (29 en `DeckPage.test.tsx`,
  8 en `ExplorePage.test.tsx`, 7 en `DecksPage.test.tsx`) y esperas con `setTimeout(0)`.
- `GlobalExceptionHandlerTest` (48 ejecuciones en 16 métodos) es correcto, pero cualquier cambio de
  copy de `message` exige tocar la tabla; asumible porque también valida códigos/estado.

### 3.3 Tests que sí prueban comportamiento (conservar)

- `CardCatalogHttpIntegrationTest`, `DeckSummariesHttpIntegrationTest`,
  `DeckReviewHttpIntegrationTest`, `DeckImportIntegrationTest`, `DeckValidationIntegrationTest`.
- `DeckServiceH2IntegrationTest`: cubre persistencia real, agregados por `finish`, portada,
  comandantes y límite de 3 consultas en resúmenes.
- `CardRepositorySearchIntegrationTest` (54 casos): consulta Criteria/nativa real, colores
  `exact|within`, `unique`, orden, random y bind de parámetros.
- `AuthIntegrationTest`, `SecurityIntegrationTest`, `CollectionIntegrationTest`,
  `DeckFolderIntegrationTest`, `CardTagIntegrationTest`, `SetIntegrationTest`,
  `AuthRateLimitIntegrationTest`.
- `FlywayMigrationSmokeIntegrationTest` y `SchemaValidationIntegrationTest`: esquema canónico,
  restricciones V18-V21, migración de datos existentes y drift entidad↔migración.
- Reglas y utilidades puras: `DeckValidationServiceTest`, `CommanderRulesTest`, `CompanionRulesTest`,
  `CopyLimitRulesTest`, `DeckListImportParserTest`, `TextSearchTermsTest`,
  `ScryfallCardMapperTest`, mappers MapStruct.
- Frontend: `client.test.ts`, `contract.test.ts`, `SessionProvider.test.tsx`,
  `ExplorePage.test.tsx`, `DecksPage.test.tsx`, `CollectionPage.test.tsx`, `DeckEditDialog.test.tsx`,
  `ReviewsPage.test.tsx`, `NotificationBell.test.tsx`, `deckExport`/`deckLibrary`/`explore`/`cards`.

---

## 4. Huecos críticos

### 4.1 Concurrencia y atomicidad (sin cambios desde v1)

No existe ningún test con hilos/ejecutores (`ExecutorService`, `CountDownLatch`,
`CompletableFuture`) en todo el repo:

- **Rotación de refresh (D-046):** falta un test con dos refresh simultáneos sobre la misma cookie;
  el reuso debe revocar las sesiones y solo una petición debe ganar.
- **Rate limit (D-050):** `AuthRateLimitServiceTest` mockea el repositorio y
  `AuthRateLimitIntegrationTest` es secuencial. Un `SELECT` + `UPDATE` no atómico puede superar el
  cupo bajo carga.

### 4.2 Endpoints nuevos sin prueba HTTP

- **`PUT /decks/{id}/cover`**: solo hay unitarios (`DeckServiceImplTest`, `DeckControllerTest`).
  No hay test HTTP de fijar portada manual, volver a derivada con `null`, tarjeta fuera del mazo,
  mazo ajeno ni mazo publicado (solo lectura). Las pruebas de portada de
  `DeckServiceH2IntegrationTest`/`DeckImportIntegrationTest` verifican derivación e importación,
  no el endpoint.
- **`commander_only=true`**: cubierto en `CardRepositorySearchIntegrationTest` (consulta) y en
  `CardControllerTest` (llamada directa), pero **no** en `CardCatalogHttpIntegrationTest`, así que
  el binding real del parámetro OpenAPI no está probado (a diferencia de `colors_match` y
  `text_contains`).
- **`POST /notifications/read-all`**: solo unitario (`NotificationControllerTest`,
  `NotificationServiceImplTest`); falta HTTP self-only, idempotencia y `read_at`.
- **Cola de revisión por HTTP**: `GET /decks?status=pending_review` no se prueba con `MockMvc`
  (solo unitario en `DeckControllerTest` y servicio en `DeckServiceH2IntegrationTest`).
- **CRUD de referencia**: `/formats` y `/tags` siguen sin test HTTP contra base de datos; solo hay
  unitarios con mocks y autorización en `SecurityIntegrationTest`.

### 4.3 Divergencia de esquema en los tests de integración (hallazgo concreto)

Los tests de integración usan `@ActiveProfiles("testcontainers")` con `ddl-auto=create-drop` y
Flyway desactivado. Por eso no aplican las restricciones de las migraciones:

- `DeckSummariesHttpIntegrationTest` crea un mazo `status="published", is_private=true`
  (`"Other private"`, línea 81) y espera que sea visible para anónimos (línea 94).
- La migración `V21` normaliza publicados a públicos y añade el `CHECK` que prohíbe
  `published + is_private=true`; `FlywayMigrationSmokeIntegrationTest` lo verifica.
- La consulta `DeckRepository.searchVisible` (línea 28) filtra solo por `status = 'published'`, no
  por `is_private = false`.

Es un estado imposible en producción, pero el test lo usa como fixture y el filtro no lo protege
por sí mismo. Riesgo si algún dato legado o camino de código lo produce. Recomendación: corregir el
fixture (y la aserción), añadir defensa en `searchVisible` (`AND (d.status = 'published' AND
d.is_private = FALSE)` o equivalente) y cubrir la invariante con un test que use el esquema real
(Flyway) en lugar de `create-drop`.

### 4.4 Frontend: flujos de usuario sin test

- **Páginas de autenticación/cuenta sin ningún test**: `LoginPage.tsx`, `RegisterPage.tsx`,
  `AccountPage.tsx`, `VerifyEmailPage.tsx`, `ConfirmEmailPage.tsx`, `ResetPasswordPage.tsx`,
  `LandingPage.tsx`. Son los flujos de entrada y recuperación del producto y no están cubiertos ni
  indirectamente (`App.tsx`/router tampoco).
- **`CardPage.tsx` sin test**: es la pantalla principal del lector (ficha, legalidades, rulings,
  impresiones, añadir a mazo). `CardPrintings`, `AddToDeckPanel` y `CardSearchCombobox` no tienen
  test directo.
- **`AppShell`, `AppErrorBoundary`, carga perezosa de rutas (`React.lazy`)**: sin tests.
- **Sin E2E**: no hay Playwright/Cypress ni un job que arranque backend+frontend. El contrato se
  protege con `schema.d.ts` regenerado en CI y `contract.test.ts`, pero este último usa `fetch`
  simulado: no detecta errores de runtime del backend real.
- `SessionProvider.test.tsx` tiene solo 2 casos; faltan StrictMode, carrera de dos montajes y
  `bootstrapSession` compartido.

### 4.5 Cobertura: líneas y ramas sin cubrir

Cobertura combinada: **99,20 % líneas (4.596/4.633)** y **97,17 % ramas (2.233/2.298)**; el margen
sobre el suelo (99/97) es de solo 0,20 y 0,17 puntos. Líneas/ramas fuera de cobertura:

- `CardRepositoryImpl.toLocalDate`: 5 líneas y 16 ramas (ramas `LocalDate`/`java.sql.Date`/
  `java.util.Date` del fallback JDBC; probablemente código defensivo que se puede simplificar).
- `UserServiceImpl`: 2 líneas y 5 ramas — las ramas `orElseThrow(UserNotFoundException)` de
  `recordLogin`, `verifyEmail`, `resetPassword`, `changePassword`, `stageEmailChange` y
  `confirmEmailChange` no tienen test de usuario inexistente.
- `DeckReviewDecision`, `CardInDeckEntity`, `ValidationStatus`, constructor de dos argumentos de
  `ScryfallImportRunner`, mixin de `JacksonConfig`, `MtgdeckbuilderApplication.main` y constructores
  alternativos de excepciones de dominio.
- **Frontend sin medición de cobertura**: `vitest.config.ts` no define `coverage`; no se sabe qué
  porcentaje de páginas/componentes se ejecuta.

---

## 5. Plan de poda y mejora

### 5.1 Eliminar o fusionar (backend)

Objetivo razonable: pasar de 959 a ~800 tests eliminando duplicación entre capas, sin tocar los
tests HTTP/PostgreSQL ni las reglas puras.

| Archivo | Acción | Casos |
|---|---|---:|
| `application/DeckServiceImplTest.java` | Borrar los 6 duplicados/delegación de §2.2 y los 13 happy-path equivalentes a integración listados en §2.2 | −19 a −25 |
| `contract/DeckControllerTest.java` | Borrar los 18 tests equivalentes a HTTP listados en §2.3 (conservar los indicados) | −18 |
| `contract/CardControllerTest.java` | Borrar tags, detalle/printings/rulings/legalities y `colors_match`/texto ya cubiertos; mover `commander_only` y >10 términos a HTTP antes | −16 a −20 |
| `contract/AuthControllerTest.java` | Borrar los 14 flujos ya cubiertos por `AuthIntegrationTest` | −14 |
| `contract/CollectionControllerTest.java` | Borrar el archivo (cubierto por `CollectionIntegrationTest`) | −5 |
| `contract/NotificationControllerTest.java` | Mover `read-all` a HTTP y borrar el archivo | −4 |
| `application/CardTagServiceImplTest.java` | Conservar 2-3 validaciones de rango no cubiertas por HTTP; borrar el resto | −14 |
| `application/DeckFolderServiceImplTest.java` | Conservar orden por nombre y nombre inválido; borrar duplicados de HTTP | −10 a −12 |
| `application/CollectionServiceImplTest.java` | Quitar `@MockitoSettings(LENIENT)`; borrar happy paths cubiertos por HTTP (`shouldCreateNewEntry`, `shouldUpdateOnlyQuantity`, `shouldDeleteCallersEntry`, `shouldHideAnotherUsersEntryOnUpdate`, `shouldHideAnotherUsersEntryOnDelete`, `shouldRejectUnknownCard`, `shouldRejectQuantityLimit`); conservar casos límite de enriquecimiento/offset | −7 |
| `application/NotificationServiceImplTest.java` | Conservar lógica de "ya leída"/ajena; borrar aprobación/rechazo/listado cubiertos por HTTP | −3 a −4 |
| `integration/CardImportIntegrationTest.java` | Sin cambios: mapeo DAO sigue siendo valioso | 0 |

Resultado esperado: **~100-115 tests y ~2.500-3.000 líneas menos** (≈10-12 % de la suite), misma
cobertura funcional.

### 5.2 Fusionar o limpiar sin borrar cobertura

- Fusionar como parametrizados: los dos tests de nota de rechazo, los dos de visibilidad
  anónima/autenticada y los dos de `modified` en `DeckServiceImplTest`.
- Sustituir `@MockitoSettings(LENIENT)` y `lenient()` por stubs por test (o `@Nested`).
- Renombrar `DeckServiceH2IntegrationTest` → `DeckServiceIntegrationTest` y actualizar su Javadoc.
- Actualizar el Javadoc de `FlywayMigrationSmokeIntegrationTest` (V1-V21) y, si se toca, dividir sus
  dos métodos por bloques (núcleo, auth/collection, mazos/revisión/import) para localizar fallos.
- En frontend: dividir `DeckPage.test.tsx` por áreas, centralizar `settle()` y reemplazar
  selectores de clase CSS por rol/texto/`data-testid`. Añadir `coverage` (v8) a Vitest con un suelo
  inicial medido.
- Mantener la regla de la v1: un test de repositorio solo con base de datos real.

### 5.3 Añadir 5 tests de alto valor

| # | Test | Qué cubre | Rotura que evita |
|---|---|---|---|
| 1 | `integration/AuthConcurrencyIntegrationTest` | N refresh paralelos con la misma cookie (exactamente uno gana; el reuso revoca), N logins paralelos contra el rate limit (no se supera el cupo) y preflight `OPTIONS` con credenciales | Condiciones de carrera en D-046/D-050 y CORS real |
| 2 | `integration/DeckCoverHttpIntegrationTest` | `PUT /decks/{id}/cover`: fijar portada manual, `null` restaura la derivada, tarjeta fuera del mazo, mazo ajeno, mazo publicado (solo lectura) y campos de portada en la respuesta | Endpoint nuevo sin contrato HTTP; hoy solo mocks |
| 3 | `frontend/src/pages/CardPage.test.tsx` | Carga de ficha, legalidades, rulings, impresiones (filtro/selección), añadir a mazo y estados de error/carga | Flujo principal del lector; `CardPage` no se ejecuta en ningún test |
| 4 | `frontend/src/pages/AuthPages.test.tsx` | Login (éxito/401/429), registro y validación, verificación, reset y cambio de email/contraseña en cuenta; errores de red y redirecciones | Flujos de entrada/recuperación sin cobertura |
| 5 | E2E smoke Playwright (`e2e/smoke.spec.ts`) | Registrar → buscar carta → abrir ficha → añadir a mazo → importar lista → enviar → admin aprueba → propietario ve notificación | Deriva real backend↔frontend que ni `schema.d.ts` ni `fetch` simulado detectan |

Ampliaciones pequeñas recomendadas en suites existentes (no son tests nuevos completos):

- `CardCatalogHttpIntegrationTest`: casos para `commander_only=true` y para más de 10 términos de
  texto (`400 INVALID_PARAMETER`).
- `DeckReviewHttpIntegrationTest`: `POST /notifications/read-all` y `GET /decks?status=pending_review`
  como admin.
- `DeckSummariesHttpIntegrationTest`: corregir el fixture `published + is_private=true`; añadir una
  prueba respaldada por Flyway (o en `FlywayMigrationSmokeIntegrationTest`) de que la consulta no
  expone un mazo privado aunque estuviera publicado.
- `UserServiceImplTest` o HTTP de auth: usuario inexistente en `recordLogin`/`verifyEmail`/
  `resetPassword`/`changePassword`/`stageEmailChange`/`confirmEmailChange` (ramas `orElseThrow`
  descubiertas).
- `CardRepositoryImpl`: decidir si `toLocalDate` debe soportar `java.util.Date` (entonces testear)
  o reducirse a `LocalDate`/`null` (entonces borrar ramas muertas). Si sube la cobertura, subir el
  suelo (99,20 / 97,17 → p. ej. 99,3 / 97,2).

---

## 6. Verificación de esta auditoría

Ejecución completa el 2026-12-15 (sin cambios de código):

- Backend: `.\mvnw.cmd test` (unitarios + integración + smoke) → **959 tests, 0 fallos, 0 errores**;
  99 clases. Distribución: 741 unitarios / 75 clases; 218 integración/smoke / 24 clases.
- JaCoCo: `\.\mvnw.cmd jacoco:report` → **99,20 % líneas (4.596/4.633)**, **97,17 % ramas
  (2.233/2.298)**, 186 clases; `jacoco:check` (suelo 0,99/0,97) en verde.
- Frontend: `npm run test` → **149 tests, 0 fallos**, 25 archivos, 8,66 s.
- Nota de entorno: durante la auditoría hubo procesos Maven concurrentes sobre el mismo
  `target/` (incluida una compilación mientras corría integración) que produjeron fallos espurios
  del tipo `NoClassDefFoundError: Set$SetBuilder` y `UnsatisfiableDependencyException`. La
  ejecución limpia y completa posterior (959/0) es la cifra válida; conviene no lanzar dos builds
  a la vez sobre este workspace.

## 7. Estado final tras la sesion de cierre (2026-12-16)

- Poda aplicada: 109 metodos redundantes eliminados; `CollectionControllerTest`, `NotificationControllerTest`, `ImportLockTest` y `AuthRateLimitBucketCleanupTest` retirados (estos dos ultimos reemplazados por integracion PostgreSQL real); cero `@MockitoSettings(LENIENT)` y cero `lenient()` en `setUp`.
- Endurecimiento: `DeckServiceH2IntegrationTest` -> `DeckServiceIntegrationTest`; Javadoc del smoke actualizado a V1-V23; `ScryfallImportRunnerTest` ya no afirma el `toString()` completo.
- Huecos cerrados en backend: `DeckCoverHttpIntegrationTest` (manual/derivada/ajena/publicada/D-077 y carpeta), `AuthConcurrencyIntegrationTest` (refresh y rate-limit reales + preflight CORS), `ReferenceDataHttpIntegrationTest` (CRUD formatos/tags), `CardCatalogHttpIntegrationTest` (`commander_only`, clamping, estados de legalidad y rarezas), `DeckReviewHttpIntegrationTest` (`read-all`, cola admin), ramas de usuario inexistente en `UserServiceImpl`, `CardRepositoryImpl.toLocalDate` cubierto, V23 tambien para contexto de token, y `EntityLifecycleTest` para `CardInDeckEntity`.
- Frontend: tests nuevos de `CardPage`, paginas auth/cuenta, `AppShell`, `AppErrorBoundary`, carga lazy y StrictMode; `DeckPage.test.tsx` dividido en 5 suites con helpers compartidos, sin selectores CSS Module ni `setTimeout(0)`; cobertura v8 con umbrales 76/70/67/79.
- E2E: Playwright en `e2e/` con un smoke real verde y job informativo en CI; documentado en `e2e/README.md`.
- Verificacion final: backend `1095` casos Surefire (877 en XML directo), 0 fallos; JaCoCo `4776/4810 = 99,29 %` lineas y `2268/2328 = 97,42 %` ramas (suelo 0.992/0.973); frontend `201` tests, 34 archivos; cobertura frontend statements 76,31 %, branches 70,29 %, functions 67,91 %, lines 79,38 %; E2E 1 passed.