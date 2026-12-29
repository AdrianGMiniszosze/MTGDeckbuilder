# E2E smoke (Playwright)

Un único flujo real contra backend + frontend:

registro → verificación por email (Mailpit) → login → crear mazo → buscar carta →
ficha → añadir a mazo → importar lista → enviar a revisión → admin aprueba →
el propietario ve la notificación.

## Requisitos

- `infra/docker-compose.yml`: `db` y `mailpit` levantados (`localhost:5433` y
  `localhost:8025`).
- Catálogo importado con al menos `Lightning Bolt` (el flujo lo busca y lo importa).
- Backend real (`dev`) en `http://localhost:8080` y frontend Vite en
  `http://localhost:3101`.
- Un administrador existente. Si partes de una base vacía, arranca el backend con
  `BOOTSTRAP_ADMIN_ENABLED=true`, `BOOTSTRAP_ADMIN_USERNAME`,
  `BOOTSTRAP_ADMIN_EMAIL` y `BOOTSTRAP_ADMIN_PASSWORD`; después desactívalo.
- El formato `Casual` existe tras Flyway (`V3__deck_validation_model.sql`).

## Ejecución

```bash
cd e2e
npm install
npx playwright install chromium

$env:E2E_ADMIN_USERNAME = "admin"
$env:E2E_ADMIN_PASSWORD = "tu-password-admin"
npm test
```

Variables opcionales:

| Variable | Defecto | Uso |
|---|---|---|
| `E2E_BASE_URL` | `http://localhost:3101` | Frontend |
| `E2E_MAILPIT_URL` | `http://localhost:8025` | API de Mailpit para leer el token de verificación |
| `E2E_ADMIN_USERNAME` | `admin` | Usuario administrador |
| `E2E_ADMIN_PASSWORD` | — (obligatoria) | Contraseña del administrador |

Cada ejecución crea un usuario y un mazo nuevos con sufijo único. La configuración
usa `retries: 0`; los fallos no se ocultan con reintentos.

En local, el frontend se arranca con `npm run dev` en `frontend/` para usar el proxy
`/api-proxy` hacia `http://localhost:8080`. En CI, `.github/workflows/ci.yml` ejecuta
este flujo completo como job obligatorio `E2E Smoke`: levanta PostgreSQL y Mailpit con
Compose, arranca backend y frontend, siembra un `Lightning Bolt` y ejecuta Playwright con
servidor de correo real simulado, incluyendo verificación, refresh, validación, enlace
privado, copia y logout. El smoke de staging (cabeceras de seguridad y atributos de
cookie `HttpOnly/Secure/SameSite=Strict`) se define en `staging-smoke.mjs` y
se ejecuta manualmente contra un entorno desplegado. El `Path` esperado depende
del tipo de despliegue:

- **Proxy same-origin con prefijo `/api` (por defecto):** `STAGING_API_URL` es
  `<STAGING_WEB_URL>/api` si no se define, y la cookie debe llegar con
  `Path=/api/auth`. `STAGING_COOKIE_PATH` puede omitirse o valer `/api/auth`.
- **API expuesta en la raíz:** define `STAGING_API_URL` con la URL raíz de la API y
  `STAGING_COOKIE_PATH=/auth`.

Si `STAGING_COOKIE_PATH` se omite, el valor por defecto es `/api/auth`. El workflow
`Staging Smoke` reenvía la variable del environment `staging`
(`STAGING_COOKIE_PATH`, con `/api/auth` por defecto); usa `/auth` solo si la API se
sirve en la raíz.

```bash
cd e2e
STAGING_WEB_URL=https://staging.example.test \
STAGING_API_URL=https://staging.example.test/api \
STAGING_COOKIE_PATH=/api/auth \
STAGING_ADMIN_USERNAME=... STAGING_ADMIN_PASSWORD=... \
npm run test:staging
```

Las pruebas del helper de validación de cookie (paths `/auth`, `/api/auth`, ruta
incorrecta y mapeo del workflow) se ejecutan con:

```bash
cd e2e
npm run test:staging-helper
```

También se ejecutan en el job `Frontend` de CI. El smoke real contra staging
sigue sujeto a que exista un entorno desplegado.

El smoke también se puede lanzar desde GitHub Actions con `workflow_dispatch`
(workflow `Staging Smoke`), usando el environment `staging` y sus
variables/secretos. Requiere un entorno desplegado con HTTPS y credenciales
válidas; no se ejecuta en cada PR.
