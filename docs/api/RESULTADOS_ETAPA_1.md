# Resultados · Etapa 1 (JWT y frontend)

Ejecución local del 13 de diciembre de 2026. No son resultados de Postman ni de un despliegue real.

| Comprobación | Resultado |
|---|---|
| `JwtSecurityTest` (MockMvc, JWT reales, cuentas simuladas) | 13 pruebas aprobadas; sin fallos ni omisiones. |
| Backend completo: `./mvnw -B -ntp -Pquality spotless:apply test` | 289 detectadas: 195 aprobadas, 94 omitidas; sin fallos ni errores. Incluye las 13 de JWT. |
| Suite frontend (Vitest, un worker) | 14 archivos, 175 pruebas aprobadas. |
| `npm run check` | Aprobado. |
| `npm run build` | Aprobado (TypeScript y bundle Vite). |
| `git diff --check` | Sin errores; avisos de normalización CRLF/LF. |
| HTTP/ORM contra PostgreSQL | Pendiente: no se configuró `TEST_DB_URL` exclusivo. |
| Selenium contra aplicación completa | Pendiente: faltan servicios de prueba y navegador configurados. |
| Colecciones Postman con JWT | Pendiente de la etapa 3. |
| Swagger/OpenAPI integral con JWT | Pendiente de la etapa 2. |

## Entorno y limitaciones

- Backend: Java 17.0.21.1, Maven Wrapper.
- Frontend: Node 22.16.0.
- Vitest sobre `/mnt/c` tuvo timeouts al crear workers; una segunda ejecución con threads quedó
  bloqueada y se detuvo. Esas ejecuciones **no se consideran aprobadas**.
- La suite completa del frontend pasó en una copia temporal de las mismas fuentes sobre Linux:
  `/tmp/opencode/jwt-frontend-validation`, con dependencias de una instalación cuyo
  `package-lock.json` tiene el mismo SHA-256 que el del repositorio. No se cambiaron las
  dependencias ni la configuración del proyecto para ocultar errores.
- Comando de esa validación: `npm test -- --maxWorkers=1`.
- Maven emitió una advertencia de cierre forzado de su JVM de pruebas después de 30 segundos,
  aun cuando las aserciones de JWT y el build terminaron correctamente.
- Docker no está disponible en esta distribución WSL; no se creó, borró ni modificó ninguna
  base de datos para estas verificaciones.

## Compatibilidad

El contrato de login cambió: devuelve `accessToken`, `tokenType`, `expiresIn` y `user`.
El frontend ya usa ese contrato. Las exportaciones Postman anteriores con CSRF permanecen
sin modificar en esta etapa y necesitan migración antes de volver a ejecutarse.
El detalle de configuración y las limitaciones del logout están en [AUTENTICACION_JWT.md](AUTENTICACION_JWT.md).

No se hicieron commits ni push.
