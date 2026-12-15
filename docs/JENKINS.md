# Jenkins: construcción, pruebas y SonarQube de backend y frontend

El pipeline del laboratorio está versionado en **`Jenkinsfile`**. GitHub Actions
se conserva como respaldo; una ejecución verde de Actions **no demuestra** una
ejecución de Jenkins. Para entregar la práctica hacen falta Console Output y
Stages de un build real de Jenkins.

## Arquitectura y alcance

```text
GitHub (development) -> Jenkins -> compilación Maven
                              -> TypeScript + Vitest + LCOV + build Vite
                              -> PostgreSQL desechable
                              -> JUnit + ArchUnit + JaCoCo
                              -> Scanner CLI -> SonarQube persistente
                              -> publicar JAR y frontend/dist
                              -> arrancar JAR, comprobar salud y ejecutar JMeter
```

- Agente Windows o Linux: el pipeline selecciona `bat` o `sh` con `isUnix()`.
- Java, Python, Node.js **>=22.12**, npm y Docker deben estar disponibles para
  **el usuario del agente**. No se requiere el plugin NodeJS.
- PostgreSQL usa un puerto libre de localhost y un contenedor por build, sin
  montar volúmenes del proyecto. Nunca se usa la base personal.
- SonarQube es el servidor del laboratorio: no se cambia su contraseña, no se
  elimina su información ni se crea un servidor temporal.
