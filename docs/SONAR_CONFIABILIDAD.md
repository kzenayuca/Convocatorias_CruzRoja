# Correcciones de confiabilidad del backend

Rama: `fix/sonar-backend-reliability`.

- JDBC: las consultas con contrato escalar no nulo validan explícitamente SQL NULL
  en `JdbcSupport.requiredScalar`. No se convierte una consulta fallida en un permiso,
  cero horas ni secuencia inventada. Los errores de acceso a datos se propagan.
- Archivos binarios: `EvidenceFile` y `TeamPhoto` comparan contenido y tipo, con
  hash consistente y copias defensivas. `toString` usa un hash de contenido, no
  bytes privados ni la identidad del array.
- Límites multipart: la multiplicación se realiza como `long`, manteniendo 10 MiB.
- PDF: crear una página también cuando el stream todavía es nulo hace explícito
  el invariante antes de escribir. Se conserva el cierre de recursos.

Validación selectiva Windows: `BinaryValueTest`, `JdbcSupportTest` y
`PdfDocumentTest`: **7 pruebas aprobadas, 0 fallos, 0 errores, 0 omitidas**.
La prueba PDF verifica texto y múltiples páginas; no es una prueba visual exhaustiva.

Esto no significa que todos los issues estén resueltos. El cierre en Sonar requiere
un nuevo análisis del commit integrado. No se modifica el Quality Gate ni se
suprimen reglas globalmente. Las tareas de arquitectura, frontend y generador de
modelos deben mantenerse en sus ramas y evaluarse con sus criterios propios.
