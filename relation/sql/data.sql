-- identity-hub 基础初始化种子：MySQL 8，每张表的固定主键从 10001 开始。
-- 只包含系统运行必需的数据；演示用户、部门、认证源与应用见 sample/sample-data.sql。
-- 每组种子由 seed_state 守卫，删除种子实例后再次执行不会复活。

-- 应用插件实例种子：仅管理端与用户端两个内部系统 OIDC 应用。
INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 10001, 'identity-hub-admin', 'oidc', 'identity-hub-admin',
  '管理端', 1,
  '{"clientSecret":"__IH_SEED_ADMIN_CLIENT_SECRET__","redirectUris":["/frontend/admin/#/oidc/callback"],"postLogoutRedirectUris":["/"],"scopes":["openid","profile","email"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'internal-applications-v1');

INSERT IGNORE INTO application_plugin_instance
  (id, application_plugin_instance_id, application_plugin_id, application_plugin_instance_key,
   name, enabled, application_plugin_attributes, create_time, update_time)
SELECT 10002, 'identity-hub-portal', 'oidc', 'identity-hub-portal',
  '用户端', 1,
  '{"clientSecret":"__IH_SEED_PORTAL_CLIENT_SECRET__","redirectUris":["/frontend/portal/#/oidc/callback"],"postLogoutRedirectUris":["/"],"scopes":["openid","profile","email"]}',
  UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'internal-applications-v1');

INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10001, 'internal-applications-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'internal-applications-v1');

-- 认证源实例种子：仅密码登录；OIDC/SAML/邮箱/短信演示源见 sample/sample-data.sql。
INSERT IGNORE INTO authentication_plugin_instance
  (id, authentication_plugin_instance_id, authentication_plugin_id, name, security_level,
   enabled, display_order, auth_plugin_attributes, user_field_mapping, create_time, update_time)
SELECT 10001, 'password', 'system_plugin_password', '密码认证源', 5, 1, 1,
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

-- 种子管理员：admin/admin123（默认演示口令，首次登录后必须立即修改）。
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
SELECT 10001, 10001, 'platform-admin', '系统管理员', '内置系统管理员角色：管理端准入', 1,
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

