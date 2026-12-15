# Jenkins local: una sola pipeline de validación

El **`Jenkinsfile`** integra las contribuciones de Selenium (#143), Newman (#144)
y JMeter (#142). Cada integrante usa su propio Jenkins en Windows o Linux.
**Build Now** y `pollSCM('H/5 * * * *')` siguen funcionando sin webhooks.
No se requiere servidor compartido ni agentes remotos.

No hay despliegue persistente, publicación de imágenes, promoción a `main`,
tags ni releases. Docker se utiliza únicamente para PostgreSQL desechable.
Los laboratorios históricos de JMeter/ZAP contra `springbootwebapp` se conservan,
pero **no validan Convocatorias**.

## 1. Preparación, una vez por equipo

El usuario que ejecuta Jenkins necesita:

- Git, Python **3.10+**, Node **22.12+**, npm y un JDK completo.
- Docker con contenedores Linux (Docker Desktop iniciado en Windows).
- Chrome instalado; Selenium Manager descarga/cachea el driver compatible.
- El SonarQube del laboratorio en `http://localhost:9000`, proyecto `convocatorias`.
- OWASP ZAP instalado. Definir **`ZAP_HOME`** como la carpeta con `zap.bat`/`zap.sh`.
  Usar una distribución con Automation Framework, Replacer, OpenAPI, Spider,
  Active Scan Rules y Report Generation. La pipeline no instala complementos
  ni modifica una sesión ZAP personal. ZAP puede requerir un Java más reciente
  que el mínimo Java 17 de la aplicación; usar JDK 21 compatible con ambos.
- Acceso a Maven Central, npm, distribución Apache y descargas de Selenium.

Instalar Jenkins LTS desde https://www.jenkins.io/download/.
El controlador requiere Java **21/25**, según la versión LTS; la aplicación
compila con `release 17`. No confundir ambos requisitos.
Guardar el WAR fuera del repositorio y arrancarlo en localhost:

```powershell
java -jar .\jenkins.war --httpPort=8090 --httpListenAddress=127.0.0.1
```

En Linux, usar `java -jar jenkins.war` con los mismos argumentos.
Abrir http://localhost:8090, completar el asistente y mantener autenticación,
CSRF y sandbox habilitados. No ejecutar código de PR no revisadas con secretos
ni acceso a Docker: Docker otorga privilegios elevados.

### Herramientas y credencial de Jenkins

En **Manage Jenkins → Plugins**, comprobar Pipeline/Declarative, Git,
Credentials Binding, Timestamper, JUnit, SonarQube Scanner y Pipeline: Stage View.
HTML Publisher, NodeJS y Maven Integration no son necesarios.

En **Manage Jenkins → Tools**:

1. JDK llamado exactamente **`JAVA`**: directorio raíz del JDK, no `bin`.
2. Scanner CLI llamado **`sonar-scanner`** (7.2.0.5079 o compatible).

En **Credentials → System → Global**, crear **Secret text** con ID
**`sonarqube-token`** y un token propio con permisos de análisis y lectura del
proyecto. No copiar tokens del docente ni incluirlos en comandos/capturas.
`SONAR_HOST_URL` se configura en `Jenkinsfile`; no se cambia la contraseña,
el proyecto ni el Quality Gate del servidor existente.

Node, Python, Chrome, Docker y `ZAP_HOME` deben estar disponibles **para el usuario
del servicio Jenkins**, no solo en tu terminal. En Windows suele resultar más
sencillo ejecutar el WAR con tu usuario que con LocalSystem. En Linux, una
instalación Node mediante nvm en otro usuario no aparece en el PATH del servicio.

## 2. Crear el job y ejecutar

**New Item → Pipeline**, nombre sugerido `Convocatorias_Calidad`:

| Campo | Valor |
|---|---|
| Definition | Pipeline script from SCM |
| SCM | Git |
| Repository URL | `https://github.com/kzenayuca/Convocatorias_CruzRoja.git` |
| Branch Specifier | `*/development` |
| Script Path | `Jenkinsfile` |

Para revisar esta PR antes de integrarla, seleccionar temporalmente
`*/ci/consolidar-validaciones-jenkins`; luego volver a `*/development`.
No lanzar análisis concurrentes de ramas distintas sobre el mismo proyecto
Sonar Community.

Guardar y pulsar **Build Now**. Después `pollSCM` consulta cambios aproximadamente
cada cinco minutos. Jenkins debe estar encendido; no hacen falta commits vacíos
ni un webhook público.

## 3. Etapas y resultados

| Etapa | Control |
|---|---|
| Preparar | Checkout, herramientas, pruebas Python y dependencias desde lockfiles |
| Construir y probar | TypeScript, Vitest/LCOV, build Vite, Spotless, JUnit/ArchUnit y JaCoCo |
| Selenium | Chrome headless, `BrowserTest` completo sobre JAR y Vite |
| API Newman | Cuatro colecciones BDD, requests y aserciones completos, cuatro JUnit |
| SonarQube y Quality Gate | Análisis full-stack, cobertura y evidencia del Gate |
| JMeter | Salud + recorrido JWT con contratos y presupuesto de regresión |
| OWASP ZAP | OpenAPI, comprobación autenticada, spider y escaneo activo acotado |
| Artefactos de validación | JAR y `frontend/dist`; no se despliegan |

Selenium y Newman van **antes de SonarQube**, de modo que un Gate rojo no oculte
esas pruebas. Las etapas son secuenciales: un fallo anterior detiene las siguientes;
no afirmar que una etapa omitida fue aprobada. El timeout global es 45 minutos,
un límite de seguridad, no una promesa de duración.

### Aislamiento y limpieza

- Cada build identifica sus contenedores con `BUILD_URL` y una etiqueta de dueño.
- Integración, Selenium, Newman, JMeter y ZAP tienen **bases diferentes**.
- PostgreSQL y los procesos HTTP usan puertos dinámicos de `127.0.0.1`.
- Los helpers verifican la propiedad de la base antes de usar `local-demo` y
  antes de permitir escrituras Newman; no aceptan una URL de base personal.
- Los procesos se mantienen dentro de una misma invocación Python y se cierran
  con sus handles, sin PID persistidos, `dontKillMe`, `taskkill /IM` ni matar puertos.
- `finally` limpia procesos/base; el `post` vuelve a retirar solo contenedores
  etiquetados del build. No se ejecuta `docker system prune` ni se borran volúmenes ajenos.
- Un cierre forzado del sistema puede impedir cualquier `finally`/`post`: revisar
  contenedores del build fallido; no usar limpiezas globales.

Se limpian únicamente `backend/target`, `frontend/dist` y `frontend/coverage` al
comenzar. Se conservan las cachés de Maven, npm, Selenium y JMeter del usuario.
JMeter 5.6.3 se verifica con SHA-512 al descargar; `JMETER_HOME` permite reutilizar
una instalación existente. Newman **6.2.1** está fijado en `tools/ci/package-lock.json`.

### Reportes independientes

| Suite | Evidencia |
|---|---|
| Backend | `backend/target/surefire-reports`, `site/jacoco` |
| Frontend | `frontend/coverage` (JUnit y LCOV) |
| Selenium | `backend/target/e2e-reports`, capturas `*-failure.png` |
| Newman | `backend/target/postman/*.xml` |
| Procesos temporales | `backend/target/jenkins-evidence/*-backend.log`, `*-frontend.log` |
| JMeter | `backend/target/performance/results`, `performance/report` |
| ZAP | `backend/target/security/reports` (HTML, JSON y ejecución saneada) |
| SonarQube | `backend/target/sonar-evidence`, resumen/procedencia |

Selenium usa `-Pe2e`: no sobrescribe Surefire/JaCoCo de integración.
**No se mide cobertura E2E en Jenkins**; Actions la mide por separado.
No sumar porcentajes de cobertura. `Jenkinsfile.e2e` se conserva como entrada
diagnóstica compatible para jobs anteriores, pero no se necesita otro job.

Newman usa las colecciones existentes en orden Membresía → Administración →
Operaciones → Comunicaciones con `allowWrites=true` exclusivamente sobre su base
desechable. No ejecutar estas escrituras contra tu base habitual.

Antes de Newman, el helper verifica el dueño de la base `api` y completa solo metas
nulas con fixtures positivos (200/100 horas). No altera migraciones, auditoría ni
valores ya configurados. La colección rechaza un snapshot nulo/no restaurable antes
de escribir: `null` no se convierte en cero. El runner cuenta escenarios por cursor
e ID, no las peticiones auxiliares de login/preparación/limpieza. También exige los
scripts finales, aserciones aprobadas y reportes JUnit no vacíos.

Actions ejecuta además el mismo helper `api-tests` contra el JAR de Convocatorias
y otro PostgreSQL desechable: el check Newman comprueba realmente los 60 escenarios,
no solo la sintaxis del runner. Sigue sin sustituir la ejecución completa de Jenkins.

### JMeter y ZAP: alcance real

Se conserva `health-load-test.jmx`: 100 peticiones a `/api/v1/health`.
`journey.jmx` añade 10 usuarios × 3 vueltas de login, listado paginado, detalle
y horas personales (120 muestras), con validaciones HTTP/JSON. Tokens solo en
memoria, no en JTL. `performance/jmeter/thresholds.json` exige todas las muestras,
cero errores y P95 ≤ 5000 ms por operación. Es un presupuesto inicial de regresión
local, **no un SLA ni una prueba de capacidad máxima**.

ZAP usa únicamente los dos orígenes temporales del build. Comprueba `/auth/me`
con JWT, importa OpenAPI y escanea API/frontend de forma acotada.
`security/zap/policy.json` bloquea riesgos altos; medios/bajos quedan para revisión.
El plan con JWT y la sesión son temporales y no se archivan. Los reportes se sanean.
Se escanea Vite porque las pruebas actuales dependen del módulo `/src/api.ts`;
esto **no representa un despliegue de producción** ni certifica seguridad completa.

## 4. Evidencias y diagnóstico

Entregar **Stages**, **Console Output**, **Test Result** y artefactos del build
real, identificando commit y `BUILD_URL`. Los reportes de Sonar incluyen procedencia.
Una ejecución verde de GitHub Actions **no demuestra** que Jenkins/JMeter/ZAP hayan
ejecutado estas etapas. Las pruebas Python comprueban contratos del runner,
no sustituyen PostgreSQL, Chrome ni un escaneo real.

| Fallo | Revisar |
|---|---|
| Herramienta no encontrada | PATH/Tools del usuario Jenkins; reiniciar tras cambiar entorno |
| Docker no conecta | Docker Desktop, Linux containers y permisos del usuario |
| Selenium | Chrome/descarga driver, logs E2E y capturas |
| Newman | Test Result por módulo, `api-backend.log` |
| Sonar 401/403 | Token propio y permisos; servidor UP y proyecto existente |
| Quality Gate rojo | JSON/dashboard reales; no debilitar condiciones para mostrar verde |
| JMeter | JTL, resúmenes de muestras/errores/P95 y logs |
| ZAP | `ZAP_HOME`, Java compatible, complementos y `execution.log` |

Comprobación rápida sin infraestructura: `python -m unittest discover -s tools`
(`python3` en Linux). La validación completa requiere ejecutar el job en Jenkins
configurado en Windows y Linux; no se presenta la comprobación de scripts como esa evidencia.

## Regresiones de SonarQube 25.12

Actions usa SonarQube Community 25.12.0.117093 fijado por digest y comprueba
explícitamente las cinco combinaciones de archivo/regla que bloquearon Jenkins:
S1068, S6539, S3776, S5778 y S1117. No basta con un Gate verde en un servidor
nuevo sin condiciones de código nuevo evaluadas.

Las revisiones de Security Hotspots pertenecen a cada servidor SonarQube:
fusionar código no las sincroniza. Revisar CSRF y SQL dinámico, corregir riesgos
reales y documentar los casos seguros antes de marcarlos como revisados.
No desactivar reglas, modificar umbrales ni reiniciar el historial para obtener verde.
