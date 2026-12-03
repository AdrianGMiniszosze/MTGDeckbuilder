# Datos de otros mazos: investigación y viabilidad

**Fecha:** 2026-11-22
**Estado:** investigación interna; fuera del roadmap (D-054)
**Alcance:** mostrar información de mazos propios y de terceros (EDHREC, MTGGoldfish,
MTGDecks, Archidekt, Moxfield, 17Lands) dentro de MTG Deckbuilder.

> **Decisión (D-054):** no se implementa ni se muestra nada. No es una fase ni una promesa
> de producto. Se conserva solo como investigación por si en el futuro la app tiene uso
> real y hay licencia para los datos. Si algún día se retoma, el orden sería agregados
> propios con consentimiento, fuentes abiertas (MTGJSON, 17Lands) y enlaces salientes;
> datos de terceros solo con licencia y nunca por scraping.

## 1. Resumen ejecutivo

Tendría sentido en el futuro si la app tiene corpus propio y licencias. **Hoy no se hace
ni se muestra nada**, ni como espejo de EDHREC ni raspando datos ajenos.

- Lo más valioso y lo más seguro es construir **estadísticas propias** con los mazos
  publicados en la app, con consentimiento y muestra mínima.
- Los datos externos que se pueden usar hoy sin fricción son **precons (MTGJSON, MIT)**,
  **datos de Limited (17Lands, CC BY 4.0)** y **datos de carta (Scryfall)**.
- EDHREC, MTGGoldfish y MTGDecks prohíben el uso comercial y la recolección automatizada en
  sus términos. Moxfield no tiene API pública y solo ofrece acceso no comercial bajo
  petición. **No son fuentes utilizables para poblar la base de datos de un producto de
  pago.**
- Archidekt tiene una API pública de lectura, pero sus términos siguen diciendo uso
  personal no comercial y prohíben construir un sitio similar o competitivo. La propia
  plantilla de importación de la fase 19 debe revisarse con permiso escrito o quedarse en
  importación por texto.
- La vía correcta para datos de terceros es **licencia o partnership**, no scraping. Una
  sola conversación con Space Cow Media cubre EDHREC, Archidekt, Cardsphere y Commander
  Spellbook.
- Si algún día se retoma sin licencia: **enlaces salientes** (“Ver en EDHREC”) e
  importación iniciada por el usuario. Enlazar no es copiar.

## 2. Qué información sería útil

### 2.1. Dentro de la app

| Función | Valor | Datos necesarios |
|---|---|---|
| “Mazos como el tuyo” | Descubrir listas parecidas por comandante, colores y formato | Mazos públicos + distancia por `oracle_id` |
| Inclusión de carta | “El 62 % de los mazos de este comandante la juega” | Agregado por comandante/formato/ventana |
| Sinergia o “lift” | “Se juega más con X de lo esperado por casualidad” | Co-ocurrencia de pares y “mazos potenciales” |
| Promedio del arquetipo | Comparar tu lista con la media | Media de copias, curva, tierras, tipos |
| Precon upgrades | “Qué añadir y qué quitar” sobre un mazo oficial | Precons + agregados propios |
| Historial personal | “Cartas que repites”, “tus tierras habituales” | Mazos del propio usuario |
| Staples por formato | “Las más jugadas en Modern” | Resultados de torneo o corpus propio |
| Comparador de mazos | Ver diferencias entre dos listas | Dos mazos normalizados |

### 2.2. Fuera de la app

- Enlace contextual a EDHREC, MTGGoldfish o MTGDecks para el comandante o arquetipo.
- Importación de **tu** mazo desde otra web, iniciada por ti.
- Datos de Limited (17Lands) para “qué carta rinde en este set”.
- Precons oficiales para partir de una base.

## 3. Qué permite cada fuente

Matriz revisada el 2026-11-22. No es asesoramiento legal.

