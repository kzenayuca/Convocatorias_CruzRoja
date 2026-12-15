# Capturas del README

Todas las capturas son reales. Las de Jenkins, SonarQube, JaCoCo, JMeter y ZAP corresponden al
**build #11** del job `Convocatorias_Calidad` (rama `development`, commit `8820b6b`, 15/12/2026), que
terminó en verde. Para reemplazar una captura, guardar la nueva **con el mismo nombre de archivo** (PNG);
el README se actualiza solo.

Antes de capturar: ocultar tokens, contraseñas y datos personales reales. Usar el perfil `local-demo`.

| Archivo | Qué muestra | De dónde salió |
|---|---|---|
| `jenkins-stage-view.png` | Builds #11 y #10 en verde con las 8 etapas | Jenkins → job `Convocatorias_Calidad` |
| `jenkins-config-scm.png` | Pipeline script from SCM, Git, `*/development`, `Jenkinsfile` | Jenkins → job → Configure |
| `jenkins-test-result.png` | 806 pruebas JUnit, 0 fallos | Jenkins → build #11 → Test Result |
| `jenkins-artefactos.png` | JAR y reportes archivados | Jenkins → build #11 → Artefactos |
| `sonarqube-dashboard.png` | Overview del proyecto `convocatorias` (Overall Code) | http://localhost:9000/dashboard?id=convocatorias |
| `sonarqube-quality-gate.png` | Quality Gate Passed sobre el código nuevo | SonarQube → Overview → New Code |
| `jacoco.png` | Reporte HTML de cobertura del backend | Artefacto `backend/target/site/jacoco/index.html` |
| `selenium-resultados.png` | `ui.BrowserTest`: 8 escenarios aprobados en la etapa Selenium | Jenkins → Test Result |
| `newman-resultados.png` | Resumen de Newman de la última colección | Jenkins → build #11 → Console Output |
| `jmeter-reporte.png` | Dashboard HTML del recorrido autenticado (APDEX, P95, errores) | Artefacto `backend/target/performance/report/journey/index.html` |
| `zap-reporte.png` | Resumen de alertas por riesgo | Artefacto `backend/target/security/reports/zap.html` |
| `github-project.png` | Tablero «Convocatorias Cruz Roja _ v2» | GitHub → Projects |
| `github-issues.png` | Issues cerrados | GitHub → Issues → `is:closed` |
| `github-issue-detalle.png` | Issue #114 con checklist marcado, PR #132 y commits enlazados | GitHub → Issue #114 |
| `github-ramas.png` | `main`, `development` y ramas por feature | GitHub → Branches → All |
| `github-pull-requests.png` | PR fusionados | GitHub → Pull requests → `is:merged` |
| `github-actions.png` | Ejecuciones del workflow de CI en `development` | GitHub → Actions → `branch:development` |
| `app-inicio.png` | Inicio del voluntario (`voluntario@demo.pe`) | http://localhost:5173 |
| `app-convocatorias.png` | Listado de convocatorias | http://localhost:5173/callouts |
| `app-detalle.png` | Detalle con vacantes, requisitos e «Inscribirme» | http://localhost:5173/callouts/{id} |
| `app-jefatura.png` | Convocatoria vista por Jefatura con el equipo inscrito (`jefatura@demo.pe`) | http://localhost:5173/callouts/{id} |
| `app-reportes.png` | Reporte mensual de horas | http://localhost:5173/reports |
| `docker.png` | Salida de `docker compose ps`, `docker ps` y el health check del backend | Terminal |
| `app-login.png`, `app-registro.png`, `swagger-*.png`, `vitest-frontend.png` | Ver el README | — |

Los reportes HTML de JMeter y ZAP se abrieron desde la carpeta de artefactos del build, porque la
política de seguridad de Jenkins (CSP) no deja cargar sus gráficos cuando se ven desde Jenkins.

Los diagramas de `docs/img/diagramas/` se generaron a partir del código y la documentación del repositorio.
