"""Run Map Matching Workbench and its independent integration database on this machine."""

import argparse
import getpass
import json
import os
from pathlib import Path
import pwd
import secrets
import shlex
import signal
import stat
import subprocess
import tempfile
from time import monotonic, sleep
from urllib.error import URLError
from urllib.request import ProxyHandler, build_opener

ROOT = Path(__file__).resolve().parents[1]
RUN = ROOT / ".local" / "workbench"
DATABASE = "map_matching_workbench"
PGDATA = RUN / "postgres"
SOCKET = RUN / "socket"
JAR = ROOT / "backend" / "target" / "map-matching-workbench-0.1.0.jar"
PID_FILE = RUN / "backend.pid"
APP_PASSWORD_FILE = RUN / "datagrip-password.txt"
DB_PORT = 55440
HTTP_PORT = 5174
BASE_URL = f"http://127.0.0.1:{HTTP_PORT}"
OWNER = pwd.getpwuid(os.getuid()).pw_name
ENV = {"PATH": os.environ["PATH"], "LANG": "C", "PGPASSFILE": str(RUN / "empty-pgpass")}


def pg(*args, **kwargs):
    return subprocess.run([str(PG_BIN / args[0]), *args[1:]], cwd=ROOT, env=ENV, check=True, **kwargs)


def psql(database, *args, **kwargs):
    return pg("psql", "-Xw", "-h", str(SOCKET), "-p", str(DB_PORT), "-U", OWNER,
              "-d", database, "-v", "ON_ERROR_STOP=1", *args, **kwargs)


def init_postgres():
    SOCKET.mkdir(mode=0o700, parents=True, exist_ok=True)
    (RUN / "empty-pgpass").touch(mode=0o600)
    if not (PGDATA / "PG_VERSION").exists():
        pg("initdb", "-D", str(PGDATA), "--username", OWNER, "--encoding=UTF8",
           "--no-locale", "--auth-local=peer", "--auth-host=scram-sha-256")
        (PGDATA / "pg_hba.conf").write_text(
            'local all "' + OWNER.replace('"', '""') + '" peer\n'
            f"host {DATABASE} civic_app 127.0.0.1/32 scram-sha-256\n"
            "host civic_test civic_test_app 127.0.0.1/32 scram-sha-256\n",
            encoding="utf-8",
        )
    if not postgres_running():
        options = shlex.join(["-h", "127.0.0.1", "-p", str(DB_PORT), "-k", str(SOCKET)])
        pg("pg_ctl", "-D", str(PGDATA), "-l", str(RUN / "postgres.log"), "-o", options, "-w", "start")


