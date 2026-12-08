# Auditoría de la suite de tests

- **Fecha:** 2026-12-08
- **Autor:** QA Staff Engineer (auditoría estática + línea base ejecutada)
- **Alcance:** `src/test`, `frontend/src/**/*.test.*`, `pom.xml` (JaCoCo), `.github/workflows/ci.yml`
- **Estado:** informe de solo lectura. No se ha modificado ningún test ni código de producción.
- **Método:** lectura de los 108 archivos de test del backend y 9 del frontend, conteo de casos y
  líneas, análisis de mocks/verificaciones, y una ejecución del job unitario sin Docker. Los tests de
  integración no se han ejecutado en esta auditoría (requieren Docker); se han revisado por lectura.

## 0. Veredicto

La suite **no es demasiado grande por volumen** (1,8 líneas de test por línea de producción), pero
**sí está mal distribuida**: alrededor del **61 % del código de test son unitarios con Mockito**,
y una parte importante de esos tests no prueba comportamiento del producto, sino el propio mock.
Los tests de integración que existen son buenos y cubren los flujos de más riesgo (autenticación,
visibilidad, colección, importación, validación de mazos). El problema es que conviven con una capa
grande de tests tautológicos que dan una falsa sensación de cobertura y penalizan cada refactor.

Los tres huecos que más riesgo concentran:

1. **Los endpoints de detalle de carta que usa el frontend no tienen ningún test HTTP con base de
   datos real**: `/cards/{id}`, `/legalities`, `/rulings`, `/printings` y `/cards/random` solo se
   prueban con servicio y mapper mockeados.
2. **La sesión del frontend (401 → refresh → reintento) no tiene test de integración de UI**; solo
   se prueba el cliente y el almacén de tokens por separado.
3. **La atomicidad de la rotación de refresh tokens y del rate limit no se prueba en concurrencia**,
   pese a ser controles de seguridad explícitos en D-046 y D-050.

Línea base: el job unitario arrancó con ~819 casos reales (la cifra inicial de 973 incluía
reportes Surefire obsoletos de ejecuciones anteriores). Tras aplicar la poda, la suite completa
queda en **863 casos (710 unitarios + 153 de integración/smoke), 0 fallos**. El detalle está en la
sección 6.

---

## 1. Diagnóstico de volumen

### 1.1 Cifras

> Las cifras de esta sección son el retrato del momento de la auditoría, antes de la poda. El
> estado aplicado y medido después está en la sección 6.

| Métrica | Backend | Frontend |
|---|---:|---:|
| Archivos de producción | 217 (12.184 líneas) | 46 archivos (9.062 líneas) |
| Archivos de test | 108 (21.646 líneas) | 9 (537 líneas) |
| Casos declarados | ~1.190 | 39 bloques |
| Casos ejecutados en el job unitario | 973 | 39 declarados |
| Ratio líneas test / producción | 1,78 : 1 | 0,06 : 1 |

Desglose del backend:

| Tipo | Archivos | Casos | Líneas | % del código de test |
|---|---:|---:|---:|---:|
| Unitarios con Mockito | 38 | 596 | 13.176 | 60,9 % |
| Integración real (Spring Boot o `@DataJpaTest` + PostgreSQL) | 21 | 220 | 6.029 | 27,9 % |
| Sin mocks ni Spring (modelo, reglas, mappers, configuración) | 49 | 359 | 2.441 | 11,3 % |

> Nota: las categorías se solapan (p. ej. `DeckValidationServiceTest` usa mocks pero prueba reglas
> reales). El dato relevante es que **596 casos (≈51 %) viven en clases con `MockitoExtension`**.

No hay un problema de escala: 973 tests unitarios se ejecutan en un job de CI razonable. El problema
es de **señal por test**.

### 1.2 Tests de repositorio que mockean el repositorio (75 casos, 1.324 líneas)

El bloque más claro de tests sin valor. El sujeto de prueba es el propio mock:

```java
@Mock private SetRepository setRepository;

when(setRepository.findById(1L)).thenReturn(Optional.of(entity));
Optional<SetEntity> result = setRepository.findById(1L);
assertThat(result).isPresent();     // afirma el stub, no la consulta
verify(setRepository).findById(1L); // verifica el stub
```

Archivos afectados:

| Archivo | Casos | Líneas |
|---|---:|---:|
| `infrastructure/CardRepositoryTest.java` | 14 | 276 |
| `infrastructure/CardInDeckRepositoryTest.java` | 9 | 157 |
| `infrastructure/CardTagRepositoryTest.java` | 8 | 135 |
| `infrastructure/DeckRepositoryTest.java` | 8 | 155 |
| `infrastructure/FormatRepositoryTest.java` | 8 | 139 |
| `infrastructure/SetRepositoryTest.java` | 8 | 134 |
| `infrastructure/TagRepositoryTest.java` | 8 | 134 |
| `infrastructure/UserRepositoryTest.java` | 12 | 194 |

Qué NO detectan si el código se rompe:

- Renombrar o romper una `@Query` de `SetRepository.findAllOrdered` (el test usa el método mockeado).
- Cambiar la semántica de `CardRepository.searchCardsWithDetailedCriteria`, `existsByEmail`,
  `sumQuantitiesByDeckIds`, etc.
- Cambiar índices, nulabilidad o el `ORDER BY` de cualquier consulta derivada.

Los repositorios ya tienen cobertura real en `CardRepositorySearchIntegrationTest`,
`SetRepositoryIntegrationTest`, `CardInDeckRepositoryExtendedTest`, `CardLegalityRepositoryTest`
y en los flujos HTTP. Estos ocho archivos son redundantes y deben eliminarse.

### 1.3 El falso test de flujo completo

`integration/FullWorkflowMockTest.java` (5 casos, 299 líneas) mockea `UserController`,
`CardController` y `DeckController`, y después:

- afirma valores que devolvió el propio stub;
- implementa **dentro del test** `validateDeckConstruction`, `validateVariantQuantities`,
  `validateCommanderDeckRules` y `exportDeckToString`;
- valida esas funciones locales, no las de producción.

Pasaría verde aunque los servicios de validación y exportación no existieran. Es el único archivo
con casos del paquete `integration` que no es una prueba de integración, y su nombre induce a error.

### 1.4 Duplicación por capas y entre suites

| Solapamiento | Detalle |
|---|---|
| `DeckValidationServiceTest` (72) vs `DeckValidationIntegrationTest` (29) | Repiten "contar copias en main+sideboard", "ignorar maybeboard", "no avisar si el formato no rastrea legalidad" y "mazo draft bajo el mínimo". |
| `CardImportIntegrationTest` (8) vs `CardImportServiceIntegrationTest` (12) | Ambos prueban "importar dos veces sin duplicar" y "marcar obsoletas y reactivar". |
| `infrastructure/CardEntityMapperTest` vs `infrastructure/mapper/CardEntityMapperTest` | Dos archivos con el mismo nombre y el mismo mapper (campos distintos). |
| `UserServiceImplTest` vs `UserRepositoryTest` | Los 6 finders + 2 `existsBy` del servicio se limitan a delegar en el repositorio. |
| `FormatServiceImplTest`, `SetServiceImplTest`, `TagServiceImplTest` | Repiten el patrón CRUD "encuentra / no encuentra / crea / actualiza / borra" sobre mocks. |
| `GlobalExceptionHandlerTest` (42) | Un test por excepción que repite exactamente las mismas 6 aserciones. |

### 1.5 Tests triviales o acoplados a detalles internos

| Archivo / test | Problema |
|---|---|
| `model/ValidationStatusTest.java` | Afirma los tres literales del enum. Un cambio de contrato lo detecta el test HTTP; este no aporta. |
| `infrastructure/exception/DomainExceptionTest.java` (6) | Afirma literales de `getMessage()` de excepciones. Duplica lo que ya comprueba el handler. |
| `MtgdeckbuilderApplicationTest.java` | Mockea estáticamente `SpringApplication.run` y verifica la llamada. Prueba el framework, no la app. |
| `RulingImportDaoTest.java` | Un test que hace que `JdbcTemplate` devuelva `null` y comprueba que se convierte en 0. |
| `ScryfallImportRunnerTest.shouldBuildForSpring` | `assertThat(new ScryfallImportRunner(...)).isNotNull()`. |
| `JacksonConfigTest.shouldConstructThePasswordMixin` | Instancia una clase anónima y comprueba que no es null. |
| `CardServiceImplTest.shouldExposeAliasMethods` | Verifica que `findById`/`create` delegan. |
| `AuthRateLimitBucketCleanupTest` | Afirma la cadena SQL exacta (`DELETE FROM ... WHERE updated_at < ?`). Cualquier reformateo rompe el test. |
| `ImportLockTest` (5) | Afirma la secuencia exacta de llamadas JDBC (`prepareStatement`, `executeQuery`, `close`). Prueba el guion del mock; la lógica de liberar una sola vez sí vale, pero está sobremodelada. |
| `ScryfallImportRunnerTest.shouldDescribeSummary` | Afirma el `toString()` completo con 14 contadores. Se rompe por un cambio cosmético del log. |
| `DeckValidationIntegrationTest.shouldSetupTestDataCorrectly` | Verifica su propio fixture; si el fixture está mal, los demás tests ya fallan. |
| `AuthRateLimitPropertiesTest` | Hardcodea los 11 límites por defecto, también presentes en producción y en la documentación. Es un detector de cambios deliberado; se mantiene, pero conviene saberlo. |

