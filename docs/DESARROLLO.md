# Desarrollo y operación local

## Entorno y puertos

- Java 17+, Maven Wrapper, Node 22.12+.
- PostgreSQL; Compose ofrece la versión 16.4 en 127.0.0.1:5433.
- API 8080; frontend 5173; Adminer 8081.
- `DB_URL`, `DB_USER`, `DB_PASSWORD` configuran el backend. Compose no exporta automáticamente su `.env` a Spring.
- El frontend puede cambiar el destino API mediante `API_PROXY_TARGET`, sin cambiar las rutas `/api`.

Adminer no arranca por defecto. Habilitarlo con `docker compose --profile tools up -d`
y abrir `http://127.0.0.1:8081`; el puerto está enlazado únicamente a `127.0.0.1`.
Para detener solo Adminer: `docker compose --profile tools stop adminer`.
Si existía un contenedor con el puerto publicado en todas las interfaces, recrearlo con
`docker compose --profile tools up -d adminer` para aplicar la restricción.
No se modifican el puerto de PostgreSQL ni los volúmenes.

No guardar credenciales reales en Git. Las cuentas demo son únicamente para desarrollo.

## Base existente: antes del primer arranque

1. Detener el backend anterior.
2. Hacer copia mediante `pg_dump` o Adminer y comprobar restauración en otra base.
3. Verificar URL, usuario y nombre de base.
4. Adoptar explícitamente Flyway una sola vez:

```powershell
$env:DB_BASELINE = "true"
cd backend
.\mvnw.cmd spring-boot:run
```

En Bash: `DB_BASELINE=true ./mvnw spring-boot:run`.
Después de la adopción correcta, retirar esa variable del entorno.

Flyway aplica baseline 0 y `V1__legacy_schema.sql` sobre el esquema anterior. Una base vacía no
necesita baseline. Hibernate usa `ddl-auto=validate`, no modifica el esquema.
No editar una migración aplicada: añadir V2, V3, etc. No usar `create`, `create-drop` ni borrar volúmenes.
El perfil explícito `local-demo` carga `db/demo/data.sql` en una base de desarrollo desechable.
El arranque estándar aplica las migraciones de Flyway. Las cuentas demo ya existentes permanecen en la base.

## Compilar y comprobar

Desde `backend`:

```powershell
.\mvnw.cmd -B -ntp -Pquality clean verify
```

Sin base exclusiva configurada, se omiten pruebas HTTP/ORM. Para habilitarlas:

```powershell
$env:TEST_DB_URL = "jdbc:postgresql://127.0.0.1:5433/convocatorias_test"
$env:TEST_DB_USER = "convocatorias"
$env:TEST_DB_PASSWORD = "convocatorias"
.\mvnw.cmd -B -ntp -Pquality verify
```

La base debe existir y ser **exclusiva de pruebas**. Los fixtures crean y modifican datos.

### PostgreSQL desechable e independiente

Para no tocar la base habitual ni su volumen, puede iniciarse un contenedor separado
con almacenamiento temporal y puerto propio:

```powershell
docker run --detach --rm --name convocatorias-test-isolated `
  --publish 127.0.0.1:55433:5432 `
  --tmpfs /var/lib/postgresql/data `
  --env POSTGRES_DB=convocatorias_test `
  --env POSTGRES_USER=convocatorias `
  --env POSTGRES_PASSWORD=convocatorias `
  postgres:16.4-alpine

# Comprobar que responde antes de ejecutar Maven:
docker exec convocatorias-test-isolated pg_isready -U convocatorias -d convocatorias_test

$env:TEST_DB_URL = "jdbc:postgresql://127.0.0.1:55433/convocatorias_test"
$env:TEST_DB_USER = "convocatorias"
$env:TEST_DB_PASSWORD = "convocatorias"
# Desde backend:
.\mvnw.cmd -B -ntp -Pquality clean verify
```

Las credenciales anteriores son solo para este contenedor local desechable. El puerto 55433
evita interferir con PostgreSQL habitual en 5433. Si `pg_isready` todavía no responde,
esperar al arranque y repetir esa comprobación antes de lanzar Maven.
En WSL con Docker Desktop, usar `docker.exe` si la integración Linux no está habilitada;
la dirección accesible desde WSL puede diferir de `127.0.0.1` según su configuración de red.

Al terminar:

```powershell
docker stop convocatorias-test-isolated
Remove-Item Env:TEST_DB_URL, Env:TEST_DB_USER, Env:TEST_DB_PASSWORD
```

`--rm` y `--tmpfs` eliminan únicamente el contenedor de pruebas y sus datos al detenerlo.
No ejecutar `docker compose down -v` ni borrar el volumen de la base habitual.
Estas variables duran en la terminal actual; no se guardan en `.env` ni en Git.

Desde `frontend`:

