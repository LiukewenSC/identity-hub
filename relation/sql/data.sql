-- identity-hub 基础初始化种子：MySQL 8，每张表的固定主键从 10001 开始。
-- 只包含系统运行必需的数据；演示用户、部门、认证源与应用见 sample/sample-data.sql。
-- 每组种子由 seed_state 守卫，删除种子实例后再次执行不会复活。

-- 应用插件实例种子：仅管理端与用户端两个内部系统 OIDC 应用。
INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 10001, 'identity-hub-admin', 'oidc', 'identity-hub-admin',
  '管理端', 1,
  '{"clientSecret":"identity-hub-admin-secret","redirectUris":["/frontend/admin/#/oidc/callback","http://localhost:5174/frontend/admin/#/oidc/callback"],"postLogoutRedirectUris":["/"],"scopes":["openid","profile","email"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'internal-applications-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 10002, 'identity-hub-portal', 'oidc', 'identity-hub-portal',
  '用户端', 1,
  '{"clientSecret":"identity-hub-portal-secret","redirectUris":["/frontend/portal/#/oidc/callback","http://localhost:5175/frontend/portal/#/oidc/callback"],"postLogoutRedirectUris":["/"],"scopes":["openid","profile","email"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'internal-applications-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10001, 'internal-applications-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'internal-applications-v1');

-- 认证源实例种子：仅密码登录；OIDC/SAML/邮箱/短信演示源见 sample/sample-data.sql。
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 10001, 'password', 'system_plugin_password', 'Password Login', 5, 1, 1,
  '{}', 'username', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10002, 'auth-instances-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-v1');

-- 根部门：id=0 是唯一低于 10001 的例外，parent_id=NULL。
INSERT IGNORE INTO ud_dept
  (id, dept_code, name, parent_id, sort_order, archived, create_time, update_time)
SELECT 0, 'ROOT', '根组织', NULL, 0, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM ud_dept WHERE id = 0);

-- 种子管理员：admin/admin123。
INSERT IGNORE INTO ud_user
  (id, employee_no, username, name, nick_name, email, phone, gender,
   enabled, locked, archived, create_time, update_time)
SELECT 10001, 'E0001', 'admin', 'Administrator', 'Admin',
  'admin@example.com', '13800000001', 1, 1, 0, 0,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_credential
  (id, user_id, password, enabled, create_time, update_time)
SELECT 10001, 10001, '{bcrypt}$2a$10$rovnGd.duPfoJMJlDETxleyCudoHbHzezyXVUMxTxE1smcrggS7ju', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO ud_user_dept
  (id, user_id, dept_id, is_primary, create_time, update_time)
SELECT 10001, 10001, 0, 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10003, 'user-directory-seed-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'user-directory-seed-v1');

-- 内置权限系统：identity-hub 管理端自身使用；内置系统不可删除，缺失时重建。
INSERT IGNORE INTO authz_permission_system
  (id, code, name, description, builtin, enabled, create_time, update_time)
SELECT 10001, 'identity-hub', '内置权限系统', 'identity-hub 管理端自身使用的权限系统', 1, 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM authz_permission_system WHERE code = 'identity-hub');

-- 内置系统管理员角色与种子管理员持有关系：持有该角色才可进入管理端。
INSERT IGNORE INTO authz_role
  (id, system_id, code, name, description, enabled, create_time, update_time)
SELECT 10001, 10001, 'platform-admin', '系统管理员', '内置系统管理员角色：管理端准入（路线甲）', 1,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-platform-admin-v1');

INSERT IGNORE INTO authz_user_role
  (id, system_id, user_id, role_id, create_time, update_time)
SELECT 10001, 10001, 10001, 10001,
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM ud_user WHERE id = 10001)
  AND EXISTS (SELECT 1 FROM authz_role WHERE id = 10001)
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-platform-admin-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10004, 'builtin-platform-admin-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-platform-admin-v1');

-- 管理端应用默认准入角色行：准入集合可经系统应用授权页维护，至少一行由域服务守卫。
INSERT IGNORE INTO application_access_grant
  (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 10001, 'identity-hub-admin', 'ROLE:identity-hub:platform-admin',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-admin')
  AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-access-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10005, 'builtin-admin-access-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-access-v1');
