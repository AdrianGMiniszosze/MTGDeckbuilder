# ARCHITECTURE_DECISIONS

Registro inicial de decisiones tecnicas (ADR lite) para `MTGDeckbuilder`.

## Formato

- **ID**: ADR-XXX
- **Estado**: Propuesta | Aceptada | Reemplazada
- **Fecha**: YYYY-MM-DD
- **Decision**: Que se decide
- **Contexto**: Problema y restricciones
- **Trade-offs**: Beneficios vs costos
- **Consecuencias**: Impacto tecnico/operativo
- **Alternativas consideradas**: Opciones descartadas

---

## ADR-001 - API-first con OpenAPI como fuente de verdad

- **Estado**: Aceptada
- **Fecha**: 2026-05-23
- **Decision**: Definir y mantener el contrato en `src/main/resources/api/openapi.yml` y generar artefactos con `scs-multiapi-maven-plugin`.
- **Contexto**: Se necesita consistencia entre consumidores API y backend, con menor deriva manual de DTOs.
- **Trade-offs**:
  - Beneficio: contrato explicito, versionable y validable.
  - Costo: disciplina de regeneracion y ajuste tras cambios en spec.
- **Consecuencias**:
  - Cambios de endpoint/modelo inician en OpenAPI.
  - Se evita editar manualmente codigo generado.
- **Alternativas consideradas**:
  - Code-first con anotaciones en controllers.
  - DTOs mantenidos manualmente sin codegen.

## ADR-002 - Reglas criticas de deck reforzadas en base de datos

- **Estado**: Reemplazada por ADR-007
- **Fecha**: 2026-05-23
- **Decision**: Mantener validaciones de legalidad/cantidad/tamano de seccion en trigger SQL (`check_card_quantity`) sobre `card_deck`.
- **Contexto**: Reglas de negocio sensibles (banned, restricted, Commander, sideboard size) deben cumplirse incluso si falla la capa aplicacion.
- **Trade-offs**:
  - Beneficio: integridad fuerte centralizada.
  - Costo: mayor complejidad para evolucionar reglas y tests.
- **Consecuencias**:
  - La app debe permanecer alineada con trigger y constraints.
  - Pruebas de integracion se vuelven obligatorias para cambios de reglas.
- **Alternativas consideradas**:
  - Validacion solo en servicios Java.
  - Validacion parcial app + constraints minimas en DB.

## ADR-003 - PostgreSQL + pgvector para embeddings de cartas

- **Estado**: Aceptada
- **Fecha**: 2026-05-23
- **Decision**: Persistir embeddings en columna `VECTOR(1536)` y usar PostgreSQL con extension `vector`.
- **Contexto**: El dominio requiere capacidades semanticas/similitud sobre cartas.
- **Trade-offs**:
  - Beneficio: vector search cerca de los datos relacionales.
  - Costo: dependencia de extension y setup especifico de entorno.
- **Consecuencias**:
  - Entornos deben soportar pgvector.
  - Migraciones y scripts deben preservar compatibilidad de dimension.
- **Alternativas consideradas**:
  - Motor vectorial externo.
  - Sin embeddings (busqueda solo textual).

## ADR-004 - Arquitectura por capas (contract/application/infrastructure/model)

- **Estado**: Aceptada
- **Fecha**: 2026-05-23
- **Decision**: Mantener separacion estricta de responsabilidades por capa.
- **Contexto**: Se busca mantener mantenibilidad y testabilidad con crecimiento de dominio.
- **Trade-offs**:
  - Beneficio: cambios mas localizados y claros.
  - Costo: mayor numero de clases/mapeos y disciplina de diseño.
- **Consecuencias**:
  - Controllers ligeros.
  - Logica en servicios/modelo, persistencia en infraestructura.
- **Alternativas consideradas**:
  - Enfoque anemico centrado en controllers.
  - Arquitectura monolitica sin separacion clara.

## ADR-005 - Estrategia de pruebas mixta (unit + integration)

- **Estado**: Aceptada
- **Fecha**: 2026-05-23
- **Decision**: Cobertura por capa (servicios/controladores/repositorios) mas pruebas de integracion para flujos de deck.
- **Contexto**: Reglas repartidas entre Java y SQL requieren verificacion cruzada.
- **Trade-offs**:
  - Beneficio: mayor confianza en cambios de negocio.
  - Costo: tiempo de ejecucion y mantenimiento de tests.
- **Consecuencias**:
  - Cambios en reglas de mazo deben actualizar tests de integracion.
  - Fallos de contrato y de persistencia se detectan antes de merge.
- **Alternativas consideradas**:
  - Solo unit tests.
  - Solo end-to-end sin pruebas por capa.

## ADR-006 - Flyway como fuente de verdad para migraciones de base de datos

