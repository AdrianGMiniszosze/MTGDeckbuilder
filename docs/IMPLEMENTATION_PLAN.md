# Plan de implementación

- **Fecha:** 2026-11-21
- **Estado:** vivo
- **Alcance:** orden de implementación del producto web/PWA, con las dependencias de backend,
  i18n, import/export, reglas y suscripción.
- **Relacionado:** `docs/DECISION_LOG.md`, `docs/CARD_DETAIL_API_GAPS.md`,
  `docs/PRODUCTION_READINESS.md`, `docs/DECK_VALIDATION_MODEL.md`
- **Estado operativo (2026-12-17):** para el backlog actual, estado por capa y parejas
  backend/frontend usar `docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`.
  Este documento conserva la visión de producto y el orden de fases; varias fases antiguas
  (14–17 y parte de 18) ya están cerradas, asi que no usarlo solo para responder “que falta”.

## 1. Punto de partida

### Cerrado en la maqueta web

- Landing.
- Explorar / resultados.
- Detalle de carta: reglas, legalidades, rulings, impresiones y añadir a mazo.

### Pendiente de cerrar en web

- Mis mazos: lista maquetada el 2026-11-21 con filtros, búsqueda, crear y duplicar;
  carpetas + mazos en la misma vista, movimiento entre carpetas y máximo de dos niveles.
  Falta validarla y conectar acciones.
- Crear/editar mazo: secciones, cantidades, comandante, diagnóstico, publicación.
- Cuenta y autenticación.
- Import/export y enlaces compartidos.
- Revisión móvil: no se ha validado ninguna pantalla en móvil.
- App nativa: no entra en el MVP.

### Backend

Las fases 10–13 están cerradas. Para conectar el frontend faltan cambios de contrato ya
documentados: ficha de carta ampliada, paginación uniforme, filtro de color y contenido de
`CardDeck`.

**Backend Fase 16 (2026-12-08):** duplicado de mazo, carpetas privadas de dos niveles y
portada/orden por `added_at` implementados (D-064, D-065) con tests HTTP y JaCoCo verde.
Queda el frontend de "Mis mazos"/editor y, después, import/export de texto (Fase 17).

## 2. Principios

1. **Cerrar web antes de móvil.** La maqueta móvil debe reutilizar componentes y flujos ya
   validados; si se revisa antes, se rediseña dos veces.
2. **Contrato antes que pantalla.** No implementar una pantalla contra datos simulados que
   el API todavía no devuelve.
3. **i18n desde el primer componente real.** La maqueta puede seguir en español, pero el
   frontend definitivo no debe tener textos incrustados.
4. **Datos de Magic gratis.** El catálogo, la ficha, las rulings y la exportación del mazo
   del usuario no pueden quedar detrás de una suscripción.
5. **Import/export de texto primero.** Los links de terceros son adaptadores, no la base.
6. **Reglas y suscripción tienen puerta legal.** No bloquean el MVP, pero tampoco se
   implementan a ciegas.
7. **Una sola suscripción al principio.** Más planes después de validar retención y costes.

## 3. MVP web

El MVP que consideraría publicable:

- PWA web responsive.
- Registro, login, verificación y recuperación.
- Catálogo y ficha de carta con datos reales.
- Mis mazos y editor completo.
- Import/export de texto.
- Enlace público de mazo publicado e “Importar copia”.
- i18n con `es` y `en` como primeros locales.
- Sin suscripción, sin CR completa y sin importación por links.

La suscripción, las reglas completas, los enlaces privados y los adaptadores de terceros
van después del MVP.

## 4. Fases

### Fase 14 — Cerrar el contrato API

**Objetivo:** que el frontend pueda implementar las pantallas cerradas sin datos simulados.

Incluye:

- `Card`: `oracle_id`, set (`name`, `code`, `released_at`) y `card_faces`.
- `GET /cards/{id}/legalities`, `/rulings` y `/printings`.
- Envoltorio de paginación uniforme para `/cards` y `/decks`.
- Corrección del filtro de color por identidad, no por subcadena.
- `CardDeck` con datos de carta suficientes para editor, exportación y vista compartida.
- Contrato de enlace público y copia de mazo.

