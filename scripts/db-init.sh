#!/usr/bin/env bash
# identity-hub 数据库初始化：外部脚本独占建库、建表与种子写入。
# 应用启动不再执行任何 SQL；先运行本脚本，再启动 identity-hub。
#
# 用法：
#   ./scripts/db-init.sh                     只初始化基础种子
#   ./scripts/db-init.sh --include-sample    追加 Hub sample 与 IdP sample
#   ./scripts/db-init.sh --reset --yes       删库重建（危险，仅开发/演示）
#
# 连接参数默认 127.0.0.1:3306/root/root，由 sample/config.properties 提供，参数可临时覆盖。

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
  --db-port <port>          MySQL 端口，默认 3306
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
trap 'cleanup_mysql_defaults; [[ -n "${RENDERED_SEED_SQL:-}" ]] && rm -f "$RENDERED_SEED_SQL"' EXIT

HUB_SQL_DIR="$ROOT_DIR/relation/sql"
SAMPLE_SQL="$SAMPLE_DIR/sample-data.sql"
IDP_INIT_SQL="$SAMPLE_DIR/idpdemo/init.sql"

if (( INCLUDE_SAMPLE )) && [[ ! -f "$IDP_INIT_SQL" ]]; then
    die "sample IdP 初始化脚本不存在: $IDP_INIT_SQL"
fi

# 生成随机 hex 串：优先 /dev/urandom + od，缺失时回退 openssl。
random_hex() {
    local bytes="$1"
    if [[ -r /dev/urandom ]] && command -v od >/dev/null 2>&1; then
        od -An -N"$bytes" -tx1 /dev/urandom | tr -d ' \n'
    elif command -v openssl >/dev/null 2>&1; then
        openssl rand -hex "$bytes"
    else
        die "无法生成随机种子凭据：缺少 od 与 openssl，请预置 IDENTITY_HUB_SEED_* 环境变量"
    fi
}

# 渲染基础种子 SQL：把 data.sql 中的内部应用 clientSecret 占位符替换为本次初始化随机值（或环境变量预置值）。
# 种子管理员默认口令 admin123 固定在 data.sql（首次登录后必须立即改密）；
# seed_state 守卫保证重复执行不覆盖既有种子行（渲染值在重跑时被守卫丢弃）。
render_base_seed_sql() {
    local out="$1"
    local admin_secret="${IDENTITY_HUB_SEED_ADMIN_CLIENT_SECRET:-}"
    local portal_secret="${IDENTITY_HUB_SEED_PORTAL_CLIENT_SECRET:-}"
    [[ -n "$admin_secret" ]] || admin_secret="$(random_hex 24)"
    [[ -n "$portal_secret" ]] || portal_secret="$(random_hex 24)"

    # 用 Bash 变量替换完成渲染，避免在进程命令行参数中携带种子凭据。
    local content
    content="$(<"$HUB_SQL_DIR/data.sql")"
    content="${content//__IH_SEED_ADMIN_CLIENT_SECRET__/$admin_secret}"
    content="${content//__IH_SEED_PORTAL_CLIENT_SECRET__/$portal_secret}"
    printf '%s\n' "$content" > "$out"
    if grep -q '__IH_SEED_' "$out"; then
        die "种子凭据占位符未完全替换，已中止（请勿直接执行未渲染的 data.sql）"
    fi

    log "已初始化的数据库不受本次渲染影响（守卫跳过）；既有默认凭据的轮换见 README"
}

SAMPLE_EMAIL_CONFIG_SQL=""
SAMPLE_NOTIFICATION_CONFIG_SQL=""

