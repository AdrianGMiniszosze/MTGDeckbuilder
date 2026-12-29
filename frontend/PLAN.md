# Plan de pantallas — frontend

Fuente de verdad de la UI: `docs/mockups/frontend-v1.html` (solo lectura).
Contrato: `src/main/resources/api/openapi.yml` (solo lectura desde aquí).
Este documento vive en `frontend/` y se actualiza al cerrar cada pantalla.

## Protocolo de trabajo

1. Una pantalla por paso. Nada de varias pantallas a medias.
2. **Antes de tocar código**, cuando digas «avancemos a la siguiente pantalla», te presento
   automáticamente:
   - qué conservo del mock;
   - cambios estéticos (con el motivo);
   - cambios funcionales / de UX (con el motivo);
   - qué endpoints uso y qué falta de backend;
   - criterios de aceptación.
3. Espero tu aprobación. Si algo del mock se cae, se dice antes, no después.
4. Implemento, verifico en navegador real (estados vacío/error/carga incluidos),
   `npm run typecheck` y `npm run build`.
5. Nunca se inventan endpoints, campos ni datos. Si el backend no lo tiene, se declara
   y se elige: esperar, ocultar la función o resolverlo en cliente de forma honesta.

## Leyenda de backend

- **Listo** — el contrato actual cubre la pantalla.
- **Parcial** — se puede construir con lo que hay, con una limitación declarada.
- **Falta** — sin backend no hay paridad con el mock; se pospone o se oculta.

## Plan de fases/funcionalidades y parejas

- **Fecha:** 2026-12-18
- **Plan backend:** `docs/backend-plan.md`
- **Matriz canónica de parejas:** `docs/PLAN_PAIRS.md`
- **Regla de notificación:** si se pregunta por una fase, ID o funcionalidad, consultar
  ambos planes y la matriz; responder también por la pareja (`B-... ↔ F-...`), su estado
  y el bloqueo/dependencia si existe. Si no tiene pareja, decir «Sin pareja backend».

### Base MVP

| ID front | Pantalla / funcionalidad | Estado | Pareja backend | Nota |
|---|---|---|---|---|
| `F-AUTH` | Cuenta, acceso, sesión, recuperación | Hecho | `B-AUTH` (Hecho) | Login, registro, refresh cookie, reset, email, contraseña, perfil |
| `F-HOME` | Portada | Hecho | `B-CATALOG` (Hecho) | Sets recientes, carta aleatoria, sugerencias |
| `F-EXPLORE` | Explorador | Hecho | `B-CATALOG` (Hecho); mejora opcional `B-SEARCH-RELEVANCE` | Filtros URL, color `within`, paginación; relevancia fina opcional |
| `F-CARD` | Ficha de carta | Hecho | `B-CATALOG` (Hecho) | Legalidades, rulings, impresiones, caras/layout, añadir a mazo |
| `F-DECKS` | Mis mazos | Hecho | `B-DECKS` (Hecho); filtros servidor en `B-DECK-FILTERS` | Biblioteca con carga lazy por páginas, carpetas, portada, estados, crear/renombrar/duplicar/mover/eliminar |
| `F-DECKS-FILTERS` | Filtros de nombre/avisos en servidor y validación agregada en resúmenes | Hecho | `B-DECK-FILTERS` (Hecho) | `Mis mazos` filtra en servidor por nombre, estado y «Con avisos»; `include_validation=true` y avisos legibles en tarjetas; solo la carpeta actual se filtra en cliente |
| `F-EDITOR` | Editor de mazo | Parcial | `B-DECKS` (Hecho); operaciones en `B-EDITOR-OPS` (Hecho) | Secciones, cantidades absolutas, acabados, comandante/companion, diagnóstico, import/export, revisión |
| `F-REVIEWS` | Reseñas y notificaciones | Hecho | `B-DECKS` (Hecho) | Cola admin, aprobar/rechazar, notificaciones in-app |
| `F-IMPORT-EXPORT` | Import/export y compartir | Hecho | `B-DECKS` (Hecho) | Importación vía backend; exportación en cliente; enlace público y duplicar copia |
| `F-COLLECTION` | Colección | Hecho | `B-COLLECTION` (Hecho); bordes en `B-COLLECTION-EDGES` (Hecho) | Inventario privado, filtros, cantidades, avisos traducidos y `updated_at` localizado |
| `F-UI-CROSS` | Transversal (i18n, a11y, consistencia) | Hecho / Continuo | — (sin pareja backend) | i18n ES/EN, teclado, responsive, reglas D-084/D-085 |

### Huecos MVP coordinados

