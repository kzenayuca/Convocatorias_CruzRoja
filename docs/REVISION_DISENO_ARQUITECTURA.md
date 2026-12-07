# Revisión manual de diseño y arquitectura

**Proyecto** Convocatorias Cruz Roja  
**Revisión analizada** `3e69b2f`

La revisión complementa el reporte de *Issues* de SonarQube. Abarca el backend, el frontend, el esquema PostgreSQL, la configuración de CI y las pruebas de arquitectura. Los tres hallazgos prioritarios son el acoplamiento por SQL entre módulos, los contratos sin tipado entre persistencia y React y el registro de transacciones mediante nombres de métodos.

Los responsables se proponen por rol técnico porque el repositorio no declara propietarios en `CODEOWNERS`. La prioridad alta se asigna a impactos transversales sobre contratos, reglas intermodulares o consistencia de escrituras. La prioridad media corresponde a efectos concentrados en una capacidad o que crecen con el volumen.

## Matriz de hallazgos

| ID | Categoría | Descripción | Módulo o componente | Responsable sugerido | Prioridad |
|---|---|---|---|---|---|
| [DA-01](#da-01) | DDD · Límites entre contextos | **Acoplamiento por el esquema compartido.** Operaciones lee directamente `users`, `volunteer_profiles` y `annual_enrollments` para determinar habilitaciones. Membresía lee `enrollments` y `callouts` al conservar compromisos durante la graduación. | Operaciones, Membresía y PostgreSQL | Backend de Operaciones y Membresía | **Alta** |
| [DA-02](#da-02) | Clean Architecture · Contratos entre capas | **Proyecciones SQL propagadas hasta React.** `CalloutRepository` devuelve `Map<String, Object>`. `CalloutWorkflow` interpreta claves como `end_at`, el controlador devuelve mapas y React los consume mediante `Row = Record<string, any>`. | Persistencia, aplicación, API y frontend | Backend de Operaciones y frontend | **Alta** |
| [DA-03](#da-03) | Clean Architecture · Límites transaccionales | **Transacciones vinculadas por nombres de métodos.** `UseCaseConfiguration` aplica transacciones mediante un proxy y listas de cadenas como `"enroll"` y `"assign"`. | Bootstrap y casos de uso de escritura | Backend, responsable de integración | **Alta** |
| [DA-04](#da-04) | SOLID · SRP | **Concentración de responsabilidades en AttendanceUseCases.** `AttendanceUseCases` coordina marcaciones, revisiones, justificaciones, cálculo de horas, elegibilidad de graduación, reportes y aprobación mensual. | Operaciones, asistencia y reportes | Backend de Operaciones | **Media** |
| [DA-05](#da-05) | SOLID · ISP | **Puerto de convocatorias con responsabilidades heterogéneas.** `CalloutRepository` reúne consultas, cupos, elegibilidad anual, códigos, responsables, historial y fotos. | Operaciones, puertos y adaptadores | Backend de Operaciones | **Media** |
| [DA-06](#da-06) | Clean Architecture · Acoplamiento entre adaptadores | **Adaptadores JPA que heredan implementaciones JDBC.** Cuentas, convocatorias, inscripciones y asistencia mantienen adaptadores JPA que extienden clases JDBC. En convocatorias, las escrituras JPA ejecutan `flush()` explícito mientras el adaptador conserva consultas JDBC heredadas. | Persistencia de Operaciones y Membresía | Backend de persistencia | **Media** |
| [DA-07](#da-07) | Arquitectura · Escalabilidad de consultas | **Listado sin paginación con consultas por convocatoria.** `GET /callouts` carga todas las convocatorias, aplica filtros de historial y visibilidad en Java y consulta las inscripciones del actor al presentar cada resultado. | Operaciones, listado de convocatorias | Backend de Operaciones y persistencia | **Media** |
| [DA-08](#da-08) | Arquitectura frontend · Gestión de datos | **Recarga global tras cambios locales.** Cada instancia de `useData` escucha `data-changed` y programa su propio refresco cada 60 segundos. Los formularios emiten ese evento al guardar. El inicio del voluntario y su contenedor solicitan `/notifications` por separado. | Frontend, cliente HTTP y estado de datos | Frontend | **Media** |

## Evidencia, impacto y propuesta de mejora

### DA-01

- **Evidencia.** [Consulta de participantes](../backend/src/main/java/pe/cruzroja/convocatorias/operations/infrastructure/JdbcCalloutRepository.java#L71) · [Elegibilidad anual](../backend/src/main/java/pe/cruzroja/convocatorias/operations/infrastructure/JdbcCalloutRepository.java#L125) · [Conservación de compromisos](../backend/src/main/java/pe/cruzroja/convocatorias/membership/infrastructure/JpaAnnualEnrollmentRepository.java#L63)
- **Impacto.** Cambiar el esquema o la interpretación de estados puede exigir ajustes coordinados en ambos módulos. Los controles de dependencias Java no inspeccionan las tablas referenciadas por SQL.
- **Mejora propuesta.** Definir contratos de lectura con un propietario por capacidad. Mantener la atomicidad de la graduación y la conservación de compromisos al introducir esos contratos.

### DA-02

- **Evidencia.** [Puerto](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/CalloutRepository.java#L7) · [Reglas de aplicación](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/CalloutWorkflow.java#L142) · [Controlador](../backend/src/main/java/pe/cruzroja/convocatorias/operations/web/ServicesController.java#L73) · [Cliente React](../frontend/src/api.ts#L3)
- **Impacto.** Cambiar una clave o su tipo puede romper una decisión de negocio o una pantalla sin generar errores de compilación en los consumidores.
- **Mejora propuesta.** Introducir proyecciones tipadas en los puertos y DTO de respuesta explícitos. Tipar el consumo en React y verificar el JSON público durante la migración.

### DA-03

- **Evidencia.** [Registro de inscripciones](../backend/src/main/java/pe/cruzroja/convocatorias/bootstrap/UseCaseConfiguration.java#L47) · [Configuración del proxy](../backend/src/main/java/pe/cruzroja/convocatorias/bootstrap/UseCaseConfiguration.java#L282)
- **Impacto.** Añadir o renombrar un comando sin actualizar su registro puede compilar y dejarlo fuera de la transacción prevista. Esto afecta potencialmente flujos que coordinan varias escrituras, como inscripciones y cierres.
- **Mejora propuesta.** Usar límites transaccionales explícitos en los adaptadores de entrada o decoradores tipados de comandos. Verificar el rollback de las operaciones críticas.

### DA-04

- **Evidencia.** [Marcaciones](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/AttendanceUseCases.java#L135) · [Elegibilidad](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/AttendanceUseCases.java#L567) · [Aprobación mensual](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/AttendanceUseCases.java#L730)
- **Impacto.** Cambios en políticas independientes recaen en la misma clase. Probar cada flujo exige construir una clase con colaboradores de varias responsabilidades.
- **Mejora propuesta.** Separar los casos de uso por motivo de cambio. Empezar por graduación e informes, conservando los contratos HTTP y las transacciones existentes.

### DA-05

- **Evidencia.** [Contrato de persistencia](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/CalloutRepository.java#L7)
- **Impacto.** Los consumidores de una sola capacidad dependen del contrato completo. Esto dificulta aislar pruebas y sustituir implementaciones por capacidad.
- **Mejora propuesta.** Extraer puertos según los consumidores reales, empezando por consultas, responsables o fotos. Una misma implementación puede satisfacer varios puertos.

### DA-06

- **Evidencia.** [Convocatorias](../backend/src/main/java/pe/cruzroja/convocatorias/operations/infrastructure/JpaCalloutRepository.java#L20) · [Inscripciones](../backend/src/main/java/pe/cruzroja/convocatorias/operations/infrastructure/JpaEnrollmentRepository.java#L13) · [Asistencia](../backend/src/main/java/pe/cruzroja/convocatorias/operations/infrastructure/JpaAttendanceRepository.java#L14) · [Cuentas](../backend/src/main/java/pe/cruzroja/convocatorias/membership/infrastructure/JpaVolunteerRepository.java#L15) · [Arquitectura de persistencia](ARQUITECTURA.md)
- **Impacto.** Modificar cualquiera de las dos rutas requiere considerar visibilidad de escrituras, orden de ejecución y bloqueos. Es deuda de la transición de persistencia documentada.
- **Mejora propuesta.** Migrar por capacidad y comprobar con pruebas de integración la visibilidad de escrituras y la conservación de los bloqueos.

### DA-07

- **Evidencia.** [Consulta SQL](../backend/src/main/java/pe/cruzroja/convocatorias/operations/infrastructure/JdbcCalloutRepository.java#L35) · [Filtrado](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/ServicesUseCases.java#L147) · [Consulta por resultado](../backend/src/main/java/pe/cruzroja/convocatorias/operations/application/CalloutPresentation.java#L42)
- **Impacto.** El volumen leído aumenta con el historial y las consultas adicionales aumentan con el número de resultados. El efecto en latencia requiere medición.
- **Mejora propuesta.** Medir el número de consultas con varios tamaños de historial. Aplicar filtros en SQL donde se pueda preservar la visibilidad, cargar relaciones por lote e introducir paginación.
- **Estado.** Implementado: [listado paginado y medición](DA-07_LISTADO_PAGINADO.md).

### DA-08

- **Evidencia.** [Hook de datos](../frontend/src/api.ts#L28) · [Emisión desde formularios](../frontend/src/components.tsx#L64) · [Consumo de notificaciones](../frontend/src/main.tsx#L22)
- **Impacto.** Una mutación puede recargar recursos montados que no cambian y varios componentes pueden duplicar peticiones al mismo recurso.
- **Mejora propuesta.** Compartir consultas por recurso y limitar la invalidación a los datos que modifica cada operación. Comprobar que las pantallas afectadas se actualicen después del guardado.

## Alcance de la verificación

Los reportes locales existentes registraron 14 comprobaciones de ArchUnit y 3 pruebas de límites transaccionales sin fallos. ArchUnit inspecciona dependencias entre clases Java y permite que el acoplamiento SQL entre contextos de DA-01 quede fuera de esas comprobaciones. Las pruebas transaccionales cubren escenarios concretos y DA-03 describe el riesgo al añadir o renombrar operaciones. [Reglas ArchUnit](../backend/src/test/java/pe/cruzroja/convocatorias/architecture/ArchitectureTest.java) · [Pruebas transaccionales](../backend/src/test/java/pe/cruzroja/convocatorias/bootstrap/TransactionBoundaryTest.java)

La revisión se basó en inspección estática y en reportes locales ya disponibles. Queda pendiente cotejar los hallazgos con el export de *Issues* de SonarQube del mismo commit. No se ejecutó una suite nueva ni se midió el rendimiento bajo carga.