-- 内置管理端 RBAC 种子：四分工角色、十五功能、层级菜单（含按钮）、分工授权与准入行。
-- 只追加不改已发布守卫块；已初始化库重跑基础初始化即补种，重复执行靠守卫键幂等。
INSERT IGNORE INTO authz_role (id, system_id, code, name, description, enabled, create_time, update_time)
SELECT 10002, 10001, 'hr-admin', '人力资源管理员', '管理账号、组织与账号策略', 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_role (id, system_id, code, name, description, enabled, create_time, update_time)
SELECT 10003, 10001, 'audit-admin', '审计管理员', '只读审计日志', 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_role (id, system_id, code, name, description, enabled, create_time, update_time)
SELECT 10004, 10001, 'plugin-admin', '插件管理员', '管理认证源、应用实例与通知源', 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_role (id, system_id, code, name, description, enabled, create_time, update_time)
SELECT 10005, 10001, 'permission-admin', '权限系统管理员', '管理非内置权限系统及其角色、功能、授权与菜单', 1, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10001, 10001, 'user', '用户管理', '账号用户管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/users"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/users"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/users/{id}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/users/{id}/enabled"}, {"code": "lock", "name": "锁定", "endpoint": "PATCH /api/admin/v1/users/{id}/locked"}, {"code": "archive", "name": "归档", "endpoint": "PATCH /api/admin/v1/users/{id}/archived"}, {"code": "credential-enable", "name": "凭据启停", "endpoint": "PATCH /api/admin/v1/users/{id}/credential-enabled"}, {"code": "reset-password", "name": "重置密码", "endpoint": "PUT /api/admin/v1/users/{id}/password"}, {"code": "unlock", "name": "解除自动锁定", "endpoint": "PATCH /api/admin/v1/users/{id}/auto-lock/unlock"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10002, 10001, 'department', '组织管理', '组织机构管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/departments/tree"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/departments"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/departments/{id}"}, {"code": "archive", "name": "归档", "endpoint": "DELETE /api/admin/v1/departments/{id}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10003, 10001, 'user-policy', '账号策略', '全局密码与锁定策略', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/user-policy"}, {"code": "update", "name": "保存", "endpoint": "PUT /api/admin/v1/user-policy"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10004, 10001, 'authentication-source', '认证源管理', '认证插件实例管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/authentication-sources"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/authentication-sources"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/authentication-sources/{instanceId}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/authentication-sources/{instanceId}/enabled"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/authentication-sources/{instanceId}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10005, 10001, 'application-instance', '应用实例管理', '应用插件实例管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/application-plugin-instances"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/application-plugin-instances"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/application-plugin-instances/{instanceId}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/application-plugin-instances/{instanceId}/enabled"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/application-plugin-instances/{instanceId}"}, {"code": "bind-system", "name": "绑定权限系统", "endpoint": "PATCH /api/admin/v1/application-plugin-instances/{instanceId}/system"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10006, 10001, 'application-access', '应用准入授权', '普通应用准入行管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/application-plugin-instances/{instanceId}/access-grants"}, {"code": "create", "name": "新增", "endpoint": "POST /api/admin/v1/application-plugin-instances/{instanceId}/access-grants"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/application-plugin-instances/{instanceId}/access-grants/{grantId}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10007, 10001, 'system-application-access', '系统应用准入', '管理端与用户端准入行管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/system-application-instances"}, {"code": "create", "name": "新增", "endpoint": "POST /api/admin/v1/application-plugin-instances/{instanceId}/access-grants"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/application-plugin-instances/{instanceId}/access-grants/{grantId}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10008, 10001, 'notification-source', '通知源管理', '通知插件实例与默认通知管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/notification-sources"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/notification-sources"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/notification-sources/{instanceId}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/notification-sources/{instanceId}/enabled"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/notification-sources/{instanceId}"}, {"code": "test", "name": "测试发送", "endpoint": "POST /api/admin/v1/notification-sources/{instanceId}/test"}, {"code": "default-update", "name": "设置默认通知", "endpoint": "PUT /api/admin/v1/notification-settings/default-user-plugin"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10009, 10001, 'signing-key', '签名密钥', '全局签名密钥生命周期', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/signing-keys"}, {"code": "rotate", "name": "轮转", "endpoint": "POST /api/admin/v1/signing-keys/{pluginId}/rotate"}, {"code": "activate", "name": "激活", "endpoint": "POST /api/admin/v1/signing-keys/{pluginId}/{keyId}/activate"}, {"code": "disable", "name": "停用", "endpoint": "POST /api/admin/v1/signing-keys/{pluginId}/{keyId}/disable"}, {"code": "destroy", "name": "销毁", "endpoint": "DELETE /api/admin/v1/signing-keys/{pluginId}/{keyId}"}, {"code": "emergency-rotate", "name": "紧急轮转", "endpoint": "POST /api/admin/v1/signing-keys/{pluginId}/emergency-rotate"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10010, 10001, 'audit', '审计查询', '登录审计与操作日志只读', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/audit/events"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10011, 10001, 'authz-permission-system', '权限系统管理', '权限系统增删改与启停', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/permission-systems"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/permission-systems"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/permission-systems/{systemId}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/permission-systems/{systemId}/enabled"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/permission-systems/{systemId}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10012, 10001, 'authz-role', '角色管理', '角色与用户角色分配', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/permission-systems/{systemId}/roles"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/permission-systems/{systemId}/roles"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/permission-systems/{systemId}/roles/{roleId}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/permission-systems/{systemId}/roles/{roleId}/enabled"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/permission-systems/{systemId}/roles/{roleId}"}, {"code": "assign-users", "name": "分配用户角色", "endpoint": "PUT /api/admin/v1/permission-systems/{systemId}/users/{userId}/roles"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10013, 10001, 'authz-function', '功能资源管理', '功能与操作目录管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/permission-systems/{systemId}/functions"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/permission-systems/{systemId}/functions"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/permission-systems/{systemId}/functions/{functionId}"}, {"code": "enable", "name": "启停", "endpoint": "PATCH /api/admin/v1/permission-systems/{systemId}/functions/{functionId}/enabled"}, {"code": "delete", "name": "软删", "endpoint": "DELETE /api/admin/v1/permission-systems/{systemId}/functions/{functionId}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10014, 10001, 'authz-grant', '功能授权管理', '授权增删、替换与预览', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/permission-systems/{systemId}/grants"}, {"code": "preview", "name": "预览", "endpoint": "GET /api/admin/v1/permission-systems/{systemId}/preview/users/{userId}"}, {"code": "create", "name": "新增", "endpoint": "POST /api/admin/v1/permission-systems/{systemId}/grants"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/permission-systems/{systemId}/grants/{grantId}"}, {"code": "replace-role-grants", "name": "替换角色授权", "endpoint": "PUT /api/admin/v1/permission-systems/{systemId}/roles/{roleId}/grants"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10015, 10001, 'authz-menu', '菜单管理', '菜单树管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/permission-systems/{systemId}/menus/tree"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/permission-systems/{systemId}/menus"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/permission-systems/{systemId}/menus/{menuId}"}, {"code": "delete", "name": "软删", "endpoint": "DELETE /api/admin/v1/permission-systems/{systemId}/menus/{menuId}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10001, 10001, 0, 'accounts', '账号管理', 'DIRECTORY', NULL, NULL, NULL, 'User', 1, 0, NULL, NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10002, 10001, 0, 'authentication', '认证管理', 'DIRECTORY', NULL, NULL, NULL, 'Key', 2, 0, NULL, NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10003, 10001, 0, 'authorization', '授权管理', 'DIRECTORY', NULL, NULL, NULL, 'Lock', 3, 0, NULL, NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10004, 10001, 0, 'applications', '应用管理', 'DIRECTORY', NULL, NULL, NULL, 'Grid', 4, 0, NULL, NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10005, 10001, 0, 'audit', '审计管理', 'DIRECTORY', NULL, NULL, NULL, 'Document', 5, 0, NULL, NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10006, 10001, 0, 'settings', '设置', 'DIRECTORY', NULL, NULL, NULL, 'Setting', 6, 0, NULL, NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10007, 10001, 10001, 'accounts-org-users', '组织与人员', 'MENU', '/accounts/org-users', NULL, NULL, NULL, 1, 0, NULL, 10001, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10008, 10001, 10001, 'accounts-policy', '账号策略', 'MENU', '/accounts/policy', NULL, NULL, NULL, 2, 0, NULL, 10003, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10009, 10001, 10002, 'authentication-sources', '认证源', 'MENU', '/authentication/sources', NULL, NULL, NULL, 1, 0, NULL, 10004, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10010, 10001, 10002, 'authentication-policy', '登录策略', 'MENU', '/authentication/policy', NULL, NULL, NULL, 2, 0, '{"planned":true}', NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10011, 10001, 10003, 'authorization-permission-systems', '权限系统', 'MENU', '/authorization/permission-systems', NULL, NULL, NULL, 1, 0, NULL, 10011, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10012, 10001, 10003, 'authorization-apps', '应用授权', 'MENU', '/authorization/apps', NULL, NULL, NULL, 2, 0, NULL, 10006, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10013, 10001, 10003, 'authorization-system-apps', '系统应用授权', 'MENU', '/authorization/system-apps', NULL, NULL, NULL, 3, 0, NULL, 10007, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10014, 10001, 10004, 'application-instances', '应用实例', 'MENU', '/applications/instances', NULL, NULL, NULL, 1, 0, NULL, 10005, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10015, 10001, 10005, 'audit-logins', '登录审计', 'MENU', '/audit/logins', NULL, NULL, NULL, 1, 0, NULL, 10010, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10016, 10001, 10005, 'audit-operations', '操作日志', 'MENU', '/audit/operations', NULL, NULL, NULL, 2, 0, NULL, 10010, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10017, 10001, 10006, 'settings-notifications', '通知源', 'MENU', '/settings/notifications', NULL, NULL, NULL, 1, 0, NULL, 10008, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10018, 10001, 10006, 'settings-keys', '密钥管理', 'MENU', '/settings/keys', NULL, NULL, NULL, 2, 0, NULL, 10009, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10019, 10001, 10006, 'settings-system', '系统设置', 'MENU', '/settings/system', NULL, NULL, NULL, 3, 0, '{"planned":true}', NULL, NULL, NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10020, 10001, 10007, 'accounts-org-users.create-user', '新建用户', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10001, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10021, 10001, 10007, 'accounts-org-users.edit-user', '编辑用户', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10001, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10022, 10001, 10007, 'accounts-org-users.enable-user', '启停用户', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10001, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10023, 10001, 10007, 'accounts-org-users.lock-user', '锁定用户', 'BUTTON', NULL, NULL, NULL, NULL, 4, 1, NULL, 10001, 'lock', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10024, 10001, 10007, 'accounts-org-users.archive-user', '归档用户', 'BUTTON', NULL, NULL, NULL, NULL, 5, 1, NULL, 10001, 'archive', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10025, 10001, 10007, 'accounts-org-users.reset-password', '重置密码', 'BUTTON', NULL, NULL, NULL, NULL, 6, 1, NULL, 10001, 'reset-password', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10026, 10001, 10007, 'accounts-org-users.credential-toggle', '凭据启停', 'BUTTON', NULL, NULL, NULL, NULL, 7, 1, NULL, 10001, 'credential-enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10027, 10001, 10007, 'accounts-org-users.unlock-user', '解除自动锁定', 'BUTTON', NULL, NULL, NULL, NULL, 8, 1, NULL, 10001, 'unlock', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10028, 10001, 10007, 'accounts-org-users.create-department', '新建部门', 'BUTTON', NULL, NULL, NULL, NULL, 9, 1, NULL, 10002, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10029, 10001, 10007, 'accounts-org-users.edit-department', '编辑部门', 'BUTTON', NULL, NULL, NULL, NULL, 10, 1, NULL, 10002, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10030, 10001, 10007, 'accounts-org-users.archive-department', '归档部门', 'BUTTON', NULL, NULL, NULL, NULL, 11, 1, NULL, 10002, 'archive', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10031, 10001, 10008, 'accounts-policy.save', '保存策略', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10003, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10032, 10001, 10009, 'authentication-sources.create', '新建认证源', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10004, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10033, 10001, 10009, 'authentication-sources.edit', '编辑认证源', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10004, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10034, 10001, 10009, 'authentication-sources.toggle', '启停认证源', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10004, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10035, 10001, 10009, 'authentication-sources.delete', '删除认证源', 'BUTTON', NULL, NULL, NULL, NULL, 4, 1, NULL, 10004, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10036, 10001, 10011, 'authorization-permission-systems.create-system', '新建权限系统', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10011, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10037, 10001, 10011, 'authorization-permission-systems.edit-system', '编辑权限系统', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10011, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10038, 10001, 10011, 'authorization-permission-systems.toggle-system', '启停权限系统', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10011, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10039, 10001, 10011, 'authorization-permission-systems.delete-system', '删除权限系统', 'BUTTON', NULL, NULL, NULL, NULL, 4, 1, NULL, 10011, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10040, 10001, 10011, 'authorization-permission-systems.create-role', '新建角色', 'BUTTON', NULL, NULL, NULL, NULL, 5, 1, NULL, 10012, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10041, 10001, 10011, 'authorization-permission-systems.edit-role', '编辑角色', 'BUTTON', NULL, NULL, NULL, NULL, 6, 1, NULL, 10012, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10042, 10001, 10011, 'authorization-permission-systems.toggle-role', '启停角色', 'BUTTON', NULL, NULL, NULL, NULL, 7, 1, NULL, 10012, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10043, 10001, 10011, 'authorization-permission-systems.delete-role', '删除角色', 'BUTTON', NULL, NULL, NULL, NULL, 8, 1, NULL, 10012, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10044, 10001, 10011, 'authorization-permission-systems.assign-user-roles', '分配用户角色', 'BUTTON', NULL, NULL, NULL, NULL, 9, 1, NULL, 10012, 'assign-users', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10045, 10001, 10011, 'authorization-permission-systems.create-function', '新建功能资源', 'BUTTON', NULL, NULL, NULL, NULL, 10, 1, NULL, 10013, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10046, 10001, 10011, 'authorization-permission-systems.edit-function', '编辑功能资源', 'BUTTON', NULL, NULL, NULL, NULL, 11, 1, NULL, 10013, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10047, 10001, 10011, 'authorization-permission-systems.toggle-function', '启停功能资源', 'BUTTON', NULL, NULL, NULL, NULL, 12, 1, NULL, 10013, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10048, 10001, 10011, 'authorization-permission-systems.delete-function', '删除功能资源', 'BUTTON', NULL, NULL, NULL, NULL, 13, 1, NULL, 10013, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10049, 10001, 10011, 'authorization-permission-systems.create-grant', '新增授权', 'BUTTON', NULL, NULL, NULL, NULL, 14, 1, NULL, 10014, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10050, 10001, 10011, 'authorization-permission-systems.delete-grant', '删除授权', 'BUTTON', NULL, NULL, NULL, NULL, 15, 1, NULL, 10014, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10051, 10001, 10011, 'authorization-permission-systems.replace-role-grants', '保存菜单授权', 'BUTTON', NULL, NULL, NULL, NULL, 16, 1, NULL, 10014, 'replace-role-grants', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10052, 10001, 10011, 'authorization-permission-systems.preview', '授权预览', 'BUTTON', NULL, NULL, NULL, NULL, 17, 1, NULL, 10014, 'preview', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10053, 10001, 10011, 'authorization-permission-systems.create-menu', '新建菜单', 'BUTTON', NULL, NULL, NULL, NULL, 18, 1, NULL, 10015, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10054, 10001, 10011, 'authorization-permission-systems.edit-menu', '编辑菜单', 'BUTTON', NULL, NULL, NULL, NULL, 19, 1, NULL, 10015, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10055, 10001, 10011, 'authorization-permission-systems.delete-menu', '删除菜单', 'BUTTON', NULL, NULL, NULL, NULL, 20, 1, NULL, 10015, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10056, 10001, 10012, 'authorization-apps.add-access', '新增准入', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10006, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10057, 10001, 10012, 'authorization-apps.delete-access', '删除准入', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10006, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10058, 10001, 10013, 'authorization-system-apps.add-access', '新增准入', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10007, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10059, 10001, 10013, 'authorization-system-apps.delete-access', '删除准入', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10007, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10060, 10001, 10014, 'application-instances.create', '新建应用', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10005, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10061, 10001, 10014, 'application-instances.edit', '编辑应用', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10005, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10062, 10001, 10014, 'application-instances.toggle', '启停应用', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10005, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10063, 10001, 10014, 'application-instances.delete', '删除应用', 'BUTTON', NULL, NULL, NULL, NULL, 4, 1, NULL, 10005, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10064, 10001, 10014, 'application-instances.bind-system', '绑定权限系统', 'BUTTON', NULL, NULL, NULL, NULL, 5, 1, NULL, 10005, 'bind-system', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10065, 10001, 10017, 'settings-notifications.create', '新建通知源', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10008, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10066, 10001, 10017, 'settings-notifications.edit', '编辑通知源', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10008, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10067, 10001, 10017, 'settings-notifications.toggle', '启停通知源', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10008, 'enable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10068, 10001, 10017, 'settings-notifications.delete', '删除通知源', 'BUTTON', NULL, NULL, NULL, NULL, 4, 1, NULL, 10008, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10069, 10001, 10017, 'settings-notifications.test', '测试发送', 'BUTTON', NULL, NULL, NULL, NULL, 5, 1, NULL, 10008, 'test', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10070, 10001, 10017, 'settings-notifications.default-update', '设置默认通知', 'BUTTON', NULL, NULL, NULL, NULL, 6, 1, NULL, 10008, 'default-update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10071, 10001, 10018, 'settings-keys.rotate', '轮转密钥', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10009, 'rotate', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10072, 10001, 10018, 'settings-keys.activate', '激活密钥', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10009, 'activate', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10073, 10001, 10018, 'settings-keys.disable', '停用密钥', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10009, 'disable', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10074, 10001, 10018, 'settings-keys.destroy', '销毁密钥', 'BUTTON', NULL, NULL, NULL, NULL, 4, 1, NULL, 10009, 'destroy', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10075, 10001, 10018, 'settings-keys.emergency-rotate', '紧急轮转', 'BUTTON', NULL, NULL, NULL, NULL, 5, 1, NULL, 10009, 'emergency-rotate', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10001, 10001, 10001, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10002, 10001, 10002, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10003, 10001, 10003, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10004, 10001, 10004, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10005, 10001, 10005, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10006, 10001, 10006, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10007, 10001, 10007, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10008, 10001, 10008, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10009, 10001, 10009, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10010, 10001, 10010, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10011, 10001, 10011, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10012, 10001, 10012, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10013, 10001, 10013, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10014, 10001, 10014, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10015, 10001, 10015, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10016, 10001, 10001, '*', 'ROLE:identity-hub:hr-admin', '人力资源管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10017, 10001, 10002, '*', 'ROLE:identity-hub:hr-admin', '人力资源管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10018, 10001, 10003, '*', 'ROLE:identity-hub:hr-admin', '人力资源管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10019, 10001, 10004, '*', 'ROLE:identity-hub:plugin-admin', '插件管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10020, 10001, 10005, '*', 'ROLE:identity-hub:plugin-admin', '插件管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10021, 10001, 10008, '*', 'ROLE:identity-hub:plugin-admin', '插件管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10022, 10001, 10011, '*', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10023, 10001, 10012, '*', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10024, 10001, 10013, '*', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10025, 10001, 10014, '*', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10026, 10001, 10015, '*', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10027, 10001, 10006, '*', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10028, 10001, 10010, 'read', 'ROLE:identity-hub:audit-admin', '审计管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO application_access_grant (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 10002, 'identity-hub-admin', 'ROLE:identity-hub:hr-admin', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-admin') AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO application_access_grant (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 10003, 'identity-hub-admin', 'ROLE:identity-hub:audit-admin', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-admin') AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO application_access_grant (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 10004, 'identity-hub-admin', 'ROLE:identity-hub:plugin-admin', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-admin') AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO application_access_grant (id, application_plugin_instance_id, subject, create_time, update_time)
SELECT 10005, 'identity-hub-admin', 'ROLE:identity-hub:permission-admin', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM application_plugin_instance WHERE application_plugin_instance_id = 'identity-hub-admin') AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');
INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10006, 'builtin-admin-rbac-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1');

