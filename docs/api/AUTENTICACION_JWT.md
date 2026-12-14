# Etapa 1 · Autenticación sin sesión

La API autentica mediante JWT firmado HS256 usando Spring Security Resource Server/Nimbus.
No crea una sesión HTTP ni acepta una sesión antigua como autenticación. Las reglas del negocio
y restricciones por rol se conservan. Cada petición valida firma, emisor y vencimiento, y consulta
la cuenta por su ID para rechazar cuentas eliminadas/inactivas y aplicar el rol actualizado.
Esta consulta no es una sesión: la base contiene el estado del negocio, no sesiones de acceso.

## Configuración

| Variable de entorno | Uso |
|---|---|
| `JWT_SECRET` | Clave aleatoria en Base64 de al menos 32 bytes. No incluirla en Git ni Postman. |
| `JWT_ISSUER` | Emisor esperado; predeterminado `convocatorias`. |
| `JWT_LIFETIME_SECONDS` | Duración entre 60 y 3600 segundos; predeterminado 900 (15 minutos). |

Si no se proporciona `JWT_SECRET`, se genera una clave aleatoria temporal en memoria y se registra
una advertencia **sin imprimir la clave**. Todos los tokens dejan de funcionar tras reiniciar.
Para un despliegue estable, configurar una clave persistente protegida en todas las instancias.
HTTPS es necesario fuera del entorno local. No usar una contraseña humana como clave.

Generar y configurar una clave para la terminal actual:

```powershell
# PowerShell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
```

```bash
# Bash con OpenSSL
export JWT_SECRET="$(openssl rand -base64 32)"
```

La variable debe estar configurada en la terminal donde se inicia el backend. No es necesario
modificar `.env` ni cambiar datos existentes.

## Inicio local

Requisitos: Java 17+, Node 22.12+ y PostgreSQL. Desde la raíz, `docker compose up -d` inicia
la base configurada en `compose.yaml`. Usar `local-demo` solo en una base desechable de desarrollo;
ver [adopción de una base existente](../DESARROLLO.md#base-existente-antes-del-primer-arranque).
No borrar volúmenes ni usar la base real para pruebas de escritura.

Backend, desde `backend`:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local-demo"
```

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local-demo
```

Frontend, desde `frontend`, en otra terminal:

```bash
npm ci
npm run dev
```

API: `http://localhost:8080/api/v1`. Frontend: `http://localhost:5173`.
Las cuentas demo son `jefatura@demo.pe`, `voluntario@demo.pe` y `maria@demo.pe`;
contraseña exclusivamente demo: `convocatorias`.

## Contrato de autenticación

`POST /api/v1/auth/login`, sin cookies ni cabecera CSRF:

```json
{"email": "jefatura@demo.pe", "password": "convocatorias"}
```

Respuesta HTTP 200 (valores ilustrativos):

```json
{
  "accessToken": "<JWT firmado>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": "<UUID>",
    "name": "Jefatura",
    "email": "jefatura@demo.pe",
    "role": "JEFATURA",
    "graduated": false
  }
}
```

La respuesta lleva `Cache-Control: no-store`. No se devuelve contraseña.
Para `GET /auth/me` y el resto de endpoints protegidos:

```http
Authorization: Bearer <accessToken>
```

- Login con credenciales incorrectas: HTTP 401.
- Token ausente, inválido, expirado o cuenta inactiva: HTTP 401.
- Cuenta autenticada sin permisos: HTTP 403.
- `/auth/csrf` ya no forma parte del contrato. No se deben ejecutar los antiguos scripts CSRF.
- El token no se acepta desde parámetros de URL.

## Frontend y cierre

El cliente guarda el token **solo en memoria**, añade Bearer en las peticiones de API y usa
`credentials: omit`. Al recargar la página vuelve a pedir login. No usa `localStorage` ni
`sessionStorage`. Fotos, PDFs y evidencias privadas se solicitan con Bearer y se muestran/descargan
mediante URLs temporales de objetos Blob; nunca mediante un token en la URL.

Al recibir 401, se descartan el token y la caché privada y se vuelve al login. Un 403 no cierra
la autenticación. Salir borra el token del cliente, incluso si la petición de logout falla.

`POST /auth/logout` requiere Bearer, pero **no revoca una copia del JWT**. Esa copia seguirá
siendo válida hasta expirar, salvo desactivación/eliminación de la cuenta o rotación de clave.
No hay refresh tokens ni lista de revocación. No presentar el logout como revocación inmediata.

## Pruebas

Desde `backend`, ejecutar:

```bash
./mvnw -Dtest=JwtSecurityTest test
./mvnw test
```

`JwtSecurityTest` usa MockMvc, JWT reales y dobles Mockito; no necesita PostgreSQL.
Prueba emisión sin sesión/cookie, credenciales incorrectas, sesión antigua, firma manipulada,
token malformado/expirado, emisor y sujeto incorrectos, cuentas inactivas/eliminadas,
permisos actualizados, logout y configuración insegura.

Las pruebas HTTP/ORM requieren `TEST_DB_URL` apuntando a una base **exclusiva de pruebas**.
No considerar las pruebas omitidas como aprobadas. Los reportes JUnit están en
`backend/target/surefire-reports/`.

Desde `frontend`: `npm test`, `npm run check` y `npm run build`.
Las pruebas con fetch simulado no sustituyen la ejecución de Postman o Selenium.
El helper de Selenium utiliza el cliente de la aplicación mediante el servidor **Vite de desarrollo**
(`npm run dev`, `/src/api.ts`); no ejecutarlo contra un bundle estático.

## Colecciones y documentación anteriores

Las colecciones existentes y `convocatorias-listado.openapi.yaml` se conservan durante esta etapa.
Sus scripts de sesión/CSRF y su descripción de seguridad son del contrato anterior y **todavía no
son compatibles con JWT**. Se actualizarán en las etapas de Swagger y Postman.
No importar evidencia anterior como resultados de la versión JWT.
