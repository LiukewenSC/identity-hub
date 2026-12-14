#!/usr/bin/env bash
# identity-hub 数据库初始化：外部脚本独占建库、建表与种子写入。
# 应用启动不再执行任何 SQL；先运行本脚本，再启动 identity-hub。
#
# 用法：
#   ./scripts/db-init.sh                     只初始化基础种子
#   ./scripts/db-init.sh --include-sample    追加 Hub sample 与 IdP sample
#   ./scripts/db-init.sh --reset --yes       删库重建（危险，仅开发/演示）
#
# 连接参数默认 127.0.0.1:3307/root/root，由 sample/config.properties 提供，参数可临时覆盖。

set -euo pipefail

# shellcheck source=lib/common.sh
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib/common.sh"

INCLUDE_SAMPLE=0
RESET=0
ASSUME_YES=0

load_config

usage() {
    cat <<'EOF'
用法: db-init.sh [选项]

配置：sample/config.properties；以下参数只作临时覆盖。

  --include-sample          写入演示数据并初始化 IdP 数据库
  --reset                   删除目标数据库后重建（需要确认）
  --yes                     跳过 --reset 的交互确认
  --db-host <host>          MySQL 主机，默认 127.0.0.1
  --db-port <port>          MySQL 端口，默认 3307
  --db-user <user>          MySQL 用户，默认 root
  --db-password <password>  MySQL 密码，默认 root
  --db-name <name>          identity-hub 数据库名，默认 identity_hub
  --idp-db-name <name>      IdP 数据库名，默认 kw_idp_simple
  --mysql-exe <path>        mysql 客户端路径
  -h, --help                显示本帮助
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --include-sample) INCLUDE_SAMPLE=1; shift ;;
        --reset) RESET=1; shift ;;
        --yes) ASSUME_YES=1; shift ;;
        --db-host) DB_HOST="$2"; shift 2 ;;
        --db-port) DB_PORT="$2"; shift 2 ;;
        --db-user) DB_USER="$2"; shift 2 ;;
        --db-password) DB_PASSWORD="$2"; shift 2 ;;
        --db-name) DB_NAME="$2"; shift 2 ;;
        --idp-db-name) IDP_DB_NAME="$2"; shift 2 ;;
        --mysql-exe) MYSQL_EXE="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) die "未知参数: $1（使用 --help 查看用法）" ;;
    esac
done

require_mysql
init_mysql_defaults
trap cleanup_mysql_defaults EXIT

HUB_SQL_DIR="$ROOT_DIR/relation/sql"
SAMPLE_SQL="$HUB_SQL_DIR/sample-data.sql"
IDP_INIT_SQL="$SAMPLE_DIR/idpdemo/init.sql"

if (( INCLUDE_SAMPLE )) && [[ ! -f "$IDP_INIT_SQL" ]]; then
    die "sample IdP 初始化脚本不存在: $IDP_INIT_SQL"
fi

