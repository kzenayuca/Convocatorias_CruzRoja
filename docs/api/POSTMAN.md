# Práctica 08 · Colecciones BDD con JWT

## Qué se entrega

Las exportaciones importables están en [`jwt/`](jwt/):

| Colección | Features | Escenarios |
|---|---:|---:|
| Membresía · JWT BDD | Autenticación, cuentas/perfil, ciclo anual | 15 |
| Administracion · JWT BDD | Configuración institucional | 9 |
| Operaciones · JWT BDD | Convocatorias, inscripción/asignación, asistencia/horas/reportes, justificaciones/reemplazos, materiales | 30 |
| Comunicacion · JWT BDD | Notificaciones y comunicados | 6 |
| **Total** | **10 features** | **60** |

La [matriz completa](jwt/ESCENARIOS_BDD.md) contiene Dado/Cuando/Entonces de cada escenario.
Los siete pendientes del informe original son **M08 y A03–A08**. Los cinco escenarios originales
también se mantienen, actualizados al contrato JWT.

Cada request tiene scripts completos y puede ejecutarse individualmente con **Send**.
No depende de ejecutar primero otra carpeta ni de copiar IDs del demo.
El listado que faltaba en “Consultas Convocatoria” está implementado como **O01**, dentro de
Operaciones, en lugar de mantener una colección técnica separada.

**No se sobrescribieron las colecciones anteriores del repositorio ni el workspace privado.**
Las nuevas colecciones tienen IDs diferentes y el sufijo “JWT BDD”. Las antiguas basadas en
sesión/CSRF son históricas y no deben usarse para validar la versión JWT.

## 1. Preparar el backend y los datos

Seguir [AUTENTICACION_JWT.md](AUTENTICACION_JWT.md). Requisitos: Java 17+, PostgreSQL y Node 22.12+
si se usa Newman.

**Las pruebas de escritura requieren una base exclusiva y desechable de desarrollo/pruebas.**
No apuntar a datos reales ni compartir esa base con compañeros que estén modificando teléfono
o metas: una restauración concurrente podría sobrescribir cambios de otra persona.

1. Verificar `DB_URL`, `DB_USER` y `DB_PASSWORD` en la terminal del backend.
2. Si se usa Compose, `docker compose up -d` inicia su base habitual; **no asumir que es desechable**.
   No borrar volúmenes. Preparar una base exclusiva y ajustar `DB_URL` cuando sea necesario.
3. Activar `local-demo` únicamente sobre la base de pruebas.
4. Iniciar el backend desde `backend`:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local-demo"
```

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local-demo
```

5. Comprobar `GET http://localhost:8080/api/v1/health`.

El perfil demo aporta estas cuentas con contraseña pública **exclusivamente demo** `convocatorias`:

| Variable | Cuenta | Condición necesaria |
|---|---|---|
| `chiefEmail` | `jefatura@demo.pe` | Jefatura activa |
| `volunteerEmail` | `voluntario@demo.pe` | Voluntario activo, no graduado; teléfono original no vacío |
| `graduateEmail` | `maria@demo.pe` | Voluntaria activa y graduada |
| `otherEmail` | `diego@demo.pe` | Otro voluntario activo, no graduado |

Los roles/condiciones de las cuentas no deben haberse alterado. El GIVEN los comprueba.
Los fixtures operativos se crean con fechas futuras, a más de 48 horas, sin reutilizar IDs
ni inscripciones históricas. Para los escenarios previstos basta una base demo recién preparada.

## 2. Importar las colecciones

En Postman:

1. **Import → Files** y seleccionar:
   - `jwt/Membresia.postman_collection.json`
   - `jwt/Administracion.postman_collection.json`
   - `jwt/Operaciones.postman_collection.json`
   - `jwt/Comunicaciones.postman_collection.json`
