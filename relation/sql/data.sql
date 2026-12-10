-- identity-hub 初始化种子：MySQL 8，固定 ID 使用 10000-99999 保留区段。
-- 每组种子由 seed_state 守卫，删除种子实例后重启不会复活。

-- 应用插件实例种子
INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, is_default, application_plugin_attributes, create_time, update_time)
SELECT 10001, 'demo-app', 'oauth2', 'demo_app', 'Demo SP Application', 1, 1,
  '{"clientSecret":"demo_secret","redirectUris":["/sp/callback"],"scopes":["openid"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, is_default, application_plugin_attributes, create_time, update_time)
SELECT 10002, 'demo-app-b', 'oauth2', 'demo_app_b', 'Demo SP Application B', 1, 0,
  '{"clientSecret":"demo_secret_b","redirectUris":["/sp-b/callback"],"scopes":["openid"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, is_default, application_plugin_attributes, create_time, update_time)
SELECT 10003, 'identity-hub-oidc-demo', 'oidc', 'identity-hub-oidc-demo',
  'Identity Hub OIDC Sample', 1, 0,
  '{"clientSecret":"identity-hub-oidc-secret","redirectUris":["http://localhost:8080/login/oauth2/code/identity-hub-oidc"],"scopes":["openid","profile","email"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, is_default, application_plugin_attributes, create_time, update_time)
SELECT 10004, 'identity-hub-oauth2-demo', 'oauth2', 'identity-hub-oauth2-demo',
  'Identity Hub OAuth2 Sample', 1, 0,
  '{"clientSecret":"identity-hub-oauth2-secret","redirectUris":["http://localhost:8080/login/oauth2/code/identity-hub-oauth2"],"scopes":["read"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 90001, 'application-plugin-instances-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

-- SAML 应用种子
INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, is_default, application_plugin_attributes, create_time, update_time)
SELECT 10005, 'identity-hub-saml-demo', 'saml', 'identity-hub-saml-sp',
  'Identity Hub SAML Sample', 1, 0,
  '{"acsUrl":"http://localhost:8080/login/saml2/sso/identity-hub-saml","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","nameIdAttribute":"username"}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-saml-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 90002, 'application-plugin-instances-saml-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-saml-v1');

-- 认证源实例种子
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 20001, 'password', 'system_plugin_password', 'Password Login', 5, 1, 1,
  '{}', 'username', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 20002, 'oidc', 'system_plugin_oidc', 'OIDC Login', 5, 1, 2,
  '{"issuer":"http://localhost:9010","clientId":"login-plugins-demo","clientSecret":"local-dev-secret","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback","scopes":["openid","profile","email"]}',
  'username', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

-- 邮箱验证码实例：QQ SMTP 授权码为本地联调临时凭据，生产前必须轮换。
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 20003, 'email-code', 'system_plugin_email_code', 'Email Code Login', 5, 1, 3,
  '{"deliveryMode":"own","smtpHost":"smtp.qq.com","smtpPort":465,"smtpSsl":true,"smtpStarttls":false,"smtpUsername":"kewen@example.com","smtpPassword":"xxxxx","smtpTimeoutMillis":5000,"fromAddress":"kewen@example.com","fromName":"Identity Hub","subject":"Identity Hub login code","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"maxAttempts":5}',
  'email', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 20004, 'saml', 'system_plugin_saml', 'SAML Login', 5, 1, 4,
  '{"idpEntityId":"idp-demo3","idpSsoUrl":"http://localhost:9010/saml/sso","spEntityId":"identity-hub-sp","acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback","idpCertificate":"MIIC3DCCAcSgAwIBAgIGAaJMiTQJMA0GCSqGSIb3DQEBCwUAMC8xEjAQBgNVBAMMCWlkcC1kZW1vMzEMMAoGA1UECgwDSURQMQswCQYDVQQGEwJDTjAeFw0yNjEyMDYxODA2MjlaFw0yNzEyMDYxODA2MjlaMC8xEjAQBgNVBAMMCWlkcC1kZW1vMzEMMAoGA1UECgwDSURQMQswCQYDVQQGEwJDTjCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAM7sy6R8bpmufpN28V8i3O7gkbM3IWp5BehzfVq+zxZKtC+jftVLL+9JNll0lSue36Ie6M0pvi2nkZtyox0yWsPekKqNkm95mShyTP7l27ZhW3yHUhnRXvZlSsrV/Sym1lKhBP8f4BAAI63bBc+7wW7OF5EqBvixtaK15REQ7aZIwzBKlHwUF2/RwhaykfXVvcp06Y+ICayytRyCFXVUbwjw9MIF5VH5l222U6BeYTq7C06MLfW8f8EjfCfNLCOAiMrU3+bFyPzSaIxPvtTOuhEXXW0NCXOBLyXaDSIo9EWpJnfMdo0PCFJO4u6EGfIND6qE3vZpHdUiQmbvCr74g68CAwEAATANBgkqhkiG9w0BAQsFAAOCAQEAIKkmy354xqKjrVmnVAfUVtm6EAGIg++DRD1T0bJZybsmFhyuRM+JPNczeZRPYxQ+G5xSNz+qRJ9LAcWzaqfDySoYm4XW2VkhkdhOj7mgSnfQpxPuyla5+VU2znfb49g6OX8F7N02/nM2v/61ezx2xFVxVlFqr99mTQ3QBOXu+d6OgdOlULZby0t2UQPL8LmkgIIC2HFQV8dUUM+281QbJSBoEcim1vvGSzJtpg9n7iKuMBC+pRGULZcWG9GYvp4fnoT69GSjbhbjMT4FJ7+ZJy/4W6jAuhdWVnIhadItLkGrDNXZFhxp2B4i1g5t3lFjoh9p94knN/GSAD1nlrS6wQ==","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","displayNameAttribute":"displayName"}',
  'username', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