apply_sample_email_config() {
    if [[ "${SAMPLE_EMAIL_ENABLED,,}" != "true" ]]; then
        log "sample email disabled; disabling email-code source"
        mysql_exec "$DB_NAME" -e "UPDATE authentication_plugin_instance SET enabled=0, update_time=UNIX_TIMESTAMP()*1000 WHERE authentication_plugin_instance_id='email-code';"
        return 0
    fi
    [[ -n "$SAMPLE_EMAIL_SMTP_HOST" && -n "$SAMPLE_EMAIL_SMTP_USERNAME" \
        && -n "$SAMPLE_EMAIL_SMTP_PASSWORD" && -n "$SAMPLE_EMAIL_FROM_ADDRESS" ]] \
        || die "sample.email.enabled=true，但 smtp-host/smtp-username/smtp-password/from-address 未填完整"
    [[ "$SAMPLE_EMAIL_SMTP_PORT" =~ ^[0-9]+$ ]] || die "sample.email.smtp-port 必须是数字"
    case "$SAMPLE_EMAIL_SMTP_SSL" in true|false) ;; *) die "sample.email.smtp-ssl 必须是 true 或 false" ;; esac
    case "$SAMPLE_EMAIL_SMTP_STARTTLS" in true|false) ;; *) die "sample.email.smtp-starttls 必须是 true 或 false" ;; esac
    local json
    json="$(printf '{"deliveryMode":"own","smtpHost":"%s","smtpPort":%s,"smtpSsl":%s,"smtpStarttls":%s,"smtpUsername":"%s","smtpPassword":"%s","smtpTimeoutMillis":5000,"fromAddress":"%s","fromName":"%s","subject":"%s","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"maxAttempts":5}' \
        "$(json_escape "$SAMPLE_EMAIL_SMTP_HOST")" \
        "$SAMPLE_EMAIL_SMTP_PORT" \
        "$SAMPLE_EMAIL_SMTP_SSL" \
        "$SAMPLE_EMAIL_SMTP_STARTTLS" \
        "$(json_escape "$SAMPLE_EMAIL_SMTP_USERNAME")" \
        "$(json_escape "$SAMPLE_EMAIL_SMTP_PASSWORD")" \
        "$(json_escape "$SAMPLE_EMAIL_FROM_ADDRESS")" \
        "$(json_escape "$SAMPLE_EMAIL_FROM_NAME")" \
        "$(json_escape "$SAMPLE_EMAIL_SUBJECT")")"
    local sql="UPDATE authentication_plugin_instance SET enabled=1, auth_plugin_attributes='$(sql_escape "$json")', update_time=UNIX_TIMESTAMP()*1000 WHERE authentication_plugin_instance_id='email-code';"
    local tmp
    tmp="$(mktemp "${TMPDIR:-/tmp}/identity-hub-email.XXXXXX")"
    printf '%s\n' "$sql" > "$tmp"
    run_sql_file "$DB_NAME" "$tmp"
    rm -f "$tmp"
    log "sample email enabled: $SAMPLE_EMAIL_SMTP_HOST"
}

if (( RESET )); then
    if (( ! ASSUME_YES )); then
        printf '将删除数据库 `%s`' "$DB_NAME"
        if (( INCLUDE_SAMPLE )); then
            printf ' 与 `%s`' "$IDP_DB_NAME"
        fi
        printf '，并重新写入种子。\n'
        read -r -p "确认继续？[y/N] " answer
        [[ "$answer" =~ ^[yY]$ ]] || die "已取消"
    fi
    drop_database "$DB_NAME"
    if (( INCLUDE_SAMPLE )); then
        drop_database "$IDP_DB_NAME"
    fi
fi

if detect_legacy_seed "$DB_NAME"; then
    die "检测到旧种子主键（admin id=30001）；请显式使用 --reset 重建"
fi

log "初始化 identity-hub 数据库: $DB_NAME"
create_database "$DB_NAME"
run_sql_file "$DB_NAME" "$HUB_SQL_DIR/schema.sql"
run_sql_file "$DB_NAME" "$HUB_SQL_DIR/data.sql"

if (( INCLUDE_SAMPLE )); then
    log "写入 sample 种子: $SAMPLE_SQL"
    run_sql_file "$DB_NAME" "$SAMPLE_SQL"
    apply_sample_email_config

    if database_exists "$IDP_DB_NAME"; then
        legacy_apps="$(mysql_exec -N -B "$IDP_DB_NAME" -e \
            "SELECT COUNT(*) FROM application WHERE client_id IN ('e2e-subject-check','sp-demo-app','cu-framework-local');" \
            2>/dev/null || printf '0')"
        if [[ "$legacy_apps" != "0" ]]; then
            die "IdP 库 $IDP_DB_NAME 包含历史测试应用；请使用 --reset 重建"
        fi
    fi

    log "初始化 IdP 数据库: $IDP_DB_NAME"
    create_database "$IDP_DB_NAME"
    run_sql_file "$IDP_DB_NAME" "$IDP_INIT_SQL"
fi

log "数据库初始化完成"
if (( INCLUDE_SAMPLE )); then
    log "已包含 sample 数据；下一步: ./scripts/sample-run.sh"
else
    log "仅基础种子；启动应用前请确认已执行本脚本"
fi
