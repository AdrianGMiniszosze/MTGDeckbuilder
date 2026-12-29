# Matriz de parejas backend <-> frontend

- **Fecha:** 2026-12-18
- **Estado:** vivo
- **Planes:** `docs/backend-plan.md` (backend) y `frontend/PLAN.md` (frontend)
- **Uso:** cuando se pregunte por una fase, ID o funcionalidad, consultar esta matriz y
  responder tambien por la pareja: IDs, estado de ambos lados y bloqueo/dependencia si existe.
  Si no hay pareja, decirlo explicitamente.

## MVP base (implementado)

| Backend | Estado | Frontend | Estado | Notas |
|---|---|---|---|---|
| `B-AUTH` | Hecho | `F-AUTH` | Hecho | Login/registro/refresh cookie/recuperacion/cuenta/admin; D-046–D-058 |
| `B-CATALOG` | Hecho | `F-HOME` | Hecho | Portada: sets recientes y carta aleatoria |
| `B-CATALOG` | Hecho | `F-EXPLORE` | Hecho | Explorador: filtros URL, color `within`, paginacion; relevancia opcional en `B-SEARCH-RELEVANCE` |
| `B-CATALOG` | Hecho | `F-CARD` | Hecho | Ficha completa: legalidades, rulings, impresiones con `q`, caras/layout |
| `B-DECKS` | Hecho | `F-DECKS` | Hecho | Biblioteca, carpetas, portada, crear/renombrar/duplicar/mover/eliminar, estados y avisos basicos |
| `B-DECKS` | Hecho | `F-EDITOR` | Parcial | Editor: secciones, cantidades, acabados, comandante/companion, diagnostico, revision, import/export, portada; bordes en `B-EDITOR-OPS` |
| `B-DECKS` | Hecho | `F-REVIEWS` | Hecho | Cola de revision admin, aprobar/rechazar y notificaciones in-app |
| `B-DECKS` | Hecho | `F-IMPORT-EXPORT` | Hecho | Importar lista en backend; exportar en cliente; enlace publico y duplicar copia de publicado |
| `B-COLLECTION` | Hecho | `F-COLLECTION` | Hecho | Inventario privado `/collection`; bordes en `B-COLLECTION-EDGES` |
| `B-DATA-IMPORT` | Hecho | — | — | Importador Scryfall y migraciones; sin pantalla propia, alimenta todas las vistas |
| — | — | `F-UI-CROSS` | Hecho/Continuo | i18n ES/EN, accesibilidad, teclado, consistencia visual D-084/D-085; sin pareja backend |

## Huecos MVP coordinados (backlog activo)

