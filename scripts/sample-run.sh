#!/usr/bin/env bash
# identity-hub sample 环境：初始化数据库并按 IdP -> Hub -> SP 顺序启动。
#
# 用法：
#   ./scripts/sample-run.sh --reset --yes    全新重建并启动
#   ./scripts/sample-run.sh --init-only      只初始化数据库，不启动
#   ./scripts/sample-run.sh                  在现有数据库上启动（会先跑幂等初始化）
#
# Ctrl+C 会停止本次启动的三个进程；也可单独执行 sample-stop.sh。

set -euo pipefail

# shellcheck source=lib/common.sh
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib/common.sh"

RESET=0
ASSUME_YES=0
INIT_ONLY=0
DETACH=0

load_config

usage() {
    cat <<'EOF'
用法: sample-run.sh [选项]

配置：sample/config.properties；以下参数只作临时覆盖。

  --reset                   删除 identity_hub 与 kw_idp_simple 后重建
  --yes                     跳过 --reset 的交互确认
  --init-only               只初始化数据库，不启动 IdP/Hub/SP
  --detach                  启动后立即返回，进程留在后台（用 sample-stop.sh 停止）
  --db-host <host>          MySQL 主机，默认 127.0.0.1
  --db-port <port>          MySQL 端口，默认 3306
  --db-user <user>          MySQL 用户，默认 root
  --db-password <password>  MySQL 密码，默认 root
  --db-name <name>          identity-hub 数据库名，默认 identity_hub
  --idp-db-name <name>      IdP 数据库名，默认 kw_idp_simple
  --mysql-exe <path>        mysql 客户端路径
  --hub-jar <path>          identity-hub starter jar
  --idp-jar <path>          kw-idp-simple jar
  --sp-jar <path>           login-boot-sample jar
  -h, --help                显示本帮助
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --reset) RESET=1; shift ;;
        --yes) ASSUME_YES=1; shift ;;
        --init-only) INIT_ONLY=1; shift ;;
        --detach) DETACH=1; shift ;;
        --db-host) DB_HOST="$2"; shift 2 ;;
        --db-port) DB_PORT="$2"; shift 2 ;;
        --db-user) DB_USER="$2"; shift 2 ;;
        --db-password) DB_PASSWORD="$2"; shift 2 ;;
        --db-name) DB_NAME="$2"; shift 2 ;;
        --idp-db-name) IDP_DB_NAME="$2"; shift 2 ;;
        --mysql-exe) MYSQL_EXE="$2"; shift 2 ;;
        --hub-jar) HUB_JAR="$2"; shift 2 ;;
        --idp-jar) IDP_JAR="$2"; shift 2 ;;
        --sp-jar) SP_JAR="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) die "未知参数: $1（使用 --help 查看用法）" ;;
    esac
done

resolve_default_jar() {
    local dir="$1"
    local first
    first="$(find "$dir" -maxdepth 1 -name '*.jar' -type f \
        ! -name '*-sources.jar' ! -name '*-javadoc.jar' 2>/dev/null | sort | head -n 1 || true)"
    printf '%s' "$first"
}