| Fuente | API / acceso | Términos relevantes | ¿Sirve para el producto? |
|---|---|---|---|
| **EDHREC** | Sin API pública. JSON interno en `json.edhrec.com` usado por su web | Uso personal no comercial; prohíbe obras derivadas, consultas automatizadas y construir un sitio similar o competitivo | **No** para ingerir. Sí para enlazar o con licencia |
| **MTGGoldfish** | Sin API. HTML; bloquea user-agents no navegador | Uso personal no comercial; no reproducir ni publicar; `robots.txt` bloquea descargas de mazos y bots de IA | **No** para ingerir. Sí para enlazar o con licencia |
| **MTGDecks** | Sin API documentada | Uso personal no comercial; no reproducir ni explotar; `robots.txt` bloquea usuarios, TXT y scrapers | **No** para ingerir. Sí para enlazar o con licencia |
| **Archidekt** | API de lectura abierta, sin documentación oficial estable | Términos: uso personal no comercial, nada de sitios similares/competitivos, nada de recolección automatizada. El personal dijo en 2019 que era abierta y pidió atribución; en 2026 la describen como “no oficial” | **Con permiso** o importación puntual del mazo del usuario. No para poblar agregados |
| **Moxfield** | Sin API pública. API interna con Cloudflare; acceso por user-agent aprobado | Soporte indica acceso solo para ciertos usos **no comerciales** | **No**. Importación por texto o permiso explícito |
| **17Lands** | API y datasets públicos | Datasets públicos con **CC BY 4.0**; guías de uso y límites de API | **Sí**, para Limited y con atribución |
| **MTGJSON** | Descargas JSON; “All Decks” | **MIT** | **Sí**, para precons y datos de producto |
| **Scryfall** | API y bulk data | Datos e imágenes gratis con atribución; no paywall; no repackaging/proxy; hay que aportar valor | **Sí**, para cartas. No es una fuente de mazos |

### 3.1. El caso EDHREC / Space Cow Media

EDHREC pertenece a **Space Cow Media**, que también opera Archidekt, Cardsphere,
Commander Spellbook y Spellvoid (según el pie de EDHREC y sus artículos). EDHREC calcula
sus estadísticas a partir de mazos de webs de deckbuilding, no de una base propia.

Consecuencias:

- Una licencia o partnership con Space Cow Media puede cubrir varias fuentes a la vez.
- No conviene replicar su metodología con datos raspados: además del coste técnico, está
  el riesgo contractual y la dependencia.
- Si se quiere “inclusión %” y “lift”, lo limpio es construir el corpus propio o licenciar
  el suyo.

## 4. Qué se puede construir sin licencia

### 4.1. Precons oficiales (MTGJSON, MIT)

MTGJSON publica los mazos preconstruidos en “All Decks” con licencia MIT. Permite:

- “Mejora tu precon”: añadir/quitar sobre una lista oficial.
- Punto de partida para usuarios nuevos.
- Comparar el precon con el promedio de la comunidad.

Es la fuente externa más limpia para empezar.

### 4.2. Limited (17Lands, CC BY 4.0)

17Lands publica datasets de draft y juegos con CC BY 4.0. No son mazos construidos, pero
sirven para:

- “Esta carta tiene mejor win rate en draft de lo que parece”.
- Recomendaciones de picks y colores en Limited.
- Contexto de set.

Requiere atribución visible y respetar sus guías de API.

### 4.3. Enlaces salientes

Un botón “Ver en EDHREC” o “Ver en MTGGoldfish” es legal y útil: no copia datos, da
contexto y evita mantener integraciones frágiles. Es la opción por defecto hasta que haya
licencia.

### 4.4. Importación iniciada por el usuario

La fase 19 ya contempla importar por enlace. Matices:

- Importar **el mazo propio** que el usuario pega es distinto de recolectar el catálogo.
- Aun así, Archidekt y Moxfield restringen el uso comercial y automatizado.
- La opción más segura es **texto/pegado** como vía principal; el enlace, como extra con
  permiso o con el adaptador de Archidekt revisado.
- Nunca importar mazos privados ajenos ni hacer crawling masivo.

## 5. Datos propios: la vía principal

### 5.1. Consentimiento y privacidad

Antes de agregar mazos de usuarios:

- Los términos deben dar licencia para usar mazos **publicados** en estadísticas
  agregadas.
- Los mazos privados y borradores nunca entran.
- Anonimizar: no mostrar autor si no lo pidió; no permitir inferir personas con muestras
  pequeñas.
- Muestra mínima (por ejemplo, 20-30 mazos) antes de enseñar un porcentaje.
- Opt-out claro y borrado en cascada.
- GDPR: un mazo puede ser dato personal si va unido a una cuenta. Los agregados con
  `n` pequeño pueden desanonimizar.

### 5.2. Normalización

- Identidad por `oracle_id`, no por nombre ni impresión.
- Secciones: main, sideboard, maybeboard, comandante, companion. Para estadísticas,
  excluir maybeboard y mazos incompletos.
