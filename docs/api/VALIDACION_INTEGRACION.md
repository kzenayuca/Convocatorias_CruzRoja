# Validación de integración · Práctica 08

Fecha: 14 de diciembre de 2026.

## Base y conservación

La rama `feature/practica08-jwt-swagger-postman` se creó directamente desde
`origin/development` en `e2224a2`, después de actualizar las referencias remotas.
Se trasladaron los cambios de JWT, Swagger y Postman mediante commits separados.

La integración conserva las mejoras del equipo que llegaron a development:
contratos tipados `CalloutResponse`, paginación genérica, campos históricos nulos,
transacciones de escritura explícitas y separación de pruebas de reemplazo.
Se resolvieron los conflictos de los controladores y fotos manteniendo esos tipos y la
autenticación Bearer. No se reintrodujeron respuestas basadas en mapas para sustituir contratos tipados.

El documento `convocatorias.openapi.yaml` se regeneró sobre la versión integrada;
el servidor exportado se ajustó a `http://localhost:8080`.
Los reportes de etapas anteriores documentan verificaciones previas, no los conteos finales.

## Verificación final de esta base

| Comprobación | Resultado |
|---|---|
| Backend: `./mvnw -B -ntp -Pquality verify` | 304 detectadas: **206 aprobadas**, **98 omitidas**, sin fallos ni errores. Compilación, empaquetado y formato correctos. |
| Frontend: `npm test -- --maxWorkers=1` | **176 aprobadas** en 14 archivos. |
| Frontend: `npm run build` | TypeScript y bundle de producción correctos. |
| Python: `python3 -m unittest discover -s tools -p 'test_*.py'` | **53 aprobadas**. |
| Newman: `node --test tools/postman/runtime.test.cjs` | **5 aprobadas**. Incluye 19 escenarios contra un doble HTTP, no contra Spring. |

Para evitar problemas de rendimiento de WSL sobre `/mnt/c`, se verificaron copias de las
fuentes integradas en `/tmp/opencode/practica08-release-validation`, con Java 17, Node 22,
Maven Wrapper y las mismas dependencias.

## Pendientes y límites

- Las 98 omisiones corresponden a pruebas que necesitan PostgreSQL exclusivo o Selenium.
- Los 60 escenarios Postman reales todavía deben ejecutarse sobre una base desechable
  identificada. No se declaran PASSED por haber probado el sandbox con un doble HTTP.
- No se obtuvo un nuevo análisis SonarQube local en esta integración.
- No se modificaron ni borraron bases de datos, volúmenes o historial del negocio.
- `arbol.txt` es trabajo local ajeno a la tarea y no se incluye en los commits.

El destino del PR es `development`. Su creación no autoriza ni implica fusión automática.
