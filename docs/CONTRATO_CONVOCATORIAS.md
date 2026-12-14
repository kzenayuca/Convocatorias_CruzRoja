# Contratos de convocatorias (#114 y #117)

- `CalloutReadRepository` expone `CalloutView` para listado, detalle, programación y snapshot.
  `CalloutViewMapper` adapta tipos JDBC, conservando `null` en campos históricos y fechas locales.
- `CalloutDetails` añade permisos, cobertura e inscripción propia sin modificar la proyección.
  `CalloutResponse` es el DTO HTTP plano: conserva snake_case, nulos y fechas con offset de Perú.
- React usa `CalloutSummary`, `CalloutDetail`, `PositionCount` y `OwnEnrollment`.
  La carga del detalle parte de `null`, no de un objeto vacío presentado como convocatoria.
- Los puertos de comandos, elegibilidad, códigos, responsables y fotos son independientes.
  Spring los inyecta por capacidad; el adaptador JDBC/JPA implementa el contrato compuesto
  `CalloutRepository`. Los constructores compuestos se mantienen para construcción manual;
  los campos de los consumidores y el cableado de producción usan los contratos pequeños.

## Consistencia y coordinación

Los snapshots con bloqueo siguen usando `FOR UPDATE`, limitado a `c` por el LEFT JOIN del
responsable. Se conserva el orden de bloqueo de convocatorias y voluntarios, el refresco ORM,
las transacciones del composition root y la reserva atómica de códigos.
Después de publicar se recarga el snapshot, en lugar de modificar una clave de un mapa.
Los cupos y horarios propuestos se validan como `TeamCapacity` y `ServiceWindow`.
La separación de lecturas y mantenimiento de DA-06 no se anticipa ni cambia su comportamiento.

El listado conserva el sobre paginado de DA-07 (`items`, `page`, `size`, `totalItems`, `totalPages`).
`CalloutPage<T>` mantiene los tipos de persistencia, aplicación y HTTP sin recuperar mapas.
La presentación conserva las lecturas por lote y React conserva la invalidación por recurso de DA-08.

Los historiales de códigos, responsables y fotos conservan su contrato anterior: no forman parte
de la migración JSON de listado/detalle de #114. Se integraron los cambios de paginación,
caché y separación de asistencia del equipo sin recuperar los contratos genéricos.

## Regresión

- `CalloutContractTest`: rutas HTTP de listado/detalle, igualdad del JSON completo, nulos,
  inscripción propia, código, foto y fechas.
- `CalloutPortsTest`: capacidades independientes, snapshot bloqueado y cupos históricos nulos.
- Suites existentes de permisos, admisión, asistencia, reemplazos, mantenimiento y persistencia.
- `frontend/src/ServicePages.test.tsx`: fixture tipado, nulos y valores alternativos de presentación.
