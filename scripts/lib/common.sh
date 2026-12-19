#!/usr/bin/env bash
# Shared helpers for identity-hub init scripts: config, MySQL, paths, health checks, PIDs.
# Sourced by db-init.sh / sample-run.sh / sample-stop.sh.

set -o pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
SAMPLE_DIR="$ROOT_DIR/sample"
RUN_DIR="$SAMPLE_DIR/run"
LOG_DIR="$SAMPLE_DIR/logs"
CONFIG_FILE="${IDENTITY_HUB_CONFIG:-$SAMPLE_DIR/config.properties}"

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_USER="${DB_USER:-root}"
DB_PASSWORD="${DB_PASSWORD:-root}"
DB_NAME="${DB_NAME:-identity_hub}"
IDP_DB_NAME="${IDP_DB_NAME:-kw_idp_simple}"
MYSQL_EXE="${MYSQL_EXE:-mysql}"
JAVA_BIN="${JAVA_BIN:-java}"
IDP_PORT="${IDP_PORT:-9010}"
HUB_PORT="${HUB_PORT:-9001}"
SP_PORT="${SP_PORT:-8081}"
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-180}"
HUB_JAR="${HUB_JAR:-}"
IDP_JAR="${IDP_JAR:-}"
SP_JAR="${SP_JAR:-}"
SAMPLE_EMAIL_ENABLED="${SAMPLE_EMAIL_ENABLED:-false}"
SAMPLE_EMAIL_SMTP_HOST="${SAMPLE_EMAIL_SMTP_HOST:-}"
SAMPLE_EMAIL_SMTP_PORT="${SAMPLE_EMAIL_SMTP_PORT:-465}"
SAMPLE_EMAIL_SMTP_SSL="${SAMPLE_EMAIL_SMTP_SSL:-true}"
SAMPLE_EMAIL_SMTP_STARTTLS="${SAMPLE_EMAIL_SMTP_STARTTLS:-false}"
SAMPLE_EMAIL_SMTP_USERNAME="${SAMPLE_EMAIL_SMTP_USERNAME:-}"
SAMPLE_EMAIL_SMTP_PASSWORD="${SAMPLE_EMAIL_SMTP_PASSWORD:-}"
SAMPLE_EMAIL_FROM_ADDRESS="${SAMPLE_EMAIL_FROM_ADDRESS:-}"
SAMPLE_EMAIL_FROM_NAME="${SAMPLE_EMAIL_FROM_NAME:-Identity Hub}"
SAMPLE_EMAIL_SUBJECT="${SAMPLE_EMAIL_SUBJECT:-Identity Hub login code}"

SAMPLE_NOTIFY_EMAIL_ENABLED="${SAMPLE_NOTIFY_EMAIL_ENABLED:-false}"
SAMPLE_NOTIFY_EMAIL_INSTANCE_ID="${SAMPLE_NOTIFY_EMAIL_INSTANCE_ID:-email}"
SAMPLE_NOTIFY_EMAIL_NAME="${SAMPLE_NOTIFY_EMAIL_NAME:-Email}"
SAMPLE_NOTIFY_EMAIL_SMTP_HOST="${SAMPLE_NOTIFY_EMAIL_SMTP_HOST:-}"
SAMPLE_NOTIFY_EMAIL_SMTP_PORT="${SAMPLE_NOTIFY_EMAIL_SMTP_PORT:-465}"
SAMPLE_NOTIFY_EMAIL_SMTP_SSL="${SAMPLE_NOTIFY_EMAIL_SMTP_SSL:-true}"
SAMPLE_NOTIFY_EMAIL_SMTP_STARTTLS="${SAMPLE_NOTIFY_EMAIL_SMTP_STARTTLS:-false}"
SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME="${SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME:-}"
SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD="${SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD:-}"
SAMPLE_NOTIFY_EMAIL_SMTP_TIMEOUT_MILLIS="${SAMPLE_NOTIFY_EMAIL_SMTP_TIMEOUT_MILLIS:-5000}"
SAMPLE_NOTIFY_EMAIL_FROM_ADDRESS="${SAMPLE_NOTIFY_EMAIL_FROM_ADDRESS:-}"
SAMPLE_NOTIFY_EMAIL_FROM_NAME="${SAMPLE_NOTIFY_EMAIL_FROM_NAME:-Identity Hub}"