---

## 2. Calidad real: comportamiento vs. implementación

Principio aplicado (TDD): **un test vale lo que vale su rojo**. Si no se puede describir el cambio de
producción que lo hace fallar —y comprobarlo—, es documentación ejecutable del código actual, no una
prueba. Ese criterio clasifica las secciones siguientes.

### 2.1 Tests que pasarían con el código roto

| Test | Por qué no detecta la rotura |
|---|---|
| Los 8 `*RepositoryTest` con `@Mock` | El repositorio es el mock. Ninguna consulta se ejecuta. |
| `FullWorkflowMockTest` (5) | Los controladores son mocks y la validación/export se implementa en el test. |
| `CardServiceImplTest` (búsquedas, detalle, printings, rulings) | `CardEntityMapper` es mock; las aserciones leen el DTO que el test inyectó. Si el mapper real perdiera campos, el test sigue verde. |
| `CardControllerTest`, `DeckControllerTest`, `*ControllerTest` | El mapper de contrato es mock; el JSON real (nombres snake_case, `null` omitidos) no se ejerce. |
| `FormatServiceImplTest.shouldGetAllFormats` | El mapper devuelve una lista preparada; la aserción comprueba esa lista, no el mapeo. |
| `UserServiceImplTest` (finders CRUD) | Si `findByEmail` devolviera el usuario equivocado, el mock gobierna el resultado. |
| `ImportLockTest` | Si el SQL de `pg_try_advisory_lock` cambiara por uno incorrecto, el test seguiría verde. |
| `AuthRateLimitBucketCleanupTest` | Comprueba el SQL como texto; una consulta sintácticamente rota que coincida con el string pasaría hasta producción. |

Conclusión: **esos tests no prueban el producto, prueban el doble de prueba**, y en conjunto dan
una cobertura de líneas alta sin cubrir el riesgo real.

### 2.2 Tests frágiles (se rompen sin cambio de comportamiento)

- Aserciones sobre SQL literal o secuencia exacta de JDBC (`AuthRateLimitBucketCleanupTest`,
  `ImportLockTest`).
- `verifyNoInteractions(this.cardRepository, this.setRepository)` y
  `verify(..., never()).findByDeckIdIn(...)` en `DeckServiceImplTest`: cualquier refactor interno de
  la carga de resúmenes los rompe.
- `verify(this.cardEntityMapper).updateEntity(updatedFormat, this.testFormatEntity)` en
  `FormatServiceImplTest`: acopla el test a la firma interna del mapper.
- `ImportSummary.toString()` completo en `ScryfallImportRunnerTest`.
- Duplicación de constantes (20/5 min login, 10/h registro, etc.) entre test, producción y docs:
  cambiar un límite obliga a tocar tres sitios.
- Varios tests construyen `PageRequest.of(0, 10)` y lo comparan por igualdad dentro del service
  (`eq(pageable)`), lo que fija el layout de paginación aunque el comportamiento sea correcto.

### 2.3 Tests que sí prueban comportamiento (conservar)

- `FlywayMigrationSmokeIntegrationTest`: esquema canónico, seeds, constraints y triggers.
- `SchemaValidationIntegrationTest`: detecta drift entidad ↔ migración.
- `AuthIntegrationTest`: registro, login, verificación, rotación del refresh, reuso, logout,
  cambio de contraseña y doble opt-in de email, sobre HTTP real y PostgreSQL.
