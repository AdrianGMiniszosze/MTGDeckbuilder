# Registro de decisiones

- **Estado:** vivo, append-only
- **Alcance:** decisiones de producto, alcance y prioridad, con su motivo
- **Relacionado:** `docs/ARCHITECTURE_DECISIONS.md` (ADR), `docs/DECK_VALIDATION_MODEL.md`

## 1. Para qué existe

Los ADR explican **cómo está construido** el sistema. Este registro explica **qué se
decidió, cuándo y por qué**, incluido lo que se decidió *no* hacer. Sirve para responder
dentro de seis meses a la pregunta "¿esto por qué está así?" sin depender de la memoria
ni del historial de chat.

## 2. Reglas

1. **Append-only.** No se reescribe una entrada antigua. Si algo cambia, se añade una
   nueva que la reemplaza y se marca la anterior como `Reemplazada por D-XXX`.
2. **Una decisión por entrada.** Si una conversación produce cinco decisiones, son
   cinco entradas.
3. **Siempre con motivo.** "Porque lo dijo el usuario" no es un motivo; se anota la
   razón de producto o técnica.
4. **Alternativas descartadas.** Es la parte que más se agradece después.
5. **Señal de revisión.** Cuándo merece la pena volver a mirarla.
6. **Si es arquitectónica**, la entrada apunta al ADR que la desarrolla.

## 3. Índice

| ID | Fecha | Decisión | Estado |
|---|---|---|---|
| D-001 | 2026-11-14 | Mazos en `draft` permisivo y `published` estricto | Aceptada |
| D-002 | 2026-11-14 | Política de mazos en Java; la BD solo guarda la forma | Aceptada |
| D-003 | 2026-11-14 | Formato obligatorio y fila `Casual` en lugar de `NULL` | Aceptada |
| D-004 | 2026-11-14 | `copies_limit` sustituye a `unlimited_copies` | Aceptada |
| D-005 | 2026-11-14 | Recuento de copias por `oracle_id` | Aceptada |
| D-006 | 2026-11-14 | Publicación fallida devuelve `409 Conflict` | Aceptada |
| D-007 | 2026-11-14 | Publicar con `LEGALITY_UNKNOWN` está permitido | Aceptada |
| D-008 | 2026-11-14 | Importación: script manual ahora, CLI Java después | Implementada (D-023–D-033) |
| D-009 | 2026-11-14 | Colecciones y wishlist no viven en `decks` | Aceptada (sin fecha de inicio) |
| D-010 | 2026-11-14 | Este registro de decisiones existe | Aceptada |
| D-011 | 2026-11-14 | Directorios en minúsculas, verificados en CI | Aceptada |
| D-012 | 2026-11-14 | `MISSING_COMMANDER` diferido hasta tener campo de comandante | Implementada (D-021) |
| D-013 | 2026-11-14 | Los issues viven solo en el mazo, no en cada fila | Aceptada |
| D-014 | 2026-11-14 | La lista de mazos no calcula el diagnóstico | Aceptada |
| D-015 | 2026-11-15 | Los listados cargan los tableros con una consulta extra | Aceptada |
| D-016 | 2026-11-15 | JaCoCo mide cobertura y actúa como trinquete | Aceptada |
| D-017 | 2026-11-15 | Las consultas nativas parametrizan todos los filtros | Aceptada |
| D-018 | 2026-11-15 | El cargador identifica impresiones por `scryfall_id` y es idempotente | Aceptada |
| D-019 | 2026-11-16 | `card_tag` se reserva para tags semánticos | Aceptada |
| D-020 | 2026-11-16 | Los enums del contrato se convierten por valor, no por nombre | Aceptada |
| D-021 | 2026-11-16 | Comandante dentro del mazo, con pareja opcional en `deck_commander` | Aceptada |
| D-022 | 2026-11-17 | El `PUT` actualiza la entidad gestionada, no fusiona una copia | Aceptada |
| D-023 | 2026-11-17 | Importador como CLI Java con perfil `import` | Aceptada |
| D-024 | 2026-11-17 | Escritura del importador con JDBC y SQL explícito | Aceptada |
| D-025 | 2026-11-17 | Streaming y lotes con reintento fila a fila | Aceptada |
| D-026 | 2026-11-17 | `is_obsolete` para lo retirado; nunca borrar cartas | Aceptada |
| D-027 | 2026-11-17 | Hijos y legalidades se reemplazan por carta | Aceptada |
| D-028 | 2026-11-17 | Caras reales en `card_faces`; sin limpieza automática | Aceptada |
| D-029 | 2026-11-17 | Precios: último valor en `cards`, sin histórico | Aceptada |
| D-030 | 2026-11-17 | Rulings por `oracle_id` desde un bulk aparte | Aceptada |
| D-031 | 2026-11-17 | Advisory lock, códigos de salida y resumen | Aceptada |
| D-032 | 2026-11-17 | Barrido seguro: guarda `seen = 0`, `updated_at` y limpieza por `run_id` | Aceptada |
| D-033 | 2026-11-18 | Espejo de rulings con staging; pasos destructivos solo sin fallos | Aceptada |
| D-034 | 2026-11-18 | Las obsoletas se ocultan por defecto; `include_obsolete` las muestra | Aceptada |
| D-035 | 2026-11-18 | Los parámetros se enlazan por el nombre del contrato | Aceptada |
| D-036 | 2026-11-18 | Usuario sin contraseña es `400`; el hash nunca se serializa | Aceptada |
| D-037 | 2026-11-18 | `ddl-auto=validate` contra Flyway como test de deriva | Aceptada |
| D-038 | 2026-11-18 | Contraseñas con BCrypt; 72 bytes máximo | Aceptada |
| D-039 | 2026-11-19 | El contrato no escribe cartas ni sets; solo lectura | Aceptada |
| D-040 | 2026-11-19 | `ContractConformanceTest` impide operaciones sin implementar | Aceptada |
| D-041 | 2026-11-19 | `Format` expone sus reglas reales; `deck_size` es derivado | Aceptada |
| D-042 | 2026-11-19 | `GET /decks` filtra por dueño, formato y estado | Aceptada |
| D-043 | 2026-11-19 | Tags de carta con payload propio y borrado idempotente | Aceptada |
| D-044 | 2026-11-19 | `card_text` sin límite artificial en el contrato | Aceptada |
| D-045 | 2026-11-19 | Diagnóstico calculado nullable en el contrato | Aceptada |
| D-046 | 2026-11-19 | Access JWT corto y refresh opaco rotatorio | Aceptada |
| D-047 | 2026-11-19 | Registro público y alta administrativa separada | Aceptada |
| D-048 | 2026-11-19 | Visibilidad pública y propiedad de mazos | Aceptada |
| D-049 | 2026-11-19 | Bootstrap de primer administrador opt-in | Aceptada |
| D-050 | 2026-11-19 | Rate limit de auth compartido por PostgreSQL | Aceptada |
| D-051 | 2026-11-19 | Verificación de email y recuperación con tokens de acción | Aceptada |
| D-052 | 2026-11-19 | Perfil prod estricto y Compose solo para desarrollo | Aceptada |
| D-053 | 2026-11-20 | Ficha de carta en diálogo con URL y contrato ampliado | Reemplazada por D-060 en la presentación |
| D-054 | 2026-11-22 | Datos de comunidad y de otros mazos quedan fuera del producto | Aceptada (no se implementa) |
| D-055 | 2026-12-03 | Contrato de la ficha de carta y envoltorios paginados | Aceptada e implementada |
| D-056 | 2026-12-04 | Refresh token en cookie HttpOnly | Aceptada e implementada |
| D-057 | 2026-12-05 | Inventario personal en `collection_entries`, no en mazos | Aceptada e implementada (backend) |
| D-058 | 2026-12-06 | Cambio de credenciales con contraseña actual y doble opt-in de correo | Aceptada e implementada (backend) |
| D-059 | 2026-12-07 | Datos de carta en inglés; localización aparcada | Aceptada (no se implementa) |
| D-060 | 2026-12-07 | Ficha de carta como página `/cards/:id` | Aceptada e implementada (frontend) |
| D-061 | 2026-12-08 | Resumen de mazo ligero | Aceptada e implementada (backend) |
| D-062 | 2026-12-08 | Buscador único por `oracle_id` | Aceptada e implementada |
| D-063 | 2026-12-08 | Comandante al borrar la última copia | Aceptada e implementada |
| D-064 | 2026-12-08 | Carpetas privadas de dos niveles | Aceptada e implementada |
| D-065 | 2026-12-08 | Portada derivada y orden por `added_at` | Aceptada e implementada |
| D-066 | 2026-12-08 | Catálogo de sets paginado y buscable | Aceptada e implementada |
| D-067 | 2026-12-08 | Poda de tests tautológicos y recalibrado de cobertura | Aceptada e implementada |
| D-068 | 2026-12-08 | Modo `within` en el filtro de colores | Aceptada e implementada |
| D-069 | 2026-12-09 | Términos AND en `text_contains` | Aceptada e implementada |
| D-070 | 2026-12-12 | Acabado por fila en `card_deck` | Aceptada e implementada |
| D-095 | 2026-12-20 | Vocabulario canónico separado y lectura pública saneada | Aceptada e implementada (Fase 1) |
| D-097 | 2026-12-25 | Logout inmune al rate limit y límites por identidad/ruta canónica | Aceptada e implementada |
| D-098 | 2026-12-26 | Límite de copias uniforme al escribir contenido de mazo | Aceptada e implementada |
| D-099 | 2026-12-26 | Borrado definitivo permitido en mazos publicados | Aceptada e implementada (`#73`) |
| D-100 | 2026-12-26 | Comandantes coherentes al reemplazar el contenido del mazo | Aceptada e implementada (`#73`) |
| D-101 | 2026-12-26 | Coste de busqueda acotado por pagina, lote y cuerpo | Aceptada e implementada (`#72`) |
| D-102 | 2026-12-26 | Entrega transaccional de correo de autenticacion | Aceptada e implementada (`#68`) |

## 4. Entradas

### D-001 - Mazos en `draft` permisivo y `published` estricto

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Añadir `decks.status` (`draft` | `published`). Guardar un mazo nunca
  aplica reglas de formato; la legalidad se calcula como diagnóstico y solo bloquea al
  publicar. Editar un mazo publicado lo devuelve a `draft`.
- **Contexto:** El veto al guardar impedía tener mazos a medio construir y devolvía un
  único mensaje sin decir qué carta era el problema. La validación Java existía pero no
  estaba cableada.
- **Por qué:** El usuario quiere poder guardar cualquier cosa y ver avisos por carta.
  Un editor que rechaza el guardado no permite trabajar.
- **Alternativas descartadas:**
  - Bloquear al guardar: peor experiencia y sin información accionable.
  - No validar nunca: sin garantía en servidor de que lo publicado sea jugable.
- **Consecuencias:** `V3` añade `status` y `published_at`; el contrato publica
  `validation_status` e `issues`; hay que reescribir el smoke de Flyway.
- **Revisar si:** aparece un caso de uso de mazos colaborativos donde "publicado" y
  "editable" deban convivir.

### D-002 - Política de mazos en Java; la BD solo guarda la forma

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Eliminar el trigger `check_card_quantity` y su función. La BD conserva
  FKs, `UNIQUE`, `CHECK` de cantidad y sección; las reglas de formato pasan a Java
  (`DeckValidationService`).
- **Contexto:** Las reglas estaban duplicadas en PL/pgSQL y Java, y el SQL no podía
  cubrir companions (Umori, Yorion, Zirda). El trigger tampoco cubría `DELETE`, así que
  `decks.updated_at` se quedaba desactualizado al quitar la última copia.
- **Por qué:** Una sola definición de cada regla. La API es el único escritor de
  `decks` y `card_deck`, así que la red de seguridad SQL protege un escenario que no
  existe y a cambio garantiza deuda.
- **Alternativas descartadas:**
  - Trigger solo para `published`: mantiene dos implementaciones y sigue sin cubrir
    companions.
  - Trigger adicional sobre `UPDATE OF status` en `decks`: duplica el validador entero
    en SQL.
- **Consecuencias:** Una escritura manual por `psql` podría dejar un mazo publicado
  ilegal. `decks.updated_at` pasa a gestionarse en Java, incluido el caso `DELETE`.
- **Revisar si:** aparece un segundo escritor de mazos (importador, panel de
  administración, migración de datos). Entonces se replantea la red de seguridad.
- **ADR:** ADR-007 (reemplaza ADR-002).

### D-003 - Formato obligatorio y fila `Casual` en lugar de `NULL`

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** `format` pasa a `required` en `openapi.yml`. Los mazos "for fun" usan
  una fila `Casual` en `formats` (`min_deck_size = 0`, topes `NULL`,
  `tracks_legality = FALSE`).
- **Contexto:** `decks.format_id` es `NOT NULL` desde `V1`, pero el contrato lo daba por
  opcional, así que omitirlo producía un `409` de integridad en lugar de un `400` de
  validación. `NULL` habría exigido relajar el esquema.
- **Por qué:** `NULL` significa "no lo he rellenado"; `Casual` significa "no quiero
  reglas". Son cosas distintas y en la interfaz `Casual` es una opción visible.
- **Alternativas descartadas:** `format_id` nullable + ramificar la validación;
  enum de formato en el contrato (era un id numérico de `formats`).
- **Consecuencias:** Un formato más en el seed; `formats` gana `tracks_legality`.
- **Revisar si:** se quiere separar "sin reglas" de "reglas caseras configurables".

### D-004 - `copies_limit` sustituye a `unlimited_copies`

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** `cards.unlimited_copies BOOLEAN` pasa a `cards.copies_limit INTEGER`
  (`NULL` = manda el formato, `0` = sin límite, `N` = tope exacto).
- **Contexto:** El booleano no expresaba Seven Dwarves (7) ni Nazgûl (9), y nadie lo
  rellenaba: no hay importador que lo dedujera.
- **Por qué:** Un entero cubre los tres casos con una sola columna y el texto de la
  carta gana al formato, que es como funciona el juego.
- **Alternativas descartadas:** mantener el booleano y añadir una columna aparte solo
  para los topes numéricos (dos fuentes de verdad).
- **Consecuencias:** Cambio breaking en el contrato de `Card` (sin consumidores);
  `V3` recrea la columna; el importador la deriva del `oracle_text`.
- **Revisar si:** aparecen cartas con reglas que no encajen en "sin límite" o "tope
  exacto" (por ejemplo, límites que dependan de otra carta en el mazo).

### D-005 - Recuento de copias por `oracle_id`

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** El límite de copias se calcula agrupando por `oracle_id`, no por
  `card_id` ni por `card_name`.
- **Contexto:** `card_id` es la impresión y `card_deck` permite una fila por impresión,
  así que 4 copias de dos impresiones distintas son 8 copias de la misma carta.
- **Por qué:** La regla del juego es por nombre de carta. `oracle_id` es estable entre
  reimpresiones y no depende del idioma, mientras que `card_name` sí puede variar.
- **Alternativas descartadas:** por `card_id` (deja pasar el caso de varias
  impresiones); por `card_name` (frágil ante idiomas).
- **Consecuencias:** El validador agrupa por `oracle_id`; el importador debe guardarlo.
- **Revisar si:** se importan cartas en varios idiomas con nombres traducidos.

### D-006 - Publicación fallida devuelve `409 Conflict`

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** `POST /decks/{id}/publish` responde `409 Conflict` con código
  `DECK_NOT_LEGAL` y la lista de `issues`.
- **Contexto:** Había que elegir entre `409` y `422`. El mazo existe y la petición está
  bien formada; lo que falla es una regla de negocio sobre el estado del recurso.
- **Por qué:** `409` describe conflicto con el estado actual, que es exactamente el caso.
- **Alternativas descartadas:** `422` (más propio de validación de forma).
- **Consecuencias:** Nuevo handler en `GlobalExceptionHandler`; el cuerpo incluye
  `issues` para que la interfaz no parsee mensajes.
- **Revisar si:** se adopta un estándar de errores distinto para toda la API.

### D-007 - Publicar con `LEGALITY_UNKNOWN` está permitido

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Los `issues` de severidad `warning` no bloquean la publicación. Solo los
  `error` lo hacen.
- **Contexto:** Tras un import parcial no hay filas en `card_legality`, así que todos los
  mazos saldrían ilegales por falta de datos, no por composición.
- **Por qué:** La ausencia de datos no es un defecto del mazo.
- **Alternativas descartadas:** tratar `unknown` como error (bloquea todo hasta tener
  legalidades completas).
- **Consecuencias:** `LEGALITY_UNKNOWN` se muestra como aviso; `tracks_legality = FALSE`
  no emite ni aviso.
- **Revisar si:** el import de legalidades pasa a ser fiable y se quiere endurecer.

### D-008 - Importación: script manual ahora, CLI Java después

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Mantener `import_cards.py` como cargador de pruebas, parcheado para el
  esquema post-`V3`. El importador definitivo será una CLI Java con upsert idempotente.
  La primera carga y las posteriores serán manuales hasta que haya usuarios reales.
- **Contexto:** El script no guardaba `scryfall_id` ni `oracle_id`, no importaba
  legalidades y escribía `unlimited_copies`, que desaparece en `V3`.
- **Por qué:** Sin datos reales no se puede probar la validación. Automatizar antes de
  tener idempotencia y marca de obsoletas convierte un dato viejo en datos corruptos.
- **Alternativas descartadas:** endpoint HTTP de importación (600 MB por HTTP); Spring
  Batch (dependencia innecesaria para un job); importar al arrancar la aplicación
  (alarga el boot y corre en cada despliegue).
- **Consecuencias:** El script no es idempotente: hay que recrear la BD. Antes de
  automatizar hacen falta upsert por `scryfall_id`, `is_obsolete` y no borrar nunca.
- **Actualización (D-018):** El upsert por `scryfall_id` y la idempotencia de las tablas
  hijas ya están implementados en el script; sigue pendiente `is_obsolete`, que va con
  el importador Java.
- **Actualización (2026-11-18, fase 6.6):** El script se retiró. La CLI Java cubre
  upsert, `is_obsolete`, caras, precios, rulings y códigos de salida; validada con el
  bulk real (118.404 líneas) y una segunda pasada con `inserted=0`. Ver
  `plan histórico del importador` §11.1.
- **Revisar si:** aparece la necesidad de refrescar precios o sets con frecuencia.
- **Detalle:** `docs/DATA_IMPORT.md`.

### D-009 - Colecciones y wishlist no viven en `decks`

- **Fecha:** 2026-11-14
- **Estado:** Aceptada, sin fecha de inicio
- **Decisión:** Una colección de cartas será una tabla propia (`user_card`), no un mazo.
  Wishlist será un flag o tabla gemela. No se implementa ahora.
- **Contexto:** Un mazo tiene formato, reglas y se juega; una colección es inventario
  sin formato ni legalidad.
- **Por qué:** Meterla en `decks` obligaría a un `format_id` falso y a excluirla de toda
  la validación.
- **Alternativas descartadas:** reutilizar `decks` con un formato "Collection"
  (contamina el modelo de mazos).
- **Consecuencias:** Ninguna hasta que se aborde; queda registrado para no confundirlo
  con "mazos sin formato".
- **Revisar si:** se prioriza inventario, wishlist o importación de colecciones.

### D-010 - Este registro de decisiones existe

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Crear `docs/DECISION_LOG.md` como registro cronológico de decisiones y
  sus motivos, separado de `docs/ARCHITECTURE_DECISIONS.md`.
- **Contexto:** El usuario quiere poder consultar por qué se decidió algo. Los ADR solo
  cubren decisiones de arquitectura y son más pesados de escribir.
- **Por qué:** Dos ritmos distintos: el ADR justifica un diseño, el registro deja
  constancia rápida de producto y alcance. Forzar todo a ADR haría que no se escribiera
  nada.
- **Alternativas descartadas:** un único archivo mezclando ambos (se vuelve ilegible);
  solo ADR (demasiada ceremonia para decisiones pequeñas).
- **Consecuencias:** Cada decisión relevante se anota al cerrarse, con alternativas y
  señal de revisión. Las arquitectónicas apuntan a su ADR.
- **Revisar si:** el archivo crece hasta ser incómodo; entonces se parte por año o por
  área.

### D-011 - Directorios en minúsculas, verificados en CI

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Todo segmento de directorio de una ruta versionada va en minúsculas y
  coincide con el `package` declarado. CI lo comprueba y falla si encuentra una mayúscula.
- **Contexto:** El índice guardaba 120 rutas como `com/deckbuilder/Mtgdeckbuilder/`
  mientras el disco y los `package` usaban `mtgdeckbuilder`; otras 7 ya estaban en
  minúsculas. Con `core.ignorecase=true` el desajuste es invisible en Windows, pero un
  checkout en Linux crea dos directorios para el mismo paquete. Ya obligó a añadir
  `DeckStatus.java` con `git update-index --cacheinfo`.
- **Por qué:** Un árbol que se ve distinto según el sistema operativo no es un contrato
  fiable: duplica clases, esconde la mitad del código a los refactors y obliga a un truco
  manual por cada fichero nuevo. El truco recurrente cuesta más que el arreglo único.
- **Alternativas descartadas:** dejar el caso y convivir con él (empeora con cada fichero
  nuevo); renombrar el paquete a algo más corto (cambio interno sin beneficio funcional,
  sigue siendo posible después); confiar en `.gitattributes` (no controla el caso de las
  rutas).
- **Consecuencias:** Commit `c7876a2` con 120 renombrados y cero cambios de contenido.
  Paso nuevo en `ci.yml`. En Windows, un renombrado solo de caso se hace con nombre
  temporal o re-indexando desde disco.
- **Revisar si:** se adopta un mono-repo con otros lenguajes y la regla necesita
  excepciones.

### D-012 - `MISSING_COMMANDER` diferido hasta tener campo de comandante

- **Fecha:** 2026-11-14
- **Estado:** Aceptada (diferida)
- **Decisión:** No emitir `MISSING_COMMANDER` en `evaluate()` por ahora. El código queda
  reservado, pero la regla se implementa junto con un campo de comandante en el esquema
  y en el contrato.
- **Contexto:** El modelo aprobado incluye `formats.requires_commander`, pero ni
  `decks` ni `openapi.yml` tienen un campo de comandante. Un mazo Commander cumpliría
  `requires_commander` sin poder declararlo, así que la regla rechazaría todos los mazos
  del formato sin ofrecer una salida.
- **Por qué:** Una validación insatisfacible es peor que una ausente: bloquea publicar
  sin que el usuario pueda arreglarlo. Es preferible publicar sin la comprobación y
  añadirla cuando exista el dato.
- **Alternativas descartadas:** usar `companionCardId` como comandante (son conceptos
  distintos y el contrato tampoco lo expone); derivar el comandante de la primera carta
  legendaria (heurística, no un dato); bloquear Commander hasta la fase 7 (impide probar
  el resto del modelo).
- **Consecuencias:** `MISSING_COMMANDER` no aparece en los resultados actuales. Commander
  se evalúa con copias, legalidad y tamaño, pero no con la presencia de comandante.
  Registrado en `docs/DECK_VALIDATION_MODEL.md` §4 y §7.1.
- **Actualización (D-021):** El campo ya existe (`commander_card_ids` + `deck_commander`),
  así que la regla se implementa y `MISSING_COMMANDER` vuelve a emitirse. Se mantiene como
  error de publicación: un mazo Commander sin comandante no es jugable.
- **Revisar si:** se añade `commander_card_id` (o equivalente) a `decks` y al contrato.

### D-013 - Los issues viven solo en el mazo, no en cada fila

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** `DeckIssue` se expone en `Deck.issues` y `CompleteDeck.issues`; no se
  añade `CardDeck.issues`.
- **Contexto:** El modelo inicial listaba `issues` también por fila de `card_deck`. Cada
  `DeckIssue` ya lleva `card_id`, `deck_content_id` y `section`, así que la fila no aporta
  información nueva.
- **Por qué:** Duplicar el mismo dato en cada fila agranda la respuesta y obliga a mapear
  y recorrer la lista dos veces. El cliente puede agrupar por `deck_content_id` con los
  issues del mazo.
- **Alternativas descartadas:** `CardDeck.issues` completo (duplicado); solo un booleano
  por fila (otro campo que mantener sincronizado).
- **Consecuencias:** El editor colorea filas cruzando `issues[].deck_content_id` con el
  `CardDeck.deck_id`/`card_id`. `DeckValidationMapper` es la única traducción de issues.
- **Revisar si:** el cliente necesita el diagnóstico por fila sin cargar el mazo completo.

### D-014 - La lista de mazos no calcula el diagnóstico

- **Fecha:** 2026-11-14
- **Estado:** Aceptada
- **Decisión:** Las respuestas de un solo mazo (`GET /decks/{id}`, `POST /decks`,
  `PUT /decks/{id}`, `publish`, `unpublish`) incluyen `validation_status`, `issue_count`
  e `issues`. `GET /decks` deja esos campos en `null`.
- **Contexto:** `evaluate()` consulta carta, formato, legalidad y copias. Calcularlo para
  cada elemento de una página de 20 añade decenas de consultas a una ruta de listado.
- **Por qué:** El listado sirve para navegar, no para editar. El coste por escritura es un
  `evaluate()` extra sobre un único mazo; el coste por página sería multiplicativo y
  innecesario.
- **Alternativas descartadas:** calcular en la lista (N+1); guardar el diagnóstico en la
  tabla (deja de ser calculado y se queda obsoleto); parámetro `include=validation`
  (complica el contrato antes de tener un cliente que lo pida).
- **Consecuencias:** El campo es nullable en el contrato; el cliente que quiera el
  diagnóstico de un mazo llama a `GET /decks/{id}/validation` o a `GET /decks/{id}`.
- **Revisar si:** aparece una pantalla que necesite diagnósticos de una página entera.

### D-015 - Los listados cargan los tableros con una consulta extra

- **Fecha:** 2026-11-15
- **Estado:** Aceptada
- **Decisión:** `getAll`, `findByUserId` y `findByFormat` piden las filas de
  `card_deck` de toda la página con `findByDeckIdIn` y las reparten por `deck_id`. Cada
  mazo del listado lleva sus tableros (`main_board`, `side_board`, `maybe_board`).
- **Contexto:** El contrato devuelve `CompleteDeck` en `GET /decks`, pero
  `DeckEntity.cards` es `@OneToMany(mappedBy = "deck")` y el servicio inserta la relación
  solo con `deck_id`, sin tocar la colección JPA. Resultado: los listados devolvían
  tableros vacíos aunque el detalle ya los cargaba.
- **Por qué:** Un `CompleteDeck` sin cartas es una mentira del contrato en la ruta que
  usa cualquier listado. Cargarlo con dos consultas por página (cabeceras + filas) es
  barato y no cae en N+1.
- **Alternativas descartadas:** dejar los tableros vacíos y documentarlo (el cliente no
  podría pintar la lista); mapear la relación JPA en el servicio (exigiría mantener la
  colección sincronizada o reescribir la inserción); `JOIN FETCH` por mazo (N+1).
- **Consecuencias:** Una consulta extra por página, también en la lista vacía → se evita
  con un corto retorno temprano. `DeckServiceImplTest` deja de usar `toModelList`.
- **Revisar si:** la lista crece a cientos de filas por página o aparece un parámetro
  para pedir solo cabeceras.

### D-016 - JaCoCo mide cobertura y actúa como trinquete

- **Fecha:** 2026-11-15
- **Estado:** Aceptada
- **Decisión:** Añadir `jacoco-maven-plugin` (0.8.13) con agente en cada `test`, informe
  HTML en `target/site/jacoco/` y `check` en `verify`. CI ejecuta
  `jacoco:report jacoco:check` tras las tres tandas de tests y publica el informe como
  artefacto. Los umbrales son un trinquete de bundle (no por clase): ahora 99 % de
  líneas y 94 % de ramas, y solo suben.
