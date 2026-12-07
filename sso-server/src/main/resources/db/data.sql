-- 演示应用
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_001', 'Demo SP Application', 'demo_app', 'demo_secret', '/sp/callback', strftime('%s','now'));

-- 第二个演示应用（用于 SSO 测试）
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_002', 'Demo SP Application B', 'demo_app_b', 'demo_secret_b', '/sp-b/callback', strftime('%s','now'));

-- 认证源实例：只播一次；删除种子实例后，重启不会被 data.sql 复活
INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
SELECT
  'auth_uuid_password', 'password', 'system_plugin_password', 'Password Login', 5, 1, 1, '{}', 'username'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
SELECT
  'auth_uuid_oidc', 'oidc', 'system_plugin_oidc', 'OIDC Login', 5, 1, 2,
  '{"issuer":"http://localhost:9010","clientId":"login-plugins-demo","clientSecret":"local-dev-secret","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback","scopes":["openid","profile","email"]}',
  'username'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

-- 邮箱验证码实例：SMTP 配置与其他认证源一样存放在 auth_plugin_attributes。
-- 当前为本地联调用的 QQ SMTP 临时授权码，测试完成后必须轮换并更新该种子或管理端配置。
INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
SELECT
  'auth_uuid_email_code', 'email-code', 'system_plugin_email_code', 'Email Code Login', 5, 1, 3,
  '{"smtpHost":"smtp.qq.com","smtpPort":465,"smtpSsl":true,"smtpStarttls":false,"smtpUsername":"kewen@example.com","smtpPassword":"xxxxx","smtpTimeoutMillis":5000,"fromAddress":"kewen@example.com","fromName":"Identity Hub","subject":"Identity Hub login code","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"maxAttempts":5}',
  'email'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

-- SAML 默认实例：对接本地 kw-idp-simple 的 identity-hub-sp 应用（application.id=6）。
-- 证书为 IdP 公开签名证书，不包含私钥；证书轮换后通过管理端或 saml-live-e2e 脚本更新。
INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
SELECT
  'auth_uuid_saml', 'saml', 'system_plugin_saml', 'SAML Login', 5, 1, 4,
  '{"idpEntityId":"idp-demo3","idpSsoUrl":"http://localhost:9010/saml/sso","spEntityId":"identity-hub-sp","acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback","idpCertificate":"MIIC3DCCAcSgAwIBAgIGAaJMiTQJMA0GCSqGSIb3DQEBCwUAMC8xEjAQBgNVBAMMCWlkcC1kZW1vMzEMMAoGA1UECgwDSURQMQswCQYDVQQGEwJDTjAeFw0yNjEyMDYxODA2MjlaFw0yNzEyMDYxODA2MjlaMC8xEjAQBgNVBAMMCWlkcC1kZW1vMzEMMAoGA1UECgwDSURQMQswCQYDVQQGEwJDTjCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAM7sy6R8bpmufpN28V8i3O7gkbM3IWp5BehzfVq+zxZKtC+jftVLL+9JNll0lSue36Ie6M0pvi2nkZtyox0yWsPekKqNkm95mShyTP7l27ZhW3yHUhnRXvZlSsrV/Sym1lKhBP8f4BAAI63bBc+7wW7OF5EqBvixtaK15REQ7aZIwzBKlHwUF2/RwhaykfXVvcp06Y+ICayytRyCFXVUbwjw9MIF5VH5l222U6BeYTq7C06MLfW8f8EjfCfNLCOAiMrU3+bFyPzSaIxPvtTOuhEXXW0NCXOBLyXaDSIo9EWpJnfMdo0PCFJO4u6EGfIND6qE3vZpHdUiQmbvCr74g68CAwEAATANBgkqhkiG9w0BAQsFAAOCAQEAIKkmy354xqKjrVmnVAfUVtm6EAGIg++DRD1T0bJZybsmFhyuRM+JPNczeZRPYxQ+G5xSNz+qRJ9LAcWzaqfDySoYm4XW2VkhkdhOj7mgSnfQpxPuyla5+VU2znfb49g6OX8F7N02/nM2v/61ezx2xFVxVlFqr99mTQ3QBOXu+d6OgdOlULZby0t2UQPL8LmkgIIC2HFQV8dUUM+281QbJSBoEcim1vvGSzJtpg9n7iKuMBC+pRGULZcWG9GYvp4fnoT69GSjbhbjMT4FJ7+ZJy/4W6jAuhdWVnIhadItLkGrDNXZFhxp2B4i1g5t3lFjoh9p94knN/GSAD1nlrS6wQ==","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","displayNameAttribute":"displayName"}',
  'username'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

-- 短信验证码默认实例：使用独立 seed key，已有数据库也能插入；删除后重启不复活。
INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
SELECT
  'auth_uuid_sms_code', 'sms-code', 'system_plugin_sms_code', 'SMS Code Login', 5, 1, 5,
  '{"provider":"mock","phoneRegion":"CN","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"phoneResendIntervalSeconds":60,"maxPerPhonePerDay":5,"dailySendLimit":50,"maxAttempts":5,"messageTemplate":"Your login verification code is {code}. It expires in {minutes} minutes."}',
  'phone'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sms-v1');

INSERT OR IGNORE INTO seed_state (seed_key, applied_at)
VALUES ('auth-instances-v1', strftime('%s','now'));

INSERT OR IGNORE INTO seed_state (seed_key, applied_at)
VALUES ('auth-instances-sms-v1', strftime('%s','now'));
