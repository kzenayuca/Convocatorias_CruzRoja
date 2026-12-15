<p align="center">
  <img src="docs/img/diagramas/banner.png" alt="Convocatorias Cruz Roja · Filial Arequipa" width="100%">
</p>

<p align="center">
  <b>Proyecto Final · Ingeniería de Software II · Sección A · 2026-B</b><br>
  Universidad Nacional de San Agustín de Arequipa · Docente: Edgar Sarmiento Calisaya
</p>

<p align="center">
  <img alt="Java 17" src="https://img.shields.io/badge/Java-17-b3203a?style=flat-square">
  <img alt="Spring Boot 3.3" src="https://img.shields.io/badge/Spring%20Boot-3.3.5-2e7d32?style=flat-square">
  <img alt="React 19" src="https://img.shields.io/badge/React-19-1e5aa8?style=flat-square">
  <img alt="PostgreSQL 16" src="https://img.shields.io/badge/PostgreSQL-16-245c8a?style=flat-square">
  <img alt="Jenkins" src="https://img.shields.io/badge/CI%2FCD-Jenkins-1f2a28?style=flat-square">
  <img alt="SonarQube" src="https://img.shields.io/badge/An%C3%A1lisis-SonarQube-3b4fb8?style=flat-square">
  <img alt="OpenAPI 3.0" src="https://img.shields.io/badge/API-OpenAPI%203.0-85ea2d?style=flat-square">
</p>

> **Convocatorias Cruz Roja** es una aplicación web que ayuda a la Cruz Roja Peruana – Filial Arequipa
> a publicar convocatorias de voluntariado, formar equipos, registrar asistencia y horas, y gestionar
> solicitudes, materiales y comunicados. En este curso la **evolucionamos** aplicando DDD, Arquitectura
> Limpia, SOLID, TDD y un **pipeline CI/CD en Jenkins** que construye, analiza, prueba y empaqueta
> automáticamente cada cambio integrado en `development`.

---

## 📑 Índice

