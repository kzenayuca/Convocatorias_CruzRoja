"""Cross-platform Jenkins helpers. Never connect tests to the personal database."""

import hashlib
import json
import os
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import time
import urllib.parse
import urllib.request

from ci_sonar import Sonar, properties, verify_coverage_inputs, wait_for_server


OWNER_LABEL = "pe.cruzroja.ci.owner"


def owner():
    value = os.environ.get("BUILD_URL")
    if not value:
        raise ValueError("Falta BUILD_URL: ejecutar estas operaciones desde Jenkins.")
    return value


def container_name(suffix=""):
    return "convocatorias-ci-" + hashlib.sha256(owner().encode()).hexdigest()[:16] + suffix


def docker(*arguments, check=True):
    result = subprocess.run(
        ["docker", *arguments], capture_output=True, text=True, check=False, timeout=180,
    )
    if check and result.returncode:
        # Arguments contain only disposable test credentials, never a Sonar token.
        raise ValueError(f"Docker fallo: {result.stderr.strip() or result.stdout.strip()}")
    return result


def database_url(mapping):
    lines = mapping.strip().splitlines()
    if len(lines) != 1 or not lines[0].startswith("127.0.0.1:"):
        raise ValueError("PostgreSQL no tiene un unico puerto publicado solo en localhost.")
    port = int(lines[0].rsplit(":", 1)[1])
    if not 1 <= port <= 65535:
        raise ValueError("Puerto de PostgreSQL invalido.")
    return f"jdbc:postgresql://127.0.0.1:{port}/convocatorias"


def db_start():
    return start_database(container_name())


def start_database(name):
    docker(
        "run", "--detach", "--rm", "--name", name,
        "--label", f"{OWNER_LABEL}={owner()}",
        "--publish", "127.0.0.1::5432",
        "--env", "POSTGRES_DB=convocatorias",
        "--env", "POSTGRES_USER=convocatorias",
        "--env", "POSTGRES_PASSWORD=convocatorias",
        "postgres:16.4-alpine",
    )
    deadline = time.monotonic() + 120
    while True:
        ready = docker("exec", name, "pg_isready", "-U", "convocatorias",
                       "-d", "convocatorias", check=False)
        if ready.returncode == 0:
            return database_url(docker("port", name, "5432/tcp").stdout)
        if time.monotonic() >= deadline:
            raise ValueError("PostgreSQL no estuvo listo en 120 segundos.")
        time.sleep(3)


def db_stop():
    stop_database(container_name())


def stop_database(name):
    inspection = docker("container", "inspect", name, check=False)
    if inspection.returncode:
        # Distinguish a missing container from an unavailable daemon.
        docker("info", "--format", "{{.ServerVersion}}")
        return
    containers = json.loads(inspection.stdout)
    labels = containers[0]["Config"].get("Labels") or {}
    if labels.get(OWNER_LABEL) != owner():
        raise ValueError("Contenedor ajeno: no se elimina porque su etiqueta no coincide.")
    docker("rm", "--force", "--volumes", name)


def sonar_check():
    verify_coverage_inputs()
    client = Sonar(os.environ["SONAR_HOST_URL"], token=os.environ["SONAR_TOKEN"])
    wait_for_server(client)
    project = properties("sonar-project.properties")["sonar.projectKey"]
    client.request("/api/components/show?" + urllib.parse.urlencode({"component": project}))
    # A reused Jenkins workspace must never export the previous build's analysis.
    task = Path("backend/target/sonar/report-task.txt")
    if task.exists():
        task.unlink()
    print("SonarQube listo y proyecto existente; no se modifica su configuracion.")


def verify_database_url(url):
    name = container_name()
    containers = json.loads(docker("container", "inspect", name).stdout)
    labels = containers[0]["Config"].get("Labels") or {}
    if labels.get(OWNER_LABEL) != owner():
        raise ValueError("La base no pertenece a este build.")
    expected = database_url(docker("port", name, "5432/tcp").stdout)
    if url != expected:
        raise ValueError("TEST_DB_URL no coincide con el puerto de la base de este build.")


