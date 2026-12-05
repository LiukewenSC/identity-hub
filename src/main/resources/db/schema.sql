-- 1. 登录态
CREATE TABLE IF NOT EXISTS login_state (
  login_state_id TEXT PRIMARY KEY,
  stage TEXT NOT NULL DEFAULT 'WAIT_STEP1_AUTHN',
  login_flow TEXT DEFAULT 'sso',
  application_id TEXT,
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
  auth_id TEXT NOT NULL,
  enterprise_auth_uuid TEXT NOT NULL,
  enterprise_auth_id TEXT NOT NULL,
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

-- 5. 本地用户账号
CREATE TABLE IF NOT EXISTS ud_account (
  uuid TEXT PRIMARY KEY,
  username TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  display_name TEXT,
  email TEXT,
  phone TEXT,
  enabled INTEGER DEFAULT 1,
  locked INTEGER DEFAULT 0,
  archived INTEGER DEFAULT 0
);

-- 6. OAuth2 应用配置
CREATE TABLE IF NOT EXISTS oauth_application (
  application_id TEXT PRIMARY KEY,
  application_name TEXT NOT NULL,
  client_id TEXT NOT NULL UNIQUE,
  client_secret TEXT NOT NULL,
  redirect_uri TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- 7. 认证源配置
CREATE TABLE IF NOT EXISTS enterprise_auth (
  enterprise_auth_uuid TEXT PRIMARY KEY,
  enterprise_auth_id TEXT NOT NULL UNIQUE,
  auth_id TEXT NOT NULL,
  name TEXT NOT NULL,
  auth_type TEXT NOT NULL DEFAULT 'INLINE',
  security_level INTEGER DEFAULT 5,
  enabled INTEGER DEFAULT 1,
  display_order INTEGER DEFAULT 0
);

-- 8. OIDC 一次性协议上下文
CREATE TABLE IF NOT EXISTS oidc_auth_context (
  trace_id TEXT PRIMARY KEY, -- 关联认证轨迹
  state TEXT NOT NULL UNIQUE, -- OIDC state，一次性定位回调
  nonce TEXT NOT NULL, -- ID Token nonce 校验值
  code_verifier TEXT NOT NULL, -- PKCE verifier，交换授权码时使用
  created_at INTEGER NOT NULL, -- 创建时间，epoch 秒
  expires_at INTEGER NOT NULL, -- 过期时间，epoch 秒
  FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_oidc_auth_context_expires_at
  ON oidc_auth_context(expires_at);

-- 9. 外部主体与本地账号的显式绑定
CREATE TABLE IF NOT EXISTS external_identity (
  id TEXT PRIMARY KEY, -- 绑定记录 ID
  auth_id TEXT NOT NULL, -- 认证插件 ID
  issuer TEXT NOT NULL, -- 外部身份提供方 issuer
  sub TEXT NOT NULL, -- 外部主体标识，OIDC 为 sub，SAML 为 NameID
  user_uuid TEXT NOT NULL, -- 本地账号 UUID
  created_at INTEGER NOT NULL, -- 创建时间，epoch 秒
  UNIQUE(auth_id, issuer, sub),
  FOREIGN KEY (user_uuid) REFERENCES ud_account(uuid)
);

CREATE INDEX IF NOT EXISTS idx_external_identity_user_uuid
  ON external_identity(user_uuid);

-- 10. 登录态的服务端浏览器绑定
CREATE TABLE IF NOT EXISTS login_state_binding (
  login_state_id TEXT PRIMARY KEY, -- 绑定登录态
  binding_token_hash TEXT NOT NULL, -- 浏览器绑定令牌的 SHA-256 哈希
  created_at INTEGER NOT NULL, -- 创建时间，epoch 秒
  expires_at INTEGER NOT NULL, -- 过期时间，epoch 秒
  FOREIGN KEY (login_state_id) REFERENCES login_state(login_state_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_login_state_binding_expires_at
  ON login_state_binding(expires_at);
