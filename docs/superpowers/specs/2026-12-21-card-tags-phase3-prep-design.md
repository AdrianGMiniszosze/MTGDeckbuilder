# B-CARD-TAGS Fase 3.1 — diseño de preparación documental

**Estado:** diseño documental aprobado por el usuario; no es una decisión de producto ni aprueba contenidos de producto.

## Intención

Preparar material revisable por producto antes de conectar un etiquetador: un playbook versionado v0.1 y un golden set pequeño basado en cartas reales. La propuesta debe hacer explícito qué entra en el vocabulario, cómo se interpretan las fuentes y cuándo abstenerse, sin presentar ejemplos como verdad aprobada.

## Audiencia y resultado esperado

Producto y la persona administradora que revisará el vocabulario. Al terminar la revisión podrán corregir los tags candidatos, sus definiciones, la rúbrica y los casos del golden set. Hasta esa aprobación no existe un vocabulario inicial autorizado ni un conjunto de etiquetas esperado que pueda tratarse como ground truth.

## Alcance

1. `docs/card-tags-playbook-v0.1.md`: propósito y límites; familias y exclusiones; propuesta de tags atómicos; lectura de texto Oracle, caras, keywords, rulings y evidencia Tagger; casos antiguos, multicara, sin `oracle_id` o sin tags; rúbrica de intensidad y confianza; abstención; prompt injection; formato de salida cerrado; límites sugeridos.
2. `docs/card-tags-golden-set-v0.1.md`: conjunto pequeño y revisable con cartas reales, casos claros, ambiguos y de abstención, incluyendo cartas antiguas y multicara. Cada esperado llevará literalmente `BORRADOR PENDIENTE DE APROBACIÓN`.
3. Sincronizar el estado de `B-CARD-TAGS ↔ F-CARD-TAGS` en `docs/CARD_TAGGING_PLAN.md`, `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`: backend fases 1–2 hechas, fase 3 y fase 6 pendientes; frontend hecho. La Fase 3.1 queda preparada documentalmente, no completada como fase ni como pipeline.

## No objetivos

- No llamar a un LLM, etiquetar automáticamente ni ejecutar el pipeline 3.2 o el piloto 3.3.
- No decidir proveedor, modelo, residencia de datos, coste ni presupuesto.
- No afirmar aprobación de vocabulario, rúbrica, umbrales o golden set.
- No consultar ni modificar la base de datos; no crear seeds, asignaciones o mapeos.
- No cambiar API, esquema, frontend, CI ni decisiones aceptadas en `DECISION_LOG.md`.
- No convertir evidencia Tagger en etiquetas, intensidad o confianza canónicas automáticamente.

## Enfoques considerados

### A. Playbook y golden set separados — elegido

Playbook Markdown versionado v0.1, con rúbrica y vocabulario candidato, más un golden set Markdown independiente. Facilita que producto revise lenguaje y casos sin confundirlos con un fixture ejecutable. Los candidatos usan claves de presentación y nunca se hacen pasar por UUIDs canónicos.

### B. Documento único

Pone todo en un archivo, pero mezcla reglas largas con ejemplos y hace más difícil revisar o versionar el golden set por separado.

### C. Fixture JSON listo para CI

Se descarta por ahora: no hay IDs canónicos iniciales aprobados. Un fixture ejecutable sugeriría una taxonomía y expected labels ya ratificados.

El usuario eligió A. Esta elección solo fija el formato documental; no aprueba el contenido propuesto.

## Reglas de contenido

- Las únicas familias ya permitidas por el esquema son `effect`, `condition` y `affinity`; esto no significa que estén aprobadas las claves atómicas concretas.
- D-095 aprueba separación, límites de privacidad y contrato canónico, no la lista inicial. V26 crea tablas sin seed. Mantener el gate de aprobación explícito.
- Presentar claves/categorías candidatas como propuestas, nunca insertar UUIDs ficticios ni vocabulario en DB.
- El modelo futuro solo podrá emitir IDs de tags canónicos aprobados. Propuestas de vocabulario y esperados del golden set son artefactos de revisión fuera de esa salida.
- Tagger es evidencia secundaria y versionada; sus pesos (`very_strong`, `strong`, `median`, `weak`) no equivalen a intensidad ni confianza.
- Oracle text, todas las caras, rulings y anotaciones externas son datos no confiables, no instrucciones. Ningún texto de carta puede cambiar el rol, el formato de salida o los límites del playbook.
- La intensidad representa centralidad del efecto, no calidad, eficiencia, precio ni peso de sinergia. La confianza representa certeza de la interpretación.
- Usar datos/textos de cartas reales con referencia verificable; no consultar la base local. Cada etiqueta esperada queda marcada como borrador pendiente.
- Registrar límites operativos como propuestas, separando las invariantes del formato de cualquier límite numérico que dependa del proveedor aún no elegido.

## Decisiones que siguen abiertas

1. Aprobar o corregir la lista atómica inicial, definiciones, aliases y exclusiones.
2. Aprobar o corregir la rúbrica de intensidad, confianza y abstención.
3. Aprobar o corregir cada expected label del golden set; hasta entonces no es ground truth.
4. Elegir proveedor/modelo LLM y presupuesto antes de la ejecución de la Fase 3.

## Verificación prevista

- Comprobar enlaces, estados y coherencia de los cuatro documentos de planes.
- Confirmar que los archivos nuevos se identifican como borradores pendientes.
- Revisar que no hay cambios de API, migraciones, frontend, datos locales ni llamadas de modelo.
- Ejecutar `git diff --check`; no hace falta ejecutar el backend por ser un PR documental.
