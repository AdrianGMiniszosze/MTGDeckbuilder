# Plan: etiquetado canónico de cartas — `B-CARD-TAGS ↔ F-CARD-TAGS`

- **Fecha:** 2026-12-18
- **Estado:** en curso. Backend Fases 1–2 y frontend Fases 4–5 implementadas; backend Fases 3 y 6 pendientes. La documentación candidata de Fase 3.1 está preparada para revisión, sin aprobar vocabulario ni completar la fase.
- **Pareja:** `B-CARD-TAGS ↔ F-CARD-TAGS`, registrada en `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`.
- **Entregas mergeadas:** #24 (modelo canónico y contratos backend), #30 (evidencia Tagger) y #25 (panel admin y visualización pública).
- **Relacionado:** `docs/DECISION_LOG.md`, `docs/DATA_IMPORT.md`, `docs/backend-plan.md`, `frontend/PLAN.md`, `docs/PROMPT_TEMPLATE.md`.
- **Borradores de revisión:** [`docs/card-tags-playbook-v0.1.md`](card-tags-playbook-v0.1.md) y [`docs/card-tags-golden-set-v0.1.md`](card-tags-golden-set-v0.1.md); ambos pendientes de aprobación de producto.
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
- Cada tag canónico tiene: identificador estable, clave/slug interno, etiquetas visibles ES/EN, definición (cuándo aplica, cuándo no, ejemplos/exclusiones), aliases, familia y visibilidad (visible en ficha o interno).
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

