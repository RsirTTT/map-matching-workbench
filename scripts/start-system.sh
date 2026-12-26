#!/bin/sh
# 连接已初始化的本机 PostgreSQL，绝不自动建库、导入示例或改动数据库服务。
set -eu
cd "$(dirname "$0")/.."
umask 077
jar=backend/target/map-matching-workbench-0.1.0.jar
test -f "$jar" || { echo '请先构建后端 JAR' >&2; exit 1; }
export GIS_DB_URL="${GIS_DB_URL:-jdbc:postgresql://127.0.0.1:5432/map_matching_workbench}"
export GIS_DB_USER="${GIS_DB_USER:-mm_workbench_app}"
# 使用密码认证的实例由启动环境提供密码。
export GIS_DB_PASSWORD="${GIS_DB_PASSWORD-}"
export GIS_BASEMAP_KEY_FILE="${GIS_BASEMAP_KEY_FILE:-$PWD/.runtime/basemap-key}"
mkdir -p .runtime
if [ "$GIS_BASEMAP_KEY_FILE" = "$PWD/.runtime/basemap-key" ] && [ ! -e "$GIS_BASEMAP_KEY_FILE" ]; then
    python3 -c 'import secrets, sys; open(sys.argv[1], "xb").write(secrets.token_bytes(32))' "$GIS_BASEMAP_KEY_FILE"
fi
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$jar" --spring.profiles.active=postgis --server.address=127.0.0.1 --server.port=8080