- `SecurityIntegrationTest`: matriz de visibilidad y autorización (D-048), CORS con credenciales.
- `CollectionIntegrationTest`: identidad de fila, merge, filtros, aislamiento entre usuarios.
- `DeckFolderIntegrationTest` y flujos de duplicado en `DeckValidationIntegrationTest`.
- `CardRepositorySearchIntegrationTest`: búsqueda, filtros y deduplicación reales.
- `DeckValidationServiceTest` + `CommanderRulesTest` + `CompanionRulesTest` + `CopyLimitRulesTest`:
  reglas de negocio puras, rápidas y con casos límite bien elegidos.
- `ContractConformanceTest`: evita el 501 silencioso de operaciones sin override. Es barato y de alto
  valor.
- Frontend `client.test.ts`: coalescing de refresh, reintento único, `navigator.locks`, hint de
  sesión y degradación sin `localStorage`. Es el mejor test del frontend.
- Frontend `i18nParity.test.ts`, `errors.test.ts`, `deckLibrary.test.ts`: comportamiento puro.

---

## 3. Huecos críticos

### 3.1 Backend: detalle de carta sin prueba HTTP/DB

El frontend (`frontend/src/pages/CardPage.tsx`, `CardPrintings.tsx`, `AddToDeckPanel.tsx`) depende de:

- `GET /cards/{id}`
- `GET /cards/{id}/legalities`
- `GET /cards/{id}/rulings`
- `GET /cards/{id}/printings?pagesize&pagenumber&q`
- `GET /cards/random?count&rarity&type&format_id`

Ninguno tiene test con `MockMvc` + PostgreSQL. Solo existen unitarios con servicio y mapper mockeados
(`CardControllerTest`, `CardServiceImplTest`). Un fallo de serialización, de nombre de parámetro o de
consulta (p. ej. rulings por `oracle_id` en vez de `card_id`, o el filtro `q` de printings) llega al
usuario sin que CI lo note.

### 3.2 Backend: filtros de `/cards` y `/cards/search` sin binding probado

`AGENTS.md` advierte de que el generador emite `@RequestParam` sin nombre y de que un filtro puede
desaparecer en silencio. Los filtros de `/cards` (`cmc_min`, `power_min`, `toughness_max`, `set_id`,
`format_id`, `text_contains`, `keywords`, `is_foil`, `is_promo`, `include_obsolete`, etc.) solo están
cubiertos por unitarios que llaman al controller con los parámetros ya resueltos. Ningún test HTTP
envía los nombres del spec (`cmc_min`, no `cmcMin`). Un filtro mal anotado devolvería la lista
completa sin error visible.

### 3.3 Backend: resúmenes de mazos por HTTP

`GET /decks/summaries` es la llamada que usa `frontend/src/api/decks.ts` para "Mis mazos", pero el
test de servicio invoca `getSummaryPage` directamente y `DeckFolderIntegrationTest` no usa ese
endpoint. No se prueba el binding de `user_id`, `status`, `pagesize`/`pagenumber`, ni el JSON de
`folder_id`, `cover_art_crop_url` y contadores. Tampoco hay un test que garantice el límite de 3
consultas por página a nivel HTTP (solo a nivel de servicio).

### 3.4 Seguridad: concurrencia no cubierta

- **Rotación de refresh (D-046):** no hay test con dos refresh simultáneos sobre la misma cookie.
  El comportamiento esperado (exactamente uno gana y el reuso revoca las sesiones) es una condición
  de carrera; los tests secuenciales no la demuestran.
- **Rate limit (D-050):** `AuthRateLimitServiceTest` mockea el repositorio y los tests HTTP son
  secuenciales. Un `SELECT` + `UPDATE` no atómico puede dejar pasar más peticiones de las permitidas
  bajo carga y ningún test lo detectaría.
- **CORS:** se prueba el origen permitido en una petición normal, pero no el preflight `OPTIONS` con
  credenciales, que es el caso que rompe el navegador.

### 3.5 Frontend: capa de UI sin tests

- 29 archivos `.tsx` (páginas, `SessionProvider`, `AddToDeckPanel`, `CardSearchCombobox`,
  `GlobalSearch`, `Pagination`, formularios de auth) **sin un solo test de componente**.