def postgres_running():
    return subprocess.run([str(PG_BIN / "pg_ctl"), "-D", str(PGDATA), "status"], env=ENV,
                          stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0


def query(database, sql):
    return psql(database, "-At", "-c", sql, text=True, capture_output=True).stdout.strip()


def validate_password(password):
    if not password or not password.isascii() or not all(ch.isalnum() or ch in "_-" for ch in password):
        raise ValueError("本机密码仅支持英文字母、数字、下划线和短横线")


def stored_app_password():
    with os.fdopen(os.open(APP_PASSWORD_FILE, os.O_RDONLY | os.O_NOFOLLOW), encoding="ascii") as source:
        metadata = os.fstat(source.fileno())
        if not stat.S_ISREG(metadata.st_mode) or metadata.st_uid != os.getuid() or metadata.st_mode & 0o077:
            raise RuntimeError("The DataGrip password file must be private and owned by the current user")
        password = source.read().strip()
    validate_password(password)
    return password


def set_password(role, password):
    psql("postgres", input=f"SET password_encryption = 'scram-sha-256'; ALTER ROLE {role} PASSWORD '{password}';\n",
         text=True, stdout=subprocess.DEVNULL)


def database_env(database, role, password):
    key_file = RUN / (database + ".basemap-key")
    if not key_file.exists():
        with os.fdopen(os.open(key_file, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600), "wb") as output:
            output.write(secrets.token_bytes(32))
    metadata = key_file.lstat()
    if (not stat.S_ISREG(metadata.st_mode) or metadata.st_uid != os.getuid()
            or metadata.st_mode & 0o077 or metadata.st_size != 32):
        raise RuntimeError("Invalid basemap encryption key file")
    return dict(ENV, GIS_BASEMAP_KEY_FILE=str(key_file), GIS_DB_URL=f"jdbc:postgresql://127.0.0.1:{DB_PORT}/{database}",
                GIS_DB_USER=role, GIS_DB_PASSWORD=password)


def example():
    # 仅在用户显式选择时导入，使用项目私有套接字，不扩大应用账号权限。
    if not postgres_running():
        raise RuntimeError("请先执行 python3 scripts/workbench.py start")
    psql(DATABASE, "-f", "db/examples/insert_track.sql")


def provision(database, role):
    if query("postgres", f"SELECT 1 FROM pg_database WHERE datname = '{database}'") != "1":
        if database == DATABASE:
            psql("postgres", "-f", "db/000_create_database.sql")
        else:
            pg("createdb", "-w", "-h", str(SOCKET), "-p", str(DB_PORT), "-U", OWNER, database)
    if not query(database, "SELECT to_regclass('civic.road_link')"):
        psql(database, "-f", "db/001_road_network.sql")
    psql(database, "-f", "db/002_road_tags.sql")
    if not query(database, "SELECT to_regclass('civic.gps_track')"):
        psql(database, "-f", "db/003_gps_track.sql")
    psql(database, "-f", "db/004_simulated_tracks.sql")
    if not query(database, "SELECT to_regclass('civic.basemap_key')"):
        psql(database, "-f", "db/005_basemap_key.sql")
    psql(database, "-f", "db/006_point_annotations.sql")
    psql(database, "-f", "db/007_map_features.sql")
    psql(database, "-f", "db/008_feature_geometry.sql")

    if query("postgres", f"SELECT 1 FROM pg_roles WHERE rolname = '{role}'") != "1":
        psql("postgres", "-c", f"CREATE ROLE {role} LOGIN")
    password = (stored_app_password() if role == "civic_app" and APP_PASSWORD_FILE.exists()
                else secrets.token_urlsafe(32))
    set_password(role, password)
    psql(database, input=f"""
        REVOKE CONNECT, TEMPORARY ON DATABASE {database} FROM PUBLIC;
        GRANT CONNECT ON DATABASE {database} TO {role};
        GRANT USAGE ON SCHEMA civic TO {role};
        GRANT SELECT ON civic.road_link, civic.gps_track TO {role};
        GRANT INSERT, UPDATE ON civic.road_link TO {role};
        GRANT SELECT, INSERT, UPDATE ON civic.map_feature TO {role};
        GRANT SELECT, INSERT, UPDATE ON civic.point_annotation TO {role};
        GRANT SELECT, INSERT, DELETE ON civic.annotation_road TO {role};
        GRANT INSERT (name, samples) ON civic.gps_track TO {role};
        GRANT SELECT, INSERT, UPDATE, DELETE ON civic.basemap_key TO {role};
    """, text=True)
    return database_env(database, role, password)


def backend_pid():
    if not PID_FILE.exists():
        return None
    pid = int(PID_FILE.read_text())
    result = subprocess.run(["ps", "-p", str(pid), "-o", "command="], text=True, capture_output=True)
    if str(JAR) in result.stdout and f"--server.port={HTTP_PORT}" in result.stdout:
        return pid
    return None


def fetch(path):
    with build_opener(ProxyHandler({})).open(BASE_URL + path, timeout=2) as response:
        return json.load(response)


def roads_ready():
    return fetch("/api/roads?bbox=121.46,31.22,121.49,31.24&limit=1")["type"] == "FeatureCollection"


def start():
    pid = backend_pid()
    if pid is not None:
        if roads_ready():
            print(f"Map Matching Workbench is running at {BASE_URL}/ (PID {pid})")
            return
        raise RuntimeError("The running backend failed the PostGIS health check")
    if not JAR.is_file():
        raise FileNotFoundError(f"Build the backend JAR first: {JAR}")
    init_postgres()
    env = provision(DATABASE, "civic_app")
    start_backend(env)


def start_backend(env):
    java = Path(os.environ["JAVA_HOME"]) / "bin/java" if "JAVA_HOME" in os.environ else Path("java")
    args = [str(java), "-XX:-UsePerfData", f"-Djava.io.tmpdir={RUN}", "-jar", str(JAR),
            "--spring.config.location=classpath:/", "--spring.profiles.active=postgis",
            "--server.address=127.0.0.1", f"--server.port={HTTP_PORT}"]
    with (RUN / "backend.log").open("a") as log:
        process = subprocess.Popen(args, cwd=ROOT, env=env, stdin=subprocess.DEVNULL,
                                   stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    deadline = monotonic() + 20
    try:
        while monotonic() < deadline and process.poll() is None:
            try:
                if roads_ready():
                    PID_FILE.write_text(str(process.pid))
                    print(f"Map Matching Workbench ready at {BASE_URL}/")
                    return
            except URLError:
                sleep(0.2)
        raise RuntimeError(f"Map Matching Workbench did not become ready: {RUN / 'backend.log'}")
    except BaseException:
        if process.poll() is None:
            process.terminate()
        raise


def test():
    init_postgres()
    env = provision("civic_test", "civic_test_app")
    psql("civic_test", "-c", """
        GRANT INSERT ON civic.road_link TO civic_test_app;
    """)
    if "JAVA_HOME" in os.environ:
        env["JAVA_HOME"] = os.environ["JAVA_HOME"]
    env["GIS_RUN_POSTGIS_TESTS"] = "true"
    env["JAVA_TOOL_OPTIONS"] = f"-XX:-UsePerfData -Djava.io.tmpdir={RUN}"
    subprocess.run(["mvn", "-o", "-s", "offline-settings.xml", "-gs", "offline-settings.xml",
                    "-Dtest=PostgisIntegrationTest", "test"], cwd=ROOT / "backend", env=env, check=True)


def stop_backend():
    pid = backend_pid()
    if pid is not None:
        os.kill(pid, signal.SIGTERM)
        deadline = monotonic() + 15
        while backend_pid() == pid:
            if monotonic() >= deadline:
                raise RuntimeError("The workbench backend did not stop")
            sleep(0.2)
    PID_FILE.unlink(missing_ok=True)


def configure_password():
    # 交互输入，避免密码进入命令历史或公开的 Spring 配置。
    password = getpass.getpass("新的本机数据库密码：")
    validate_password(password)
    if password != getpass.getpass("再次输入密码："):
        raise ValueError("两次输入不一致")
    datagrip(password)


def datagrip(password=None):
    if not postgres_running() or backend_pid() is None:
        raise RuntimeError("Start the local Map Matching Workbench before enabling a shared DataGrip login")
    if password is None and APP_PASSWORD_FILE.exists():
        password = stored_app_password()
    elif password is None:
        password = secrets.token_urlsafe(32)
    validate_password(password)
    # 数据库修改成功后才替换私有文件，后续启动复用相同密码。
    with tempfile.TemporaryDirectory(dir=RUN) as directory:
        pending = Path(directory) / "password"
        with os.fdopen(os.open(pending, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w") as output:
            output.write(password + "\n")
        set_password("civic_app", password)
        os.replace(pending, APP_PASSWORD_FILE)
    stop_backend()
    start_backend(database_env(DATABASE, "civic_app", password))
    print(f"Local DataGrip password stored in {APP_PASSWORD_FILE}")


def stop():
    stop_backend()
    if postgres_running():
        pg("pg_ctl", "-D", str(PGDATA), "-m", "fast", "-w", "stop")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("start", "example", "test", "stop", "datagrip", "set-password"))
    action = parser.parse_args().action
    os.umask(0o077)
    PG_BIN = Path(subprocess.check_output(["pg_config", "--bindir"], text=True).strip())
    {"start": start, "example": example, "test": test, "stop": stop, "datagrip": datagrip,
     "set-password": configure_password}[action]()
