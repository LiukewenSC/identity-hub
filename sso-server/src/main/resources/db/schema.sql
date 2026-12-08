-- 1. 应用插件实例注册表：application_plugin_instance_id 为宿主业务标识，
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

-- 2. 认证源实例配置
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

-- 3. 一次性种子标记：记录已执行过的演示数据种子
CREATE TABLE IF NOT EXISTS seed_state (
  seed_key TEXT PRIMARY KEY,
  applied_at INTEGER NOT NULL
);

-- 4. 通知源实例配置：同一插件最多一个启用实例；创建后默认禁用。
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

-- 5. 通知全局设置：保存用户/系统默认通知插件标识和系统通知收件人。
CREATE TABLE IF NOT EXISTS notification_setting (
  setting_key TEXT PRIMARY KEY,
  setting_value TEXT
);
