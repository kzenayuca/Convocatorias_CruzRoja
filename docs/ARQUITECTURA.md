# Arquitectura y persistencia

## Separación general

```text
frontend/                 React y TypeScript; navegación y formularios
backend/                  API Spring MVC, aplicación, dominio y persistencia
docs/                     Requisitos, arquitectura, desarrollo y calidad
.github/workflows/        Integración continua
compose.yaml              PostgreSQL y Adminer locales
```

Backend: monolito modular, no microservicios. Un JAR y una base PostgreSQL compartida.
DDD no exige una base por contexto ni un agregado por tabla.

| Contexto | Paquete | Responsabilidad |
|---|---|---|
| Membresía | membership | Cuentas, perfil, condición, habilitaciones y ciclo anual |
| Operaciones | operations | Convocatoria, equipo, asistencia, incidencias, horas y materiales |
| Administración | administration | Metas institucionales |
| Comunicaciones | communications | Comunicados y avisos personales |

`shared` contiene contratos comunes; `bootstrap` conecta componentes y transacciones. No son áreas del negocio.

## Límites, propiedad y mapa de contextos

Los cuatro módulos son los contextos propuestos del rediseño. Su vocabulario debe validarse con
Jefatura y voluntarios; las carpetas por sí solas no demuestran que los límites sean correctos.

| Propietario | Modelos propios | Datos principales | Fuera de su responsabilidad |
|---|---|---|---|
| Membresía | Volunteer, AnnualEnrollment | users, volunteer_profiles, annual_enrollments, graduation_history | Decidir cupos, cruces y horas reconocidas |
| Operaciones | Callout, Enrollment, Participant, Attendance, Justification, MaterialRequest | callouts, enrollments, attendance_records, incidencias, cierres y solicitudes de materiales | Activar cuentas o configurar metas institucionales |
| Administración | HourTargets | volunteer_hour_targets | Calcular asistencia o aprobar la condición de graduado |
| Comunicaciones | Announcement, Notification | announcements, notifications | Decidir si una inscripción o graduación procede |

Operaciones agrupa planificación, ejecución y apoyo de la participación. No se divide en esta entrega:
su autonomía interna debe evaluarse con el negocio antes de crear contextos adicionales.
Para graduación, Operaciones informa saldo/elegibilidad; Membresía administra la condición aprobada.

### Representaciones de persona

- `membership/domain/Volunteer`: agregado de cuenta, rol, estado y habilitaciones.
- `operations/domain/Participant`: perspectiva de elegibilidad para un puesto, no otra cuenta.
- `MaterialActorEntity` y `NoticeRecipientEntity`: proyecciones técnicas de lectura, no agregados.

Compartir identidad no implica compartir clases ni autoridad de escritura. Las proyecciones que
mapean `users` todavía dependen del esquema de Membresía; son deuda pendiente, no aislamiento completo.

### Comunicación síncrona y contratos

Los contratos intermodulares residen inicialmente en `shared/application`, sin entidades JPA ni
implementaciones. Esto evita dependencias cíclicas Java entre Membresía y Operaciones.
Cada contrato tiene un proveedor responsable de su significado y consumidores identificados:

| Contrato | Proveedor | Consumidor | Estado |
|---|---|---|---|
| HourTargetsQuery | Administración | Operaciones | Implementado; lectura decimal por condición |
| GraduationEligibility | Operaciones | Membresía | Implementado; evaluación de saldo/meta |
| ServiceParticipation | Operaciones | Membresía | Implementado; bloqueo y reevaluación |
| NotificationPublisher | Comunicaciones | Módulos que generan avisos | Implementado; persiste dentro de la transacción |
| VolunteerEligibility | Membresía | Operaciones | Implementado previamente; condición, habilitación anual y cuentas activas |
| Consulta de nombres/destinatarios | Membresía | Operaciones y Comunicaciones | Pendiente: existen proyecciones sobre users |
| Consulta de compromisos futuros | Operaciones | Membresía | Implementada en `ServiceParticipation.commitmentYears`; conserva ciclos al graduar |

`shared` es principalmente un espacio neutral de contratos; no se considera automáticamente un
Shared Kernel de dominio ni debe acumular reglas de los cuatro contextos.
Las llamadas son Java, no HTTP entre módulos. REST conecta frontend y backend.
No hay broker ni comunicación asíncrona intermodular en este diseño.

### Flujo de metas: frontera implementada

```text
GraduationTracking (Operaciones)
  -> GraduationSettings (puerto local)
  -> ContractGraduationSettings (adaptador/traducción BigDecimal -> Double)
  -> HourTargetsQuery (contrato compartido)
  -> JpaHourTargetsQuery (Administración)
  -> HourTargetEntity / volunteer_hour_targets
```