- **Estado**: Aceptada
- **Fecha**: 2026-09-27
- **Decision**: Adoptar migraciones versionadas con Flyway como mecanismo canonico de evolucion del esquema. Los scripts historicos quedan como referencia/bootstrap temporal, pero los cambios nuevos deben entrar como migraciones versionadas.
- **Contexto**: Existe riesgo de deriva entre scripts SQL, entidades JPA y base de datos real. El nuevo roadmap de importacion masiva (Scryfall) requiere cambios frecuentes y auditables de esquema.
- **Trade-offs**:
  - Beneficio: historial reproducible, ordenado y trazable en PR/CI.
  - Costo: curva inicial de adopcion y disciplina para no editar migraciones ya aplicadas.
- **Consecuencias**:
  - Todo cambio de esquema nuevo debe incluir archivo de migracion en `src/main/resources/db/migration/`.
  - Estrategia de recuperacion preferida: roll-forward (nueva migracion correctiva).
  - CI debe fallar si una migracion no aplica en base limpia.
- **Alternativas consideradas**:
  - Mantener solo scripts SQL manuales.
  - Adoptar Liquibase en lugar de Flyway.

## ADR-007 - Mazos en borrador permisivos y publicacion estricta

- **Estado**: Aceptada, con la excepción de límite de copias definida en ADR-008
- **Fecha**: 2026-11-14
- **Decision**: Introducir `decks.status` (`draft` | `published`). Guardar un mazo no aplica reglas generales de formato ni de completitud; la legalidad se calcula como diagnostico (`GET /decks/{id}/validation`) y solo bloquea en `POST /decks/{id}/publish`. El límite de copias es la excepción documentada en ADR-008. El trigger `check_card_quantity` aplica reglas de formato unicamente a mazos publicados y conserva siempre las comprobaciones de integridad.
- **Contexto**: El veto actual impide guardar mazos en construccion y devuelve un unico mensaje sin identificar la carta culpable, lo que no permite a la interfaz mostrar que cartas son ilegales. La validacion Java existia pero no estaba cableada.
- **Trade-offs**:
  - Beneficio: el usuario guarda su trabajo siempre; el error se explica por carta; la BD sigue protegiendo lo que se publica.
  - Costo: la base de datos deja de garantizar que todo mazo almacenado sea legal; aparecen estado y endpoints nuevos; hay que actualizar el smoke test de Flyway.
- **Consecuencias**:
  - `V3__add_deck_status.sql` anade `status`, `published_at`, sus constraints y un indice.
  - `DeckValidationService` pasa a devolver `DeckValidationResult` en lugar de lanzar `InvalidDeckCompositionException` para reglas de formato.
  - Editar un mazo publicado lo devuelve a `draft`.
  - El contrato publica `status`, `validation_status` e `issues` por carta.
  - Detalle completo en `docs/DECK_VALIDATION_MODEL.md`.
- **Alternativas consideradas**:
  - Mantener el bloqueo al guardar (rechazada: peor experiencia y sin informacion accionable).
  - Permitir guardar y no validar nunca; validar solo en cliente (rechazada: sin garantia en servidor).
  - Tabla `deck_status` separada en lugar de columna en `decks` (rechazada: un estado por mazo no justifica tabla propia).

## ADR-008 - Límite de copias uniforme al escribir contenido de mazo

- **Estado**: Aceptada
- **Fecha**: 2026-12-26
- **Decision**: Toda escritura de contenido que cree o cambie filas en `main` o `sideboard` aplica el límite por `oracle_id`, incluida la edición individual, el reemplazo completo y la importación `merge`/`replace`. `maybeboard` no cuenta ni puede bloquear una edición por excesos existentes en las secciones contadas. Los borradores siguen permitiendo otras infracciones de formato y de completitud; estas se diagnostican y bloquean solo al someter/publicar.
- **Contexto**: `add` omitía el límite ya aplicado por `set` y `move`, mientras que estos podían rechazar una edición de `maybeboard` por un exceso previo en `main`/`sideboard`. Las rutas de reemplazo e importación también podían dejar inconsistencias entre operaciones.
- **Trade-offs**:
  - Beneficio: una misma identidad no puede exceder su límite mediante una ruta alternativa; editar `maybeboard` sigue siendo independiente.
  - Costo: una escritura nueva que mantenga o introduzca una cantidad excesiva en secciones contadas falla incluso si el mazo es un borrador.
- **Consecuencias**:
  - `POST /decks`, `PUT /decks/{id}`, add/set/move e importación de texto/URL verifican el contenido propuesto antes de confirmar la transacción.
  - `dry_run` de importación reporta el exceso sin escribir; `merge` y `replace` no persisten una operación que exceda el límite.
  - Los errores de tamaño, legalidad, restricciones de sección y completitud continúan siendo diagnósticos permisivos para borradores.
- **Alternativas consideradas**:
  - No aplicar límite alguno en borradores (rechazada: permite evadir el límite por `add`/import).
  - Aplicar todas las reglas de formato al guardar (rechazada: impide guardar borradores incompletos o todavía ilegales).

---

## Como usar este archivo

- Agrega una nueva entrada cuando una decision cambie arquitectura, datos, contratos o estrategia de pruebas.
- Si una decision se reemplaza, marca la anterior como `Reemplazada` y referencia la nueva.
- Mantener entradas cortas y verificables en PRs.