- Excluir borradores y mazos con errores de validación.
- Deduplicar por hash de contenido normalizado; decidir si las copias cruzadas entre
  usuarios cuentan una o varias veces.
- Separar por formato, comandante, identidad de color y, si existe, bracket/power level.
- Ventana temporal (30/90 días) y snapshot por set.

### 5.3. Métricas

- **Inclusión**: mazos con la carta / mazos que podían jugarla.
- **Copias medias**: solo sobre mazos que la juegan.
- **Lift**: co-ocurrencia observada / esperada. Necesita “mazos potenciales” y muestra
  grande; es la métrica más cara y la más fácil de malinterpretar.
- **Composición**: curva, tierras, tipos, roles, precio.
- **Muestra y fecha**: siempre visibles (“n=128, últimos 90 días”).

No inventar un “score” único. Un número sin metodología erosiona la confianza.

## 6. Arquitectura propuesta

### 6.1. Ingesta

```
mazos publicados (propios)
        │  normalizar, deduplicar, excluir borradores
        ▼
snapshot por ventana  ──►  agregados (tablas/materialized views)
        ▲
precons MTGJSON (MIT) ──►  catálogo de precons
        ▲
17Lands (CC BY) ───────►  stats de Limited
        ▲
licencia externa ──────►  agregados de terceros (solo si hay contrato)
```

Job nocturno, idempotente, con métricas de filas leídas/descartadas. Los datos externos
nunca deben bloquear el arranque ni la edición.

### 6.2. Modelo mínimo

- `card_inclusion(format, commander_oracle_id, oracle_id, window, deck_count,
  total_decks, avg_copies)`.
- `deck_pair_stats` solo para el top-N de pares por comandante, no todos los pares.
- `precon` y `precon_card` para MTGJSON.
- `format_staples(format, window, oracle_id, deck_count, total_decks, avg_copies)`.
- Vistas materializadas para el editor; refresco programado.

### 6.3. API

- `GET /decks/{id}/similar` — mazos parecidos.
- `GET /decks/{id}/comparison` — diferencias con la media.
- `GET /cards/{id}/stats?format=&commander=` — inclusión y copias.
- `GET /stats/staples?format=` — staples.
- `GET /precons` y `GET /precons/{id}/upgrades`.
- Todo con `n`, ventana y fuente; sin datos si no hay muestra.

### 6.4. Rendimiento

- Calcular agregados fuera de la petición.
- Índices por `(format, commander_oracle_id, window)` y por `oracle_id`.
- Cachear respuestas del editor por hash del mazo + ventana.
- 100 cartas por mazo: el cálculo de una lista es trivial; el coste está en el corpus.

## 7. UX

- **Editor**: panel “Comunidad” plegable, no un popup que interrumpa. 3-5 sugerencias
  accionables, con “por qué”, muestra y filtro para ver candidatas.
- **Ficha de carta**: “Incluida en el 62 % de los mazos de Y (n=1.240)”.
- **Mazo**: “Comparar con el promedio” y “Mazos similares”, sin convertirlo en una nota
  escolar.
- **Explorar**: filtros por comandante, colores, bracket y precio; ordenar por inclusión.
- **Enlaces externos**: “Ver en EDHREC” / “Ver en MTGGoldfish”, con atribución y sin
  copiar cifras.
- **Vacío**: si no hay muestra, decirlo. No rellenar con números inventados.
- **i18n**: textos por código y parámetros; nombres de cartas y formatos aparte.

## 8. Riesgos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Incumplir términos de terceros | Bloqueo, cese, responsabilidad | No scraping; licencia; enlaces |
| Derechos de base de datos (UE) | Reclamación aunque el dato sea “un hecho” | Licencia; agregados propios |
| Sesgo del corpus | Consejos malos | Muestra mínima, segmentación, ventana |
| Falsa precisión | Pérdida de confianza | `n`, rangos, explicar metodología |
| Homogeneización | Menos creatividad | Sugerencias, no imposiciones; no mostrar la media como verdad |
| Dependencia de un tercero | Te quedas sin datos | Corpus propio; enlaces; varios proveedores |
| Privacidad | Datos personales en agregados | Opt-in, anonimizar, `n` mínimo, borrado |
| Coste de mantenimiento | Integraciones frágiles | Empezar por lo estable: MTGJSON, 17Lands, propio |

