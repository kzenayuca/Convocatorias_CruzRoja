# Etapa 2 · OpenAPI y Swagger

## Enfoque y alcance

Se utiliza **code-first**: springdoc 2.6.0 (compatible con Spring Boot 3.3.x) genera OpenAPI 3.0
a partir de los controladores Spring MVC. Las anotaciones de documentación permanecen en la
frontera HTTP; no se agregan dependencias Swagger al dominio ni a la aplicación.

Se documentan los once controladores y sus operaciones, incluyendo autenticación, cuentas,
ciclo anual, configuración institucional, convocatorias, inscripción/asignación, asistencia,
reportes, justificaciones/reemplazos, materiales, notificaciones/comunicados y salud.

No se crean ni modifican tablas para generar el contrato.

Se entrega también [`convocatorias.openapi.yaml`](convocatorias.openapi.yaml): contrato integral
generado y validado, con **68 rutas y 77 operaciones** y servidor local `http://localhost:8080`.
No confundirlo con el YAML parcial del listado.

## Abrir la documentación

Iniciar el backend como se indica en [AUTENTICACION_JWT.md](AUTENTICACION_JWT.md).

| Recurso | URL local |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Contrato general JSON | http://localhost:8080/v3/api-docs |
| Contrato general YAML | http://localhost:8080/v3/api-docs.yaml |
| Membresía | http://localhost:8080/v3/api-docs/membresia |
| Administración | http://localhost:8080/v3/api-docs/administracion |
| Operaciones | http://localhost:8080/v3/api-docs/operaciones |
| Comunicaciones | http://localhost:8080/v3/api-docs/comunicaciones |

Swagger permite seleccionar la especificación por módulo. Las etiquetas agrupan las features.
La documentación es pública, **las APIs de negocio siguen protegidas**.
Para deshabilitar Swagger y los documentos generados en un despliegue, establecer
`API_DOCS_ENABLED=false` antes de iniciar el backend.

## Autenticarse desde Swagger

1. Abrir la especificación de Membresía.
2. Expandir `POST /api/v1/auth/login` → **Try it out**.
3. Enviar las credenciales demo únicamente sobre el entorno de desarrollo.
4. Copiar el campo `accessToken` de la respuesta.
5. Pulsar **Authorize**, pegar solo el token (sin escribir `Bearer`) y confirmar.
6. Ejecutar `GET /api/v1/auth/me` o una operación permitida al rol.
7. Si vence el token, iniciar sesión y autorizar nuevamente.

Swagger no persiste la autorización entre recargas. El login y el registro son públicos;
las demás operaciones de negocio requieren JWT. El botón de logout no revoca copias del token:
retirar también la autorización desde Swagger.

**Try it out ejecuta operaciones reales**. Las pruebas de escritura se deben hacer en una base
desechable, no sobre datos personales ni históricos reales.

## Contratos documentados

- Seguridad HTTP Bearer JWT y excepciones de operaciones públicas.
- Cuerpos y parámetros derivados de los tipos de los controladores.
- Respuestas `200` con cuerpo vacío cuando el método devuelve `void`: no se inventa un JSON.
- Respuestas binarias PDF y JPG/PNG para archivos privados.
- Solicitudes JSON y multipart donde el controlador admite ambos formatos.
- Error JSON con la propiedad `mensaje`, incluyendo autenticación y autorización.
- Límites de metas institucionales: dos valores obligatorios entre 0.01 y 100000,
  representados con hasta dos decimales.
- Modelos identificados por nombre completo para evitar colisiones entre `Request`, `Review`
  y `Resolution` de módulos distintos.
- Nombres JSON derivados del mismo ObjectMapper y mixins que utiliza la API real.

Los controladores que todavía retornan `Map<String, Object>` o `Object` tienen esquemas
flexibles. Esto refleja el contrato técnico actual, no significa que carezcan de validaciones.
La especificación parcial del listado (`convocatorias-listado.openapi.yaml`) se conserva
con su descripción más detallada y se actualiza a Bearer. No sustituye al contrato integral.

## Exportar y validar

Con el backend iniciado, guardar el contrato actual:

```powershell
Invoke-WebRequest http://localhost:8080/v3/api-docs.yaml -OutFile docs/api/convocatorias.openapi.yaml
```

```bash
curl --fail http://localhost:8080/v3/api-docs.yaml -o docs/api/convocatorias.openapi.yaml
```

Abrir el YAML en https://editor.swagger.io/ y revisar errores. Si se desea ejecutar peticiones
desde el editor web, configurar `servers.url` con la URL correcta; el navegador también necesita
acceso al servidor y permisos CORS. Es más sencillo usar Swagger UI servido por el propio backend,
sin desactivar la seguridad para facilitar pruebas.

También se puede generar sin PostgreSQL mediante la prueba automatizada:

```powershell
# Desde backend
.\mvnw.cmd -B -ntp "-Dtest=OpenApiDocumentationTest" test
```

```bash
./mvnw -B -ntp -Dtest=OpenApiDocumentationTest test
```

Los resultados se guardan en:

- `backend/target/openapi/convocatorias.openapi.json`
- `backend/target/openapi/convocatorias.openapi.yaml`

La prueba utiliza MVC y generación OpenAPI reales con casos de uso simulados. Comprueba
cobertura de rutas, identificadores únicos, módulos, seguridad, archivos, multipart,
validaciones y carga de Swagger. **No sustituye pruebas funcionales contra la base de datos.**

Las exportaciones generadas desde esa prueba pueden contener el servidor `http://localhost`
propio de MockMvc; ajustar a `http://localhost:8080` antes de utilizarlas fuera de la prueba.

## Evidencias de entrega

Adjuntar el YAML integral, captura de Swagger por módulo y una llamada autorizada con JWT.
Ocultar el token en las capturas. No presentar capturas pendientes como ejecución aprobada.
Los resultados de Postman se completan en la etapa 3.