SAMPLE_NOTIFY_SMS_ENABLED="${SAMPLE_NOTIFY_SMS_ENABLED:-false}"
SAMPLE_NOTIFY_SMS_INSTANCE_ID="${SAMPLE_NOTIFY_SMS_INSTANCE_ID:-sms}"
SAMPLE_NOTIFY_SMS_NAME="${SAMPLE_NOTIFY_SMS_NAME:-SMS}"
SAMPLE_NOTIFY_SMS_PROVIDER="${SAMPLE_NOTIFY_SMS_PROVIDER:-mock}"
SAMPLE_NOTIFY_SMS_PHONE_REGION="${SAMPLE_NOTIFY_SMS_PHONE_REGION:-CN}"

SAMPLE_NOTIFY_SERVERCHAN_ENABLED="${SAMPLE_NOTIFY_SERVERCHAN_ENABLED:-false}"
SAMPLE_NOTIFY_SERVERCHAN_INSTANCE_ID="${SAMPLE_NOTIFY_SERVERCHAN_INSTANCE_ID:-serverchan}"
SAMPLE_NOTIFY_SERVERCHAN_NAME="${SAMPLE_NOTIFY_SERVERCHAN_NAME:-ServerChan}"
SAMPLE_NOTIFY_SERVERCHAN_SEND_KEY="${SAMPLE_NOTIFY_SERVERCHAN_SEND_KEY:-}"
SAMPLE_NOTIFY_SERVERCHAN_TAGS="${SAMPLE_NOTIFY_SERVERCHAN_TAGS:-}"
SAMPLE_NOTIFY_SERVERCHAN_TIMEOUT_MILLIS="${SAMPLE_NOTIFY_SERVERCHAN_TIMEOUT_MILLIS:-5000}"

SAMPLE_NOTIFY_DEFAULT_USER_PLUGIN="${SAMPLE_NOTIFY_DEFAULT_USER_PLUGIN:-}"
SAMPLE_NOTIFY_DEFAULT_SYSTEM_PLUGIN="${SAMPLE_NOTIFY_DEFAULT_SYSTEM_PLUGIN:-}"
SAMPLE_NOTIFY_DEFAULT_SYSTEM_RECIPIENT="${SAMPLE_NOTIFY_DEFAULT_SYSTEM_RECIPIENT:-}"

MYSQL_DEFAULTS_FILE=""

log() {
    printf '[identity-hub] %s\n' "$*"
}

warn() {
    printf '[identity-hub] WARN: %s\n' "$*" >&2
}

die() {
    printf '[identity-hub] ERROR: %s\n' "$*" >&2
    exit 1
}

# Convert a Windows path to a Git Bash/MSYS path; no-op elsewhere.
to_shell_path() {
    local path="$1"
    if command -v cygpath >/dev/null 2>&1; then
        cygpath -u "$path"
    else
        printf '%s' "$path"
    fi
}

# Convert a Git Bash/MSYS path to a Windows path for java and mysql.
to_win_path() {
    local path="$1"
    if command -v cygpath >/dev/null 2>&1; then
        cygpath -w "$path"
    else
        printf '%s' "$path"
    fi
}