| Backend | Estado back | Frontend | Estado front | Prioridad | Nota de pareja |
|---|---|---|---|---|---|
| `B-DECK-FILTERS` | Hecho | `F-DECKS-FILTERS` | Hecho | Backend y frontend completos: `name`/`has_issues`/`validation_status`/`include_validation`, filtros servidor y avisos legibles en `Mis mazos` (D-087/D-088) |
| `B-EDITOR-OPS` | Hecho | `F-EDITOR-OPS` | Hecho | Media | Backend y frontend completos (D-091/D-092): `POST /decks/{id}/cards/move`, `PUT /decks/{id}/cards/{card_id}` con cantidad absoluta, `version` + `If-Match` en escrituras y `409 STALE_DECK_VERSION` traducido con «Recargar mazo» |
| `B-COLLECTION-EDGES` | Hecho | `F-COLLECTION-EDGES` | Hecho | Baja | Backend y frontend completos: `search` literal con `%`/`_`/`\`, filtros invalidos `400 INVALID_COLLECTION_DATA` traducidos y separados del vacio, y `updated_at` UTC ISO-8601 con `Z` mostrado en hora local (D-089/D-090) |
| `B-SEARCH-RELEVANCE` | Opcional | `F-SEARCH-RELEVANCE` | Opcional | Baja | Relevancia fina y sugerencias `unique`; no bloquea MVP |
| `B-CARD-TAGS` | Fases 1–2, revisión documental 3.1, etiqueta única, pipeline/revisión API 3.2, claves V33, batch V34 y siembra V35 hechos; bucle 3.4 definido pendiente; fases 3.3 y 6 pendientes | `F-CARD-TAGS` | Hecho (UI 3.2 integrada) | Media | #24/#30 entregan modelo canónico y evidencia Tagger; #25 completa admin y ficha; #55 unifica la etiqueta en inglés; #56 añade V29, pipeline aislado y API admin de revisión; #63 normaliza claves con guiones bajos en V33; #64 endurece el batch en V34; #104/V35 siembra el vocabulario v0.2 de forma determinista (15 claves activas/públicas y sus claves primarias, sin modelo/LLM ni Tagger). La UI admin de `/card-tags` revisa recomendaciones y consulta huecos de vocabulario. Playbook v0.2 y golden set v0.3 aprobados; v0.3 es el golden set vigente (30 casos: 13 de v0.2 conservados sin cambios + 17 nuevos de borde) y v0.2 queda como histórico/referencia. Son referencia documental revisable e iterable, no benchmark estadístico, fixture CI ni autorización para ejecutar agente/LLM. Gate de proveedor/modelo abierto (privacidad/residencia, credenciales y presupuesto). Vocabulario v0.2 sembrado en V35; no se ha ejecutado agente/LLM. Bucle 3.4 definido y pendiente; piloto 3.3 y Fase 6 pendientes. Filtros, recomendador y embeddings fuera |

## Post-MVP / aparcado

| Fase | Backend | Estado back | Frontend | Estado front | Nota de pareja |
|---|---|---|---|---|---|
| 19 | `B-PRIVATE-LINKS` | Hecho (D-092) | `F-PRIVATE-LINKS` | Hecho (D-094) | Backend y frontend completos: enlaces privados con hash SHA-256, vista publica saneada de solo lectura, copia privada version 1, `POST /decks/{id}/import-url` con Archidekt allowlisted/SSRF/timeouts/tamano y fallback `IMPORT_URL_UNSUPPORTED` para Moxfield/ManaBox; UI de enlaces privados, vista `/shared/decks/:token`, importar copia e importador por URL |
| 20 | `B-RULES-CR` | Aparcado (puerta legal) | `F-RULES-CR` | Aparcado (puerta legal) | Indice/temas de CR y fuentes oficiales; texto completo solo con permiso |
| 21 | `B-WISHLIST-PLUS` | Aparcado (legal/precio) | `F-WISHLIST-PLUS` | Aparcado (legal/precio) | Wishlist, entitlements/límites en servidor y billing; coleccion base ya hecha |
| 22 | `B-SEMANTIC-AI` | Aparcado | `F-SEMANTIC-AI` | Aparcado | Embeddings/RAG de CR; depende de CR y modelo |
| Aparcado | `B-COLLECTION-IMPORT-EXPORT` | Aparcado | `F-COLLECTION-IMPORT-EXPORT` | Aparcado | Import/export masivo de coleccion; solo si se retoma como inventario grande/salida de datos |

## Operacion, despliegue y solo frontend

| Backend | Estado back | Frontend | Estado front | Nota de pareja |
|---|---|---|---|---|
| `B-PROD` | Pendiente (gates de release) | `F-PROD` | Pendiente (gates de release) | Hosting/DNS/TLS, SMTP/secretos, ingress y rate limit tras proxy, bootstrap admin, backups/restore, monitorizacion, CI/CodeQL y smoke de staging; no es feature de UI |
| — | — | `F-MOBILE-PWA` | Pendiente (Fase 18) | Revision movil y PWA offline; sin pareja backend propia, depende de `F-PROD`/`B-PROD` para hosting |
| — | — | `F-IDENTITY` | Aparcado (D-086) | Identidad visual/logo/rediseno; se retoma cuando terminen las funcionalidades web |

## Deuda técnica planificada (upgrades mayores)

Sin pareja backend/frontend; tareas independientes planificadas en `docs/IMPLEMENTATION_PLAN.md` sección 9. Dependabot ignora `semver-major`.

| Tarea | Capa | Estado | Nota |
|---|---|---|---|
| `UPGRADE-FRONTEND-TOOLCHAIN` | Frontend | Hecho | Sin pareja backend/frontend; TS 5.9 para codegen, TypeScript 7 para typecheck/build |
| `UPGRADE-SPRING-BOOT-4` | Backend | Hecho | Spring Boot 4.2.1 + Framework 7.1 + Jackson 3 + Testcontainers 2.0.5; sin pareja backend/frontend |
| `STABILIZE-JACOCO-GATE` | Backend/CI | Hecho | Sin pareja backend/frontend; investigación D-096: tres ejecuciones limpias estables, sin bajar los suelos |

## Como notificar una pareja

- **Backend preguntado:** responder estado backend y añadir "Pareja frontend: `F-...`
  (`Hecho|Parcial|Pendiente|Opcional|Aparcado`)" con el bloqueo si existe.
- **Frontend preguntado:** responder estado frontend y añadir "Pareja backend: `B-...`
  (`Hecho|Parcial|Pendiente|Opcional|Aparcado`)" con contrato/endpoint pendiente si existe.
- **Sin pareja:** indicar "Sin pareja backend/frontend" y si es una tarea solo de esa capa.