```bash
npm ci
npm test
npm run check
npm run build
```

Desde la raíz, comprobar el generador y las referencias del modelo:

```bash
python3 -m unittest discover -s tools -p 'test_*.py'
python3 tools/build_model.py
python3 tools/build_model.py --check backend/target/model/Convocatorias.mdj
```

## Pruebas

Ejemplos JUnit (familia xUnit), dobles Mockito y ejecución selectiva:
[pruebas unitarias y dobles](PRUEBAS_UNITARIAS.md).

- Frontend: Vitest + jsdom + React Testing Library, sin API ni base de datos reales.
  `npm test` ejecuta una vez; `npm run test:watch` observa cambios localmente.
  Las pruebas de caracterización protegen `useData`, formularios y acciones antes de refactorizar.
  Las llamadas `fetch` se simulan y restauran por prueba.
  Actions ejecuta la suite en el job frontend con Node 22.
- Dominio/aplicación: reglas y coordinación sin servidor.
- ArchUnit: dependencias y aislamiento del núcleo.
- ORM/HTTP: PostgreSQL aislado, mapeos, restricciones, permisos y transacciones.
- Comunicaciones: privacidad, primera lectura, rollback y entrega única concurrente.
- Ciclo anual/graduación: unicidad concurrente, metadatos, compromisos futuros, historial y rollback conjunto.
- Selenium: aplicación completa aislada y Chrome/ChromeDriver compatibles.

Con API y frontend de pruebas ya iniciados:

```powershell
.\mvnw.cmd -B -ntp "-Dtest=BrowserTest" "-De2e.url=http://localhost:5173" test
```

Se puede utilizar Selenium remoto con `-Dselenium.url=http://localhost:4444`.
En Jenkins, el job `Convocatorias_Funcionales` hace todo esto con base y puertos propios
([JENKINS.md](JENKINS.md#8-job-funcional-selenium-convocatorias_funcionales)).
No confundir `BUILD SUCCESS` con ejecución de pruebas omitidas; revisar cantidades y reportes.

## Reportes y calidad

- JUnit: `backend/target/surefire-reports/`.
- Cobertura dominio/integración: `backend/target/site/jacoco/index.html`.
- Cobertura E2E del backend: `backend/target/site/jacoco-e2e/index.html`, cuando se instrumenta su JVM.
- Formato: `./mvnw -Pquality spotless:apply`; comprobación temprana con `-Pquality validate`.
- SonarLint/SonarQube for IDE: analizar archivos modificados en VS Code, registrar hallazgos y resolver riesgos.

Selenium ejecutado en otra JVM no mide por sí solo el backend. Actions inicia el backend con agente
JaCoCo, lo cierra normalmente y produce su reporte separado. No sumar porcentajes de reportes distintos.
Spotless no sustituye SonarLint; un análisis sin hallazgos no garantiza ausencia de vulnerabilidades.

## Integración continua

El laboratorio Jenkins tiene su pipeline en `Jenkinsfile` y su configuración en
[JENKINS.md](JENKINS.md). Selenium corre en Jenkins en un job aparte,
`Convocatorias_Funcionales` (`Jenkinsfile.e2e`), no como etapa del pipeline principal:
así no depende de SonarQube. GitHub Actions se mantiene como respaldo independiente.

`.github/workflows/ci.yml` construye backend/frontend, ejecuta integración PostgreSQL efímera,
comprueba formato y ejecuta Selenium con cobertura backend. Se conservan reportes y diagnóstico.
Los resultados remotos solo se conocen después de ejecutar Actions; tener YAML no prueba que pasó.

Para entender SonarQube temporal en GitHub, el análisis local Windows/Linux, el
Quality Gate y las evidencias: [guía del pipeline backend](PIPELINE.md).

## Mantenimiento y seguridad

Conservar auditoría de responsables, códigos, decisiones y cierres. No confundir historial del negocio
con notas del desarrollo: el primero es información funcional y no debe borrarse por limpieza.
Antes de uso real: HTTPS, credenciales, copias/restauración, retención y consentimiento, seguridad y capacidad.
No hay recuperación de contraseña, QR, firma digital, certificación automática de cursos ni reserva de stock.

## Publicar una rama revisada

La única rama de integración es `development`; `main` conserva la versión estable.
El flujo es `feature/*` o `refactor/*` → PR a `development` → PR de promoción a `main`.
No se mantiene una segunda rama de integración.

Revisar diferencias y pruebas antes de guardar o publicar:

```bash
git status
git diff --check
git diff --stat
git branch --show-current
```

Hacer commit y push de la rama de evolución cuando su contenido esté revisado. No usar force-push
ni modificar ramas del equipo para publicar una adaptación. `.env`, `target`, dependencias y copias
de datos están fuera de los entregables. La organización del equipo y los PR se gestionan aparte.