**Depende de:** nada.
**Bloquea:** fases 15–17.
**Tamaño:** L.
**Cierre:** `openapi.yml` actualizado, tests de contrato e integración, frontend sin
`cards-data.js`.

### Fase 15 — Base frontend, i18n y auth

**Objetivo:** sustituir la maqueta por la aplicación real en las tres pantallas cerradas.

Incluye:

- Elegir stack frontend y arrancar la PWA.
- Sistema de diseño basado en la maqueta.
- i18n desde el inicio: claves, plurales, fechas, números, errores por código y cambio de
  idioma. Locales iniciales `es` y `en`.
- Cliente API, manejo de sesión, refresh y rutas protegidas. Si el frontend no usa un
  proxy same-origin, debe enviar `credentials: 'include'` para recibir la cookie
  `mtg_refresh_token`; el refresh nunca se lee desde JavaScript.
- Registro, login, verificación, recuperación y cuenta.
- Landing, explorar y detalle conectados al API real.
- Estados de carga, vacío y error.

**Depende de:** fase 14.
**Tamaño:** L (stack + i18n + auth).
**Cierre:** las tres pantallas funcionan con API real y se puede cambiar de idioma.

### Fase 16 — Mis mazos y editor web

**Objetivo:** cerrar las pantallas que faltan del producto principal.

Incluye:

- Listado de mazos, crear, borrar y duplicar.
- Carpetas privadas con `parent_id`: raíz → carpeta → subcarpeta como máximo al lanzar.
  El modelo soporta más profundidad; subir el límite después no requiere migración.
- Mover mazos entre carpetas; los mazos sin carpeta viven en la raíz.
- Las carpetas no se comparten: organizan la biblioteca privada del dueño y no cambian
  la publicación del mazo.
- Portada del mazo: `cover_card_id` nullable en `decks`. Si está vacío, se usa la última
  carta añadida que no sea tierra; si no hay ninguna, se cae a la primera carta o a un
  placeholder. La portada usa el **art crop** de la carta, no la carta completa, con
  crédito de ilustración visible. Para saber “la última añadida” hace falta
  `card_deck.added_at` o un `position`; hoy la tabla no guarda ese orden. La API de carta
  también debe exponer `art_crop_url`, porque hoy solo hay `image_url` de la carta completa.
  La elección manual queda para después.
- Editor por secciones: main, sideboard, maybeboard.
- Cantidades, comandante, partner, formato y descripción.
- Autosave y guardado explícito.
- Diagnóstico de validación y publicación.
- Entradas de import/export y compartir, aunque todavía sean provisionales.
- Diseño responsive, sin cerrar aún la revisión móvil.

**Depende de:** fases 14–15.
**Tamaño:** L.
**Cierre:** ciclo completo de mazo en web: crear, editar, validar y publicar.

### Fase 17 — Import/export de texto y enlace público

**Objetivo:** mover mazos dentro y fuera de la app.

Incluye:

- Importador con dos modos: “mazo completo” y “por secciones” (main, side, maybe,
  comandante).
- Preview con resueltas, dudosas y no resueltas; corrección antes de crear.
- Crear siempre en `draft`; nunca publicar automáticamente.
- Exportación a texto: copiar al portapapeles o descargar `.txt`.
- Formatos Arena, Moxfield/Archidekt y JSON.
- Página pública de mazo publicado.
- Botón “Importar copia” para usuarios autenticados.
- Cabeceras de exportación en el idioma del formato, no en el de la UI.

**Depende de:** fases 14 y 16.
**Tamaño:** M.
**Cierre:** ida y vuelta de un mazo completo sin pérdida de secciones, comandante ni
impresiones.

### Fase 18 — Móvil y PWA

**Objetivo:** revisar y cerrar la experiencia móvil una sola vez, con los componentes ya
estables.

Incluye:

- Pruebas en dispositivos reales: landing, explorar, ficha, editor, import/export.
- Diálogos a pantalla completa, menús, filtros, selector de impresiones y pie de añadir.
- Safe areas, teclado, scroll, gestos y objetivos táctiles.
- Shell offline e instalación de la PWA.
- Rendimiento de imágenes y listas largas.
- Correcciones de responsive.

