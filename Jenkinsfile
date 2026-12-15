// One local Windows/Linux pipeline. Validation only: no deployment or release.
def command(String linux, String windows, boolean allowFailure = false) {
    int status = isUnix() ? sh(script: linux, returnStatus: true) :
        bat(script: "@echo off\r\n${windows}", returnStatus: true)
    if (status != 0 && !allowFailure) {
        error("Comando fallido (${status}); revisar Console Output y artefactos.")
    }
    return status
}

def ci(String operation, boolean allowFailure = false) {
    return command("python3 tools/jenkins_ci.py ${operation}",
                   "python tools/jenkins_ci.py ${operation}", allowFailure)
}

def maven(String arguments, boolean allowFailure = false) {
    dir('backend') {
        return command("bash ./mvnw ${arguments}", "call mvnw.cmd ${arguments}", allowFailure)
    }
}

def npm(String arguments) {
    dir('frontend') {
        command("npm ${arguments}", "call npm.cmd ${arguments}")
    }
}

pipeline {
    agent any
    tools { jdk 'JAVA' }
    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        timestamps()
        timeout(time: 45, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '20', artifactNumToKeepStr: '10'))
    }
    triggers { pollSCM('H/5 * * * *') }
    environment {
        CI_PROVIDER = 'jenkins'
        CI = 'true'
        SONAR_HOST_URL = 'http://localhost:9000'
        TEST_DB_USER = 'convocatorias'
        TEST_DB_PASSWORD = 'convocatorias'
        TZ = 'America/Lima'
    }
    stages {
        stage('Preparar') {
            steps {
                script {
                    env.CHECKOUT_READY = 'false'
                    def revision = checkout scm
                    env.GIT_COMMIT = revision.GIT_COMMIT
                    ['backend/target', 'frontend/dist', 'frontend/coverage'].each { generated ->
                        dir(generated) { deleteDir() }
                    }
                    env.CHECKOUT_READY = 'true'
                    echo "Commit evaluado: ${env.GIT_COMMIT}"
                    command('java -version && python3 --version && docker version',
                            'java -version && python --version && docker version')
                    command('node --version && npm --version',
                            'node --version && call npm.cmd --version')
                    command('node tools/ci/preflight.cjs', 'node tools/ci/preflight.cjs')
                    command("python3 -m unittest discover -s tools -p 'test_*.py'",
                            'python -m unittest discover -s tools -p "test_*.py"')
                    retry(3) { maven('-B -ntp --version') }
                    npm('ci --include=dev --no-audit --no-fund')
                    npm('install --include=dev --no-save --no-audit --no-fund @vitest/coverage-v8@4.1.12')
                    command('npm ci --prefix tools/ci --no-audit --no-fund',
                            'call npm.cmd ci --prefix tools/ci --no-audit --no-fund')
                    command('node --test tools/ci/run-newman.test.cjs tools/ci/postman-targets.test.cjs',
                            'node --test tools/ci/run-newman.test.cjs tools/ci/postman-targets.test.cjs')
                    env.TEST_DB_URL = isUnix() ?
                        sh(script: 'python3 tools/jenkins_ci.py db-start', returnStdout: true).trim() :
                        bat(script: '@echo off\r\npython tools/jenkins_ci.py db-start', returnStdout: true).trim()
                }
            }
        }
        stage('Construir y probar') {
            steps {
                script {
                    npm('run check')
                    npm('run test -- --coverage --coverage.provider=v8 --coverage.reporter=lcov --coverage.reporter=text-summary --coverage.reportsDirectory=coverage --coverage.include="src/**/*.{ts,tsx}" --coverage.exclude="src/**/*.test.{ts,tsx}" --coverage.exclude="src/test/**" --reporter=default --reporter=junit --outputFile=coverage/junit.xml')
                    if (!fileExists('frontend/coverage/lcov.info')) { error('Falta LCOV del frontend.') }
                    npm('run build')
                    int tests = maven('-B -ntp -Pquality verify', true)
                    int report = command('python3 tools/ci_backend_report.py',
                                         'python tools/ci_backend_report.py', true)
                    if (tests != 0 || report != 0) { error('Pruebas backend o cobertura fallidas.') }
                }
            }
            post {
                always {
                    junit testResults: 'frontend/coverage/junit.xml', allowEmptyResults: false
                    junit testResults: 'backend/target/surefire-reports/TEST-*.xml', allowEmptyResults: false
                }
            }
        }
        stage('Selenium') {
            options { timeout(time: 8, unit: 'MINUTES') }
            steps { script { ci('e2e') } }
            post {
                always {
                    junit testResults: 'backend/target/e2e-reports/TEST-*.xml', allowEmptyResults: false
                }
            }
        }
        stage('API Newman') {
            options { timeout(time: 10, unit: 'MINUTES') }
            steps { script { ci('api-tests') } }
            post {
                always {
                    junit testResults: 'backend/target/postman/*.xml', allowEmptyResults: false
                }
            }
        }
        stage('SonarQube y Quality Gate') {
            steps {
                withCredentials([string(credentialsId: 'sonarqube-token', variable: 'SONAR_TOKEN')]) {
                    script {
                        maven('-B -ntp dependency:copy-dependencies -DincludeScope=test -DoutputDirectory=target/sonar-libraries')
                        ci('sonar-check')
                        env.SCANNER_HOME = tool name: 'sonar-scanner',
                            type: 'hudson.plugins.sonar.SonarRunnerInstallation'
                        int scan = command(
                            '"$SCANNER_HOME/bin/sonar-scanner" -Dsonar.scm.revision="$GIT_COMMIT" -Dsonar.java.jdkHome="$JAVA_HOME"',
                            'call "%SCANNER_HOME%\\bin\\sonar-scanner.bat" "-Dsonar.scm.revision=%GIT_COMMIT%" "-Dsonar.java.jdkHome=%JAVA_HOME%"', true)
                        env.SCANNER_OUTCOME = scan == 0 ? 'success' : 'failure'
                        int evidence = command('python3 tools/ci_sonar.py collect',
                                               'python tools/ci_sonar.py collect', true)
                        if (scan != 0 || evidence != 0) { error('Analisis o Quality Gate fallido.') }
                    }
                }
            }
        }
        stage('JMeter') {
            options { timeout(time: 8, unit: 'MINUTES') }
            steps { script { ci('performance-test') } }
        }
        stage('OWASP ZAP') {
            options { timeout(time: 8, unit: 'MINUTES') }
            steps { script { ci('security-test') } }
        }
        stage('Artefactos de validacion') {
            steps {
                archiveArtifacts artifacts: 'backend/target/convocatorias-backend-*.jar',
                                 fingerprint: true, allowEmptyArchive: false
                archiveArtifacts artifacts: 'frontend/dist/**',
                                 fingerprint: true, allowEmptyArchive: false
            }
        }
    }
    post {
        always {
            script {
                if (env.CHECKOUT_READY == 'true') {
                    // Run cleanup before publishers: missing reports must not leak databases.
                    if (ci('db-stop', true) != 0) { unstable('Limpieza incompleta: revisar logs.') }
                    archiveArtifacts artifacts: 'backend/target/ci-summary.md,backend/target/surefire-reports/**,backend/target/e2e-reports/**,backend/target/*-failure.png,backend/target/jenkins-evidence/**,backend/target/postman/*.xml,backend/target/performance/results/**,backend/target/performance/report/**,backend/target/security/reports/**,backend/target/site/jacoco/**,backend/target/sonar/report-task.txt,backend/target/sonar-evidence/**,frontend/coverage/**',
                                     allowEmptyArchive: true
                }
            }
        }
    }
}
