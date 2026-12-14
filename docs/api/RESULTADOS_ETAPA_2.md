# Resultados · Etapa 2 (OpenAPI/Swagger)

Validación local del 13 de diciembre de 2026.

## Comprobaciones aprobadas

Comando desde backend:

```bash
./mvnw -B -ntp -Pquality spotless:apply test -Dtest=OpenApiDocumentationTest,JwtSecurityTest,ArchitectureTest
```

| Suite | Aprobadas | Omitidas | Fallos/errores |
|---|---:|---:|---:|
| OpenApiDocumentationTest | 7 | 0 | 0 |
| JwtSecurityTest | 13 | 0 | 0 |
| ArchitectureTest | 14 | 0 | 0 |
| Total de esta ejecución | 34 | 0 | 0 |

- Swagger UI, configuración y especificaciones se sirvieron mediante MVC y seguridad reales en MockMvc.
- Todos los mappings de los controladores aparecen en OpenAPI: **68 rutas, 77 operaciones**.
- Se comprueban identificadores únicos, grupos delimitados, seguridad Bearer, operaciones públicas,
  cuerpos vacíos, binarios, multipart y límites de metas.
- Se comprueba que modelos con nombres similares no se sobrescriban entre módulos y que se
  respeten los nombres JSON snake_case.
- La exportación se comprobó en UTF-8 para conservar correctamente tildes y etiquetas.
- `docs/api/convocatorias.openapi.yaml` fue generado desde la prueba; se ajustó únicamente
  el servidor a `http://localhost:8080` y su descripción.
- Se validó el YAML mediante `@apidevtools/swagger-parser` instalado solo en un directorio
  temporal, sin agregar dependencias Node al repositorio.

## Entorno y límites

Las pruebas se ejecutaron en `/tmp/opencode/jwt-backend-validation` para evitar la lentitud del
sistema de archivos `/mnt/c`. Las fuentes se compararon con las del repositorio antes de la entrega.
Se utilizó el mismo `pom.xml`, Java 17 y Maven Wrapper. Spotless se ejecutó también en el repositorio.

Los casos de uso fueron simulados: **esto no acredita flujos funcionales con PostgreSQL**.
Siguen pendientes Postman con JWT, Selenium y capturas manuales del backend iniciado.
La suite completa de negocio se ejecutó en la etapa 1; esta etapa volvió a comprobar las suites
de documentación, JWT y arquitectura, no todos los tests de negocio.

## Git

Rama local: `feature/practica08-jwt-openapi`.
Deriva del estado de trabajo previo, descendiente de la referencia local `origin/development`,
y conserva el commit previo de correcciones Sonar `e3c3c34`.
No se hicieron commits nuevos, push ni PR durante esta etapa.
Antes de publicar, revisar la base remota y resumir qué commits incluirá el PR hacia `development`.