**Depende de:** fases 16–17.
**Tamaño:** M.
**Cierre:** PWA usable en móvil. **Las apps nativas se aplazan** hasta después del MVP.

### Fase 19 — Enlaces privados e importación por links

**Objetivo:** compartir borradores y traer mazos de terceros.

Incluye:

- Token de compartición para mazos privados/borrador, con caducidad y revocación.
- Vista de solo lectura y “Importar copia”.
- Adaptador de Archidekt; fallback a texto para Moxfield y ManaBox.
- Allowlist de dominios, protección SSRF, timeouts, tamaño máximo y rate limit.
- No scraping frágil ni acceso a mazos privados ajenos.

**Depende de:** fase 17.
**Tamaño:** M/L según plataforma.
**Cierre:** enlace privado funcional y al menos una fuente externa; el resto puede seguir
por texto.

### Fase 20 — Reglas del juego: índice y temas

**Objetivo:** ofrecer consulta de reglas sin copiar la CR completa.

Incluye:

- Búsqueda por número y título.
- Temas curados en varios idiomas: pila, prioridad, combate, capas, reemplazo, etc.
- Enlaces a la versión oficial y fecha de vigencia.
- Sinónimos y expansión de consultas por idioma.
- Enlaces desde rulings de carta a reglas concretas.
- Texto completo de la CR **solo si hay permiso escrito**.

**Depende de:** puerta legal de la CR.
**Tamaño:** M para índice/temas.
**Cierre:** buscador de reglas por número/tema con fuentes oficiales; la CR completa queda
aparcada.

### Fase 21 — Freemium y entitlements

**Objetivo:** monetizar sin incumplir las condiciones de Scryfall/Wizards.

Incluye:

- Un solo plan de pago inicial (Plus); Pro más adelante.
- Entitlements y límites comprobados en servidor, nunca solo en cliente.
- Billing, webhooks idempotentes, impuestos, moneda, facturas y cancelación.
- i18n de planes, precios y textos legales.
- Free tier con acceso a datos de cartas, ficha, búsqueda, editor básico e import/export
  de texto.
- Plus para estadísticas, historial, colección, alertas, enlaces privados, importación por
  links y ausencia de anuncios.
- Exportación del mazo siempre gratuita.
- Nada de paywall sobre datos de Scryfall ni sobre ver un mazo compartido.

**Estado del inventario:** el backend de colección ya está implementado (D-057): tabla
`collection_entries` (V10) y API privada `/collection` con alta/merge, cambio de cantidad,
borrado, filtros y paginación. Es inventario, no mazo, y todavía no tiene pantalla ni
wishlist. Si la fase 21 lo mete en Plus, el límite debe comprobarse en servidor.

**Depende de:** MVP web, revisión legal y decisión de precios.
**Tamaño:** L.
**Cierre:** plan Plus operativo o decisión de monetizar solo con anuncios/donaciones.

### Fase 22 — CR completa, búsqueda semántica e IA

**Estado:** aparcada.

Solo se hará si hay permiso para alojar el texto completo y un modelo de embeddings
decidido. Incluiría:

- Ingesta versionada de la CR.
- Búsqueda full-text y semántica multiidioma.
- Asistente RAG con citas obligatorias.
- Actualizaciones por versión y diff.

### Fase 23 — Identidad visual, logo y rediseño de interfaz

**Estado:** aparcada (2026-12-17) hasta cerrar todas las funcionalidades web que el usuario quiera. Ver D-086.

No se avanza mientras queden features funcionales pendientes. Al retomar: definir posicionamiento y 3 adjetivos, referencias y anti-referencias, brief de identidad, logo/wordmark, paleta/tipografía, y revisar el ruido visual (glows, exceso de bordes/badges/pills/mayúsculas), densidad y consistencia entre páginas con capturas a 1440 y móvil. El sistema actual y las reglas D-084/D-085 sirven de base provisional.

## 5. Pista paralela de producción