def smoke_test():
    url = os.environ["TEST_DB_URL"]
    if not url.startswith("jdbc:postgresql://127.0.0.1:"):
        raise ValueError("La prueba del JAR solo admite la base aislada del build.")
    verify_database_url(url)
    jars = list(Path("backend/target").glob("convocatorias-backend-*.jar"))
    if len(jars) != 1:
        raise ValueError("Se esperaba exactamente un JAR ejecutable del backend.")
    # Fail rather than testing some unrelated application already using 8083.
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 8083))
    environment = {
        **os.environ, "DB_URL": url,
        "DB_USER": os.environ["TEST_DB_USER"],
        "DB_PASSWORD": os.environ["TEST_DB_PASSWORD"],
    }
    evidence = Path("backend/target/jenkins-evidence")
    evidence.mkdir(parents=True, exist_ok=True)
    with (evidence / "application.log").open("w", encoding="utf-8") as log:
        process = subprocess.Popen(
            ["java", "-jar", str(jars[0].resolve()),
             "--server.address=127.0.0.1", "--server.port=8083"],
            env=environment, stdout=log, stderr=subprocess.STDOUT,
        )
        try:
            deadline = time.monotonic() + 90
            while True:
                if process.poll() is not None:
                    raise ValueError("El JAR termino antes de estar listo; revisar application.log.")
                try:
                    with urllib.request.urlopen(
                        "http://127.0.0.1:8083/api/v1/health", timeout=3,
                    ) as response:
                        health = json.load(response)
                    if health.get("status") == "UP":
                        print("JAR publicado: HTTP 200 y status UP en puerto 8083.")
                        return
                except (OSError, json.JSONDecodeError):
                    pass
                if time.monotonic() >= deadline:
                    raise ValueError("El JAR no estuvo listo en 90 segundos.")
                time.sleep(2)
        finally:
            process.terminate()
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=10)


# ---------------------------------------------------------------------------
# Pruebas de API: colecciones Postman BDD ejecutadas con Newman.
# ---------------------------------------------------------------------------

APP_PORT = 8083
EVIDENCE = Path("backend/target/jenkins-evidence")
PROCESSES = EVIDENCE / "app-processes.json"
COLLECTIONS = ("Membresia", "Administracion", "Operaciones", "Comunicaciones")


def single_jar():
    jars = list(Path("backend/target").glob("convocatorias-backend-*.jar"))
    if len(jars) != 1:
        raise ValueError("Se esperaba exactamente un JAR ejecutable del backend.")
    return jars[0].resolve()


def ensure_free(port, host="127.0.0.1"):
    # Never test an unrelated application that already uses the port.
    with socket.socket() as probe:
        if os.name != "nt":
            # Ignore TIME_WAIT left by the previous stage; a real listener still fails.
            probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        probe.bind((host, port))


def detached():
    """Options so Jenkins does not kill the process when the stage ends."""
    if os.name == "nt":
        flags = getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0) | 0x00000008
        return {"creationflags": flags}
    return {"start_new_session": True}


def wait_until(url, ready, seconds, process=None):
    deadline = time.monotonic() + seconds
    while True:
        if process is not None and process.poll() is not None:
            raise ValueError(f"El proceso termino antes de responder en {url}; revisar logs.")
        try:
            with urllib.request.urlopen(url, timeout=3) as response:
                if ready(response):
                    return
        except (OSError, ValueError):
            pass
        if time.monotonic() >= deadline:
            raise ValueError(f"{url} no estuvo listo en {seconds} segundos.")
        time.sleep(2)


def health_is_up(response):
    return json.load(response).get("status") == "UP"