# Read key=value config from config.properties; full-line # or ! comments and
# blank lines are ignored. Values keep '=' characters and inline '#' text.
load_config_file() {
    local file="$1"
    if [[ ! -f "$file" ]]; then
        return 0
    fi
    local line key value
    while IFS= read -r line || [[ -n "$line" ]]; do
        line="${line%$'\r'}"
        [[ "$line" =~ ^[[:space:]]*$ ]] && continue
        [[ "$line" =~ ^[[:space:]]*[#!] ]] && continue
        key="${line%%=*}"
        value="${line#*=}"
        key="$(printf '%s' "$key" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
        value="$(printf '%s' "$value" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
        if [[ "$value" == \"*\" && "$value" == *\" ]]; then
            value="${value:1:${#value}-2}"
        elif [[ "$value" == \'*\' && "$value" == *\' ]]; then
            value="${value:1:${#value}-2}"
        fi
        case "$key" in
            db.host) DB_HOST="$value" ;;
            db.port) DB_PORT="$value" ;;
            db.user) DB_USER="$value" ;;
            db.password) DB_PASSWORD="$value" ;;
            db.name) DB_NAME="$value" ;;
            db.idp-name) IDP_DB_NAME="$value" ;;
            mysql.exe) MYSQL_EXE="$value" ;;
            java.bin) JAVA_BIN="$value" ;;
            idp.port) IDP_PORT="$value" ;;
            hub.port) HUB_PORT="$value" ;;
            sp.port) SP_PORT="$value" ;;
            hub.jar) HUB_JAR="$value" ;;
            idp.jar) IDP_JAR="$value" ;;
            sp.jar) SP_JAR="$value" ;;
            health.timeout) HEALTH_TIMEOUT="$value" ;;
            sample.email.enabled) SAMPLE_EMAIL_ENABLED="$value" ;;
            sample.email.smtp-host) SAMPLE_EMAIL_SMTP_HOST="$value" ;;
            sample.email.smtp-port) SAMPLE_EMAIL_SMTP_PORT="$value" ;;
            sample.email.smtp-ssl) SAMPLE_EMAIL_SMTP_SSL="$value" ;;
            sample.email.smtp-starttls) SAMPLE_EMAIL_SMTP_STARTTLS="$value" ;;
            sample.email.smtp-username) SAMPLE_EMAIL_SMTP_USERNAME="$value" ;;
            sample.email.smtp-password) SAMPLE_EMAIL_SMTP_PASSWORD="$value" ;;
            sample.email.from-address) SAMPLE_EMAIL_FROM_ADDRESS="$value" ;;
            sample.email.from-name) SAMPLE_EMAIL_FROM_NAME="$value" ;;
            sample.email.subject) SAMPLE_EMAIL_SUBJECT="$value" ;;
            sample.notification.email.enabled) SAMPLE_NOTIFY_EMAIL_ENABLED="$value" ;;
            sample.notification.email.instance-id) SAMPLE_NOTIFY_EMAIL_INSTANCE_ID="$value" ;;
            sample.notification.email.name) SAMPLE_NOTIFY_EMAIL_NAME="$value" ;;
            sample.notification.email.smtp-host) SAMPLE_NOTIFY_EMAIL_SMTP_HOST="$value" ;;
            sample.notification.email.smtp-port) SAMPLE_NOTIFY_EMAIL_SMTP_PORT="$value" ;;
            sample.notification.email.smtp-ssl) SAMPLE_NOTIFY_EMAIL_SMTP_SSL="$value" ;;
            sample.notification.email.smtp-starttls) SAMPLE_NOTIFY_EMAIL_SMTP_STARTTLS="$value" ;;
            sample.notification.email.smtp-username) SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME="$value" ;;
            sample.notification.email.smtp-password) SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD="$value" ;;
            sample.notification.email.smtp-timeout-millis) SAMPLE_NOTIFY_EMAIL_SMTP_TIMEOUT_MILLIS="$value" ;;
            sample.notification.email.from-address) SAMPLE_NOTIFY_EMAIL_FROM_ADDRESS="$value" ;;
            sample.notification.email.from-name) SAMPLE_NOTIFY_EMAIL_FROM_NAME="$value" ;;
            sample.notification.sms.enabled) SAMPLE_NOTIFY_SMS_ENABLED="$value" ;;
            sample.notification.sms.instance-id) SAMPLE_NOTIFY_SMS_INSTANCE_ID="$value" ;;
            sample.notification.sms.name) SAMPLE_NOTIFY_SMS_NAME="$value" ;;
            sample.notification.sms.provider) SAMPLE_NOTIFY_SMS_PROVIDER="$value" ;;
            sample.notification.sms.phone-region) SAMPLE_NOTIFY_SMS_PHONE_REGION="$value" ;;
            sample.notification.serverchan.enabled) SAMPLE_NOTIFY_SERVERCHAN_ENABLED="$value" ;;
            sample.notification.serverchan.instance-id) SAMPLE_NOTIFY_SERVERCHAN_INSTANCE_ID="$value" ;;
            sample.notification.serverchan.name) SAMPLE_NOTIFY_SERVERCHAN_NAME="$value" ;;
            sample.notification.serverchan.send-key) SAMPLE_NOTIFY_SERVERCHAN_SEND_KEY="$value" ;;
            sample.notification.serverchan.tags) SAMPLE_NOTIFY_SERVERCHAN_TAGS="$value" ;;
            sample.notification.serverchan.timeout-millis) SAMPLE_NOTIFY_SERVERCHAN_TIMEOUT_MILLIS="$value" ;;
            sample.notification.default-user-plugin) SAMPLE_NOTIFY_DEFAULT_USER_PLUGIN="$value" ;;
            sample.notification.default-system-plugin) SAMPLE_NOTIFY_DEFAULT_SYSTEM_PLUGIN="$value" ;;
            sample.notification.default-system-recipient) SAMPLE_NOTIFY_DEFAULT_SYSTEM_RECIPIENT="$value" ;;
            *) warn "unknown config key: $key" ;;
        esac
    done < "$file"
    log "loaded config: $file"
}

