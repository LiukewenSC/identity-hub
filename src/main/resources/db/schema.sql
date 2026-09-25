-- 1. login_state (login flow state)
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

-- 2. auth_trace (one-time auth credential)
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

-- 3. login_session (login session)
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

-- 4. oauth_code (one-time authorization code)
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

-- 5. ud_account (user directory)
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

-- 6. oauth_application (SP application config)
CREATE TABLE IF NOT EXISTS oauth_application (
  application_id TEXT PRIMARY KEY,
  application_name TEXT NOT NULL,
  client_id TEXT NOT NULL UNIQUE,
  client_secret TEXT NOT NULL,
  redirect_uri TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- 7. enterprise_auth (authentication source config)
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
