-- 演示应用
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_001', 'Demo SP Application', 'demo_app', 'demo_secret', '/sp/callback', strftime('%s','now'));

-- 第二个演示应用（用于 SSO 测试）
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_002', 'Demo SP Application B', 'demo_app_b', 'demo_secret_b', '/sp-b/callback', strftime('%s','now'));

-- 测试账号（占位哈希，DataInitializer 启动时会写入正确的 BCrypt 哈希）
-- admin/admin123
INSERT OR IGNORE INTO ud_account (uuid, username, password_hash, display_name, email, phone) VALUES
('usr_admin_001', 'admin', 'PLACEHOLDER_HASH', 'Administrator', 'admin@example.com', '13800000001');
-- user1/password1
INSERT OR IGNORE INTO ud_account (uuid, username, password_hash, display_name, email, phone) VALUES
('usr_user1_001', 'user1', 'PLACEHOLDER_HASH', 'Test User One', 'user1@example.com', '13800000002');

-- 认证源实例
INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
VALUES
  ('auth_uuid_password', 'password', 'system_plugin_password', 'Password Login', 5, 1, 1, '{}', 'username');

INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
VALUES
  ('auth_uuid_oidc', 'oidc', 'system_plugin_oidc', 'OIDC Login', 5, 1, 2,
   '{"issuer":"http://localhost:9010","clientId":"login-plugins-demo","clientSecret":"","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback","scopes":["openid","profile","email"]}',
   'username');