- **Contexto:** No había ninguna medida de cobertura, así que "¿esto está probado?" se
  respondía leyendo el código. El primer informe combinado (unitarias + integración +
  smoke) dio 68,6 % de líneas y 42,3 % de ramas; las mayores lagunas eran
  `CardRepositoryImpl`, `GlobalExceptionHandler` y `CompanionRules`. Tras cubrirlas y
  añadir tests de `CardColor`, `CardTagServiceImpl` y el SQL real de búsqueda, el
  informe combinado subió a 91,6 % / 71,4 %, y el suelo se movió con él a 89 / 69. Al
  cubrir después la validación de mazos, los criterios de búsqueda, las claves
  compuestas, la paginación y los mapeadores, quedó en 99,9 % / 94,9 %, con el suelo en
  99 / 94. Una pasada solo de unitarias (79,4 / 56,9 al principio) no alcanza el suelo:
  el gate es de suite completa.
- **Por qué:** El suelo por debajo de la cifra actual impide retroceder sin obligar a
  arreglar de golpe toda la deuda. Un umbral por clase habría fallado el primer día en
  clases sin test y se habría desactivado.
- **Alternativas descartadas:** umbral por clase o por paquete desde el inicio (demasiado
  ruido); exigir 80 % antes de cubrir nada (bloquearía el trabajo en curso); sin `check`
  y solo informe (nadie mira un informe que no rompe nada).
- **Consecuencias:** Toda tanda de tests escribe `target/jacoco.exec`, así que el informe
  es acumulativo; hay que regenerarlo tras correr la suite completa y hacer `clean` para
  medir una tanda aislada. Una pasada solo de unitarias no pasa el gate por diseño. El
  `argLine` de surefire usa `@{argLine}` para no pisar el agente de Mockito. Se excluyen
  las clases generadas de OpenAPI, los `*Impl` de MapStruct y los métodos anotados con
  `@lombok.Generated`.
- **Revisar si:** se busca el último punto de cobertura (`main()` de
  `MtgdeckbuilderApplication` y las ramas sueltas de `CardServiceImpl` y
  `CompanionRules`); si no, el suelo ya no tiene margen para bajar y cualquier código
  nuevo sin test romperá el build, que es justo el objetivo.
- **Actualización (D-021):** tras cubrir el comandante, el informe combinado quedó en
  99,87 % de líneas y 95,21 % de ramas, y el suelo subió a **99,8 / 95**.
- **Actualización (2026-11-16, tras el `PUT` parcial):** 99,88 % de líneas y 95,31 % de
  ramas; el suelo de ramas sube a **95,3**.
- **Actualización (2026-11-18, tras el importador 6.5):** 99,91 % de líneas y 95,96 % de
  ramas; el suelo sube a **99,9 / 95,8**. Solo quedan sin cubrir las dos líneas de
  `main()`; el resto del hueco son ramas defensivas de la API.
- **Actualización (2026-11-19, fase 10):** la suite completa quedó en **100 % de líneas /
  96,73 % de ramas**. El suelo sube a **100 / 96,7**; el manejo defensivo de ramas no
  cubiertas sigue siendo el único margen restante.
- **Actualización (2026-11-19, fase 11):** con los límites de abuso y sus pruebas, la suite
  completa quedó en **100 % de líneas / 96,92 % de ramas**. El suelo sube a **100 / 96,9**.
- **Actualización (2026-11-19, fase 12):** la suite completa con verificación y recuperación
  de cuentas quedó en **100 % de líneas / 97,11 % de ramas**. El suelo sube a **100 / 97,1**.
- **Actualización (2026-11-19, fase 13):** la suite completa con validación de despliegue y
  CORS quedó en **100 % de líneas / 97,21 % de ramas**. El suelo sube a **100 / 97,2**.

### D-017 - Las consultas nativas parametrizan todos los filtros

- **Fecha:** 2026-11-15
- **Estado:** Aceptada
- **Decisión:** En `CardRepositoryImpl.findRandomCards`, las únicas partes que se
  construyen como texto son las cláusulas fijas; todo valor que venga de la petición
  (tipo, rareza, formato, límite) se enlaza con `setParameter`. Se eliminan
  `buildRandomQuerySql`, `findRandomCardsWithFormatNative` y el `CriteriaQuery` que no
  se llegaba a ejecutar cuando había `formatId`.
- **Contexto:** La versión anterior concatenaba `type`, `rarity` y `formatId` dentro del
  SQL (`LOWER('...')`, `format_id = 3`) y solo el límite era parámetro. El filtro de
  formato además usaba `LEFT JOIN`, así que un `formatId` presente devolvía también
  cartas sin fila en `card_legality`. Nadie lo explotaba, pero era inyección SQL en una
  ruta pública y un resultado incorrecto.
- **Por qué:** Un valor de request nunca debe convertirse en sintaxis. El `JOIN` interno
  además hace que "cartas de este formato" signifique exactamente eso.
- **Alternativas descartadas:** escapar comillas a mano (frágil y no cubre todos los
  casos); mantener el `CriteriaQuery` muerto (código que aparenta cubrir un caso y no lo
  hace); dejar el `LEFT JOIN` y filtrar en Java (más código y menos preciso).
- **Consecuencias:** La consulta tiene un único camino, con parámetros posicionales en
  orden. `CardRepositorySearchIntegrationTest` ejecuta el SQL real contra PostgreSQL,
  cubre cada combinación de filtros y comprueba que un payload tipo `' OR 1=1 --` no
  devuelve filas ni altera la tabla.
- **Revisar si:** se añaden más consultas nativas: todas deben seguir la misma regla, y
  cualquier `+ valor +` dentro de un `String` que acabe en `createNativeQuery` es un bug.

### D-018 - El cargador identifica impresiones por `scryfall_id` y es idempotente

- **Fecha:** 2026-11-15
- **Estado:** Aceptada
- **Decisión:** `import_cards.py` usa el campo `id` de Scryfall como `cards.scryfall_id`
  y hace upsert por esa columna. Las caras sintéticas de una carta multiforma, que no
  tienen impresión propia, se localizan por `(card_name, set_id, collector_number)`.
  Todas las tablas hijas usan `ON CONFLICT` y cada carta/cara se escribe bajo un
  savepoint propio. El fichero se lee en streaming.
- **Contexto:** El script leía `scryfall_id` de un campo que Scryfall no envía (el UUID
  está en `id`), así que la columna quedaba `NULL`. Además insertaba sin conflicto,
  deduplicaba por `card_name` (impidiendo varias impresiones), escribía en la tabla
  inexistente `card_set`, guardaba el UUID de set de Scryfall en `cards.set_id` y un
  error de una carta abortaba el lote entero. Los `ON CONFLICT` de los hijos faltaban,
  así que la segunda pasada rompía. `analyze_skips_in_json` y `diagnose_table_structure`
  cargaban los 632 MB en memoria.
- **Por qué:** `scryfall_id` es la única identidad de impresión estable: dos
  impresiones distintas del mismo `oracle_id` son filas distintas y un reimport debe
  refrescarlas, no duplicarlas ni saltarlas por nombre. Identificar las caras por la
  tupla es el único trío estable que queda cuando no hay UUID propio. Los savepoints
  convierten un dato corrupto en una fila fallida contada, no en una importación
  perdida.
- **Alternativas descartadas:**
  - Seguir deduplicando por `card_name`: pierde reprints, que son la mayoría del bulk.
  - `DELETE` + `INSERT` por lote: `card_deck.card_id` es `ON DELETE CASCADE` y vaciaría
    mazos.
  - Insertar las caras sintéticas con un `scryfall_id` inventado: rompe la unicidad y
    confunde la identidad de impresión.
  - Cargar el JSONL entero con `json.load`: necesita varios GB de RAM para un fichero
    de 632 MB.
- **Consecuencias:** Reejecutar el script deja el mismo número de filas y refresca
  textos, legalidades y keywords (y precios cuando se importen). Verificado sobre una
  muestra de 177 líneas: primera pasada 197 insertadas / 5 actualizadas / 5 saltadas,
  segunda pasada 0 insertadas / 202 actualizadas, contadores hijos idénticos. Un
  `scryfall_id` inválido descarta solo su fila. El diseño de caras sigue siendo
  provisional: el rediseño con `card_faces` va con el importador Java.
- **Revisar si:** se escribe el importador Java o se añade `card_faces`; entonces la
  tupla `(card_name, set_id, collector_number)` deja de ser necesaria.
- **Detalle:** `docs/DATA_IMPORT.md`; relacionada con D-008 y D-004.

### D-019 - `card_tag` se reserva para tags semánticos

- **Fecha:** 2026-11-16
- **Estado:** Aceptada
- **Decisión:** El cargador deja de escribir `tags` y `card_tag` para las keywords
  de Scryfall; solo puebla `card_keywords`. `card_tag` queda para tags semánticos
  con un `source` del contrato. Se eliminan las filas existentes con
  `source = 'scryfall_import'` y los tags que queden huérfanos.
- **Contexto:** El script creaba un tag por keyword y lo enlazaba en `card_tag` con
  `weight = random()` y `source = 'scryfall_import'`, valor que no existe en el
  enum del contrato. Esas 68.156 filas rompían la lectura de tags y dejaban la
  tabla que usarán recomendación y embeddings llena de ruido.
- **Por qué:** Una keyword oficial y un tag semántico son conceptos distintos: la
  primera ya vive en `card_keywords` y el peso aleatorio no aporta información.
- **Alternativas descartadas:**
  - Añadir `scryfall_import` al enum: conserva el ruido y el peso inventado.
  - Mapear esos orígenes a `heuristic`: miente sobre de dónde salió el tag.
- **Consecuencias:** `tags` queda vacía hasta que exista etiquetado semántico y el
  resumen del import ya no muestra "Tags created". Si aparece un `source`
  desconocido en la BD, el mapper degrada a `heuristic` y registra un warning, para
  que un dato inesperado no tumbe la lectura de la carta.
- **Revisar si:** se implementa el etiquetado semántico, el agente o la
  recomendación, que son los primeros consumidores reales de `card_tag`.

### D-020 - Los enums del contrato se convierten por valor, no por nombre

- **Fecha:** 2026-11-16
- **Estado:** Aceptada
- **Decisión:** `CardMapper` y `CardTagMapper` convierten los enums del contrato
  con métodos `default` que comparan `getValue()` en minúsculas; nunca con
  `Enum.valueOf` sobre texto de la BD. El contrato de rareza acepta los seis
  valores de Scryfall, incluido `bonus`. Una rareza desconocida degrada a
  `special` y un origen desconocido a `heuristic`, en ambos casos con warning.
- **Contexto:** La prueba HTTP con datos reales devolvía `500` con
  `No enum constant ...CardDTO$Rarity.common` en `/cards`, `/cards/search`,
  `/cards/random` y `/cards/{id}`. MapStruct generaba
  `Enum.valueOf(Rarity.class, card.getRarity())`, y la BD guarda `common` en
  minúsculas mientras la constante generada es `COMMON`; en sentido inverso habría
  guardado `COMMON`. `CardTagDTO.Source` tenía el mismo problema. Los tests con
  mocks nunca ejecutaban la conversión.
- **Por qué:** Scryfall publica las rarezas en minúsculas. `bonus` es una etiqueta
  propia de Scryfall (las 9 cartas del slot especial de Vintage Masters, los Power
  Nine), distinta de `special` (timeshifted, masterpieces): remapearla perdería
  información y la rareza no interviene en la validación de mazos.
- **Alternativas descartadas:**
  - Remapear `bonus` a `special`: mezcla dos conceptos distintos.
  - Normalizar la BD a mayúsculas: rompe la fidelidad con Scryfall y los filtros.
  - Lanzar excepción ante un valor desconocido: un dato nuevo de Scryfall tumbaría
    el listado entero en vez de una sola etiqueta.
- **Consecuencias:** Tres enums de rareza del contrato pasan a seis valores; tests
  de mapper en ambas direcciones (incluye `bonus` y valores desconocidos); el
  smoke con datos reales deja de devolver `500`.
- **Revisar si:** Scryfall añade otra rareza (el fallback la degrada a `special`
  con warning) o si el contrato pasa a exigir fidelidad estricta de origen.
- **Detalle:** `docs/DATA_IMPORT.md`; relacionada con D-018 y D-019.

### D-021 - Comandante dentro del mazo, con pareja opcional en `deck_commander`

- **Fecha:** 2026-11-16
- **Estado:** Aceptada
- **Decisión:** El comandante se declara con `commander_card_ids` en `Deck` y
  `CompleteDeck` (`array<int>`, `maxItems: 2`) y se persiste en la tabla
  `deck_commander(deck_id, card_id)` con PK compuesta y FKs `ON DELETE CASCADE`. La carta
  **debe existir ya en `card_deck` con `section = main`**: el campo solo marca la fila, no
  añade la carta. Enviar el campo ausente o `null` conserva la selección; una lista vacía
  la limpia (mismo criterio que `deck_contents`). La lista se devuelve ordenada por
  `card_id` para que respuestas y diagnóstico sean deterministas. Las reglas de qué carta
  puede ser comandante y qué parejas son válidas viven en `CommanderRules`, no en SQL.
- **Contexto:** D-012 difirió `MISSING_COMMANDER` porque no existía el dato. Al añadirlo
  había que elegir entre una columna en `decks` o una tabla. Los partners de Commander
  (2016 en adelante) y las variantes posteriores —`Choose a Background`,
  `Doctor's companion`, `Friends forever`, `Partner with <nombre>`— permiten dos
  comandantes, así que una sola columna no cubre el formato real. Tampoco servía
  `@ElementCollection`: los listados cargan los tableros de toda la página en una consulta
  (D-015) y una colección perezosa por mazo reintroduciría el N+1.
- **Por qué:**
  - Guardar el rol en tabla propia con PK `(deck_id, card_id)` impide duplicados y deja
    que la BD borre en cascada con el mazo o con la carta, sin triggers.
  - El comandante cuenta dentro de los 100: exigir su fila en `main` mantiene una sola
    fuente de verdad para el contenido y evita que el campo "añada" cartas invisibles.
  - El par ausente/`null` frente a lista vacía sigue el patrón ya establecido por
    `deck_contents`, así que un `PUT` parcial no borra datos por accidente.
  - Ordenar por `card_id` hace que dos peticiones equivalentes devuelvan el mismo JSON y
    que los `issues` no cambien de orden entre ejecuciones.
  - Las variantes de pareja son texto impreso (`keywords` y `card_text`), así que se
    resuelven en Java, donde ya viven las reglas, y no en la BD.
- **Alternativas descartadas:**
  - `decks.commander_card_id` (una columna): no admite parejas, que son legales desde
    2016, y obligaría a otra migración en cuanto se soportaran.
  - `@ElementCollection` sobre `DeckEntity`: N+1 en los listados o carga perezosa rota
    fuera de transacción.
  - Copiar el comandante dentro de `deck_contents` con una sección `commander`: lo saca
    de `main`, deja de contar para los 100 y duplica la carta en el mazo.
  - Validar la pareja en SQL: el texto de la carta no es consultable con reglas estables y
    D-002 ya decidió que la política vive en Java.
- **Consecuencias:**
  - `V4__commander.sql` crea la tabla, el índice por `card_id` y los comentarios.
  - Códigos nuevos: `TOO_MANY_COMMANDERS`, `INVALID_COMMANDER`, `INVALID_COMMANDER_PAIR`,
    `COMMANDER_NOT_LEGAL`, `COLOR_IDENTITY_VIOLATION`. Una carta ilegal que además es
    comandante emite `COMMANDER_NOT_LEGAL` en vez de `CARD_BANNED`/`CARD_NOT_LEGAL` para
    que el cliente sepa que el arreglo es cambiar el comandante.
  - `MISSING_COMMANDER` se emite cuando `formats.requires_commander` está activo y no hay
    filas; `TOO_MANY_COMMANDERS` queda como defensa para datos persistidos o antiguos,
    porque el contrato ya rechaza más de dos con `maxItems: 2`.
  - `DeckServiceImpl.replaceDeckCommanders` hace `flush()` tras el `deleteByDeckId`: la
    clave es asignada y el reinsert de un comandante conservado se fusionaría con la fila
    borrada.
  - La identidad de color se comprueba contra la unión de los comandantes declarados en
    `main` y `sideboard`; `maybeboard` queda fuera porque no es parte jugable.
- **Revisar si:** se implementa el importador Java de datos (podría normalizar las
  variantes de pareja en un campo propio), si se quieren comandantes fuera de `main`, o si
  se añaden formatos con reglas de comandante distintas (Brawl, Oathbreaker).
- **Detalle:** `docs/DECK_VALIDATION_MODEL.md` §4, §5, §6 y §7; relacionada con D-001,
  D-002, D-012 y D-015.

### D-022 - El `PUT` actualiza la entidad gestionada, no fusiona una copia

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** `DeckServiceImpl.update` carga la entidad existente y deja que
  `DeckEntityMapper.updateEntity` copie el modelo sobre ella (`@MappingTarget`),
  ignorando `id`, `created` y `cards`. No se vuelve a llamar a `toEntity` ni se fusiona
  una instancia nueva.
- **Contexto:** `DeckEntity.cards` es
  `@OneToMany(mappedBy = "deck", cascade = ALL, orphanRemoval = true)`. El `PUT` parcial
  omite `deck_contents` cuando el cliente no quiere tocar el contenido; el servicio
  recibía `cards = null` y no ejecutaba `replaceDeckCards`. Aun así las filas
  desaparecían: fusionar una `DeckEntity` recién construida (con la lista de cartas
  vacía) hace que Hibernate compare esa lista con la colección persistida y aplique
  `orphanRemoval` a todas las filas.
- **Por qué:**
  - Actualizar sobre la instancia gestionada deja la colección intacta sin depender del
    orden de los `flush`.
  - El mapper sigue siendo la única traducción modelo ↔ entidad; solo se añade la
    variante de actualización.
  - Ignorar `cards` es explícito: el contenido se reemplaza en
    `replaceDeckCards`, no por el mapeo genérico.
- **Alternativas descartadas:**
  - `entity.setCards(null)` antes del `save`: funciona por un detalle de Hibernate
    (una colección nula no se fusiona) y volvería a romperse con la siguiente colección.
  - Cargar y reinsertar las cartas en cada `PUT`: borra y reescribe filas que el
    cliente no ha tocado.
  - Quitar `orphanRemoval`: deja filas huérfanas cuando de verdad se elimina un mazo.
- **Consecuencias:**
  - `DeckEntityMapper.updateEntity` es la ruta de actualización; `toEntity` queda para
    `create`.
  - El test HTTP de conservación hace `flush()` + `clear()` del setup. Con la
    transacción del test abierta las filas no estaban en la BD al fusionar, así que el
    bug pasaba inadvertido.
  - Un `PUT` que solo cambia el nombre conserva contenido, comandantes e `is_private`.
- **Revisar si:** se añade otra colección con `orphanRemoval` a `DeckEntity` o se
  introduce un segundo escritor de mazos.
- **Detalle:** `docs/DECK_VALIDATION_MODEL.md` §7.2; relacionada con D-013, D-015 y D-021.

### D-023 - Importador como CLI Java con perfil `import`

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** La importación es un `ApplicationRunner` con `@Profile("import")` que lee
  un JSONL, escribe y termina con código de salida. Se ejecuta con
  `--spring.profiles.active=import --import.file=…`; no hay endpoint HTTP, no corre en el
  arranque normal y no se usa Spring Batch.
- **Contexto:** El script Python ya se desincronizó varias veces del esquema
  (`unlimited_copies`, `card_set`, el `set_id` UUID de Scryfall) y no comparte tests ni
  configuración con la aplicación.
- **Por qué:** Un fichero de ~1 GB no es una petición web; la CLI da código de salida,
  logs y permite montar el fichero. Un único lenguaje evita la deriva. Spring Batch no
  aporta nada a un job de una pasada.
- **Alternativas descartadas:** endpoint administrativo (timeouts, seguridad, memoria);
  importar al arrancar (alarga el boot y falla a medias); Python con tests (sigue siendo
  un segundo stack); Spring Batch (dependencia y ceremonia para dos pasadas).
- **Consecuencias:** `import_cards.py` se retira tras validar la CLI. El JAR sirve para
  ambos modos.
- **Revisar si:** la importación pasa a ser un job programado con reintentos y alertas.
- **Detalle:** `plan histórico del importador` §3, §8; relacionada con D-008 y D-018.

### D-024 - Escritura con JDBC y SQL explícito, sin Hibernate

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** El importador escribe con `JdbcTemplate`: `INSERT … ON CONFLICT …
  RETURNING id` y tablas hijas reemplazadas por carta.
- **Contexto:** Son cientos de miles de filas y siete tablas hijas; la ruta de escritura
  de la API ya demostró que las colecciones gestionadas de Hibernate esconden trampas
  (D-022).
- **Por qué:** El SQL es el mismo que ya valida Flyway y el script; no hay identity map,
  ni `flush`, ni `orphanRemoval`, ni lazy loading. El rendimiento es predecible y el
  `RETURNING id` evita una consulta por carta.
- **Alternativas descartadas:** repositorios JPA con `saveAll` y `batch_size` (dirty
  checking y merges innecesarios); `COPY` a tabla temporal + `MERGE` (más rápido pero
  duplica el modelo y complica las caras).
- **Consecuencias:** El importador tiene su propio DAO; los repositorios JPA no se
  tocan. Las reglas de dominio siguen en `application`.
- **Revisar si:** la duración real supera lo aceptable o se migra a `COPY`.
- **Detalle:** `plan histórico del importador` §7; relacionada con D-022.

### D-025 - Streaming línea a línea y lotes con reintento fila a fila

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** Se lee el fichero línea a línea con un `BufferedReader` UTF-8 (tolerando
  BOM) y se escriben lotes de 500 cartas. Si un lote falla, se reintentan sus filas una a
  una para aislar la mala. `--import.limit` permite cargas parciales de desarrollo.
- **Contexto:** El bulk ronda 1 GB; cargarlo entero necesita varios GB de RAM. Un fallo
  de constraint en un lote de JDBC lo invalida completo.
- **Por qué:** Memoria constante y un dato corrupto cuesta una fila, no la importación.
  El límite permite probar con el fixture o con las primeras líneas del bulk real.
- **Alternativas descartadas:** `readAllBytes`/`json.load` (RAM); savepoint por carta
  (más viajes a la BD en el camino feliz).
- **Consecuencias:** `--import.batch-size` es configurable; el resumen separa fallidas.
  Una carga con `--import.limit` no marca obsoletas.
- **Revisar si:** aparecen lotes fallidos con frecuencia (entonces conviene validar antes
  de escribir).
- **Detalle:** `plan histórico del importador` §4, §7, §8.

### D-026 - `is_obsolete` para lo que desaparece; nunca borrar cartas

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** `V5` añade `cards.is_obsolete BOOLEAN NOT NULL DEFAULT FALSE` y una tabla
  `import_seen (run_id, scryfall_id)` `UNLOGGED`. Cada ejecución registra los
  `scryfall_id` vistos con su `run_id` y, al final, marca obsoletas las no vistas y
  desmarca las que vuelven.
- **Contexto:** `card_deck.card_id` es `ON DELETE CASCADE`: cualquier limpieza de cartas
  vacía mazos. El script actual no marca nada, así que lo retirado se queda para siempre
  como si fuera válido.
- **Por qué:** La obsolescencia es un dato, no una desaparición; se puede filtrar en
  búsquedas y el histórico de mazos no se rompe. La tabla evita mantener cientos de miles
  de UUID en memoria y funciona entre lotes; `run_id` aísla ejecuciones y `UNLOGGED`
  evita el coste de WAL en un dato que se puede perder (si el proceso muere, la
  importación se repite).
- **Alternativas descartadas:** `DELETE` de no vistos (cascada sobre mazos); lista en
  memoria (crece con el fichero); tabla `TEMP` (desaparece entre conexiones del pool);
  columna `last_seen_import` (mismo coste pero más ambigua de consultar).
- **Consecuencias:** Las consultas de búsqueda deberán decidir si filtran obsoletas
  (hoy no filtran). Una carga parcial (`--import.limit`) nunca marca obsoletas: no ha
  visto el catálogo entero.
- **Revisar si:** se añade búsqueda semántica o el catálogo necesita ocultar retiradas.
- **Detalle:** `plan histórico del importador` §5, §7.

### D-027 - Hijos y legalidades se reemplazan por carta

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** Para cada carta reimportada se borran y reinsertan sus filas de
  `card_colors`, `card_color_identity`, `card_types`, `card_supertypes`, `card_subtypes`,
  `card_keywords`, `card_legality` y `card_faces`, dentro de la misma transacción.
- **Contexto:** El script usa `ON CONFLICT DO NOTHING`, así que una keyword o legalidad
  que Scryfall retira se queda para siempre y las tablas derivan.
- **Por qué:** El estado hijo debe ser exactamente el del bulk. Las tablas hijas no
  tienen referencias externas y son pequeñas por carta, así que el coste es bajo.
- **Alternativas descartadas:** `DO NOTHING` (deriva); `DELETE` global + recarga (rompe
  la atomicidad por carta y multiplica el trabajo).
- **Consecuencias:** Reimportar corrige datos antiguos, no solo añade.
- **Revisar si:** el reemplazo por carta domina el tiempo de importación.
- **Detalle:** `plan histórico del importador` §7.

### D-028 - Caras reales en `card_faces`; sin limpieza automática de sintéticas

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** Las caras se escriben en `card_faces` (`card_id`, `face_index`) con
  columnas normalizadas y `face_data` con el objeto crudo. El importador deja de crear
  filas de `cards` con `scryfall_id NULL`.
- **Contexto:** Las filas sintéticas existen para que el validador y el buscador
  funcionaran antes de tener `card_faces`; su identidad depende de una tupla
  `(card_name, set_id, collector_number)` y desaparece al rediseñar (D-018).
- **Por qué:** `card_faces` ya está en `V1` con entidad y claves; es el modelo correcto y
  no duplica cartas jugables.
- **Alternativas descartadas:** mantener ambas (dos fuentes de verdad); borrar sintéticas
  en la migración (`ON DELETE CASCADE` sobre `card_deck`).
- **Consecuencias:** La BD local se recrea antes de la primera pasada completa; el
  importador avisa si encuentra sintéticas. La limpieza automática queda fuera de alcance.
- **Revisar si:** hay una BD con mazos reales que no se pueda recrear.
- **Detalle:** `plan histórico del importador` §5.2.

### D-029 - Precios: último valor en `cards`, sin histórico

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** Se escriben `usd`, `usd_foil`, `usd_etched`, `eur`, `eur_foil`,
  `eur_etched` y `tix` en `cards`, con `price_observed_at = now()` cuando llega algún
  precio.
- **Contexto:** Las columnas existen desde `V1` y hoy están `NULL`; el script no las
  importa.
- **Por qué:** Es el dato que necesita el constructor de mazos para estimar coste; un
  histórico multiplica filas y no hay caso de uso todavía.
- **Alternativas descartadas:** tabla `card_price_history` (volumen sin consumidor).
- **Consecuencias:** Cada importación sobrescribe el precio anterior; el histórico se
  añade cuando exista una pantalla que lo use.
- **Revisar si:** se quieren gráficas de precio o alertas.
- **Detalle:** `plan histórico del importador` §6.

### D-030 - Rulings por `oracle_id`, desde un bulk aparte

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** `card_rulings` se llena desde el bulk de rulings con
  `--import.rulings`. Se conserva la PK `(oracle_id, published_at, comment, source)` y
  `source` guarda el valor de Scryfall en minúsculas (`wotc`/`scryfall`).
- **Contexto:** La tabla existe desde `V1` y está vacía; las rulings son por carta, no por
  impresión, y se comparten entre reprints.
- **Por qué:** La PK actual deduplica sin clave artificial y ya está indexada por
  `oracle_id`. Las rulings no son necesarias para validar, así que el fichero es opcional.
