# Plan: etiquetado canónico de cartas — `B-CARD-TAGS ↔ F-CARD-TAGS`

- **Creado:** 2026-12-18; **actualizado:** 2026-12-29
- **Estado:** Fases 1–2, revisión documental 3.1, etiqueta única (V28), pipeline/revisión API backend 3.2 (V29), convención única de claves (V33/#63), endurecimiento batch (V34/#64), siembra determinista del vocabulario (V35) y UI frontend de panel/ficha hechas; bucle de correcciones humanas 3.4 definido y pendiente de implementación; golden set v0.3 (30 casos) aprobado por producto y vigente (v0.2 queda como histórico/referencia). Gate de proveedor/modelo, piloto 3.3 y Fase 6 siguen pendientes.
- **Pareja:** `B-CARD-TAGS ↔ F-CARD-TAGS`, registrada en `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`.
- **Entregas mergeadas:** #24 (modelo canónico y contratos backend), #30 (evidencia Tagger), #25 (panel admin y visualización pública), #55 (etiqueta única en inglés en V28/API/UI), #56 (pipeline aislado V29 y API admin de revisión), #63 (convención única de claves con guiones bajos en V33 y plan de siembra) y #64 (streaming/checkpoint, estado failed, adaptador resiliente, coste y supersede en V34).
- **Relacionado:** `docs/DECISION_LOG.md`, `docs/DATA_IMPORT.md`, `docs/backend-plan.md`, `frontend/PLAN.md`, `docs/PROMPT_TEMPLATE.md`.
- **Documentos aprobados por producto:** [`docs/card-tags-playbook-v0.2.md`](card-tags-playbook-v0.2.md), [`docs/card-tags-golden-set-v0.3.md`](card-tags-golden-set-v0.3.md) (golden set vigente: 30 casos; conserva los 13 de v0.2 sin cambios y añade 17 nuevos de borde) y [`docs/card-tags-golden-set-v0.2.md`](card-tags-golden-set-v0.2.md) (histórico/referencia). Son referencia documental revisable e iterable, no ground truth de modelo/CI, benchmark estadístico ni autorización para ejecutar agente/LLM o sembrar vocabulario.
- **Fuera de esta pareja:** `B-SEMANTIC-AI ↔ F-SEMANTIC-AI` (CR/RAG, aparcado), filtros públicos por tag, recomendador de mazos, embeddings/pgvector.
- **Regla de trabajo:** este documento es el contexto de producto y fases para las sesiones backend y frontend; no contiene código de implementación. El esquema exacto, endpoints, DTOs internos y framework de LLM los decide la sesión receptora respetando las decisiones fijas y la arquitectura del repo.

## 0) Objetivo y alcance

**Objetivo:** que el catálogo global de cartas tenga un vocabulario canónico de tags atómicos, asignados a cada carta Oracle con intensidad, confianza y evidencia mediante una combinación de Scryfall Tagger y un agente etiquetador, revisables por un administrador y visibles de forma resumida en la ficha de la carta.

**Decisiones fijas:**

- Los tags son **globales del catálogo**. La colección de cada usuario no define tags; solo se usará más adelante para filtrar candidatos del recomendador.
- Se etiqueta por **identidad Oracle** (`oracle_id`); las impresiones comparten las asignaciones. Si una carta no tiene `oracle_id`, se usa un fallback por `card_id`.
- Los tags son **atómicos**, en tres familias: **efecto** (ramp, robo, mill, reanimación, mata-criatura…), **condición/disparador** (al entrar, al morir una criatura, al lanzar artefacto, al milar…) y **afinidad** (le importan artefactos, fichas, contadores +1/+1…).
- **No se etiquetan hechos de la carta**: coste, color, tipo/subtipo, fuerza, lealtad, keywords, rareza, set, legalidad, precio y texto ya son datos estructurados y no se duplican como tags.
- **No existen tags de arquetipo, estrategia o sinergia** (“Aristocrats”, “Voltron”, “Stax”, “Spellslinger”…) ni relaciones estáticas de sinergia entre tags. El recomendador futuro calculará peso contextual y sinergias en caliente.
- El vocabulario canónico usa clave, etiqueta única y definición en inglés, además de aliases, familia y visibilidad. V28 aplicó el cambio de contrato/datos/UI a `label` único y eliminó `label_es`/`label_en`. La UI general sigue ES/EN; la etiqueta canónica del tag no se traduce.
- Cada asignación carta–tag tiene: **intensidad** (fuerte/media/débil), **confianza** (alta/media/baja), fuente, versión del vocabulario, playbook/modelo si procede y evidencia. La intensidad indica cómo de central es ese efecto en esa carta, **no si la carta es buena, barata o eficiente**. La confianza es para revisión admin.
- No se persiste ningún **peso contextual de mazo**. El futuro recomendador lo calculará en caliente.
- **Tagger de Scryfall es evidencia interna**, nunca un tag visible al usuario. Sus tags no crean automáticamente tags nuestros. Un tag nuevo solo nace por propuesta aprobada por admin/alias.
- **Ficha pública:** solo se muestran tags canónicos de efecto marcados como visibles; los 5 más fuertes por intensidad y el resto en “Ver todos”. Condiciones, afinidades, Tagger, evidencia y confianza quedan fuera de la vista pública.
- **Admin:** pantalla básica de gestión de vocabulario, revisión de propuestas y corrección de asignaciones. Los filtros por tag en explorador/colección/editor no entran en esta fase.
- Quedan fuera: recomendador de mazos, generación de mazos, embeddings/pgvector, búsqueda semántica, CR/RAG, filtros públicos por tag y etiquetado por colección.

**Decisiones del lado receptor:**

- Esquema exacto de tablas, endpoints, DTOs y nombres internos, respetando OpenAPI primero, Flyway inmutable, capas `contract → application → infrastructure → model` y `ContractConformanceTest`.
- Framework/cliente LLM (por ejemplo Spring AI 1.x o LangChain4j): el backend lo evalúa y documenta; debe quedar aislado y desactivado limpiamente si no hay configuración.
- Si se guarda jerarquía de clasificación de tags (taxonomía “es un tipo de”, nunca sinergia), su forma concreta.
- Detalle de orden/desempate de tags visibles y diseño visual del panel admin.

**Estado de la pareja (actualizado tras #55/#56 y revisión documental v0.2):**

- `V26__canonical_card_tags.sql` define el vocabulario canónico y sus asignaciones; `V27__scryfall_tagger_evidence.sql` conserva snapshots locales de Tagger; `V28__canonical_card_tag_single_label.sql` renombra `label_en` a `label` y elimina `label_es` en tags y propuestas; `V29__card_tagging_pipeline.sql` añade snapshots, ejecuciones, items, recomendaciones y gaps; `V33__canonical_card_tag_key_convention.sql` normaliza claves/aliases/propuestas/`suggested_key` con guiones heredados a guiones bajos y fija los checks SQL a `^[a-z0-9]+(_[a-z0-9]+)*$`; `V34__tagging_batch_resilience.sql` añade `error_code` y checkpoint (`checkpoint_oracle_id`, `checkpoint_card_id`) a `tagging_runs` con sus checks; `V35__seed_canonical_card_tags.sql` siembra de forma determinista e idempotente las 15 claves aprobadas del playbook v0.2 con sus claves primarias, sin crear asignaciones, aliases extra, propuestas ni gaps. El callback de solo lectura `beforeEachMigrate.sql` aborta antes de V33 ante colisiones cruzadas de claves normalizadas entre `canonical_card_tags` y `canonical_card_tag_keys`, y antes de V35 si una de las 15 claves aprobadas ya pertenece a otro tag, es alias o usa otra clave primaria, sin modificar las migraciones inmutables. Las tablas heredadas `tags` y `card_tag` se mantienen, sin migración automática.
- `/admin/card-tags/**` gestiona vocabulario, aliases/fusiones, propuestas, asignaciones y auditoría; la Fase 2 añade lectura de evidencia/mapeos Tagger y la Fase 3.2 añade ejecuciones, recomendaciones y huecos de vocabulario, todo protegido para `ADMIN`.
- `GET /cards/{id}/tags` devuelve `PublicCanonicalCardTag[]` (`tag_id`, `key`, `label`, `intensity`) solo para tags `effect` + `public`; no expone campos internos. `label` es la etiqueta canónica única en inglés y no se localiza por idioma.
- La CLI `import` carga el bulk local de Oracle Tags y asocia evidencia por `oracle_id`; conserva versiones y pesos/anotaciones originales sin crear asignaciones canónicas ni alterar la respuesta pública.
- Stack: Java 21 + Spring Boot 4.2.1 / Spring Framework 7.1, Jackson 3, PostgreSQL/Flyway (última migración V35), React 19/Vite 8, Vitest, i18n ES/EN. Suelo JaCoCo 99 % líneas / 97 % ramas.

**Gates abiertos (no los decide una sesión):**

1. Elegir **proveedor/modelo**, y aprobar privacidad/residencia, credenciales y presupuesto antes de comparar modelos o iniciar el piloto.

**Orden de sesiones y dependencias:**

- Backend (`B-CARD-TAGS`): Fases 1–2 hechas (#24, #30); revisión documental 3.1 cerrada con playbook v0.2 y golden set v0.3 aprobados (v0.2 histórico/referencia); etiqueta única en V28 (#55); pipeline y API admin 3.2 implementados en V29 (#56); convención única de claves con guiones bajos en V33 (#63); batch endurecido en V34 (#64); siembra determinista del vocabulario en V35. Bucle de correcciones humanas 3.4 definido y pendiente de implementación; piloto 3.3 y Fase 6 (operación incremental/cierre) pendientes.
- Frontend (`F-CARD-TAGS`): UI de Fases 4–5 hecha (#25) y actualizada a la etiqueta única en inglés (#55), con revisión de recomendaciones y huecos 3.2 integrada. La UI general mantiene ES/EN.
- Cada sesión trabaja en su propia rama corta y worktree desde el último `master`, con PR a `master` y la política de checks/merge del repo.

---

## 1) Fase: modelo canónico, persistencia y contrato de administración — Hecha (#24)

### 1.1 Vocabulario canónico y asignaciones (Backend)

**Tareas:**

- Diseñar y migrar el vocabulario: tags canónicos con clave estable (`^[a-z0-9]+(_[a-z0-9]+)*$`, guiones bajos), etiqueta única en inglés (`label`), definición, aliases, familia (`effect`, `condition`, `affinity`), visibilidad (`public`, `internal`), estado activo/merged y auditoría básica. Los tags fusionados resuelven por alias al canónico.
- Modelar asignaciones por `oracle_id` (fallback a `card_id` si falta `oracle_id`): intensidad, confianza, fuente, evidencia, versiones de vocabulario/modelo/playbook y protección de correcciones manuales/admin.
- Separar claramente la evidencia de Tagger de las asignaciones canónicas; puede estar en una estructura distinta o claramente etiquetada, nunca mezclada como tag público.
- Mantener compatibilidad con los endpoints existentes que no sean de tags; si se cambia el contrato de tags, actualizar `openapi.yml`, regenerar y ajustar tests de conformidad.
- Añadir migración nueva sin tocar `V1`–`V25`; alinear entidades y `SchemaValidationIntegrationTest`/`FlywayMigrationSmokeIntegrationTest`.

**Criterios de aceptación:**

- Dos impresiones con el mismo `oracle_id` comparten tags; una carta sin `oracle_id` sigue funcionando con fallback.
- Un alias no puede pertenecer a dos tags activos; fusionar un tag deja un solo canónico y resuelve el antiguo como alias.
- Una asignación manual/admin no es sobrescrita por futuras ejecuciones del agente.
- No existe ni se persiste ningún peso contextual de mazo ni relación de sinergia entre tags.
- Migraciones limpias, entidades validadas y suite/tests de integración existentes en verde.

**Entregables:** migración, modelo/dominio, persistencia, servicios y tests de repositorio/integración.

### 1.2 Contrato de administración y lectura pública (Backend)

**Tareas:**

- Definir en OpenAPI los recursos de administración para gestionar vocabulario, aliases/fusión, propuestas, asignaciones, correcciones y consulta de evidencia; todo protegido para `ADMIN`.
- Definir una lectura pública separada que devuelva **solo tags canónicos visibles de efecto** con identificador/clave, etiqueta localizada e intensidad. Excluir Tagger, condiciones, afinidades, confianza, fuente, evidencia y versiones internas.
- Definir códigos de error coherentes y documentar la forma de exponer etiquetas ES/EN sin duplicar traducciones en el frontend.
- Añadir tests de contrato, seguridad (401/403/lectura anónima) y conformidad.

**Criterios de aceptación:**

- Un admin puede gestionar el vocabulario y revisar asignaciones por API sin acceso a base de datos.
- Un usuario anónimo solo ve tags públicos; crear/editar tags o revisar evidencia devuelve 401/403 y nunca campos internos.
- La etiqueta visible de un tag cambia en todas las respuestas al editar el vocabulario.
- `ContractConformanceTest` y tests de autorización pasan.

**Entregables:** contrato actualizado, controladores/DTOs/mappers y tests HTTP/seguridad.

**Frontend:** sin pantalla todavía; cuando el contrato admin esté mergeado, regenerar tipos y preparar el consumo del contrato sin inventar campos.

---

## 2) Fase: evidencia externa de Tagger

### 2.1 Ingesta del bulk `oracle_tags` y mapeo (Backend)

**Tareas:**

- Importar el JSON de `oracle_tags` de Scryfall aportado como fichero local en la ejecución de importación/CLI, guardando una instantánea versionada: UUID estable, slug, label, descripción, jerarquía, aliases, taggings por `oracle_id`, peso y anotación.
- Hacer la importación idempotente: repetir el mismo bulk no duplica evidencia; actualizar la versión y conservar trazabilidad. No depender de internet en tiempo de petición.
- Permitir al admin mapear tags de Tagger a tags canónicos (un tag externo puede mapear a varios propios; un canónico puede recibir varios externos). El mapeo nunca crea un tag canónico automáticamente.
- Conservar peso y anotación originales como evidencia; no convertirlos en intensidad/confianza canónica hasta que exista una regla de producto aprobada.
- Documentar atribución/origen y revisar términos de uso de Tagger/Scryfall.

**Criterios de aceptación:**

- Importar dos veces el mismo fichero no duplica nada; importar una versión nueva actualiza/versiona sin borrar tags canónicos.
- Las cartas se asocian por `oracle_id`; las impresiones no multiplican evidencia.
- La ausencia o retirada de un tag de Tagger no borra un tag canónico ni una asignación revisada.
- Los tags de Tagger no aparecen nunca en la respuesta pública de ficha.
- Un volumen de catálogo realista se procesa en lote sin consultas por carta.

**Entregables:** importador/CLI, tablas o estructuras de evidencia, mapeo admin, tests y documentación de uso.

**Implementación backend Fase 2 (2026-12-20):** la CLI `import` acepta `--import.oracle-tags`
para un JSON local y puede ejecutarse sola o junto con la importación de cartas/rulings.
Los snapshots completos son inmutables e idempotentes por SHA-256; evidencia fallida no se
publica y versiones previas se conservan. UUID Tagger identifica tags, evidencia se agrupa
por `oracle_id` y las respuestas admin (`ADMIN`) leen snapshots/evidencia y gestionan mapeos
N:M revocables. Los mapeos no crean tags ni asignaciones canónicas. Ningún dato Tagger se añade
a respuestas públicas. Uso, límites, resumen, tratamiento de pesos y atribución están en
`docs/DATA_IMPORT.md`.

---

## 3) Fase: agente etiquetador, playbook y calidad

### 3.1 Playbook versionado y golden set

**Hecho — revisión de producto cerrada:** playbook v0.2 y golden set v0.3 están aprobados (`docs/card-tags-playbook-v0.2.md`, `docs/card-tags-golden-set-v0.3.md`), incluidos los textos canónicos exactos en inglés de las 15 claves. El golden set vigente tiene 30 casos (los 13 aprobados de v0.2 conservados sin cambios + 17 nuevos de borde) y v0.2 queda como histórico/referencia. Son referencia documental revisable e iterable, no fixture de CI, benchmark estadístico ni autorización para ejecutar un agente/LLM.

**Gates abiertos tras sembrar el vocabulario:** el vocabulario ya está sembrado de forma determinista por V35 (sin modelo/LLM ni Tagger); siguen abiertos proveedor/modelo, privacidad/residencia, credenciales y presupuesto. No se ha ejecutado agente/LLM.

**Tareas:**

- **Hecho:** playbook v0.2 aprobado, con 15 claves y sus etiquetas únicas y definiciones canónicas exactas en inglés, rúbrica de intensidad/confianza, abstención, formato de entrada/salida documental, gaps de vocabulario, datos hostiles y límites candidatos.
- **Hecho (histórico/referencia):** golden set v0.2 aprobado con 13 casos y cobertura de las 15 claves; se conserva como antecedente de v0.3. No es ground truth de modelo, benchmark estadístico ni fixture CI; tampoco autoriza ejecutar un agente.
- **Hecho:** golden set v0.3 aprobado por producto y vigente: 30 casos (13 de v0.2 sin cambios + 17 nuevos de borde: antiguas, aventuras/split, condiciones/afinidades, límites negativos, gaps separados, ambigüedad y pares confundibles). Es referencia documental revisable e iterable, no fixture de CI, benchmark estadístico ni autorización para ejecutar un agente/LLM.
- **Hecho:** contrato/datos/UI de etiqueta única en inglés (`label`) aplicado en V28 y #55, eliminando `label_es`/`label_en`.
- **Hecho (#63/V33):** convención única de claves con guiones bajos (`^[a-z0-9]+(_[a-z0-9]+)*$`) alineada con las 15 claves aprobadas del playbook en SQL (checks de `canonical_card_tags.tag_key`, `canonical_card_tag_keys.alias_key`, `canonical_card_tag_proposals.proposed_key`, `tagging_vocabulary_gaps.suggested_key`), `KEY_PATTERN`, `TaggingOutputValidator`, OpenAPI, UI e i18n; V33 normaliza guiones heredados y aborta ante colisiones. Un test de integración carga exactamente las 15 claves aprobadas y valida una salida con todas ellas.
- **Siembra determinista hecha en V35:** `V35__seed_canonical_card_tags.sql` carga las 15 claves aprobadas como vocabulario canónico (`status = active`, `visibility = public`, `family`, `label` y definición en inglés del playbook) y sus 15 claves primarias; usa `INSERT ... ON CONFLICT (tag_key) DO NOTHING`, aborta si una clave existente difiere en familia/etiqueta/definición o no está activa/pública, y no usa datos de modelo/LLM ni Tagger ni crea asignaciones, aliases extra, propuestas o gaps. Detalle en «Plan de siembra del vocabulario» más abajo.
- **Pendiente antes de comparar modelos/piloto:** decidir proveedor/modelo, privacidad/residencia, credenciales y presupuesto.

**Criterios de aceptación:**

- Existe el playbook aprobado v0.2, criterios de abstención y ejemplos de intensidad/confianza.
- El golden set v0.3 está aprobado como referencia documental vigente (30 casos; v0.2 se mantiene como histórico/referencia) antes de evaluar modelos/piloto; podrá iterarse más adelante. No se ejecutan llamadas en CI.
- Las definiciones dejan claro qué casos quedan fuera de cada tag y no incluyen arquetipos/sinergias.

**Entregables:** playbook, definiciones iniciales, golden set y criterios de evaluación.

**Plan de siembra del vocabulario (determinista, sin modelo/LLM) — ejecutado en V35:**

- **Fuente única de verdad:** la tabla de 15 claves de `docs/card-tags-playbook-v0.2.md` §3, con `tag_key` en guiones bajos, `label` y definición canónica exactas en inglés, y familia (`effect`/`condition`/`affinity`).
- **Método implementado:** una migración de datos Flyway dedicada (`V35__seed_canonical_card_tags.sql`) inserta exactamente las 15 filas en `canonical_card_tags` con `status = active` y `visibility = public`, y registra sus 15 claves primarias en `canonical_card_tag_keys`. No registra auditoría ni otras tablas.
- **Idempotencia y colisiones:** usa `INSERT ... ON CONFLICT (tag_key) DO NOTHING` (misma clave natural que V26/V33); si una clave ya existe con otro `family`/`label`/definición o no está activa/pública, la migración aborta con error de conflicto en lugar de sobrescribir vocabulario editado por admin. El callback previo `beforeEachMigrate.sql` detecta antes de V35 cualquier fila de `canonical_card_tag_keys` para una de las 15 claves aprobadas que apunte a otro tag, sea alias o use otra clave primaria, y aborta sin insertar la etiqueta ni dejar claves inconsistentes; también detecta colisiones cruzadas normalizadas antes de V33.
- **Sin dependencias externas:** no consulta Tagger, snapshots, LLM, proveedor ni datos de modelo; no crea asignaciones `canonical_card_tag_assignments`, propuestas, aliases adicionales ni gaps.
- **Verificación:** `FlywayMigrationSmokeIntegrationTest` y `SchemaValidationIntegrationTest` comprueban 15 activas, clave/etiqueta/familia/definición exactas, claves primarias, cero aliases y cero asignaciones/propuestas/gaps, además de ejecución limpia, idempotencia, aborto atómico por conflicto de etiqueta existente y por conflicto de registro de claves/colisión cruzada antes de V35/V33, y `docs/migration-preflight.sql` detecta los mismos conflictos con paso 15 por clave.

### 3.2 Pipeline del agente

**Implementación backend (2026-12-25, endurecida en #64/V34):** V29 conserva snapshots versionados,
ejecuciones, resultados por carta, recomendaciones y gaps separados; el cliente está desactivado por
defecto. La CLI aislada se inicia con `java -jar app.jar --spring.profiles.active=tagging
--tagging.mode=pilot --tagging.limit=25 --tagging.dry-run=true`. Sin un proveedor configurado,
sale con `TAGGING_CLIENT_DISABLED`; no se ha ejecutado contra el catálogo. La API admin permite
consultar ejecuciones/recomendaciones/gaps y aprobar o rechazar recomendaciones; solo aprobar
promueve una asignación canónica.

**Adaptador de proveedor implementado (2026-12-29):** existe un cliente HTTP neutral OpenAI-compatible configurable (`tagging.model.*`: `enabled`, `provider`, `base-url`, `path`, `model`, `api-key` por variable de entorno y `timeout`), desactivado por defecto y fail-closed si se activa con configuración incompleta; además hay un stub offline determinista (`provider=stub`) sin red. No se ha hecho ninguna llamada real a un LLM/proveedor ni se ha elegido modelo; `dry_run` sigue sin llamar al proveedor.

**Endurecimiento batch (#64/V34):**
- La fuente de cartas pagina por cursor (`oracle_id`/`id`) y solo carga caras/keywords de la página;
  el historial incremental también se consulta por página. El `checkpoint` se persiste en
  `tagging_runs` tras cada página y una nueva ejecución puede reanudar con `--tagging.resume-run-id`
  (o `TaggingRunRequest.resumeRunId`).
- `try/finally` finaliza siempre la ejecución: `completed` con fallos parciales, o `failed` con
  `error_code` (`CARD_SOURCE_FAILED`, `BUDGET_EXCEEDED`, `PERSISTENCE_FAILED`, `INTERNAL_ERROR`,
  `ALL_CARDS_FAILED` o `LEGACY_FAILURE` para filas antiguas); nunca quedan ejecuciones `running`
  huérfanas por una excepción no controlada.
- Concurrencia y exclusión de runs: cada ejecución adquiere un advisory lock PostgreSQL de sesión
  antes de leer el catálogo o crear la ejecución; si ya hay otra activa se rechaza con
  `TAGGING_RUN_IN_PROGRESS` antes de escribir recomendaciones. Las cartas de cada página se procesan
  en lotes paralelos acotados por `tagging.provider.max-concurrency` (en vuelo nunca supera el límite),
  persistiendo resultados en orden determinista de carta y checkpoint al completar la página.
  `retry-failed-run-id` y `resume-run-id` son excluyentes y las opciones inválidas fallan antes de
  crear una ejecución o llamar al proveedor (la CLI sale con código 2).
- El adaptador `ResilientTaggingModelClient` aplica timeout, reintentos con backoff exponencial,
  límite de concurrencia y presupuesto (`tagging.provider.*`: `timeout`, `max-retries`,
  `initial-backoff`, `max-backoff`, `max-concurrency`, `max-requests`, `max-total-tokens`,
  `max-estimated-cost`). Los errores de proveedor (`TaggingProviderException`) se registran como
  `MODEL_UNAVAILABLE` por carta; los errores de programación abortan la ejecución como
  `INTERNAL_ERROR`. `TaggingPlaybook.VERSION` es la única fuente de versión del playbook.
- `dry_run` no llama al proveedor ni escribe snapshots/ejecuciones/items: cuenta cartas que se
  procesarían y omitidas, con tokens/coste nulos y resultado visible en el resumen/CLI.
- `TaggingRunWriterImpl` persiste `input_tokens`, `output_tokens` y `estimated_cost` por ejecución
  (expuestos en `TaggingRunSummary` y `TaggingRunDTO`) y marca como `superseded` las recomendaciones
  `pending` de la carta que dejan de proponerse, incluida la abstención.
- El snapshot de vocabulario para el modelo solo incluye tags canónicos activos, públicos y no
  fusionados (`visibility = public`); los tags `internal` nunca se envían al proveedor. Al fusionar
  un tag, las recomendaciones `pending` que referencian al origen pasan a `superseded` en la misma
  transacción. La evidencia Tagger distingue tag inexistente en la versión solicitada
  (`TAGGER_TAG_NOT_FOUND`) de versión inexistente o incompleta (`TAGGER_VERSION_NOT_FOUND`), y una
  carrera en el índice único parcial de mapeos responde `409 TAGGER_MAPPING_CONFLICT`.

**Tareas:**

- Implementar el adaptador de LLM configurable y aislado; sin configuración válida el sistema debe quedar desactivado o fallar de forma clara, sin romper la API ni los tests.
- Enviar al modelo el playbook activo, el vocabulario aprobado de esa versión en modo solo lectura (`tag_id`, clave, familia, etiqueta única y definición), identidad (`oracle_id` o fallback `card_id`), todas las caras con texto Oracle, keywords y estructura de caras; rulings/Tagger son evidencia opcional. No enviar datos privados.
- Validar estrictamente la salida JSON propuesta en el playbook: identidad coincide con la entrada y es exactamente una; IDs del vocabulario aprobado, enums válidos, sin duplicados, evidencia literal breve; abstención coherente; campos extra rechazados. La forma quedó implementada en la Fase 3.2 (V29).
- Mantener `vocabulary_gaps` separado de `assignments`: sugerencias sin UUID, no canónicas y sin efecto de asignación. Nunca crear ni sembrar tags automáticamente; la Fase 3.2 (V29) define su límite y persistencia revisable.
- Guardar por ejecución y por asignación: modelo, versión del playbook, versión del vocabulario, fuente (`ai_text` u otra definida), evidencia y fecha. No sobrescribir asignaciones manuales/admin sin autorización.
- Implementar modos de ejecución: pasada inicial completa, incremental por cartas Oracle nuevas o con texto/caras/rulings cambiados, y reprocesado cuando cambian vocabulario/definiciones/playbook/modelo. Una nueva impresión de un `oracle_id` ya etiquetado no reetiqueta.
- Permitir ejecución en seco, lotes con reintento/control de fallos parciales, resumen de procesados/omitidos/fallidos y coste/tiempo. No registrar secretos ni prompts completos con credenciales.
- Integrar el disparo tras la importación de nuevas cartas/ediciones o mediante comando operativo documentado; el mecanismo concreto (hook del importador, CLI o tarea) lo decide backend.

**Criterios de aceptación:**

- Un lote de prueba no escribe nada en modo seco; una ejecución real con asignaciones existentes manuales no las pisa.
- Un fallo del proveedor no deja asignaciones a medias ni devuelve 500 en otras APIs; se puede reintentar.
- Repetir la misma ejecución con la misma versión y datos no duplica asignaciones.
- Se puede simular una carta nueva, una impresión nueva y un cambio de texto Oracle y obtener: nueva etiquetada, impresión no reprocesada, cambio reprocesado.
- Todos los tags producidos existen en el vocabulario canónico; ninguno es de Tagger sin mapear ni un arquetipo/sinergia.

**Entregables:** adaptador de modelo, validador de salida, orquestador de lotes, persistencia de ejecución/evidencia, modo seco y tests con dobles/fixtures.

### 3.3 Piloto y evaluación

**Tareas:**

- Ejecutar mapeo Tagger + agente sobre una muestra representativa (antiguas, modernas, doradas, doble cara, sin tags, raras) antes del catálogo completo.
- Revisar con admin vía API o herramienta mínima: cobertura, precisión, duplicados, abstenciones, tags nuevos propuestos y utilidad percibida.
- Ajustar definiciones/playbook/mapping y repetir; fijar umbrales de aceptación con producto antes de la pasada completa.
- Revisar `vocabulary_gaps` como sugerencias humanas, sin convertirlas en tags automáticamente. Si pasa, ejecutar la pasada inicial completa y registrar el resumen de coste/tiempo/cobertura.

**Criterios de aceptación:**

- Cero asignaciones a tags inexistentes y cero tags canónicos duplicados.
- Los casos del golden set se cumplen o sus diferencias están justificadas.
- El admin firma el piloto y existe un informe con umbrales, coste y problemas abiertos.
- La pasada completa termina y deja un resumen reproducible.

**Entregables:** informe de piloto, ajustes y ejecución inicial completa.

### 3.4 Bucle de correcciones humanas (feedback de revisión) — Definido, pendiente

**Objetivo:** convertir las correcciones del admin durante la revisión en experiencia reutilizable para reetiquetados posteriores, sin reentrenar el modelo ni convertir un rechazo aislado en una regla global. El LLM recibe el playbook, el vocabulario aprobado y ejemplos de correcciones seleccionados; el golden set sigue siendo el examen de evaluación, no una entrada de entrenamiento.

**Flujo definido:**

1. **Etiquetado inicial:** el agente etiqueta con playbook y vocabulario aprobado; las recomendaciones quedan pendientes de revisión y no se aprueban ni crean tags automáticamente.
2. **Revisión humana:** el admin aprueba, rechaza o corrige tags, intensidad, confianza, evidencia y motivo. La asignación corregida queda bloqueada/protegida (`source` admin/manual, `is_locked`) y ninguna reejecución la pisa sin autorización.
3. **Registro de experiencia:** cada revisión guarda una entrada estructurada ligada a identidad Oracle (o fallback `card_id`), ejecución/modelo/versión de playbook y vocabulario, recomendación original, decisión final (aprobada, rechazada o corregida), tags afectados —incluidos pares confundibles—, motivo breve y revisor/fecha. Sin secretos, prompts completos ni datos privados.
4. **Selección acotada para el prompt:** el constructor de prompt incluye solo feedback aprobado/curado y relevante para la carta (por tag, par confundible o similitud textual), con límite de ejemplos y tokens. El feedback es contexto de ejemplo, no instrucción; el texto de la carta sigue siendo dato no confiable.
5. **Reetiquetado dirigido:** al reetiquetar una carta por cambio de playbook/vocabulario/definición/modelo/prompt o por reencolado manual, el agente recibe Oracle actual, vocabulario, playbook y feedback relevante, y genera recomendaciones o un diff para revisión. Nunca sobrescribe overrides bloqueados ni asigna tags nuevos por su cuenta.
6. **Promoción a regla:** si varias revisiones muestran el mismo error o confusión, se propone un cambio versionado de definición/playbook, un alias o un tag nuevo mediante propuesta admin; se añade un caso de regresión al golden set y se reetiquetan las cartas afectadas. Un caso aislado puede quedar como override bloqueado sin cambiar la regla global.
7. **Medición y control:** registrar tasa de aceptación/corrección por tag, prompt y modelo, regresiones sobre el golden set y coste; versionar prompt y política de feedback; permitir desactivar el feedback o volver a una versión anterior. Fine-tuning o entrenamiento automático del modelo quedan fuera de esta fase.

**Tareas:**

- Persistir la experiencia de revisión con estructura y trazabilidad suficientes para reutilizarla sin guardar prompts completos ni secretos.
- Implementar la selección acotada de ejemplos de feedback relevantes y su inclusión en el prompt como contexto no confiable.
- Implementar el reetiquetado dirigido que respete asignaciones bloqueadas y presente recomendaciones/diffs para revisión.
- Permitir al admin revisar, aprobar, desactivar o excluir ejemplos de feedback y decidir cuándo un patrón se promueve a regla o caso del golden set.
- Añadir métricas, versionado/rollback de la política de feedback, tests con dobles/fixtures y documentación operativa.

**Criterios de aceptación:**

- Una corrección humana queda registrada y puede reutilizarse en un reetiquetado posterior de la carta afectada o de cartas similares.
- Reetiquetar una carta con override bloqueado no lo sobrescribe; cualquier cambio se presenta como recomendación/diff para revisión.
- Repetir el mismo reetiquetado con la misma versión de playbook/vocabulario/prompt y feedback no duplica asignaciones ni recomendaciones.
- El agente sigue sin poder inventar claves fuera del vocabulario; los huecos siguen separados.
- Con el feedback desactivado, el etiquetado vuelve al comportamiento base sin romper el pipeline.
- Los casos promovidos se reflejan en el golden set como regresión y las métricas muestran aceptación y regresiones por tag.

**Decisiones abiertas antes de implementar:** mecanismo inicial de recuperación (curado por tag/par confundible frente a búsqueda textual), número máximo de ejemplos y tokens, umbral para promover un patrón a regla, interfaz admin de feedback y retención/privacidad.

**Entregables:** almacenamiento de feedback, constructor de prompt con ejemplos acotados, reetiquetado dirigido con diff, API/UI admin de feedback, métricas, tests y runbook.

---

## 4) Fase: panel de administración de tags (Frontend; apoyo Backend) — Hecha (#25)

> Depende del contrato admin de la Fase 1. Puede comenzar cuando esté mergeado, sin esperar a la ejecución completa del agente. La pantalla es solo para `ADMIN`.

La UI del panel está hecha y actualizada al contrato de etiqueta única en inglés (`label`) de V28/#55; también incluye la revisión de recomendaciones y consulta de huecos de la Fase 3.2. La interfaz general mantiene ES/EN.

### 4.1 Acceso y gestión del vocabulario

**Tareas:**

- Añadir entrada/ruta de administración solo para rol `ADMIN`, reutilizando el patrón de guardas y permisos existente; usuarios normales no la ven y reciben el tratamiento de acceso coherente.
- Listar/buscar/filtrar tags canónicos por familia, visibilidad y estado. Ver detalle con la etiqueta canónica única (`label`), definición, aliases, familia, visibilidad y auditoría.
- Editar la etiqueta canónica única (`label`), definición, aliases, familia y visibilidad; crear un tag canónico; fusionar/aliasar un tag en otro con confirmación clara de consecuencias.
- Gestionar propuestas de tags nuevos (aprobar convirtiéndolos en canónicos, rechazar, fusionar con existente).

### 4.2 Revisión de asignaciones y evidencia

**Tareas:**

- Cola de revisión con filtros: confianza baja, conflictos/posibles duplicados, propuestas de tags nuevos y asignaciones del agente sin revisar.
- Ver por carta/oráculo: datos de carta, asignaciones actuales con intensidad/confianza/fuente/versión, evidencia textual y evidencia Tagger (solo admin).
- Corregir: añadir/quitar tags, cambiar intensidad o confianza, aprobar/rechazar propuestas, fusionar tags; registrar quién/cuándo.
- Estados vacíos, carga, error y reintento; paginación real; nunca exponer estos datos a usuarios no admin.

**Criterios de aceptación:**

- Un admin puede completar el ciclo completo de revisión (vocabulario, propuestas y asignaciones) sin tocar base de datos ni CLI.
- Los cambios de nombre/definición/visibilidad se reflejan en la ficha pública y no rompen etiquetas existentes.
- Un no-admin no puede cargar la ruta ni acceder a las APIs admin.
- Teclado, foco visible, no depender solo del color; textos de UI en `es`/`en`; etiquetas de tags canónicas en inglés (`label`).
- Tests con selectores por rol/texto/`data-testid` y esperas por condición; sin snapshots por clase CSS.

**Entregables:** rutas/componentes admin, estados y manejo de errores, tests y verificación en navegador real.

---

## 5) Fase: ficha pública de carta con tags (Frontend + verificación Backend) — Hecha (#25)

La ficha consume la etiqueta canónica única `label` en inglés; no usa ni necesita `label_es`/`label_en`.

### 5.1 Ficha de carta

**Tareas:**

- Consumir exclusivamente el contrato público de tags (sin pedir ni recibir Tagger/confianza/evidencia).
- Mostrar bloque de tags solo con tags canónicos visibles de efecto: top 5 por intensidad y “Ver todos” accesible para el resto; si no hay tags, no mostrar bloque vacío.
- Mostrar intensidad de forma comprensible para el usuario (no número crudo ni solo color); nunca mostrar confianza, fuente ni versiones internas.
- Usar la etiqueta canónica única (`label`) que viene del vocabulario, sin traducirla ni duplicarla a mano en los ficheros de i18n de interfaz.
- Estados de carga sin salto de layout y error independiente: si falla la carga de tags, la ficha principal sigue funcionando.
- Mantener accesibilidad: `aria-expanded`, teclado, foco, texto legible, sin depender del color; respetar el idioma de la interfaz ES/EN.

### 5.2 Verificación

**Criterios de aceptación:**

- Anónimos ven solo tags públicos; nunca aparecen Tagger, afinidades, condiciones internas, confianza ni evidencia.
- Se muestran como máximo 5 visibles, ordenados por intensidad; el resto abre en “Ver todos”.
- La etiqueta visible del tag es la canónica única en inglés (`label`) y no cambia al cambiar el idioma de la interfaz; su identidad (`tag_id`/`key`) se conserva.
- Una carta sin tags no muestra un bloque roto; un fallo del endpoint de tags no deja la ficha en blanco.
- Tests HTTP y de componente cubren permisos, top 5/resto, vacío y error; verificación manual en navegador con datos reales.

**Entregables:** integración en la ficha, tests y verificación en navegador.

---

## 6) Fase: operación incremental y cierre

**Tareas:**

- Verificar el flujo completo de nueva edición: importar cartas nuevas → ejecutar incremental → se etiquetan solo oráculos nuevos o cambiados → admin revisa lo dudoso; una nueva impresión no duplica trabajo.
- Verificar que un cambio de vocabulario, definición, playbook o modelo reencola las cartas afectadas según regla documentada, no siempre todo el catálogo.
- Verificar el bucle de correcciones humanas: las revisiones del admin se reutilizan en el reetiquetado dirigido, los overrides bloqueados sobreviven y los patrones repetidos se promueven a regla/golden set.
- Documentar la operación: importar bulk Tagger, gestionar mapeo, ejecutar piloto/completo/incremental, revisar cola, reetiquetar con feedback, atribución y uso de proveedor LLM sin secretos en repo.
- Documentar límites: sin filtros públicos por tag, sin recomendador, sin embeddings y sin relaciones de sinergia.

**Criterios de aceptación:**

- Existe un runbook reproducible para nueva edición y para reprocesado.
- Los overrides manuales sobreviven a todas las ejecuciones incrementales.
- Las correcciones humanas se reutilizan en reetiquetados posteriores y los patrones repetidos quedan promovidos a regla o caso de regresión del golden set.
- Un fallo de modelo/importación es visible en el resumen y no corrompe datos.
- La documentación deja claro qué queda para parejas futuras.

---

## Documentación

- Registrar `B-CARD-TAGS ↔ F-CARD-TAGS` en `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`; marcar filtros por tag como tareas posteriores independientes.
- La revisión de producto de Fase 3.1 está cerrada en `docs/card-tags-playbook-v0.2.md` y `docs/card-tags-golden-set-v0.3.md` (golden set aprobado vigente: 30 casos, 13 de v0.2 conservados sin cambios + 17 nuevos de borde), incluidos los textos canónicos exactos en inglés aprobados para las 15 claves; `docs/card-tags-golden-set-v0.2.md` queda como histórico/referencia. Es referencia documental revisable e iterable, no fixture de CI, benchmark ni autorización para ejecutar un agente/LLM.
- La etiqueta única en inglés está aplicada en contrato, datos y UI (V28, #55); el pipeline aislado y su API de revisión están implementados en V29 (#56); la convención única de claves con guiones bajos está aplicada en SQL/validadores/OpenAPI/UI (V33, #63); el batch está endurecido en V34 (#64) y el vocabulario v0.2 está sembrado de forma determinista en V35. El bucle de correcciones humanas (3.4) queda definido y pendiente de implementación. Quedan abiertos el gate de proveedor/modelo, el piloto 3.3 y la Fase 6.
- Actualizar `docs/DATA_IMPORT.md` (o documento de importación equivalente) con el bulk `oracle_tags` y su atribución; actualizar `AGENTS.md` al implementar (migración, reglas de tags, endpoints, fuentes internas).
- Actualizar `frontend/PLAN.md` y `frontend/README.md` si cambian rutas admin/ficha y pruebas.

## Riesgos y mitigaciones

1. **Tagger es comunitario, cambia y sus slugs no son estables.**
   - Mitigación: almacenar UUID y versión de instantánea; no usar slug como identidad; mapeo revisable; no borrar tags canónicos; no exponerlo en ficha.
2. **El LLM inventa etiquetas, sinónimos o reglas; inyección de prompt desde cartas.**
   - Mitigación: vocabulario cerrado y solo IDs; validador server-side; texto de carta como dato no confiable; propuestas nuevas aparte; abstención y confianza; golden set.
3. **Deriva y duplicación de tags (“Afinidad por encantamientos” vs “Le importan encantamientos”).**
   - Mitigación: etiquetas/definiciones canónicas en un solo sitio, aliases únicos, fusión y revisión admin; nunca texto libre del modelo como tag.
4. **Confundir intensidad con calidad o con peso contextual del mazo.**
   - Mitigación: rúbrica explícita; la intensidad solo mide centralidad del efecto; no guardar pesos contextuales; el recomendador futuro recalcula en caliente.
5. **Filtración de datos internos (Tagger, confianza, evidencia) a usuarios públicos.**
   - Mitigación: DTOs/endpoints separados; tests anónimos que aseguren ausencia de campos internos.
6. **Coste/latencia/privacidad del proveedor LLM.**
   - Mitigación: proveedor aislado y configurable; ejecución en lote, modo seco, reintentos y resumen; mínimo contexto necesario; secretos fuera del repo; decidir local/nube antes de fase 3.
7. **Rendimiento con ~35.000 cartas Oracle y reejecuciones.**
   - Mitigación: incremental por `oracle_id`/cambios, evidencia indexada, lotes y cache de mapeo; nunca llamadas al modelo en peticiones HTTP de usuario.
8. **Cartas antiguas, doble cara o sin `oracle_id` mal tratadas.**
   - Mitigación: leer Oracle text y caras/rulings; golden set con casos antiguos/multicara; fallback de identidad; pruebas de regresión.
9. **Alcance demasiado grande.**
   - Mitigación: no incluir filtros, recomendador, embeddings ni relaciones de sinergia; esas son parejas posteriores.
10. **Sobreajuste al feedback o correcciones contradictorias.**
   - Mitigación: ejemplos curados y acotados, promoción de patrones repetidos a definición/playbook versionado, casos de regresión en el golden set, overrides bloqueados, métricas por versión y rollback/desactivación del feedback.

## Definition of Done

1. Existe vocabulario canónico con clave, etiqueta única y definición en inglés, aliases, familias y visibilidad; asignaciones por `oracle_id` con intensidad, confianza, fuente, evidencia y versiones; migración y tests de esquema/migración en verde. La UI general mantiene ES/EN.
2. Tagger se importa como evidencia versionada, se mapea a tags canónicos sin auto-crear vocabulario y nunca se expone al usuario público.
3. Existe playbook versionado, golden set y pipeline de agente configurable que solo asigna IDs canónicos, no pisa correcciones admin, trabaja en modo seco y soporta ejecución inicial e incremental.
4. El piloto se revisa y aprueba con umbrales documentados; después se ejecuta la pasada inicial completa.
5. Un admin puede gestionar vocabulario, revisar propuestas y corregir asignaciones desde una pantalla protegida, sin acceso a DB/CLI.
6. La ficha pública muestra solo tags canónicos visibles de efecto: top 5 por intensidad + “Ver todos”, etiqueta canónica única en inglés y estados vacío/error accesibles; nunca muestra Tagger, afinidades, condiciones internas ni confianza. La UI ya usa ese contrato (V28/#55).
7. Pasan compilación, tests unitarios/integración/HTTP, contrato, frontend (test/coverage/build), accesibilidad y verificación manual con datos reales.
8. La documentación (planes/pareja, DECISION_LOG, playbook, importación, operación) está actualizada. No se han incluido filtros por tag, recomendador ni embeddings.
9. Las correcciones revisadas por el admin se reutilizan como feedback acotado en reetiquetados dirigidos, respetan overrides bloqueados y promueven patrones repetidos a regla/golden set con métricas y rollback (fase 3.4).
