-- 演示应用
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_001', 'Demo SP Application', 'demo_app', 'demo_secret', '/sp/callback', strftime('%s','now'));

-- 第二个演示应用（用于 SSO 测试）
INSERT OR IGNORE INTO oauth_application (application_id, application_name, client_id, client_secret, redirect_uri, created_at) VALUES
('app_demo_002', 'Demo SP Application B', 'demo_app_b', 'demo_secret_b', '/sp-b/callback', strftime('%s','now'));

-- 通用应用注册表种子：OAuth2 静态 SP 应用
INSERT OR IGNORE INTO application
  (application_id, application_name, application_plugin_id, application_key,
   application_plugin_attributes, enabled, is_default, created_at)
VALUES
  ('app_demo_001', 'Demo SP Application', 'oauth2', 'demo_app',
   '{"clientSecret":"demo_secret","redirectUris":["/sp/callback"],"scopes":["openid"]}',
   1, 1, strftime('%s','now')),
  ('app_demo_002', 'Demo SP Application B', 'oauth2', 'demo_app_b',
   '{"clientSecret":"demo_secret_b","redirectUris":["/sp-b/callback"],"scopes":["openid"]}',
   1, 0, strftime('%s','now'));

-- 通用应用注册表种子：login-boot-sample 的 OAuth2 入口（与示例 application.yml 中的客户端一致）
INSERT OR IGNORE INTO application
  (application_id, application_name, application_plugin_id, application_key,
   application_plugin_attributes, enabled, is_default, created_at)
VALUES
  ('app_oauth2_sample', 'Login Boot Sample (OAuth2)', 'oauth2', 'client_50d901b5844247df',
   '{"clientSecret":"35fcd41f49ed477992cc9ff6dbbd4e19d193b4e627ee4030aca195d2dec8a053","redirectUris":["http://localhost:8080/login/oauth2/code/demo-oauth2","http://localhost:8080/login/oauth2/code/demo-oauth2-secondary","http://localhost:8080/login/oauth2/code/demo-oauth2-third"],"scopes":["read"]}',
   1, 0, strftime('%s','now'));

-- 通用应用注册表种子：login-boot-sample 的 OIDC 入口
INSERT OR IGNORE INTO application
  (application_id, application_name, application_plugin_id, application_key,
   application_plugin_attributes, enabled, is_default, created_at)
VALUES
  ('app_oidc_sample', 'Login Boot Sample (OIDC)', 'oidc', 'client_50d901b5844247df',
   '{"clientSecret":"35fcd41f49ed477992cc9ff6dbbd4e19d193b4e627ee4030aca195d2dec8a053","redirectUris":["http://localhost:8080/login/oauth2/code/demo-oidc"],"scopes":["openid","profile","email"]}',
   1, 0, strftime('%s','now'));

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

-- 邮箱验证码实例；SMTP 密钥由 DataInitializer 从 data/email-code-config.json 注入。
INSERT OR IGNORE INTO authentication_plugin_instance
  (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id, name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
SELECT
  'auth_uuid_email_code', 'email-code', 'system_plugin_email_code', 'Email Code Login', 5, 1, 3, '{}', 'email'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

INSERT OR IGNORE INTO seed_state (seed_key, applied_at)
VALUES ('auth-instances-v1', strftime('%s','now'));