- **Alternativas descartadas:** clave sustituta (`BIGSERIAL`): no aporta nada mientras los
  comentarios sean cortos; cargar rulings desde el bulk de cartas (no viene ahí).
- **Consecuencias:** Si un comentario superase el límite de índice de Postgres, se migra
  a clave sustituta. No hay endpoint que las exponga todavía.
- **Revisar si:** se añade una pantalla de rulings o el `comment` crece.
- **Detalle:** `plan histórico del importador` §4, §6.

### D-031 - Operación: advisory lock, códigos de salida y resumen

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** La CLI toma un advisory lock de Postgres, imprime un resumen
  (insertadas, actualizadas, obsoletas, fallidas, hijos, duración) y sale con
  `0` correcto, `1` con filas fallidas y `2` configuración/IO/bloqueo.
- **Contexto:** Dos importaciones simultáneas falsearían el anti-join de obsoletas y
  duplicarían trabajo; un `exit 0` con filas perdidas oculta el problema a CI y a un cron.
- **Por qué:** El código de salida es la única señal fiable para automatizar; el resumen
  permite auditar sin abrir la BD.
- **Alternativas descartadas:** `System.exit(0)` siempre (fallos silenciosos); lock por
  tabla (bloquea escrituras de la API).
- **Consecuencias:** El job programado de la fase 3 de `DATA_IMPORT.md` podrá alertar con
  el código de salida. El importador no se ejecuta en el pipeline de despliegue.
  `--import.limit` existe solo para desarrollo y el resumen lo marca como carga parcial.
- **Revisar si:** se programa semanalmente o se quiere `--import.dry-run`.
- **Detalle:** `plan histórico del importador` §4, §8; relacionada con D-023.

### D-032 - Barrido seguro: guarda `seen = 0`, `updated_at` y limpieza por `run_id`

- **Fecha:** 2026-11-17
- **Estado:** Aceptada
- **Decisión:** (1) Si una importación completa no vio ninguna carta (`seen = 0`), no se
  ejecuta el barrido de obsoletas: se avisa y se sale con `2`. (2) El barrido actualiza
  `cards.updated_at`. (3) Al empezar se borran las filas de `import_seen` de otros
  `run_id`; al terminar se borran las del propio, también si hubo filas fallidas.
- **Contexto:** Un fichero vacío o mal descargado haría que el anti-join marcara todo el
  catálogo como obsoleto. `import_seen` es una tabla real y compartida por el pool: si un
  proceso muere, sus filas quedan ahí y no deben acumularse ni mezclarse con la siguiente
  pasada.
- **Por qué:** La guarda convierte un error de datos en un fallo visible (`2`) en vez de una
  retirada masiva; `updated_at` mantiene la coherencia con el resto de escrituras; la
  limpieza evita crecimiento y contaminación entre ejecuciones.
- **Alternativas descartadas:** Barrer con `seen = 0` (peligroso); no tocar `updated_at`
  (mezcla fecha de contenido y de estado); limpiar solo al final (los restos de un proceso
  muerto se quedan para siempre); no limpiar (tabla que crece sin control).
- **Consecuencias:** El runner de 6.5 debe comprobar `countSeen(runId) == 0` antes del
  barrido (el DAO también lo rechaza) y usar un `try/finally` para `clearSeen`. `--import.limit`
  sigue sin barrer aunque `seen > 0`.
- **Revisar si:** se añade un modo `--import.resume` o se quiere conservar el `run_id` para
  auditoría.
- **Detalle:** `plan histórico del importador` §4; relacionada con D-026 y D-031.

### D-033 - Espejo de rulings con staging; pasos destructivos solo sin fallos

- **Fecha:** 2026-11-18
- **Estado:** Aceptada
- **Decisión:** `V6__ruling_import_staging.sql` añade `import_ruling`
  (`run_id, oracle_id, published_at, comment, source`; `UNLOGGED`, PK con la tupla
  completa). Cada pasada hace staging de todas las rulings del fichero y, solo si no hubo
  filas fallidas y el staging no está vacío, espeja `card_rulings`: borra lo que no está en
  staging e inserta lo nuevo con `ON CONFLICT DO NOTHING`. El barrido de obsoletas se omite
  si fallaron filas de carta; el espejo, si fallaron rulings. En carga parcial
  (`--import.limit`) no se ejecuta ninguno de los dos. Un fichero vacío o truncado no vacía
  la tabla real: se aborta con `2`.
- **Contexto:** Scryfall no publica un id de ruling. La identidad natural es
  `(oracle_id, published_at, comment, source)`, pero 14.580 ternas
  `(oracle_id, source, published_at)` del bulk real agrupan más de una ruling (hasta 32), así
  que ninguna clave parcial identifica una fila concreta. El upsert con
  `ON CONFLICT DO NOTHING` que había en el plan deja para siempre los comentarios corregidos
  o retirados.
- **Por qué:** El espejo hace que `card_rulings` sea exactamente el bulk actual: entran las
  nuevas, desaparecen las corregidas y las retiradas, y una carta que se queda sin rulings
  se limpia. No necesita id ni comparar contenido, y es idempotente: repetir la misma
  pasada no inserta ni borra nada. Omitir lo destructivo cuando hay fallos evita interpretar
  «no se pudo leer» como «ya no existe».
- **Alternativas descartadas:** hash del comentario como clave (cambia con cada corrección y
  no distingue fuentes); `DELETE` global + recarga (ventana sin datos y transacción enorme);
  `ON CONFLICT DO NOTHING` sin espejo (deriva).
- **Consecuencias:** Con fichero de rulings, `card_rulings` se reescribe entera cada pasada
  (anti-join + insert-select sobre ~79 k filas). El staging se limpia siempre en `finally` y
  al empezar se borran `run_id` ajenos, igual que `import_seen`. Sin fichero de rulings no se
  toca la tabla. El resumen expone `staged`, `inserted`, `deleted`, `failed` y los flags
  `sweepSkipped`/`rulingMirrorSkipped`.
- **Revisar si:** Scryfall añade un id estable, la tabla crece hasta hacer caro el espejo o
  se quiere conservar histórico de rulings.
- **Detalle:** `plan histórico del importador` §4, §5, §7; relacionada con D-030 y D-032.

### D-034 - Las obsoletas se ocultan por defecto; `include_obsolete` las muestra

- **Fecha:** 2026-11-18
- **Estado:** Aceptada
- **Decisión:** `GET /cards` y `GET /cards/search` excluyen las cartas con
  `cards.is_obsolete = true` salvo que el cliente envíe `include_obsolete=true`.
  `GET /cards/random` las excluye siempre. `include_obsolete` solo se acepta en esos dos
  endpoints; en el resto no existe parámetro.
- **Contexto:** D-026 decidió marcar lo retirado en vez de borrarlo, pero la API seguía
  devolviéndolo mezclado con lo vigente. Componer un mazo desde `/cards/search` ofrecía
  impresiones que el bulk actual ya no contiene.
- **Por qué:** El caso normal es construir con cartas vigentes; ver obsoletas debe ser una
  petición explícita. Un booleano mantiene el dato accesible sin una segunda API ni un
  endpoint de administración.
- **Alternativas descartadas:** Excluirlas sin escape (pierde trazabilidad de mazos
  antiguos); devolverlas siempre y filtrar en el cliente (traslada la regla y multiplica
  páginas inútiles); un `status` de carta con más valores (sobredimensiona el modelo).
- **Consecuencias:** El repositorio añade un `EXISTS` de legalidad y un predicado
  `is_obsolete = false` a la búsqueda dinámica; el listado simple usa
  `findByIsObsoleteFalse`. Actualizar una carta por la API conserva `is_obsolete` e
  `imported_at`, que son propiedad del importador. La cobertura incluye el caso oculto, el
  incluido y el aleatorio.
- **Revisar si:** se quiere un endpoint de auditoría de retiradas o incluir obsoletas por
  defecto en mazos ya existentes.
- **Detalle:** Relacionada con D-026 y D-018.

### D-035 - Los parámetros se enlazan por el nombre del contrato

- **Fecha:** 2026-11-18
- **Estado:** Aceptada
- **Decisión:** Cada override de controlador anota sus parámetros con
  `@RequestParam(name = "<nombre del spec>")`. El generador sigue produciendo
  `@RequestParam` sin nombre; no se toca el generado. Los defaults del spec se aplican en
  el controlador: 20 elementos y página 0 en `/cards` y `/sets`, igual que
  `PaginationConfig`.
- **Contexto:** El generador nombra los argumentos con el identificador Java
  (`cmcMin`, `formatId`), no con el del spec (`cmc_min`, `format_id`). Spring enlazaba por
  el nombre del parámetro, así que filtros snake_case se ignoraban en silencio: `cmc_min=7`
  devolvía 109.969 cartas en vez de 4.926, y `format_id` no filtraba. Los defaults 10 vs 20
  también hacían que el runtime no cumpliera el contrato.
- **Por qué:** El spec es la fuente de verdad y el silencio es el peor fallo posible en un
  buscador: responde `200` con datos incorrectos. Anotar el nombre convierte el contrato en
  algo verificable sin renombrar el spec ni mantener un fork del generador.
- **Alternativas descartadas:** Renombrar parámetros del spec a camelCase (rompe el
  contrato y la convención REST existente); configurar el generador para anotar nombres
  (la versión 6.3.1 no lo soporta); validar a mano cada filtro (repite el trabajo y se
  olvida).
- **Consecuencias:** `CardController` y `SetController` tienen firmas explícitas; los tests
  fijan el binding y los defaults. Cambiar el spec obliga a actualizar el `name` del
  override, y el compilador no lo detecta: la prueba de integración con parámetros reales es
  la red de seguridad.
- **Revisar si:** se adopta otra versión del generador que respete `x-field-extra-annotation`
  o anote los nombres, o si el contrato unifica la paginación.
- **Detalle:** Afecta a `docs/ARCHITECTURE_DECISIONS.md` en cuanto a generación de contrato;
  relacionada con D-016.

### D-036 - Usuario sin contraseña es `400`; el hash nunca se serializa

- **Fecha:** 2026-11-18
- **Estado:** Aceptada (el hashing pendiente lo reemplaza D-038)
- **Decisión:** Crear un usuario sin `hashed_password` (o en blanco) devuelve
  `400 INVALID_USER_DATA`. Actualizar un usuario sin contraseña conserva la almacenada, y
  también conserva rol, estado, último login y fecha de alta. `hashed_password` entra en las
  peticiones pero nunca sale en las respuestas.
- **Contexto:** `POST /users` aceptaba un usuario sin contraseña y lo guardaba con
  `NULL`; el `PUT` sobrescribía el hash con `NULL` y reseteaba campos de sistema. El
  generador ignora `writeOnly: true`, así que el hash se serializaba en cada respuesta.
- **Por qué:** Un usuario sin credencial es un registro inútil que falla más tarde y en otro
  sitio. La contraseña omitida en un `PUT` significa "no la cambies", no "bórrala". Un hash
  expuesto es una fuga silenciosa en logs y clientes.
- **Alternativas descartadas:** `400` también al actualizar sin contraseña (impide cambiar
  el correo sin reenviar el secreto); `@JsonIgnore` en el DTO generado (se pierde en la
  siguiente generación); `x-field-extra-annotation` en el spec (la versión 6.3.1 lo ignora).
- **Consecuencias:** El mixin de Jackson (`JacksonConfig`) oculta el campo en lectura y lo
  mantiene en escritura; `UserMapper` deja de mapear el hash al DTO. El valor sigue
  guardándose tal cual: **el hashing real está pendiente** y hoy el campo acepta texto plano.
  Cualquier autenticación futura debe hashear antes de persistir y migrar los valores
  existentes.
- **Revisar si:** se implementa registro/login real, con hashing y validación de fuerza.
- **Detalle:** Relacionada con D-013 (diagnóstico explícito) por el uso de códigos de error
  estables.

### D-037 - `ddl-auto=validate` contra Flyway como test de deriva

- **Fecha:** 2026-11-18
- **Estado:** Aceptada
- **Decisión:** `SchemaValidationIntegrationTest` levanta un PostgreSQL vacío, aplica las
  migraciones con Flyway y arranca el contexto con `ddl-auto=validate`. La aplicación real
  puede arrancar igual contra una base migrada. El perfil `testcontainers` sigue con
  `create-drop` para el resto de tests.
- **Contexto:** Las entidades se fueron alineando a mano con el esquema y el aviso de
  `AGENTS.md` decía que no se arrancara contra una base recién migrada. Esa deuda ya está
  pagada, pero nada impedía reintroducirla: el perfil de test crea el esquema desde las
  entidades y nunca compara con las migraciones.
- **Por qué:** `validate` convierte una clase de bug de runtime en un fallo de CI: una
  columna renombrada, un `nullable` que no cuadra o un tipo distinto rompen el arranque del
  test, no el primer `SELECT` en producción.
- **Alternativas descartadas:** Confiar en revisión manual (no escala); `ddl-auto=update`
  (oculta la deriva y escribe esquema desde el código); comparar metadatos con SQL propio
  (mantenimiento alto para lo que ya hace Hibernate).
- **Consecuencias:** Cualquier cambio de entidad exige su migración en el mismo commit. El
  test tarda unos segundos y necesita Docker, así que entra en el grupo
  `*IntegrationTest`. El perfil `testcontainers` no cambia para no ralentizar 99 tests.
- **Revisar si:** el tiempo del test crece o se adopta Testcontainers 2.x con reutilización
  más agresiva.
- **Detalle:** Relacionada con D-011 (verificación en CI) y con
  `FlywayMigrationSmokeIntegrationTest`, que sigue comprobando el contenido del esquema.

### D-038 - Contraseñas con BCrypt; 72 bytes máximo

- **Fecha:** 2026-11-18
- **Estado:** Aceptada
- **Decisión:** `hashed_password` se hashea con BCrypt (`PasswordEncoder` de Spring) al crear
  el usuario y al actualizarlo con contraseña. Omitirla en el `PUT` conserva la almacenada.
  El valor de entrada es siempre texto plano; el hash nunca sale por la API. Se rechazan con
  `400 INVALID_USER_DATA` las contraseñas de más de 72 bytes UTF-8.
- **Contexto:** D-036 dejó el campo con el nombre correcto pero guardando el valor tal cual.
  No hay login todavía, así que no había ningún punto donde el fallo se notara; precisamente
  por eso habría pasado inadvertido hasta la primera autenticación.
- **Por qué:** BCrypt es el estándar razonable para contraseñas, trae sal por hash y un coste
  ajustable, y `spring-security-crypto` evita arrastrar el starter de seguridad entero. El
  límite de 72 bytes es del algoritmo: truncar en silencio haría que dos contraseñas largas
  distintas fueran equivalentes, así que se rechaza explícitamente.
- **Alternativas descartadas:** Argon2 (mejor en abstracto, pero exige BouncyCastle y no
  aporta nada frente a BCrypt en este dominio); SHA-256 + BCrypt para eliminar el límite
  (más piezas y una precondición que nadie recuerda); hashing en el cliente (el servidor no
  puede verificar ni migrar).
- **Consecuencias:** Dos usuarios locales de prueba siguen con texto plano hasta que se
  actualicen por la API; no hay login que los use. `PasswordHasher` concentra el algoritmo y
  los tests comprueban sal, longitud máxima y límite por bytes, no por caracteres. Si se
  añade login, la verificación ya existe (`matches`) y no hay que tocar el flujo de guardado.
- **Revisar si:** se define una política de contraseñas (longitud mínima real, bloqueo tras
  intentos) o se migran usuarios existentes de otros orígenes.
- **Detalle:** Reemplaza el "hashing pendiente" de D-036; relacionada con D-035.

### D-039 - El contrato no escribe cartas ni sets; solo lectura

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `POST /cards`, `PUT/DELETE /cards/{id}`, `POST/PUT/DELETE /sets` y el recurso
  global `/card_tag` desaparecen del contrato. Las cartas y los sets solo se leen; su
  escritura es responsabilidad del importador (D-023–D-033). Los tags de una carta se
  gestionan en `/cards/{id}/tags`, no en una colección global.
- **Contexto:** La auditoría del contrato encontró rutas destructivas que ningún cliente
  necesitaba: `DELETE /cards/{id}` borraba por cascada filas de `card_deck`, y la escritura
  manual de cartas duplicaba la responsabilidad del importador con un modelo incompleto.
  `/card_tag` exponía la tabla de unión como recurso independiente, con `card_id` en el
  cuerpo en lugar de la ruta.
- **Por qué:** Una ruta que escribe datos maestros sin pasar por el importador garantiza
  divergencias (precios, legalidades, caras y rulings quedarían desactualizados). Quitar la
  ruta elimina el fallo en vez de documentarlo. El tag de una carta pertenece a la carta:
  la ruta anidada hace imposible crear una relación huérfana o para otra carta.
- **Alternativas descartadas:** Dejar las rutas y marcarlas como internas (siguen siendo
  alcanzables y destructivas); prohibirlas con un 403 en runtime (código muerto y contrato
  mentiroso); mantener `/card_tag` con `card_id` en el cuerpo (permite inconsistencias entre
  ruta y cuerpo).
- **Consecuencias:** `CardController` y `SetController` quedan como controladores de
  lectura; los servicios de escritura siguen existiendo para el importador y los tests,
  pero dejan de ser alcanzables por HTTP. Cualquier cliente que usara esas rutas rompe,
  que es lo deseado en una fase sin despliegue.
- **Revisar si:** aparece una necesidad real de edición manual de cartas; entonces se
  reabre con un recurso explícito y auditoría, no reutilizando el CRUD genérico.
- **Detalle:** Relacionada con D-018 (identidad por `scryfall_id`) y D-026 (nunca borrar
  cartas).

### D-040 - `ContractConformanceTest` impide operaciones sin implementar

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** Un test escanea las interfaces `*Api` generadas y los `@RestController`,
  y falla si alguna operación del contrato no tiene un override explícito. También falla si
  una interfaz generada no tiene ningún controlador.
- **Contexto:** El generador declara cada operación como `default` devolviendo 501. Un
  controlador que olvida implementar una ruta compila, arranca y responde 501 en producción;
  el compilador no lo detecta porque el método ya existe.
- **Por qué:** Es la única forma de convertir un fallo silencioso en un fallo de CI. El test
  comprueba el código generado contra el código real, así que añadir una ruta al YAML
  obliga a implementarla o a ver el rojo.
- **Alternativas descartadas:** Revisión manual del YAML (ya falló: las 501 pasaron
  inadvertidas); desactivar los `default` en el generador (no es configurable y rompe la
  compilación de los tests que instancian controladores parciales).
- **Consecuencias:** El test se apoya en la estructura de directorios de `target/`; si el
  empaquetado cambia a JAR, hay que ajustarlo. Cubre operaciones y controladores, no
  parámetros: los nombres de parámetros siguen verificándose con `@RequestParam(name=...)`
  (D-035).
- **Revisar si:** se adopta otro generador o se empaqueta la aplicación de forma que las
  clases no estén en un directorio del sistema de ficheros.
- **Detalle:** Relacionada con D-035 y con la fase 9 (D-039).

### D-041 - `Format` expone sus reglas reales; `deck_size` es derivado

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `Format` publica `min_deck_size`, `max_deck_size`, `max_sideboard_size`,
  `max_copies`, `singleton`, `requires_commander`, `tracks_legality` y `description`.
  `deck_size` se mantiene como campo `readOnly` derivado (`max_deck_size` si existe;
  `min_deck_size` en caso contrario) para no romper clientes existentes. Al crear, los
  campos omitidos toman los defaults del formato (60 cartas, 4 copias, no singleton, sin
  comandante, con legalidad). Al actualizar, un campo omitido conserva el valor guardado.
- **Contexto:** El contrato solo exponía `format_name` y `deck_size`, mientras la tabla ya
  tenía las reglas. El `PUT` reconstruía la entidad desde el DTO, así que editar la
  descripción de Commander lo dejaba con `max_copies=4`, `singleton=false` y
  `requires_commander=false`: una edición de texto cambiaba las reglas del formato.
- **Por qué:** Las reglas son datos del formato, no constantes de Java; si el contrato no
  las expone, el cliente no puede mostrarlas y el `PUT` las pisa. El merge no nulo evita que
  un payload parcial borre configuración, igual que en los mazos (D-022).
- **Alternativas descartadas:** Mantener solo `deck_size` y derivar las reglas en Java
  (imposible para formatos nuevos); exigir el objeto completo en cada `PUT` (frágil y ya
  causó el bug); guardar las reglas como JSON opaco (peor validación y consultas).
- **Consecuencias:** `FormatDTO` cambia y los tests que solo usaban `deck_size` se ajustan.
  `deck_size` queda documentado como resumen derivado, no como fuente de verdad.
- **Revisar si:** se añaden formatos con reglas que no encajen en columnas (p. ej. límites
  por carta concreta); entonces se evalúa una tabla de reglas.
- **Detalle:** Relacionada con D-002 (las reglas viven en Java) y D-022 (merge parcial).

### D-042 - `GET /decks` filtra por dueño, formato y estado

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `GET /decks` acepta `user_id`, `format` y `status` opcionales, y usa 20
  elementos por página por defecto (antes 10). Sin filtros se comporta como antes. La lista
  sigue sin calcular el diagnóstico (D-014).
- **Contexto:** El listado devolvía todos los mazos, incluidos los privados de otros
  usuarios, y no permitía pedir "los míos" ni "los publicados". La paginación por defecto
  era la única del API con 10 en lugar de 20.
- **Por qué:** Los filtros son la consulta mínima que un cliente necesita para no descargar
  la tabla entera y para no exponer mazos ajenos por accidente. Mantener el mismo default en
  todos los listados evita sorpresas.
- **Alternativas descartadas:** Devolver solo mazos públicos sin filtro (rompe el caso de
  uso del dueño); exigir `user_id` siempre (rompe clientes actuales); filtrar en memoria
  (no escala y desperdicia la consulta).
- **Consecuencias:** Un `status` desconocido devuelve `400`; el filtro se traduce a
  `draft`/`published`. No hay autenticación, así que `user_id` es un filtro, no un control
  de acceso: quien quiera ver mazos privados puede pedirlos. Cerrar eso requiere auth y es
  una decisión aparte.
- **Revisar si:** se añade autenticación; entonces `user_id` debe dejar de ser un parámetro
  libre y derivarse del token.
- **Detalle:** Relacionada con D-014 (la lista no calcula diagnóstico) y D-001 (estados).

### D-043 - Tags de carta con payload propio y borrado idempotente

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `POST /cards/{id}/tags` recibe `CardTagRequest` (`tag_id` obligatorio,
  `weight` y `confidence` opcionales) y aplica defaults (`weight=1.0`, `confidence=1.0`,
  `source=manual`). `PUT /cards/{id}/tags/{tag_id}` recibe `CardTagUpdate` (sin ids) y
  conserva los campos omitidos. Un duplicado devuelve `409 CARD_TAG_EXISTS`; una carta o tag
  inexistente, `404`; valores fuera de rango, `400`. `DELETE` es idempotente y responde
  `204` aunque la fila ya no exista.
- **Contexto:** El `POST` aceptaba el recurso completo, así que el cliente podía enviar
  `card_id` y `source` contradictorios con la ruta. El `PUT` no distinguía "campo omitido"
  de "campo nulo" y podía machacar la confianza.
- **Por qué:** Separar request y recurso elimina campos que el servidor decide. La
  idempotencia del `DELETE` evita un 404 inútil en reintentos y encaja con que la clave es
  compuesta: o la relación existe o no existe.
- **Alternativas descartadas:** Upsert silencioso en el `POST` (oculta duplicados y hace
  imposible detectar un cliente roto); `PUT` con el recurso completo (vuelve a permitir
  cambiar identificadores); `404` en `DELETE` (obliga al cliente a distinguir fallo de
  reintento).
- **Consecuencias:** `CardTagService` valida carta, tag, rangos y duplicado antes de
  escribir; los errores tienen códigos estables (`CARD_TAG_NOT_FOUND`, `CARD_TAG_EXISTS`,
  `INVALID_CARD_TAG`). La tabla `card_tag` mantiene sus `CHECK` como última defensa.
- **Revisar si:** se añaden tags automáticos con `source` distinto de `manual`; entonces la
  creación manual no debe pisar el `source` del modelo.
- **Detalle:** Relacionada con D-019 (tags semánticos) y D-039 (ruta anidada).

### D-044 - `card_text` sin límite artificial en el contrato

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `Card.card_text` deja de tener `maxLength` en `openapi.yml`. La columna ya
  es `TEXT`.
- **Contexto:** El contrato limitaba el texto a 500 caracteres. Al medir el bulk real,
  `oracle_text` alcanza 1.509 caracteres (118.404 líneas), `flavor_text` 457 y `card_name`
  141. El límite no afectaba a la lectura (Jackson no valida al serializar), pero habría
  rechazado cualquier escritura de una carta real y mentía sobre la capacidad del modelo.
- **Por qué:** Un `maxLength` debe reflejar una restricción real. Si la base no la impone y
  los datos la superan, el límite solo genera falsos positivos y presión para truncar.
- **Alternativas descartadas:** Subirlo a 2.000 (sigue siendo un número inventado y volverá
  a quedarse corto); truncar en el importador (pierde texto de reglas).
- **Consecuencias:** El DTO deja de generar `@Size` sobre `card_text`; la validación de
  tamaño queda en la base (`TEXT`) y en el importador. Los demás campos mantienen sus
  límites porque los datos reales caben.
- **Revisar si:** se mide otro campo del bulk y supera su `maxLength`.
- **Detalle:** Relacionada con D-018 (carga real) y D-039 (sin escritura manual de cartas).

### D-045 - Diagnóstico calculado nullable en el contrato

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `validation_status` e `issues` se declaran `nullable: true` en el contrato y
  se generan como tipos anulables. `validation_status` e `issues` son `null` en la lista de
  mazos; el detalle los rellena. `issue_count` es una referencia opcional (`$ref` no admite
  `nullable` en OpenAPI 3.0) que ya se serializa como `null` en la lista. `CardDeck.id` se
  marca `readOnly` y `deck_id` sale de `required`, porque el servidor los fija desde la ruta.
- **Contexto:** El contrato declaraba estos campos como no nulos aunque `GET /decks` no
  calcula el diagnóstico (D-014) y devuelve `null`. Además `POST /decks` exigía `deck_id`
  en cada fila de `deck_contents` aunque el mazo aún no existía y el id lo asigna el
  servidor, y `CardDeck` no tenía `id` pese a que `DeckIssue.deck_content_id` lo usa.
- **Por qué:** Un contrato que miente sobre nulabilidad rompe clientes generados y obliga a
  inventar valores. Marcar lo derivado como `readOnly` documenta quién manda y evita que un
  cliente intente fijarlo.
- **Alternativas descartadas:** Rellenar el diagnóstico en la lista (contradice D-014 y
  cuesta una consulta por mazo); dejar `deck_id` obligatorio y rechazar el alta (obliga a
  crear el mazo vacío y luego añadir cartas en dos pasos).
- **Consecuencias:** Los DTOs generados usan envoltorios; los mappers ya toleran `null`.
  `DeckIssue.deck_content_id` puede referenciar filas reales porque `CardDeck.id` se
  serializa.
- **Revisar si:** se decide calcular el diagnóstico en la lista (ver D-014).
- **Detalle:** Reafirma D-014 y D-013; relacionada con D-022 (semántica del `PUT`).

### D-046 - Access JWT corto y refresh opaco rotatorio

- **Fecha:** 2026-11-19
- **Estado:** Aceptada (ampliada por D-056)
- **Decisión:** Emitir access JWT HS256 con vida de 15 minutos y refresh token opaco aleatorio
  con vida de 7 días. Guardar solo SHA-256 del refresh en `refresh_tokens`; cada refresh lo
  revoca y entrega uno nuevo. Reutilizar uno revocado revoca todas las sesiones del usuario.