-- 短信验证码默认实例
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 20005, 'sms-code', 'system_plugin_sms_code', 'SMS Code Login', 5, 1, 5,
  '{"deliveryMode":"own","provider":"mock","phoneRegion":"CN","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"phoneResendIntervalSeconds":60,"maxPerPhonePerDay":5,"dailySendLimit":50,"maxAttempts":5,"messageTemplate":"Your login verification code is {code}. It expires in {minutes} minutes."}',
  'phone', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sms-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 90003, 'auth-instances-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 90004, 'auth-instances-sms-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sms-v1');

-- 根部门：id=0 是唯一例外，parent_id=NULL
INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 0, 'ROOT', '根组织', NULL, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM ud_dept WHERE id = 0);

-- 演示部门
INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 50001, 'D001', '研发部', 0, 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 50002, 'D002', '运维部', 0, 2, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 50003, 'D003', '财务部', 0, 3, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

-- 演示用户：admin/admin123、user1/password1、kewen/kewen123
INSERT IGNORE INTO ud_user
  (id, employee_no, username, name, nick_name, email, phone, gender,
   enabled, locked, archived, create_time, update_time)
SELECT 30001, 'E0001', 'admin', 'Administrator', 'Admin',
  'admin@example.com', '13800000001', 1, 1, 0, 0,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user
  (id, employee_no, username, name, nick_name, email, phone, gender,
   enabled, locked, archived, create_time, update_time)
SELECT 30002, 'E0002', 'user1', 'Test User One', 'User One',
  'user1@example.com', '13800000002', 1, 1, 0, 0,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user
  (id, employee_no, username, name, nick_name, email, phone, gender,
   enabled, locked, archived, create_time, update_time)
SELECT 30003, 'E0003', 'kewen', 'Kewen', 'Kewen',
  'kewen@example.com', '13900000003', 1, 1, 0, 0,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

-- 演示凭据
INSERT IGNORE INTO ud_user_credential
  (id, user_id, password, enabled, create_time, update_time)
SELECT 40001, 30001, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_credential
  (id, user_id, password, enabled, create_time, update_time)
SELECT 40002, 30002, '{bcrypt}$2a$10$/JRtNkL3SVcnDNgOTd/r7endF7sdfWckD56SM7h1p7DGMEKNVhsMi', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_credential
  (id, user_id, password, enabled, create_time, update_time)
SELECT 40003, 30003, '{bcrypt}$2a$10$vegEdTWFUGLaZzSXXYaiZe6WAXH4NRdFcrxZXV1qATv8PABxO.9Pe', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

-- 用户部门关系
INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 60001, 30001, 0, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 60002, 30002, 50001, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 60003, 30003, 50001, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 60004, 30003, 50002, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 90005, 'user-directory-seed-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

-- 内置权限系统：identity-hub 管理端自身使用；内置系统不可删除，缺失时启动重建
INSERT IGNORE INTO authz_permission_system
  (id, code, name, description, builtin, enabled, create_time, update_time)
SELECT 70001, 'identity-hub', '内置权限系统', 'identity-hub 管理端自身使用的权限系统', 1, 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM authz_permission_system WHERE code = 'identity-hub');
