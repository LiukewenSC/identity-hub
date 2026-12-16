-- identity-hub 演示种子：仅在初始化脚本显式传入 --include-sample 时执行。
-- 与 base data.sql 共用表时按表从 100001 开始顺序分配；基础段从 10001 起，两段互不复用；根部门 id=0 仍为唯一例外。
-- 每组种子由独立 seed_state 守卫，重复执行不会产生重复行。

-- 演示部门：研发部、运维部、财务部。
INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 100001, 'D001', '研发部', 0, 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_dept WHERE id = 0)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 100002, 'D002', '运维部', 0, 2, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_dept WHERE id = 0)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 100003, 'D003', '财务部', 0, 3, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_dept WHERE id = 0)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

-- 演示用户：user1/password1、kewen/kewen123；admin 由基础种子提供。
INSERT IGNORE INTO ud_user
  (id, employee_no, username, name, nick_name, email, phone, gender,
   enabled, locked, archived, create_time, update_time)
SELECT 100001, 'E0002', 'user1', 'Test User One', 'User One',
  'user1@example.com', '13800000002', 1, 1, 0, 0,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_user
  (id, employee_no, username, name, nick_name, email, phone, gender,
   enabled, locked, archived, create_time, update_time)
SELECT 100002, 'E0003', 'kewen', 'Kewen', 'Kewen',
  'kewen@example.com', '13900000003', 1, 1, 0, 0,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_user_credential
  (id, user_id, password, enabled, create_time, update_time)
SELECT 100001, 100001, '{bcrypt}$2a$10$/JRtNkL3SVcnDNgOTd/r7endF7sdfWckD56SM7h1p7DGMEKNVhsMi', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_user WHERE id = 100001)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_user_credential
  (id, user_id, password, enabled, create_time, update_time)
SELECT 100002, 100002, '{bcrypt}$2a$10$vegEdTWFUGLaZzSXXYaiZe6WAXH4NRdFcrxZXV1qATv8PABxO.9Pe', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_user WHERE id = 100002)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

-- 用户部门关系：user1 主部门研发部；kewen 主部门研发部、兼职运维部；admin 主部门根部门由基础种子提供。
INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 100001, 100001, 100001, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_user WHERE id = 100001)
  AND EXISTS (SELECT 1 FROM ud_dept WHERE id = 100001)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 100002, 100002, 100001, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_user WHERE id = 100002)
  AND EXISTS (SELECT 1 FROM ud_dept WHERE id = 100001)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 100003, 100002, 100002, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_user WHERE id = 100002)
  AND EXISTS (SELECT 1 FROM ud_dept WHERE id = 100002)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100001, 'user-directory-sample-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-sample-v1');

-- 演示认证源：OIDC、邮箱验证码、SAML、短信验证码；password 由基础种子提供。
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 100001, 'oidc', 'system_plugin_oidc', 'OIDC认证源示例', 5, 1, 2,
  '{"issuer":"http://localhost:9010","clientId":"login-plugins-demo","clientSecret":"fe6a7ec988284be6b423d653dc57290187f324d9146d4f74930ac37eb6892ede","redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback","scopes":["openid","profile","email"]}',
  'username', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v1');

INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 100002, 'email-code', 'system_plugin_email_code', 'QQ邮箱认证源示例', 5, 0, 3,
  '{"deliveryMode":"own","smtpHost":"","smtpPort":465,"smtpSsl":true,"smtpStarttls":false,"smtpUsername":"","smtpPassword":"","smtpTimeoutMillis":5000,"fromAddress":"","fromName":"Identity Hub","subject":"Identity Hub login code","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"maxAttempts":5}',
  'email', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v1');

INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 100003, 'saml', 'system_plugin_saml', 'SAML认证源示例', 5, 1, 4,
  '{"idpEntityId":"idp-demo3","idpSsoUrl":"http://localhost:9010/saml/sso","spEntityId":"identity-hub-sp","acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback","idpCertificate":"MIIC3DCCAcSgAwIBAgIGAaJMiTQJMA0GCSqGSIb3DQEBCwUAMC8xEjAQBgNVBAMMCWlkcC1kZW1vMzEMMAoGA1UECgwDSURQMQswCQYDVQQGEwJDTjAeFw0yNjEyMDYxODA2MjlaFw0yNzEyMDYxODA2MjlaMC8xEjAQBgNVBAMMCWlkcC1kZW1vMzEMMAoGA1UECgwDSURQMQswCQYDVQQGEwJDTjCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAM7sy6R8bpmufpN28V8i3O7gkbM3IWp5BehzfVq+zxZKtC+jftVLL+9JNll0lSue36Ie6M0pvi2nkZtyox0yWsPekKqNkm95mShyTP7l27ZhW3yHUhnRXvZlSsrV/Sym1lKhBP8f4BAAI63bBc+7wW7OF5EqBvixtaK15REQ7aZIwzBKlHwUF2/RwhaykfXVvcp06Y+ICayytRyCFXVUbwjw9MIF5VH5l222U6BeYTq7C06MLfW8f8EjfCfNLCOAiMrU3+bFyPzSaIxPvtTOuhEXXW0NCXOBLyXaDSIo9EWpJnfMdo0PCFJO4u6EGfIND6qE3vZpHdUiQmbvCr74g68CAwEAATANBgkqhkiG9w0BAQsFAAOCAQEAIKkmy354xqKjrVmnVAfUVtm6EAGIg++DRD1T0bJZybsmFhyuRM+JPNczeZRPYxQ+G5xSNz+qRJ9LAcWzaqfDySoYm4XW2VkhkdhOj7mgSnfQpxPuyla5+VU2znfb49g6OX8F7N02/nM2v/61ezx2xFVxVlFqr99mTQ3QBOXu+d6OgdOlULZby0t2UQPL8LmkgIIC2HFQV8dUUM+281QbJSBoEcim1vvGSzJtpg9n7iKuMBC+pRGULZcWG9GYvp4fnoT69GSjbhbjMT4FJ7+ZJy/4W6jAuhdWVnIhadItLkGrDNXZFhxp2B4i1g5t3lFjoh9p94knN/GSAD1nlrS6wQ==","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","displayNameAttribute":"displayName"}',
  'username', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v1');

INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 100004, 'sms-code', 'system_plugin_sms_code', '短信认证源示例（本地MOCK）', 5, 1, 5,
  '{"deliveryMode":"own","provider":"mock","phoneRegion":"CN","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"phoneResendIntervalSeconds":60,"maxPerPhonePerDay":5,"dailySendLimit":50,"maxAttempts":5,"messageTemplate":"Your login verification code is {code}. It expires in {minutes} minutes."}',
  'phone', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100002, 'auth-instances-sample-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v1');

-- 演示认证源（追加）：邮箱验证码复用邮件通知源，与上方独立 SMTP 的 email-code 并存；其余参数与 email-code 一致。
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 100005, 'email-code-notification', 'system_plugin_email_code', '邮箱认证源（复用通知源）', 5, 1, 6,
  '{"deliveryMode":"notification","subject":"Identity Hub login code","codeLength":6,"codeTtlSeconds":300,"resendIntervalSeconds":60,"maxAttempts":5}',
  'email', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v2');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100006, 'auth-instances-sample-v2', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sample-v2');

-- 演示应用实例：与 login-boot-sample 的 OAuth2/OIDC/SAML registration 对齐。
INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 100001, 'identity-hub-oidc-demo', 'oidc', 'identity-hub-oidc-demo',
  'OIDC应用示例', 1,
  '{"clientSecret":"identity-hub-oidc-secret","redirectUris":["http://localhost:8081/login/oauth2/code/identity-hub-oidc"],"postLogoutRedirectUris":["/"],"scopes":["openid","profile","email"],"signInUrl":"http://localhost:8081/oauth2/authorization/identity-hub-oidc"}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 100002, 'identity-hub-oauth2-demo', 'oauth2', 'identity-hub-oauth2-demo',
  'OAuth2应用示例', 1,
  '{"clientSecret":"identity-hub-oauth2-secret","redirectUris":["http://localhost:8081/login/oauth2/code/identity-hub-oauth2"],"scopes":["read","profile"],"signInUrl":"http://localhost:8081/oauth2/authorization/identity-hub-oauth2"}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 100003, 'identity-hub-saml-demo', 'saml', 'identity-hub-saml-sp',
  'SAML应用示例', 1,
  '{"acsUrl":"http://localhost:8081/login/saml2/sso/identity-hub-saml","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","nameIdAttribute":"username"}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100003, 'applications-sample-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v1');

-- 门户启动地址一次性回填：存量库的已插入演示实例补登记 signInUrl，新库 INSERT 已含同值、此处幂等。
UPDATE application_plugin_instance
SET application_plugin_attributes = JSON_SET(application_plugin_attributes, '$.signInUrl', 'http://localhost:8081/oauth2/authorization/identity-hub-oidc'),
    update_time = UNIX_TIMESTAMP() * 1000
WHERE application_plugin_instance_id = 'identity-hub-oidc-demo'
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v2');

UPDATE application_plugin_instance
SET application_plugin_attributes = JSON_SET(application_plugin_attributes, '$.signInUrl', 'http://localhost:8081/oauth2/authorization/identity-hub-oauth2'),
    update_time = UNIX_TIMESTAMP() * 1000
WHERE application_plugin_instance_id = 'identity-hub-oauth2-demo'
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v2');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100005, 'applications-sample-v2', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v2');

-- OAuth2 演示应用 scope 对齐：SP 以 preferred_username 为用户名属性，该声明须由 profile 授予，
-- 故允许清单补 profile（保留原 read）；存量库一次性回填，新库 INSERT 已含同值、此处幂等。
UPDATE application_plugin_instance
SET application_plugin_attributes = JSON_SET(application_plugin_attributes, '$.scopes', CAST('["read","profile"]' AS JSON)),
    update_time = UNIX_TIMESTAMP() * 1000
WHERE application_plugin_instance_id = 'identity-hub-oauth2-demo'
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v3');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100007, 'applications-sample-v3', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'applications-sample-v3');

-- 演示应用准入：admin（E0001）与 user1（E0002）可访问三个演示应用。
INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 100001, 'identity-hub-oidc-demo', 'USER:E0001',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-oidc-demo')
  AND EXISTS (SELECT 1 FROM ud_user WHERE employee_no = 'E0001')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');

INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 100002, 'identity-hub-oidc-demo', 'USER:E0002',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-oidc-demo')
  AND EXISTS (SELECT 1 FROM ud_user WHERE employee_no = 'E0002')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');

INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 100003, 'identity-hub-oauth2-demo', 'USER:E0001',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-oauth2-demo')
  AND EXISTS (SELECT 1 FROM ud_user WHERE employee_no = 'E0001')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');

INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 100004, 'identity-hub-oauth2-demo', 'USER:E0002',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-oauth2-demo')
  AND EXISTS (SELECT 1 FROM ud_user WHERE employee_no = 'E0002')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');

INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 100005, 'identity-hub-saml-demo', 'USER:E0001',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-saml-demo')
  AND EXISTS (SELECT 1 FROM ud_user WHERE employee_no = 'E0001')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');

INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 100006, 'identity-hub-saml-demo', 'USER:E0002',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-saml-demo')
  AND EXISTS (SELECT 1 FROM ud_user WHERE employee_no = 'E0002')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 100004, 'app-access-sample-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'app-access-sample-v1');