- **Contexto:** La API necesita identidad entre peticiones y una forma de cerrar sesiones sin
  mantener estado para cada access token. Persistir el JWT o el refresh en claro aumentaría
  el impacto de una filtración de base de datos.
- **Por qué:** Access corto limita la ventana de un JWT robado; el refresh opaco permite
  rotación, logout y detección de replay. El secreto JWT se exige por configuración y debe
  tener al menos 32 bytes.
- **Alternativas descartadas:** access token de larga vida (revocación tardía); refresh JWT
  autocontenido (no permite detectar reutilización sin persistirlo); guardar tokens en claro
  (credenciales reutilizables tras filtrar la BD).
- **Consecuencias:** `V7` añade almacenamiento de refresh; clientes deben reemplazar el
  refresh token tras cada uso y volver a iniciar sesión si se detecta replay.
- **Revisar si:** el despliegue requiere revocación inmediata de access tokens o varios
  servicios validadores con rotación de claves.

### D-047 - Registro público y alta administrativa separada

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** `POST /auth/register` permite registro sin sesión y siempre crea usuario
  activo con rol `USER`. `POST /users` queda reservado a administradores.
- **Contexto:** El autoservicio requiere alta pública, pero permitir enviar `role` en una
  ruta pública o de usuario permitiría escalar privilegios.
- **Por qué:** El rol lo determina el servidor; registro y administración tienen propósitos
  y permisos distintos.
- **Alternativas descartadas:** mantener solo `POST /users` público (exposición de rol);
  añadir un campo `role` al registro (escalada de privilegios); cerrar todo registro
  (impide el alta de usuarios normales).
- **Consecuencias:** `users.hashed_password` siempre se genera con BCrypt; contraseña de
  al menos 8 caracteres y máximo 72 bytes UTF-8. `DeckDTO.user_id` es de solo lectura y la
  API lo deriva de la sesión.
- **Revisar si:** se incorpora invitación, verificación de email o aprobación manual.

### D-048 - Visibilidad pública y propiedad de mazos

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** Mazos publicados y no privados son visibles sin sesión. Borradores y mazos
  privados solo los leen su dueño o un administrador. Solo dueño o administrador puede
  escribir; un mazo oculto ajeno responde `404`, uno público ajeno al escribir responde `403`.
- **Contexto:** Sin esta separación, añadir autenticación protegería perfiles pero expondría
  borradores o permitiría modificar mazos de otros usuarios.
- **Por qué:** `404` evita revelar la existencia de un recurso privado; `403` comunica que
  existe un recurso público pero la operación no está autorizada. Los filtros `user_id`,
  `format` y `status` no sustituyen las reglas de acceso.
- **Alternativas descartadas:** exigir sesión para toda lectura (quita el descubrimiento
  público); responder siempre `403` (filtra la existencia de borradores); confiar en
  `user_id` enviado por el cliente (suplantación de dueño).
- **Consecuencias:** `GET /decks` aplica visibilidad según actor; las escrituras derivan o
  conservan el dueño en servidor. `/cards`, `/sets`, `/formats` y `/tags` mantienen lecturas
  públicas; escrituras administrativas requieren rol `ADMIN`.
- **Revisar si:** aparecen mazos compartidos, colaboradores o permisos distintos de dueño.

### D-049 - Bootstrap de primer administrador opt-in

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** Provisionar el primer `ADMIN` solo cuando
  `app.security.bootstrap-admin.enabled=true`, existan username/email/password y aún no
  haya administrador. La opción está desactivada por defecto y nunca promueve ni modifica
  usuarios existentes.
- **Contexto:** En una base vacía, todas las operaciones administrativas estarían cerradas;
  hacer pública una ruta para crear el primer admin sería una escalada permanente.
- **Por qué:** La operación requiere configuración local controlada y no añade una ruta
  remota. La guarda por existencia evita sobreescritura accidental.
- **Alternativas descartadas:** promover al primer usuario registrado (carrera y elevación
  de privilegios); dejar credenciales por defecto (acceso predecible); añadir endpoint de
  bootstrap público (difícil de cerrar de forma segura).
- **Consecuencias:** Habilitar temporalmente `BOOTSTRAP_ADMIN_ENABLED` y suministrar
  `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_EMAIL` y `BOOTSTRAP_ADMIN_PASSWORD`; luego
  deshabilitarlo. Solo corre en aplicación web servlet.
- **Revisar si:** se añade aprovisionamiento de administradores mediante infraestructura
  segura o consola administrativa.

### D-050 - Rate limit de auth compartido por PostgreSQL

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** Aplicar ventanas fijas por peer IP a `POST /auth/login`,
  `/auth/register`, `/auth/refresh`, `/auth/logout`, `/auth/verify-email`,
  `/auth/verify-email/resend`, `/auth/password-reset/request` y `/auth/password-reset`.
  Persistir contadores atómicos en
  `auth_rate_limit_buckets`, compartida entre réplicas. La clave es HMAC-SHA256 del endpoint
  y `remoteAddr`; nunca guardar IP, username ni token en claro. Superar el límite devuelve
  `429` con `Retry-After`; si PostgreSQL no está disponible, auth falla cerrado con `503`.
- **Contexto:** Los endpoints públicos permitían intentos automatizados sin límite. Un mapa
  en memoria no comparte estado entre réplicas y un `X-Forwarded-For` no validado se puede
  falsificar.
- **Por qué:** PostgreSQL ya es infraestructura obligatoria y el `INSERT ... ON CONFLICT`
  serializa consumo entre instancias sin introducir Redis. HMAC reduce la exposición de las
  direcciones almacenadas. No se bloquea por username: un atacante no puede bloquear la
  cuenta de otra persona con intentos dirigidos.
- **Alternativas descartadas:** contador local (se evade al balancear entre instancias);
  confiar siempre en `X-Forwarded-For` (spoofing); bloquear por cuenta (lockout dirigido);
  fail-open cuando cae el store (desactiva protección justo durante una degradación).
- **Consecuencias:** Límites configurables bajo `app.security.rate-limit.*`; valores iniciales:
  login 20/5 min, registro 10/h, refresh y logout 60/5 min por peer; verify 20/h,
  resend/reset request 5/h y reset confirm 10/h. El peer es el socket
  remoto: un proxy debe aplicar su propio límite y no se deben confiar cabeceras reenviadas
  sin una lista explícita de proxies confiables. Las métricas solo etiquetan endpoint y el
  endpoint Actuator `metrics` requiere `ADMIN`. `V8` crea buckets; limpieza horaria conserva
  solo 24 horas.
- **Revisar si:** cambia el proxy/balanceador, el NAT compartido causa falsos positivos o el
  despliegue adopta un gateway de rate limit dedicado.

### D-051 - Verificación de email y recuperación con tokens de acción

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** El registro crea cuentas activas pero sin verificar; login y refresh se
  bloquean hasta verificar el email. El primer email de verificación dura 24 horas y el
  reset de contraseña una hora. Tokens aleatorios de 32 bytes son single-use; solo se
  almacena SHA-256. Reemitir un token consume el anterior. Reset requiere un token válido,
  cambia la contraseña con BCrypt, marca el email verificado y revoca todos los refresh
  existentes. Reenvío y solicitud de reset devuelven el mismo `202` para cuentas existentes
  e inexistentes.
- **Contexto:** El registro público sin prueba de control del email permite cuentas con
  direcciones ajenas y no existe recuperación segura de contraseña.
- **Por qué:** Un token aleatorio de alta entropía permite almacenamiento con hash y consumo
  único. No responder distinto ante email desconocido evita enumeración. Bloquear login
  obliga a verificar la dirección antes de emitir credenciales.
- **Alternativas descartadas:** guardar token en claro (una filtración de BD permitiría
  secuestrar cuentas); consumir el token con `GET` (escáneres de correo pueden abrir enlaces
  automáticamente); invalidar cuentas antiguas (bloquea usuarios previos); SDK de un
  proveedor concreto (acoplamiento antes de elegir proveedor).
- **Consecuencias:** Se usa SMTP genérico vía `JavaMailSender`; proveedor, credenciales,
  remitente y URL del frontend se configuran fuera del código. `V9` añade `email_verified_at`
  y `account_action_tokens`; cuentas existentes se marcan verificadas en la migración.
  Usuarios creados por administración/bootstrap quedan verificados; cambiar el email limpia
  la verificación e invalida tokens de acción anteriores.
  El token viaja solo en el correo, en el fragmento del enlace, y se entrega al API mediante
  `POST`; nunca aparece en respuesta ni logs. Fallo SMTP no revela si el correo existe; se
  cuenta en métrica sin datos personales y se puede reenviar.
- **Revisar si:** se elige proveedor, se implementa el frontend de los enlaces o se requieren
  límites de intentos por cuenta además del límite por peer IP.

### D-052 - Perfil prod estricto y Compose solo para desarrollo

- **Fecha:** 2026-11-19
- **Estado:** Aceptada
- **Decisión:** La imagen ejecuta el perfil `prod` por defecto, con JRE y usuario no root.
  El `docker-compose.yml` del repositorio fuerza el perfil `dev` y Mailpit, por lo que no
  es artefacto de producción. El perfil `prod` exige DB remota, secreto JWT, SMTP cifrado,
  URL pública HTTPS, CORS por allowlist, límites activos y Flyway sin auto-baseline.
- **Contexto:** El Compose local incluía Mailpit y parámetros de desarrollo; la imagen
  corría como root y `application-prod.properties` referenciaba un logback inexistente.
  Además, la configuración prometía Prometheus sin un registry en el classpath.
- **Por qué:** Fallar al arrancar por una configuración insegura es mejor que lanzar una
  API accesible con secreto, CORS, SMTP o base de datos de desarrollo. JRE/no-root reduce
  superficie de imagen. El runbook hace explícitos los bloqueos operativos que el código
  no puede resolver sin conocer el proveedor cloud y el dominio.
- **Alternativas descartadas:** reutilizar Compose local en producción (publica Mailpit y
  usa límites de desarrollo); defaults permisivos de producción (arranque “exitoso” pero
  no seguro); confiar globalmente en headers reenviados (rate limit falsificable detrás
  de proxy).
- **Consecuencias:** `ProductionConfigurationValidator` verifica perfil prod; CORS solo
  admite orígenes HTTPS exactos; health no devuelve detalles y Actuator queda admin-only.
  El gateway debe terminar TLS, limpiar `X-Forwarded-*` y aplicar rate limit por IP cuando
  la app solo ve el peer proxy. Backups/restore, SMTP real, DNS, ingress y CodeQL siguen
  siendo gates externos. Ver `docs/PRODUCTION_READINESS.md`.
- **Revisar si:** se selecciona plataforma de despliegue; entonces crear manifiestos,
  secretos, probes y políticas de red específicos para esa plataforma.

### D-053 - Ficha de carta en diálogo con URL y contrato ampliado

- **Fecha:** 2026-11-20
- **Estado:** Reemplazada por D-060 en la presentación (diálogo → página); el contrato
  sigue vigente en D-055.
- **Decisión:** La ficha de carta se abre como un diálogo grande sobre la pantalla actual,
  no como página separada por defecto. En escritorio ocupa hasta 960 px con imagen a la
  izquierda y contenido con scroll a la derecha; en móvil ocupa la pantalla completa. La
  apertura actualiza la URL para que atrás/Esc cierren y el enlace sea compartible. Una
  carga directa del enlace puede renderizar la misma ficha como página. El contenido
  incluye imagen, reglas, legalidades, miniaturas de impresiones y rulings. “Añadir a mazo”
  solo aparece si el usuario ya tiene al menos un mazo en borrador. El contenido fijo vive
  en una única vista de ficha; Rulings solo aparece como pestaña cuando la carta tiene
  rulings.
- **Contexto:** El catálogo y el editor necesitan consultar una carta sin perder filtros,
  scroll ni el mazo en construcción. La ficha es demasiado densa para un modal pequeño y
  demasiado contextual para una página completa en cada clic.
- **Por qué:** Un diálogo conserva el contexto y permite comparar cartas con abrir/cerrar.
  El elemento nativo `<dialog>` aporta foco, fondo inerte, `Esc`, gesto de atrás y retorno
  de foco sin reimplementarlos. La URL mantiene el botón atrás y los enlaces profundos.
- **Alternativas descartadas:** página completa por defecto (pierde filtros y scroll);
  drawer lateral de 480 px (no cabe imagen y texto con comodidad); ventana nueva del
  navegador (rompe la PWA, el historial y duplica estado); modal pequeño (scroll anidado y
  datos apretados).
- **Consecuencias:** El frontend necesita una ruta de modal con historial. El backend debe
  ampliar el contrato con set, legalidades, rulings e impresiones; el detalle está en
  `la ficha de carta histórica (D-053/D-055)`. La maqueta usa datos e imágenes locales de Scryfall y no
  es una fuente de producción.
- **Revisar si:** se quieren páginas públicas indexables de carta o la ficha crece hacia
  comparador, historial de precios o colección personal.

### D-054 - Datos de comunidad y de otros mazos quedan fuera del producto

- **Fecha:** 2026-11-22
- **Estado:** Aceptada (no se implementa ni se muestra)
- **Decisión:** No se añade nada de comunidad ni de otros mazos: ni agregados, ni “mazos
  similares”, ni inclusión de cartas, ni staples, ni ingestión de EDHREC, MTGGoldfish,
  MTGDecks, Archidekt o Moxfield. Tampoco entra como fase del plan. Es una posibilidad de
  futuro, solo si la app tiene uso real y hay licencia para los datos. La investigación
  queda guardada como nota interna, fuera del roadmap.
- **Contexto:** La investigación de `la investigación interna de datos externos` revisó términos y
  viabilidad. EDHREC, MTGGoldfish y MTGDecks limitan el acceso a uso personal no comercial
  y prohíben la recolección automatizada; Moxfield no tiene API pública y solo plantea
  acceso no comercial; Archidekt tiene API de lectura pero sus términos siguen prohibiendo
  el uso comercial y los sitios competidores. Sin volumen propio, además, un porcentaje de
  inclusión sería ruido estadístico.
- **Por qué:** Es una función que depende de masa crítica y de licencias. Con pocos mazos es
  peor enseñar un dato que no enseñarlo, e ingerir datos ajenos sin permiso añade riesgo
  contractual y una dependencia frágil a cambio de un beneficio que todavía no existe.
  Mostrar enlaces o estadísticas ahora solo crearía expectativas que el producto no puede
  sostener.
- **Alternativas descartadas:** scraping de EDHREC/Goldfish/MTGDecks (prohibido y frágil);
  usar `json.edhrec.com` como API (sin API pública y con términos incompatibles); lanzar
  estadísticas con muestras de pocos mazos (falsa precisión); reservar ya tablas, endpoints
  o consentimiento para una función que quizá no se haga.
- **Consecuencias:** El plan no cambia: no hay fase, endpoint, tabla ni UI. No se reserva
  trabajo de consentimiento ni se guardan copias de mazos ajenos. Si algún día se retoma,
  el orden sería agregados propios con consentimiento, fuentes abiertas (MTGJSON, 17Lands)
  y enlaces; datos de terceros solo con licencia y nunca por scraping.
- **Revisar si:** la app tiene uso sostenido y corpus propio suficiente para muestras de al
  menos ~30 mazos por comandante/formato; aparece una licencia o partnership con Space Cow
  Media, MTGGoldfish o MTGDecks; o se decide explícitamente abrir esa línea de producto.
- **Detalle:** `la investigación interna de datos externos`, conservado solo como investigación.

### D-055 - Contrato de la ficha de carta y envoltorios paginados

- **Fecha:** 2026-12-03
- **Estado:** Aceptada e implementada
- **Decision:** Se cierra el contrato de la ficha con campos planos en `Card` (`oracle_id`,
  `set_name`, `set_code`, `released_at`, `card_faces`) y tres lecturas publicas nuevas:
  `GET /cards/{id}/legalities`, `GET /cards/{id}/rulings` y
  `GET /cards/{id}/printings?pagesize=20&pagenumber=0`. `/cards` y
  `/formats/{id}/cards` pasan a `CardSearchResponse`; `/decks` y
  `/users/{id}/decks` pasan a `DeckListResponse`. `Set` expone `code` y `released_at` y
  los sets se ordenan por `released_at DESC NULLS LAST, name ASC`. El filtro `colors` de
  `/cards/search` compara el conjunto exacto de identidad, sin depender del orden ni de
  subcadenas. `CardDeck` incorpora el resumen de la carta (nombre, coste, tipo, rareza,
  imagen, codigo de set, numero de coleccionista, limite de copias y `oracle_id`).
- **Contexto:** La maqueta de la ficha y el editor ya usan estos datos, pero los construian
  con `cards-data.js`. Sin ellos el frontend real necesitaria N+1 o un catalogo estatico.
- **Por que:** `oracle_id` es la identidad estable de reprint; el nombre no sirve para
  agrupar impresiones. Un unico envoltorio de pagina evita que cada pantalla invente su
  propia barra de resultados. El resumen en `CardDeck` permite pintar el editor sin una
  peticion por carta. La comparacion por conjunto corrige el falso positivo de `W` contra
  `WU`.
- **Alternativas descartadas:** objeto anidado `set` (rompe el contrato plano ya usado por
  la ficha); escribir legalidades/rulings desde HTTP (los llena el importador, D-039);
  paginar rulings (volumen bajo); mantener arrays simples en `/cards` y `/decks` (obliga a
  duplicar paginacion en el cliente); comparar colores por `LIKE` (falsos positivos).
- **Consecuencias:** No hay migracion nueva: `cards.oracle_id`, `card_faces`,
  `card_rulings`, `card_legality`, `sets.code` y `sets.released_at` ya existen. Los
  endpoints nuevos son publicos, devuelven `[]` o pagina vacia sin datos y `404
  CARD_NOT_FOUND` para una carta inexistente. Las caras y los sets se cargan en lote para
  evitar N+1. El detalle queda en `la ficha de carta histórica (D-053/D-055)`.
- **Revisar si:** se anaden precios a la ficha, se necesita orden de legalidades distinto
  del alfabetico por formato, o el volumen de rulings obliga a paginar.

### D-056 - Refresh token en cookie HttpOnly

- **Fecha:** 2026-12-04
- **Estado:** Aceptada e implementada
- **Decision:** El refresh token deja de viajar en el JSON. `POST /auth/login` y
  `POST /auth/refresh` devuelven solo `access_token`, `token_type` y `expires_in`, y
  entregan el refresh en la cookie `mtg_refresh_token` con `HttpOnly`, `Secure` en
  produccion, `SameSite=Strict`, `Path=/auth` y `Max-Age` igual al TTL real del refresh.
  `POST /auth/refresh` y `POST /auth/logout` leen el token exclusivamente de esa cookie;
  ya no aceptan body. CORS pasa a permitir credenciales con origenes explicitos.
- **Contexto:** La revision de seguridad del frontend descarto guardar el refresh en
  `localStorage`: un XSS podria exfiltrarlo y mantener la sesion siete dias. El access
  token sigue siendo un JWT de 15 minutos guardado solo en memoria por el cliente.
- **Por que:** Una cookie `HttpOnly` no es accesible desde JavaScript, por lo que un XSS
  no puede leer el refresh. `SameSite=Strict`, CORS con allowlist y POST JSON reducen el
  riesgo CSRF sin anadir todavia un token dedicado. Rotar y borrar la cookie en cada fallo
  mantiene la deteccion de replay y evita reutilizar una sesion invalida.
- **Alternativas descartadas:** `localStorage` y `sessionStorage` (legibles por XSS);
  cookie sin `SameSite` ni CORS explicito (CSRF y origenes no confiables); refresh en el
  body "por comodidad" (vuelve a exponerlo a JavaScript); token CSRF adicional en esta
  fase (innecesario con `SameSite=Strict` y same-site).
- **Consecuencias:** Cambio de contrato: el frontend debe enviar `credentials: 'include'`
  si no usa un proxy same-origin y no puede leer el refresh. Los clientes nativos quedan
  pospuestos hasta definir un almacenamiento seguro propio. No hay migracion Flyway:
  `refresh_tokens` no cambia. Un login fallido no borra una cookie existente; todo fallo
  de refresh, el logout y el reset de contrasena si la borran. `Cache-Control: no-store`
  acompana a login, refresh y logout.
- **Revisar si:** se anade un cliente nativo, el frontend pasa a ser cross-site o se
  necesita `SameSite=None`; en ese caso habra que anadir doble-submit CSRF y revisar la
  politica de origenes.

### D-057 - Inventario personal en `collection_entries`, no en mazos

- **Fecha:** 2026-12-05
- **Estado:** Aceptada e implementada (backend)
- **Decision:** El inventario personal vive en `collection_entries` (V10), con una API
  privada `/collection`. La identidad de una fila es
  `user_id + card_id + finish + condition + language`: la misma impresion puede existir
  varias veces si cambia el acabado, la condicion o el idioma. `POST /collection` fusiona
  cantidades sobre esa identidad y responde `201` si inserta o `200` si suma; `PUT` solo
  cambia `quantity`; `DELETE` borra la fila. Cambiar acabado, condicion o idioma exige
  borrar y volver a crear.
- **Contexto:** D-009 ya habia decidido que una coleccion no es un mazo, pero no habia
  fecha ni modelo. El frontend necesitaba inventario antes de la fase 21 y reutilizar
  `decks` habria exigido un formato falso y excluir la coleccion de toda la validacion.
- **Por que:** Una tabla propia mantiene el mazo como objeto jugable con formato y
  legalidad, y separa el inventario, que no tiene ninguno de los dos. La identidad por
  impresion (`cards.id`, no `oracle_id`) distingue la edicion fisica concreta; acabado,
  condicion e idioma son atributos de la copia, no de la carta. El `UNIQUE` y el
  `ON CONFLICT ... DO UPDATE` hacen el merge atomico incluso con dos POST concurrentes.
  El resumen de carta y set se carga en dos consultas por pagina, nunca una por fila.
- **Alternativas descartadas:** Guardar la coleccion como un mazo con formato
  "Collection" (contamina el modelo y obliga a excluirlo de validadores); usar
  `oracle_id` como identidad (mezcla impresiones y precios distintos); una fila por
  carta con un contador unico (pierde acabado, condicion e idioma); permitir `PUT` de
  acabado/condicion/idioma (convierte una actualizacion en un merge ambiguo); calcular
  la lista con una consulta por fila (N+1).
- **Consecuencias:** La API es privada: el dueno sale del `uid` del JWT y no de un
  parametro, y un administrador tampoco ve colecciones ajenas. Una fila ajena o
  inexistente devuelve `404 COLLECTION_ENTRY_NOT_FOUND`. Los errores usan
  `INVALID_COLLECTION_DATA` (400), `CARD_NOT_FOUND` (404) y
  `COLLECTION_QUANTITY_LIMIT` (400); el maximo por fila es 9999. `language` se valida en
  Java con `^[a-z]{2,3}$`, sin `CHECK` SQL, porque es dato y no politica. Todas las
  respuestas de `/collection` llevan `Cache-Control: no-store`. No hay wishlist todavia.
- **Revisar si:** se anade wishlist, importacion/exportacion de colecciones, precios por
  acabado, o se decide que el idioma deba limitarse a una lista cerrada.

### D-058 - Cambio de credenciales con contrasena actual y doble opt-in de correo

- **Fecha:** 2026-12-06
- **Estado:** Aceptada e implementada (backend)
- **Decision:** El autoservicio de credenciales deja de pasar por `PUT /users/{id}`.
  `POST /auth/password` exige `current_password` y `new_password`; `POST /auth/email`
  exige `current_password` y `new_email`; `POST /auth/email/confirm` consume un token
  de un solo uso. El cambio de correo es doble opt-in: `V11` anade `users.pending_email`
  y `account_action_tokens.context`. Mientras no se confirme, `users.email` y su
  verificacion no cambian; el token lleva como contexto la direccion nueva, se envia a
  esa direccion y la antigua recibe un aviso. La confirmacion compara el contexto con
  `pending_email`, aplica el correo, lo marca verificado y limpia el pendiente.
- **Contexto:** `PUT /users/{id}` permitia cambiar contrasena o correo sin pedir la
  contrasena actual. Un access token robado durante sus 15 minutos de vida bastaba para
  apropiarse de la cuenta, y el cambio de correo se aplicaba antes de demostrar control
  del buzon nuevo, dejando la cuenta bloqueada si el usuario se equivocaba al escribirlo.
- **Por que:** Pedir la contrasena actual convierte el access token en insuficiente para
  una toma de cuenta persistente. El doble opt-in demuestra control del buzon nuevo antes
  de convertirlo en identidad de login y conserva una direccion verificada como recuperacion
  si el cambio no se completa. Guardar el contexto en el token impide que un enlace antiguo
  confirme una solicitud mas reciente. Revocar todos los refresh y borrar la cookie cierra
  las sesiones persistentes; el access token residual dura como maximo 15 minutos.
- **Alternativas descartadas:** Mantener los cambios en `PUT /users/{id}` (mezcla
  autoservicio con administracion y no prueba la contrasena); aplicar el correo al pedirlo
  y pedir verificacion despues (deja la cuenta inutilizable y permite bloquear a otro
  usuario); enviar el token solo al correo antiguo (no demuestra control del nuevo);
  invalidar tambien el access token actual mediante una lista de revocacion (fase P1, no
  necesaria para el riesgo residual de 15 minutos); normalizar o cambiar la capitalizacion
  del correo en este cambio (fuera de alcance).
- **Consecuencias:** Respuestas nuevas: `400 INVALID_CURRENT_PASSWORD` si la contrasena
  actual no coincide, `400 INVALID_ACTION_TOKEN` si el token es invalido, expirado, ya
  consumido o no coincide con `pending_email`, y `409 USER_ALREADY_EXISTS` si el correo
  nuevo ya pertenece a otra cuenta. `POST /auth/password` y `/auth/email/confirm`
  responden `204` y limpian la cookie; `/auth/email` responde `202` y no toca la sesion.
  `PUT /users/{id}` sigue existiendo para administradores: un autoservicio que intente
  cambiar contrasena o correo recibe `400 INVALID_USER_DATA` con la ruta correcta en el
  mensaje. Un cambio administrativo de correo aplica de inmediato, limpia verificacion,
  invalida tokens de accion, revoca refresh y envia una verificacion a la direccion nueva.
  Los limites nuevos son 10/h para contrasena, 5/h para solicitar correo y 20/h para
  confirmarlo. Los correos de cambio se envian despues del commit y los fallos SMTP se
  cuentan con la etiqueta `purpose=email_change` sin revelar direcciones.
- **Revisar si:** se anade una lista de revocacion de access tokens, login con passkeys,
  cambio de correo sin contrasena para cuentas OAuth, o se decide normalizar correos
  (minusculas, Unicode) y unificar la unicidad en la base de datos.

### D-059 - Datos de carta en inglés; localización aparcada

- **Fecha:** 2026-12-07
- **Estado:** Aceptada y aparcada (no se implementa en la fase actual)
- **Decisión:** El catálogo se trata como **solo inglés**. `card_name`, `card_text` y
  `type_line` son el nombre y el texto canónicos de Scryfall (`default_cards`); la
  búsqueda y la ficha usan esos valores. El idioma de la interfaz (ES/EN) solo cambia los
  textos de la aplicación, nunca los datos de carta. No se añade selector de idioma de
  carta, ni búsqueda por nombre traducido, ni texto de reglas traducido hasta que se
  planifique la localización. `cards.language` sigue siendo metadato de la impresión
  (idioma físico); no se muestra como «idioma de la carta» porque hoy puede valer `es` y
  aun así tener nombre y texto en inglés (Salvat/`ps11`). La API mantiene `language=en`
  por defecto en `/cards/search`; el frontal no envía el idioma de la UI como filtro.
