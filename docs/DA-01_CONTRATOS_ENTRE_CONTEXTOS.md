# DA-01 · Contratos de datos entre Operaciones y Membresía

Resuelve [DA-01](REVISION_DISENO_ARQUITECTURA.md#da-01) (issue #113).

## Problema

Operaciones leía por SQL tablas de Membresía (`users`, `volunteer_profiles`, `annual_enrollments`)
para decidir la elegibilidad. Membresía leía tablas de Operaciones (`enrollments`, `callouts`) para
conservar compromisos al graduar. ArchUnit no lo detectaba porque el acoplamiento estaba en el SQL,
no en las dependencias Java.

## Contratos y propietarios

| Contrato (`shared.application`) | Propietario e implementación | Consumidor | Qué responde |
|---|---|---|---|
| `VolunteerEligibility` | Membresía · `JdbcVolunteerEligibility` | Operaciones · `JdbcCalloutRepository` | Condición de la cuenta, habilitación anual por año, años habilitados para el listado y cuentas activas. |
| `ServiceParticipation.commitmentYears` | Operaciones · `CalloutWorkflow` → `EnrollmentRepository.confirmedServiceYears` | Membresía · `AccountsUseCases` | Años de los servicios confirmados que empiezan desde una fecha. |

Cada contexto consulta solo sus tablas. La regla «en formación: todos los años; graduado: solo años
con ciclo anual» queda en Membresía.

## Graduación

`AccountsUseCases.review` (transaccional) bloquea los compromisos, registra la graduación y el ciclo
del año actual, pide a Operaciones los años con compromisos futuros y Membresía registra esos ciclos
con origen `GRADUACION`.

- **Atomicidad.** Todas las escrituras se hacen en la misma transacción; si algo falla, se revierte
  todo (`cyclesHistoryAndNotificationsRollbackTogether`).
- **Idempotencia.** `ON CONFLICT(user_id,year) DO NOTHING` conserva los ciclos ya registrados y su
  metadato; repetir la operación no crea duplicados
  (`graduationPreservesOnlyFutureConfirmedCommitmentsWithoutRewritingExistingCycles`).

## Listado de convocatorias

El filtro de vigentes ya no hace JOIN con tablas de Membresía. `JdbcCalloutRepository` pide
`enablement(viewer)` y traduce el resultado a SQL: `FALSE` si la cuenta no puede inscribirse, sin
filtro de año si está en formación o `año del servicio IN (...)` si está graduada. La paginación de
DA-07 sigue en SQL.

## Pruebas (PostgreSQL)

- `VolunteerEligibilityContractTest`: contrato de Membresía y su uso desde Operaciones.
- `AnnualEnrollmentPersistenceTest`: conservación idempotente y rollback conjunto pasando por ambos contratos.
- `WorkflowTest.graduationKeepsFutureCommitmentsByRegisteringTheirAnnualCycles`: recorrido HTTP completo.
- `WorkflowTest.graduatedVolunteerMustRegisterForEachServiceYearWithoutDuplicatingRenewals`: filtro del listado.

## Fuera de alcance

Las vistas siguen uniendo `users`/`volunteer_profiles` para mostrar el nombre y el teléfono del
responsable; `members` lee `users.graduated` para componer el equipo y `lockVolunteer` bloquea la
fila del perfil. No resuelven la elegibilidad de la cuenta; pueden migrarse en un issue posterior.