- No se prueba el flujo real de sesión: primera carga con hint → refresh → `/auth/me`, 401 en una
  query → refresh → reintento, segundo 401 → sesión limpiada y UI deslogueada. `SessionProvider`
  concentra esa lógica y no está cubierto.
- No hay E2E (Playwright/Cypress) que arranque backend y frontend juntos. El contrato se protege con
  `schema.d.ts` regenerado en CI, pero eso solo valida tipos: no valida que el runtime devuelva los
  campos ni que los query params se llamen como toca.

### 3.6 Frontend: módulos de API sin tests

`cards.ts`, `decks.ts`, `sets.ts` y `auth.ts` no tienen tests. Es exactamente donde vive la
inconsistencia deliberada del contrato (`pagesize`/`pagenumber` en casi todo, `pageSize`/`pageNumber`
en `/sets`) y donde un mapeo manual (`formatId` → `format_id`, `user_id`, `q`) puede desviarse sin
que TypeScript lo note si el parámetro es opcional.

### 3.7 Huecos menores

- CRUD de referencia (`/formats`, `/tags`) solo se prueba en unitarios con mocks y en autorización;
  no hay test de persistencia real (riesgo bajo, son admin-only).
- No hay test de arranque con `prod` real (los validadores de configuración sí están cubiertos).
- No hay medición de mutación (PIT); por eso los tests tautológicos sobreviven sin que nadie lo note.

---

## 4. Plan de poda y mejora

### Fase 0 — Preparación

1. Ejecutar y guardar la línea base (hecho: 973 tests, 0 fallos).
2. Anotar el tiempo del job unitario y del de integración antes de tocar nada.
3. Congelar nuevas incorporaciones de tests de repositorio con mocks.

### Fase 1 — Eliminar (≈146 casos, ≈2.400 líneas)

| Acción | Archivo | Casos |
|---|---|---:|
| Borrar archivo | `src/test/.../infrastructure/CardRepositoryTest.java` | 14 |
| Borrar archivo | `.../infrastructure/CardInDeckRepositoryTest.java` | 9 |
| Borrar archivo | `.../infrastructure/CardTagRepositoryTest.java` | 8 |
| Borrar archivo | `.../infrastructure/DeckRepositoryTest.java` | 8 |
| Borrar archivo | `.../infrastructure/FormatRepositoryTest.java` | 8 |
| Borrar archivo | `.../infrastructure/SetRepositoryTest.java` | 8 |
| Borrar archivo | `.../infrastructure/TagRepositoryTest.java` | 8 |
| Borrar archivo | `.../infrastructure/UserRepositoryTest.java` | 12 |
| Borrar archivo | `.../integration/FullWorkflowMockTest.java` | 5 |
| Borrar archivo | `.../model/ValidationStatusTest.java` | 1 |
| Borrar archivo | `.../infrastructure/exception/DomainExceptionTest.java` | 6 |
| Borrar archivo | `.../MtgdeckbuilderApplicationTest.java` | 1 |
| Borrar archivo | `.../infrastructure/importer/RulingImportDaoTest.java` | 1 |
| Borrar test | `ScryfallImportRunnerTest.shouldBuildForSpring` | 1 |
| Borrar test | `JacksonConfigTest.shouldConstructThePasswordMixin` | 1 |
| Borrar test | `CardServiceImplTest.shouldExposeAliasMethods` | 1 |
| Borrar test | `DeckValidationIntegrationTest.shouldSetupTestDataCorrectly` | 1 |
| Fusionar | `UserServiceImplTest`: los 6 finders y los 2 `existsBy` → 2 tests | −6 |
| Fusionar | `FormatServiceImplTest`: 4 finders → 1 | −3 |
| Fusionar | `SetServiceImplTest`: 4 finders → 1 | −3 |
| Fusionar | `TagServiceImplTest`: 4 finders → 1 | −3 |
| Fusionar | `infrastructure/CardEntityMapperTest` dentro de `infrastructure/mapper/CardEntityMapperTest` | 2 archivos → 1 |
| Fusionar | `DeckValidationIntegrationTest`: quitar 3 escenarios de reglas ya cubiertos por el unitario | −3 |
| Fusionar | `CardImportIntegrationTest`: quitar "importar dos veces sin duplicar" (ya está en el de servicio) | −1 |
| Reescribir | `GlobalExceptionHandlerTest`: tabla parametrizada de (excepción, status, código) | 42 → 13 métodos / 40 invocaciones |