No es una fase de producto, pero corre en paralelo desde la fase 15:

- Staging real.
- SMTP definitivo, dominio y HTTPS.
- Proxy/ingress, CORS y cabeceras de confianza.
- Backups y restore probados.
- CodeQL y revisión de dependencias.
- Monitorización, rate limits y alertas.
- Presupuesto de imágenes/CDN.

El MVP no se publica sin esta pista.

## 6. Lo que se aplaza

| Elemento | Cuándo |
|---|---|
| App nativa iOS/Android | Después de validar la PWA móvil |
| CR completa con búsqueda | Solo con permiso escrito |
| Búsqueda semántica/IA de reglas | Después de la CR y del modelo |
| Importación por link de todas las plataformas | Después del texto y de Archidekt |
| Varios planes de suscripción | Después de validar Plus |
| Colaboración en tiempo real | Post-MVP |
| Colección y wishlist | La colección ya tiene pantalla y API (D-057); falta wishlist |
| Import/export de colección | Aparcado (2026-12-16): no es necesario para el constructor de mazos. Retomar solo si la colección se usa como inventario grande o para migrar desde Moxfield/Archidekt/CSV; requiere endpoint backend y UI. |
| Identidad visual, logo y rediseño de interfaz | Aparcado (2026-12-17, D-086): retomar cuando estén terminadas todas las funcionalidades web que el usuario quiera. Mientras tanto se mantiene el estilo provisional y solo se hacen fixes funcionales o de consistencia. |
| Precios/alertas | Post-MVP, dentro de Plus |

## 7. Puertas de decisión

- **Stack frontend e i18n:** antes de fase 15.
- **Contrato API:** antes de conectar pantallas.
- **Legal CR:** antes de fase 20.
- **Legal suscripción + Scryfall:** antes de fase 21.
- **Proveedor de pago, impuestos y moneda:** antes de fase 21.
- **Revisión móvil:** después de fase 17, antes de fase 18.
- **Producción:** staging y gates de `docs/PRODUCTION_READINESS.md`.

## 8. Próximos tres pasos

Para el estado operativo y las parejas de cada funcionalidad, la fuente viva es
`docs/backend-plan.md`, `frontend/PLAN.md` y `docs/PLAN_PAIRS.md`.

1. Cerrar los huecos MVP coordinados: `B-DECK-FILTERS`/`F-DECKS-FILTERS`,
   `B-COLLECTION-EDGES`/`F-COLLECTION-EDGES` y `B-EDITOR-OPS`/`F-EDITOR-OPS`.
2. Mantener `B-PROD`/`F-PROD` en paralelo antes de publicar.
3. Abrir las fases post-MVP (19 enlaces privados, 20 CR, 21 wishlist/Plus, 22 IA) solo al
   cruzar sus puertas legales/económicas.

La revisión móvil (`F-MOBILE-PWA`) no se adelanta: se hace cuando el editor web esté cerrado.

## 9. Deuda técnica planificada (upgrades mayores)

Dependabot ignora `version-update:semver-major` en `.github/dependabot.yml`; estas migraciones se hacen en PR dedicado cuando se decida, no como PR automáticos aislados.

| Tarea | Ámbito | Motivo / alcance | Estado |
|---|---|---|---|
| `UPGRADE-FRONTEND-TOOLCHAIN` | Frontend | Vite 8 + `@vitejs/plugin-react` 6 + TypeScript 7; TS 5.9 se conserva para `openapi-typescript` 7 codegen. Build, typecheck, tests, cobertura y checks de CI completados. | Hecho |
| `UPGRADE-SPRING-BOOT-4` | Backend | Migración a Spring Boot 4.2.1 / Framework 7.1, Jackson 3 y Testcontainers 2.0.5; sin cambios de contrato ni esquema. | Hecho |
| `STABILIZE-JACOCO-GATE` | Backend/CI | Investigar la supuesta intermitencia; conservar los suelos `99.2 % / 97.3 %` al no reproducirse en tres ejecuciones limpias y coincidir los fallos recientes con cambios backend sin cobertura suficiente (D-096). | Hecho (2026-12-21) |