- **Contexto:** La UI está en español pero el catálogo importado es inglés. Buscar
  «Lightning Bolt» funciona con la UI en español porque el dato es inglés; buscar
  «Relámpago» devuelve 0. La base local tiene 112.579 impresiones (109.969 `en`, 1.207
  `es`, casi todas Salvat/`ps11`) y 35.436 oráculos. El importador guarda `lang` pero
  ignora `printed_name`/`printed_text`/`printed_type_line`; el bulk actual ya trae
  `printed_name` en 2.685 líneas. Una localización completa exige `all_cards`
  (408 MB comprimidos frente a 81 MB de `default_cards`), esquema nuevo, búsqueda
  bilingüe y una preferencia de idioma de carta separada de la de interfaz.
- **Por qué:**
  - No desbloquea ninguna pantalla: el frontal se puede cerrar con datos en inglés.
  - Cambia esquema, contrato e importación a la vez; regenerar tipos y tocar la búsqueda
    mientras se construyen pantallas multiplica el riesgo y ralentiza ambas cosas.
  - El volumen y el modelo dependen de la base real y del hosting, que aún no están
    cerrados; importar en local y repetirlo después es trabajo tirado. La base real
    resuelve capacidad, no las decisiones de modelo ni de UX.
  - El frontal no puede traducir: sin datos localizados no hay función que ofrecer, y un
    selector de idioma vacío sería un control falso.
- **Alternativas descartadas:**
  - Traducción automática de reglas: el texto de reglas es normativo y una traducción no
    oficial induce errores de juego.
  - Llamar a la API de Scryfall en vivo por carta: límites de uso, dependencia de red y
    no resuelve buscar por nombre traducido sin un índice local.
  - Enviar el idioma de la UI como `language`: ocultaría impresiones en inglés y no
    traduce los nombres, que siguen siendo canónicos.
  - Importar `all_cards` ahora en la base local.
  - Mapear solo las 2.685 líneas con `printed_name` del bulk actual: es parcial
    (japonés, phyrexian, Salvat), no cubre el español general y daría una falsa sensación
    de función terminada.
  - Selector de idioma de carta antes de que existan los datos.
- **Consecuencias:**
  - **Backend:** sin cambios. `/cards/search` sigue con `language=en` por defecto y el
    frontal no lo modifica. Al retomarlo: `printed_name`/`printed_text`/
    `printed_type_line` por impresión o una tabla `card_localizations`; búsqueda por
    nombre canónico **o** localizado; índice y ranking; semántica de `language`
    (cualquiera frente a preferido); pruebas de importación y búsqueda.
  - **Modelo:** la identidad sigue siendo la impresión (`card_id`); el idioma de carta no
    es el de la colección, que ya guarda el idioma físico de la copia. Antes de mostrar
    nada hay que decidir texto impreso frente a texto oracle (erratas) y si la imagen
    cambia de idioma; eso implica elegir otra impresión, no solo traducir cadenas.
  - **Frontend:** i18n solo de interfaz; sin selector ni promesa de texto localizado. La
    ficha reserva el hueco de idioma/impresión, pero no lo rellena. Si se muestra el
    idioma de la impresión, se etiqueta como tal, no como idioma de la carta.
  - **Documentación:** esta entrada es la referencia para las tres capas.
- **Boceto al retomar:**
  1. Spike con `all_cards` filtrado a `es`+`en`: filas, tamaño y tiempo de importación.
  2. Migración + importador idempotente de textos impresos y `lang`.
  3. Búsqueda por nombre canónico o localizado, con ranking y dedupe por `oracle_id`.
  4. Preferencia de idioma de carta (ajuste de usuario) con caída a inglés.
  5. Contrato/OpenAPI y frontend: ficha, listas, imágenes y aviso de texto impreso.
  6. Pruebas de importación, búsqueda y regresión de mazos/colección.
- **Revisar si:** se cierra la base de datos real y el hosting; producto pide español (u
  otro idioma) en las cartas; se define la preferencia de idioma de carta; el spike mide
  un coste asumible; o se decide mostrar impresiones/idioma al cerrar la ficha.

### D-060 - Ficha de carta como página `/cards/:id`

- **Fecha:** 2026-12-07
- **Estado:** Aceptada e implementada (frontend)
- **Decisión:** La ficha de carta es una ruta propia, `/cards/:id`, que funciona en carga
  directa, al abrir en pestaña nueva y al recargar. Las listas (explorador, mazos,
  colección, portada y sugerencias) enlazan a ella. Desaparece la sincronización con
  `?card=<id>` y el diálogo de detalle. La página incluye imagen, nombre, coste, tipo,
  set, texto y caras, legalidades, rulings, impresiones paginadas y selector completo, y
  «Añadir al mazo» con sesión. Las pestañas y los datos se cargan bajo demanda; la
  impresión elegida en el selector se refleja en la URL con `replace` para que la
  dirección siempre corresponda a la carta mostrada sin llenar el historial. «Volver a
  los resultados» usa el historial con caída a `/explore`; los filtros viven en la URL y
  el explorador restaura el scroll. El editor de mazos tiene su propio panel de añadir
  carta y no depende de esta página. Un preview ligero (imagen, nombre, coste y tipo, sin
  acciones) queda **aparcado**: se añadirá solo si al usar las listas densas comparar
  cartas resulta lento.
- **Contexto:** D-053 eligió diálogo cuando la ficha era una vista contextual y la
  maqueta aún no tenía todo el contenido. El contrato real (D-055) añade legalidades,
  rulings e impresiones paginadas, y el mock incluye pestañas, selector de sección y
  cantidad. En un modal eso obliga a scroll anidado, foco atrapado y una URL con dos
  estados (filtros + carta); en móvil el diálogo ocupa la pantalla completa de todos
  modos. El editor necesita añadir cartas sin salir del mazo, así que conservar su estado
  deja de ser la ventaja principal del diálogo.
- **Por qué:**
  - Una página tiene sitio para el contenido sin apretarlo y un solo layout en escritorio
    y móvil.
  - El enlace, el historial, la pestaña nueva y el título de página son naturales; no hay
    que competir entre «cerrar el diálogo» y «deshacer la búsqueda».
  - Evita mantener dos envoltorios completos (modal + página de carga directa) para el
    mismo contenido y prepara la ficha para crecer (precios, comparador, colección).
  - La accesibilidad es más simple sin trampa de foco ni scroll anidado.
- **Alternativas descartadas:**
  - Diálogo `?card=` por defecto (D-053): se queda corto con el contenido real y complica
    historial/foco; en móvil es una página con más piezas.
  - Diálogo en la app + página solo en carga directa: un contenido y dos envoltorios;
    mantiene la complejidad que se quiere quitar.
  - Drawer lateral: sigue siendo modal y no cabe imagen + texto con comodidad.
  - Preview completo en las listas: sería una segunda ficha; se descarta. El preview
    ligero queda aparcado, no descartado para siempre.
  - Ventana nueva del navegador: rompe historial, PWA y duplica estado.
- **Consecuencias:**
  - **Frontend:** nueva ruta `/cards/:id`; se elimina `?card=` y el diálogo de detalle. La
    vista provisional de la portada se sustituye por navegación a la ficha cuando exista.
    Enlaces de carta en explorador, mazos, colección y sugerencias. Restauración de scroll
    y enlace de vuelta. El editor incorpora su panel de añadir carta.
  - **Backend:** sin cambios; D-055 ya cubre el contrato. Una carta inexistente sigue
    devolviendo `404 CARD_NOT_FOUND` y la página muestra su estado.
  - **Pruebas/aceptación:** carga directa de `/cards/123`, abrir en pestaña nueva,
    recarga, «atrás» devuelve al explorador con filtros y scroll, sin `?card=` ni modal de
    detalle, y una carta sin rulings/impresiones se ve completa.
  - **Documentación:** D-053 queda marcada como reemplazada en la presentación; el
    contrato de D-055 sigue vigente.
- **Revisar si:** se echa de menos comparar cartas sin salir de la lista (entonces preview
  ligero, no diálogo completo); la ficha crece hacia comparador, historial de precios o
  colección personal; o se decide que las fichas sean públicas e indexables.

### D-061 - Resumen de mazo ligero

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada (backend)
- **Decision:** Se anade `GET /decks/summaries`, una lectura publica y aditiva que
  devuelve los metadatos de cada mazo y los totales `main_count`, `sideboard_count`
  y `maybeboard_count`, calculados como la suma de `card_deck.quantity` por seccion.
  No incluye `main_board`, `side_board`, `maybe_board`, `validation_status` ni
  `issues`. Reutiliza la visibilidad, filtros y paginacion de `GET /decks`; el
  resumen no hidrata cartas ni sets.
- **Contexto:** `GET /decks` devuelve `CompleteDeck[]` con todas las filas de carta
  de cada mazo. El desplegable de borradores de "Anadir a mazo" y la futura pantalla
  "Mis mazos" solo necesitan nombres, metadatos y conteos; descargar los tableros
  completos para pintar una lista era trafico y trabajo inutil.
- **Por que:** Un resumen sin filas mantiene el contrato existente intacto, reduce
  el payload y permite calcular los conteos con una sola agregacion agrupada por
  mazo y seccion. La pantalla de detalle sigue usando `GET /decks/{id}` con sus
  tableros y validacion.
- **Alternativas descartadas:** Anadir los conteos a `CompleteDeck` (sigue enviando
  los tableros); calcular los conteos en el cliente (mas trafico y N+1); endpoint
  solo de nombres (obliga a otra peticion para los totales); cachear la validacion
  en el resumen (fuera de alcance y con riesgo de datos obsoletos).
- **Consecuencias:** No hay migracion ni cambio de entidades. La pagina hace como
  maximo tres consultas: seleccion paginada de mazos, count de paginacion y agregado
  por mazo/seccion; si la pagina esta vacia se omite el agregado. `total_count`
  cuenta mazos, no cartas. Los comandantes cuentan en `main_count`. `user_id` sigue
  siendo filtro, no autorizacion.
- **Revisar si:** "Mis mazos" necesita insignias de legalidad por fila (entonces
  habra que definir validacion cacheada o almacenada), se anaden carpetas/orden en
  servidor, o el numero de mazos por pagina hace necesario otro indice/consulta.

### D-062 - Buscador unico por `oracle_id`

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** `GET /cards/search` acepta `unique=true` (por defecto `false`). Cuando
  esta activo devuelve como maximo una impresion por `oracle_id`; la representante es
  la impresion con `sets.released_at` mas reciente que cumple los filtros y, en caso
  de empate, la de `id` mayor. Las cartas sin `oracle_id` se devuelven individualmente.
  El dedupe ocurre antes de paginar y contar, y `total_count`/`page_info` cuentan
  resultados unicos. El orden sigue siendo determinista con `id` como desempate.
- **Contexto:** El explorador necesita cartas, no cientos de impresiones de la misma
  carta. La ficha y `GET /cards/{id}/printings` siguen mostrando todas las
  impresiones, pero la lista principal descargaba y paginaba impresiones repetidas.
- **Por que:** Es opt-in y aditivo: `unique` omitido o `false` conserva exactamente
  el comportamiento actual. El dedupe se hace en SQL con `DISTINCT ON` y una ventana
  de representante, sin cargar el catalogo en memoria ni hacer N+1. La consulta de
  pagina y la de count comparten el mismo filtro y la misma regla de representante.
- **Alternativas descartadas:** Deduplicar en Java despues de cargar todas las filas
  (memoria y latencia); agrupar por `MAX(id)` (no respeta la fecha de set); usar el
  nombre como identidad (falla con reprints e idiomas); cambiar el comportamiento por
  defecto (rompe consumidores); deduplicar solo en la pagina (count y paginacion
  incoherentes).
- **Consecuencias:** `CardSearchResponse` no cambia. Una busqueda `unique=true` puede
  mostrar una impresion distinta de la que el usuario espera si otra edicion es mas
  reciente; la ficha permite elegir la impresion. `include_obsolete` se aplica antes
  del dedupe. El plan de ejecucion local con `name=sol` y 112.579 impresiones usa un
  scan filtrado y ordena los grupos; no se anadio indice porque el `EXPLAIN` no mostro
  un coste que lo justifique.
- **Revisar si:** se quiere un explorador a nivel de impresion, orden por relevancia
  o prefijo, facetas de busqueda, o el volumen/plan real exige un indice especifico
  para `unique`.

### D-063 - Comandante al borrar la ultima copia

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** Cuando `DELETE /decks/{id}/cards/{card_id}` deja la cantidad en cero
  o menos, ademas de borrar la fila de `card_deck` se elimina la fila de
  `deck_commander` de esa carta si ya no queda ninguna fila de `card_deck` para
  ella en el mazo. Un borrado parcial no toca el comandante. La cantidad solicitada
  mayor que la existente sigue borrando la fila (comportamiento previo, ahora
  documentado con test).
- **Contexto:** El borrado de la ultima copia devolvia 500 porque la actualizacion
  de metadatos del mazo hacia `merge` de la entidad y volvia a mezclar la coleccion
  de cartas, que todavia contenia la fila ya marcada como borrada. Al arreglar la
  transaccion habia que decidir que pasaba con `deck_commander`.
- **Por que:** Un comandante es una fila de `card_deck` marcada en
  `deck_commander`; si la carta desaparece del mazo, mantener la marca deja una
  referencia a una carta ausente y una validacion incoherente. Borrar la marca
  mantiene el estado consistente sin tocar el contrato.
- **Alternativas descartadas:** Dejar la fila de comandante y exponer un issue
  (estado inconsistente persistido); borrar siempre el comandante aunque queden
  copias (perderia la seleccion en un borrado parcial).
- **Consecuencias:** El borrado usa un `DELETE` masivo (sin cargar y marcar la
  entidad) y la actualizacion de `decks.updated_at`/`status` se hace sobre la
  entidad gestionada sin `merge`. El mazo publicado vuelve a `draft`. Sin cambios
  de contrato ni migraciones.
- **Revisar si:** se permite que un comandante no este en `main`, o se decide
  conservar la seleccion de comandante aunque la carta salga del mazo.

### D-064 - Carpetas privadas de dos niveles

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** Las carpetas son privadas del usuario y organizan solo su
  biblioteca. Se almacenan en `deck_folders` (`user_id`, `parent_id`, `name`) y
  `decks.folder_id`; el maximo es raiz + una hija. La API es `/folders`
  (`GET`, `POST`, `PUT`, `DELETE`) y `PUT /decks/{id}/folder`. Borrar una carpeta
  no borra mazos ni subcarpetas: se rechaza con `409 FOLDER_NOT_EMPTY`.
- **Contexto:** "Mis mazos" necesita agrupar mazos sin mezclar esa organizacion
  con la publicacion ni con el linaje de copias.
- **Por que:** Una tabla propia evita reutilizar `parent_deck_id`, que es
  linaje mazo->mazo y no una carpeta. `ON DELETE SET NULL` en `decks.folder_id`
  garantiza que un mazo nunca se pierde si se elimina una carpeta.
- **Alternativas descartadas:** Reutilizar `parent_deck_id` como carpeta
  (semantica incorrecta y rompe la copia); borrar en cascada carpetas y mazos
  (perdida de datos); permitir profundidad libre (la UI solo soporta dos
  niveles).
- **Consecuencias:** Las carpetas no afectan visibilidad ni `status`. El admin
  no ve carpetas ajenas. Borrar una carpeta exige vaciarla primero.
- **Revisar si:** se permite mover carpetas, mas de dos niveles, o compartir
  carpetas entre usuarios.

### D-065 - Portada derivada y orden por `added_at`

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** `decks.cover_card_id` guarda la portada resuelta en cada
  mutacion: la carta no tierra mas reciente de `main` por `added_at`; si no hay,
  la primera carta de `main`; si no hay cartas, `null`. `card_deck.added_at` se
  conserva al reemplazar contenidos con `PUT`. `cards.art_crop_url` se rellena
  desde Scryfall y se expone en `Card` y `CardDeck`; `Deck`, `CompleteDeck` y
  `DeckSummary` exponen `cover_card_id` y `cover_art_crop_url`.
- **Contexto:** La portada y el orden de "ultima carta anadida" no existian; el
  resumen de mazo debe pintar la portada sin N+1 ni una cuarta consulta.
- **Por que:** Resolver y guardar la portada mantiene el resumen en tres
  consultas. `added_at` es estable en actualizaciones de cantidad y se preserva
  en el reemplazo total. El art crop se deriva de la imagen normal ya importada.
- **Alternativas descartadas:** Calcular la portada en cada lectura (consulta
  extra en el resumen); usar `card_deck.id` como orden (se reinicia con el
  `PUT`); calcular `art_crop_url` sustituyendo `/normal/` en cada respuesta
  (fragil, no queda en el dato); eleccion manual de portada (fuera de alcance).
- **Consecuencias:** La portada puede cambiar al anadir una carta no tierra. Un
  mazo existente recibe portada en la migracion o en su primera mutacion. La
  eleccion manual queda para una decision posterior.
- **Revisar si:** se anade eleccion manual de portada, orden editable por
  arrastre, o un modelo de imagenes distinto.

### D-066 - Catalogo de sets paginado y buscable

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** `GET /sets` deja de devolver un array y pasa a devolver
  `SetListResponse` (`sets`, `total_count`, `page_info`). Acepta `q` como
  subcadena literal, case-insensitive, sobre `name` o `code`; `%` y `_` se
  escapan y no actuan como comodines. El orden es `released_at DESC NULLS LAST`,
  `name ASC`, `id ASC`. Se mantiene el casing `pageSize`/`pageNumber` y
  `GET /sets/{id}` no cambia.
- **Contexto:** El explorador necesita elegir un set sin descargar los 845 sets
  ni pintar un `<select>` gigante; el array sin total tampoco permitia paginar.
- **Por que:** Un envoltorio paginado con count real y busqueda por nombre/codigo
  resuelve la seleccion sin traer el catalogo completo. El orden con desempate
  por `id` es determinista incluso con fechas nulas o empatadas.
- **Alternativas descartadas:** Mantener el array y anadir otro endpoint
  (duplica contrato y cliente); buscar solo por nombre (el codigo es el atajo
  natural del explorador); usar `LIKE` sin escapar (los comodines cambian el
  resultado); ordenar por nombre solamente (pierde la nocion de "recientes").
- **Consecuencias:** Cambio de contrato incompatible: el frontend debe consumir
  `sets`, `total_count` y `page_info`, y `frontend/src/api/sets.ts` deja de
  compilar hasta el cambio coordinado. Codegen debe regenerar `schema.d.ts`.
  Sin migraciones ni cambios de entidad.
- **Revisar si:** se anaden facetas (tipo de set, rango de fechas, digital) o el
  volumen hace necesario un indice especifico para la busqueda.

### D-067 - Poda de tests tautologicos y recalibrado del suelo de cobertura

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** eliminar los tests que mockeaban el propio sujeto de prueba (ocho
  `*RepositoryTest` de repositorio mockeado, `FullWorkflowMockTest`), los tests triviales de
  mensajes de excepcion, enum y arranque, y fusionar finders y validaciones repetidas. El handler
  global de errores pasa a tablas parametrizadas. El suelo de JaCoCo baja de 100 % lineas /
  97,2 % ramas a 99 % / 97 %, medido tras la poda en 99,28 % / 97,18 %.
- **Contexto:** la auditoria `la auditoría interna de tests` encontro que el 51 % de los casos vivia en clases
  con `MockitoExtension` y que los tests de repositorio con `@Mock` pasaban aunque se rompiera
  cualquier consulta. El suelo de 100 % de lineas premiaba escribir un test por linea, no por
  riesgo, y penalizaba cada refactor interno.
- **Por que:** un test debe fallar cuando se rompe la implementacion. La suite completa queda en
  863 casos (710 unitarios + 153 de integracion/smoke) y 0 fallos, frente a 976 antes de la poda.
  Se conservan los tests HTTP con PostgreSQL, las reglas de mazo, la importacion y la seguridad.
- **Alternativas descartadas:** mantener 100 % de lineas anadiendo tests triviales para las lineas
  que solo cubrian los tests eliminados; bajar el suelo mas de lo medido (dejaria de ser un
  ratchet); borrar `CardImportIntegrationTest` entero (habria perdido la unica verificacion de
  mapeo de hijos, legalidades y caras).
- **Consecuencias:** quedan 30 lineas sin cubrir, todas glue o contratos triviales (2 de `main`,
  2 del constructor de dos argumentos de `ScryfallImportRunner`, 22 de constructores alternativos
  de excepciones, 2 alias de `CardService`, `ValidationStatus.getValue` y una linea del mixin de
  `JacksonConfig`). Si se quiere volver a 100 %, el primer paso es un test parametrizado de
  mensajes de excepcion, no seis tests separados.
- **Revisar si:** se anaden los cinco tests de alto valor de `la auditoría interna de tests` (catalogo HTTP,
  resumenes HTTP, contrato de query params, sesion UI y concurrencia de auth) y la cobertura sube;
  en ese caso, subir el suelo de nuevo.

### D-068 - Modo `within` en el filtro de colores

- **Fecha:** 2026-12-08
- **Estado:** Aceptada e implementada
- **Decision:** `GET /cards/search` acepta `colors_match=exact|within`, con
  `exact` por defecto. `exact` conserva la igualdad de identidad actual;
  `within` exige que la identidad almacenada sea un subconjunto de `colors`
  (colorless siempre cumple). Un valor desconocido devuelve `400
  INVALID_PARAMETER`. La misma condicion se aplica en la busqueda Criteria, en
  la consulta nativa de `unique`, en el count y en la paginacion.
- **Contexto:** El explorador necesita "dentro de la identidad": con `colors=WU`
  solo aparecia exactamente WU, pero la UI tambien quiere colorless, W y U.
- **Por que:** Es aditivo y opt-in; ningun consumidor actual cambia. Se expresa
  como `replace(upper(color_identity), color, '')` por cada color pedido: si el
  resto queda vacio, la identidad es un subconjunto. La ruta Criteria y la
  nativa comparten la misma semantica y el count usa el mismo predicado.
- **Alternativas descartadas:** Filtrar en el cliente (rompe paginacion y
  count); usar `LIKE` por color (no expresa subconjunto y produce falsos
  positivos); cambiar el default a `within` (rompe consumidores); un endpoint
  nuevo (duplica contrato).
- **Consecuencias:** `CardSearchResponse` no cambia y no hay migracion. El
  coste es un `REPLACE` anidado por color pedido sobre las filas que ya pasan
  los demas filtros; se reviso el plan con el catalogo real y no se anadio
  indice. Los valores invalidos fallan de forma explicita.
- **Revisar si:** se anaden facetas de color, se cambia el catalogo a identidades
  normalizadas en otra forma, o el `EXPLAIN` real muestra que el `REPLACE`
  anidado necesita un indice o una columna auxiliar.

### D-069 - Terminos AND en `text_contains`