2. Importar `jwt/Convocatorias_JWT_local.postman_environment.json`.
3. Seleccionar el entorno **Convocatorias Local · JWT BDD**.
4. Verificar `baseUrl`, inicialmente `http://localhost:8080/api/v1`.
5. Solo después de confirmar que el backend apunta a una base desechable, cambiar
   **`allowWrites` de `false` a `true`**.

`allowWrites=false` permite consultas sin preparación de escritura. Los escenarios de escritura
fallan expresamente en GIVEN y omiten la petición principal: **eso es una protección, no un PASSED**.
No ejecutar la colección completa esperando todo verde mientras este valor permanezca en `false`.

La contraseña demo está marcada como secreta. Si se cambia por una real, no compartir el entorno
exportado con ese valor. Nunca poner `JWT_SECRET` en Postman.

## 3. Cómo funcionan los scripts

| Parte | Implementación |
|---|---|
| GIVEN | Login automático del rol, comprobación HTTP y del contrato JWT, creación de fixtures propios, captura de valores originales. |
| WHEN | Método y URL del request principal; Bearer `{{accessToken}}`, o `noauth` explícito para escenarios sin token. |
| THEN | `pm.test()` y `pm.expect()`: código HTTP, contenido, permisos y consultas posteriores que verifican el efecto persistido. |
| CLEANUP | Restaurar teléfono/metas si cambiaron; cancelar únicamente convocatorias identificadas como fixtures propios; verificar la recuperación. |

- Los JWT se guardan en **variables locales**, no en el entorno ni en la colección, y se retiran
  al terminar el escenario. No hay scripts CSRF ni dependencia de cookies.
- Las peticiones auxiliares también verifican su código HTTP. Si falla la preparación, se
  registra el fallo y se usa `pm.execution.skipRequest()`; no se manda una escritura incompleta.
- Las aserciones y la recuperación son asíncronas; no se utilizan esperas fijas.
- Las fechas operativas se expresan en UTC-05 (Perú). No se usa `Intl`, que no está disponible
  en el sandbox de Newman.
- Hay **60 peticiones principales**, pero el contador HTTP de Newman será mayor por los logins,
  preparaciones, verificaciones y restauraciones.

### Detalles del contrato que no se deben “corregir” inventando aserciones

- Actualizar teléfono o metas devuelve **200 sin cuerpo**, no un JSON de confirmación.
- Salir no revoca una copia del JWT: M06 verifica explícitamente esta limitación.
- Leer una notificación ajena devuelve **200 como no-op**: C06 comprueba que no cambien `is_read`
  ni `read_at` de la notificación ajena.
- Las inscripciones aceptadas se guardan con estado de API **CONFIRMADA**.
- La audiencia de comunicados acepta `TODOS`, `VOLUNTARIO` o `JEFATURA`.

## 4. Ejecutar y guardar resultados

### Postman

1. Abrir una colección → **Run collection**.
2. Seleccionar el entorno JWT, todas las carpetas y una iteración.
3. Ejecutar una colección a la vez; orden sugerido: Membresía, Administración, Operaciones,
   Comunicaciones. Los escenarios también están preparados para ejecutarse individualmente.
4. Revisar **GIVEN, THEN y CLEANUP**, no solamente el HTTP del request principal.
5. Guardar el reporte y capturas del resumen con fecha, entorno, colección y resultado.
6. No marcar como PASSED un escenario con errores de preparación o recuperación.

Para capturas del informe, usar la pestaña de resultados y ocultar JWT/contraseñas.
No reutilizar como evidencia JWT las capturas antiguas del flujo de sesiones.

### Newman (desde la raíz del repositorio)

Ejemplo de una colección:

```powershell
npx --yes newman@6 run docs/api/jwt/Administracion.postman_collection.json `
  -e docs/api/jwt/Convocatorias_JWT_local.postman_environment.json `
  --env-var "allowWrites=true" --reporters cli,junit `
  --reporter-junit-export backend/target/postman/administracion.xml