# Load sample/config.properties, then optional local override sample/config-dev.properties
# (gitignored; copy from sample/config-dev.properties.template) or the file specified by
# IDENTITY_HUB_CONFIG_DEV. A missing override file is allowed and only skips optional
# sample email/notification config data.
load_config() {
    if [[ ! -f "$CONFIG_FILE" ]]; then
        warn "config file not found: $CONFIG_FILE; using defaults"
    fi
    load_config_file "$CONFIG_FILE"
    local dev_file="${IDENTITY_HUB_CONFIG_DEV:-$SAMPLE_DIR/config-dev.properties}"
    if [[ -f "$dev_file" ]]; then
        load_config_file "$dev_file"
    else
        log "optional dev config not found: $dev_file; skipping optional sample email/notification data (copy sample/config-dev.properties.template to sample/config-dev.properties to enable)"
    fi
}

resolve_mysql() {
    local candidate
    if [[ "$MYSQL_EXE" == *"/"* || "$MYSQL_EXE" == *"\\"* ]]; then
        candidate="$(to_shell_path "$MYSQL_EXE")"
        [[ -x "$candidate" ]] && { printf '%s' "$candidate"; return 0; }
    elif command -v "$MYSQL_EXE" >/dev/null 2>&1; then
        command -v "$MYSQL_EXE"
        return 0
    fi
    # 配置路径已失效（如客户端搬家、配置未同步）时仍尝试 PATH 中的 mysql，
    # 避免已在 PATH 中的客户端被写死的旧路径挡住。
    if [[ "$MYSQL_EXE" != "mysql" ]] && command -v mysql >/dev/null 2>&1; then
        command -v mysql
        return 0
    fi
    for candidate in \
        "/c/Java/Middleware/mysql/bin/mysql.exe" \
        "/c/Java/DB/mysql/bin/mysql.exe" \
        "/c/Program Files/MySQL/MySQL Server 8.4/bin/mysql.exe" \
        "/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" \
        "/c/xampp/mysql/bin/mysql.exe" \
        /c/Program\ Files/MySQL/*/bin/mysql.exe; do
        [[ -x "$candidate" ]] && { printf '%s' "$candidate"; return 0; }
    done
    return 0
}

json_escape() {
    printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'
}

json_string_array() {
    local input="$1"
    local item out=""
    local IFS=','
    for item in $input; do
        item="$(printf '%s' "$item" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
        [[ -z "$item" ]] && continue
        [[ -n "$out" ]] && out+=","
        out+="\"$(json_escape "$item")\""
    done
    printf '[%s]' "$out"
}

sql_escape() {
    # MySQL string literal: backslash is an escape character, so double it
    # before the JSON text reaches the server; single quotes are doubled.
    printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e "s/'/''/g"
}

require_mysql() {
    MYSQL_BIN="$(resolve_mysql)"
    [[ -n "$MYSQL_BIN" ]] || die "mysql client not found (mysql.exe=$MYSQL_EXE); 请把 sample/config.properties 的 mysql.exe 改为当前 mysql.exe 的绝对路径（如 C:/Java/Middleware/mysql/bin/mysql.exe），或执行时加 --mysql-exe <path>，或把 mysql 的 bin 目录加入 PATH"
}

require_runtime_tools() {
    command -v curl >/dev/null 2>&1 || die "curl is required for health checks"
    command -v "$JAVA_BIN" >/dev/null 2>&1 || die "java is required; set JAVA_BIN or install JDK 21"
    require_mysql
}

init_mysql_defaults() {
    MYSQL_DEFAULTS_FILE="$(mktemp "${TMPDIR:-/tmp}/identity-hub-mysql.XXXXXX")"
    {
        printf '[client]\n'
        printf 'host=%s\n' "$DB_HOST"
        printf 'port=%s\n' "$DB_PORT"
        printf 'user=%s\n' "$DB_USER"
        printf 'password=%s\n' "$DB_PASSWORD"
        printf 'default-character-set=utf8mb4\n'
    } > "$MYSQL_DEFAULTS_FILE"
    chmod 600 "$MYSQL_DEFAULTS_FILE" 2>/dev/null || true
}

cleanup_mysql_defaults() {
    if [[ -n "$MYSQL_DEFAULTS_FILE" && -f "$MYSQL_DEFAULTS_FILE" ]]; then
        rm -f "$MYSQL_DEFAULTS_FILE"
    fi
}

mysql_exec() {
    local defaults_win
    defaults_win="$(to_win_path "$MYSQL_DEFAULTS_FILE")"
    "$MYSQL_BIN" --defaults-extra-file="$defaults_win" "$@"
}

run_sql_file() {
    local database="$1"
    local file="$2"
    [[ -f "$file" ]] || die "SQL file not found: $file"
    log "running $(basename "$file") -> $database"
    mysql_exec "$database" < "$file"
}

database_exists() {
    local database="$1"
    local count
    count="$(mysql_exec -N -B -e \
        "SELECT COUNT(*) FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='$database';")"
    [[ "$count" == "1" ]]
}

create_database() {
    local database="$1"
    mysql_exec -e "CREATE DATABASE IF NOT EXISTS \`$database\` CHARACTER SET utf8mb4 COLLATE utf8mb4_bin;"
}

drop_database() {
    local database="$1"
    log "dropping database $database"
    mysql_exec -e "DROP DATABASE IF EXISTS \`$database\`;"
}

# Detect legacy segmented seed ids; any old marker requires an explicit --reset.
# Markers (any hit): seeded admin ud_user.id=30001 (by id, not username, so a
# renamed admin is still caught), builtin permission system id=70001, and old
# seed_state rows in the 90000-99999 segment (bounded above so the new sample
# segment starting at 100001 is not a false hit). Missing tables count as no hit.
detect_legacy_seed() {
    local database="$1"
    if ! database_exists "$database"; then
        return 1
    fi
    local hits=""
    hits="$(mysql_exec -N -B "$database" -e \
        "SELECT (SELECT COUNT(*) FROM ud_user WHERE id = 30001) + (SELECT COUNT(*) FROM authz_permission_system WHERE id = 70001) + (SELECT COUNT(*) FROM seed_state WHERE id >= 90000 AND id < 100000);" \
        2>/dev/null || true)"
    if [[ "$hits" =~ ^[0-9]+$ ]] && (( hits > 0 )); then
        warn "database $database still uses the old segmented seed ids; no in-place migration"
        return 0
    fi
    return 1
}

wait_http() {
    local name="$1"
    local url="$2"
    local timeout_seconds="${3:-120}"
    local log_file="${4:-}"
    local elapsed=0
    log "waiting for $name: $url"
    while (( elapsed < timeout_seconds )); do
        if curl -fsS --max-time 2 "$url" >/dev/null 2>&1; then
            log "$name is ready"
            return 0
        fi
        sleep 1
        elapsed=$((elapsed + 1))
    done
    if [[ -n "$log_file" && -f "$log_file" ]]; then
        warn "$name startup timed out; last log lines:"
        tail -n 40 "$log_file" >&2 || true
    fi
    die "$name did not become ready within ${timeout_seconds}s"
}

# Start a Java process and record shell PID, Windows PID and jar path.
start_java() {
    local name="$1"
    local jar="$2"
    local workdir="$3"
    shift 3
    [[ -f "$jar" ]] || die "$name jar not found: $jar"
    mkdir -p "$RUN_DIR" "$LOG_DIR"
    local log_file="$LOG_DIR/$name.log"
    local pid_file="$RUN_DIR/$name.pid"
    local jar_win
    jar_win="$(to_win_path "$jar")"
    log "starting $name: $jar"
    (
        cd "$workdir" || exit 1
        exec "$JAVA_BIN" -jar "$jar_win" "$@"
    ) > "$log_file" 2>&1 &
    local pid=$!
    local winpid=""
    winpid="$(ps -p "$pid" -o winpid= 2>/dev/null | tr -d ' ' || true)"
    printf '%s %s %s\n' "$pid" "${winpid:-0}" "$jar_win" > "$pid_file"
    log "$name PID=$pid${winpid:+ (winpid=$winpid)} log=$log_file"
}

stop_pid_file() {
    local name="$1"
    local pid_file="$RUN_DIR/$name.pid"
    [[ -f "$pid_file" ]] || { log "$name is not running (no pid file)"; return 0; }
    local pid winpid jar
    read -r pid winpid jar < "$pid_file" || true
    if [[ -z "${pid:-}" ]] || ! kill -0 "$pid" 2>/dev/null; then
        warn "$name process is gone; removing pid file"
        rm -f "$pid_file"
        return 0
    fi
    local args
    args="$(ps -p "$pid" -o args= 2>/dev/null || true)"
    if [[ -n "$args" && "$args" != *"$jar"* ]]; then
        warn "$name PID was reused by another process; skip: $args"
        rm -f "$pid_file"
        return 0
    fi
    log "stopping $name (PID=$pid)"
    kill "$pid" 2>/dev/null || true
    local waited=0
    while kill -0 "$pid" 2>/dev/null && (( waited < 10 )); do
        sleep 1
        waited=$((waited + 1))
    done
    if kill -0 "$pid" 2>/dev/null; then
        if [[ -n "$winpid" && "$winpid" != "0" ]] && command -v taskkill >/dev/null 2>&1; then
            taskkill //PID "$winpid" //F >/dev/null 2>&1 || true
        else
            kill -9 "$pid" 2>/dev/null || true
        fi
    fi
    rm -f "$pid_file"
}
