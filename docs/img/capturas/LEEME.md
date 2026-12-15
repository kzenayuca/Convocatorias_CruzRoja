# Capturas del README

Las imágenes con el letrero **«CAPTURA PENDIENTE»** se reemplazan por la captura real **con el mismo
nombre de archivo** (PNG). Así el README se actualiza solo, sin editar el texto.

Antes de capturar: ocultar tokens, contraseñas y datos personales reales. Usar el perfil `local-demo`.

| Archivo | Qué capturar | Dónde |
|---|---|---|
| `jenkins-stage-view.png` | Build verde con las 8 etapas | Jenkins → job `Convocatorias_Calidad` |
| `jenkins-config-scm.png` | Pipeline script from SCM, `*/development`, Poll SCM | Jenkins → job → Configure |
| `jenkins-test-result.png` | Resultados JUnit (backend, frontend, Selenium, Newman) | Jenkins → build → Test Result |
| `jenkins-artefactos.png` | JAR, `frontend/dist` y reportes archivados | Jenkins → build → Build Artifacts |
| `sonarqube-dashboard.png` | Overview del proyecto `convocatorias` | http://localhost:9000/dashboard?id=convocatorias |
| `sonarqube-quality-gate.png` | Quality Gate del análisis lanzado por Jenkins | SonarQube / Console Output |
| `jacoco.png` | Reporte HTML de cobertura | Artefacto `backend/target/site/jacoco/index.html` |
| `selenium-resultados.png` | 7 pruebas de `ui.BrowserTest` aprobadas | Jenkins → Test Result |
| `newman-resultados.png` | 4 colecciones · 60 escenarios | Jenkins → Test Result / Console Output |
| `jmeter-reporte.png` | Dashboard HTML (P95, throughput, errores) | Artefacto `backend/target/performance/report/index.html` |
| `zap-reporte.png` | Reporte de alertas por riesgo | Artefacto `backend/target/security/reports/` |
| `github-project.png` | Tablero con columnas TO-DO … DONE | GitHub → Projects |
| `github-issues.png` | Issues cerrados con etiquetas y responsables | GitHub → Issues → `is:closed` |
| `github-issue-detalle.png` | Un issue con checklist, commit «Fix #n» y PR enlazados | p. ej. issue #123 |
| `github-ramas.png` | `main`, `development` y ramas por feature | GitHub → Branches o Insights → Network |
| `github-pull-requests.png` | PR fusionados | GitHub → Pull requests → Closed |
| `github-actions.png` | Ejecución del workflow de CI | GitHub → Actions |
| `app-inicio.png` | Inicio tras iniciar sesión como voluntario | http://localhost:5173 (`voluntario@demo.pe`) |
| `app-convocatorias.png` | Listado de convocatorias con filtros | http://localhost:5173/callouts |
| `app-detalle.png` | Detalle con requisitos, cupos e «Inscribirme» | http://localhost:5173/callouts/{id} |
| `app-jefatura.png` | Crear/publicar convocatoria o ver el equipo | http://localhost:5173 (`jefatura@demo.pe`) |
| `app-reportes.png` | Reporte mensual o progreso de graduación | http://localhost:5173/reports |
| `docker.png` | Contenedores en ejecución (`docker ps` o Docker Desktop) | Terminal / Docker Desktop |

Capturas ya reales (no reemplazar salvo que cambie la interfaz): `app-login.png`, `app-registro.png`,
`swagger-*.png` y `vitest-frontend.png`.

Los diagramas de `docs/img/diagramas/` se generaron a partir del código y la documentación del repositorio.