- **Fecha:** 2026-12-09
- **Estado:** Aceptada e implementada
- **Decision:** `text_contains` se interpreta como terminos separados por comas.
  Cada termino es una subcadena case-insensitive de `card_text`; todos deben
  aparecer (AND), en cualquier orden y posicion. Los espacios dentro de un
  termino forman una frase (`draw a card`). Los terminos vacios o en blanco se
  ignoran y los repetidos se deduplican sin distinguir mayusculas. Maximo 10
  terminos distintos; mas devuelve `400 INVALID_PARAMETER`. `%`, `_` y `\` se
  escapan y se buscan literalmente. La ruta Criteria y la nativa de `unique`
  comparten parser, escapado y semantica; `keywords` sigue siendo coincidencia
  exacta y AND.
- **Contexto:** El explorador necesita combinar mecanicas sin descargar el
  catalogo ni intersectar resultados en el cliente. `card_text` ya incluye las
  dos caras, asi que no hace falta logica especial.
- **Por que:** La coma es un separador natural y no colisiona con las frases.
  Un solo termino conserva el comportamiento actual. El limite de 10 evita
  consultas descontroladas y el escapado mantiene el contrato de `LIKE` que ya
  usan las demas busquedas.
- **Alternativas descartadas:** Separar por espacios (rompe frases como
  `draw a card`); busqueda OR (no responde a "contiene estas mecanicas");
  full-text/stemming/semantica (fuera de alcance y con otro coste); filtrar en
  el cliente (rompe paginacion y count); comillas para comas (se documenta como
  limitacion futura).
- **Consecuencias:** Es busqueda lexica: los terminos pueden aparecer en
  clausulas distintas. Las URLs de un solo termino o una frase siguen
  funcionando. No hay migracion ni indice nuevo; con 10 terminos el coste es
  acotado y se puede proponer un indice trigram en un cambio aparte si el
  `EXPLAIN` real lo exige. El hint/placeholder del explorador es una tarea de
  frontend separada.
- **Revisar si:** se necesitan comillas o escape para buscar comas literales, se
  anade stemming/semantica, o el rendimiento de varios `LIKE` exige un indice.

### D-070 - Acabado por fila en `card_deck`

- **Fecha:** 2026-12-12
- **Estado:** Aceptada e implementada
- **Decision:** Cada fila de `card_deck` guarda `finish` (`nonfoil`, `foil` o
  `etched`, default `nonfoil`). La identidad de fila pasa a
  `(deck_id, card_id, section, finish)`; añadir o quitar acepta `finish` y
  `CardDeck` lo devuelve. El límite de copias suma todas las filas y acabados
  por `oracle_id` en main + sideboard. `deck_commander` sigue identificando la
  carta por `card_id`, no por acabado. La UI no cambia en esta sesion.
- **Contexto:** El modal de añadir ya ofrecia foil, pero `card_deck` no tenia
  donde guardarlo y el aviso decia que no se persistia. La coleccion ya usa el
  mismo vocabulario (`nonfoil`/`foil`/`etched`).
- **Por que:** El acabado es una propiedad de la copia fisica, no de la carta:
  debe vivir en la fila del mazo. `nonfoil` por defecto mantiene compatibles a
  los clientes que no envian el campo. La identidad de cuatro columnas permite
  dos filas de la misma carta y seccion con acabados distintos sin violar la
  unique.
- **Alternativas descartadas:** Guardar el acabado en `cards` (mezcla catalogo
  con inventario); una tabla aparte por acabado (complica el editor y las
  consultas); contar copias por fila (dos filas de 4 eludirian el limite);
  `finish` obligatorio (rompe clientes actuales); acabado separado del
  comandante (el comandante es la carta).
- **Consecuencias:** `V18` añade la columna, el check y la unique de cuatro
  columnas; las filas existentes quedan en `nonfoil`. La validacion no cambia
  de formulas: suma cantidades de todas las filas. La portada sigue siendo
  `cover_card_id` (carta, no fila). No hay precio ni identidad de comandante
  por acabado; la coleccion no se acopla al mazo. El frontend tendra que
  regenerar el contrato y anadir el selector en una tarea aparte.
- **Revisar si:** se quiere precio o portada por acabado, mover cantidades
  entre acabados, o la UI necesita distinguir visualmente filas del mismo
  `card_id`/seccion.

### D-071 - Portada manual por carta del mazo

- **Fecha:** 2026-12-12
- **Estado:** Aceptada e implementada
- **Decision:** `PUT /decks/{id}/cover` con `card_id` fija una portada manual;
  `null` la borra y vuelve a la derivada de D-065. La carta debe pertenecer al
  mazo o la peticion responde `400`. `decks.cover_manual` distingue la eleccion
  manual y la mantiene al anadir, quitar o reemplazar cartas mientras la carta
  siga en el mazo. `DeckCoverRequest` no reutiliza el `PUT /decks/{id}` para no
  confundir "campo omitido" con "borrar la portada". La UI usa un dialogo comun
  desde el menu `...` de la biblioteca y desde la ficha del mazo.
- **Contexto:** D-065 dejo la portada derivada y la eleccion manual fuera de
  alcance; ahora se pide editar nombre e imagen desde ambos sitios.
- **Por que:** Un endpoint dedicado tiene semantica clara (`null` = automatica)
  y no obliga a enviar el mazo completo para cambiar la portada. La bandera en
  base de datos evita que la siguiente carta anadida pise la eleccion.
- **Alternativas descartadas:** Aceptar `cover_card_id` en `PUT /decks/{id}`
  (ambiguo entre omitido y `null`, y el mapper ignora la columna); derivar
  siempre la portada (pierde la eleccion en cada edicion); guardar la imagen
  subida (requiere almacenamiento y no hay infraestructura).
- **Consecuencias:** `V19` anade `cover_manual` con default `false`. Duplicar un
  mazo no copia la portada manual: la copia deriva la suya de las cartas
  copiadas. La portada no cambia el estado de publicacion. La lista de cartas
  del dialogo carga el mazo completo al abrirse.
- **Revisar si:** se quiere copiar la portada al duplicar, subir imagenes
  propias, o elegir portada desde fuera del mazo (por ejemplo, arte de otra
  impresion).


### D-072 - Publicacion con revision de administrador

- **Fecha:** 2026-12-13
- **Estado:** Aceptada e implementada
- **Decision:** Toda publicacion pasa por `draft -> pending_review -> published`.
  El dueño envia con `POST /decks/{id}/submit`, que valida y deja el mazo en
  `pending_review`. Un `ADMIN` decide con `POST /decks/{id}/review`
  (`approve|reject`); aprobar publica y marca el mazo como público
  (`is_private = false`), rechazar exige nota y devuelve el mazo a `draft`. Nadie revisa su propio mazo. La validacion se repite al enviar y al
  aprobar. Cualquier edicion vuelve a `draft` y limpia `submitted_at`. El
  rechazo guarda `review_note`, visible para el dueño. `POST /publish` se
  elimina; `POST /unpublish` retira un envio pendiente o despublica.
- **Contexto:** Publicar era una accion directa del dueño y no habia cola de
  revision ni aviso al autor. El producto quiere moderacion previa.
- **Por que:** Un estado explicito y dos endpoints separan responsabilidades
  (dueño envia, admin decide) y permiten filtrar la cola con el listado
  existente (`status=pending_review`). La revalidacion en ambos pasos evita
  aprobar un mazo que cambio entre el envio y la revision.
- **Alternativas descartadas:** Un flag `approved` sobre `published` (mezcla
  visibilidad y ciclo de vida); reutilizar `/publish` como envio (nombre
  enganoso); permitir autogestion del admin (conflicto de interes); guardar
  solo el ultimo rechazo en la notificacion sin nota en el mazo.
- **Consecuencias:** `V20` amplia el check de estado, añade `submitted_at`,
  `reviewed_at`, `reviewed_by`, `review_note` y `deck_notifications`. Aprobar
  hace público el mazo aunque fuera privado. El mazo pendiente sigue siendo
  privado. Se expone `User.role` de solo lectura y `DeckSummary.owner_username`.
  Los mazos publicados antes de la migracion siguen publicados; no se re-revisan.
  Las notificaciones son solo in-app (sin correo), se abren en un panel junto a
  la campana y se marcan como leidas.
- **Revisar si:** se quiere historial completo de revisiones, notificaciones
  por correo, apelaciones, o que el admin pueda editar antes de aprobar.

### D-073 - Publicado implica publico y es inmutable

- **Fecha:** 2026-12-13
- **Estado:** Aceptada e implementada
- **Decision:** `published` significa publico. Se elimina `is_private` del contrato y de la UI; la columna queda interna y `V21` normaliza los publicados antiguos y añade `CHECK (status <> 'published' OR is_private = FALSE)`. Un mazo publicado es de solo lectura: no se puede renombrar, cambiar portada, anadir o quitar cartas. Para modificarlo hay que duplicarlo. `POST /decks/{id}/unpublish` sigue existiendo en backend pero no se expone en el frontend.
- **Contexto:** La revision introdujo aprobacion admin y el frontend permitia publicado+privado, una combinacion sin significado claro. Ademas editar un publicado lo devolvia a borrador sin pasar por revision.
- **Por que:** Un unico estado publico simplifica la lectura anonima y evita re-revisiones silenciosas. La inmutabilidad protege el mazo aprobado: cualquier cambio crea una copia y un nuevo ciclo de revision.
- **Alternativas descartadas:** Mantener `is_private` independiente (publicado+privado ambiguo); permitir editar y volver a borrador (rompe la aprobacion); borrar el endpoint `unpublish` (se conserva para administracion futura); introducir `visibility` ahora (complejidad sin caso de uso).
- **Consecuencias:** Los mazos publicados antiguos pasan a publicos en `V21`. Los intentos de editar un publicado responden `400 INVALID_DECK_COMPOSITION`. La UI oculta editar, anadir y despublicar cuando `status = published`. Si mas adelante se necesita “publicado no listado”, se añadira un `visibility` explicito.
- **Revisar si:** se quiere permitir despublicar desde la UI, editar publicados con nueva revision, o un estado no listado.

### D-074 - Filtro de cartas que pueden ser comandante

- **Fecha:** 2026-12-13
- **Estado:** Aceptada e implementada
- **Decision:** `GET /cards/search` acepta `commander_only=true`. Devuelve solo criaturas legendarias, cartas cuyo texto dice que pueden ser tu comandante y Backgrounds. Se combina con el resto de filtros y se aplica antes de la deduplicacion `unique`.
- **Contexto:** El selector de comandante buscaba en todo el catalogo y ofrecia cartas que el validador rechazaria despues. El filtro por `type` no servia porque `card_type` no incluye el supertipo legendario.
- **Por que:** El comando es una propiedad de la carta que el backend ya conoce (`CommanderRules`); filtrar en SQL evita resultados inutiles y mantiene la pagina llena. Incluir Backgrounds permite las parejas legales.
- **Alternativas descartadas:** Filtrar en el frontend sobre una pagina de resultados (oculta elegibles fuera de esa pagina); buscar por `type` (no distingue legendarias); crear un endpoint propio de comandantes (duplica el buscador).
- **Consecuencias:** El selector del frontend envia `commander_only=true`. La UI avisa cuando no hay coincidencias elegibles. Los mazos siguen validando el comandante al enviar a revision.
- **Revisar si:** se añaden otras formas de ser comandante (por ejemplo, reglas de formato futuras) o se quiere excluir Backgrounds del primer selector.

### D-075 - Importacion de listas de mazo

- **Fecha:** 2026-12-14
- **Estado:** Aceptada e implementada
- **Decision:** `POST /decks/{id}/import` importa listas estilo Arena/Moxfield sobre un mazo existente. El mazo se elige o crea antes; la importacion solo cambia el contenido (no nombre, formato, descripcion ni carpeta). Request `{ text, mode: merge|replace, dry_run? }`; `dry_run` devuelve el mismo resumen e incidencias sin escribir. `merge` conserva las filas y suma por `(card_id, section, finish)`; `replace` sustituye todo y responde `400 IMPORT_HAS_UNRESOLVED` sin escribir si alguna linea de carta no resuelve. La resolucion es exacta por nombre ingles (nombre completo o cara frontal), incluye obsoletas y, si la linea trae `(SET) numero`, exige esa impresion; sin set/collector elige la impresion representativa mas reciente. Se entienden cabeceras ES/EN, `SB:`, comentarios y metadatos. Los comandantes solo se aceptan si el formato los requiere, maximo dos, cantidad 1 y deduplicados; `sideboard` se rechaza en Commander y `maybeboard` siempre vale. Limites: 100000 caracteres, 1000 lineas no vacias y 250 filas importadas por tablero. El texto no se registra en logs.
- **Contexto:** El frontend ya exporta listas; faltaba poder pegar una lista en un mazo existente sin crear filas una a una.
- **Por que:** Un parser puro y una resolucion agrupada mantienen el coste acotado y permiten previsualizar con el mismo camino que la escritura. `replace` atomico evita destruir un mazo cuando el pegado tiene nombres desconocidos. Los codigos estables permiten a la UI marcar lineas sin interpretar mensajes.
- **Alternativas descartadas:** Importar siempre como mazo nuevo (el usuario ya eligio el mazo); busqueda difusa o por nombre localizado (D-059 exige nombre ingles exacto); fallback a otra impresion cuando set/collector no existe (oculta errores); resolver el texto en el cliente y enviar cartas (duplica la logica y confia en IDs del cliente); historial de importaciones (fuera de alcance).
- **Consecuencias:** Nuevos codigos `INVALID_IMPORT_TEXT`, `DECK_TOO_LARGE` e `IMPORT_HAS_UNRESOLVED`, ademas de los codigos por linea del contrato. `dry_run` comparte parser y resolucion. Un `replace` con lineas sintacticamente invalidas aplica las validas y las reporta; solo las lineas de carta sin resolver bloquean. El mazo vuelve a `draft` y se recalcula la portada; un publicado sigue siendo inmutable. No hay migracion nueva.
- **Revisar si:** se quiere importar a un mazo nuevo en el mismo endpoint, busqueda difusa, historial de importaciones, soporte de companion/tokens o importar nombres localizados.

### D-076 - Replace atomico en la importacion de listas

- **Fecha:** 2026-12-15
- **Estado:** Aceptada e implementada
- **Decision:** `POST /decks/{id}/import` con `mode=replace` es todo-o-nada: si el texto produce cualquier issue de parseo, resolucion, composicion o limite de cantidad, responde `400 IMPORT_HAS_UNRESOLVED` sin escribir y el mazo conserva filas, comandantes, portada y estado. `merge` sigue siendo parcial y reporta los issues de las lineas omitidas. El plan completo (incluidos los limites que dependen de las filas existentes) se calcula antes de `dry_run`, de modo que preview y aplicacion devuelven el mismo resumen e issues; `dry_run` nunca persiste.
- **Contexto:** D-075 solo bloqueaba `replace` cuando una linea de carta no resolvia. Un `replace` con una linea mal formada o un issue de composicion (por ejemplo, una linea de comandante en Standard) borraba las filas existentes y devolvia `200` con el issue. El preview tampoco mostraba `QUANTITY_LIMIT` en un merge que superaba 9999 copias porque el calculo de filas ocurria despues del retorno de `dry_run`.
- **Por que:** Un reemplazo destructivo no debe aplicarse a medias ni vaciar el mazo por texto invalido. El mismo plan para preview y aplicacion elimina la discrepancia entre lo que ve el usuario y lo que se escribe.
- **Alternativas descartadas:** Mantener `replace` parcial y avisar solo con issues (perdida de datos); bloquear solo las lineas no resueltas (deja pasar composicion y parseo); borrar el mazo solo tras confirmar todas las lineas (no aporta nada frente a abortar antes de escribir); cambiar el codigo de error para todos los bloqueos (rompe clientes que ya ramifican por `IMPORT_HAS_UNRESOLVED`; se conserva el codigo y se amplia su significado).
- **Consecuencias:** Los tests de `replace` con issues de composicion pasan a esperar `400` o usan `merge` para el comportamiento parcial. La UI de importacion debe alinear su bloqueo con la lista de issues bloqueantes (D-077). `IMPORT_HAS_UNRESOLVED` cubre cualquier issue bloqueante de `replace`, no solo cartas no encontradas. No hay migracion nueva.
- **Revisar si:** se quiere devolver los issues detallados en el cuerpo del `400` en lugar de obligar a previsualizar, o se decide un codigo de error distinto para issues que no son de resolucion.

### D-077 - La portada cuenta como edicion durante la revision

- **Fecha:** 2026-12-15
- **Estado:** Aceptada e implementada
- **Decision:** Cambiar la portada con `PUT /decks/{id}/cover` es una edicion del mazo: si esta en `pending_review` vuelve a `draft`, limpia `submitted_at`, `reviewed_at`, `reviewed_by` y `review_note`, y conserva la portada elegida. Un mazo `published` sigue rechazando el cambio con `400`. Mover el mazo de carpeta (`PUT /decks/{id}/folder`) sigue siendo metadato de biblioteca: no cambia estado ni revision (D-064). Queda sin efecto, para este caso, la frase de D-071 que decia que la portada no cambiaba el estado de publicacion.
- **Contexto:** `setCover` solo rechazaba publicados; un mazo enviado a revision podia cambiar de portada y el admin aprobar un estado distinto del enviado. D-071 y D-072 se contradecian.
- **Por que:** La portada es parte de la presentacion del mazo y comparte la regla general de D-072; resetear a borrador es consistente con cartas, metadatos e importacion y obliga a reenviar si el autor cambia lo que se revisa. Las carpetas son organizacion privada y no deben afectar al ciclo de vida.
- **Alternativas descartadas:** Rechazar la portada durante la revision (obliga a retirar el envio para cambiarla y anade un estado especial); dejarla como metadato no bloqueante (el revisor aprobaria una portada distinta de la enviada); resetear tambien al mover de carpeta (rompe D-064).
- **Consecuencias:** El test de servicio/HTTP cubre `pending_review -> draft` al cambiar portada; `published` sigue siendo inmutable; mover carpeta conserva `pending_review`. La UI ya permite editar la portada mientras no sea publicado. No hay migracion nueva.
- **Revisar si:** se quiere permitir cambiar solo la portada sin retirar el envio, o se introduce un historial de versiones enviadas.

### D-078 - Cierre de forma en card_deck y normalizacion heredada de pending_email

- **Fecha:** 2026-12-15
- **Estado:** Aceptada e implementada
- **Decision:** `V22` anade `CHECK (card_deck.quantity <= 9999)` como respaldo de la API, y `V23` normaliza `users.pending_email` y `account_action_tokens.context` de proposito `EMAIL_CHANGE` con `lower(btrim(...))` para filas heredadas. No se edita `V16` (migracion aplicada): su extension `pg_trgm` y su indice GIN se documentan como gates operativos en `docs/PRODUCTION_READINESS.md`, con opcion de precrear el indice concurrentemente antes de desplegar en una base poblada.
- **Contexto:** La API ya capaba 9999 en todas las rutas, pero la BD solo tenia `quantity > 0`; V17 normalizo `email` y `username` pero no `pending_email`; y V16 crea un indice GIN bloqueante que exige privilegios sobre `pg_trgm`.
- **Por que:** La forma del dato debe vivir tambien en la BD, y las filas heredadas de correo pendiente no deben quedar en mayusculas respecto a la identidad normalizada.
- **Alternativas descartadas:** Editar V1/V16/V17 (migraciones inmutables); dejar el limite 9999 solo en Java (riesgo con escritores directos); ignorar `pending_email` heredado (enlaces de confirmacion antiguos fallarian).
- **Consecuencias:** Cualquier base existente con `card_deck.quantity > 9999` debe corregirse antes de aplicar V22. El smoke test migra V1-V23, comprueba el rechazo de 10000 y la normalizacion de `pending_email`. No cambia el contrato HTTP.
- **Revisar si:** aparecen datos heredados fuera de rango o se decide cambiar la politica del tope de cantidad.

### D-079 - Importador agrupado y limpieza de repositorios residuales

- **Fecha:** 2026-12-15
- **Estado:** Aceptada e implementada
- **Decision:** El importador usa `upsertBatch` por lote: hace upserts por carta, agrupa los ocho `DELETE` de hijos en una sentencia por tabla y agrupa los `INSERT` de hijos y `import_seen` en `batchUpdate`; si el lote falla, conserva el reintento fila a fila. Se eliminan de `CardInDeckRepository` los metodos sin llamadas de produccion (variantes sin `finish`, `exists...` sin uso y los dos agregados que solo usaban tests); se conservan las variantes con `finish` y `sumQuantitiesByDeckIds`.
- **Contexto:** El importador ya agrupaba inserts por carta, pero seguia pagando round trips por cada `DELETE` de tabla hija; y el repositorio mantenia metodos residuales que solo cubrian tests.
- **Por que:** Un lote de 500 cartas pasa de miles de sentencias a cientos de upserts y unas pocas sentencias agrupadas; eliminar superficie muerta reduce el mantenimiento sin tocar el contrato.
- **Alternativas descartadas:** Mantener los deletes por carta (cuello de botella en 100k cartas); usar JPA/Hibernate en el importador (D-024); borrar las variantes con `finish` usadas por add/remove; dejar los agregados solo para tests (ruido y cobertura falsa).
- **Consecuencias:** `CardImportIntegrationTest` ejecuta el camino agrupado; el fallback fila a fila sigue usando `upsert`. Los tests de agregados eliminados se retiran; `CardInDeckRepositoryExtendedTest` queda solo con `sumQuantitiesByDeckIds`. No hay cambios de esquema ni de API.
- **Revisar si:** el importador necesita lotes mayores, copia masiva (`COPY`) o paralelismo; o si aparece un consumidor real de los agregados eliminados.

### D-080 - Cola de revision paginada y UI de import alineada

- **Fecha:** 2026-12-15
- **Estado:** Aceptada e implementada
- **Decision:** `/reviews` pide `pending_review` en paginas de 20 con el componente `Pagination` (antes 100 fijas sin paginar), acotando el coste de validar resumenes por pagina. `DeckImportDialog` bloquea `replace` cuando el preview devuelve cualquier issue (no solo `summary.unresolved`) y actualiza los textos de aviso; `merge` sigue permitiendo aplicar lineas resueltas. El filtro de `Mis mazos` incluye `pending_review` (`all|draft|pending_review|published`).
- **Contexto:** La cola de revision pedia 100 resumenes y el backend evalua la validacion de cada mazo pendiente; el dialogo de importacion solo miraba `summary.unresolved` y dejaba pasar issues de composicion, mientras el servidor ya los rechaza en `replace` (D-076). El filtro de biblioteca ocultaba el estado `pending_review` aunque las traducciones y el backend ya lo soportaban.
- **Por que:** Paginar a 20 reduce el numero de validaciones por carga y elimina el techo invisible de 100; alinear la UI con `issues` evita intentos de reemplazo condenados a `400` y hace visible el motivo. `pending_review` en el filtro permite al dueño encontrar rapidamente lo enviado.
- **Alternativas descartadas:** Dejar 100 sin paginar (techo invisible y coste N+1); quitar los contadores de validacion del resumen (perdida de informacion util para el revisor); bloquear `replace` solo por `unresolved` (deja pasar issues de composicion); ocultar `pending_review` en la biblioteca (el dueno no ve sus envios).
- **Consecuencias:** La UI de importacion muestra el aviso de bloqueo para cualquier issue y el error de servidor actualizado; el test de `DeckPage` cubre un issue de composicion. La cola de revision tiene paginacion real; el coste por pagina queda acotado a 20 evaluaciones sin cambiar el endpoint. No hay cambios de API ni migraciones.
- **Revisar si:** la cola crece y conviene eliminar el N+1 del resumen (batch de validacion o contadores bajo demanda), o si el dueno necesita mas estados en el filtro.

### D-081 - Defensa en codigo de visibilidad, validacion agrupada y escrituras sin recargas

- **Fecha:** 2026-12-15
- **Estado:** Aceptada e implementada
- **Decision:** `DeckAccessPolicy.isPublic` y `DeckRepository.searchVisible` exigen `status = published` y `is_private = false`; un `published` privado se trata como oculto (404 para ajenos/anonimos) aunque `V21` siga siendo la defensa de base de datos. `GET /decks/summaries` con `status=pending_review` evalua la pagina con `DeckValidationService.evaluateAll`, agrupando filas, cartas, formatos, comandantes, legalidades y companions. Las escrituras usan una cabecera ligera para autorizar (`findHeader`), devuelven `DeckWithValidation` construido con las filas/cartas/comandantes ya cargadas y el controlador deja de llamar `validate(id)` tras escribir. `DeckImportService` devuelve la validacion junto al mazo actualizado. `docs/PRODUCTION_READINESS.md` y `docs/migration-preflight.sql` convierten los gates de `V16`/`V21`/`V22`/`V23` en comprobaciones de solo lectura verificables.
- **Contexto:** El perfil de test y bases antiguas podian tener `published` privado sin la constraint de `V21`; la cola de revision paginada seguia evaluando cada mazo con consultas separadas; y cada escritura recargaba el mazo completo para permisos y otra vez para validar. Los gates de migracion solo estaban en prosa.
- **Por que:** Defender la invariante tambien en Java evita fugas si falta la constraint o hay datos heredados. La evaluacion agrupada mantiene el contrato y los contadores de la cola con coste acotado por pagina. Reutilizar el contexto de lectura elimina consultas duplicadas sin cambiar DTOs, codigos de error ni reglas de negocio. Un preflight SQL explicito hace repetible la operacion pre-despliegue.
- **Alternativas descartadas:** Confiar solo en `V21` (no cubre testcontainers ni bases sin migrar); dejar el N+1 con 20 por pagina (el contrato permite 100 y crece linealmente); crear una capa de contexto/servicio nueva (mas superficie para el mismo trabajo); calcular contadores en todos los estados (cambio de producto distinto); editar `V16` o usar `baseline-on-migrate` (rompe inmutabilidad y oculta fallos).
- **Consecuencias:** Los tests de visibilidad cubren `published` privado; la evaluacion agrupada tiene tests unitarios y de conteo de consultas; las escrituras devuelven la misma respuesta y errores que antes con menos lecturas; el preflight no modifica datos y debe ejecutarse antes y despues de Flyway. No hay migraciones nuevas ni cambios de contrato.
- **Revisar si:** aparecen mas de dos formatos distintos en una pagina de revision, se necesita validar acompañantes en lote con una consulta multi-formato, o se quiere optimizar tambien el borrado y los listados completos.

### D-082 - Cierre de auditoria de tests: poda, concurrencia, cobertura frontend y E2E

- **Fecha:** 2026-12-16
- **Estado:** Aceptada e implementada
- **Decision:** Se podaron 109 metodos de test duplicados o acoplados a mocks en `DeckServiceImplTest`, `DeckControllerTest`, `CardControllerTest`, `AuthControllerTest`, `CardTagServiceImplTest`, `DeckFolderServiceImplTest`, `CollectionServiceImplTest` y `NotificationServiceImplTest`, se borraron `CollectionControllerTest`, `NotificationControllerTest`, `ImportLockTest` y `AuthRateLimitBucketCleanupTest` (sustituidos por integracion real) y se elimino `LENIENT`/`lenient()` de los tests de `setUp`. `DeckServiceH2IntegrationTest` pasa a `DeckServiceIntegrationTest`. Se anaden tests HTTP de portada/D-077, `commander_only`, paginacion con clamping, `notifications/read-all`, cola `pending_review`, CRUD de formatos/tags, estado `published+private` oculto, concurrencia real de refresh/rate-limit y preflight CORS; el smoke de Flyway cubre V1-V23 incluida la normalizacion de contexto de token de cambio de email. Frontend incorpora tests de `CardPage`, auth/cuenta, `AppShell`, `AppErrorBoundary`, rutas lazy y StrictMode; `DeckPage.test.tsx` se divide por areas sin selectores CSS ni `setTimeout(0)`. Vitest v8 fija suelos 76/70/67/79; JaCoCo sube a 99.2 % lineas / 97.3 % ramas. El smoke E2E usa Playwright en `e2e/` y un job informativo de CI.
- **Contexto:** La auditoria v2 detecto duplicacion vertical entre unitarios mockeados y HTTP/PostgreSQL, ausencia de pruebas de concurrencia y E2E, fixtures con `published+is_private`, huecos de portada/lectura de notificaciones/CRUD de referencia y tests frontend ausentes. Las cifras de la auditoria habian quedado desfasadas por D-076/D-077/V22/V23 y los tests anadidos despues.
- **Por que:** Probar cada comportamiento en su capa evita tests que pasan con el contrato roto, reduce mantenimiento y mantiene la cobertura. Los tests concurrentes usan transacciones y conexiones reales de PostgreSQL; los HTTP cubren binding, autorizacion y transiciones; los E2E detectan deriva real entre frontend y backend.
- **Alternativas descartadas:** Mantener los unitarios de controller que solo afirman mocks; mockear locks o rate-limit en los tests de concurrencia; anadir cabeceras visibles o selectores CSS para facilitar tests; ocultar fallos del E2E con reintentos; bajar los suelos de cobertura; editar V1-V23.
- **Consecuencias:** Backend completo verde con 1095 casos Surefire (877 en XML directo), JaCoCo 99.29 % lineas / 97.42 % ramas y suelo 0.992/0.973; frontend 201 tests y cobertura 76.31/70.29/67.91/79.38 %; smoke E2E verde contra backend+frontend reales. El job E2E es informativo porque requiere PostgreSQL, Mailpit, catalogo sembrado y bootstrap de admin; `E2E_ADMIN_PASSWORD` es obligatoria en local.
- **Revisar si:** el E2E pasa a bloqueante cuando el entorno de CI tenga catalogo/servicios estables, o si se amplian los umbrales de cobertura frontend con nuevos tests de paginas.

### D-083 - Companion en mazos: contrato, endpoint dedicado, validacion e importacion

- **Fecha:** 2026-12-16
- **Estado:** Aceptada e implementada
- **Decision:** `Deck` y `CompleteDeck` exponen `companion_card_id` nullable y de solo lectura; el campo ya existia como `decks.companion_card_id` desde `V1`, sin migracion nueva. `PUT /decks/{id}/companion` con `DeckCompanionRequest { card_id|null }` fija, cambia o quita el companion y responde `200 Deck`: permisos de escritura normales (oculto ajeno 404, publico ajeno 403, dueno/admin), carta inexistente `404 CARD_NOT_FOUND`, publicado `400 INVALID_DECK_COMPOSITION`, y pendiente vuelve a draft limpiando `submitted_at`/`reviewed_at`/`reviewed_by`/`review_note` sin tocar portada ni carpeta. `PUT /decks/{id}` ignora el campo y conserva siempre el companion; `POST /decks` tambien lo ignora por ser `readOnly`; `duplicate` copia el companion. El backend es generico para cualquier formato. Validacion: `COMPANION_RULE_VIOLATION` para carta inexistente, falta de keyword `Companion`/lista oficial, legalidad `banned`/`not_legal`, presencia en `main`/`sideboard` por `oracle_id` (o `card_id`), identidad de color fuera de los comandantes en Commander, y reglas de Lurrus, Obosh, Gyruda, Keruga, Kaheera, Jegantha, Umori, Yorion, Zirda y Lutri; Lutri esta prohibido en Commander y exige nombres unicos de instantaneos/conjuros en `main`; Yorion exige `min_deck_size + 20` y es ilegal si `max_deck_size` es menor (Commander exacto de 100). Sin fila de legalidad del companion se emite el warning existente `LEGALITY_UNKNOWN`. El companion no cuenta como fila, copia, tamano ni seccion; las legalidades y cartas de companions se siguen cargando por lotes en `evaluateAll`. Importacion: las cabeceras `Companion`/`Compañero` (case-insensitive) seleccionan el companion sin crear fila en `card_deck`; cantidad obligatoria 1 (`INVALID_QUANTITY`), una sola linea (`TOO_MANY_COMPANIONS` nuevo codigo estable), resolucion por nombre/cara/`(SET) collector` reutilizada (`CARD_NOT_FOUND`/`PRINTING_NOT_FOUND`). `merge` aplica un companion valido o conserva el existente si falta o no resuelve; `replace` fija el indicado o limpia al no haber seccion, y cualquier issue bloqueante mantiene el todo-o-nada (`IMPORT_HAS_UNRESOLVED`). `dry_run` ejecuta el mismo plan y devuelve el mismo resumen/issues sin persistir; `dry_run=false` devuelve `CompleteDeck` con el companion actualizado. `Companion` deja de ser `UNSUPPORTED_SECTION`.
- **Contexto:** `decks.companion_card_id` y `CompanionRules` existian desde `V1`/`V3`, pero el contrato no exponia el campo, `PUT /decks/{id}` podia limpiarlo, `duplicate` no lo copiaba y el importador rechazaba la seccion `Companion`. Faltaban comprobaciones de existencia, habilidad, legalidad, ausencia en el mazo, identidad de color, Lutri y la interaccion de Yorion con tamanos exactos; la validacion agrupada cargaba companions pero no sus legalidades.
- **Por que:** Un endpoint dedicado evita la ambiguedad entre campo omitido y `null` (mismo criterio que D-071), preservar el companion en ediciones y duplicados evita perdida silenciosa de datos, y reutilizar las reglas Java mantiene una sola definicion sin SQL. Centralizar las reglas en el diagnostico permite guardar borradores ilegales y bloquear solo la publicacion. Reutilizar la resolucion y el plan de importacion mantiene `merge`/`replace`/`dry_run` consistentes y el companion como seleccion, no como fila.
- **Alternativas descartadas:** aceptar `companion_card_id` en `PUT /decks/{id}` (ambiguo entre omitido y `null`); validar solo al fijar el companion y rechazar borradores ilegales (rompe el principio de guardar libre/publicar estricto); contar el companion como fila o sumarlo a copias/tamano (no es parte del mazo); permitir Yorion en Commander de 100 cartas (incumple el minimo de Yorion y el maximo exacto); romper el backend para formatos no Commander (el frontend decide donde mostrar el selector); usar `UNSUPPORTED_SECTION` para `Companion` (el importador ya debe preservar la seleccion).
- **Consecuencias:** No hay migracion ni cambio de entidad (la columna y `DeckEntity.companionCardId` ya existian). `PUT /decks/{id}` conserva el companion aunque el cliente lo envie; `POST /decks` lo ignora; cambiar companion es una edicion que resetea revision y los publicados son inmutables. `Companion`/`Compañero` deja de usar `UNSUPPORTED_SECTION` y se anade `TOO_MANY_COMPANIONS` al contrato de issues de importacion. La respuesta de importacion aplicada expone `companion_card_id`. Los tests cubren endpoint HTTP/permisos/transiciones/duplicado, reglas de los diez companions con PostgreSQL, importacion `merge`/`replace`/`dry_run` y preservacion en `PUT`. `D-075` queda ampliada en su nota de futuro "soporte de companion" y la frase de D-071/D-072 sobre ediciones se alinea aqui para el companion; el frontend anadira el selector y la exportacion en una tarea posterior usando `CompleteDeck.companion_card_id`.
- **Revisar si:** se quiere restringir companion por formato en backend, copiar el companion al duplicar con otro id, soportar companions adicionales futuros, cambiar la regla de Yorion para formatos con `max_deck_size`, o permitir editar mazos publicados mediante nueva revision.
### D-084 - Companion visible y limitado a formatos donde es legal

- **Fecha:** 2026-12-16
- **Estado:** Aceptada e implementada
- **Decision:** El selector Companion deja de depender de Commander y sale del menu de tres puntos: en mazos editables es un desplegable propio dentro de la barra de "Anadir cartas" con la opcion "Sin companero" y las cartas Companion legales del formato ya cargadas, cada una con miniatura, tipo y coste de mana como en los resultados del buscador; al elegir se guarda directo via `PUT /decks/{id}/companion`. El chip de solo lectura queda en las acciones de la ficha para mazos no editables o para quitar un companion guardado en un formato que ya no lo permite. La lista se centraliza en `frontend/src/utils/companionFormats.ts`: Commander, Modern, Legacy, Vintage, Pioneer, Historic, Timeless, Brawl y Casual. Standard y Pauper no lo muestran porque no tienen ninguna carta con Companion actualmente legal; el resto de formatos no listados tampoco. En formatos con `tracks_legality=true` el buscador envia `format_id` para excluir cartas prohibidas (por ejemplo Lurrus/Jegantha/Yorion en Modern o Lurrus/Zirda en Legacy); en Casual no envia filtro porque no tiene filas de legalidad. Lutri se sigue ocultando como companion en Commander y Yorion/reglas de deck siguen saliendo como `COMPANION_RULE_VIOLATION`. Si un mazo ya tiene un companion guardado en un formato no permitido, el panel se muestra solo para poder quitarlo.
- **Contexto:** D-083 dejo el backend generico para todos los formatos, pero el primer frontend lo limito a Commander y escondio las acciones en el menu de tres puntos, haciendo la funcion dificil de descubrir y ausente en formatos como Modern, Legacy o Vintage. La investigacion de reglas/legalidad (Wizards Banned & Restricted, Comprehensive Rules 702.139, Scryfall y resumenes de formatos de diciembre de 2026) confirma que Standard no tiene companions legales tras rotar Ikoria, Pauper no los admite por rareza y Commander tiene prohibiciones especificas (Lutri solo como companion; Yorion no puede cumplir su condicion en 100 cartas).
- **Por que:** Mostrar controles solo donde la mecanica puede usarse evita botones que no llevan a ninguna carta o que siempre generan un error de legalidad; sacarlo del menu lo hace descubrible. Mantener un allowlist por nombre de formato es simple y explicito hasta que se anadan formatos nuevos al catalogo.
- **Alternativas descartadas:** mostrar Companion en todos los formatos (Standard/Pauper no tienen cartas legales); decidir solo con `tracks_legality` (Casual no tiene legalidades y Commander necesita reglas propias); esconder el panel cuando hay un companion guardado en un formato no permitido (dejaria al usuario sin forma de quitarlo); depender solo de la legalidad de cartas disponibles en el catalogo (coste extra y cambia con cada importacion).
- **Consecuencias:** El panel aparece en Commander, Modern, Legacy, Vintage y Casual, y en formatos Arena futuros si se anaden con esos nombres. Standard y Pauper quedan sin control. Los tests cubren los formatos permitidos, Standard/Pauper ocultos, Casual sin filtro de legalidad y la limpieza de un companion almacenado en formato no permitido.
- **Revisar si:** se anaden Pioneer u otros formatos Arena al catalogo, cambia la legalidad de las cartas Companion (por ejemplo una reimpresion en Standard o un comun en Pauper) o aparece un formato nuevo con reglas propias.

### D-085 - Consistencia visual entre paginas: etiquetas, paneles y anchos

- **Fecha:** 2026-12-17
- **Estado:** Aceptada e implementada
- **Decision:** Los labels de campos y filtros usan el mismo estilo en todas las paginas (sentence case, 0.8rem, peso 650, color muted, sin tracking); se elimina la excepcion serif del panel de filtros de Explorar. Se retiran los titulos visibles de panel (Añadir cartas, Perfil, Seguridad, Idioma y tema, Sesion, Filtros y Notificaciones) manteniendo encabezados `sr-only` para accesibilidad. Los encabezados de seccion de contenido (COMANDANTE, LEGALIDADES, IMPRESIONES) se conservan. Se mantiene la regla de enlaces (cian para contenido/cartas, dorado para navegacion/acciones) y los anchos por tipo de pagina (catalogo/biblioteca anchos, ficha de mazo 72rem centrada, cuenta 900px, auth 460px), con el panel de filtros de Coleccion en rejilla 4x2 en escritorio.
- **Contexto:** La revision visual por paginas detecto tres lenguajes para labels de formulario, titulos de panel redundantes y un panel de filtros de Coleccion desequilibrado.
- **Por que:** Un solo tratamiento de labels y la ausencia de titulos decorativos reducen ruido y hacen que la jerarquia la marquen los campos y acciones, no el chrome. Los encabezados sr-only mantienen la estructura para tecnologia asistiva.
- **Revisar si:** se anaden nuevas paginas o componentes de panel; cualquier titulo visible nuevo debe justificarse como contenido, no como decoracion.

### D-086 - Identidad visual, logo y rediseno de interfaz: fase aparcada

- **Fecha:** 2026-12-17
- **Estado:** Aceptada y aparcada (no se implementa ahora)
- **Decision:** Aparcar la fase de identidad visual (logo, paleta, tipografia, tono, rediseno y reduccion de ruido visual) hasta que el usuario termine todas las funcionalidades web que quiere. Mientras tanto solo se aceptan correcciones funcionales, accesibilidad, bugs y consistencia de bajo riesgo (D-084/D-085); no se invierte en explorar temas, redisenar componentes ni definir logo. La base actual (Obsidiana y oro, serif Fraunces, tarjetas/pills, glow) se conserva como provisional, y "Sistema de diseno" sigue siendo solo una ruta DEV.
- **Contexto:** Revision UX del 2026-12-17: la interfaz es coherente, accesible y funcional, pero se percibe como plantilla generica "IA/dashboard oscuro dorado", sin identidad ni logo propios. El usuario viene de backend (3 anos de experiencia) y no quiere decidir estilo o identidad ahora; prefiere priorizar funcionalidad.
- **Por que:** Disenar logo/identidad antes de cerrar el producto obliga a rehacer dos veces y exige decisiones de posicionamiento y referencias que pueden esperar. El valor actual esta en los flujos y el modelo; la estetica puede abordarse despues en una pasada dedicada.
- **Alternativas descartadas:** disenar tema/logo ahora sin brief; redisenar la UI en cada feature; eliminar el tema oscuro actual (romperia consistencia sin direccion).
- **Consecuencias:** Las nuevas features usan los primitivos y reglas actuales (labels sentence case, sin titulos de panel, anchos por tipo de pagina, enlaces semanticos) sin explorar estetica nueva. Al retomar: definir 3 adjetivos de producto, referencias/anti-referencias, brief de identidad, logo/wordmark, paleta/tipografia y auditar ruido visual (glows, bordes, badges/pills, mayusculas); validar a 1440 y movil.
- **Revisar si:** el usuario termina las funcionalidades pendientes y abre la fase de identidad, o si un lanzamiento publico exige una marca minima.

### D-087 - Filtros de mazos en servidor y validacion agregada en resumenes

- **Fecha:** 2026-12-17
- **Estado:** Aceptada e implementada (backend; consumo frontend pendiente de sesion dedicada)
- **Decision:** `GET /decks` y `GET /decks/summaries` aceptan `name` (subcadena literal case-insensitive; `%`, `_` y `\` se escapan con `SqlLikePattern`), `has_issues` (`true` exige al menos un error o warning; `false` exige ninguno) y `validation_status` (`legal|illegal|unknown`, sin distinguir mayusculas); los filtros se combinan con `user_id`, `format` y `status` y no son autorizacion. `GET /decks/summaries` acepta `include_validation=true` y expone `error_count`, `warning_count` y el nuevo `validation_status` nullable en `DeckSummary` para toda la pagina, sea cual sea su estado; las colas `pending_review` siguen rellenandolos sin flag. Si hay filtro de validacion, el servicio obtiene el conjunto visible, ejecuta un unico `DeckValidationService.evaluateAll` en lote, filtra en memoria y pagina despues (sin `evaluate(id)` por mazo); sin filtros de validacion se conserva el flujo y el coste previos. Un `validation_status` invalido responde `400 INVALID_DECK_COMPOSITION`. No hay migracion ni cambio de esquema. La UI de `F-DECKS-FILTERS` se entrega como prompt a una sesion exclusiva de frontend; este cambio no toca `frontend/`.
- **Contexto:** el frontend de Mis mazos traia todas las paginas de `/decks` y filtraba nombre/estado en cliente; la validacion de resumenes solo se calculaba para `pending_review`, asi que un filtro "Con avisos" fuera de la revision no era fiable. El contrato backend no ofrecia `name`, `has_issues` ni `validation_status` en el listado.
- **Por que:** filtrar y paginar en servidor evita traer toda la biblioteca cuando crece y permite exponer avisos reales fuera de la cola de revision. Reutilizar `evaluateAll` mantiene el coste acotado por formatos en vez de por mazos y conserva la regla de una sola definicion de validacion en Java. Mantener `name` literal evita que caracteres comodin alteren busquedas.
- **Alternativas descartadas:** filtrar validacion despues de paginar (total_count y paginas incorrectos); calcular validacion por mazo con `evaluate(id)` (N+1); duplicar reglas de validacion en SQL; cambiar `GET /decks/summaries` para calcular siempre la validacion (coste innecesario en listados amplios); exponer un endpoint nuevo de filtros (rompe el contrato existente).
- **Consecuencias:** `DeckSummary` anade `validation_status` nullable y los contadores pueden venir informados fuera de `pending_review` cuando se piden o filtran; `GET /decks` y `/decks/summaries` aceptan los tres filtros nuevos con los mismos permisos, visibilidad, clamping y `page_info`. Sin filtros de validacion no hay consultas adicionales. Los tests cubren nombre literal/escapes, validacion en lote, paginacion, combinaciones, `include_validation`, permisos y conteo de consultas acotado; JaCoCo sigue por encima del suelo. El frontend tiene prompt de continuacion para `F-DECKS-FILTERS`.
- **Revisar si:** el catalogo publico crece hasta que evaluar todos los mazos visibles con filtro de validacion sea caro, se necesita ordenar por severidad/avisos en SQL, o se anaden mas filtros de biblioteca (por ejemplo `folder_id` o conteos).

### D-088 - F-DECKS-FILTERS: filtros de Mis mazos y validacion en tarjetas

- **Fecha:** 2026-12-17
- **Estado:** Aceptada e implementada
- **Decision:** `Mis mazos` consume `GET /decks/summaries` con `name`, `status`, `has_issues` e `include_validation=true`. La busqueda por nombre usa debounce de 250 ms y cada cambio de filtro usa una query key propia; no se muestran resultados obsoletos. Se mantiene una consulta separada sin filtros para carpetas, contadores y portadas, porque el contrato no incluye filtro por carpeta; solo el filtro por carpeta actual se aplica en cliente. Se anade un boton accesible `Con avisos`/`With issues` con `aria-pressed`, incluido en `hasFilters` y en `Limpiar filtros`. Las tarjetas muestran `validation_status` y, solo si llegan como numeros positivos, `error_count`/`warning_count` con palabra y numero; los `null` no se convierten en cero ni generan texto de avisos. El API cliente envia los parametros snake_case y `listAllDeckSummaries` reenvia los filtros en todas las paginas.
- **Contexto:** `B-DECK-FILTERS` (D-087) ya exponia `name`/`has_issues`/`validation_status`/`include_validation` y validacion agregada; el frontend filtraba nombre/estado en cliente y no mostraba validacion fuera de `pending_review`.
- **Por que:** Filtrar en servidor mantiene la biblioteca correcta cuando crece y evita duplicar reglas; `include_validation=true` permite avisos honestos en tarjetas; la consulta de biblioteca separada conserva carpetas/portadas.
- **Alternativas descartadas:** filtrar en cliente sobre todas las paginas (descartado por el contrato nuevo); pedir validacion solo al abrir el detalle (no mostraria avisos en la biblioteca); convertir `null` en 0 (mostraria avisos falsos); ocultar carpetas mientras hay filtros.
- **Consecuencias:** Tests de contrato y de pagina cubren parametros, debounce, limpieza, carpetas sin filtros, validacion con numeros y `null`; cobertura frontend sigue sobre los suelos. Pareja `F-DECKS-FILTERS` ↔ `B-DECK-FILTERS` en Hecho/Hecho.
- **Revisar si:** se anade filtro por carpeta al contrato de resumenes, se quiere mostrar `validation_status` tambien en la cola de revision con otro diseno, o cambia el formato de contadores.

### D-089 - Bordes de coleccion: busqueda literal, filtros validados y `updated_at` UTC

- **Fecha:** 2026-12-17
- **Estado:** Aceptada e implementada (backend; `F-COLLECTION-EDGES` pendiente de sesion frontend)
- **Decision:** `GET /collection` mantiene `search` como subcadena literal case-insensitive sobre `cards.card_name`, escapando `%`, `_` y `\` con `SqlLikePattern`; los filtros/parametros `rarity`, `set` (debe existir, case-insensitive), `finish`, `condition`, `language`, `sort` y `direction` se validan y normalizan (trim/minusculas) y un valor invalido responde `400 INVALID_COLLECTION_DATA` con el sobre estandar y `Cache-Control: no-store`. `CollectionEntryEntity.updatedAt` y `CollectionEntry.updatedAt` pasan a `OffsetDateTime`; la columna `collection_entries.updated_at` sigue siendo `TIMESTAMPTZ` (sin migracion nueva) y Hibernate toma el valor generado por la BD (`@Generated` INSERT/UPDATE, trigger `set_updated_at`). El mapper normaliza el instante a UTC y una mixin de Jackson serializa `updated_at` como `YYYY-MM-DDTHH:mm:ss[.S]Z` (ISO-8601 con `Z`) en `GET`, `POST` y `PUT`; la semantica documentada es UTC. `created_at` no cambia de tipo.
- **Contexto:** la auditoria de `B-COLLECTION-EDGES` comprobo que el escape y la validacion de filtros ya existian en servicio/repositorio, pero faltaba cubrir nombres que contienen comodines, errores de todos los filtros con envelope estandar y la zona horaria de `updated_at`, que el DTO generaba como `LocalDateTime` sin offset (`frontend/PLAN.md` lo declaraba como arista pendiente). El contrato OpenAPI ya declaraba `updated_at` como `date-time`; no se anadio ningun campo nuevo.
- **Por que:** PostgreSQL ya guarda `TIMESTAMPTZ`; usar `OffsetDateTime` evita perder el instante al leer/escribir y el mixin de Jackson evita editar clases generadas. Serializar en UTC con `Z` hace que `Date.parse`/`new Date()` en el frontend sea inequivoco sin cambiar el contrato existente. Reutilizar el escape y la validacion existentes evita duplicar logica y mantiene compatibilidad con las llamadas actuales.
- **Alternativas descartadas:** cambiar `updated_at` a `string` en OpenAPI (rompe el tipo `date-time` existente); cambiar el tipo de columna o migrar datos (innecesario: ya es `TIMESTAMPTZ`); convertir todas las fechas del proyecto a `OffsetDateTime` (fuera de alcance y rompe otros DTOs); validar filtros solo en SQL (errores inconsistentes); reescribir el escape ya existente.
- **Consecuencias:** `GET`/`POST`/`PUT` de coleccion devuelven `updated_at` con `Z` y el mismo formato; `sort=updated_at`, identidad de filas, 9999, paginacion, permisos y `Cache-Control: no-store` no cambian. Los errores de filtros incluyen `success`, `error`, `message`, `status`, `path` y `timestamp`. Los tests de integracion cubren comodines `%`/`_`/`\`, normalizacion, combinacion con paginacion, envelope de error y UTC en las tres respuestas; `F-COLLECTION-EDGES` sigue pendiente para la sesion frontend.
- **Revisar si:** se anade un tipo global de fecha con offset para todos los DTOs, se requiere otro formato/precision de fecha, o se anaden filtros/ordenaciones nuevas en coleccion.

### D-094 - F-PRIVATE-LINKS: enlaces privados, vista compartida e importacion por URL

- **Fecha:** 2026-12-18
- **Estado:** Aceptada e implementada
- **Decision:** El dueno del mazo crea, lista y revoca enlaces privados desde el menu de la ficha (`POST/GET/DELETE /decks/{id}/share-links`); la UI muestra la URL solo al crearla, con copia al portapapeles y aviso de que no se puede recuperar, y refresca la lista de metadatos sin tokens. Se anade la ruta publica `/shared/decks/:token` que consume `GET /shared/decks/{token}` y renderiza una vista saneada de solo lectura con `DeckBody`, diagnostico, estadisticas y lista/mosaico; los errores 404 usan un mensaje generico. Con sesion, «Importar copia» llama `POST /shared/decks/{token}/copy`, invalida la biblioteca y navega al borrador nuevo; sin sesion pide iniciar sesion. `DeckImportDialog` permite origen texto o enlace de Archidekt mediante `POST /decks/{id}/import-url` (preview/dry-run/If-Match); si llega `IMPORT_URL_UNSUPPORTED` ofrece «Usar lista de texto» como fallback y nunca scrapea Moxfield/ManaBox. Los codigos de error nuevos se traducen en ES/EN.
- **Contexto:** `B-PRIVATE-LINKS` (D-092) cerro el contrato backend de tokens CSPRNG con hash SHA-256, vista saneada, copia privada version 1 e import-url con allowlist/SSRF/rate limit; el frontend solo tenia el importador de texto y el enlace publico de mazos publicados.
- **Por que:** los tokens solo se muestran una vez y el listado nunca expone secretos; la vista compartida reutiliza el render de solo lectura sin habilitar controles de edicion; el fallback explicito a texto evita scraping fragil y deja claro que fuentes estan soportadas; `If-Match` en import real mantiene el control de version del editor.
- **Alternativas descartadas:** construir la URL privada en cliente (el backend centraliza base URL y hash); mostrar tokens en listados (filtra secreto); renderizar `CompleteDeck` publico directamente (expondria campos privados); scrapear Moxfield/ManaBox en backend (fragil y fuera de alcance); hacer fallback automatico a texto sin avisar (el usuario no sabria por que no funciono el enlace).
- **Consecuencias:** nuevos componentes `DeckShareDialog` y `SharedDeckPage`, ampliacion de `DeckImportDialog` y de `api/decks.ts`; tests de contrato, dialogo, pagina compartida e import-url/fallback; `frontend/PLAN.md` y `docs/PLAN_PAIRS.md` actualizados. Pareja `F-PRIVATE-LINKS` ↔ `B-PRIVATE-LINKS` en Hecho/Hecho (D-092 backend, D-094 frontend).
- **Revisar si:** se anaden mas fuentes externas ademas de Archidekt, se quiere renombrar la copia al importarla, o se decide compartir enlaces privados tambien desde mazos publicados.

### D-092 - F-EDITOR-OPS: move atomico, cantidad absoluta y conflicto de version en el editor

- **Fecha:** 2026-12-18
- **Estado:** Aceptada e implementada
- **Decision:** El editor de mazos consume `POST /decks/{id}/cards/move` para mover una fila de seccion en una llamada (misma identidad de acabado), `PUT /decks/{id}/cards/{card_id}?section=&finish=` para fijar la cantidad absoluta 1..9999 y `DELETE` solo cuando la cantidad baja de 1. Las escrituras de mazo del cliente envian `If-Match` manualmente con la `version` actual (`api/decks.ts`), encadenando la version devuelta por cada respuesta cuando un flujo hace varias escrituras (metadatos -> carpeta -> portada en `DeckEditDialog`, alta de comandantes y actualizacion en `CommanderPickerDialog`, import real en `DeckImportDialog`). `import dry_run` no envia `If-Match`. Si cualquier escritura responde `409 STALE_DECK_VERSION`, se muestra el mensaje traducido y la ficha ofrece «Recargar mazo» para refrescar la version antes de seguir; los dialogos muestran el aviso traducido sin sobrescribir.
- **Contexto:** `B-EDITOR-OPS` (D-091) exponia el contrato; el frontend movia con `remove` + `add` y rollback cliente, cambiaba cantidades por delta y no enviaba version, por lo que dos pestanas podian pisarse en silencio.
- **Por que:** el movimiento atomico elimina estados intermedios y rollbacks; la cantidad absoluta evita derivas por deltas concurrentes; `If-Match` + `version` convierte una escritura obsoleta en un conflicto visible y recuperable en lugar de perdida silenciosa.
- **Alternativas descartadas:** seguir moviendo con dos llamadas (no atomico); mantener stepper por delta (deriva con concurrencia); enviar `If-Match: *` o omitirlo siempre (pierde la proteccion); reintentar automaticamente un 409 (pisaria el cambio ajeno); recargar automaticamente la ficha tras el conflicto (descarta contexto sin avisar).
- **Consecuencias:** el API cliente acepta `version` opcional y envia `If-Match` en `updateDeck`, cartas, move, cantidad, companion, portada, carpeta, import, submit/review/unpublish y delete; los tests de contrato cubren rutas/cuerpos/cabeceras y los de pagina cubren move, cantidad absoluta, encadenado de version y conflicto 409 con recarga. `F-EDITOR-OPS` y `B-EDITOR-OPS` quedan en Hecho/Hecho. La deuda de mover con dos llamadas desaparece.
- **Revisar si:** se anade `ETag` HTTP ademas de `version` en el cuerpo, se quiere edicion optimista local mas alla de la ficha, o se necesita exponer version en `DeckSummary` para escrituras desde la biblioteca.

### D-093 - Move de carta: borrado de la fila origen con JPQL

- **Fecha:** 2026-12-18
- **Estado:** Aceptada e implementada
- **Decision:** Al mover una fila completa en `POST /decks/{id}/cards/move`, la fila origen se elimina con la consulta JPQL `deleteByDeckIdAndCardIdAndSectionAndFinish`, la misma via que usa `DELETE /decks/{id}/cards/{card_id}`, en lugar de `delete(entity)`.
- **Contexto:** durante la verificacion real de `F-EDITOR-OPS` contra PostgreSQL, el endpoint devolvia y dejaba persistidas a la vez la fila origen y la destino al mover una fila completa; los tests de integracion transaccionales no detectaban la duplicacion porque el test solo comprobaba el `row` esperado. El borrado por entidad quedaba interferido por la coleccion `DeckEntity.cards` con `cascade=ALL/orphanRemoval` al construir la respuesta.
- **Por que:** el borrado JPQL se ejecuta como statement directo, no depende del estado de la coleccion JPA y mantiene atomica la operacion: o se mueve la cantidad completa o no queda copia en origen.
- **Alternativas descartadas:** mantener `delete(entity)` y hacer `flush/clear` manual (fragil y dependiente del contexto de persistencia); borrar la coleccion entera y recrearla (perderia `added_at` y peticiones concurrentes); resolverlo en frontend con una segunda llamada (rompe la atomicidad prometida).
- **Consecuencias:** el move total deja solo la fila destino, conserva `added_at` y `version` incrementa una vez; el test HTTP comprueba `deck_contents.length()`; el test unitario verifica el borrado JPQL y que no se llama `delete(entity)`. El backend y el frontend quedan alineados con el contrato de D-091.
- **Revisar si:** se cambia el mapeo de `DeckEntity.cards` o se opta por otra estrategia de persistencia para las filas.

### D-090 - F-COLLECTION-EDGES: errores de filtro y `updated_at` en Mi coleccion

- **Fecha:** 2026-12-17
- **Estado:** Aceptada e implementada
- **Decision:** `Mi coleccion` mantiene los parametros de filtro tal cual (`search` con `%`, `_` y `\` viaja codificado por el cliente OpenAPI; sin recortes adicionales de comodines). Los codigos de error de coleccion (`INVALID_COLLECTION_DATA`, `COLLECTION_QUANTITY_LIMIT`, `COLLECTION_ENTRY_NOT_FOUND`) pasan a `errors.*` en ES/EN, de modo que `useErrorMessage` los traduce en filtros, mutaciones y alta. Cuando la consulta falla con `INVALID_COLLECTION_DATA` y hay filtros activos, la UI muestra el error traducido y `Limpiar filtros` en lugar de reintentar la misma consulta; nunca cae al estado vacio. Cada fila muestra `updated_at` como `<time datetime>` con el valor UTC original y el texto formateado en hora local del navegador mediante `formatDate`.
- **Contexto:** `B-COLLECTION-EDGES` (D-089) cerro el escape literal, la validacion `400` y la serializacion UTC con `Z`; el frontend enviaba los filtros correctamente pero traducia los codigos de coleccion como error generico, reintentaba filtros invalidos y no mostraba la fecha actualizada.
- **Por que:** mostrar el codigo traducido y ofrecer limpiar filtros evita un callejon sin salida cuando un set no existe; separar error de vacio cumple la aceptacion de la pantalla; usar `<time datetime>` y `formatDate` conserva el instante UTC y lo presenta en la zona del usuario sin ambiguedad.
- **Alternativas descartadas:** reintentar automaticamente un `400` (siempre falla); mostrar el mensaje del servidor sin traducir (no es i18n); ocultar `updated_at` o mostrarlo como cadena UTC cruda (peor lectura y sin semantica de tiempo); validar `set` en cliente con una lista fija (el backend es la fuente).
- **Consecuencias:** tests de contrato cubren todos los parametros de `listCollection` y comodines; tests de pagina cubren busqueda `50%_\`, error `INVALID_COLLECTION_DATA` con limpieza, mensaje `COLLECTION_QUANTITY_LIMIT` y `<time datetime>` con `Z`. `F-COLLECTION-EDGES` y `B-COLLECTION-EDGES` quedan en Hecho/Hecho. Cobertura y build verdes.
- **Revisar si:** se anade filtro por carpeta/set validado en cliente, se decide otro formato de fecha o se quiere mostrar `updated_at` tambien en la ficha de carta o alta.

### D-091 - Operaciones atomicas de editor y versionado optimista de mazos

- **Fecha:** 2026-12-18
- **Estado:** Aceptada e implementada (backend; `F-EDITOR-OPS` pendiente de sesion frontend)
- **Decision:** `POST /decks/{id}/cards/move` acepta `DeckCardMoveRequest { card_id, from_section, from_finish?, to_section, to_finish?, quantity? }` y mueve toda la fila (si `quantity` se omite) o esa cantidad a `(to_section, to_finish)` en una sola transaccion: fusiona en destino, borra el origen si queda vacio, limita cada fila a 9999, conserva `added_at` de las filas implicadas y no toca companion, portada, carpeta, comandantes ni otras filas. Misma identidad origen/destino devuelve `400 INVALID_DECK_COMPOSITION` (no es no-op). `PUT /decks/{id}/cards/{card_id}?section=&finish=` acepta `DeckCardQuantityRequest { quantity }` y fija la cantidad absoluta 1..9999; `DELETE` sigue siendo la unica via de borrado. Ambas rutas reutilizan `DeckValidationService.checkCopyLimit` para el limite por `oracle_id`, sumando acabados y `main` + `sideboard` e ignorando `maybeboard`, y responden `400 DUPLICATE_CARD_LIMIT_EXCEEDED` si se supera. `V24__deck_version.sql` anade `decks.version BIGINT NOT NULL DEFAULT 1` con `CHECK (version > 0)`. `Deck` y `CompleteDeck` exponen `version` de solo lectura, entero positivo que empieza en 1 y se incrementa exactamente una vez por cada escritura exitosa del mazo (`create` y `duplicate` arrancan en 1; fallos, lecturas y `dry_run` no la incrementan). Todas las escrituras de mazo aceptan `If-Match` opcional con la version en crudo, entre comillas, debil `W/"n"` o `*`; si no coincide responden `409 STALE_DECK_VERSION` sin escribir ni incrementar la version, y un valor invalido devuelve `400 INVALID_DECK_COMPOSITION`. El servicio carga el mazo con lock pesimista (`DeckRepository.findByIdForUpdate`) y compara la version dentro de la transaccion. Omitir `If-Match` mantiene compatibilidad last-write-wins; `import` con `dry_run=true` ignora la cabecera. Publicado sigue read-only; `pending_review` vuelve a `draft` limpiando revision en edits de contenido (mover carpeta conserva el estado).
- **Contexto:** el frontend movia cartas con `remove` + `add` y rollback en cliente, cambiaba cantidades por delta y podia pisar cambios de otra pestana con `PUT` sin deteccion. `B-EDITOR-OPS` era la pareja pendiente de `F-EDITOR-OPS`.
- **Por que:** una operacion de movimiento en el servidor evita estados intermedios y rollbacks fragiles; la cantidad absoluta evita derivas por deltas concurrentes; un contador de version mas `If-Match` opcional da conflicto explicito sin romper clientes existentes. Reutilizar `checkCopyLimit` mantiene una unica definicion de la politica de copias en Java (sin duplicarla en SQL), y el lock de fila hace que dos escrituras concurrentes con la misma version serialicen y solo una gane.
- **Alternativas descartadas:** mover con dos llamadas compensadas en cliente (no es atomico ni fiable); aceptar 0 en `PUT` como borrado (se mantiene `DELETE` como unica via); devolver no-op silencioso al mover a la misma fila (oculta errores de la UI); `@Version` JPA con `OptimisticLockException` (mapeo y control de codigos menos directos; se opta por lock pesimista + version explicita); exigir `If-Match` siempre (rompe clientes actuales y el plan lo permitia opcional); duplicar limites de copias en SQL (rompe ADR-007/D-002); devolver `ETag` obligatorio en cabecera (el contrato expone `version` en el cuerpo y acepta `If-Match`; la UI puede enviar la version directamente).
- **Consecuencias:** `V24` es la primera migracion nueva desde V23; bases existentes arrancan con `version = 1`. Los endpoints nuevos devuelven `200 Deck` con `version` actualizada y errores 400/404/409 con sobre estandar. `409 STALE_DECK_VERSION` se anade al contrato y al `GlobalExceptionHandler`. Los tests cubren unitarios de servicio/controlador/validador/mapper/handler, integracion HTTP/PostgreSQL de move/cantidad/limites/permisos/estado/version en cada escritura/import dry-run/duplicado, concurrencia real con dos hilos, `SchemaValidationIntegrationTest` y smoke Flyway V1-V24. `F-EDITOR-OPS` queda pendiente para consumir el contrato en frontend.
- **Revisar si:** el frontend necesita un `ETag` HTTP ademas de `version`, se quiere permitir `If-Match` tambien en `duplicate`/`create`, o se decide relajar el limite de copias para editar borradores que ya estaban por encima del limite.

### D-092 - Enlaces privados de mazo e importacion externa segura

- **Fecha:** 2026-12-18
- **Estado:** Aceptada e implementada (backend; `F-PRIVATE-LINKS` pendiente de sesion frontend post-MVP)
- **Decision:** Se implementa la Fase 19 backend con `V25__deck_share_links.sql` (`deck_share_links`: `deck_id` FK cascade, `token_hash` SHA-256 unico, `created_by`, `created_at`, `expires_at`, `revoked_at`, `revoked_by`, checks de expiracion/revocacion). `POST /decks/{id}/share-links` (dueno/admin con las reglas de escritura existentes, tambien sobre `draft`/`pending_review`/`published`) crea un token CSPRNG URL-safe de 32 bytes, guarda solo su SHA-256 y devuelve `{ id, token, url, created_at, expires_at }` una sola vez; `expires_in_days` es opcional (default 30, maximo configurable 365; fuera de rango `400 INVALID_SHARE_LINK_DATA`). `GET /decks/{id}/share-links` lista solo metadatos (incluidos revocados/caducados con `active`) sin token ni URL; `DELETE /decks/{id}/share-links/{link_id}` revoca de forma idempotente (`204`; ausente/ajeno `404 SHARE_LINK_NOT_FOUND`). `url` se forma con `app.private-links.share-base-url` o, si se omite, `APP_PUBLIC_URL + /shared/decks`; `Cache-Control: no-store` en todas las respuestas de enlaces/vista/copia. `GET /shared/decks/{token}` es la unica ruta publica nueva (sin bearer): devuelve un `SharedDeck` saneado y de solo lectura con nombre, descripcion, torneo, formato/id/nombre, username publico, portada, comandantes, companion, tableros `SharedCard` (incluidos acabados) y diagnostico sin `deck_content_id`; excluye `user_id`, `folder_id`, `share_url`, `version`, estado/revision, ids internos y datos privados, y siempre responde `404 SHARE_LINK_NOT_FOUND` para token invalido/caducado/revocado/manipulado o mazo inexistente. `POST /shared/decks/{token}/copy` requiere bearer y crea un mazo nuevo privado `draft` del llamante con `version = 1`, `parent_deck_id` = origen, copiando formato/descripcion/torneo/cartas/comandantes/companion/portada manual (sin carpeta, `share_url` ni enlaces) sin modificar el origen; nombre opcional `{ deck_name? }` y `201 Deck`. `POST /decks/{id}/import-url` acepta `{ url, mode, dry_run? }` e `If-Match` opcional, aplica auth/version/publicado/pending igual que `/import` y solo hace fetch de URLs `https` allowlisted (`app.private-links.import.allowed-hosts`, default `archidekt.com`/`www.archidekt.com`), sin credenciales y puerto 443, resolviendo DNS a IPs exclusivamente publicas (bloquea loopback, privadas, link-local/metadatos, CGNAT, documentacion, multicast, IPv6 local y mapeadas), revalidando cada redireccion con limite configurable (default 3), timeouts de conexion/lectura (3s/5s) y tamano maximo (1 MB). El adaptador Archidekt transforma `/decks/{id}` o `/api/decks/{id}` (main/sideboard/commander/companion/maybeboard, cantidades, impresiones y acabados) al texto canonico y reutiliza el pipeline existente; Moxfield/ManaBox y URLs no soportadas devuelven `400 IMPORT_URL_UNSUPPORTED` sin scrapear ni fetch, con fallback a pegar la lista en el importador de texto. Codigos 400 estables nuevos: `INVALID_IMPORT_URL`, `IMPORT_URL_UNSUPPORTED`, `IMPORT_URL_FETCH_FAILED`, `IMPORT_URL_TOO_LARGE`, `IMPORT_URL_INVALID_CONTENT`, ademas de `SHARE_LINK_NOT_FOUND`/`INVALID_SHARE_LINK_DATA`. Rate limit PostgreSQL/HMAC existente extendido a todos los endpoints nuevos por IP (create 20/h, list 60/h, revoke 30/h, shared read 120/5m, shared copy 20/h, import-url 20/h) sin token/URL en bucket key ni tags de metricas. `decks.share_url` legado no se toca.
- **Contexto:** Fase 19 del plan de implementacion: hacia falta compartir borradores/pendientes sin abrirlos en publico, importar una copia independiente y traer mazos de Archidekt sin scraping fragil, con proteccion SSRF y sin exponer secretos.
- **Por que:** guardar solo el hash SHA-256 limita el dano de una lectura de BD o logs; devolver el token una sola vez y separar la vista saneada del `CompleteDeck` evita fugas de `user_id`/`folder_id`/`share_url`/revision; la copia por `DeckService.copySharedWithValidation` reutiliza el alta/versionado y preserva la portada manual; el adaptador Archidekt produce texto canonico y deja que el pipeline Java existente mantenga una unica politica de validacion/copias/companion; validar allowlist+DNS+redirecciones en cada salto y usar el transporte JDK con redirects desactivados, timeouts y tope de bytes evita SSRF y abusos; extender el limitador compartido mantiene 429/Retry-After y 503 fail-closed sin introducir otro almacen.
- **Alternativas descartadas:** guardar el token en claro o en `decks.share_url` (fuga y pierde auditoria/revocacion); reutilizar `GET /decks/{id}` con un token (rompe visibilidad y expone metadatos privados); permitir copia anonima (debe pertenecer a un usuario); devolver el `CompleteDeck` completo en la vista publica (filtra biblioteca/revision/ids); copiar carpeta/enlaces del owner (datos privados); scrapear Moxfield/ManaBox (fragil y fuera de alcance); usar regex HTML o clientes que sigan redirecciones automaticamente (SSRF); hacer fetch sin validar DNS/IP o solo al host inicial (bypass por redirect/DNS); confiar en `X-Forwarded-For` o incluir token/URL en metricas/logs; duplicar el parser/validacion para URLs (deriva).
- **Consecuencias:** `B-PRIVATE-LINKS` pasa a Hecho; `F-PRIVATE-LINKS` sigue Pendiente post-MVP con contrato cerrado en OpenAPI, `docs/api-contract.md` y este D-092. `SecurityConfig` permite solo `GET /shared/decks/*` sin auth y anade `If-Match` a CORS; el rate limit y `AuthRateLimitEndpoint` cubren patrones de ruta nuevos. `V25` es la migracion nueva; `SchemaValidationIntegrationTest` y el smoke Flyway V1-V25 cubren tablas/checks. Los tests nuevos usan fixtures/transporte simulado (sin internet): enlaces/hash/expiry/revocacion/permisos/vista saneada/copia independiente, import-url Archidekt/dry-run/replace/If-Match/pending/publicado/errores/SSRF/allowlist/timeouts/tamano, rate limit HTTP/PostgreSQL y concurrencia de version existente.
- **Revisar si:** se anaden mas fuentes estructuradas, se necesita cache de respuestas externas o `ETag` en la vista compartida, se quiere limitar por usuario ademas de por IP, se decide copiar tambien `added_at` o no preservar `parent_deck_id` al importar copias, o se cambia el formato de URL publica de enlaces privados.

### D-095 - Vocabulario canónico separado y lectura pública saneada

- **Fecha:** 2026-12-20
- **Estado:** Aceptada e implementada (Fase 1 backend)
- **Decisión:** El modelo canónico usa tablas nuevas (`V26`) y mantiene intactas las tablas y escrituras legacy `tags`/`card_tag`. `GET /cards/{id}/tags` pasa a devolver solo `PublicCanonicalCardTag[]`: tags activos de familia `effect` y visibilidad `public`, con `tag_id`, clave, etiquetas ES/EN e intensidad. Las asignaciones se comparten por `oracle_id` y usan `card_id` solo como fallback cuando falta `oracle_id`. Las operaciones administrativas viven en `/admin/card-tags/**`, requieren `ADMIN`, auditan cambios y bloquean correcciones manuales/admin frente a escrituras automáticas.
- **Contexto:** `CardTag[]` público contenía `source`, `confidence` y `model_version`, mezclando lectura para ficha con evidencia interna. El contrato de Fase 1 necesitaba preparar la UI sin exponer evidencia ni hacer que los datos/importadores heredados se convirtieran en vocabulario canónico.
- **Por qué:** separar almacenamiento evita romper importadores y consumidores legacy ajenos; una proyección pública explícita permite añadir evidencia/versionado interno sin filtrarlos. La identidad Oracle evita duplicar tags entre impresiones y el fallback conserva compatibilidad para cartas sin `oracle_id`.
- **Alternativas descartadas:** reutilizar `tags`/`card_tag` (identidad y campos insuficientes, riesgo de alterar datos heredados); devolver el DTO legacy más campos nuevos (mantiene la exposición interna); publicar todas las familias/visibilidades (filtra anotaciones y estado editorial); convertir datos legacy automáticamente (no hay equivalencia canónica aprobada).
- **Consecuencias:** cambio de compatibilidad en el shape de `GET /cards/{id}/tags`; clientes que lean `source`, `confidence` o `model_version` deben migrar. Se mantienen las operaciones legacy de escritura; no hay backfill/seed de vocabulario, ingesta Tagger ni agente LLM en esta fase. El contrato admin/publico queda listo para que `F-CARD-TAGS` comience al mergearse.
- **Revisar si:** se decide ofrecer una ruta pública versionada para el DTO legacy, se aprueban reglas de migración de tags antiguos o se acepta una fuente automática de asignaciones.

### D-096 - Conservar los suelos JaCoCo tras investigar la supuesta intermitencia

- **Fecha:** 2026-12-21
- **Estado:** Aceptada (investigación completada)
- **Decisión:** Mantener los mínimos del bundle en `pom.xml`: 99,2 % de líneas y 97,3 % de ramas. No reducirlos ni excluir más código: la variación descrita como fallo intermitente en PRs sin cambios backend no se reprodujo.
- **Contexto:** Se revisaron las 100 ejecuciones más recientes de CI. Los tres fallos del gate correspondían a cambios backend: `fix(decks)` (0,972 ramas), `feat(card-tags)` (0,972 ramas) y producción (0,991 líneas / 0,971 ramas; con líneas nuevas sin cubrir en `ProductionConfigurationValidator`). Los PRs sin cambios backend inspeccionados pasaron. No se encontraron `@Disabled`, `Assumptions` ni controles equivalentes de ejecución condicional en `src/test`.
- **Por qué:** Tres ejecuciones completas e independientes desde `clean`, con la misma revisión y las tres tandas de CI, pasaron tests y gate. Los CSV JaCoCo conservados de las dos últimas ejecuciones fueron idénticos: 6.943/6.996 líneas (99,2424 %) y 3.257/3.344 ramas (97,3983 %). La evidencia apunta a cobertura insuficiente al añadir código backend, no a una suite condicional ni a fluctuación del gate.
- **Alternativas descartadas:** bajar el suelo para absorber fallos que son regresiones reales de cobertura; excluir clases productivas para que el gate pase; añadir reintentos, que ocultarían la causa sin estabilizar la medida.
- **Consecuencias:** no cambia `pom.xml` ni la política de cobertura. `AGENTS.md` refleja los mínimos exactos; `STABILIZE-JACOCO-GATE` queda Hecho. Si vuelve a fallar sin cambios backend, comparar el SHA y los CSV completos antes de ajustar el suelo.

### D-097 - Logout inmune al rate limit y límites por identidad/ruta canónica

- **Fecha:** 2026-12-25
- **Estado:** Aceptada e implementada (`#69`)
- **Decisión:** El interceptor identifica endpoints con el patrón que Spring MVC ya resolvió, nunca con la ruta cruda. `POST /auth/logout` queda fuera del limitador de aplicación para que siempre pueda limpiar la cookie y revocar el refresh token; si falla la llamada, el cliente mantiene la sesión visible, avisa que el refresh podría seguir activo y ofrece reintentar; solo limpia el estado local cuando el servidor confirma el cierre (`#75`). Login añade un límite fijo por identificador normalizado (5/15 min) que devuelve el error `429` genérico. Resend de verificación y solicitud de reset añaden buckets por email normalizado (3/h); al agotarse omiten el envío y conservan la respuesta `202` genérica.
- **Contexto:** D-050 protegía auth por peer IP, pero permitía credential stuffing y email bombing distribuidos entre IPs; el bucket de logout podía dejar vivo un refresh token aunque la UI aparentara cerrar sesión. La resolución literal de `servletPath` tampoco representaba de forma segura la ruta ya interpretada por MVC.
- **Por qué:** el patrón MVC es la fuente de verdad del handler que se ejecutará. Los límites temporales por identidad frenan abuso distribuido sin desactivar cuentas ni revelar si un email existe. HMAC-SHA256 impide guardar username/email en claro. Quitar el throttle de logout elimina una condición en la que el servidor rechaza la revocación solicitada; el cliente sigue advirtiendo y permitiendo retry ante fallos de red/servidor.
- **Alternativas descartadas:** mantener el bucket de logout y limpiar cookie en un `429` (no revoca de forma fiable el token del servidor); decidir la ruta desde el URI crudo (puede divergir del mapping MVC); responder `429` en resend/reset (filtra el estado de un email); bloquear la cuenta hasta intervención manual (lockout dirigido).
- **Consecuencias:** se conservan límites por peer y se añaden límites configurables por identidad. Las rutas de cartas/listas y búsqueda usan 120/5 min; listas/resúmenes de mazos 60/5 min; validación 60/5 min; importación de texto 20/5 min; lectura de colección 120/5 min y escrituras 60/5 min. Importación URL y share-links conservan sus reglas existentes. El edge debe limitar auth y rutas costosas; el peer sigue siendo la conexión TCP, así que no se confía en `X-Forwarded-For` sin una allowlist de proxies confiables. Métricas mantienen tags de baja cardinalidad. Tests cubren logout repetido, rutas MVC/camino codificado, cooldowns HMAC entre IPs, supresión de email y rutas costosas; frontend mantiene la sesión visible, anuncia fallo de logout y ofrece retry.
- **Revisar si:** se aprueba una allowlist de proxies confiables, cambia el gateway/WAF, o la telemetría muestra falsos positivos por NAT.

### D-098 - Límite de copias uniforme al escribir contenido de mazo

- **Fecha:** 2026-12-26
- **Estado:** Aceptada e implementada (`#66`)
- **Decisión:** Las escrituras de filas en `main`/`sideboard` aplican el límite por `oracle_id` en add, set, move, create/update de contenido e importación `merge`/`replace`; `maybeboard` queda exento. Los borradores siguen aceptando otras infracciones de formato y de completitud, que se diagnostican y bloquean al someter/publicar. Matiza D-001 y ADR-007; ADR-008 detalla la regla.
- **Contexto:** `add` e import podían exceder el límite, y set/move podían bloquear una edición de `maybeboard` debido a un exceso previo en secciones contadas.
- **Por qué:** una misma regla por identidad debe aplicar sin importar qué endpoint cambió la fila; el límite es una invariante específica del editor, no una exigencia de tamaño, legalidad o completitud del borrador.
- **Alternativas descartadas:** dejar todo límite permisivo en borradores (abre una vía para evadirlo); aplicar todas las reglas de formato al guardar (impide guardar borradores incompletos/ilegales); contar `maybeboard` (no representa contenido que vaya al mazo).
- **Consecuencias:** imports `merge`/`replace` y writes completos no persisten contenido que exceda el límite; `dry_run` reporta `COPY_LIMIT`; `maybeboard` no participa. Los demás problemas del draft siguen siendo diagnóstico.
- **Revisar si:** producto decide que el límite también debe ser meramente diagnóstico en borradores o cambia la regla de secciones contadas.

### D-099 - Borrado definitivo permitido en mazos publicados

- **Fecha:** 2026-12-26
- **Estado:** Aceptada e implementada (`#73`)
- **Decisión:** El propietario o un administrador puede borrar un mazo `published` directamente. `published` sigue siendo inmutable para cambios de contenido y metadatos; borrar es una eliminación definitiva, no una edición ni una transición de estado, por lo que no exige `unpublish`. Los enlaces de compartir asociados se eliminan por la cascada de la FK.
- **Contexto:** La política de solo lectura no aclaraba si el borrado definitivo también debía bloquearse.
- **Por qué:** El propietario debe poder retirar definitivamente un mazo propio y el administrador conservar la capacidad de moderación; obligar a despublicar primero añade una transición que no conserva ningún dato útil.
- **Alternativas descartadas:** bloquear todo borrado publicado (impide retirar contenido); exigir `unpublish` primero (agrega un paso sin efecto de seguridad o auditoría).
- **Consecuencias:** `DELETE /decks/{id}` permite borrar publicados con los permisos/versionado normales; la integración HTTP cubre la respuesta `204` y la desaparición del recurso. No hay migración.
- **Revisar si:** se introduce retención/auditoría obligatoria o una papelera para restaurar mazos eliminados.

### D-100 - Comandantes coherentes al reemplazar el contenido del mazo

- **Fecha:** 2026-12-26
- **Estado:** Aceptada e implementada (`#73`)
- **Decisión:** Al reemplazar `deck_contents`, si se omite `commander_card_ids`, se conservan solo los comandantes que siguen presentes en `main` y se limpian automáticamente los marcadores restantes. Si se envía explícitamente la lista, cada comandante debe estar en `main`; los ausentes o ubicados en otra sección producen `400 INVALID_DECK_COMPOSITION` antes de persistir el reemplazo. La existencia de cartas/comandantes se valida y devuelve `404 CARD_NOT_FOUND`, no un error de FK.
- **Contexto:** Un reemplazo podía dejar filas `deck_commander` huérfanas, mientras una lista explícita podía marcar como comandante una carta que no estaba en el mazo.
- **Por qué:** El rol de comandante identifica una fila de `main` (D-021); limpiar al omitir el campo evita huérfanos sin convertir el reemplazo normal en error, y validar una selección explícita evita guardar una composición contradictoria.
- **Alternativas descartadas:** conservar marcadores huérfanos (produce diagnósticos inválidos); borrar siempre todos los comandantes omitidos aunque sus filas sigan presentes (pierde selección válida); aceptar IDs que no estén en `main` (rompe el modelo de comandante).
- **Consecuencias:** Los tests de servicio cubren limpieza automática, rechazo de una selección explícita ausente y atomicidad; las pruebas HTTP existentes cubren `CARD_NOT_FOUND` para carta/comandante inexistente. No hay migración.
- **Revisar si:** el contrato incorpora una operación explícita para mover una carta fuera de `main` conservando temporalmente el rol de comandante.

### D-101 - Coste de búsqueda acotado por página, lote y cuerpo

- **Fecha:** 2026-12-26
- **Estado:** Aceptada e implementada (`#72`)
- **Decisión:** Las impresiones se filtran y paginan en SQL; los filtros de validación procesan mazos en lotes de 100 y conservan solo la página pedida, con un tope de 1.000 mazos escaneados (`400 INVALID_PARAMETER` si el conjunto visible es mayor); la inspección de cuerpos JSON usa lectura limitada a 1.000.000 bytes configurable para cualquier cuerpo JSON (no solo `DeckDTO`); las búsquedas de subcadena en texto de carta y nombre de mazo usan índices GIN trigram (V31). El filtro de color usa las filas hijas de `card_color_identity` cuando existen y recurre a `cards.color_identity` compacto para seeds manuales sin filas hijas.
- **Contexto:** La paginación en el contrato no impedía cargar todas las impresiones, todos los candidatos de validación o un cuerpo JSON completo en memoria; los `LIKE '%texto%'` también recorrían tablas enteras.
- **Por qué:** Mantener respuestas y filtros existentes, pero reducir memoria retenida y permitir que PostgreSQL descarte filas antes de materializarlas.
- **Alternativas descartadas:** alterar los filtros o limitar el número de resultados validables (cambia semántica); truncar cuerpos (acepta JSON incompleto); reemplazar las búsquedas literales por prefijos (cambia resultados).
- **Consecuencias:** Los cuerpos JSON mayores al límite devuelven `413 REQUEST_BODY_TOO_LARGE`; el filtro de validación escanea como máximo 1.000 mazos visibles y rechaza conjuntos mayores con `400 INVALID_PARAMETER` en lugar de recorrerlos sin cota; los filtros de color siguen usando las filas normalizadas cuando existen. La prueba Flyway verifica selección de índices con 100.000 filas.
- **Revisar si:** la latencia total de validar grandes conjuntos visibles sigue siendo alta; entonces medir y acordar un límite de producto o una estrategia de validación asíncrona.

### D-102 - Entrega transaccional de correo de autenticación

- **Fecha:** 2026-12-26
- **Estado:** Aceptada e implementada (`#68`)
- **Decisión:** Registro, verificación, recuperación y cambio de correo escriben una intención de email en un outbox PostgreSQL dentro de la misma transacción que el token de acción y el cambio de cuenta. Un worker con leases y `FOR UPDATE SKIP LOCKED` envía fuera de la transacción HTTP, reintenta con backoff exponencial (ocho intentos, 30 segundos iniciales, doblado hasta un tope por reintento de seis horas; con los ocho intentos por defecto el último intervalo es ~32 minutos y la ventana total ~64 minutos) y descarta payloads al expirar el token o agotar reintentos. Las leases caducadas de `PROCESSING` cuentan como intento para que un worker que cae repetidamente no repita un aviso indefinidamente; las filas `DEAD` se purgan periódicamente tras la retención configurada (7 días por defecto) y el scheduler usa un pool de dos hilos. Los tokens del outbox se cifran con AES-GCM usando una clave separada de `JWT_SECRET`; el token sigue almacenado solo como SHA-256 en `account_action_tokens`. SMTP usa timeouts de conexión, lectura y escritura positivos.
- **Contexto:** La entrega SMTP síncrona podía alargar o fallar solicitudes de autenticación, y un proceso detenido podía perder correos preparados después del commit.
- **Por qué:** El outbox hace durable y repetible la entrega sin cambiar las respuestas genéricas; separar la clave evita que una rotación JWT vuelva ilegibles los mensajes ya encolados.
- **Alternativas descartadas:** SMTP síncrono (acopla disponibilidad/latencia del proveedor a HTTP); cola en memoria (pierde trabajo al reiniciar); guardar tokens en claro o derivar la clave de `JWT_SECRET` (amplía exposición o acopla rotaciones).
- **Consecuencias:** La entrega es al menos una vez si un proceso cae tras SMTP y antes de confirmar el borrado; los mensajes pueden duplicarse en esa ventana. La clave de cifrado debe permanecer estable hasta drenar el outbox. Logs y métricas usan únicamente propósito, nunca destinatario ni token.
- **Revisar si:** la infraestructura incorpora un broker con soporte de entrega idempotente o un gestor de claves que permita rotación con claves anteriores.