def app_start():
    """Starts the packaged JAR with demo accounts on a fresh database for Newman."""
    jar = single_jar()
    ensure_free(APP_PORT)
    database = start_database(container_name("-api"))
    EVIDENCE.mkdir(parents=True, exist_ok=True)
    started = {}
    try:
        with (EVIDENCE / "app-backend.log").open("w", encoding="utf-8") as log:
            backend = subprocess.Popen(
                ["java", "-jar", str(jar), f"--server.port={APP_PORT}",
                 "--server.address=127.0.0.1"],
                env={**os.environ, "JENKINS_NODE_COOKIE": "dontKillMe", "BUILD_ID": "dontKillMe",
                     "DB_URL": database, "DB_USER": "convocatorias",
                     "DB_PASSWORD": "convocatorias", "SPRING_PROFILES_ACTIVE": "local-demo"},
                stdout=log, stderr=subprocess.STDOUT, **detached(),
            )
        started["backend"] = backend.pid
        PROCESSES.write_text(json.dumps(started), encoding="utf-8")
        wait_until(f"http://127.0.0.1:{APP_PORT}/api/v1/health", health_is_up, 120, backend)
    except BaseException:
        stop_processes(started)
        stop_database(container_name("-api"))
        raise
    print(f"API de pruebas lista en {APP_PORT} con datos demo y base propia.")


def stop_processes(started):
    for pid in started.values():
        try:
            if os.name == "nt":
                subprocess.run(["taskkill", "/PID", str(pid), "/T", "/F"],
                               capture_output=True, check=False, timeout=60)
            else:
                os.killpg(pid, signal.SIGTERM)
        except (ProcessLookupError, PermissionError):
            pass


def app_stop():
    if PROCESSES.exists():
        stop_processes(json.loads(PROCESSES.read_text(encoding="utf-8")))
        PROCESSES.unlink()
    stop_database(container_name("-api"))
    print("API de pruebas detenida y su base eliminada.")


def api_tests():
    """Runs the four modular Postman BDD collections with Newman and JUnit reports."""
    npx = shutil.which("npx") or shutil.which("npx.cmd")
    if not npx:
        raise ValueError("No se encontro npx en el PATH del agente de Jenkins.")
    output = Path("backend/target/postman")
    output.mkdir(parents=True, exist_ok=True)
    failed = []
    for collection in COLLECTIONS:
        result = subprocess.run(
            [npx, "--yes", "newman@6", "run",
             f"docs/api/jwt/{collection}.postman_collection.json",
             "-e", "docs/api/jwt/Convocatorias_JWT_local.postman_environment.json",
             "--env-var", f"baseUrl=http://127.0.0.1:{APP_PORT}/api/v1",
             "--env-var", "allowWrites=true",
             "--reporters", "cli,junit",
             "--reporter-junit-export", str(output / f"{collection.lower()}.xml")],
            check=False, timeout=900,
        )
        if result.returncode:
            failed.append(collection)
    if failed:
        raise ValueError("Colecciones Postman con fallos: " + ", ".join(failed))
    print("Newman: las 4 colecciones BDD pasaron.")


def main():
    if len(sys.argv) == 2 and sys.argv[1] == "performance-test":
        try:
            from jenkins_performance import run
            run()
            return 0
        except (KeyError, OSError, RuntimeError, subprocess.SubprocessError) as error:
            print(f"Jenkins performance: {error}", file=sys.stderr)
            return 1
    operations = {
        "db-start": db_start, "db-stop": db_stop,
        "sonar-check": sonar_check, "smoke-test": smoke_test,
        "app-start": app_start, "app-stop": app_stop, "api-tests": api_tests,
    }
    try:
        if len(sys.argv) != 2 or sys.argv[1] not in operations:
            raise ValueError("Uso: jenkins_ci.py " + "|".join(operations))
        result = operations[sys.argv[1]]()
        if result:
            print(result)
        return 0
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        print(f"Jenkins CI: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
