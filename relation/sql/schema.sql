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
  is_default                       TINYINT      NOT NULL DEFAULT 0,
  default_marker                   TINYINT GENERATED ALWAYS AS
    (CASE WHEN is_default = 1 THEN 1 ELSE NULL END) STORED,
  application_plugin_attributes    TEXT         NOT NULL,
  create_time                      BIGINT       NOT NULL,
  update_time                      BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_application_plugin_instance_id (application_plugin_instance_id),
  UNIQUE KEY uk_application_plugin_plugin_key
    (application_plugin_id, application_plugin_instance_key),
  UNIQUE KEY uk_application_plugin_default (default_marker)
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