Notas sobre casos concretos:

- `RulingImportDaoTest` y `DomainExceptionTest` se borran porque no ejecutan SQL real ni lógica de
  negocio. Si se quiere conservar el contrato de mensajes, mover dos aserciones al handler de errores.
- Los finders de `Format`, `Set`, `Tag` y `User` se reducen a "existe" y "no existe" en un solo test
  por servicio; el resto es delegación idéntica.
- `DeckValidationIntegrationTest.shouldSetupTestDataCorrectly` solo valida el fixture.

Criterio aplicado: si el test no falla al romper la implementación, no es un test.

> Efecto colateral esperado: al borrar tests tautológicos bajará la cobertura de líneas y
> `jacoco:check` fallará hasta recalibrar el suelo. La poda y el ajuste del suelo deben ir en el
> mismo PR para no dejar `master` en rojo.

### Fase 2 — Detalle de las fusiones (≈−290 líneas)

- **`GlobalExceptionHandlerTest`**: una `@ParameterizedTest` con
  `MethodSource` de excepciones y un `assertMapped` común. Dejar aparte los casos especiales
  (validación agregada, `Retry-After`, `Max-Age=0`).
- **`DeckValidationServiceTest` vs `DeckValidationIntegrationTest`**: el unitario se queda con las
  reglas puras (rápido, sin DB); el de integración se queda con acceso a repositorios y endpoints.
  Eliminar los escenarios repetidos, no los dos lados.
- **Importación**: `CardImportIntegrationTest` se queda con DAO/reader (hijos, set code, staging,
  lock); `CardImportServiceIntegrationTest` se queda con el ciclo completo y los contadores.
- **Renombrar** `DeckServiceH2IntegrationTest` → `DeckServiceIntegrationTest`. El nombre miente
  desde la migración a Testcontainers y despista en los filtros de CI.
- **`AuthRateLimitPropertiesTest`**: mantener, pero mover las constantes a una tabla compartida o
  aceptar explícitamente que es un test de configuración.

### Fase 3 — Añadir 5 tests de alto valor

| # | Test | Qué cubre | Qué rotura habría evitado |
|---|---|---|---|
| 1 | `CardCatalogHttpIntegrationTest` (`@SpringBootTest` + `MockMvc` + PostgreSQL) | `GET /cards` y `/cards/search` con los nombres del spec (`cmc_min`, `power_min`, `set_id`, `format_id`, `include_obsolete`, `q`...), más `/cards/{id}`, `/legalities`, `/rulings`, `/printings` y `/cards/random` con datos reales: snake_case, 404, paginación, rulings por `oracle_id`, random sin obsoletas | El flujo principal del catálogo y la ficha de carta del frontend, y el binding silencioso de filtros. Hoy solo hay mocks. |
| 2 | `DeckSummariesHttpIntegrationTest` | `GET /decks/summaries?user_id&status&pagesize` con mazos en carpetas y portadas; visibilidad de borradores privados; contadores; ≤3 consultas por página | El listado de "Mis mazos" y la portada derivada (D-064/D-065). |
| 3 | `frontend/src/api/contract.test.ts` | Con `fetch` stubbeado, invocar `searchCards`, `getCardPrintings`, `listDraftDecks`, `listSets` y afirmar la URL exacta: `pagesize`/`pagenumber` vs `pageSize`/`pageNumber`, `user_id`, `format_id`, `q` | Un typo de query param que TypeScript no ve y que deja filtros vacíos. |
| 4 | `frontend/src/session/SessionProvider.test.tsx` (con `createRoot`, como el test del hook) | Primera carga con hint, refresh single-flight bajo StrictMode, 401 → refresh → reintento, segundo 401 → sesión limpiada y render deslogueado, fallo de `signIn` revoca la cookie | La lógica de sesión que hoy solo está probada por piezas (`tokenStore`, `client`). |
| 5 | `AuthConcurrencyIntegrationTest` | N refresh paralelos con la misma cookie (exactamente uno gana; el reuso revoca), N logins paralelos contra el rate limit (no se supera el cupo) y preflight `OPTIONS` con credenciales | Condiciones de carrera en D-046/D-050 y CORS, hoy no verificadas. |