## 9. Qué habría que hacer si algún día se hiciera

Nada de esto está aprobado ni en el plan. Es solo el orden técnico si se decidiera abrir
la línea.

### Paso A — Datos propios mínimos (M, 4-8 semanas)

- Consentimiento en términos y opt-out.
- Normalización y deduplicación de mazos publicados.
- Agregado de inclusión y composición con `n` mínimo.
- `GET /decks/{id}/similar` y “cartas habituales”.
- UI en editor y ficha.

### Paso B — Fuentes abiertas (S-M)

- Precons MTGJSON y “mejora tu precon”.
- 17Lands para Limited, con atribución.
- Enlaces salientes a EDHREC/Goldfish/MTGDecks.

### Paso C — Licencia/partnership (negocio, no solo ingeniería)

- Contactar con Space Cow Media (EDHREC, Archidekt, Cardsphere, Commander Spellbook).
- Contactar con MTGGoldfish y MTGDecks si se quiere meta construido.
- Sin contrato, no ingerir.

### Paso D — IA y comparador avanzado

- Recomendaciones sobre el corpus propio y los agregados.
- Explicaciones y ranking; nunca inventar cartas ni legalidad.

## 10. Si algún día se retoma

No es una fecha, es una condición. Solo tendría sentido si se cumplen las tres primeras:

- Hay corpus propio: existen mazos publicados suficientes para formar muestras de al menos
  ~30 mazos por comandante/formato en los casos más consultados.
- Los términos de la app ya permiten usar mazos publicados en agregados anonimizados, con
  opt-out y borrado.
- Hay tiempo de producto para mantener la agregación y la UI, no solo para lanzarla.

Y, solo para datos de terceros:

- Existe licencia o permiso escrito, o se limita a fuentes abiertas (MTGJSON, 17Lands) y
  enlaces salientes.

Si no se cumple, no se enseña nada.

## 11. Veredicto

- **¿Tiene sentido?** Sí, pero solo como posibilidad futura; hoy no se implementa ni se
  muestra. “Mazos como el tuyo” e “inclusión de carta” encajarían con el editor y el
  diagnóstico si algún día hay corpus y licencia.
- **¿Se puede hacer con datos de EDHREC/Goldfish/MTGDecks?** No sin licencia. Sus términos
  son de uso personal no comercial y prohíben la recolección automatizada.
- **¿Se puede hacer sin ellos?** Sí, con corpus propio, precons MIT y 17Lands CC BY.
- **¿Merece la pena el scraping?** No. Es frágil, arriesgado y convierte el producto en
  una copia dependiente.
- **Hoy:** no se hace ni se muestra nada. Queda como investigación interna.
- **Si algún día:** datos propios y enlaces primero; licencias después; IA al final.

## 12. Fuentes consultadas

- EDHREC — Terms of Service: <https://edhrec.com/terms>
- EDHREC — FAQ: <https://edhrec.com/faq>
- EDHREC — entrevista al equipo (2026): <https://edhrec.com/articles/site-redesign-interview>
- MTGGoldfish — Terms of Use: <https://www.mtggoldfish.com/policies/terms-of-use>
- MTGGoldfish — robots.txt: <https://www.mtggoldfish.com/robots.txt>
- MTGDecks — Terms: <https://mtgdecks.net/pages/terms>
- MTGDecks — robots.txt: <https://mtgdecks.net/robots.txt>
- Archidekt — Terms of Service: <https://archidekt.com/terms>
- Archidekt — hilo sobre la API (2019): <https://archidekt.com/forum/thread/40557>
- Moxfield — términos (SPA): <https://moxfield.com/help/terms>
- Moxfield — acceso no comercial comentado por soporte: <https://www.reddit.com/r/Moxfield/comments/1ubbry2/deck_api_no_longer_works>
- 17Lands — datasets públicos (CC BY 4.0): <https://17lands.com/public_datasets>
- 17Lands — guías de uso: <https://17lands.com/usage_guidelines>
- MTGJSON — All Decks: <https://mtgjson.com/downloads/all-decks/>
- MTGJSON — licencia MIT: <https://mtgjson.com/license>
- Scryfall — API y uso de datos: <https://scryfall.com/docs/api>

> Este documento es investigación de producto y cumplimiento, no asesoramiento legal. Antes
> de ingerir datos de terceros o monetizar agregados, conviene una revisión con abogado.