resolve_jar_path() {
    local p="$1"
    case "$p" in
        "") printf '' ;;
        /*|[A-Za-z]:[\\/]*) printf '%s' "$p" ;;
        *) printf '%s/%s' "$ROOT_DIR" "$p" ;;
    esac
}

HUB_JAR="$(resolve_jar_path "${HUB_JAR:-apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar}")"
IDP_JAR="$(resolve_jar_path "${IDP_JAR:-$(resolve_default_jar "$SAMPLE_DIR/idpdemo")}")"
SP_JAR="$(resolve_jar_path "${SP_JAR:-$(resolve_default_jar "$SAMPLE_DIR/spdemo")}")"

port_in_use() {
    local port="$1"
    if command -v netstat >/dev/null 2>&1; then
        netstat -ano 2>/dev/null | grep -qE "[:.]${port}[[:space:]].*LISTEN"
    else
        (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null
    fi
}

require_port_free() {
    local name="$1" port="$2"
    if port_in_use "$port"; then
        die "$name 端口 $port 已被占用；先执行 ./scripts/sample-stop.sh 或释放端口"
    fi
}

init_mysql_defaults
trap cleanup_mysql_defaults EXIT

# --init-only 只初始化数据库：不要求运行时工具（java/curl）与三端 jar 已构建，
# MySQL 客户端由 db-init.sh 自行校验。
if (( ! INIT_ONLY )); then
    require_runtime_tools
    [[ -f "$HUB_JAR" ]] || die "identity-hub jar 不存在: $HUB_JAR；先执行 mvn -q -DskipTests package"
    [[ -n "${IDP_JAR:-}" && -f "$IDP_JAR" ]] || die "IdP jar 不存在: $IDP_JAR"
    [[ -n "${SP_JAR:-}" && -f "$SP_JAR" ]] || die "SP jar 不存在: $SP_JAR"
    require_port_free "IdP" "$IDP_PORT"
    require_port_free "identity-hub" "$HUB_PORT"
    require_port_free "SP" "$SP_PORT"
fi

DB_INIT_ARGS=(
    --include-sample
    --db-host "$DB_HOST"
    --db-port "$DB_PORT"
    --db-user "$DB_USER"
    --db-password "$DB_PASSWORD"
    --db-name "$DB_NAME"
    --idp-db-name "$IDP_DB_NAME"
)
[[ -n "${MYSQL_EXE:-}" ]] && DB_INIT_ARGS+=(--mysql-exe "$MYSQL_EXE")
(( RESET )) && DB_INIT_ARGS+=(--reset)
(( ASSUME_YES )) && DB_INIT_ARGS+=(--yes)

bash "$SCRIPT_DIR/db-init.sh" "${DB_INIT_ARGS[@]}"
if (( INIT_ONLY )); then
    log "--init-only：数据库已初始化，退出"
    exit 0
fi

mkdir -p "$RUN_DIR" "$LOG_DIR"

mysql_url="jdbc:mysql://${DB_HOST}:${DB_PORT}/${DB_NAME}?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false"
idp_url="jdbc:mysql://${DB_HOST}:${DB_PORT}/${IDP_DB_NAME}?useUnicode=true&characterEncoding=utf-8&zeroDateTimeBehavior=convertToNull&transformedBitIsBoolean=true&allowMultiQueries=true&allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai"

require_port_free "IdP" "$IDP_PORT"
start_java "idp" "$IDP_JAR" "$SAMPLE_DIR/idpdemo" \
    --server.port="$IDP_PORT" \
    --spring.profiles.active=sample \
    --spring.datasource.url="$idp_url" \
    --spring.datasource.username="$DB_USER" \
    --spring.datasource.password="$DB_PASSWORD"

wait_http "IdP" "http://localhost:${IDP_PORT}/" "$HEALTH_TIMEOUT" "$LOG_DIR/idp.log"

require_port_free "identity-hub" "$HUB_PORT"
start_java "hub" "$HUB_JAR" "$ROOT_DIR" \
    --server.port="$HUB_PORT" \
    --spring.datasource.url="$mysql_url" \
    --spring.datasource.username="$DB_USER" \
    --spring.datasource.password="$DB_PASSWORD" \
    --identity-hub.internal-app.issuer-base-url="http://localhost:${HUB_PORT}" \
    --login-demo.frontend-base-url="http://localhost:${HUB_PORT}/frontend/login/"

wait_http "identity-hub" "http://localhost:${HUB_PORT}/api/open/v2.0/public/portal/user/index" "$HEALTH_TIMEOUT" "$LOG_DIR/hub.log"

require_port_free "SP" "$SP_PORT"
start_java "sp" "$SP_JAR" "$SAMPLE_DIR/spdemo" \
    --server.port="$SP_PORT"

wait_http "SP" "http://localhost:${SP_PORT}/login.html" "$HEALTH_TIMEOUT" "$LOG_DIR/sp.log"

cat <<EOF

sample 环境已启动：
  IdP          http://localhost:${IDP_PORT}/          (admin / admin123)
  Hub 管理端    http://localhost:${HUB_PORT}/frontend/admin/   (admin / db-init.sh 打印的一次性口令)
  Hub 门户      http://localhost:${HUB_PORT}/frontend/portal/
  SP           http://localhost:${SP_PORT}/           (从登录页选择 Hub 入口)

日志：$LOG_DIR
停止：./scripts/sample-stop.sh，或 Ctrl+C

EOF

if (( DETACH )); then
    log "--detach：进程已留在后台，使用 ./scripts/sample-stop.sh 停止"
    exit 0
fi

stop_all() {
    stop_pid_file "sp" || true
    stop_pid_file "hub" || true
    stop_pid_file "idp" || true
}

trap 'stop_all; exit 130' INT TERM

while true; do
    for name in idp hub sp; do
        pid_file="$RUN_DIR/$name.pid"
        if [[ -f "$pid_file" ]]; then
            read -r pid _ < "$pid_file" || true
            if [[ -n "${pid:-}" ]] && ! kill -0 "$pid" 2>/dev/null; then
                warn "$name 已退出，停止其余进程"
                stop_all
                exit 1
            fi
        fi
    done
    sleep 3
done
