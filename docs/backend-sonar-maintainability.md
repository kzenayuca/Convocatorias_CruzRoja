# Seguimiento de mantenibilidad del backend

Base: `development`. Los números de línea del reporte original corresponden a una
versión anterior; se localizaron los hallazgos por clase y comportamiento.

## Correcciones

- **Literales duplicados:** 60 constantes en `AttendanceUseCases`,
  `CalloutWorkflow`, `ReplacementUseCases`, `ServiceMaintenance`,
  `ServicesUseCases` y `ApiErrorHandler`, sin modificar claves JSON, estados,
  mensajes ni enlaces.
- **Constructores:** `AttendanceUseCases` recibe siete parámetros mediante sus
  puertos de persistencia agrupados en `Repositories`. `UseCaseEnvironment`
  agrupa el contexto de ejecución y las notificaciones; los constructores de
  asistencia, servicios y reemplazos quedan dentro del límite de siete.
  Se actualizaron la configuración y todas las pruebas consumidoras.
- **Estado sobrante:** se eliminó el campo `ServicesUseCases.ledger`; el servicio
  sigue entregándose a `ResponsibleManagement`, que sí lo necesita.
- **Declaraciones:** acumuladores de horas y deducciones en líneas separadas.
- **Dominio:** `Enrollment` es un `record`, conservando validaciones no nulas e
  igualdad/hash por identificador, no por todos sus componentes.
- **JDBC:** normalización de fechas extraída del ternario anidado.
- **PDF:** limpieza de caracteres, ajuste de ancho y escritura por página
  separados; cada flujo de página usa `try-with-resources`. Se conserva la
  paginación de 41 líneas y se añaden pruebas de frontera y caracteres no
  representables.
- **Pruebas:** preparación de argumentos fuera de las lambdas de `assertThrows`
  señaladas; orden esperado/real corregido; nombres `record` y sombreado de
  `start` eliminados; parámetro `code` y variable `boss` sin uso eliminados;
  comparaciones directas con `assertEquals`; Selenium usa `getDomProperty`.

## Hallazgos que requieren preservar el contrato

- Los campos de `AttendanceEntity`, `CalloutEntity`, `EnrollmentEntity` y
  `MaterialActorEntity` **no son estado muerto**: Hibernate los lee por acceso
  a campos. Se añadieron anotaciones `@Column(name = ...)` explícitas en los
  campos señalados y pruebas de sus nombres. No se eliminaron columnas ni se
  sustituyeron por variables locales.
- `my_enrollment: null` indica ausencia de inscripción; `{}` sería verdadero
  en las condiciones de React y bloquearía inscripciones. El cálculo interno
  devuelve `Optional`, conservando `null` en la frontera JSON.
- La ausencia de archivo no equivale a subir un archivo vacío: el primero es
  opcional y el segundo se valida como evidencia inválida. El lector multipart
  devuelve `Optional<byte[]>`, conservando esa distinción. Hay pruebas para
  ausencia, archivo vacío, contenido y exceso de tamaño.

## Hallazgos ya ausentes en la base

- No existe el comentario TODO señalado en `ReplacementUseCases`.
- Los cinco métodos de `WorkflowTest` señalados por exceso de aserciones ya
  tienen menos de 25 llamadas directas a aserciones en `development`. No se
  eliminaron comprobaciones ni se dividieron escenarios innecesariamente.

## Validación y límites

Ejecutar desde `backend` con JDK 17:

```sh
mvn -B -ntp test
```

Resultado local: **153 pruebas ejecutadas correctamente, 85 omitidas por sus
condiciones de entorno y cero fallos/errores** (238 detectadas). Spotless también
verificó correctamente los archivos Java modificados.

Las pruebas de integración y navegador se habilitan mediante sus variables de
entorno; requieren una base PostgreSQL **exclusiva de pruebas** y, para Selenium,
el entorno de navegador correspondiente. No se debe apuntar a la base habitual
para validar este cambio.

Los hallazgos se consideran corregidos en el código, no cerrados en SonarQube:
es necesario ejecutar nuevamente el analizador con el servicio disponible para
confirmar reglas y estado del quality gate.