1. [Equipo de trabajo e integrantes](#1--equipo-de-trabajo-e-integrantes)
2. [Propósito del proyecto](#2--propósito-del-proyecto)
3. [Funcionalidades](#3--funcionalidades)
   - [3.1 Diagrama de Casos de Uso](#31-diagrama-de-casos-de-uso-uml)
   - [3.2 Prototipo / GUI](#32-prototipo--interfaz-gráfica-gui)
4. [Modelo de Dominio](#4--modelo-de-dominio)
5. [Visión general de la arquitectura](#5--visión-general-de-la-arquitectura)
6. [Módulos y servicios REST (OpenAPI + Swagger)](#6--módulos-y-servicios-rest-openapi--swagger)
7. [Pipeline CI/CD: etapas y tareas](#7--pipeline-cicd-etapas-y-tareas)
8. [Gestión de tareas con GitHub Project](#8--gestión-de-tareas-con-github-project)
9. [Planificación de release](#9--planificación-de-release)
10. [Prácticas de desarrollo aplicadas](#10--prácticas-de-desarrollo-aplicadas)
11. [Cómo ejecutar el proyecto](#11--cómo-ejecutar-el-proyecto)
12. [Evaluación técnica: dónde está cada evidencia](#12--evaluación-técnica-dónde-está-cada-evidencia)
13. [Documentación complementaria](#13--documentación-complementaria)

---

## 1. 👥 Equipo de trabajo e integrantes

**Equipo:** ‹nombre del equipo› · **Repositorio:** [kzenayuca/Convocatorias_CruzRoja](https://github.com/kzenayuca/Convocatorias_CruzRoja)

| Integrante | GitHub | Módulo inicial (Lab 5) | Aporte principal al pipeline y la evolución |
|---|---|---|---|
| Katherin Milagros Zenayuca Corimanya | [@kzenayuca](https://github.com/kzenayuca) | Membresía | Dueña del repositorio, *shared kernel* Maven, contratos entre Operaciones y Membresía (DA-01), refactorings M02–M05 |
| Lizeth Angélica Tito Vilca | [@Lizzz7](https://github.com/Lizzz7) | Convocatorias | Integración Jenkins (P07), JWT + Swagger + Postman, consolidación de Selenium/Newman/JMeter/ZAP en una sola pipeline |
| Natalie Marleny Lazo Paxi | [@Natslpx](https://github.com/Natslpx) | Asistencia | Pruebas funcionales **Selenium en Jenkins**, análisis SonarQube, refactorings de asistencia (M01, DA-04, SQ-03) |
| Micaela Belén Uribe Zúñiga | [@mikaelf5](https://github.com/mikaelf5) | Administración | Pruebas de API con **Newman** en Jenkins, paginación del listado (DA-07) y caché por recurso en React (DA-08) |
| Sharmely Yesenia Quispe Chávez | [@Yesenia15101](https://github.com/Yesenia15101) | Materiales | Pruebas de **performance con JMeter** en Jenkins, límites transaccionales explícitos (DA-03) |
| David Augusto Quispe Lloccallasi | [@AveatrussCode](https://github.com/AveatrussCode) | Comunicaciones | Pruebas de Comunicaciones, segregación de `AttendanceRepository` (M08), adaptadores JPA/JDBC (DA-06) |

---

## 2. 🎯 Propósito del proyecto

En la Filial Arequipa las convocatorias de voluntariado (servicios, eventos, capacitaciones) se
organizaban por mensajes y hojas sueltas: era difícil saber quién se inscribió, si el equipo tenía los
perfiles necesarios (graduados, pilotos, radiooperadores), quién asistió y cuántas horas acumula cada
voluntario para graduarse.

**Convocatorias Cruz Roja** centraliza ese proceso:

| Problema | Cómo lo resuelve el sistema |
|---|---|
| Inscripciones desordenadas y duplicadas | Inscripción automática con control de **elegibilidad, cupos y cruces de horario**; sin listas de espera ni duplicados |
| Equipos incompletos | La convocatoria valida la **composición** (total, mínimo de graduados, piloto/radio) y se marca «Completa» al cubrirla |
| Horas calculadas a mano | Marcas de entrada/salida, **penalizaciones** por ausencia o tardanza, justificaciones y reportes mensuales/anuales en PDF |
| Graduación sin seguimiento | Metas de horas configurables y **progreso de graduación** por voluntario |
| Avisos perdidos | **Comunicados** institucionales y **notificaciones** personales dentro del sistema |

Además del producto, el objetivo académico del proyecto es **evolucionar** este sistema (heredado de
cursos anteriores de Ingeniería de Software y Trabajo Interdisciplinar) mediante un **pipeline de
integración y despliegue continuo**, aplicando modularidad, automatización de pruebas, análisis
estático y gestión ágil de tareas.

**Stack:** React 19 + TypeScript + Vite · Spring Boot 3.3 (Spring MVC, Spring Security, JWT) · JPA/Hibernate
· Flyway · PostgreSQL 16 · Maven · Jenkins · SonarQube · Selenium · Postman/Newman · JMeter · OWASP ZAP · Docker.

---

## 3. 🧩 Funcionalidades

### 3.1 Diagrama de Casos de Uso (UML)

<p align="center"><img src="docs/img/diagramas/casos-de-uso.png" alt="Diagrama de casos de uso" width="90%"></p>

| Actor | Qué puede hacer |
|---|---|
| **Visitante** | Solicitar una cuenta e iniciar sesión cuando Jefatura la activa |
| **Voluntario** (en formación o graduado) | Consultar convocatorias compatibles, inscribirse, ver su programación, marcar asistencia, justificar, pedir reemplazo, consultar horas y progreso; los graduados registran su ciclo anual |
| **Responsable asignado** | Voluntario graduado que gestiona **solo** la convocatoria asignada: abrir/cerrar el servicio, revisar asistencia y pedir materiales |
| **Jefatura** | Administrar cuentas y metas, crear/publicar/cancelar convocatorias, asignar equipo y responsable, resolver solicitudes, aprobar reportes y publicar comunicados |

<details>
<summary><b>Requisitos funcionales y su componente principal (clic para ver)</b></summary>

| ID | Capacidad | Componente principal |
|---|---|---|
| RF01 | Acceder y administrar cuentas/perfil | `AccountsUseCases` |
| RF02 | Crear, publicar, editar o cancelar convocatorias | `ServicesUseCases` |
| RF03 | Consultar e inscribirse | `EnrollmentUseCases` / `CalloutWorkflow` |
| RF04 | Componer equipo y asignar responsable | `ServicesUseCases` / `Callout` |
| RF05 | Consultar programación y operar el servicio | `ServicesUseCases` |
| RF06 | Registrar, confirmar y revisar asistencia | `AttendanceUseCases` |
| RF07 | Justificar o solicitar reemplazo | `JustificationUseCases` / `ReplacementUseCases` |
| RF08 | Horas, graduación y aprobación de reportes | `AttendanceReportUseCases` / `MonthlyClosureUseCases` |
| RF09 | Solicitudes de materiales | `MaterialsUseCases` |
| RF10 | Publicar y consultar avisos | `NoticesUseCases` |
| RF11 | Registrar ciclo anual | `AnnualEnrollmentUseCases` |

Las 30 reglas de negocio (RN01–RN30) y sus criterios de aceptación están en
[docs/REQUISITOS.md](docs/REQUISITOS.md).
</details>

**Ciclo de vida de una convocatoria** — la regla de negocio más importante del sistema:

<p align="center"><img src="docs/img/diagramas/estados-convocatoria.png" alt="Estados de una convocatoria" width="90%"></p>

### 3.2 Prototipo / Interfaz gráfica (GUI)

El frontend es una SPA en React. El acceso usa JWT: el token se guarda **solo en memoria**, por lo que al
recargar la página se vuelve a iniciar sesión.

<table>
  <tr>
    <td align="center" width="50%"><img src="docs/img/capturas/app-login.png" alt="Inicio de sesión"><br><sub><b>Inicio de sesión</b> con cuentas de demostración</sub></td>
    <td align="center" width="50%"><img src="docs/img/capturas/app-registro.png" alt="Solicitud de cuenta"><br><sub><b>Solicitud de cuenta</b>: queda PENDIENTE hasta que Jefatura la active</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/img/capturas/app-inicio.png" alt="Inicio del voluntario"><br><sub><b>Inicio del voluntario</b></sub></td>
    <td align="center"><img src="docs/img/capturas/app-convocatorias.png" alt="Listado de convocatorias"><br><sub><b>Convocatorias</b>: listado paginado con filtros</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/img/capturas/app-detalle.png" alt="Detalle e inscripción"><br><sub><b>Detalle</b>: requisitos, cupos e inscripción</sub></td>
    <td align="center"><img src="docs/img/capturas/app-jefatura.png" alt="Gestión de Jefatura"><br><sub><b>Jefatura</b>: crear, publicar y armar el equipo</sub></td>
  </tr>
  <tr>
    <td align="center" colspan="2"><img src="docs/img/capturas/app-reportes.png" alt="Horas y reportes" width="50%"><br><sub><b>Horas, reportes mensuales y progreso de graduación</b></sub></td>
  </tr>
</table>

**Cuentas demo** (perfil `local-demo`, contraseña `convocatorias`): `voluntario@demo.pe` (voluntario),
`maria@demo.pe` (graduada) y `jefatura@demo.pe` (Jefatura).

**Recorrido sugerido:** Jefatura crea y publica una convocatoria → el voluntario revisa condiciones y se
inscribe → Jefatura consulta la cobertura y el equipo → se abre el servicio, se marcan asistencias y se
confirman horas.

---

## 4. 🧱 Modelo de Dominio

El dominio se modeló con **DDD táctico**: cada módulo tiene sus agregados (raíces que protegen
invariantes), entidades y *value objects*. Las clases del dominio son Java puro (muchas son `record`
inmutables) y **no tienen anotaciones JPA**: la persistencia se mapea aparte en `infrastructure/persistence`.

<p align="center"><img src="docs/img/diagramas/modelo-dominio.png" alt="Modelo de dominio" width="100%"></p>

| Concepto | Tipo DDD | Qué protege |
|---|---|---|
| `Callout` + `TeamCapacity` + `ServiceWindow` | Agregado + VO | Cupos inclusivos, reservas de graduados/piloto/radio, horarios, publicación y operación |
| `Enrollment` | Entidad | Transiciones de la inscripción: confirmar, asignar responsable, cancelar por reemplazo |
| `Attendance` + `ServiceRules` | Agregado + política | Horas reconocidas, deducciones por ausencia (2× duración) o tardanza (> 10 min) |
| `Justification` / `MonthlyBalance` | Agregado / VO | Decisiones y ajustes sin reescribir cierres mensuales |
| `MaterialRequest` | Agregado | Recepción ≤ solicitado y devolución ≤ recibido, una sola vez |
| `Volunteer` | Agregado | Roles, estados de cuenta y protección del acceso propio de Jefatura |
| `HourTargets` | VO | Metas de horas entre 0.01 y 100 000 con 2 decimales |
| `Notification` / `Announcement` | Entidad / VO | Propiedad del aviso y conservación de la primera lectura |

### Módulos (bounded contexts)

<p align="center"><img src="docs/img/diagramas/mapa-contextos.png" alt="Mapa de contextos" width="95%"></p>

| Módulo | Paquete | Responsabilidad | Tablas principales |
|---|---|---|---|
| **Membresía** | `membership` | Cuentas, perfil, condición, habilitaciones y ciclo anual | `users`, `volunteer_profiles`, `annual_enrollments`, `graduation_history` |
| **Operaciones** | `operations` | Convocatorias, equipo, asistencia, incidencias, horas y materiales | `callouts`, `enrollments`, `attendance_records`, `justifications`, `material_requests` |
| **Administración** | `administration` | Metas institucionales de horas | `volunteer_hour_targets` |
| **Comunicaciones** | `communications` | Comunicados y avisos personales | `announcements`, `notifications` |
| *shared* / *bootstrap* | — | Contratos entre módulos / composición y transacciones (no son áreas de negocio) | — |

---

## 5. 🏛️ Visión general de la arquitectura

**Patrón:** MVC + Módulos + Capas → un **monolito modular** (un solo JAR y una base PostgreSQL), con
**DDD** para definir los módulos y **Arquitectura Limpia** dentro de cada uno.

<p align="center"><img src="docs/img/diagramas/arquitectura-general.png" alt="Arquitectura general" width="100%"></p>

### Arquitectura Limpia

<p align="center"><img src="docs/img/diagramas/arquitectura-limpia.png" alt="Arquitectura limpia" width="85%"></p>

- **MVC:** la *Vista* es React; los *Controladores* son las clases `*Controller` de `web`; el *Modelo*
  son los casos de uso y el dominio.
- **Inversión de dependencias:** los casos de uso dependen de **puertos** (interfaces como
  `EnrollmentRepository`, `CalloutReadRepository`); los adaptadores `Jpa*Repository` los implementan.
- **ORM:** JPA/Hibernate mapea el esquema existente (`ddl-auto=validate`); Flyway versiona las migraciones.
  Algunas capacidades heredadas siguen en adaptadores JDBC usados **por composición**, no por herencia.
- **Reglas verificadas automáticamente** con **ArchUnit** (`ArchitectureTest`): los módulos de negocio no
  se importan entre sí y el dominio no depende de Spring, JPA ni SQL.

### Diagrama de Paquetes y clases principales

<p align="center"><img src="docs/img/diagramas/paquetes.png" alt="Diagrama de paquetes" width="100%"></p>

### Ejemplo de interacción entre capas: inscribirse en una convocatoria

<p align="center"><img src="docs/img/diagramas/secuencia-inscripcion.png" alt="Secuencia de inscripción" width="100%"></p>

<details>
<summary><b>Estructura del repositorio (clic para ver)</b></summary>

```text
Convocatorias_CruzRoja/
├── backend/                     Spring Boot 3.3 · Java 17 · Maven Wrapper
│   └── src/main/java/pe/cruzroja/convocatorias/
│       ├── membership/          web · application · domain · infrastructure (+ security JWT)
│       ├── operations/          web · application · domain · infrastructure
│       ├── administration/      web · application · domain · infrastructure
│       ├── communications/      web · application · domain · infrastructure
│       ├── shared/              contratos entre módulos, errores, OpenAPI, PDF
│       └── bootstrap/           composition root y transacciones
├── frontend/                    React 19 · TypeScript · Vite · Vitest
├── docs/                        requisitos, arquitectura, API (OpenAPI, Postman), calidad
├── performance/jmeter/          planes JMeter y umbrales
├── security/zap/                política de OWASP ZAP
├── tools/                       helpers del pipeline (Python/Node) y sus pruebas
├── Jenkinsfile                  pipeline CI/CD principal
├── .github/workflows/ci.yml     CI de respaldo en GitHub Actions
├── compose.yaml                 PostgreSQL (y Adminer opcional) con Docker
└── sonar-project.properties     análisis SonarQube full-stack
```
</details>

---

## 6. 🔌 Módulos y servicios REST (OpenAPI + Swagger)

La API se documenta con el estándar **OpenAPI 3.0**, generado *code-first* por **springdoc 2.6** desde los
controladores. Contrato completo: [`docs/api/convocatorias.openapi.yaml`](docs/api/convocatorias.openapi.yaml)
(**68 rutas · 77 operaciones**).

| Recurso | URL local |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Contrato JSON / YAML | http://localhost:8080/v3/api-docs · `/v3/api-docs.yaml` |
| Contrato por módulo | `/v3/api-docs/membresia` · `/administracion` · `/operaciones` · `/comunicaciones` |

**Seguridad:** `POST /auth/login` devuelve un `accessToken` (JWT). El resto de operaciones exige
`Authorization: Bearer <token>`. Errores: JSON `{"mensaje": "..."}` con 400, 401, 403 o 404.

<table>
  <tr>
    <td width="50%"><img src="docs/img/capturas/swagger-modulos.png" alt="Swagger: módulos"><br><sub>Swagger UI agrupado por <b>módulo · feature</b></sub></td>
    <td width="50%"><img src="docs/img/capturas/swagger-operaciones-convocatorias.png" alt="Swagger: convocatorias"><br><sub>Operaciones del módulo <b>Operaciones · Convocatorias</b></sub></td>
  </tr>
</table>

<details>
<summary><b>Detalle de una operación: <code>GET /api/v1/callouts</code> (parámetros y respuestas)</b></summary>
<p align="center"><img src="docs/img/capturas/swagger-listar-convocatorias.png" alt="GET /api/v1/callouts en Swagger" width="85%"></p>
</details>

> Las capturas de Swagger se generaron renderizando el contrato versionado `convocatorias.openapi.yaml`
> en Swagger UI. Con el backend en marcha se ve lo mismo en `/swagger-ui.html`.

### 🔵 Módulo Membresía — *cuentas, autenticación, perfil y ciclo anual*

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `POST` | `/api/v1/auth/login` | `LoginRequest {email, password}` | Iniciar sesión y obtener un JWT |
| `GET` | `/api/v1/auth/me` | — | Consultar la cuenta autenticada |
| `POST` | `/api/v1/auth/logout` | — | Cerrar acceso en el cliente |
| `POST` | `/api/v1/auth/register` | `Registration` | Solicitar una cuenta |
| `GET` | `/api/v1/users` | — | Consultar cuentas (Jefatura) |
| `PUT` | `/api/v1/users/{id}` | `id` · `Review` | Revisar estado y habilitaciones de una cuenta |
| `GET` | `/api/v1/users/changes` | — | Cambios de perfil pendientes |
| `POST` | `/api/v1/users/{id}/changes` | `id` · `Decision` | Resolver un cambio de perfil |
| `GET` | `/api/v1/users/{id}/graduation-progress` | `id` | Progreso de graduación de una cuenta |
| `GET` | `/api/v1/profile` | — | Consultar mi perfil |
| `PUT` | `/api/v1/profile/phone` | `Phone` | Actualizar mi teléfono |
| `GET` · `POST` | `/api/v1/profile/changes` | `Profile` | Consultar / solicitar cambios de datos personales |
| `GET` | `/api/v1/profile-requests/{id}` | `id` | Consultar una solicitud de cambio |
| `GET` · `POST` | `/api/v1/profile/annual-enrollments` | `Request {year}` | Consultar / registrar mi ciclo anual |
| `GET` · `POST` | `/api/v1/users/{id}/annual-enrollments` | `id` · `Request` | Ciclo anual de una cuenta (Jefatura) |

**Modelos clave:** `Volunteer` (agregado), `AnnualEnrollment`, `VolunteerProfile`, `RegistrationReceipt`.

### 🔴 Módulo Operaciones — *convocatorias, inscripción, asistencia, reemplazos y materiales*

<details open>
<summary><b>Convocatorias (19 operaciones)</b></summary>

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `GET` | `/api/v1/callouts` | `page`, `size`, `q`, `statuses`, `history` | Listar con paginación y filtros |
| `POST` | `/api/v1/callouts` | `CalloutRequest` | Crear un borrador |
| `GET` · `PUT` | `/api/v1/callouts/{id}` | `id` · `CalloutRequest` | Consultar detalle / editar |
| `POST` | `/api/v1/callouts/{id}/status` | `id` · `StatusRequest` | Publicar (ABIERTA) o cancelar |
| `POST` | `/api/v1/callouts/{id}/operation` | `id` · `OperationRequest {ABRIR\|CERRAR}` | Abrir o cerrar el servicio |
| `GET` | `/api/v1/callouts/{id}/enrollments` | `id` | Inscripciones de la convocatoria |
| `POST` | `/api/v1/enrollments/{id}/review` | `id` · `Review` | Revisar una inscripción |
| `GET` | `/api/v1/enrollments` | — | Mis inscripciones |
| `PUT` | `/api/v1/callouts/{id}/responsible` | `id` · `Responsible` | Asignar responsable |
| `POST` | `/api/v1/callouts/{id}/responsible/change` | `id` · `ResponsibleChange` | Cambiar o retirar responsable con auditoría |
| `GET` | `/api/v1/callouts/{id}/responsible/history` · `/responsible-candidates` | `id` | Historial / candidatos |
| `GET` · `POST` | `/api/v1/callouts/{id}/photo` | `id` · multipart | Foto privada del equipo |
| `GET` | `/api/v1/profile/photos` | — | Convocatorias con fotos visibles en mi perfil |
| `GET` | `/api/v1/schedule` · `/schedule/pdf` | `date` | Programación diaria (JSON / PDF) |
| `GET` | `/api/v1/service-codes` | — | Códigos de servicio E/I/G |
</details>

<details>
<summary><b>Inscripción y asignación (3)</b></summary>

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `POST` | `/api/v1/callouts/{id}/enrollments` | `id` · `EnrollmentRequest {position, requirementsAccepted}` | Inscribirme |
| `POST` | `/api/v1/callouts/{id}/assignments` | `id` · `Assignment` | Asignación directa por Jefatura |
| `GET` | `/api/v1/callouts/{id}/assignment-candidates` | `id`, `position` | Candidatos elegibles |
</details>

<details>
<summary><b>Asistencia, horas y reportes (21)</b></summary>

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `POST` | `/api/v1/enrollments/{id}/mark` | `id` · `Mark` | Registrar marca de entrada/salida |
| `POST` | `/api/v1/attendance/{id}/confirm` | `id` · `Confirmation` | Confirmar asistencia y horas |
| `POST` | `/api/v1/enrollments/{id}/correction` | `id` · `Reason` | Solicitar corrección |
| `GET` · `POST` | `/api/v1/attendance-reviews/{id}` · `/resolve` | `id` · `Resolution` | Consultar / resolver revisión |
| `POST` | `/api/v1/attendance/{id}/justifications` | `id`, `reason` · multipart | Justificar ausencia o tardanza |
| `GET` | `/api/v1/justifications` | — | Justificaciones visibles |
| `POST` | `/api/v1/justifications/{id}/resolve` | `id` · `Resolution` | Resolver justificación |
| `GET` | `/api/v1/callouts/{id}/attendance` | `id` | Asistencia del equipo |
| `GET` | `/api/v1/attendance` · `/attendance/progress` | — | Mi asistencia / mi progreso |
| `GET` | `/api/v1/attendance/hours` · `/hours/pdf` | `month` | Mis horas del mes (JSON / PDF) |
| `GET` | `/api/v1/attendance/year` · `/year/pdf` | `year` | Mis horas del año (JSON / PDF) |
| `GET` | `/api/v1/reports` · `/reports/pdf` · `/reports/status` | `month` | Reporte mensual y estado del cierre |
| `POST` | `/api/v1/reports/approve` | `month` | Aprobar cierre mensual |
| `GET` | `/api/v1/reports/annual` · `/annual/pdf` | `year` | Reporte anual |
</details>

<details>
<summary><b>Justificaciones y reemplazos (5) · Materiales (5)</b></summary>

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `POST` | `/api/v1/enrollments/{id}/cancel-request` | `id`, `reason`, `proposedReplacementName` | Solicitar cancelación o reemplazo |
| `GET` | `/api/v1/justifications/{id}` · `/evidence` | `id` | Detalle / evidencia privada |
| `GET` | `/api/v1/justifications/{id}/replacement-candidates` | `id` | Candidatos a reemplazo |
| `POST` | `/api/v1/justifications/{id}/replacement-resolution` | `id` · `Resolution` | Resolver reemplazo |
| `GET` · `POST` | `/api/v1/callouts/{id}/materials` | `id` · `Material` | Consultar / solicitar materiales |
| `GET` | `/api/v1/callouts/{id}/materials/pdf` | `id` | Solicitud de materiales en PDF |
| `POST` | `/api/v1/materials/{id}/handover` | `id` · `Handover` | Registrar recepción o devolución |
| `GET` | `/api/v1/material-catalog` | — | Catálogo de materiales |
</details>

**Modelos clave:** `Callout` (agregado), `Enrollment`, `TeamCapacity`, `ServiceWindow`, `Attendance`,
`Justification`, `MaterialRequest`; respuesta tipada `CalloutResponse` y página `CalloutPage`.

### 🟠 Módulo Administración — *metas institucionales*

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `GET` | `/api/v1/administration` | — | Consultar metas de horas |
| `PUT` | `/api/v1/administration` | `{trainingHours, graduateHours}` (0.01–100000, 2 decimales) | Actualizar metas |

**Modelo clave:** `HourTargets` (value object).

### 🟢 Módulo Comunicaciones — *comunicados y notificaciones*

| Método | URL | Parámetros / cuerpo | Propósito |
|---|---|---|---|
| `GET` | `/api/v1/notifications` | — | Mis notificaciones y comunicados visibles |
| `POST` | `/api/v1/notifications/{id}/read` | `id` | Marcar como leída |
| `POST` | `/api/v1/announcements` | `Announcement {title, body, audience}` | Publicar comunicado (Jefatura) |

**Modelos clave:** `Notification` (entidad), `Announcement` (value object). · **Sistema:** `GET /api/v1/health`.

---

## 7. ⚙️ Pipeline CI/CD: etapas y tareas

El pipeline está definido como código en el [`Jenkinsfile`](Jenkinsfile) (Declarative Pipeline) y se
ejecuta como job **Pipeline script from SCM** sobre la rama `development`. Se **dispara por eventos**:
`pollSCM('H/5 * * * *')` detecta cada commit o merge en el repositorio (sin necesidad de un webhook
público), y también puede lanzarse con **Build Now**.

<p align="center"><img src="docs/img/diagramas/pipeline.png" alt="Pipeline CI/CD" width="100%"></p>

<table>
  <tr>
    <td width="50%"><img src="docs/img/capturas/jenkins-stage-view.png" alt="Jenkins Stage View"><br><sub><b>Stage View</b> del job <code>Convocatorias_Calidad</code></sub></td>
    <td width="50%"><img src="docs/img/capturas/jenkins-config-scm.png" alt="Configuración del job"><br><sub>Job: <b>Pipeline from SCM</b>, rama <code>*/development</code>, <code>Poll SCM</code></sub></td>
  </tr>
</table>

### Resumen de etapas

| # | Etapa Jenkins | Tarea del enunciado | Herramienta | Qué se verifica | Evidencia archivada |
|---|---|---|---|---|---|
| 1 | **Preparar** | — | Git, Docker, npm, Maven Wrapper | Checkout, versiones de herramientas, pruebas de los helpers, dependencias por *lockfile*, PostgreSQL efímero | — |
| 2 | **Construir y probar** | a) Construcción · c) Unitarias | Maven, JUnit 5, Mockito, ArchUnit, JaCoCo, Spotless · Vite, Vitest | Compilación, gestión de dependencias, empaquetado JAR, formato, pruebas y cobertura | `surefire-reports`, `site/jacoco`, `frontend/coverage` |
| 3 | **Selenium** | d) Funcionales | Selenium 4.27 + JUnit, Chrome headless | 8 escenarios E2E sobre el JAR y el frontend | `e2e-reports`, capturas `*-failure.png` |
| 4 | **API Newman** | Pruebas de API | Postman + Newman 6.2.1 | 60 escenarios BDD con JWT: códigos HTTP, estructura de la respuesta y reglas de negocio | `target/postman/*.xml` |
| 5 | **SonarQube y Quality Gate** | b) Análisis estático | SonarQube + Scanner CLI | Bugs, vulnerabilidades, *code smells*, duplicación y cobertura backend + frontend | `sonar-evidence/` |
| 6 | **JMeter** | e) Performance | Apache JMeter 5.6.3 | Carga de salud + recorrido autenticado; P95 ≤ 5 s y 0 % de errores | `performance/results`, `performance/report` |
| 7 | **OWASP ZAP** | f) Seguridad | ZAP Automation Framework | Importa OpenAPI, spider y escaneo activo acotado; bloquea riesgo alto | `security/reports` (HTML/JSON) |
| 8 | **Artefactos de validación** | h) Entrega | `archiveArtifacts` | JAR + `frontend/dist` con *fingerprint* | `convocatorias-backend-*.jar`, `dist/**` |
| — | `post { always }` | g) Issues · limpieza | — | Retira la base del build y publica todos los reportes | Test Result + artefactos |

### Resultado del último build (#11, rama `development`)

| Etapa | Resultado |
|---|---|
| Construir y probar + Selenium + Newman (JUnit) | **806 pruebas**: 798 aprobadas, 8 omitidas (las de Selenium en la etapa unitaria), **0 fallos** |
| Cobertura JaCoCo (backend) | **90 %** de instrucciones · 75 % de ramas |
| SonarQube | Quality Gate **Passed** · cobertura global 85,2 % · 0 issues de seguridad y fiabilidad · duplicación 0,0 % |
| JMeter (recorrido autenticado) | 120 muestras, **0 % de errores**, P95 = 267 ms (presupuesto: 5000 ms) |
| OWASP ZAP | **0 alertas de riesgo alto** · 2 medias · 1 baja · 2 informativas |

> 🔁 Una etapa fallida **detiene** las siguientes: el pipeline nunca muestra como aprobada una etapa que no se ejecutó.
> Cada build usa bases PostgreSQL diferentes (integración, Selenium, Newman, JMeter, ZAP) en puertos dinámicos y las elimina al terminar.

### a) Construcción automática — Maven + npm

```groovy
npm('run check')                    // TypeScript sin errores
npm('run build')                    // bundle de producción en frontend/dist
maven('-B -ntp -Pquality verify')   // compila, resuelve dependencias, prueba y empaqueta el JAR
```

- **Compilación:** Java 17 (`java.version` en el `pom.xml`); frontend con `tsc` + Vite.
- **Gestión de dependencias:** Maven Wrapper + `pom.xml` (Spring Boot parent 3.3.5) y `npm ci` desde `package-lock.json`.
- **Empaquetado:** `spring-boot-maven-plugin` genera `convocatorias-backend-2.7.0-SNAPSHOT.jar`; Vite genera `frontend/dist`.
- El perfil `-Pquality` agrega **Spotless** (formato) y **JaCoCo** (cobertura).

### b) Análisis estático — SonarQube integrado con Jenkins

Se usa el plugin *SonarQube Scanner* de Jenkins con la credencial `sonarqube-token` (nunca escrita en el
código). [`sonar-project.properties`](sonar-project.properties) analiza **backend y frontend** juntos e
importa la cobertura de JaCoCo (`jacoco.xml`) y de Vitest (`lcov.info`). `sonar.qualitygate.wait=true`
hace que el build falle si el **Quality Gate** no se aprueba.

<table>
  <tr>
    <td width="50%"><img src="docs/img/capturas/sonarqube-dashboard.png" alt="SonarQube dashboard"><br><sub>Dashboard del proyecto <code>convocatorias</code></sub></td>
    <td width="50%"><img src="docs/img/capturas/sonarqube-quality-gate.png" alt="Quality Gate"><br><sub>Resultado del <b>Quality Gate</b></sub></td>
  </tr>
</table>

Los hallazgos de SonarQube se convirtieron en issues de refactorización (por ejemplo `SQ-01`…`SQ-05`,
`[M01]`…`[M21]`) y se resolvieron con commits enlazados. Detalle en [docs/SONAR_*.md](docs/) y
[docs/backend-sonar-maintainability.md](docs/backend-sonar-maintainability.md).

### c) Pruebas unitarias — JUnit 5 + Mockito

| Suite | Cantidad | Dónde |
|---|---|---|
| Backend: unitarias, dominio, arquitectura e integración | ~50 clases · 297 métodos `@Test` | `backend/src/test/java` |
| Pruebas con dobles de prueba (Mockito `@Mock`, `when`, `verify`, `inOrder`) | 20 clases | p. ej. `MaterialsUseCasesTest`, `AttendanceUseCasesTest` |
| Reglas de arquitectura (ArchUnit) | `ArchitectureTest`, `PersistenceMappingTest` | `architecture/` |
| Frontend (Vitest + Testing Library) | **14 archivos · 176 pruebas** | `frontend/src/**/*.test.tsx` |

Ejemplo real de **mocking** (`MaterialsUseCasesTest`, patrón *Arrange–Act–Assert*): el caso de uso es real
y sus colaboradores son `@Mock`; se comprueba que, si el permiso se niega, no se lee ni se escribe nada.

```java
@Test
void deniedPermissionPreventsCatalogReadsAndWrites() {
    // Arrange
    var snapshot = service("PUBLICADA", NOW.plusHours(1));
    var denied = new AccessDenied("Sin permiso de operacion");
    var request = new MaterialsUseCases.Material(MATERIAL, "Botiquin", 1, "Completo");
    when(workflow.locked(CALLOUT)).thenReturn(snapshot);
    doThrow(denied).when(workflow).operationPermission(snapshot);

    // Act + Assert
    assertSame(denied, assertThrows(AccessDenied.class, () -> useCases.request(CALLOUT, request)));
    verifyNoInteractions(repository, context);
}
```

<table>
  <tr>
    <td width="50%"><img src="docs/img/capturas/vitest-frontend.png" alt="Vitest"><br><sub>Ejecución real de las <b>176 pruebas del frontend</b> (Vitest)</sub></td>
    <td width="50%"><img src="docs/img/capturas/jenkins-test-result.png" alt="Jenkins Test Result"><br><sub><b>Test Result</b> de Jenkins (JUnit de backend, frontend, Selenium y Newman)</sub><br><br><img src="docs/img/capturas/jacoco.png" alt="JaCoCo"><br><sub>Cobertura <b>JaCoCo</b> del backend</sub></td>
  </tr>
</table>

> Última verificación local registrada en [VALIDACION_INTEGRACION.md](docs/api/VALIDACION_INTEGRACION.md)
> (14/12/2026): backend **304 pruebas detectadas, 206 aprobadas, 98 omitidas** (las que requieren
> PostgreSQL o navegador se omiten sin base de datos; en Jenkins sí se ejecutan con su PostgreSQL efímero),
> 0 fallos; frontend **176/176**.

### d) Pruebas funcionales — Selenium integrado con Jenkins

`BrowserTest` levanta Chrome headless contra el JAR real y el frontend, con datos demo en una base desechable:

| Escenario E2E | Qué comprueba |
|---|---|
| `volunteerCanLoginReadDetailsAndLogout` | Login, lectura del detalle y cierre de sesión |
| `registrationIsPendingAndDoesNotAllowImmediateLogin` | Una cuenta nueva queda PENDIENTE y no puede entrar |
| `chiefCreatesCalloutDraft` | Jefatura crea un borrador |
| `chiefPublishesSlotsAndVolunteerIsAcceptedWithoutApproval` | Publicación e inscripción automática aceptada |
| `chiefSetsConditionTargetsAndDirectlyEnrollsAnEligibleVolunteer` | Metas por condición y asignación directa |
| `graduatesRegisterAnAnnualCycleAndBothReportPeriodsAreAvailable` | Ciclo anual de graduados y reportes mensual y anual disponibles |
| `replacementUsesNamesNotCodesAndNotificationOpensChiefAssignment` | Flujo de reemplazo y notificación |
| `responsibilityIsAssignedOnceAndRevokedThroughAnExplicitAuditedAction` | Asignación y retiro auditado del responsable |

<p align="center"><img src="docs/img/capturas/selenium-resultados.png" alt="Resultados Selenium" width="70%"></p>

> En **Test Result** cada escenario aparece dos veces: omitido en «Construir y probar» (sin navegador) y
> **aprobado en la etapa «Selenium»**, que es la que lo ejecuta de verdad (8/8 en el build #11).

### Pruebas de API — Postman/Newman integrado con Jenkins

Cuatro colecciones BDD (*Dado / Cuando / Entonces*) en [`docs/api/jwt/`](docs/api/jwt/), una por módulo:
**Membresía 15 · Administración 9 · Operaciones 30 · Comunicaciones 6 = 60 escenarios**. Cada escenario
valida **código HTTP, campos de la respuesta y valores de negocio** (por ejemplo, que una meta inválida no
cambie), y restaura los datos que modifica. Los **tiempos de respuesta** se controlan en la etapa JMeter (P95).
Matriz completa: [ESCENARIOS_BDD.md](docs/api/jwt/ESCENARIOS_BDD.md).

```text
M01  Dado credenciales válidas de Jefatura   Cuando POST /auth/login       Entonces 200 + JWT; /auth/me reconoce el Bearer
A05  Dado las metas originales               Cuando PUT /administration    Entonces 400 con 60.123 y las metas no cambian
O09  Dado una convocatoria publicada propia  Cuando POST /callouts/{id}/enrollments  Entonces 200 + inscripción CONFIRMADA
```

<p align="center"><img src="docs/img/capturas/newman-resultados.png" alt="Resultados Newman" width="70%"></p>

### e) Pruebas de performance — JMeter integrado con Jenkins

| Plan | Carga | Validaciones |
|---|---|---|
| `performance/jmeter/health-load-test.jmx` | 100 peticiones a `/api/v1/health` | HTTP 200 |
| `performance/jmeter/journey.jmx` | 10 usuarios × 3 vueltas (120 muestras): login → listado paginado → detalle → horas | HTTP + JSON; JWT solo en memoria |
| `performance/jmeter/thresholds.json` | Presupuesto de regresión | todas las muestras, **0 % errores**, **P95 ≤ 5000 ms** |

<p align="center"><img src="docs/img/capturas/jmeter-reporte.png" alt="Reporte JMeter" width="70%"></p>

### f) Pruebas de seguridad — OWASP ZAP integrado con Jenkins

ZAP (Automation Framework) se ejecuta contra los servidores temporales del build: comprueba
`/auth/me` con JWT, **importa el contrato OpenAPI**, recorre con *spider* y hace un **escaneo activo**
acotado. La política [`security/zap/policy.json`](security/zap/policy.json) **bloquea el build con
alertas de riesgo alto**; las medias y bajas quedan en el reporte para revisión.

<p align="center"><img src="docs/img/capturas/zap-reporte.png" alt="Reporte ZAP" width="70%"></p>

### g) Gestión de issues — GitHub Issues

- Cada cambio nace como **issue** con etiqueta, responsable y **criterios de aceptación en checklist**.
- Los commits y PR mencionan el issue (`Fix #123`); al fusionar, GitHub **cierra el issue automáticamente**
  y **notifica** a los asignados y a quienes siguen el repositorio.
- El seguimiento visual está en el tablero de GitHub Project ([sección 8](#8--gestión-de-tareas-con-github-project)).

### h) Gestión de entrega (despliegue)

**Implementado hoy:**

- El pipeline produce y **archiva el entregable** de cada build exitoso: `convocatorias-backend-*.jar`
  y `frontend/dist/**`, con *fingerprint* para rastrear qué build generó cada archivo.
- **Docker** ya forma parte del pipeline: cada etapa crea su **contenedor PostgreSQL efímero**,
  etiquetado con el build, y lo elimina en `post { always }`.
- Para el entorno local, [`compose.yaml`](compose.yaml) levanta PostgreSQL 16 (y Adminer opcional).

<p align="center"><img src="docs/img/capturas/jenkins-artefactos.png" alt="Artefactos de Jenkins" width="48%"> <img src="docs/img/capturas/docker.png" alt="Docker" width="48%"></p>

> 🚧 **Pendiente:** contenerizar la propia aplicación (`Dockerfile` del backend que sirva también el
> frontend) y añadir una etapa **«Desplegar»** que construya la imagen y la levante con `docker compose`
> tras aprobar todas las pruebas. Hasta entonces el pipeline entrega artefactos, pero no despliega la aplicación.

### Respaldo: GitHub Actions

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) repite en la nube la construcción, las pruebas
backend/frontend, Selenium, Newman y un SonarQube temporal con Quality Gate en cada push/PR. **No sustituye a
Jenkins**: sirve como verificación rápida en cada PR. Detalle en [docs/PIPELINE.md](docs/PIPELINE.md).

<p align="center"><img src="docs/img/capturas/github-actions.png" alt="GitHub Actions" width="70%"></p>

---

## 8. 📋 Gestión de tareas con GitHub Project

Planificamos y seguimos el trabajo con un **tablero Kanban en GitHub Project** enlazado a los issues del repositorio.

<p align="center"><img src="docs/img/diagramas/kanban.png" alt="Flujo Kanban" width="100%"></p>

| Columna | Significado |
|---|---|
| **TO-DO** | Backlog priorizado |
| **CURRENT** | Tareas elegidas para la semana |
| **ITERATION** | Comprometidas en la iteración en curso |
| **IN PROGRESS** | Rama creada y commits en curso |
| **FIX VALIDATION** | PR abierto: revisión de pares, CI y checklist |
| **DONE** | PR fusionado e issue cerrado |

<p align="center"><img src="docs/img/capturas/github-project.png" alt="Tablero GitHub Project" width="100%"></p>

> En GitHub hay dos tableros enlazados al repositorio: **Cruz Roja Planning** (columnas *Todo · Current
> Iteration · In progress · Fix Validation · Done*, con las tareas de los laboratorios) y **Convocatorias
> Cruz Roja _ v2** (*Backlog · Ready · In progress · In review · Done*), que se usó para los refactorings
> DA/SQ de la última iteración y es el de la captura.

### Tipos de tareas (etiquetas)

| Tipo del enunciado | Etiqueta | Ejemplos reales |
|---|---|---|
| **Nuevos requisitos** (historias de usuario / tareas técnicas) | `enhancement` | #8 *maven shared kernel*, #16–#31 preparar entornos por módulo, DA-07 paginar listado (#119) |
| **Mejoras** (refactorizaciones – *smells*) | `refactoring` | #50–#75 (M01–M21, R01–R05), DA-01…DA-08, SQ-01…SQ-05 |
| **Correcciones** (bugs / vulnerabilidades / defectos) | `bug`, `security` | #12 seguridad y recursos, R02 restringir Adminer a localhost (#61), #146 Newman y metas restaurables |
| Pruebas | `unit test`, `testing` | #17–#33 pruebas por módulo, #41, #44, #47 |

Estado al 15/12/2026: **67 issues, 65 cerrados**; etiquetas más usadas: `refactoring` (28), `unit test` (13), `enhancement` (8).

<table>
  <tr>
    <td width="50%"><img src="docs/img/capturas/github-issues.png" alt="Issues"><br><sub>Issues cerrados con etiquetas y responsables</sub></td>
    <td width="50%"><img src="docs/img/capturas/github-issue-detalle.png" alt="Detalle de issue"><br><sub>Issue con <b>checklist</b> de criterios de aceptación y commit/PR enlazados</sub></td>
  </tr>
</table>

### Trazabilidad: issue → commit → PR → pipeline

<p align="center"><img src="docs/img/diagramas/trazabilidad.png" alt="Trazabilidad" width="100%"></p>

### Estrategia de ramas

<p align="center"><img src="docs/img/diagramas/ramas.png" alt="Estrategia de ramas" width="85%"></p>

| Paso | Flujo | Cómo lo hacemos |
|---|---|---|
| Crear ramas | `main` → `development` → *feature* | Una rama por issue desde `development`: `refactor/natslpx-123-…`, `119-da-07-paginar-listado`, `ci/jenkins-selenium`, `test/…`, `fix/…` |
| Integrar (merge) | *feature* → `development` → `main` | Pull Request revisado hacia `development`; luego PR de `development` a `main` (p. ej. **#139**) |
| Sincronizar | `main` → `development` → *feature* | `git merge`/`rebase` de `development` en la rama antes de abrir el PR (p. ej. *«Merge branch 'development' into refactor/…»*) |

<table>
  <tr>
    <td width="50%"><img src="docs/img/capturas/github-ramas.png" alt="Ramas"><br><sub>Ramas <code>main</code>, <code>development</code> y por feature</sub></td>
    <td width="50%"><img src="docs/img/capturas/github-pull-requests.png" alt="Pull requests"><br><sub>Pull requests fusionados</sub></td>
  </tr>
</table>

---

## 9. 🚀 Planificación de release

```text
GitHub Project  →  Issues  →  Commits («Fix #n»)  →  Pull Request  →  development (Jenkins)  →  main  →  GitHub Release
```

| Release | Contenido | Estado |
|---|---|---|
| **v2.7.0** | JWT stateless, OpenAPI/Swagger por módulo, 60 escenarios Postman BDD, contratos tipados, paginación, transacciones explícitas, pipeline Jenkins con Selenium, Newman, SonarQube, JMeter y ZAP | Integrada en `development`; el PR #139 llevó la primera parte a `main` |

Para publicar la release: fusionar `development` en `main` por PR → crear la etiqueta `v2.7.0` →
**GitHub → Releases → Draft a new release**, adjuntando el JAR y `frontend/dist` archivados por el build de
Jenkins de ese commit, y listando los issues cerrados.

---

## 10. 🛠️ Prácticas de desarrollo aplicadas

| Práctica | Cómo se aplica | Dónde verlo |
|---|---|---|
| **Domain-Driven Design** | 4 *bounded contexts*, agregados, VO, lenguaje ubicuo (Convocatoria = `Callout`, Inscripción = `Enrollment`…) | [ARQUITECTURA.md](docs/ARQUITECTURA.md), [REQUISITOS.md](docs/REQUISITOS.md#lenguaje-ubicuo-del-rediseño) |
| **Arquitectura Limpia** | Capas `web → application → domain ← infrastructure`, puertos y adaptadores | ArchUnit `ArchitectureTest` |
| **SOLID** | SRP: casos de uso separados (`AttendanceUseCases` → `AttendanceReportUseCases`…); ISP: `CalloutRepository` segregado por capacidad (DA-05); DIP: puertos implementados por `Jpa*` | Issues M01, M08, DA-04, DA-05 |
| **Clean Code** | Nombres con intención, constantes en vez de números mágicos, métodos cortos, enums en vez de strings | [CALIDAD.md](docs/CALIDAD.md), issues M06, M11, M16 |
| **Estilos y convenciones** | Paquetes en minúsculas, `PascalCase`/`camelCase`, `.editorconfig`, **Spotless** obligatorio en `-Pquality` | `pom.xml`, `.editorconfig` |
| **TDD** | En la Práctica 07 (Refactoring y TDD) cada cambio empezó por una prueba que fallaba (rojo → verde → refactor); en el frontend se escribieron pruebas de caracterización antes de refactorizar (M19) | Issues de la Práctica 07, `characterization.test.tsx` |
| **Gestión de configuración** | Git con ramas por issue, PR revisados, versionado semántico `2.7.0`, migraciones Flyway | Historial del repositorio |

---

## 11. ▶️ Cómo ejecutar el proyecto

**Requisitos:** Java 17+, Node 22.12+, Docker (para PostgreSQL) y Git.

```bash
# 1. Base de datos (desde la raíz)
docker compose up -d

# 2. Backend con datos demo (otra terminal)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local-demo      # Windows: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local-demo"

# 3. Frontend (otra terminal)
cd frontend
npm ci
npm run dev
```

| Componente | Dirección |
|---|---|
| Frontend | http://localhost:5173 |
| Backend / salud | http://localhost:8080/api/v1/health |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| PostgreSQL | 127.0.0.1:5433 |
| Adminer (opcional) | http://localhost:8081 · `docker compose --profile tools up -d` |

> ⚠️ Usa el perfil `local-demo` solo con una base desechable. Si la base existía antes de Flyway, sigue la
> [adopción explícita](docs/DESARROLLO.md#base-existente-antes-del-primer-arranque) y **no borres volúmenes**.

**Pruebas:**

```bash
cd backend && ./mvnw -B -ntp -Pquality verify        # backend (las de PostgreSQL requieren TEST_DB_URL)
cd frontend && npm test                               # frontend
python3 -m unittest discover -s tools -p 'test_*.py'  # helpers del pipeline
```

**Jenkins:** guía completa paso a paso (plugins, herramientas `JAVA` y `sonar-scanner`, credencial
`sonarqube-token`, `ZAP_HOME` y creación del job) en [docs/JENKINS.md](docs/JENKINS.md).

> Es un prototipo académico. Antes de usar datos reales se necesitan HTTPS, copias de seguridad,
> consentimiento y retención de datos, revisión de seguridad y pruebas de capacidad.

---

## 12. ✅ Evaluación técnica: dónde está cada evidencia

| # | Criterio | Qué implementamos | Evidencia |
|---|---|---|---|
| 1 | Repositorio de software | Ramas `main`, `development` y por feature; README estructurado con índice | [Sección 8](#estrategia-de-ramas) · este README |
| 2 | Pipeline CI/CD | Pipeline declarativo disparado por eventos (`pollSCM` ante cada commit en `development`) | [`Jenkinsfile`](Jenkinsfile) · [Sección 7](#7--pipeline-cicd-etapas-y-tareas) |
| 3 | Construcción automática | Compilación, gestión de dependencias y empaquetado (JAR + `dist`) | Etapa «Construir y probar» · [7.a](#a-construcción-automática--maven--npm) |
| 4 | Análisis estático | SonarQube + Quality Gate integrado con Jenkins | Etapa «SonarQube y Quality Gate» · [7.b](#b-análisis-estático--sonarqube-integrado-con-jenkins) |
| 5 | Pruebas unitarias | JUnit 5 + Mockito integradas con Jenkins (Test Result + JaCoCo) | [7.c](#c-pruebas-unitarias--junit-5--mockito) |
| 6 | Pruebas funcionales | Selenium automatizado en Jenkins | Etapa «Selenium» · [7.d](#d-pruebas-funcionales--selenium-integrado-con-jenkins) |
| 7 | Pruebas de API | Newman en Jenkins: códigos HTTP, campos y valores de negocio (tiempos: JMeter) · contrato OpenAPI documentado | Etapa «API Newman» · [docs/api/POSTMAN.md](docs/api/POSTMAN.md) |
| 8 | Pruebas de rendimiento | JMeter automatizado en Jenkins con umbrales | Etapa «JMeter» · [7.e](#e-pruebas-de-performance--jmeter-integrado-con-jenkins) |
| 9 | Pruebas de seguridad | OWASP ZAP automatizado en Jenkins | Etapa «OWASP ZAP» · [7.f](#f-pruebas-de-seguridad--owasp-zap-integrado-con-jenkins) |
| 10 | Gestión de cambios | GitHub Issues + Project, cierre automático y notificación | [Sección 8](#8--gestión-de-tareas-con-github-project) |
| 11 | Gestión de entrega | Artefactos archivados y contenedores Docker en el pipeline; despliegue de la app en contenedor pendiente | [7.h](#h-gestión-de-entrega-despliegue) |

---

## 13. 📚 Documentación complementaria

| Documento | Contenido |
|---|---|
| [docs/REQUISITOS.md](docs/REQUISITOS.md) | Actores, lenguaje ubicuo, recorrido, reglas RN01–RN30 y trazabilidad |
| [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) | Contextos, contratos, capas, persistencia JPA y consistencia |
| [docs/DESARROLLO.md](docs/DESARROLLO.md) | Entorno local, migraciones Flyway y pruebas |
| [docs/CALIDAD.md](docs/CALIDAD.md) | Convenciones, estilos de programación y Clean Code |
| [docs/PRUEBAS_UNITARIAS.md](docs/PRUEBAS_UNITARIAS.md) | xUnit y dobles de prueba con Mockito |
| [docs/JENKINS.md](docs/JENKINS.md) · [docs/PIPELINE.md](docs/PIPELINE.md) | Pipeline Jenkins y GitHub Actions |
| [docs/api/SWAGGER.md](docs/api/SWAGGER.md) · [docs/api/AUTENTICACION_JWT.md](docs/api/AUTENTICACION_JWT.md) | OpenAPI, Swagger y JWT |
| [docs/api/POSTMAN.md](docs/api/POSTMAN.md) | Colecciones Postman BDD y ejecución con Newman |
| [docs/model/](docs/model/) | Fuentes PlantUML de casos de uso, dominio y arquitectura |

<p align="center"><sub>Cruz Roja Peruana · Filial Arequipa — Proyecto académico de Ingeniería de Software II, UNSA 2026-B</sub></p>