# 构建 sample 邮箱验证码认证源更新 SQL（只校验与拼装，不写库）。
build_sample_email_config_sql() {
    if [[ "${SAMPLE_EMAIL_ENABLED,,}" != "true" ]]; then
        SAMPLE_EMAIL_CONFIG_SQL="UPDATE authentication_plugin_instance SET enabled=0, update_time=UNIX_TIMESTAMP()*1000 WHERE authentication_plugin_instance_id='email-code';"
        return 0
    fi
    require_real_value "$SAMPLE_EMAIL_SMTP_HOST" "sample.email.smtp-host"
    require_real_value "$SAMPLE_EMAIL_SMTP_USERNAME" "sample.email.smtp-username"
    require_real_value "$SAMPLE_EMAIL_SMTP_PASSWORD" "sample.email.smtp-password"
    require_real_value "$SAMPLE_EMAIL_FROM_ADDRESS" "sample.email.from-address"
    require_number "$SAMPLE_EMAIL_SMTP_PORT" "sample.email.smtp-port"
    require_bool "$SAMPLE_EMAIL_SMTP_SSL" "sample.email.smtp-ssl"
    require_bool "$SAMPLE_EMAIL_SMTP_STARTTLS" "sample.email.smtp-starttls"
    local json
    json="$(printf '{"deliveryMode":"own","smtpHost":"%s","smtpPort":%s,"smtpSsl":%s,"smtpStarttls":%s,"smtpUsername":"%s","smtpPassword":"%s","smtpTimeoutMillis":5000,"fromAddress":"%s","fromName":"%s","subject":"%s","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"maxAttempts":5}' \
        "$(json_escape "$SAMPLE_EMAIL_SMTP_HOST")" \
        "$SAMPLE_EMAIL_SMTP_PORT" \
        "${SAMPLE_EMAIL_SMTP_SSL,,}" \
        "${SAMPLE_EMAIL_SMTP_STARTTLS,,}" \
        "$(json_escape "$SAMPLE_EMAIL_SMTP_USERNAME")" \
        "$(json_escape "$SAMPLE_EMAIL_SMTP_PASSWORD")" \
        "$(json_escape "$SAMPLE_EMAIL_FROM_ADDRESS")" \
        "$(json_escape "$SAMPLE_EMAIL_FROM_NAME")" \
        "$(json_escape "$SAMPLE_EMAIL_SUBJECT")")"
    SAMPLE_EMAIL_CONFIG_SQL="UPDATE authentication_plugin_instance SET enabled=1, auth_plugin_attributes='$(sql_escape "$json")', update_time=UNIX_TIMESTAMP()*1000 WHERE authentication_plugin_instance_id='email-code';"
}

require_bool() {
    case "${1,,}" in
        true|false) ;;
        *) die "$2 必须是 true 或 false" ;;
    esac
}

require_number() {
    [[ "$1" =~ ^[0-9]+$ ]] || die "$2 必须是数字"
}

# 空值或模板占位哨兵 xxxxx 视为未填；只在显式启用配置或写入非空默认设置时拒绝。
require_real_value() {
    local value="$1" key="$2"
    if [[ -z "$value" || "$value" == "xxxxx" ]]; then
        die "$key 未填写或仍为占位值（xxxxx）"
    fi
}

notification_instance_sql() {
    local numeric_id="$1" instance_id="$2" plugin_id="$3" name="$4" enabled="$5" attributes="$6"
    local inst_sql plugin_sql name_sql
    inst_sql="$(sql_escape "$instance_id")"
    plugin_sql="$(sql_escape "$plugin_id")"
    name_sql="$(sql_escape "$name")"
    if [[ "$enabled" == "1" ]]; then
        local attrs_sql
        attrs_sql="$(sql_escape "$attributes")"
        printf "INSERT INTO notification_plugin_instance (id, notification_plugin_instance_id, notification_plugin_id, name, enabled, notification_plugin_attributes, create_time, update_time) VALUES (%s, '%s', '%s', '%s', 1, '%s', UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000) ON DUPLICATE KEY UPDATE notification_plugin_id='%s', name='%s', enabled=1, notification_plugin_attributes='%s', update_time=UNIX_TIMESTAMP()*1000;\n" \
            "$numeric_id" "$inst_sql" "$plugin_sql" "$name_sql" "$attrs_sql" "$plugin_sql" "$name_sql" "$attrs_sql"
    else
        printf "UPDATE notification_plugin_instance SET enabled=0, update_time=UNIX_TIMESTAMP()*1000 WHERE notification_plugin_instance_id='%s';\n" "$inst_sql"
    fi
}

notification_setting_sql() {
    local numeric_id="$1" key="$2" value="$3"
    [[ -n "$value" ]] || return 0
    local key_sql value_sql
    key_sql="$(sql_escape "$key")"
    value_sql="$(sql_escape "$value")"
    printf "INSERT INTO notification_setting (id, setting_key, setting_value, create_time, update_time) VALUES (%s, '%s', '%s', UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000) ON DUPLICATE KEY UPDATE setting_value='%s', update_time=UNIX_TIMESTAMP()*1000;\n" \
        "$numeric_id" "$key_sql" "$value_sql" "$value_sql"
}