| ID front | Funcionalidad | Estado | Pareja backend | Bloqueo / nota |
|---|---|---|---|---|
| `F-EDITOR-OPS` | Mover carta atómico, cantidad absoluta y conflicto entre pestañas | Hecho | `B-EDITOR-OPS` (Hecho; D-091) | Consume `POST /decks/{id}/cards/move`, `PUT /decks/{id}/cards/{card_id}` con cantidad absoluta, `version` + `If-Match` en escrituras y `409 STALE_DECK_VERSION` traducido con «Recargar mazo» en la ficha |
| `F-COLLECTION-EDGES` | Escape de comodines, filtros validados y zona horaria | Hecho | `B-COLLECTION-EDGES` (Hecho) | Búsqueda literal enviada sin alterar `%`/`_`/`\`; `400 INVALID_COLLECTION_DATA` se muestra traducido y separado del vacío, con «Limpiar filtros»; `updated_at` UTC con `Z` se muestra en hora local |
| `F-SEARCH-RELEVANCE` | Relevancia fina y sugerencias `unique` | Opcional | `B-SEARCH-RELEVANCE` (Opcional) | No bloquea MVP |
| `F-CARD-TAGS` | Etiquetado canónico: panel admin + tags visibles en ficha | Hecho | `B-CARD-TAGS` (Fases 1–2, revisión documental 3.1, etiqueta única, pipeline/revisión API 3.2, claves V33, batch V34 y siembra determinista V35 hechos; bucle 3.4 definido pendiente; fases 3.3 y 6 pendientes) | #25 completa panel `/card-tags` y ficha `/cards/:id`; etiqueta única en inglés aplicada. `/card-tags` añade pestañas ADMIN de revisión de recomendaciones (filtrar, aprobar/rechazar con conflicto y nota opcional) y huecos de vocabulario de solo lectura; formularios y ayudas usan claves con guiones bajos (V33/#63). Playbook v0.2 aprueba 15 claves (sembradas de forma determinista por V35) y golden set v0.3 vigente con 30 casos (v0.2 histórico); no se ha ejecutado agente/LLM. Siguen pendientes proveedor/modelo, privacidad/residencia, credenciales, presupuesto, bucle 3.4, piloto 3.3 y Fase 6. Filtros por tag fuera de esta pareja |

### Post-MVP, operación y solo frontend

| ID front | Fase / funcionalidad | Estado | Pareja backend | Nota |
|---|---|---|---|---|
| `F-PRIVATE-LINKS` | Enlaces privados e importación por links (Fase 19) | Hecho | `B-PRIVATE-LINKS` (Hecho; D-092) | Gestión de enlaces privados desde el menú del mazo (crear con caducidad, copiar URL una sola vez, listar/revocar), vista pública saneada `/shared/decks/:token` de solo lectura, «Importar copia» autenticado e importación por enlace Archidekt con fallback a texto para Moxfield/ManaBox (D-094) |
| `F-RULES-CR` | Índice/temas de reglas CR (Fase 20) | Aparcado (puerta legal) | `B-RULES-CR` | Texto completo solo con permiso de Wizards |
| `F-WISHLIST-PLUS` | Wishlist, Plus y entitlements (Fase 21) | Aparcado (legal/precio) | `B-WISHLIST-PLUS` | Límites comprobados en servidor; colección base ya existe |
| `F-SEMANTIC-AI` | Búsqueda semántica/IA (Fase 22) | Aparcado | `B-SEMANTIC-AI` | Requiere CR y modelo de embeddings |
| `F-COLLECTION-IMPORT-EXPORT` | Import/export masivo de colección | Aparcado (2026-12-16) | `B-COLLECTION-IMPORT-EXPORT` | Solo si se retoma como inventario grande o salida de datos |
| `F-PROD` | Despliegue y gates de release frontend | Pendiente | `B-PROD` (Pendiente) | Hosting/TLS/CORS/backups/smoke de staging; ver `docs/PRODUCTION_READINESS.md` |
| `F-MOBILE-PWA` | Revisión móvil y PWA offline (Fase 18) | Pendiente | — (sin pareja backend propia) | Depende de `F-PROD`/`B-PROD` para hosting; se aborda tras cerrar web |
| `F-IDENTITY` | Identidad visual, logo y rediseño | Aparcado (D-086) | — (sin pareja backend) | Se retoma cuando terminen las funcionalidades web |

## Orden y estado

| # | Pantalla | Ruta | Backend | Estado |
|---|----------|------|---------|--------|
| 1 | Portada | `/` | Listo | Hecho |
| 2 | Explorador | `/explore` | Listo (`colors_match=within`; relevancia opcional) | Hecho |
| 3 | Ficha de carta | `/cards/:id` | Listo | Hecho |
| 4 | Mis mazos | `/decks` | Listo (validación en resumen para pendientes) | Hecho |
| 5 | Editor de mazo | `/decks/:id` | Núcleo listo: stepper, buscador, import/export, revisión y diagnóstico | Parcial |
| 6 | Colección | `/collection` | Listo (pulido) | Hecho |
| 7 | Cuenta y acceso | `/account`, `/login`… | Listo | Hecho |
| 8 | Transversal | — | — | Continuo |
| 9 | Etiquetado canónico (admin `/card-tags` y bloque en ficha) | `/card-tags` | Listo (vocabulario, propuestas, asignaciones, revisión 3.2 y huecos) | Hecho |

La ficha de carta es una página propia, `/cards/:id` (D-060): las listas enlazan a ella,
la carga directa y la pestaña nueva funcionan, y «atrás» vuelve a la búsqueda con filtros
y scroll. El diálogo `?card=` queda reemplazado; el preview ligero de listas, aparcado.

---

## 1. Portada — `/`

**Conserva del mock:** marca centrada, buscador grande, acciones secundarias, sets
recientes, abanico de cartas.

**Estética**
- Fondo con degradado y viñeta; el abanico con sombras y giro leve. Con
  `prefers-reduced-motion` no hay animación de entrada.
- Las cartas del abanico son reales: `/cards/random?count=7&rarity=mythic`. Si una no
  tiene imagen, se cae a un degradado con el nombre; nunca un hueco roto.
- El buscador mantiene el atajo `/` y el foco visible. En móvil no se autofocaliza
  (abriría el teclado al entrar).

**Funcionalidad / UX**
- Enviar el buscador navega a `/explore?name=…`, no a un ancla.
- Sets recientes desde `/sets?pageSize=6`: el backend ya los devuelve por `released_at`
  descendente (los nulos al final), así que no hay que ordenar en cliente. Al pulsar
  uno, `/explore?set_id=…`.
- «Carta aleatoria» llama a `/cards/random` y lleva a `/cards/:id`; mientras la ficha no
  exista, mantiene la vista provisional actual.
- «Búsqueda avanzada» abre `/explore` con el panel de filtros desplegado.

**Backend:** listo. `/sets` (paginación `pageSize`/`pageNumber`) y `/cards/random`.

**Aceptación:** sin sesión se ve completa; los tres enlaces llevan a algún sitio real;
con la base vacía se muestra un estado vacío honesto, no cartas de ejemplo.

**Hecho.** El azar pide una carta a `/cards/random` y navega a su ficha; las
sugerencias del buscador hacen lo mismo al pulsar una fila. El diálogo provisional se
eliminó. El abanico es decorativo (`aria-hidden`), va con carga diferida y sin animación
de entrada. El contador de sugerencias se etiqueta como impresiones, y el estado vacío
avisa de que los nombres de carta están en inglés.

El buscador muestra sugerencias mientras se escribe: mínimo 2 caracteres, 220 ms de
retardo, agrupadas por `oracle_id` (una fila por carta, no por impresión) y con miniatura
`small` de Scryfall. La lista es un combobox accesible (flechas, Enter, Escape,
`aria-activedescendant`), se abre hacia abajo con la altura disponible y nunca tapa la
cabecera; «Ver los N resultados» lleva a `/explore?name=…` y pulsar una fila abre la
vista de carta. Para términos cortos como «sol» se consulta además la variante con espacio
(«sol »), que devuelve la palabra completa (Sol Ring) y evita el ruido de «Soldier» o
«Absolute». El backend sigue devolviendo impresiones y orden alfabético: la relevancia
fina queda como mejora de backend.

---

## 2. Explorador — `/explore` — Hecho

**Conserva del mock:** buscador en cabecera, cajón de filtros, píldoras de filtros
activos, rejilla/lista, selector de orden y ficha al pulsar una carta.

**Implementado**
- La URL es la única fuente de verdad de filtros, orden, vista, tamaño y página.
  Recargar, compartir y «atrás/adelante» reproducen la búsqueda. Los enlaces antiguos
  con `?name=`, `?set_id=` y `?filters=open` siguen funcionando; `set` se acepta como
  alias heredado.
- Filtros: tipo, identidad de color, CMC mínimo/máximo, rareza, set, formato legal,
  texto de carta y palabras clave. El formulario aplica con «Aplicar»; las píldoras,
  el orden, la vista, el tamaño y la página escriben la URL al instante.
- Texto: `text_contains` acepta términos separados por comas; todos deben aparecer
  (AND), los espacios forman una frase y el máximo es 10 términos. La UI muestra el
  ejemplo y la ayuda de sintaxis.
- Color: se envía `colors_match=within` solo cuando hay colores y la ayuda dice
  «Dentro de la identidad: WU incluye incoloras, W y U». No promete coincidencia exacta.
- Set: combobox con búsqueda en servidor (`/sets?q=`, 20 por página) y debounce de
  300 ms. Nunca descarga los 845 sets. La píldora resuelve el nombre con `/sets/{id}`.
- Tipo: campo de texto con sugerencias de tipos reales; el backend compara con la
  línea de tipo canónica en inglés, y la UI lo advierte.
- Orden: nombre, coste, rareza, tipo, fuerza y resistencia; asc/desc. «Set» queda fuera
  porque ordenaba por el id interno, no por nombre.
- Paginación real de 20/40/60 con resultados anteriores visibles mientras llega la
  página nueva (`keepPreviousData`), sin saltos de layout.
- Rejilla y lista comparten datos y no recargan al cambiar de vista. Las cartas split
  y Room usan una caja horizontal y la imagen completa, no un recorte.
- Esqueletos con la forma de la tarjeta; vacío explicativo con «Limpiar filtros»;
  error con reintento. La búsqueda cancela peticiones obsoletas con `AbortSignal`.
- Al abrir una ficha se guarda la posición y, al volver a la misma URL, se restaura.
- Cajón de filtros con `aria-expanded`, cierre con Escape, foco devuelto al disparador
  y contador de filtros activos. En móvil pasa a hoja a pantalla completa con
  «Aplicar» y «Limpiar», sin scroll anidado.
- 75 tests de Vitest cubren URL, contrato de parámetros, color, vista, tamaño,
  paginación, estado vacío/error/carga, teclado y restauración de scroll.

**Desviaciones**
- No hay campo de nombre dentro del explorador: la cabecera ya busca y navega a
  `/explore?name=…`; el explorador hidrata y conserva ese parámetro. El debounce de
  300 ms se aplica al buscador de sets y al combobox global.
- El plan hablaba de `colors_match=exact|contains`; el contrato final usa
  `exact|within`, y la UI consume `within`.
- El tamaño de página y la página siempre viajan a la API (incluidos `20` y `0`);
  la URL omite los valores por defecto para compartir enlaces cortos.

**Aceptación:** recargar conserva la búsqueda; una URL con filtros incompatibles
muestra estado vacío, no error; teclado completo en el cajón y el combobox de sets.

---

## 3. Ficha de carta — página `/cards/:id`

**Conserva del mock:** imagen grande, pestañas Carta/Rulings, legalidades, impresiones
en línea + selector completo con búsqueda, selector de sección y cantidad para añadir.

**Estética**
- Página con dos columnas en escritorio y una en móvil; la imagen no se estira ni se
  recorta. La cabecera lleva nombre, coste y tipo.
- Legalidad con icono + texto: `✓ Legal`, `⊘ No legal`, `! Baneada`, `◆ Restringida`.
  Nunca solo color.
- Rulings solo si existen, con contador en la pestaña.
- Impresiones: la actual marcada con borde y texto «Actual», no solo con color.
- Carga por bloques con esqueleto de la forma final; la imagen reserva su proporción.

**Funcionalidad / UX**
- Ruta propia y canónica: `/cards/:id`. Carga directa, recarga y pestaña nueva funcionan;
  no hay `?card=` ni modal de detalle (D-060).
- Datos reales por pestaña y bajo demanda: `/cards/{id}`, `/legalities`, `/rulings`,
  `/printings`. Nada precargado de más.
- Pestañas Carta y Rulings con estado interno; si no hay rulings, la pestaña no aparece.
- Texto de reglas con símbolos de maná en línea, identidad de color junto al coste y set
  enlazado al explorador.
- Lealtad y defensa se muestran si existen, como texto tal cual (`3`, `*`, `X`, `1d4+1`):
  en cartas de una cara bajo el texto y en cartas de varias caras dentro del bloque de
  cada cara; la lealtad sale de la cara o de la carta y la defensa solo de la cara.
- La imagen respeta `layout`: `split` y Room se ven **enteras** y en horizontal, sin
  recortar ninguna mitad; `adventure`/`prepare` usan la compuesta; `flip` gira 180° la
  segunda cara; `transform`/`modal_dfc`/`reversible_card` usan la imagen de cada cara. Las
  miniaturas de impresiones usan `CardPrinting.layout`.
- Dos caras en la misma carta física (`split`, `adventure`, `prepare`) y `modal_dfc`: no
  hay selector; el texto muestra las dos caras separadas por una línea, cada una con su
  nombre, coste, tipo, texto y stats. En `modal_dfc` la cara visible lleva la marca «En
  imagen».
- Caras en lados distintos (`transform`, `flip`, `reversible_card`): un botón de giro
  dentro de la imagen (abajo a la derecha) muestra la otra cara; el nombre de la cara
  visible queda bajo la imagen y el texto muestra solo esa cara.
- Legalidades agrupadas por estado: legales, restringidas, baneadas y no legales.
- Impresiones paginadas (máx. 100 por página) con búsqueda por nombre de set, código o
  colector (`q`). Una tierra básica tiene ~950, así que no se cargan todas: el filtro se
  resuelve en servidor y la paginación sigue siendo real. Elegir otra impresión navega
  con `replace` a su `/cards/:id`, para que la URL siempre corresponda a la carta
  mostrada sin llenar el historial. El cambio es **en sitio**: la imagen, el set y la
  rareza se actualizan al instante, no se vuelve arriba y legalidades, rulings e
  impresiones no se recargan (se cachean por `oracle_id`). Se anuncia el cambio con
  `aria-live` y el foco vuelve al selector.
- «Añadir al mazo» solo con sesión. Sin sesión se explica y se ofrece «Iniciar sesión»,
  en vez de esconder el botón. Con sesión queda **plegado por defecto**: solo un botón
  compacto. Al desplegar aparecen el destino, la sección y la cantidad, con «Se añadirán
  N copias a “X” · Principal» antes de añadir, y las copias que ya tienes de esa
  impresión en el mazo. La confirmación es un toast inferior con botón de cierre que se
  desvanece a los ~4,5 s; el contador de copias se actualiza al añadir.
- «Volver» usa el historial si existe; en carga directa cae a `/` mientras el explorador
  no exista. Los filtros viven en la URL y el explorador restaurará el scroll al volver.
- Carta inexistente: estado 404 con enlace a explorar, no página en blanco.
- El editor no depende de esta página: añade cartas desde su propio panel (pantalla 5).
- Preview ligero en listas: aparcado (D-060); solo si comparar sin salir resulta lento.

**Backend:** listo (D-055). El filtro `q` de impresiones se añadió para no cargar todas
las páginas en tierras básicas.

**Aceptación:** `/cards/123` abre la ficha como página, también en pestaña nueva y tras
recargar; «atrás» vuelve a la pantalla anterior y una carga directa cae a `/`; una carta
sin rulings ni impresiones se ve completa; no queda ningún `?card=` ni diálogo de detalle.
La vuelta al explorador con filtros y scroll se verificará al construirlo.

**Hecho.** Probado en navegador con carta normal, de doble cara con rulings (32), 404,
selector de impresiones con `q` y paginación, y «añadir a mazo» contra un borrador real
(2 copias a Principal y 1 a Banquillo). También sin sesión y sin borradores. El diálogo
provisional de la portada ya no existe: azar y sugerencias navegan a la ficha. Verificado
con Jace (lealtad 3), Arlinn (lealtad por cara), Invasion of Tolvada (defensa 5),
Underwater Tunnel (Room entera en horizontal y las dos habitaciones en el texto), un flip
(rotación 180° con botón de giro), una aventura, un `prepare`, un `modal_dfc` (dos textos y
cara visible marcada) y un `reversible_card`.

**Deudas de esta pantalla**
- `CardDeck.layout` está listo y las listas/editor usan `CardArtwork` para orientar las
  miniaturas.
- El selector de borradores y «Mis mazos» usan `GET /decks/summaries` y piden
  `GET /decks/{id}` solo del mazo elegido.
- Sin borradores, el enlace lleva a `/decks`, ya implementado.

---

## 4. Mis mazos — `/decks` — Hecho

**Implementado en frontend:** buscador y filtros por nombre y estado; creación con
nombre, formato y descripción; renombrar, duplicar, mover y eliminar con diálogo;
carpetas de dos niveles como tarjetas grandes con portada única atenuada, icono, recuento,
migas de pan y creación dentro de la carpeta actual; portada derivada y fecha relativa.
Cada mazo abre su página de lectura `/decks/:id`.

**Pendiente menor:** arrastrar cartas entre secciones. Importar/exportar listas, editar
nombre/portada, enviar a revisión y compartir mazos publicados ya están implementados. El
núcleo ya permite al dueño añadir cartas y ajustar cantidades desde esta misma página. La
lista muestra principal y banquillo
en dos columnas, agrupados por tipo con icono y recuento, con el coste de maná alineado a
la derecha y sin precios. En la vista visual, cada carta apilada lleva la cantidad en una
insignia sobre la imagen, sin barras de nombre. Los avisos de legalidad se resumen con
un icono `⚠` y un contador en la barra de estadísticas; cada fila afectada lleva su
propio aviso con el motivo al pasar el ratón.

**Conserva del mock:** cabecera con buscador, filtros Todos/Borradores/Publicados,
«Nuevo mazo», rejilla de tarjetas con cubierta, estado, avisos y colores.

**Estética**
- Cubierta derivada por el backend (`cover_art_crop_url`); si falta, glifo del formato.
  El menú `⋯` y la ficha del mazo abren un diálogo para cambiar nombre y portada;
  la portada manual es una carta del mazo y `null` vuelve a la derivada (D-071).
- Estado con icono + texto (`Borrador`, `En revisión`, `Publicado`), no solo color.
- Avisos con contador y palabra («2 avisos»), no un punto rojo, cuando el resumen exponga
  validación.
- Fecha relativa («hace 2 h») con la absoluta en `title`.

**Funcionalidad / UX**
- «Nuevo mazo» real: nombre, formato (`/formats`), descripción; privado y borrador por
  defecto. Si se crea dentro de una carpeta, se mueve allí al terminar.
- Duplicar con `POST /decks/{id}/duplicate`; el servidor copia cartas y comandantes.
  El diálogo propone `<nombre> (duplicado)` y bloquea el envío si el nombre queda vacío;
  al terminar abre la copia en `/decks/:id`.
- Renombrar y eliminar con confirmación que dice el nombre del mazo.
- Buscador, estado y «Con avisos» filtran en servidor con `GET /decks/summaries` (`name`, `status`, `has_issues`), con 250 ms de debounce en el nombre, `include_validation=true` y consultas separadas para la biblioteca completa (carpetas, contadores y portadas). Solo la carpeta actual se filtra en cliente porque no está en el contrato; `validation_status` y los contadores se muestran con texto y número cuando vienen informados, y no se inventa un cero si son `null`. «Limpiar filtros» limpia nombre, estado y avisos.
- Carpetas privadas de dos niveles con `/folders`; se muestran como tarjetas grandes con
  portada del mazo más reciente atenuada, icono de carpeta y recuento. La navegación usa `?folder=<id>` y migas de pan; la
  carpeta actual filtra la lista y «Nueva carpeta» solo aparece donde aún cabe otro nivel.
  Toda la tarjeta abre la carpeta al pulsarla. El menú `⋯` de la carpeta permite
  renombrarla o eliminarla; si no está vacía, el `409 FOLDER_NOT_EMPTY` se explica en el
  diálogo. Mover mazos con `PUT /decks/{id}/folder` (`null` = raíz).
- Cada tarjeta de mazo abre `/decks/:id` al pulsarla; no hay botón «Abrir».
- El menú `⋯` se cierra al pulsar fuera o con `Escape`.
- Los mazos publicados tienen enlace público para compartir y copiar; los borradores no.
- El filtro de estado de la biblioteca incluye `pending_review` («En revisión»).

**Pareja `F-DECKS-FILTERS` ↔ `B-DECK-FILTERS`:** completada. Los filtros de nombre,
estado y avisos se resuelven en servidor y la validación agregada se muestra en las tarjetas.
El contrato no cubre filtro por carpeta; ese único filtro sigue en cliente y las carpetas,
contadores y portadas se alimentan de la consulta sin filtros.

**Aceptación:** crear, renombrar, duplicar, mover y eliminar funcionan y se reflejan sin
recargar; un mazo recién creado aparece como borrador vacío; las carpetas muestran sus
mazos y subcarpetas; el estado vacío ofrece crear el primero.

---

## 5. Editor de mazo — `/decks/:id`

**Implementado (núcleo):** en esta misma ruta y solo para el dueño; stepper `− n +` en
lista y visual; buscador con resultados flotantes que no desplazan la página; al elegir
una carta se abre un diálogo con su ficha, el selector de impresiones, la cantidad y la
sección de destino; al añadir, la respuesta actualiza el mazo y la carta aparece ya con
su stepper (sin volver a buscar); diagnóstico de legalidad compacto: `⚠ N` en la barra de
estadísticas y un triángulo en cada fila afectada, con el motivo al pasar el ratón o al
enfocar; deshacer al quitar. Un mazo publicado es de solo lectura: no se edita, no se
añaden cartas y no se cambia la portada; para modificarlo se duplica.
El diálogo también deja elegir el acabado (`nonfoil`, `foil`, `etched`) y las filas
muestran una insignia cuando no es normal. La barra resume total de cartas y coste de
maná medio; «Estadísticas» despliega el desglose por todos los tipos presentes y la
curva de maná 0–7+. El comandante tiene su propio apartado, primero y sin repetir la
etiqueta en la fila; los mazos Commander no muestran banquillo salvo que ya tenga cartas,
y entonces explican que bloquea la publicación. Al pasar el ratón por una fila se ve la
impresión completa junto al cursor. La publicación pasa por revisión: el dueño envía
(`draft → pending_review`), un admin aprueba o rechaza con nota en `/reviews` o desde
la propia ficha, y aprobar hace público el mazo. El resultado llega como notificación
in-app en un panel junto a la campana. Un rechazo vuelve a borrador y muestra la nota
en la ficha. Pendiente: arrastrar entre secciones. Importar/exportar, revisión, portada
manual y compartir ya están implementados.

**Conserva del mock:** nombre editable, buscador para añadir, guardar, visibilidad,
publicar, pestañas Main/Sideboard/Maybe, lista/mosaico, orden tipo/coste/nombre,
cantidad por fila, menú de fila, arrastrar entre secciones, diagnóstico con composición
y curva, vista previa.

**Estética**
- Cabecera compacta y pegajosa con nombre, estado y acciones; el contenido manda.
- Lista agrupada por tipo con cabeceras y contador; el mosaico mantiene los grupos.
- Filas con miniatura, coste, cantidad y menú; en móvil la fila se simplifica y el menú
  sigue disponible.
- Diagnóstico con icono + texto por severidad. Errores bloquean; avisos no.

**Funcionalidad / UX**
- Guardado: metadatos con `PUT /decks/{id}` **sin** `deck_contents` (omitirlo conserva
  las filas). Las cartas se editan con `/decks/{id}/cards` y `/decks/{id}/cards/move`,
  no con el PUT. Las escrituras del editor envían `If-Match` con la `version` actual;
  si el backend responde `409 STALE_DECK_VERSION`, se muestra el aviso traducido y no se
  sobrescribe el mazo; la ficha ofrece «Recargar mazo» para traer la versión nueva.
- Autoguardado del nombre con retardo + botón «Guardar» manual e indicador
  («Guardando…» / «Guardado» / «Error, reintentar»). Se decide al llegar al paso.
- Añadir cartas: búsqueda real, teclado, cantidad ya presente en el mazo, sección
  activa y feedback del límite de copias.
- Cantidad absoluta en una sola llamada (`PUT /decks/{id}/cards/{card_id}?section=&finish=`)
  con `If-Match`; bajar de 1 elimina con `DELETE` y ofrece «Deshacer».
- Mover entre secciones = `POST /decks/{id}/cards/move` atómico en servidor; sin
  `remove` + `add` ni rollback en cliente.
- Arrastrar entre secciones **con alternativa de teclado y menú**: el arrastre HTML5 no
  existe en táctil. El menú de fila es el camino principal, no un extra.
- Comandante elegible desde las cartas del mazo (máx. 2), en grupo fijo. Para quitarlo
  hay que enviar `commander_card_ids: []`; omitirlo conserva el valor.
- Un mazo publicado es inmutable. Editar, añadir o quitar cartas y cambiar la portada
  quedan deshabilitados; duplicar es el camino para una nueva versión.
- Publicar con `POST /publish`; un 409 trae los issues y se muestran en el diagnóstico.
- Visibilidad = `is_private`. Privacidad y publicación son cosas distintas y la UI lo
  dice con todas las letras.
- Vista previa de solo lectura con el mismo render que el modo lectura público.
- Aviso al salir con cambios sin guardar.

**Diagnóstico**
- Datos reales de `/decks/{id}/validation`: paso/no paso, número de errores y avisos.
- **Sin el 72 % inventado del mock.** Un porcentaje sin fórmula es mentira.
- Composición (tierras, criaturas, hechizos, sideboard) y curva de maná calculadas de
  los contents reales.

**Pareja cerrada `F-EDITOR-OPS` ↔ `B-EDITOR-OPS` (D-091/D-092):**
- El frontend consume `POST /decks/{id}/cards/move` atómico.
- `PUT /decks/{id}/cards/{card_id}?section=&finish=` fija la cantidad absoluta 1..9999;
  `DELETE` sigue siendo la única vía de borrado.
- `Deck`/`CompleteDeck` exponen `version`; el API cliente envía `If-Match` manualmente en
  las escrituras de mazo y encadena la versión devuelta por cada respuesta en diálogos
  con varias llamadas (metadatos → carpeta → portada, comandante, import).
- `409 STALE_DECK_VERSION` se traduce y muestra el conflicto; la ficha permite recargar
  el mazo antes de seguir editando. `dry_run` del import no envía `If-Match`.

**Aceptación:** dos pestañas abiertas no se pisan en silencio (o se avisa); publicar
con errores muestra los issues y no cambia el estado; el diagnóstico coincide con
`GET /validation`; nada se pierde al recargar.

### Enlaces privados e importación externa — Fase 19 - Hecho

Pareja `F-PRIVATE-LINKS` ↔ `B-PRIVATE-LINKS` cerrada (D-092/D-094).

- El menú del mazo permite crear enlaces privados con caducidad (30 días por defecto,
  1..365), mostrar/copiar la URL solo una vez, listar metadatos sin token y revocarlos.
- `/shared/decks/:token` es la vista pública de solo lectura: cabecera, diagnóstico
  saneado, estadísticas, lista/mosaico y cartas; nunca muestra controles de edición.
  Token ausente, inválido, caducado o revocado muestra un mensaje genérico.
- Con sesión se puede «Importar copia» (crea un borrador privado y navega a él); sin
  sesión se pide iniciar sesión antes de copiar.
- `DeckImportDialog` admite origen de texto o enlace de Archidekt (`/import-url` con
  preview/dry-run/If-Match). Si el backend responde `IMPORT_URL_UNSUPPORTED`, se ofrece
  «Usar lista de texto» para el fallback de Moxfield/ManaBox sin scraping.

---

## 6. Colección - `/collection` - Hecho

No está en los mocks: es inventario privado, no una lista de deseos.

**Estética**
- Tabla densa en escritorio, tarjetas en móvil.
- Filtros como píldoras y un buscador; orden y dirección visibles.
- Cada fila: miniatura, nombre, set, rareza, acabado, condición, idioma, cantidad y última actualización localizada.

**Funcionalidad / UX**
- Listar, añadir (con `POST /collection`, que fusiona), cambiar cantidad y eliminar.
- Cantidad con el máximo 9999 y mensaje claro al superarlo.
- `Cache-Control: no-store` ya viene del backend; no se cachea en cliente.
- Estado vacío con «Añadir carta» y búsqueda de carta.
- Los errores de filtro no se muestran como «vacío»: se distinguen, se traducen (`INVALID_COLLECTION_DATA`), ofrecen «Limpiar filtros» y no reintentan una consulta inválida.

**Backend:** pareja `F-COLLECTION-EDGES` ↔ `B-COLLECTION-EDGES` cerrada (D-089/D-090):
- `search` es literal case-insensitive y escapa `%`, `_` y `\`; el frontend lo envía sin alterarlo y codifica los parámetros;
- `rarity`, `set`, `finish`, `condition`, `language`, `sort` y `direction` invalidos devuelven `400 INVALID_COLLECTION_DATA` con el sobre estandar, que la UI muestra como error traducido;
- `updated_at` llega como ISO-8601 UTC con `Z` en `GET`, `POST` y `PUT`; la fila muestra `<time datetime>` y la fecha localizada en la zona del navegador;
- límites (`COLLECTION_QUANTITY_LIMIT`) y entradas ausentes (`COLLECTION_ENTRY_NOT_FOUND`) también tienen mensaje traducido en `errors.*`.

**Aceptación:** la colección de otro usuario no es accesible ni por URL; sin sesión se
redirige a entrar; los filtros se reflejan en la URL.

**Aparcado (2026-12-16):** import/export masivo de colección (texto/CSV). No es una
necesidad del constructor de mazos; solo tendría sentido si la colección pasa a ser un
inventario grande con migración desde Moxfield/Archidekt o si se quiere garantizar la
salida de datos. Requiere endpoint de backend y UI.

---

## 7. Cuenta y acceso — Hecho

Login, registro, verificación, reset, confirmación de correo nuevo, perfil, contraseña y
correo. No se toca salvo que cambie el contrato.

---

## 8. Etiquetado canónico de cartas — `F-CARD-TAGS` — Hecho

Pareja `B-CARD-TAGS` ↔ `F-CARD-TAGS`: fases 1–2 backend (#24/#30), revisión documental 3.1
(playbook v0.2 y golden set v0.3 vigente: 30 casos = 13 de v0.2 conservados sin cambios + 17
nuevos de borde; v0.2 queda como histórico/referencia), etiqueta única en V28/API/UI (#55),
pipeline/revisión API 3.2 en V29 (#56), convención única de claves con guiones bajos en
V33/#63, batch endurecido en V34/#64, siembra determinista del vocabulario en V35 y UI de
panel/ficha (#25) están hechos. Producto aprobó 15 claves con etiqueta única y definición
canónica exacta en inglés; V35 siembra esas 15 claves activas/públicas y sus claves primarias
sin modelo/LLM ni Tagger, sin crear asignaciones, aliases extra, propuestas ni gaps. La UI
consume `label` único en inglés (la interfaz general mantiene ES/EN) y el panel `/card-tags`
integra la revisión de recomendaciones y consulta de huecos 3.2. Los patrones de validación y
ayudas de clave usan la convención única `^[a-z0-9]+(_[a-z0-9]+)*$` con guiones bajos, alineada
con SQL/backend/OpenAPI (V33/#63). Siguen abiertos proveedor/modelo, privacidad/residencia,
credenciales y presupuesto; el bucle de correcciones humanas 3.4 está definido y pendiente de
implementación; piloto 3.3 y Fase 6 siguen pendientes. No se ha ejecutado agente/LLM ni el
pipeline contra el catálogo; no hay todavía asignaciones automáticas. El golden set v0.3 es
referencia documental revisable e iterable, no benchmark estadístico, fixture de CI ni
autorización para ejecutar agente/LLM. Sin filtros públicos por tag, recomendador ni embeddings
en esta pareja.

**Panel admin (`/card-tags`, solo `ADMIN`)**
- Entrada propia en la navegación solo para `ADMIN`; un usuario normal no ve el enlace,
  es redirigido a `/decks` y no se llama a ninguna API admin.
- Pestañas con teclado (`←`/`→`/`Inicio`/`Fin`): vocabulario, propuestas,
  asignaciones y auditoría.
- Vocabulario: búsqueda por texto, filtros por familia, visibilidad y estado
  (`active`/`merged`), paginación real, detalle con etiqueta canónica única (`label`), definición,
  aliases, familia, visibilidad, versión y metadatos; alta, edición, añadir/quitar
  aliases y fusión en otra etiqueta con confirmación explícita de consecuencias.
- Propuestas: filtro por estado, paginación real, alta de propuesta, aprobar
  (crea el tag canónico), rechazar con nota obligatoria y fusionar con un tag existente.
- Asignaciones: carga por ID de carta, vista de evidencia (texto/Tagger/metadatos),
  intensidad, confianza, origen, versiones, bloqueo y quién/cuándo; filtros de baja
  confianza, origen automatizado y sin bloquear; corregir, añadir y quitar con
  confirmación. `PUT` guarda la corrección admin bloqueada (`source=admin`,
  `is_locked=true`).
- Auditoría: eventos del más reciente al más antiguo, filtro por `target_id`,
  paginación real y detalle JSON.
- Estados de carga, vacío, error y reintento en todas las secciones; errores traducidos
  por `code`.

**Ficha pública (`/cards/:id`)**
- Consume solo `GET /cards/:id/tags` (`PublicCanonicalCardTag[]`); no pide ni muestra
  confianza, fuente, evidencia, versiones, Tagger, afinidades ni condiciones internas.
- Bloque visible solo si hay tags: top 5 ordenados por intensidad (fuerte → media →
  débil, desempate por clave) y resto en un botón accesible «Ver todos» / «Ver menos»
  con `aria-expanded` y `aria-controls`; teclado y foco nativos.
- Intensidad con texto localizado (Fuerte/Media/Débil) y medidor visual, nunca solo
  color ni número crudo.
- Etiqueta canónica única en inglés (`label`) desde el vocabulario, sin traducirla
  ni duplicarla en i18n de interfaz; cambiar el idioma de la interfaz conserva la
  etiqueta y la identidad del tag.
- Carga con forma reservada; error aislado con reintento que no rompe la ficha ni
  oculta el resto del contenido; si la API devuelve una lista vacía no aparece bloque.

**Pruebas:** contrato de todas las operaciones admin y la lectura pública; permisos y
navegación; vocabulario, propuestas, asignaciones, recomendaciones/huecos y auditoría; top 5/resto,
etiqueta única, estados vacío/carga/error/reintento y ausencia de campos internos.
La Fase 1 se entregó antes de la siembra de vocabulario; la Fase 2 incorpora evidencia Tagger,
pero no crea asignaciones canónicas. V35 siembra de forma determinista las 15 claves aprobadas
(sin modelo/LLM ni Tagger) y la UI permite además crear y editar tags manualmente; los
formularios validan claves con guiones bajos (`^[a-z0-9]+(_[a-z0-9]+)*$`) y los
placeholders/ayudas muestran ese formato (V33/#63).

## 9. Transversal

**Alcance actual:** aplicación web. La interfaz móvil se aborda después de cerrar la web;
en esta fase no se dedican iteraciones específicas a móvil.

Se aplica en cada pantalla, no como fase final:

- **Color:** ninguna información depende solo del color. Icono + texto + forma.
- **Carga:** esqueletos con la forma final; nunca saltos de layout.
- **Error:** mensaje humano, código interno en `details`, botón de reintentar.
- **Errores de render:** frontera de error de la aplicación con recarga y vuelta al inicio.
- **URL:** filtros, orden y página en la URL; la ficha es una ruta propia `/cards/:id`.
- **Teclado:** `/` busca, Esc cierra, foco atrapado en diálogos y devuelto al origen.
- **Móvil:** objetivos de 44 px, hoja en vez de cajón, sin arrastre como única vía.
- **Buscador global:** lupa en la cabecera (oculta en la portada, que ya tiene el hero) y
  atajo `/` abren una capa con el combobox. Elegir una carta navega a `/cards/:id` con
  historial (atrás vuelve a la carta anterior); Enter lleva a `/explore?name=…`. Escape y
  el fondo cierran, y el foco vuelve a la lupa. En móvil la capa ocupa la pantalla.
- **i18n:** ES/EN desde el primer texto; nada hardcodeado. Los datos de carta no se
  traducen: el catálogo es inglés canónico (D-059).
- **Movimiento:** respeta `prefers-reduced-motion`; animaciones cortas y con propósito.

## Resumen de backend por pantalla

| Pantalla | ID front | ID backend / pareja | Necesita backend nuevo | Prioridad |
|----------|----------|---------------------|------------------------|-----------|
| Portada | `F-HOME` | `B-CATALOG` | No | — |
| Explorador | `F-EXPLORE` | `B-CATALOG` + `B-SEARCH-RELEVANCE` | No: `colors_match=within` ya existe; la relevancia fina sigue siendo opcional | Baja |
| Ficha | `F-CARD` | `B-CATALOG` | No | — |
| Mis mazos | `F-DECKS` / `F-DECKS-FILTERS` | `B-DECKS` / `B-DECK-FILTERS` | No | — |
| Editor | `F-EDITOR` / `F-EDITOR-OPS` | `B-DECKS` / `B-EDITOR-OPS` | No (bordes cerrados en `B-EDITOR-OPS`) | - |
| Enlaces privados | `F-PRIVATE-LINKS` | `B-PRIVATE-LINKS` | No | - |
| Admin de tags / tags en ficha | `F-CARD-TAGS` | `B-CARD-TAGS` | UI hecha con etiqueta única, revisión 3.2 y claves con guiones bajos. Backend fases 1–2, docs 3.1, V28, V29, V33, V34 y siembra determinista V35 hechos; bucle 3.4 definido pendiente; gate de proveedor/modelo abierto; piloto 3.3 y Fase 6 pendientes | Media |
| Colección | `F-COLLECTION` / `F-COLLECTION-EDGES` | `B-COLLECTION` / `B-COLLECTION-EDGES` | No | — |
| Cuenta | `F-AUTH` | `B-AUTH` | No | — |

## Plan de extracción de monolitos y cobertura (issue #75)

Objetivo: reducir `CardTagsPage.tsx`, `DeckPage.tsx` y `DecksPage.tsx` por fases pequeñas, sin cambiar comportamiento, rutas ni permisos. Cada fase mantiene tests por rol/texto/`data-testid` y esperas por condición.

1. **DecksPage (fase 1 hecha en #75):** `DeckCard`, `FolderCard` y `FolderGlyph` viven en `DeckLibraryCards.tsx`; la biblioteca usa carga lazy por páginas (`useInfiniteQuery`, botón «Cargar más») en lugar de recorrer todas las páginas. Siguientes extracciones: diálogos de creación/movimiento/carpetas a un componente propio y estado de filtros/consultas a un hook `useDeckLibrary`.
2. **CardTagsPage:** separar las pestañas de recomendaciones y huecos de vocabulario a componentes/hooks propios, compartir el selector de etiquetas y el diálogo de rechazo; después dividir vocabulario, propuestas y asignaciones. Los wrappers ya están aislados en `api/cardTags.ts`.
3. **DeckPage:** extraer cabecera/acciones de revisión y publicación, tablero de cartas, estadísticas/curva y diálogos de importación/exportación/compartir; mantener el estado de edición y versiones en un hook dedicado.
4. **Cobertura Vitest:** mantener pruebas de refresh entre pestañas con y sin Web Locks, logout fallido/reintento, paginación lazy con bibliotecas grandes, ficha multicolor, revisión admin de etiquetas y configuración estática de cabeceras. No bajar los umbrales actuales (76/70/67/79) y subirlos cuando la suite lo permita.

## Deudas declaradas

- El filtro por carpeta actual de `Mis mazos` sigue en cliente porque no está en el contrato de resúmenes.
- El buscador puede pedir cartas únicas con `unique=true`; las sugerencias de la portada
  aún agrupan impresiones en cliente.
- El porcentaje de calidad del mock no se reproduce: no hay fórmula detrás.

## Decisiones aparcadas

- **Localización de cartas (D-059).** El catálogo se trata como solo inglés: `card_name`,
  `card_text` y `type_line` son el dato canónico y la UI no los traduce. No hay selector
  de idioma de carta, ni búsqueda por nombre traducido, ni texto de reglas traducido.
  `cards.language` es metadato de la impresión física, no el idioma de la carta. Se
  retoma cuando la base de datos real y el hosting estén cerrados: spike de `all_cards`
  filtrado a `es`+`en`, esquema de textos impresos, búsqueda bilingüe y preferencia de
  idioma de carta separada de la de interfaz. Detalle, motivos y boceto en
  `docs/DECISION_LOG.md` (D-059).
- **Preview ligero de carta (D-060).** Tarjeta flotante con imagen, nombre, coste y tipo
  al pasar el ratón o enfocar, sin acciones, para comparar en listas densas. No se
  implementa ahora: la rejilla ya muestra la imagen y el clic abre la ficha. Se retoma
  solo si al usar el explorador o el editor en lista compacta comparar resulta lento.
- **Identidad visual, logo y rediseño de interfaz (D-086).** Aparcado (2026-12-17) hasta
  terminar todas las funcionalidades web que el usuario quiera. No se invierte ahora en
  tema, logo ni rediseño: se mantiene el estilo provisional actual y las reglas de
  consistencia D-084/D-085; solo se aceptan fixes funcionales, accesibilidad y bugs. Al
  retomar: 3 adjetivos de producto, referencias y anti-referencias, brief de identidad,
  logo/wordmark, paleta/tipografía y auditoría de ruido visual (glows, bordes, badges,
  pills, mayúsculas) a 1440 y móvil.
