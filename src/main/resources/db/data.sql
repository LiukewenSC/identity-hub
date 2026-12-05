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

-- 认证源
INSERT OR IGNORE INTO enterprise_auth (enterprise_auth_uuid, enterprise_auth_id, auth_id, name, auth_type, security_level, enabled, display_order) VALUES
('auth_uuid_password', 'password', 'system_plugin_password', 'Password Login', 'INLINE', 5, 1, 1);

INSERT OR IGNORE INTO enterprise_auth (enterprise_auth_uuid, enterprise_auth_id, auth_id, name, auth_type, security_level, enabled, display_order) VALUES
('auth_uuid_oidc', 'oidc', 'system_plugin_oidc', 'OIDC Login', 'REDIRECT', 5, 1, 2);

-- 本地 IdP 管理员的显式外部身份绑定
INSERT OR IGNORE INTO external_identity (id, auth_id, issuer, sub, user_uuid, created_at) VALUES
('external_identity_idp_admin', 'system_plugin_oidc', 'http://localhost:9010', 'admin', 'usr_admin_001', strftime('%s','now'));