# 构建 sample 通知源与默认设置 SQL（只校验与拼装，不写库）。
build_sample_notification_config_sql() {
    local sql=""
    [[ -n "$SAMPLE_NOTIFY_EMAIL_INSTANCE_ID" ]] || die "sample.notification.email.instance-id 不能为空"
    [[ -n "$SAMPLE_NOTIFY_SMS_INSTANCE_ID" ]] || die "sample.notification.sms.instance-id 不能为空"
    [[ -n "$SAMPLE_NOTIFY_SERVERCHAN_INSTANCE_ID" ]] || die "sample.notification.serverchan.instance-id 不能为空"

    if [[ "${SAMPLE_NOTIFY_EMAIL_ENABLED,,}" == "true" ]]; then
        require_real_value "$SAMPLE_NOTIFY_EMAIL_SMTP_HOST" "sample.notification.email.smtp-host"
        require_real_value "$SAMPLE_NOTIFY_EMAIL_FROM_ADDRESS" "sample.notification.email.from-address"
        if [[ -n "$SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME" || -n "$SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD" ]]; then
            [[ -n "$SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME" && -n "$SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD" ]] \
                || die "sample.notification.email 的 smtp-username 与 smtp-password 必须同时配置或同时留空"
            require_real_value "$SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME" "sample.notification.email.smtp-username"
            require_real_value "$SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD" "sample.notification.email.smtp-password"
        fi
        require_number "$SAMPLE_NOTIFY_EMAIL_SMTP_PORT" "sample.notification.email.smtp-port"
        require_number "$SAMPLE_NOTIFY_EMAIL_SMTP_TIMEOUT_MILLIS" "sample.notification.email.smtp-timeout-millis"
        require_bool "$SAMPLE_NOTIFY_EMAIL_SMTP_SSL" "sample.notification.email.smtp-ssl"
        require_bool "$SAMPLE_NOTIFY_EMAIL_SMTP_STARTTLS" "sample.notification.email.smtp-starttls"
        local email_json
        email_json="$(printf '{"smtpHost":"%s","smtpPort":%s,"smtpSsl":%s,"smtpStarttls":%s,"smtpUsername":"%s","smtpPassword":"%s","smtpTimeoutMillis":%s,"fromAddress":"%s","fromName":"%s"}' \
            "$(json_escape "$SAMPLE_NOTIFY_EMAIL_SMTP_HOST")" \
            "$SAMPLE_NOTIFY_EMAIL_SMTP_PORT" \
            "${SAMPLE_NOTIFY_EMAIL_SMTP_SSL,,}" \
            "${SAMPLE_NOTIFY_EMAIL_SMTP_STARTTLS,,}" \
            "$(json_escape "$SAMPLE_NOTIFY_EMAIL_SMTP_USERNAME")" \
            "$(json_escape "$SAMPLE_NOTIFY_EMAIL_SMTP_PASSWORD")" \
            "$SAMPLE_NOTIFY_EMAIL_SMTP_TIMEOUT_MILLIS" \
            "$(json_escape "$SAMPLE_NOTIFY_EMAIL_FROM_ADDRESS")" \
            "$(json_escape "$SAMPLE_NOTIFY_EMAIL_FROM_NAME")")"
        sql+="$(notification_instance_sql 100001 "$SAMPLE_NOTIFY_EMAIL_INSTANCE_ID" system_notify_email "$SAMPLE_NOTIFY_EMAIL_NAME" 1 "$email_json")"$'\n'
    else
        sql+="$(notification_instance_sql 100001 "$SAMPLE_NOTIFY_EMAIL_INSTANCE_ID" system_notify_email "$SAMPLE_NOTIFY_EMAIL_NAME" 0 "")"$'\n'
    fi

    if [[ "${SAMPLE_NOTIFY_SMS_ENABLED,,}" == "true" ]]; then
        [[ "$SAMPLE_NOTIFY_SMS_PROVIDER" == "mock" ]] || die "sample.notification.sms.provider 目前只支持 mock"
        [[ "$SAMPLE_NOTIFY_SMS_PHONE_REGION" == "CN" ]] || die "sample.notification.sms.phone-region 目前只支持 CN"
        local sms_json
        sms_json="$(printf '{"provider":"%s","phoneRegion":"%s"}' \
            "$(json_escape "$SAMPLE_NOTIFY_SMS_PROVIDER")" \
            "$(json_escape "$SAMPLE_NOTIFY_SMS_PHONE_REGION")")"
        sql+="$(notification_instance_sql 100002 "$SAMPLE_NOTIFY_SMS_INSTANCE_ID" system_notify_sms "$SAMPLE_NOTIFY_SMS_NAME" 1 "$sms_json")"$'\n'
    else
        sql+="$(notification_instance_sql 100002 "$SAMPLE_NOTIFY_SMS_INSTANCE_ID" system_notify_sms "$SAMPLE_NOTIFY_SMS_NAME" 0 "")"$'\n'
    fi

    if [[ "${SAMPLE_NOTIFY_SERVERCHAN_ENABLED,,}" == "true" ]]; then
        require_real_value "$SAMPLE_NOTIFY_SERVERCHAN_SEND_KEY" "sample.notification.serverchan.send-key"
        [[ "$SAMPLE_NOTIFY_SERVERCHAN_SEND_KEY" =~ ^scx-[0-9]+-[A-Za-z0-9]{24}$ ]] \
            || die "sample.notification.serverchan.send-key 格式不合法（应为 scx-<uid>-<24位base62>）"
        require_number "$SAMPLE_NOTIFY_SERVERCHAN_TIMEOUT_MILLIS" "sample.notification.serverchan.timeout-millis"
        local tags_json serverchan_json
        tags_json="$(json_string_array "$SAMPLE_NOTIFY_SERVERCHAN_TAGS")"
        serverchan_json="$(printf '{"sendKey":"%s","tags":%s,"timeoutMillis":%s}' \
            "$(json_escape "$SAMPLE_NOTIFY_SERVERCHAN_SEND_KEY")" \
            "$tags_json" \
            "$SAMPLE_NOTIFY_SERVERCHAN_TIMEOUT_MILLIS")"
        sql+="$(notification_instance_sql 100003 "$SAMPLE_NOTIFY_SERVERCHAN_INSTANCE_ID" system_notify_serverchan "$SAMPLE_NOTIFY_SERVERCHAN_NAME" 1 "$serverchan_json")"$'\n'
    else
        sql+="$(notification_instance_sql 100003 "$SAMPLE_NOTIFY_SERVERCHAN_INSTANCE_ID" system_notify_serverchan "$SAMPLE_NOTIFY_SERVERCHAN_NAME" 0 "")"$'\n'
    fi

    if [[ -n "$SAMPLE_NOTIFY_DEFAULT_USER_PLUGIN" ]]; then
        require_real_value "$SAMPLE_NOTIFY_DEFAULT_USER_PLUGIN" "sample.notification.default-user-plugin"
    fi
    if [[ -n "$SAMPLE_NOTIFY_DEFAULT_SYSTEM_PLUGIN" ]]; then
        require_real_value "$SAMPLE_NOTIFY_DEFAULT_SYSTEM_PLUGIN" "sample.notification.default-system-plugin"
    fi
    if [[ -n "$SAMPLE_NOTIFY_DEFAULT_SYSTEM_RECIPIENT" ]]; then
        require_real_value "$SAMPLE_NOTIFY_DEFAULT_SYSTEM_RECIPIENT" "sample.notification.default-system-recipient"
    fi
    sql+="$(notification_setting_sql 100001 default_user_notification_plugin_id "$SAMPLE_NOTIFY_DEFAULT_USER_PLUGIN")"$'\n'
    sql+="$(notification_setting_sql 100002 default_system_notification_plugin_id "$SAMPLE_NOTIFY_DEFAULT_SYSTEM_PLUGIN")"$'\n'
    sql+="$(notification_setting_sql 100003 default_system_notification_recipient "$SAMPLE_NOTIFY_DEFAULT_SYSTEM_RECIPIENT")"$'\n'

    SAMPLE_NOTIFICATION_CONFIG_SQL="$sql"
}

