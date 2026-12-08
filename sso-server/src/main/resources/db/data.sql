-- 应用插件实例种子：只播一次；删除种子实例后，重启不会被 data.sql 复活。
-- application_plugin_instance_key 是协议侧标识：OAuth2/OIDC 为 client_id，
-- 未来 SAML 为 entityID；客户端密钥与回调地址仍存放在插件私有 attributes。
INSERT OR IGNORE INTO application_plugin_instance
  (application_plugin_instance_uuid, application_plugin_instance_id, application_plugin_id,
   application_plugin_instance_key, name, enabled, is_default, application_plugin_attributes)
SELECT
  'app_uuid_demo', 'demo-app', 'oauth2', 'demo_app', 'Demo SP Application', 1, 1,
  '{"clientSecret":"demo_secret","redirectUris":["/sp/callback"],"scopes":["openid"]}'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

INSERT OR IGNORE INTO application_plugin_instance
  (application_plugin_instance_uuid, application_plugin_instance_id, application_plugin_id,
   application_plugin_instance_key, name, enabled, is_default, application_plugin_attributes)
SELECT
  'app_uuid_demo_b', 'demo-app-b', 'oauth2', 'demo_app_b', 'Demo SP Application B', 1, 0,
  '{"clientSecret":"demo_secret_b","redirectUris":["/sp-b/callback"],"scopes":["openid"]}'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

-- identity-hub OIDC 联调专用应用：与 login-boot-sample 的 identity-hub-oidc
-- 客户端凭据和回调地址保持一致。
INSERT OR IGNORE INTO application_plugin_instance
  (application_plugin_instance_uuid, application_plugin_instance_id, application_plugin_id,
   application_plugin_instance_key, name, enabled, is_default, application_plugin_attributes)
SELECT
  'app_uuid_identity_hub_oidc', 'identity-hub-oidc-demo', 'oidc', 'identity-hub-oidc-demo',
  'Identity Hub OIDC Sample', 1, 0,
  '{"clientSecret":"identity-hub-oidc-secret","redirectUris":["http://localhost:8080/login/oauth2/code/identity-hub-oidc"],"scopes":["openid","profile","email"]}'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

-- identity-hub OAuth2 联调专用应用：与 login-boot-sample 的 identity-hub-oauth2
-- 客户端凭据和回调地址保持一致。
INSERT OR IGNORE INTO application_plugin_instance
  (application_plugin_instance_uuid, application_plugin_instance_id, application_plugin_id,
   application_plugin_instance_key, name, enabled, is_default, application_plugin_attributes)
SELECT
  'app_uuid_identity_hub_oauth2', 'identity-hub-oauth2-demo', 'oauth2', 'identity-hub-oauth2-demo',
  'Identity Hub OAuth2 Sample', 1, 0,
  '{"clientSecret":"identity-hub-oauth2-secret","redirectUris":["http://localhost:8080/login/oauth2/code/identity-hub-oauth2"],"scopes":["read"]}'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-v1');

INSERT OR IGNORE INTO seed_state (seed_key, applied_at)
VALUES ('application-plugin-instances-v1', strftime('%s','now'));

-- identity-hub SAML 联调专用应用：与 login-boot-sample 的 identity-hub-saml
-- registration 的 sp-entity-id / ACS 保持一致。独立 seed key 保证已有数据库也能补种。
INSERT OR IGNORE INTO application_plugin_instance
  (application_plugin_instance_uuid, application_plugin_instance_id, application_plugin_id,
   application_plugin_instance_key, name, enabled, is_default, application_plugin_attributes)
SELECT
  'app_uuid_identity_hub_saml', 'identity-hub-saml-demo', 'saml', 'identity-hub-saml-sp',
  'Identity Hub SAML Sample', 1, 0,
  '{"acsUrl":"http://localhost:8080/login/saml2/sso/identity-hub-saml","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","nameIdAttribute":"username"}'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'application-plugin-instances-saml-v1');

INSERT OR IGNORE INTO seed_state (seed_key, applied_at)
VALUES ('application-plugin-instances-saml-v1', strftime('%s','now'));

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