- Backend y frontend: importa JaCoCo y LCOV en un mismo análisis SonarQube.
- Selenium **no** es una etapa de este pipeline: corre en el job aparte
  `Convocatorias_Funcionales` (`Jenkinsfile.e2e`, [sección 8](#8-job-funcional-selenium-convocatorias_funcionales)),
  sin SonarQube, para que un Quality Gate rojo no impida las pruebas funcionales.
  Actions conserva además su job `funcionales`.
- No hay despliegue permanente a producción. El JAR se publica como artefacto y
  se prueba en 8083 durante el build; después se detiene deliberadamente.

**Disponibilidad:** Jenkins no elimina la necesidad de una máquina encendida.
Si Jenkins está en tu PC, depende de tu PC. Para independencia del equipo,
instalar controlador/agentes y SonarQube en un servidor compartido disponible.

## 1. Preparar el entorno

Necesitas Git, Python 3.10+, Docker con contenedores Linux y acceso a Internet.
Para el job funcional, además Google Chrome: Selenium Manager descarga el
ChromeDriver compatible en la caché del usuario del agente (Linux con paquete apt:
`/var/lib/jenkins/.cache/selenium`). Chrome corre headless: no hace falta Xvfb.
En Windows, iniciar Docker Desktop **antes** de arrancar Jenkins y comprobar:

```powershell
java -version
git --version
python --version
docker version
node --version
npm --version
```

En Linux, utilizar `python3` en lugar de `python`. El usuario del agente debe poder
ejecutar Docker. Node instalado con nvm en tu carpeta personal **no** es visible
para el servicio `jenkins`: instalar Node.js 22 para todo el sistema (NodeSource o
paquete oficial) y comprobar con `sudo -u jenkins node --version`.
El acceso a Docker tiene privilegios elevados: usar una máquina/cuenta
dedicada sin secretos personales, no ejecutar código de PR no confiables.
En Windows es más sencillo el WAR con tu usuario que un servicio LocalSystem:
ese servicio puede no tener acceso a Docker Desktop ni al PATH de tu sesión.

**Java de Jenkins:** las versiones actuales de Jenkins requieren Java **21 o 25**;
el “Java 17+” del material no basta para el Jenkins LTS actual. Tu aplicación sigue
compilando con `release 17`. El Java del controlador y el de la construcción son
conceptos distintos. Puedes usar JDK 21 en ambos para este laboratorio.

Descargar el WAR LTS desde:
https://www.jenkins.io/download/ o
https://get.jenkins.io/war-stable/latest/jenkins.war

## 2. Arrancar Jenkins sin ocupar el puerto del backend

Guardar el WAR **fuera del repositorio**. Desde su carpeta, en PowerShell:

```powershell
$env:JENKINS_HOME = "$HOME\jenkins-cruzroja"
java -jar .\jenkins.war --httpPort=8090 --httpListenAddress=127.0.0.1
```

En Linux:

```bash
export JENKINS_HOME="$HOME/jenkins-cruzroja"
java -jar jenkins.war --httpPort=8090 --httpListenAddress=127.0.0.1
```

Abrir **http://localhost:8090**. Usar la contraseña inicial indicada en la consola,
instalar los plugins sugeridos y crear un administrador con contraseña propia.
No desactivar autenticación, CSRF ni el sandbox para hacer funcionar el ejemplo.
8090 es Jenkins; 9000 SonarQube; 8083 la prueba del JAR.
Para un servidor compartido, configurar acceso seguro/HTTPS y firewall antes de
exponerlo: estos comandos lo publican intencionadamente solo en localhost.

## 3. Plugins y herramientas

Manage Jenkins -> Plugins. Comprobar:

| Plugin | Uso |
|---|---|
| Pipeline (incluido Declarative) | Interpretar Jenkinsfile y ejecutar etapas |
| Git | Checkout y consulta de cambios |
| Credentials Binding | Inyectar token sin escribirlo en el código |
| Timestamper | Añadir hora a Console Output con `timestamps()` |
| JUnit | Publicar resultados y tendencias de pruebas |
| SonarQube Scanner | Registrar la instalación de Scanner CLI |
| Pipeline: Stage View | Mostrar el overview de etapas solicitado |

No son obligatorios Maven Integration, JaCoCo antiguo ni HTML Publisher para este
pipeline: Maven Wrapper ejecuta Maven y los reportes HTML/XML se archivan.

Manage Jenkins -> Tools:

1. **JDK:** crear una instalación llamada exactamente **`JAVA`**. Indicar el
   directorio raíz de un JDK completo (no `bin`), preferiblemente tu JDK 21.
2. **SonarQube Scanner:** crear una instalación llamada **`sonar-scanner`**.
   Seleccionar Scanner CLI **7.2.0.5079** mediante instalador, o indicar su carpeta
   descomprimida si no aparece en la lista. No indicar la carpeta del servidor.
3. Git debe estar instalado/detectado. Maven se obtiene mediante `mvnw` del repo.

Si utilizas agentes remotos, herramientas, Python y Docker deben estar disponibles
en el agente elegido, no solamente en el controlador. Configurar las ubicaciones
de herramientas por nodo cuando Windows y Linux tengan rutas distintas.
Las tres pruebas de herramientas del bootstrap Bash se ejecutan solo en POSIX:
en Windows se omiten explícitamente, pues Jenkins usa `retry` nativo con `mvnw.cmd`.
No son pruebas omitidas del código Java de negocio.

## 4. SonarQube y credencial

Iniciar el SonarQube del laboratorio y esperar:

```powershell
Invoke-RestMethod http://localhost:9000/api/system/status
```

En Linux: `curl --fail http://localhost:9000/api/system/status`.
Debe indicar `UP`. Comprobar/crear el proyecto con clave **`convocatorias`**.
Generar un token con permisos de analizar y consultar ese proyecto.

Jenkins -> Manage Jenkins -> Credentials -> System -> Global credentials:

- Kind: **Secret text**.
- Secret: tu token local (no el token copiado del ejemplo del docente).
- ID: **`sonarqube-token`**.

El pipeline inyecta `SONAR_TOKEN` solo durante el análisis. No lo pega en comandos,
Groovy, propiedades ni artefactos. Nunca compartir capturas con tokens.
Si el token del ejemplo fuera una credencial real, su propietario debe revocarlo.

El servidor se configura en `Jenkinsfile`:

```groovy
SONAR_HOST_URL = 'http://localhost:9000'
```

`localhost` significa **el equipo del agente**. Si Sonar está en otra máquina,
reemplazar esa dirección por la URL segura y accesible desde el agente.
Se usa CLI con espera del Gate, no `waitForQualityGate`; por tanto no hace falta
configurar un webhook Sonar -> Jenkins para este pipeline.
Los reportes usan `sonar-project.properties`, el mismo alcance full-stack de Actions.
Antes del scanner se exige que existan ambos reportes de cobertura y no estén vacíos.

## 5. Crear el job desde Git

Dashboard -> New Item -> nombre **`Convocatorias_Backend`** -> **Pipeline**.

En Pipeline:

- Definition: **Pipeline script from SCM**.
- SCM: Git.
- Repository URL: `https://github.com/kzenayuca/Convocatorias_CruzRoja.git`.
- Credentials Git: ninguna para leer el repositorio público.
- Branch Specifier: **`*/development`**, después de integrar la PR.
- Script Path: **`Jenkinsfile`**.

Para validar la PR antes de integrarla, un administrador puede seleccionar
temporalmente **`*/ci/jenkins-backend`**, tras revisar el código. Después volver
a `*/development`. No ejecutar Jenkinsfile de forks desconocidos con credenciales.
Sonar Community usa una rama de proyecto: no configurar análisis concurrentes de
ramas distintas sobre el mismo proyecto persistente.

Guardar y hacer **Build Now** para la primera ejecución. El pipeline declara
`pollSCM('H/5 * * * *')`: después revisa cambios aproximadamente cada cinco minutos
y construye cuando encuentra cambios, siempre que Jenkins esté funcionando.
Esto sirve en localhost sin exponer un webhook de GitHub. No crear commits vacíos
solo para simular automatización.

## 6. Etapas que debes ver

| Etapa | Resultado esperado |
|---|---|
| Git Checkout | Commit identificado en la consola |
| Preparar herramientas | Java/Python/Node/npm/Docker disponibles y pruebas de herramientas |
| Instalar frontend | Lockfile instalado y proveedor de cobertura temporal de igual versión que Vitest |
| Validar TypeScript | `tsc --noEmit` sin errores |
| Pruebas frontend y cobertura | Vitest, JUnit XML y LCOV para Sonar |
| Construccion frontend | Build Vite de producción |
| Construccion Maven | Spotless y compilación exitosas |
| PostgreSQL aislado | Contenedor propio listo, puerto dinámico |
| Pruebas y JaCoCo | JUnit real, sin contar omitidas como aprobadas |
| Preparar analisis Java | Librerías copiadas para Scanner CLI |
| SonarQube full-stack y Quality Gate | Backend/frontend procesados, JaCoCo/LCOV importados y Gate exportado |
| Publicar JAR | JAR descargable con fingerprint |
| Publicar frontend | `frontend/dist` descargable con fingerprint |
| Probar JAR en 8083 | HTTP 200 y `status UP`, cierre del proceso propio |
| Prueba de performance JMeter | 10 usuarios concurrentes x 10 solicitudes al endpoint de salud; CSV JTL e informe HTML archivados |

Si el puerto 8083 está ocupado, el build falla: no mata la aplicación ajena.

## Prueba de performance con JMeter

La etapa `Prueba de performance JMeter` arranca el JAR del build en `127.0.0.1:8084`
contra el mismo PostgreSQL temporal etiquetado para esa ejecución. Comprueba el
endpoint público `/api/v1/health` con 10 usuarios concurrentes y 10 iteraciones
por usuario. El plan está en `performance/jmeter/health-load-test.jmx`; exige HTTP
200 y `status=UP`. JMeter 5.6.3 se descarga en el primer build y se valida con
SHA-512 antes de extraerlo. No se guardan herramientas en el repositorio.

Jenkins archiva `backend/target/performance/results/health-load-test.jtl` y el
reporte HTML `backend/target/performance/report/index.html`. El resultado sirve
como línea base del endpoint de salud; no representa la carga de flujos de negocio
autenticados ni fija un SLA de latencia. Si el puerto 8084 está ocupado, el build
falla sin detener procesos ajenos. El agente necesita acceso a Internet para la
primera descarga de JMeter y acceso a Docker como ya requiere el PostgreSQL aislado.
PostgreSQL se retira al finalizar, verificando una etiqueta que identifica al build.
No se utilizan `docker system prune`, limpieza de volúmenes personales ni resets Git.
La política del job retiene hasta 20 builds y artefactos de hasta 10 builds.

El formato Java usa LF explícito en `.gitattributes` y Spotless para evitar
diferencias Windows/Linux. Usar un checkout nuevo de Jenkins para la primera
ejecución; no reformatear masivamente el trabajo del equipo en una carpeta antigua.
Al comenzar se limpian solo `backend/target`, `frontend/dist` y `frontend/coverage`,
que son salidas generadas. Si falla el
checkout no se archivan reportes anteriores. La prueba del JAR también verifica
que su URL PostgreSQL corresponda al contenedor etiquetado de ese mismo build.

## 7. Evidencias para el docente

1. **Stages:** captura del job y sus etapas reales.
2. **Console Output:** abrir el build -> Console Output -> vista de texto completo
   (`<BUILD_URL>consoleText`) y guardar el log.
3. **Test Result:** cantidades, suites, fallos y omitidas publicadas por JUnit.
4. **Artifacts:** JAR, JaCoCo HTML/XML, resumen, issues CSV/JSON, Gate y procedencia.
5. **SonarQube:** abrir el dashboard local, fecha, hallazgos y cobertura.

`provenance.json` identifica `provider: jenkins`, el commit y el enlace al build;
no se presenta un resultado de GitHub como si lo hubiera producido Jenkins.
El JAR solo corre durante su prueba: no quedará escuchando en 8083 al terminar.
Si se exige una aplicación publicada permanentemente, eso es otra etapa de
despliegue con servicio/base propios; no dejar un `java -jar` bloqueando el build.

Un Gate rechazado hace fallar Jenkins, pero se conservan las evidencias. No reducir
umbrales para aparentar un verde. En un primer análisis, `OK` con condiciones vacías
no demuestra evaluación efectiva de código nuevo ni ausencia de defectos.
No sumar coberturas backend/E2E ni afirmar TDD solo porque existan pruebas.

## 8. Job funcional Selenium (`Convocatorias_Funcionales`)

Selenium tiene su propio job para no depender de SonarQube ni modificar el
pipeline del equipo. No necesita la credencial `sonarqube-token` ni el scanner;
sí la herramienta JDK **`JAVA`**.

Dashboard -> New Item -> nombre **`Convocatorias_Funcionales`** -> **Pipeline**:

- Definition: **Pipeline script from SCM**, SCM Git, la misma URL del repositorio.
- Branch Specifier: **`*/development`** (o la rama revisada que se esté validando).
- Script Path: **`Jenkinsfile.e2e`**.
- Ejecutar con **Build Now**. No declara `pollSCM`: se lanza cuando se necesita evidencia.

| Etapa | Resultado esperado |
|---|---|
| Git Checkout | Commit identificado; solo se limpia `backend/target` |
| Verificar herramientas | Java, Python, Docker, Node >=22.12, npm y Chrome disponibles; pruebas de `tools/` |
| Instalar frontend | `npm ci` del lockfile |
| Empaquetar JAR | `-DskipTests package`: las pruebas unitarias son del pipeline principal |
| Pruebas funcionales Selenium | `BrowserTest` ejecutado completo, sin omitidas |

La última etapa ejecuta `tools/jenkins_ci.py e2e`:

1. Crea un PostgreSQL propio del build (`convocatorias-ci-<hash>-e2e`, etiquetado,
   sin volúmenes) con los datos `local-demo`.
2. Arranca el JAR y Vite en **puertos libres de `127.0.0.1`**; nunca usa 8080 ni
   5173, así que no choca con tu entorno de desarrollo.
3. Ejecuta `BrowserTest` con Chrome headless. La etapa falla si el reporte JUnit
   está vacío o tiene omitidas, aunque Maven diga `BUILD SUCCESS`.
4. Detiene API, Vite y la base al terminar, falle o no. El `post` ejecuta además
   `db-stop`, que retira la base `-e2e` si el build se abortó.

No mide cobertura E2E (`-Djacoco.skip=true`): esa medición queda en Actions.

**Evidencias para el docente:**

1. **Stages** del job `Convocatorias_Funcionales` con las cinco etapas en verde.
2. **Console Output** completo (`<BUILD_URL>consoleText`): commit, versiones de
   herramientas y la línea `Selenium: N pruebas ejecutadas sin omitir.`
3. **Test Result:** suite `BrowserTest` con sus pruebas, cero fallos y cero omitidas.
4. **Artifacts:** `jenkins-evidence/e2e-backend.log`, `jenkins-evidence/e2e-frontend.log`,
   `surefire-reports/` y, si hubo fallos, las capturas `*-failure.png`.

No presentar el job `funcionales` de Actions como si fuera esta ejecución de Jenkins.

## 9. Fallos frecuentes

| Síntoma | Revisar |
|---|---|
| `JAVA` o `sonar-scanner` no encontrado | Nombres exactos en Tools y ubicación en el agente |
| Jenkins no inicia con Java 17 | Usar JDK 21/25 compatible con el LTS instalado |
| Docker no conecta en Windows | Docker Desktop iniciado, Linux containers y mismo usuario |
| Python no encontrado | PATH del usuario/agente; reiniciar Jenkins tras cambiarlo |
| Sonar no responde | Servidor UP y URL accesible desde el agente |
| HTTP 401/403 | Credencial vigente, proyecto existente, análisis y lectura permitidos |
| Falla Spotless en Windows | Checkout nuevo con LF, no omitir el control para ocultarlo |
| Gate rojo | Condiciones reales del JSON y hallazgos del dashboard |
| Esperando agente | Nodo conectado y ejecutores disponibles |
| `node: not found` solo en Jenkins | Node instalado con nvm en tu home; instalarlo para todo el sistema |
| Selenium no encuentra Chrome/driver | Chrome instalado e Internet para Selenium Manager en el agente |
| Selenium falla solo en Jenkins | `e2e-backend.log`, `e2e-frontend.log` y capturas `*-failure.png` |

**Validación:** las pruebas Python y la compilación/sintaxis pueden comprobarse
sin Jenkins. El pipeline completo y su Overview solo quedan validados después
de ejecutar este job en una instalación Jenkins configurada.