run_config_sql() {
    local sql="$1"
    [[ -n "${sql//[$'\n' ]/}" ]] || return 0
    local tmp
    tmp="$(mktemp "${TMPDIR:-/tmp}/identity-hub-config.XXXXXX")"
    printf '%s\n' "$sql" > "$tmp"
    run_sql_file "$DB_NAME" "$tmp"
    rm -f "$tmp"
}

# 邮箱验证码与通知源 SQL 均已完成校验与构建后才统一执行，失败时不留半套数据。
apply_sample_config() {
    run_config_sql "$SAMPLE_EMAIL_CONFIG_SQL"
    if [[ "${SAMPLE_EMAIL_ENABLED,,}" == "true" ]]; then
        log "sample email enabled: $SAMPLE_EMAIL_SMTP_HOST"
    else
        log "sample email disabled; disabling email-code source"
    fi
    run_config_sql "$SAMPLE_NOTIFICATION_CONFIG_SQL"
    if [[ -n "${SAMPLE_NOTIFICATION_CONFIG_SQL//[$'\n' ]/}" ]]; then
        log "sample notification sources applied"
    fi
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
RENDERED_SEED_SQL="$(mktemp "${TMPDIR:-/tmp}/identity-hub-seed.XXXXXX")"
render_base_seed_sql "$RENDERED_SEED_SQL"
run_sql_file "$DB_NAME" "$RENDERED_SEED_SQL"

if (( INCLUDE_SAMPLE )); then
    log "写入 sample 种子: $SAMPLE_SQL"
    run_sql_file "$DB_NAME" "$SAMPLE_SQL"
    # 先完成邮箱与通知配置的全部校验和 SQL 构建，再统一写库，避免失败留下半套数据。
    build_sample_email_config_sql
    build_sample_notification_config_sql
    apply_sample_config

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
