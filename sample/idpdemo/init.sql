-- identity-hub IdP sample 初始化：kw-idp-simple MySQL schema + 最小演示数据。
-- 源仓库: kw-idp-simple，源提交: 0f81dc8（MySQL 支持）。
-- 仅本地演示使用；生产部署请使用 IdP 自己的初始化流程。

-- ===================================================================
-- KW-IDP-Simple 表结构（MySQL 方言 · 生产环境使用）
-- 引擎：InnoDB，字符集：utf8mb4
-- ===================================================================

-- 用户表
CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',
    username VARCHAR(64) NOT NULL UNIQUE COMMENT '用户名',
    display_name VARCHAR(64) COMMENT '用户姓名',
    password VARCHAR(128) NOT NULL COMMENT '密码',
    email VARCHAR(128) COMMENT '邮箱',
    phone VARCHAR(128) COMMENT '手机号',
    status TINYINT DEFAULT 1 COMMENT '状态：0禁用 1启用',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted TINYINT DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除'
) COMMENT='用户表';

-- SSO应用表：一个应用只承载一种协议（sso_type），协议专有配置整体存于 protocol_config
CREATE TABLE IF NOT EXISTS application (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '应用ID',
    sso_type VARCHAR(16) NOT NULL COMMENT 'SSO协议类型：oauth2/oidc/saml，创建后不可变更',
    client_id VARCHAR(256) NOT NULL UNIQUE COMMENT '应用标识（双语义）：sso_type为oauth2/oidc时是OAuth client_id，为saml时是SP entityID',
    client_name VARCHAR(128) NOT NULL COMMENT '应用名称（双语义）：oauth2/oidc时是授权页展示名，saml时是SP展示名',
    sub VARCHAR(32) DEFAULT 'username' COMMENT '对外主体标识取用的用户字段（双语义）：oauth2/oidc时决定id_token与UserInfo的sub，saml时决定NameID：id/username/displayName/email/phone',
    protocol_config TEXT COMMENT '协议专有配置JSON：oauth2/oidc为{"clientSecret":..,"redirectUris":..,"grantTypes":..,"scopes":..,"requirePkce":..}，saml为{"acsUrl":..,"nameidFormat":..,"attributeMappings":[..],"spCertificate":..}',
    status TINYINT DEFAULT 1 COMMENT '状态：0禁用 1启用',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted TINYINT DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除'
) COMMENT='应用表';

-- 证书密钥对表（每个应用一套独立证书，持久化到数据库，通过application_id关联应用主键）
CREATE TABLE IF NOT EXISTS cert_key_pair (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '证书密钥对ID',
    application_id BIGINT NOT NULL UNIQUE COMMENT '关联application主键',
    public_key TEXT NOT NULL COMMENT 'Base64编码的公钥(X.509 SubjectPublicKeyInfo)',
    private_key TEXT NOT NULL COMMENT 'Base64编码的私钥(PKCS8)',
    certificate TEXT NOT NULL COMMENT 'Base64编码的X.509证书',
    modulus TEXT COMMENT 'RSA modulus (Base64 URL编码, JWKS使用)',
    exponent TEXT COMMENT 'RSA public exponent (Base64 URL编码, JWKS使用)',
    algorithm VARCHAR(32) DEFAULT 'RSA' COMMENT '加密算法',
    key_size INT DEFAULT 2048 COMMENT '密钥长度',
    not_before DATETIME COMMENT '证书生效时间',
    not_after DATETIME COMMENT '证书过期时间',
    status TINYINT DEFAULT 1 COMMENT '状态：0禁用 1启用',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted TINYINT DEFAULT 0 COMMENT '逻辑删除：0未删除 1已删除'
) COMMENT='证书表';

-- 应用历史版本表（记录应用的创建、修改、回滚历史）
CREATE TABLE IF NOT EXISTS application_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '历史记录ID',
    application_id BIGINT NOT NULL COMMENT '关联application.id',
    version INT NOT NULL COMMENT '版本号（从1开始递增）',
    referenced_version INT DEFAULT NULL COMMENT '引用版本号（回滚时记录来源版本，可为NULL）',
    operator_id BIGINT COMMENT '操作人ID',
    operator_name VARCHAR(64) COMMENT '操作人姓名',
    operation_type VARCHAR(32) NOT NULL COMMENT '操作类型：CREATE/UPDATE/ROLLBACK',
    sso_type VARCHAR(16) NOT NULL COMMENT 'SSO协议类型快照：oauth2/oidc/saml',
    client_id VARCHAR(256) NOT NULL COMMENT '应用标识快照（oauth2/oidc为client_id，saml为SP entityID）',
    client_name VARCHAR(128) NOT NULL COMMENT '应用名称快照',
    sub VARCHAR(32) COMMENT '主体标识取用的用户字段快照',
    protocol_config TEXT COMMENT '协议专有配置JSON快照',
    status TINYINT COMMENT '状态：0禁用 1启用',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    INDEX idx_application_id (application_id),
    INDEX idx_application_version (application_id, version)
) COMMENT='应用历史版本表';

-- 系统配置表（Key-Value形式，存储IdP系统级配置）
CREATE TABLE IF NOT EXISTS system_config (
     id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '配置ID',
     config_key VARCHAR(64) NOT NULL UNIQUE COMMENT '配置键',
     config_value TEXT COMMENT '配置值(JSON格式)',
     description VARCHAR(256) COMMENT '配置说明',
     create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) COMMENT='系统配置表';

INSERT IGNORE INTO sys_user (id, username, display_name, password, email, phone, status, create_time, update_time, deleted) VALUES (1, 'admin', '管理员', 'admin123', 'admin@example.com', '13111111111', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
INSERT IGNORE INTO application (id, sso_type, client_id, client_name, sub, protocol_config, status, create_time, update_time, deleted) VALUES (1, 'oidc', 'login-plugins-demo', 'Login Plugins Demo', 'username', '{"clientSecret":"fe6a7ec988284be6b423d653dc57290187f324d9146d4f74930ac37eb6892ede","grantTypes":"authorization_code","redirectUris":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback","requirePkce":true,"scopes":"openid profile email"}', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
INSERT IGNORE INTO application (id, sso_type, client_id, client_name, sub, protocol_config, status, create_time, update_time, deleted) VALUES (2, 'saml', 'identity-hub-sp', 'Identity Hub SAML', 'username', '{"acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback","attributeMappings":[{"samlAttr":"displayName","userAttr":"displayName"}],"nameidFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","spCertificate":null}', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
INSERT IGNORE INTO cert_key_pair (id, application_id, public_key, private_key, certificate, modulus, exponent, algorithm, key_size, not_before, not_after, status, create_time, update_time, deleted) VALUES (1, 2, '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', 'AM7sy6R8bpmufpN28V8i3O7gkbM3IWp5BehzfVq-zxZKtC-jftVLL-9JNll0lSue36Ie6M0pvi2nkZtyox0yWsPekKqNkm95mShyTP7l27ZhW3yHUhnRXvZlSsrV_Sym1lKhBP8f4BAAI63bBc-7wW7OF5EqBvixtaK15REQ7aZIwzBKlHwUF2_RwhaykfXVvcp06Y-ICayytRyCFXVUbwjw9MIF5VH5l222U6BeYTq7C06MLfW8f8EjfCfNLCOAiMrU3-bFyPzSaIxPvtTOuhEXXW0NCXOBLyXaDSIo9EWpJnfMdo0PCFJO4u6EGfIND6qE3vZpHdUiQmbvCr74g68', 'AQAB', 'RSA', 2048, '2026-12-07 02:06:30', '2027-12-07 02:06:30', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