Opcional para una fase posterior: un smoke E2E (`Playwright`) que arranque `docker compose` +
`vite preview` y recorra registro → búsqueda → ficha → añadir a mazo. No sustituye a los cinco
anteriores; los complementa.

### Fase 4 — Evitar que vuelva a acumularse

1. **Regla de mock:** ningún test puede mockear el tipo bajo prueba. Los repositorios solo se prueban
   con `@DataJpaTest`/`@SpringBootTest`; si no hay DB, no se prueba el repositorio.
2. **Regla de valor:** cada test debe nombrar el cambio de producción que lo haría fallar. Si no se
   puede nombrar, no se escribe.
3. **JaCoCo:** el suelo previo (100 % líneas, 97,2 % ramas) premiaba cubrir líneas, no riesgos. La
   política de ratchet es razonable, pero la cobertura no debe ser el único criterio: añadir un
   suelo por clase en los paquetes críticos (`application/implement`, `infrastructure/security`) y
   acompañarlo de mutación (punto 4). Si se mantiene el 100 %, que sea con tests de comportamiento,
   no con un test por línea.
4. **Mutación:** ejecutar PIT de forma puntual sobre `application/implement` y `model` (no en cada
   PR si el tiempo es alto). Un mutante superviviente en `DeckValidationService` o `AuthServiceImpl`
   es una señal mucho más fuerte que la cobertura de línea.
5. **CI:** mantener el gate de `schema.d.ts` y añadir el test 3 (contrato de query params) al job
   `frontend`.
6. **Plantilla de PR:** casilla "¿este test falla si rompo la implementación?" y "¿mockea el sujeto
   de prueba?".

### Fase 5 — Verificación

Tras aplicar Fase 1–3, comprobar en este orden:

```powershell
# Unidad (rápido, sin Docker)
.\mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false

# Integración (Docker Desktop arriba)
.\mvnw.cmd test "-Dtest=*IntegrationTest,!FlywayMigrationSmokeIntegrationTest,CardLegalityRepositoryTest,CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true

# Migraciones
.\mvnw.cmd test -Dtest=FlywayMigrationSmokeIntegrationTest -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true

# Cobertura
.\mvnw.cmd jacoco:report jacoco:check

# Frontend
cd frontend
npm run test
npm run typecheck
```

Criterios de aceptación de la poda:

- El job unitario baja al menos un 10 % de tiempo sin perder ningún test de integración.
- Los 5 tests nuevos fallan si se muta a mano su comportamiento (comprobar el rojo antes del verde).
- `jacoco:check` sigue en verde con el suelo ajustado.
- Ningún archivo `*RepositoryTest` contiene `@Mock` de su propio repositorio.

---

## 5. Anexo: mapa rápido de la suite

| Paquete / carpeta | Archivos | Valor |
|---|---:|---|
| `contract/` (+ `config/`) | 18 | Medio: cubre status y defaults, pero con mappers mockeados. Conservar, reforzar en HTTP. |
| `application/` (incl. `implement/` e `importing/`) | 24 | Mixto: reglas de mazo y colección son excelentes; CRUD de format/set/tag/user es delegación. |
| `infrastructure/` (raíz) | 15 | Aquí está el grueso a podar (8 repos mockeados) y también los mejores tests de repositorio real. |
| `infrastructure/security/` | 16 | Bueno en validación de propiedades y handlers; frágil en SQL/JDBC; falta concurrencia. |
| `infrastructure/importer/` | 4 | `ImportLockTest` sobremodelado; el resto útil. |
| `model/` | 4 | `CardColorTest` y `CardSearchCriteriaTest` con valor; `ValidationStatusTest` y `DeckValidationResultTest` marginales. |
| `integration/` | 17 | El activo real del proyecto. Un solo intruso (`FullWorkflowMockTest`). |
| `frontend/src/api/` | 3 tests | Muy buenos, pero no cubren los módulos de API (`cards`, `decks`, `sets`, `auth`). |
| `frontend/src/{components,pages,session}` | 0 tests | Hueco principal del frontend. |

---

## 6. Estado de aplicación (2026-12-08)

Se aplicó la Fase 1 y el recalibrado de `jacoco:check`. **No se modificó código de producción.**

### 6.1 Cambios aplicados

Archivos eliminados (14):

