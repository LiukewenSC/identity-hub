-- identity-hub 数据库基线：MySQL 8，InnoDB，utf8mb4。
-- 所有表使用 id BIGINT 主键、create_time/update_time 毫秒时间，不使用数据库外键。

-- 1. 应用插件实例注册表
CREATE TABLE IF NOT EXISTS application_plugin_instance (
  id                               BIGINT       NOT NULL,
  application_plugin_instance_id   VARCHAR(64)  NOT NULL,
  application_plugin_id            VARCHAR(64)  NOT NULL,
  application_plugin_instance_key  VARCHAR(255) NOT NULL,
  name                             VARCHAR(128) NOT NULL,
  enabled                          TINYINT      NOT NULL DEFAULT 1,
  require_second_auth              TINYINT      NOT NULL DEFAULT 0,
  application_plugin_attributes    TEXT         NOT NULL,
  system_id                        BIGINT       NULL,
  icon_file_id                     BIGINT       NULL,
  create_time                      BIGINT       NOT NULL,
  update_time                      BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_application_plugin_instance_id (application_plugin_instance_id),
  UNIQUE KEY uk_application_plugin_plugin_key
    (application_plugin_id, application_plugin_instance_key),
  KEY idx_application_plugin_instance_system (system_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 2. 认证源实例配置
CREATE TABLE IF NOT EXISTS authentication_plugin_instance (
  id                               BIGINT       NOT NULL,
  authentication_plugin_instance_id VARCHAR(64) NOT NULL,
  authentication_plugin_id         VARCHAR(64)  NOT NULL,
  name                             VARCHAR(128) NOT NULL,
  security_level                   INT          NOT NULL DEFAULT 5,
  enabled                          TINYINT      NOT NULL DEFAULT 1,
  display_order                    INT          NOT NULL DEFAULT 0,
  auth_plugin_attributes           TEXT         NOT NULL,
  user_field_mapping               VARCHAR(32)  NOT NULL DEFAULT 'username',
  icon_file_id                     BIGINT       NULL,
  create_time                      BIGINT       NOT NULL,
  update_time                      BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authentication_plugin_instance_id (authentication_plugin_instance_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 3. 一次性种子标记
CREATE TABLE IF NOT EXISTS seed_state (
  id          BIGINT       NOT NULL,
  seed_key    VARCHAR(128) NOT NULL,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_seed_state_key (seed_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 4. 通知源实例配置
CREATE TABLE IF NOT EXISTS notification_plugin_instance (
  id                               BIGINT       NOT NULL,
  notification_plugin_instance_id  VARCHAR(64)  NOT NULL,
  notification_plugin_id           VARCHAR(64)  NOT NULL,
  name                             VARCHAR(128) NOT NULL,
  enabled                          TINYINT      NOT NULL DEFAULT 0,
  enabled_marker                   VARCHAR(64) GENERATED ALWAYS AS
    (CASE WHEN enabled = 1 THEN notification_plugin_id ELSE NULL END) STORED,
  notification_plugin_attributes   TEXT         NOT NULL,
  create_time                      BIGINT       NOT NULL,
  update_time                      BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_notification_plugin_instance_id (notification_plugin_instance_id),
  UNIQUE KEY uk_notification_plugin_enabled (enabled_marker)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 5. 通知全局设置
CREATE TABLE IF NOT EXISTS notification_setting (
  id            BIGINT      NOT NULL,
  setting_key   VARCHAR(64) NOT NULL,
  setting_value TEXT        NULL,
  create_time   BIGINT      NOT NULL,
  update_time   BIGINT      NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_notification_setting_key (setting_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 6. 用户账号
CREATE TABLE IF NOT EXISTS ud_user (
  id          BIGINT       NOT NULL,
  employee_no VARCHAR(64)  NOT NULL,
  username    VARCHAR(64)  NOT NULL,
  name        VARCHAR(128) NULL,
  nick_name   VARCHAR(128) NULL,
  email       VARCHAR(255) NULL,
  phone       VARCHAR(32)  NULL,
  gender      INT          NULL,
  avatar_file_id BIGINT      NULL,
  enabled     TINYINT      NOT NULL DEFAULT 1,
  locked      TINYINT      NOT NULL DEFAULT 0,
  archived    TINYINT      NOT NULL DEFAULT 0,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ud_user_employee_no (employee_no),
  UNIQUE KEY uk_ud_user_username (username),
  UNIQUE KEY uk_ud_user_email (email),
  UNIQUE KEY uk_ud_user_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 7. 用户密码凭据
CREATE TABLE IF NOT EXISTS ud_user_credential (
  id                      BIGINT       NOT NULL,
  user_id                 BIGINT       NOT NULL,
  password                TEXT         NULL,
  password_expired_time   BIGINT       NULL,
  account_locked_deadline BIGINT       NULL,
  enabled                 TINYINT      NOT NULL DEFAULT 1,
  remark                  VARCHAR(255) NULL,
  create_time             BIGINT       NOT NULL,
  update_time             BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ud_user_credential_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 8. 组织机构
CREATE TABLE IF NOT EXISTS ud_dept (
  id          BIGINT       NOT NULL,
  dept_code   VARCHAR(64)  NOT NULL,
  name        VARCHAR(128) NOT NULL,
  parent_id   BIGINT       NULL,
  sort_order  INT          NOT NULL DEFAULT 0,
  archived    TINYINT      NOT NULL DEFAULT 0,
  root_marker TINYINT GENERATED ALWAYS AS
    (CASE WHEN parent_id IS NULL THEN 1 ELSE NULL END) STORED,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ud_dept_code (dept_code),
  UNIQUE KEY uk_ud_dept_parent_name (parent_id, name),
  UNIQUE KEY uk_ud_dept_root (root_marker),
  KEY idx_ud_dept_parent_id (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 9. 用户部门关系
CREATE TABLE IF NOT EXISTS ud_user_dept (
  id              BIGINT  NOT NULL,
  user_id         BIGINT  NOT NULL,
  dept_id         BIGINT  NOT NULL,
  is_primary      TINYINT NOT NULL DEFAULT 0,
  primary_user_id BIGINT GENERATED ALWAYS AS
    (CASE WHEN is_primary = 1 THEN user_id ELSE NULL END) STORED,
  create_time     BIGINT  NOT NULL,
  update_time     BIGINT  NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ud_user_dept (user_id, dept_id),
  UNIQUE KEY uk_ud_user_dept_primary (primary_user_id),
  KEY idx_ud_user_dept_dept_id (dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 9b. 用户域通用配置：键值存储用户策略等用户域配置，新增配置键不改表结构
CREATE TABLE IF NOT EXISTS ud_setting (
  id            BIGINT       NOT NULL,
  setting_key   VARCHAR(128) NOT NULL,
  setting_value TEXT         NULL,
  create_time   BIGINT       NOT NULL,
  update_time   BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ud_setting_key (setting_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 10. 插件持久状态：由宿主 schema 拥有，插件通过 ApplicationPluginStateService 读写
CREATE TABLE IF NOT EXISTS plugin_state (
  id          BIGINT       NOT NULL,
  plugin_id   VARCHAR(64)  NOT NULL,
  state_scope VARCHAR(64)  NOT NULL,
  state_key   VARCHAR(128) NOT NULL,
  state_value TEXT         NOT NULL,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_plugin_state_key (plugin_id, state_scope, state_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 11. 权限系统：顶层授权域；内置系统 builtin=1
CREATE TABLE IF NOT EXISTS authz_permission_system (
  id             BIGINT       NOT NULL,
  code           VARCHAR(64)  NOT NULL,
  name           VARCHAR(128) NOT NULL,
  description    VARCHAR(255) NULL,
  builtin        TINYINT      NOT NULL DEFAULT 0,
  builtin_marker TINYINT GENERATED ALWAYS AS
    (CASE WHEN builtin = 1 THEN 1 ELSE NULL END) STORED,
  enabled        TINYINT      NOT NULL DEFAULT 1,
  create_time    BIGINT       NOT NULL,
  update_time    BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authz_permission_system_code (code),
  UNIQUE KEY uk_authz_permission_system_builtin (builtin_marker)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 12. 角色：按权限系统隔离
CREATE TABLE IF NOT EXISTS authz_role (
  id          BIGINT       NOT NULL,
  system_id   BIGINT       NOT NULL,
  code        VARCHAR(64)  NOT NULL,
  name        VARCHAR(128) NOT NULL,
  description VARCHAR(255) NULL,
  enabled     TINYINT      NOT NULL DEFAULT 1,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authz_role_system_code (system_id, code),
  KEY idx_authz_role_system_name (system_id, name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 13. 用户角色关系：system_id 为查询冗余，写入时与角色系统校验一致
CREATE TABLE IF NOT EXISTS authz_user_role (
  id          BIGINT NOT NULL,
  system_id   BIGINT NOT NULL,
  user_id     BIGINT NOT NULL,
  role_id     BIGINT NOT NULL,
  create_time BIGINT NOT NULL,
  update_time BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authz_user_role (system_id, user_id, role_id),
  KEY idx_authz_user_role_user (system_id, user_id),
  KEY idx_authz_user_role_role (system_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 14. 功能资源：扁平，不建树；operations 为操作目录 JSON
CREATE TABLE IF NOT EXISTS authz_function (
  id          BIGINT       NOT NULL,
  system_id   BIGINT       NOT NULL,
  code        VARCHAR(64)  NOT NULL,
  name        VARCHAR(128) NOT NULL,
  description VARCHAR(255) NULL,
  operations  TEXT         NOT NULL,
  enabled     TINYINT      NOT NULL DEFAULT 1,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authz_function_system_code (system_id, code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 15. 功能授权：function_id + operation_code + subject；operation_code='*' 表示全部操作
CREATE TABLE IF NOT EXISTS authz_function_grant (
  id             BIGINT       NOT NULL,
  system_id      BIGINT       NOT NULL,
  function_id    BIGINT       NOT NULL,
  operation_code VARCHAR(64)  NOT NULL,
  subject        VARCHAR(255) NOT NULL,
  description    VARCHAR(255) NULL,
  create_time    BIGINT       NOT NULL,
  update_time    BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authz_function_grant (system_id, function_id, operation_code, subject),
  KEY idx_authz_function_grant_function (system_id, function_id),
  KEY idx_authz_function_grant_subject (system_id, subject)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 16. 菜单：层级 UI；通过 function_id + operation_code 推导可见性
CREATE TABLE IF NOT EXISTS authz_menu (
  id             BIGINT       NOT NULL,
  system_id      BIGINT       NOT NULL,
  parent_id      BIGINT       NOT NULL DEFAULT 0,
  code           VARCHAR(64)  NOT NULL,
  name           VARCHAR(128) NOT NULL,
  type           VARCHAR(16)  NOT NULL,
  path           VARCHAR(512) NULL,
  redirect       VARCHAR(256) NULL,
  component      VARCHAR(128) NULL,
  icon           VARCHAR(512) NULL,
  sort_order     INT          NOT NULL DEFAULT 0,
  hidden         TINYINT      NOT NULL DEFAULT 0,
  meta           TEXT         NULL,
  function_id    BIGINT       NULL,
  operation_code VARCHAR(64)  NULL,
  description    VARCHAR(255) NULL,
  deleted        TINYINT      NOT NULL DEFAULT 0,
  create_time    BIGINT       NOT NULL,
  update_time    BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_authz_menu_system_code (system_id, code),
  KEY idx_authz_menu_parent (system_id, parent_id),
  KEY idx_authz_menu_function (system_id, function_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 17. 应用准入授权：subject 为类型打头字符串表达式（用户/部门型不带系统段，角色型内嵌系统 code），表上不设系统列
CREATE TABLE IF NOT EXISTS application_access_grant (
  id                               BIGINT       NOT NULL,
  application_plugin_instance_id   VARCHAR(64)  NOT NULL,
  subject                          VARCHAR(255) NOT NULL,
  create_time                      BIGINT       NOT NULL,
  update_time                      BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_application_access_grant_subject
    (application_plugin_instance_id, subject),
  KEY idx_application_access_grant_instance (application_plugin_instance_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 18. 审计事件：append-only；id 为发布前雪花事件 ID，detail_json 为净化后的不透明 JSON
CREATE TABLE IF NOT EXISTS audit_event (
  id                          BIGINT       NOT NULL,
  occurred_at                 BIGINT       NOT NULL,
  category                    VARCHAR(32)  NOT NULL,
  action                      VARCHAR(128) NOT NULL,
  outcome                     VARCHAR(16)  NOT NULL,
  actor_type                  VARCHAR(16)  NOT NULL,
  actor_id                    VARCHAR(128) NULL,
  actor_name                  VARCHAR(256) NULL,
  target_type                 VARCHAR(128) NULL,
  target_id                   VARCHAR(128) NULL,
  target_name                 VARCHAR(256) NULL,
  application_instance_id     VARCHAR(128) NULL,
  authn_source_instance_id    VARCHAR(128) NULL,
  login_state_id              VARCHAR(128) NULL,
  trace_id                    VARCHAR(128) NULL,
  ip                          VARCHAR(64)  NULL,
  user_agent                  VARCHAR(512) NULL,
  request_path                VARCHAR(256) NULL,
  result_code                 VARCHAR(128) NULL,
  detail_json                 TEXT         NOT NULL,
  create_time                 BIGINT       NOT NULL,
  update_time                 BIGINT       NOT NULL,
  PRIMARY KEY (id),
  KEY idx_audit_event_occurred (occurred_at),
  KEY idx_audit_event_category (category, occurred_at),
  KEY idx_audit_event_actor (actor_id, occurred_at),
  KEY idx_audit_event_target (target_type, target_id, occurred_at),
  KEY idx_audit_event_login_state (login_state_id),
  KEY idx_audit_event_trace (trace_id),
  KEY idx_audit_event_action (action, occurred_at),
  KEY idx_audit_event_outcome (outcome, occurred_at),
  KEY idx_audit_event_application (application_instance_id, occurred_at),
  KEY idx_audit_event_authn_source (authn_source_instance_id, occurred_at),
  KEY idx_audit_event_ip (ip, occurred_at),
  KEY idx_audit_event_result_code (result_code, occurred_at),
  FULLTEXT KEY idx_audit_event_detail_ft (detail_json) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 19. 文件元数据：file ID 到存储位置的唯一映射；storage_key 由服务端生成，永不进响应
CREATE TABLE IF NOT EXISTS file_object (
  id                BIGINT       NOT NULL,
  storage_key       VARCHAR(255) NOT NULL,
  storage_provider  VARCHAR(32)  NOT NULL,
  original_name     VARCHAR(255) NULL,
  content_type      VARCHAR(128) NOT NULL,
  size_bytes        BIGINT       NOT NULL,
  sha256            CHAR(64)     NOT NULL,
  biz_type          VARCHAR(64)  NOT NULL,
  uploaded_by       BIGINT       NULL,
  status            TINYINT      NOT NULL DEFAULT 0,
  create_time       BIGINT       NOT NULL,
  update_time       BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_file_object_storage_key (storage_key),
  KEY idx_file_object_status_time (status, create_time),
  KEY idx_file_object_uploaded_by (uploaded_by, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 20. 文件内容（仅 database 后端使用）：与 file_object 同生命周期，无外键
CREATE TABLE IF NOT EXISTS file_blob (
  id          BIGINT       NOT NULL,
  file_id     BIGINT       NOT NULL,
  content     LONGBLOB     NOT NULL,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_file_blob_file (file_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 21. 数据字典定义：全局按 (type, code) 唯一，不按权限系统隔离
CREATE TABLE IF NOT EXISTS dict_define (
  id            BIGINT       NOT NULL,
  type          VARCHAR(32)  NOT NULL,
  code          VARCHAR(64)  NOT NULL,
  name          VARCHAR(128) NOT NULL,
  value_type    VARCHAR(16)  NOT NULL DEFAULT 'TEXT',
  max_length    INT          NULL,
  max_value     VARCHAR(128) NULL,
  list_options  TEXT         NULL,
  storage_encrypted TINYINT  NOT NULL DEFAULT 0,
  display_encrypted TINYINT  NOT NULL DEFAULT 0,
  mask_config   TEXT         NULL,
  default_value MEDIUMTEXT   NULL,
  remark        VARCHAR(255) NULL,
  create_time   BIGINT       NOT NULL,
  update_time   BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_dict_define_type_code (type, code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- 22. 数据字典值：同一对象在同一字典定义下至多一个字符串值
CREATE TABLE IF NOT EXISTS dict_value (
  id           BIGINT     NOT NULL,
  dict_id      BIGINT     NOT NULL,
  target_id    BIGINT     NOT NULL,
  target_value MEDIUMTEXT NULL,
  create_time  BIGINT     NOT NULL,
  update_time  BIGINT     NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_dict_value_dict_target (dict_id, target_id),
  KEY idx_dict_value_target_dict (target_id, dict_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