El contrato devuelve un `BigDecimal` por condición explícita (`FORMACION`/`GRADUADO`); no expone
el agregado ni la entidad persistente. No autoriza escrituras ni sustituye la autorización de los
casos de uso de entrada. La configuración inexistente conserva el error de acceso a datos previo,
sin inventar una meta cero; una columna nula conserva su valor nulo.
La consulta participa en la transacción existente y no mantiene caché propia. La escritura de metas
conserva su flush y auditoría. Operaciones mantiene la conversión a `Double` por compatibilidad.

`bootstrap/UseCaseConfiguration` conecta casos de uso y transacciones al arrancar: no descubre ni
habilita módulos por request. La coordinación de negocio permanece en los casos de uso.

### Encapsulación y pendientes

ArchUnit prohíbe importaciones entre módulos de negocio y comprueba que la tabla de metas solo
se mapee en Administración y que el adaptador de graduación no use ORM/JDBC.
Esto no inspecciona SQL/JPQL arbitrario ni reemplaza una revisión de propiedad de datos.
Las clases públicas y subpaquetes por capa no ofrecen todavía aislamiento completo de compilación.

Siguientes entregas: directorio y destinatarios y revisión de lecturas residuales de perfiles.
La conservación de compromisos al graduar ya usa `ServiceParticipation.commitmentYears`.
La elegibilidad/ciclo anual ya usa
`VolunteerEligibility`; no se vuelve a implementar. Cada migración debe preservar contratos HTTP, atomicidad y bloqueos.
Persisten mapas no tipados y acoplamientos SQL. Las transacciones de casos de uso se
seleccionan mediante `@WriteTransaction`, no por nombres de métodos.
No se afirma que el rediseño completo esté terminado.

## Capas y dependencias

```text
React --HTTP/JSON--> web --> application --> domain
                         infraestructura implementa contratos
                         bootstrap conecta y decora transacciones
```

- `web`: rutas, respuestas y adaptación de entradas; sin consultas a repositorios.
- `application`: casos de uso, autorización, coordinación y notificaciones.
- `domain`: conceptos e invariantes, sin Spring, Hibernate, SQL ni sesión.
- `infrastructure`: entidades JPA, adaptadores, seguridad y servicios técnicos.

Las interfaces de agregados se trasladan al dominio cuando sus contratos no dependen de comandos
de aplicación. Algunos puertos heredados siguen en aplicación y todavía usan proyecciones de mapas.
No se duplican interfaces vacías para simular independencia.

## Modelo rico

| Modelo | Qué protege |
|---|---|
| Callout / TeamCapacity | Total inclusivo, reservas, admisión y operación |
| Enrollment | Identidad del compromiso, reintento y transiciones de función/cancelación |
| ServiceWindow | Planificación y cruces temporales |
| Attendance / ServiceRules | Reconocimiento y deducciones |
| Justification / MonthlyBalance | Decisiones y ajustes sin sobrescribir el cierre |
| MaterialRequest | Recepción/devolución compatibles y no repetidas |
| Notification | Propiedad y conservación de la primera lectura |
| Volunteer | Roles, estados y protección del acceso propio de Jefatura |

Las decisiones que necesitan datos externos se coordinan en aplicación. La capacidad se comprueba
bajo bloqueo de convocatoria; una inscripción no se considera un agregado independiente solo porque tenga tabla.

## Leer el modelo StarUML

El archivo `.mdj` se genera localmente y está excluido de Git. Desde la raíz:

```bash
python3 tools/build_model.py
```

Abrir `backend/target/model/Convocatorias.mdj` en StarUML. Hay vistas numeradas:

1. Dominio: responsabilidades, no tablas JPA.
2. Núcleo: cuenta -> convocatoria -> inscripción; ciclo anual y código son procesos distintos.
3. Ejecución: asistencia -> solicitudes -> decisiones -> cierre/ajustes.
4. Materiales: solicitud -> recepción -> devolución; no se reserva stock.
5. Comunicaciones: un comunicado puede producir muchos avisos personales; no todo aviso nace de un comunicado.

Las clases estereotipadas `tabla existente` representan persistencia, no agregados. Las relaciones
`FK declarada` existen en SQL; `asociación lógica sin FK` no supone una restricción física inexistente.
Multiplicidades concretas y reglas de plazos/cupos están en [REQUISITOS.md](REQUISITOS.md).

El archivo se preparó mediante ingeniería inversa y se validan IDs y referencias. Su apertura y
distribución visual deben verificarse en StarUML. No acredita que el código histórico fuera generado.
Las fuentes `.puml` complementan la vista de arquitectura y casos de uso, sin requerir imágenes.

Para reconstruir un modelo inicial sin sobrescribir el editado:

```bash
python3 tools/build_model.py
python3 tools/build_model.py --check backend/target/model/Convocatorias.mdj
```