- Los 8 `*RepositoryTest` que mockeaban su propio repositorio.
- `integration/FullWorkflowMockTest.java`.
- `model/ValidationStatusTest.java`.
- `infrastructure/exception/DomainExceptionTest.java`.
- `MtgdeckbuilderApplicationTest.java`.
- `infrastructure/importer/RulingImportDaoTest.java`.
- `infrastructure/CardEntityMapperTest.java` (fusionado en `infrastructure/mapper/CardEntityMapperTest`).

Tests eliminados o fusionados dentro de archivos existentes:

- `ScryfallImportRunnerTest.shouldBuildForSpring`.
- `JacksonConfigTest.shouldConstructThePasswordMixin`.
- `CardServiceImplTest.shouldExposeAliasMethods`.
- `DeckValidationIntegrationTest`: `shouldSetupTestDataCorrectly` y tres escenarios de reglas ya
  cubiertos por `DeckValidationServiceTest` (copias entre secciones, copias por `oracle_id`,
  maybeboard).
- `UserServiceImplTest`: 8 finders/existence → 2 tests.
- `FormatServiceImplTest`, `SetServiceImplTest`, `TagServiceImplTest`: 4 finders → 1 test cada uno.
- `GlobalExceptionHandlerTest`: 42 tests → 13 métodos (40 invocaciones) con tablas parametrizadas.

Desviación consciente del plan:

- `CardImportIntegrationTest` **no se borró**: contiene la única verificación de mapeo de hijos,
  legalidades y caras del importador. Se eliminó solo el segundo pase de idempotencia (ya cubierto
  por `CardImportServiceIntegrationTest`) y se renombró el test a
  "Should import card rows with their children and legalities".

### 6.2 Métricas verificadas

| Métrica | Antes | Después |
|---|---:|---:|
| Casos unitarios | 819 | 710 |
| Casos integración + smoke | 157 | 153 |
| Total ejecutado | 976 | 863 |
| Fallos | 0 | 0 |
| Líneas de test backend | 21.646 | 19.520 |
| Cobertura de líneas | 100 % | 99,28 % (4.117/4.147) |
| Cobertura de ramas | 97,27 % | 97,18 % (2.031/2.090) |
| Suelo JaCoCo | 1,0 / 0,972 | 0,99 / 0,97 |
| Tests frontend | 44 | 44 |

Comandos ejecutados (Docker 29.10.1, API `1.57`):

```powershell
.\mvnw.cmd test "-Dtest=*Test,!*IntegrationTest,!CardLegalityRepositoryTest,!CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false
.\mvnw.cmd test "-Dtest=*IntegrationTest,!FlywayMigrationSmokeIntegrationTest,CardLegalityRepositoryTest,CardInDeckRepositoryExtendedTest" -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true "-Dapi.version=1.57"
.\mvnw.cmd test -Dtest=FlywayMigrationSmokeIntegrationTest -DfailIfNoTests=false -DforkCount=1 -DreuseForks=true "-Dapi.version=1.57"
.\mvnw.cmd jacoco:check
cd frontend; npm run test
```

Todas en verde. El `jacoco.exec` se borró antes de la medición final para no arrastrar datos de
tests eliminados.

### 6.3 Cobertura residual no cubierta (aceptada)

Las 30 líneas sin cubrir son glue o contratos triviales que solo cubrían los tests eliminados:

- `MtgdeckbuilderApplication.main` (2 líneas) y el constructor de 2 argumentos de
  `ScryfallImportRunner` (2).
- Constructores alternativos de excepciones de dominio (22 líneas): mensajes por id, por nombre y
  por causa.
- Métodos alias de `CardService` (2), `ValidationStatus.getValue` (1) y la línea del mixin de
  `JacksonConfig` (1).

Si en el futuro se quiere volver a exigir 100 % de líneas, el primer paso razonable es un test
parametrizado de mensajes de excepción (6 casos), no seis tests separados.

### 6.4 Pendiente

- Fase 2: renombrar `DeckServiceH2IntegrationTest` → `DeckServiceIntegrationTest`.
- Fase 3: los 5 tests de alto valor (catálogo HTTP, resúmenes HTTP, contrato de query params,
  sesión UI y concurrencia de auth).
- Fase 4: PIT sobre `application/implement` y `model`, y checklist de PR.