```

```bash
npx --yes newman@6 run docs/api/jwt/Administracion.postman_collection.json \
  -e docs/api/jwt/Convocatorias_JWT_local.postman_environment.json \
  --env-var allowWrites=true --reporters cli,junit \
  --reporter-junit-export backend/target/postman/administracion.xml
```

Cambiar el archivo de colección y el nombre del reporte para cada módulo. El valor de `baseUrl`
también puede sobreescribirse con `--env-var baseUrl=http://localhost:8080/api/v1`.

Los reportes quedan en `backend/target/postman/`, fuera de Git. No subir reportes JSON crudos
sin revisarlos: pueden incluir credenciales y cabeceras Authorization de las peticiones.
No usar `--insecure` para ocultar problemas HTTPS.

## 5. Restauración y recuperación

### Qué se restaura

- **Teléfono:** se recupera el valor original y se vuelve a consultar el perfil.
- **Metas:** se recuperan ambos valores originales y se verifican.
  `updated_at` y auditoría pueden avanzar al guardar/restaurar; no se falsifican sus fechas.
  Las escrituras requieren ambas metas numéricas, positivas y restaurables
  (máximo 100000 y dos decimales). Un valor nulo permanece nulo: la colección no lo
  convierte en cero ni intenta restaurarlo mediante una API que lo rechaza.
  Jenkins/Actions preparan los valores de fixture solo en su base API desechable
  después de verificar su propiedad. Para una ejecución manual, configurar metas
  válidas en una base de prueba antes de lanzar las colecciones.
- **Convocatorias de prueba:** se cancelan por API, verificando ID y título BDD antes de hacerlo.
  No se borran convocatorias, inscripciones, solicitudes, códigos ni notificaciones históricas.

### Qué permanece deliberadamente

- El ciclo anual actual de la graduada demo: el registro se comprueba como idempotente.
  No existe endpoint para desregistrarlo y no se usa SQL para eliminarlo.
- Comunicados, notificaciones, solicitudes de materiales/reemplazo y auditorías producidos
  por fixtures: permanecen como datos ficticios, asociados a sus títulos únicos `BDD-...`.

Por eso la suite se debe ejecutar sobre una base desechable; **cleanup no significa dejar
la base byte por byte como estaba**.

### Si se corta la ejecución

La variable de colección `bddRecovery` registra las restauraciones/cancelaciones pendientes.
No guarda tokens. Un fallo de recuperación es un fallo de prueba, no se silencia.

En Postman, corregir la conexión, mantener las mismas cuentas de prueba y `allowWrites=true`,
y repetir un escenario de esa colección: GIVEN intenta recuperar primero lo pendiente.
Si no puede hacerlo, no ejecuta el escenario nuevo.

En Newman, si se mata el proceso, los valores en memoria pueden perderse. Los mensajes
`BDD_RECOVERY` de consola contienen los IDs/títulos y valores demo necesarios para recuperación.
Revisar esos registros y la aplicación; no ejecutar borrados masivos ni limpiar tablas.

## 6. Regeneración y verificación de las exportaciones

La fuente mantenible está en `tools/postman/`: definición de escenarios y helpers JavaScript.
Las exportaciones son autocontenidas; Postman no necesita esos archivos fuente.

```bash
python3 tools/build_postman.py
python3 tools/build_postman.py --check
python3 -m unittest discover -s tools -p test_build_postman.py
```

No editar solamente el JSON generado: actualizar las fuentes y regenerar.
Las pruebas comprueban reproducibilidad, endpoints del OpenAPI real, escenarios originales,
permisos de escritura, checks implementados y ausencia de IDs fijos.

`tools/postman/runtime.test.cjs` verifica compatibilidad con Newman y recuperación usando
**un doble HTTP en memoria**. Esa ejecución no demuestra que el backend cumpla los escenarios.
Ver [resultados de esta etapa](RESULTADOS_ETAPA_3.md).