La salida por defecto está en `backend/target/model`; copiar el archivo a una carpeta local estable
antes de editarlo, porque `clean` elimina `target`. Comparar y editar; no reemplazar el `.mdj`
manualmente enriquecido sin revisión. El formato se contrastó con el ejemplo UML oficial v7 de
`github.com/staruml/staruml-samples`; no se copiaron sus modelos de negocio.

### Generación hacia Java

El modelo conceptual no es directamente un proyecto Java completo. Para generar, preparar la vista
de implementación con paquetes, firmas y tipos correctos; usar la extensión Java de StarUML y un
directorio vacío. Comparar y compilar el esqueleto. Integrar selectivamente: **nunca generar encima
del código de producción ni sustituir métodos del dominio por cuerpos vacíos**.

## Estado de la persistencia

| Área | Implementación actual |
|---|---|
| Anuncios y notificaciones | Adaptadores JPA independientes; consulta tipada de avisos |
| Materiales y catálogo opcional | JPA sin herencia de adaptadores JDBC; nombres de actores consultados por lote |
| Administración de metas de horas | Lecturas y escrituras JPA independientes; respuesta y auditoría conservadas |
| Ciclo anual e historial de graduación | Adaptador JPA independiente; ciclos leídos con ORM e historial insertado mediante entidad |
| Cuentas, convocatoria, inscripciones y asistencia | Adaptadores JPA con composición: escrituras JPA y capacidades SQL delegadas de forma explícita |
| Auditoría, códigos, mantenimiento y cierres | Operaciones históricas explícitas, pendientes de revisión por capacidad |

Los adaptadores `Jpa*` de cuentas, convocatorias, inscripciones y asistencia ya no extienden a los
`Jdbc*` (DA-06): implementan los mismos contratos, escriben con JPA y delegan las capacidades heredadas
al adaptador JDBC que usan como colaborador.

| Adaptador | Escritura en JPA | Delegado a JDBC |
|---|---|---|
| `JpaCalloutRepository` | `create`, `edit`, `status`, `cancel`, `operation` | Lecturas, elegibilidad, códigos, responsable, fotos y baja de inscripciones al cancelar |
| `JpaEnrollmentRepository` | `save`, `cancellation`, `clearCancellation`, `cancelReplaced`, `review`, `cancelIneligible` | Búsquedas, bloqueos, listados, compromisos y reemplazos |
| `JpaAttendanceRepository` | `mark`, `confirm` | Registro, correcciones, revisiones, justificaciones, reportes y directorio |
| `JpaVolunteerRepository` | `register`, `phone`, `save` | Perfiles, solicitudes de cambio y bloqueos |
migrar y comprobar todos sus consumidores. Las tablas complejas se revisan después de comprender sus reglas.

La consulta de metas usada por graduación pasa por `ContractGraduationSettings` y el contrato
compartido `HourTargetsQuery`. Solo Administración consulta su entidad `HourTargetEntity` mediante
`JpaHourTargetsQuery`; Operaciones ya no mapea esa tabla. No se modifica el contrato numérico del cálculo.

Hibernate utiliza JDBC internamente: se retira el uso directo de JdbcTemplate por capacidad, no el
driver de PostgreSQL. Flyway mantiene SQL versionado. La entrega única de avisos usa una sentencia
nativa JPA `ON CONFLICT` contra el índice parcial: evita carreras sin añadir tablas ni bloqueos de cuentas.

El registro del ciclo anual también conserva `ON CONFLICT` mediante `EntityManager`, usando la
clave primaria existente `(user_id, year)`. La conservación de compromisos al graduarse usa un
`INSERT ... SELECT` aditivo y atómico: solo participaciones confirmadas con inicio igual o posterior
a la aprobación. No renueva todos los años ni reemplaza el origen, autor o fecha de ciclos existentes.
Estas dos escrituras siguen siendo SQL nativo explícito, no operaciones ORM puras. El historial de
graduación se agrega con Hibernate y participa en la misma transacción que ciclos y notificaciones.

## Consistencia y escalabilidad sencilla

- Transacción de caso de uso con convocatoria antes de participante/inscripción.
- Bloqueo pesimista en operaciones que compiten por cupos o identidad del responsable.
- Flush antes de consultas SQL y refresco bajo bloqueo durante coexistencia ORM/SQL.
- Entidades JPA no expuestas en HTTP; `open-in-view=false`; fotos fuera del mapeo normal de convocatoria.
- Cierres originales inmutables; ajustes anexos y decisiones conservadas.
- Lecturas mínimas por contexto, sin cargar toda una cuenta para mostrar un nombre o destinatario.
- Optimizar listados y consultas por lote según medición; no añadir infraestructura distribuida por anticipación.

ArchUnit comprueba dependencias. Las consultas antiguas que ejecutan mantenimiento todavía necesitan
separación cuidadosa: no se cambia su semántica de expiración sin pruebas de regresión.
