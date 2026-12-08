-- 1. 登录态
CREATE TABLE IF NOT EXISTS login_state (
  login_state_id TEXT PRIMARY KEY,
  stage TEXT NOT NULL DEFAULT 'WAIT_STEP1_AUTHN',
  login_flow TEXT DEFAULT 'sso',
  application_plugin_instance_id TEXT,
  application_name TEXT,
  bind_session_id TEXT,
  ud_account_uuid TEXT,
  require_step1_authns TEXT,
  step1_authn_source_uuid TEXT,
  require_2fa INTEGER DEFAULT 0,
  require_step2_authns TEXT,
  step2_authn_source_uuid TEXT,
  require_set_password INTEGER DEFAULT 0,
  require_set_password_reason TEXT,
  sp_code_payload TEXT,
  check_application_permission INTEGER DEFAULT 1,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

-- 2. 一次性认证轨迹
CREATE TABLE IF NOT EXISTS auth_trace (
  trace_id TEXT PRIMARY KEY,
  authentication_plugin_id TEXT NOT NULL,
  authentication_plugin_instance_uuid TEXT NOT NULL,
  authentication_plugin_instance_id TEXT NOT NULL,
  login_state_id TEXT NOT NULL,
  redirect_uri TEXT,
  status TEXT NOT NULL DEFAULT 'PENDING',
  username TEXT,
  display_name TEXT,
  open_id TEXT,
  user_uuid TEXT,
  auth_success INTEGER DEFAULT 0,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

-- 3. 登录会话
CREATE TABLE IF NOT EXISTS login_session (
  session_id TEXT PRIMARY KEY,
  ud_account_uuid TEXT NOT NULL,
  username TEXT,
  finish_auth_ids TEXT,
  security_level INTEGER DEFAULT 5,
  first_login_ip TEXT,
  last_login_ip TEXT,
  first_login_time INTEGER,
  last_login_time INTEGER,
  touch_time INTEGER,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

-- 4. 一次性 OAuth2 授权码
CREATE TABLE IF NOT EXISTS oauth_code (
  code TEXT PRIMARY KEY,
  client_id TEXT NOT NULL,
  ud_account_uuid TEXT NOT NULL,
  redirect_uri TEXT NOT NULL,
  state TEXT,
  session_id TEXT,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

-- 5. 应用插件实例注册表：application_plugin_instance_id 为宿主业务标识，
-- application_plugin_instance_key 为协议侧标识（OAuth2/OIDC 的 client_id、
-- SAML 的 entityID），application_plugin_attributes 由对应应用插件解释，
-- 宿主不解析协议字段。
CREATE TABLE IF NOT EXISTS application_plugin_instance (
  application_plugin_instance_uuid TEXT PRIMARY KEY,
  application_plugin_instance_id TEXT NOT NULL UNIQUE,
  application_plugin_id TEXT NOT NULL,
  application_plugin_instance_key TEXT NOT NULL,
  name TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1,
  is_default INTEGER NOT NULL DEFAULT 0,
  application_plugin_attributes TEXT NOT NULL DEFAULT '{}',
  UNIQUE (application_plugin_id, application_plugin_instance_key)
);

CREATE UNIQUE INDEX IF NOT EXISTS ux_application_plugin_instance_default
  ON application_plugin_instance(is_default)
  WHERE is_default = 1;

-- 6. 认证源实例配置
CREATE TABLE IF NOT EXISTS authentication_plugin_instance (
  authentication_plugin_instance_uuid TEXT PRIMARY KEY,
  authentication_plugin_instance_id TEXT NOT NULL UNIQUE,
  authentication_plugin_id TEXT NOT NULL,
  name TEXT NOT NULL,
  security_level INTEGER DEFAULT 5,
  enabled INTEGER DEFAULT 1,
  display_order INTEGER DEFAULT 0,
  auth_plugin_attributes TEXT NOT NULL DEFAULT '{}',
  user_field_mapping TEXT NOT NULL DEFAULT 'username'
);

-- 7. 一次性种子标记：记录已执行过的演示数据种子
CREATE TABLE IF NOT EXISTS seed_state (
  seed_key TEXT PRIMARY KEY,
  applied_at INTEGER NOT NULL
);

-- 8. 登录态的服务端浏览器绑定
CREATE TABLE IF NOT EXISTS login_state_binding (
  login_state_id TEXT PRIMARY KEY, -- 绑定登录态
  binding_token_hash TEXT NOT NULL, -- 浏览器绑定令牌的 SHA-256 哈希
  created_at INTEGER NOT NULL, -- 创建时间，epoch 秒
  expires_at INTEGER NOT NULL, -- 过期时间，epoch 秒
  FOREIGN KEY (login_state_id) REFERENCES login_state(login_state_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_login_state_binding_expires_at
  ON login_state_binding(expires_at);

-- 9. 通知源实例配置：同一插件最多一个启用实例；创建后默认禁用。
CREATE TABLE IF NOT EXISTS notification_plugin_instance (
  notification_plugin_instance_uuid TEXT PRIMARY KEY,
  notification_plugin_instance_id TEXT NOT NULL UNIQUE,
  notification_plugin_id TEXT NOT NULL,
  name TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 0,
  notification_plugin_attributes TEXT NOT NULL DEFAULT '{}'
);

CREATE UNIQUE INDEX IF NOT EXISTS ux_notification_plugin_instance_enabled
  ON notification_plugin_instance(notification_plugin_id)
  WHERE enabled = 1;

-- 10. 通知全局设置：保存用户/系统默认通知插件标识和系统通知收件人。
CREATE TABLE IF NOT EXISTS notification_setting (
  setting_key TEXT PRIMARY KEY,
  setting_value TEXT
);