INSERT IGNORE INTO authz_function (id, system_id, code, name, description, operations, enabled, deleted, create_time, update_time)
SELECT 10016, 10001, 'data-dictionary', '数据字典', '数据字典定义管理', '[{"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/dictionary-definitions"}, {"code": "create", "name": "新建", "endpoint": "POST /api/admin/v1/dictionary-definitions"}, {"code": "update", "name": "编辑", "endpoint": "PUT /api/admin/v1/dictionary-definitions/{id}"}, {"code": "delete", "name": "删除", "endpoint": "DELETE /api/admin/v1/dictionary-definitions/{id}"}]', 1, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10076, 10001, 10001, 'accounts-dictionary', '数据字典', 'MENU', '/accounts/dictionary', NULL, NULL, NULL, 3, 0, NULL, 10016, 'read', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10077, 10001, 10076, 'accounts-dictionary.create', '新增字典', 'BUTTON', NULL, NULL, NULL, NULL, 1, 1, NULL, 10016, 'create', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10078, 10001, 10076, 'accounts-dictionary.update', '编辑字典', 'BUTTON', NULL, NULL, NULL, NULL, 2, 1, NULL, 10016, 'update', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_menu (id, system_id, parent_id, code, name, type, path, redirect, component, icon, sort_order, hidden, meta, function_id, operation_code, description, deleted, create_time, update_time)
SELECT 10079, 10001, 10076, 'accounts-dictionary.delete', '删除字典', 'BUTTON', NULL, NULL, NULL, NULL, 3, 1, NULL, 10016, 'delete', NULL, 0, UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10029, 10001, 10016, '*', 'ROLE:identity-hub:platform-admin', '系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10030, 10001, 10016, '*', 'ROLE:identity-hub:hr-admin', '人力资源管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO authz_function_grant (id, system_id, function_id, operation_code, subject, description, create_time, update_time)
SELECT 10031, 10001, 10016, 'read', 'ROLE:identity-hub:permission-admin', '权限系统管理员种子授权', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE EXISTS (SELECT 1 FROM authz_permission_system WHERE id = 10001 AND builtin = 1) AND NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
INSERT IGNORE INTO seed_state (id, seed_key, create_time, update_time)
SELECT 10007, 'builtin-data-dictionary-v1', UNIX_TIMESTAMP() * 1000, UNIX_TIMESTAMP() * 1000
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'builtin-data-dictionary-v1');