**Estado de la pareja (actualizado tras PR #30):**

- `V26__canonical_card_tags.sql` define el vocabulario canónico y sus asignaciones; `V27__scryfall_tagger_evidence.sql` conserva snapshots locales de Tagger. Las tablas heredadas `tags` y `card_tag` se mantienen, sin migración automática.
- `/admin/card-tags/**` gestiona vocabulario, aliases/fusiones, propuestas, asignaciones y auditoría; la Fase 2 añade lectura de evidencia/mapeos Tagger, todo protegido para `ADMIN`.
- `GET /cards/{id}/tags` devuelve `PublicCanonicalCardTag[]` (`tag_id`, `key`, `label_es`, `label_en`, `intensity`) solo para tags `effect` + `public`; no expone campos internos. Las impresiones con el mismo `oracle_id` comparten asignaciones.
- La CLI `import` carga el bulk local de Oracle Tags y asocia evidencia por `oracle_id`; conserva versiones y pesos/anotaciones originales sin crear asignaciones canónicas ni alterar la respuesta pública.
- Stack: Java 21 + Spring Boot 4.2.1 / Spring Framework 7.1, Jackson 3, PostgreSQL/Flyway (última migración V27), React 19/Vite 6, Vitest, i18n ES/EN. Suelo JaCoCo 99 % líneas / 97 % ramas.

**Gates pendientes de producto (no los decide una sesión):**

1. Aprobar la **lista atómica inicial** y sus definiciones/aliases antes de lanzar el agente.
2. Decidir **proveedor/modelo LLM** (local o API externa) y presupuesto antes de ejecutar la fase 3; las fases 1–2 no deben bloquearse por ello.

**Orden de sesiones y dependencias:**

- Backend (`B-CARD-TAGS`): Fases 1–2 hechas (#24, #30); pendientes Fase 3 (agente, con gate de decisión de proveedor/modelo LLM y presupuesto) y Fase 6 (operación incremental/cierre).
- Frontend (`F-CARD-TAGS`): Fases 4–5 hechas (#25). No queda implementación frontend pendiente en esta pareja; la ficha ya consume el contrato público y mostrará tags cuando haya datos canónicos.
- Cada sesión trabaja en su propia rama corta y worktree desde el último `master`, con PR a `master` y la política de checks/merge del repo.

---

## 1) Fase: modelo canónico, persistencia y contrato de administración — Hecha (#24)

### 1.1 Vocabulario canónico y asignaciones (Backend)

**Tareas:**

- Diseñar y migrar el vocabulario: tags canónicos con clave estable, etiquetas ES/EN, definición, aliases, familia (`effect`, `condition`, `affinity`), visibilidad (`public`, `internal`), estado activo/merged y auditoría básica. Los tags fusionados resuelven por alias al canónico.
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

**Preparación documental:** existen borradores v0.1 separados para playbook/rúbrica/vocabulario candidato y golden set (`docs/card-tags-playbook-v0.1.md`, `docs/card-tags-golden-set-v0.1.md`). Cada esperado está marcado `BORRADOR PENDIENTE DE APROBACIÓN`; no es ground truth ni fixture ejecutable. Esta preparación no completa la Fase 3.1 ni cierra los gates de vocabulario atómico y proveedor/modelo/presupuesto.

**Tareas:**

- Redactar el playbook del agente como documento versionado del proyecto (no `.opencode/skills`): alcance atómico, qué no es tag, lectura de Oracle text/caras/keywords/rulings, cartas antiguas, doble cara, falta de `oracle_id` y cartas sin tags.
- Definir rúbricas de intensidad (fuerte/media/débil) y confianza (alta/media/baja) con ejemplos como Sol Ring, Mind Stone, Deathgreeter y cartas antiguas; dejar claro que “caro” o “ineficiente” no equivale a “débil”.
- Definir formato de salida: solo identificadores canónicos existentes, intensidad, confianza y evidencia; nunca etiquetas libres; propuestas de tags nuevos aparte y en staging; abstención permitida.
- Proteger el playbook frente a inyección de prompt desde el texto de cartas (tratar el texto como dato no confiable) y prohibir inventar reglas o sinergias.
- Crear un golden set representativo: cartas modernas, antiguas, multicolor, doble cara, mecánicas raras, cartas sin tags y objetos con distintas intensidades. Sin secretos.
- Aprobar la primera lista atómica y sus definiciones ES/EN/aliases (gate de producto).

**Criterios de aceptación:**

- Existe una versión 1 del playbook, criterios de abstención y ejemplos de intensidad/confianza.
- El golden set cubre los casos límite y está listo para evaluar cambios de modelo, prompt o vocabulario sin llamadas reales en CI.
- Las definiciones dejan claro qué casos quedan fuera de cada tag y no incluyen arquetipos/sinergias.

**Entregables:** playbook, definiciones iniciales, golden set y criterios de evaluación.

### 3.2 Pipeline del agente

**Tareas:**

- Implementar el adaptador de LLM configurable y aislado; sin configuración válida el sistema debe quedar desactivado o fallar de forma clara, sin romper la API ni los tests.
- Enviar al modelo el playbook activo, el vocabulario canónico vigente con definiciones, los hechos de la carta (texto Oracle, caras, tipos, keywords, rulings) y la evidencia Tagger disponible. No enviar datos privados de usuarios.
- Validar estrictamente la salida: todos los tags deben ser IDs canónicos; intensidad/confianza válidas; descartar duplicados; no aceptar texto libre como tag; propuestas nuevas van a revisión aparte.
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
- Si pasa, ejecutar la pasada inicial completa y registrar el resumen de coste/tiempo/cobertura.

**Criterios de aceptación:**

- Cero asignaciones a tags inexistentes y cero tags canónicos duplicados.
- Los casos del golden set se cumplen o sus diferencias están justificadas.
- El admin firma el piloto y existe un informe con umbrales, coste y problemas abiertos.
- La pasada completa termina y deja un resumen reproducible.

**Entregables:** informe de piloto, ajustes y ejecución inicial completa.

---

## 4) Fase: panel de administración de tags (Frontend; apoyo Backend) — Hecha (#25)

> Depende del contrato admin de la Fase 1. Puede comenzar cuando esté mergeado, sin esperar a la ejecución completa del agente. La pantalla es solo para `ADMIN`.

### 4.1 Acceso y gestión del vocabulario

**Tareas:**

- Añadir entrada/ruta de administración solo para rol `ADMIN`, reutilizando el patrón de guardas y permisos existente; usuarios normales no la ven y reciben el tratamiento de acceso coherente.
- Listar/buscar/filtrar tags canónicos por familia, visibilidad y estado. Ver detalle con etiquetas ES/EN, definición, aliases, familia, visibilidad y auditoría.
- Editar nombre ES/EN, definición, aliases, familia y visibilidad; crear un tag canónico; fusionar/aliasar un tag en otro con confirmación clara de consecuencias.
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
- Teclado, foco visible, no depender solo del color; textos de UI en `es`/`en`; etiquetas de tags en el idioma activo.
- Tests con selectores por rol/texto/`data-testid` y esperas por condición; sin snapshots por clase CSS.

**Entregables:** rutas/componentes admin, estados y manejo de errores, tests y verificación en navegador real.

---

## 5) Fase: ficha pública de carta con tags (Frontend + verificación Backend) — Hecha (#25)

### 5.1 Ficha de carta

**Tareas:**

- Consumir exclusivamente el contrato público de tags (sin pedir ni recibir Tagger/confianza/evidencia).
- Mostrar bloque de tags solo con tags canónicos visibles de efecto: top 5 por intensidad y “Ver todos” accesible para el resto; si no hay tags, no mostrar bloque vacío.
- Mostrar intensidad de forma comprensible para el usuario (no número crudo ni solo color); nunca mostrar confianza, fuente ni versiones internas.
- Usar etiquetas localizadas que vienen del vocabulario canónico, no duplicarlas a mano en los ficheros de i18n de interfaz.
- Estados de carga sin salto de layout y error independiente: si falla la carga de tags, la ficha principal sigue funcionando.
- Mantener accesibilidad: `aria-expanded`, teclado, foco, texto legible, sin depender del color; respetar idioma actual ES/EN.

### 5.2 Verificación

**Criterios de aceptación:**

- Anónimos ven solo tags públicos; nunca aparecen Tagger, afinidades, condiciones internas, confianza ni evidencia.
- Se muestran como máximo 5 visibles, ordenados por intensidad; el resto abre en “Ver todos”.
- Cambiar el idioma cambia la etiqueta visible del mismo tag sin cambiar su identidad.
- Una carta sin tags no muestra un bloque roto; un fallo del endpoint de tags no deja la ficha en blanco.
- Tests HTTP y de componente cubren permisos, top 5/resto, vacío y error; verificación manual en navegador con datos reales.

**Entregables:** integración en la ficha, tests y verificación en navegador.

---

## 6) Fase: operación incremental y cierre

**Tareas:**

- Verificar el flujo completo de nueva edición: importar cartas nuevas → ejecutar incremental → se etiquetan solo oráculos nuevos o cambiados → admin revisa lo dudoso; una nueva impresión no duplica trabajo.
- Verificar que un cambio de vocabulario, definición, playbook o modelo reencola las cartas afectadas según regla documentada, no siempre todo el catálogo.
- Documentar la operación: importar bulk Tagger, gestionar mapeo, ejecutar piloto/completo/incremental, revisar cola, atribución y uso de proveedor LLM sin secretos en repo.
- Documentar límites: sin filtros públicos por tag, sin recomendador, sin embeddings y sin relaciones de sinergia.

**Criterios de aceptación:**

- Existe un runbook reproducible para nueva edición y para reprocesado.
- Los overrides manuales sobreviven a todas las ejecuciones incrementales.
- Un fallo de modelo/importación es visible en el resumen y no corrompe datos.
- La documentación deja claro qué queda para parejas futuras.

---

## Documentación

- Registrar `B-CARD-TAGS ↔ F-CARD-TAGS` en `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`; marcar filtros por tag como tareas posteriores independientes.
- Añadir la decisión en `docs/DECISION_LOG.md` con el siguiente D disponible: alcance global, atómico, Oracle-level, Tagger como evidencia, sin sinergias estáticas, intensidad/confianza, visibilidad pública/admin y fuera de alcance.
- Crear la especificación viva del vocabulario y el playbook versionado; documentar el golden set y los umbrales de calidad.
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

## Definition of Done

1. Existe vocabulario canónico con claves estables, etiquetas ES/EN, definiciones, aliases, familias y visibilidad; asignaciones por `oracle_id` con intensidad, confianza, fuente, evidencia y versiones; migración y tests de esquema/migración en verde.
2. Tagger se importa como evidencia versionada, se mapea a tags canónicos sin auto-crear vocabulario y nunca se expone al usuario público.
3. Existe playbook versionado, golden set y pipeline de agente configurable que solo asigna IDs canónicos, no pisa correcciones admin, trabaja en modo seco y soporta ejecución inicial e incremental.
4. El piloto se revisa y aprueba con umbrales documentados; después se ejecuta la pasada inicial completa.
5. Un admin puede gestionar vocabulario, revisar propuestas y corregir asignaciones desde una pantalla protegida, sin acceso a DB/CLI.
6. La ficha pública muestra solo tags canónicos visibles de efecto: top 5 por intensidad + “Ver todos”, etiquetas en ES/EN y estados vacío/error accesibles; nunca muestra Tagger, afinidades, condiciones internas ni confianza.
7. Pasan compilación, tests unitarios/integración/HTTP, contrato, frontend (test/coverage/build), accesibilidad y verificación manual con datos reales.
8. La documentación (planes/pareja, DECISION_LOG, playbook, importación, operación) está actualizada. No se han incluido filtros por tag, recomendador ni embeddings.
