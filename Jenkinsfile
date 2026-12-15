// Pipeline from SCM, branch development. Only run reviewed code with credentials.
def command(String linux, String windows, boolean allowFailure = false) {
    int status = isUnix() ?
        sh(script: linux, returnStatus: true)
        : bat(script: "@echo off\r\n${windows}", returnStatus: true)
    if (status != 0 && !allowFailure) {
        error("Comando fallido (exit ${status}); revisar Console Output.")
    }
    return status
}

def maven(String arguments, boolean allowFailure = false) {
    int status
    dir('backend') {
        status = command("bash ./mvnw ${arguments}", "call mvnw.cmd ${arguments}", allowFailure)
    }
    return status
}

def npm(String arguments, boolean allowFailure = false) {
    int status
    dir('frontend') {
        status = command("npm ${arguments}", "call npm.cmd ${arguments}", allowFailure)
    }
    return status
}

def ci(String operation, boolean allowFailure = false) {
    return command("python3 tools/jenkins_ci.py ${operation}",
                   "python tools/jenkins_ci.py ${operation}", allowFailure)
}

pipeline {
    agent any
    tools {
        jdk 'JAVA'
    }
    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        timestamps()
        timeout(time: 60, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '20', artifactNumToKeepStr: '10'))
    }
    triggers {
        // Works even when local Jenkins cannot receive an Internet webhook.
        pollSCM('H/5 * * * *')
    }
    environment {
        CI_PROVIDER = 'jenkins'
        CI = 'true'
        SONAR_HOST_URL = 'http://localhost:9000'
        TEST_DB_USER = 'convocatorias'
        TEST_DB_PASSWORD = 'convocatorias'
        TZ = 'America/Lima'
    }
    stages {
        stage('Git Checkout') {
            steps {
                script {
                    env.JENKINS_BACKEND_CHECKOUT_READY = 'false'
                    def revision = checkout scm
                    env.GIT_COMMIT = revision.GIT_COMMIT
                    // Clear only generated output; never publish a previous build's reports.
                    ['backend/target', 'frontend/dist', 'frontend/coverage'].each { generated ->
                        dir(generated) {
                            deleteDir()
                        }
                    }
                    env.JENKINS_BACKEND_CHECKOUT_READY = 'true'
                    echo "Commit: ${env.GIT_COMMIT}"
                }
            }
        }
        stage('Preparar herramientas') {
            steps {
                script {
                    command('java -version && python3 --version && docker version',
                            'java -version && python --version && docker version')
                    // Node must be installed on the agent PATH (no NodeJS plugin required).
                    command('node --version && npm --version',
                            'node --version && call npm.cmd --version')
                    def nodeCheck = 'node -e "const [major, minor] = process.versions.node.split(\'.\').map(Number); if (major < 22 || (major === 22 && minor < 12)) { console.error(\'Se requiere Node.js >=22.12\'); process.exit(1); }"'
                    command(nodeCheck, nodeCheck)
                    command("python3 -m unittest discover -s tools -p 'test_*.py'",
                            'python -m unittest discover -s tools -p "test_*.py"')
                    retry(3) {
                        // Retry only Maven startup/download, not tests or compilation.
                        maven('-B -ntp --version')
                    }
                }
            }
        }
        stage('Instalar frontend') {
            steps {
                script {
                    npm('ci --include=dev --no-audit --no-fund')
                    // Temporary coverage provider, pinned to package.json's Vitest version.
                    // Do not rewrite package.json or package-lock.json.
                    npm('install --include=dev --no-save --no-audit --no-fund @vitest/coverage-v8@4.1.12')
                }
            }
        }
        stage('Validar TypeScript') {
            steps {
                script {
                    npm('run check')
                }
            }
        }
        stage('Pruebas frontend y cobertura') {
            steps {
                script {
                    npm('run test -- --coverage --coverage.provider=v8 --coverage.reporter=lcov --coverage.reporter=text-summary --coverage.reportsDirectory=coverage --coverage.include="src/**/*.{ts,tsx}" --coverage.exclude="src/**/*.test.{ts,tsx}" --coverage.exclude="src/test/**" --reporter=default --reporter=junit --outputFile=coverage/junit.xml')
                    if (!fileExists('frontend/coverage/lcov.info')) {
                        error('Falta la cobertura LCOV del frontend para SonarQube.')
                    }
                }
            }
            post {
                always {
                    junit testResults: 'frontend/coverage/junit.xml',
                          allowEmptyResults: false
                }
            }
        }
        stage('Construccion frontend') {
            steps {
                script {
                    npm('run build')
                }
            }
        }
        stage('Construccion Maven') {
            steps {
                script {
                    maven('-B -ntp -Pquality clean compile')
                }
            }
        }
        stage('PostgreSQL aislado') {
            steps {
                script {
                    env.TEST_DB_URL = isUnix() ?
                        sh(script: 'python3 tools/jenkins_ci.py db-start', returnStdout: true).trim()
                        : bat(script: '@echo off\r\npython tools/jenkins_ci.py db-start', returnStdout: true).trim()
                }
            }
        }
        stage('Pruebas y JaCoCo') {
            steps {
                script {
                    int tests = maven('-B -ntp -Pquality verify', true)
                    int report = command('python3 tools/ci_backend_report.py',
                                         'python tools/ci_backend_report.py', true)
                    if (tests != 0 || report != 0) {
                        error('Pruebas o evidencia de cobertura fallidas.')
                    }
                }
            }
            post {
                always {
                    junit testResults: 'backend/target/surefire-reports/TEST-*.xml',
                          allowEmptyResults: false
                }
            }
        }
        stage('Preparar analisis Java') {
            steps {
                script {
                    maven('-B -ntp dependency:copy-dependencies -DincludeScope=test -DoutputDirectory=target/sonar-libraries')
                }
            }
        }
        stage('SonarQube full-stack y Quality Gate') {
            steps {
                withCredentials([string(credentialsId: 'sonarqube-token', variable: 'SONAR_TOKEN')]) {
                    script {
                        command('python3 tools/jenkins_ci.py sonar-check',
                                'python tools/jenkins_ci.py sonar-check')
                        env.SCANNER_HOME = tool name: 'sonar-scanner',
                            type: 'hudson.plugins.sonar.SonarRunnerInstallation'
                        // Never interpolate SONAR_TOKEN into Groovy or command arguments.
                        int scan = command(
                            '"$SCANNER_HOME/bin/sonar-scanner" -Dsonar.scm.revision="$GIT_COMMIT" -Dsonar.java.jdkHome="$JAVA_HOME"',
                            'call "%SCANNER_HOME%\\bin\\sonar-scanner.bat" "-Dsonar.scm.revision=%GIT_COMMIT%" "-Dsonar.java.jdkHome=%JAVA_HOME%"',
                            true)
                        env.SCANNER_OUTCOME = scan == 0 ? 'success' : 'failure'
                        int evidence = command('python3 tools/ci_sonar.py collect',
                                               'python tools/ci_sonar.py collect', true)
                        if (scan != 0 || evidence != 0) {
                            error('Analisis Sonar o Quality Gate fallido; revisar artefactos.')
                        }
                    }
                }
            }
        }
        stage('Publicar JAR') {
            steps {
                archiveArtifacts artifacts: 'backend/target/convocatorias-backend-*.jar',
                                 fingerprint: true, allowEmptyArchive: false
            }
        }
        stage('Publicar frontend') {
            steps {
                archiveArtifacts artifacts: 'frontend/dist/**',
                                 fingerprint: true, allowEmptyArchive: false
            }
        }
        stage('Probar JAR en 8083') {
            steps {
                script {
                    command('python3 tools/jenkins_ci.py smoke-test',
                            'python tools/jenkins_ci.py smoke-test')
                }
            }
        }
        stage('Prueba de performance JMeter') {
            steps {
                script {
                    command('python3 tools/jenkins_ci.py performance-test',
                            'python tools/jenkins_ci.py performance-test')
                }
            }
        }
        stage('Levantar API para Postman') {
            steps {
                script {
                    // JAR en 8083 con cuentas demo sobre una base PostgreSQL nueva.
                    env.JENKINS_API_STARTED = 'true'
                    ci('app-start')
                }
            }
        }
        stage('Pruebas de API Postman Newman') {
            steps {
                script {
                    // 4 colecciones BDD (una por modulo) con reporte JUnit.
                    ci('api-tests')
                }
            }
            post {
                always {
                    junit testResults: 'backend/target/postman/*.xml', allowEmptyResults: true
                }
            }
        }
        stage('Detener API de Postman') {
            steps {
                script {
                    ci('app-stop')
                    env.JENKINS_API_STARTED = 'false'
                }
            }
        }
    }
    post {
        always {
            script {
                if (env.JENKINS_API_STARTED == 'true') {
                    if (ci('app-stop', true) != 0) {
                        unstable('No se pudo detener la API de Postman.')
                    }
                }
                // Remove only this build's labelled PostgreSQL container.
                if (env.JENKINS_BACKEND_CHECKOUT_READY == 'true') {
                    int cleanup = command('python3 tools/jenkins_ci.py db-stop',
                                          'python tools/jenkins_ci.py db-stop', true)
                    if (cleanup != 0) {
                        unstable('No se pudo retirar PostgreSQL; revisar Console Output.')
                    }
                    archiveArtifacts artifacts: 'backend/target/ci-summary.md,backend/target/surefire-reports/**,backend/target/site/jacoco/**,backend/target/sonar/report-task.txt,backend/target/sonar-evidence/**,backend/target/jenkins-evidence/**,backend/target/postman/**,backend/target/performance/results/**,backend/target/performance/report/**,frontend/coverage/**',
                                     allowEmptyArchive: true
                }
            }
        }
    }
}
