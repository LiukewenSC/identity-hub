-- Demo application
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_001', 'Demo SP Application', 'demo_app', 'demo_secret', '/sp/callback', strftime('%s','now'));

-- Second demo application (for SSO testing)
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_002', 'Demo SP Application B', 'demo_app_b', 'demo_secret_b', '/sp-b/callback', strftime('%s','now'));

-- Test users (placeholder hashes - DataInitializer will overwrite with correct BCrypt hashes on startup)
-- admin/admin123
INSERT OR IGNORE INTO ud_account (uuid, username, password_hash, display_name, email, phone) VALUES
('usr_admin_001', 'admin', 'PLACEHOLDER_HASH', 'Administrator', 'admin@example.com', '13800000001');
-- user1/password1
INSERT OR IGNORE INTO ud_account (uuid, username, password_hash, display_name, email, phone) VALUES
('usr_user1_001', 'user1', 'PLACEHOLDER_HASH', 'Test User One', 'user1@example.com', '13800000002');

-- Authentication sources
INSERT OR IGNORE INTO enterprise_auth (enterprise_auth_uuid, enterprise_auth_id, auth_id, name, auth_type, security_level, enabled, display_order) VALUES
('auth_uuid_password', 'password', 'system_plugin_password', 'Password Login', 'INLINE', 5, 1, 1);

INSERT OR IGNORE INTO enterprise_auth (enterprise_auth_uuid, enterprise_auth_id, auth_id, name, auth_type, security_level, enabled, display_order) VALUES
('auth_uuid_mock_oidc', 'mock_oidc', 'system_plugin_mock_oidc', 'Mock OIDC Login', 'REDIRECT', 5, 1, 2);
