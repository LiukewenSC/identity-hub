# Spec Delta

## ADDED Requirements

### Requirement: 邮箱验证码插件必须提供管理面配置 schema

邮箱验证码插件 SHALL 随插件 JAR 提供 `META-INF/authentication-plugin/system_plugin_email_code/schema.json`，声明 SMTP 主机、端口、SSL、STARTTLS、用户名、密码、超时、发件人、主题与验证码参数。`smtpPassword` MUST 作为只写密钥字段，管理详情 MUST 只返回其已配置状态；创建和更新 MUST 按 schema 校验必填字段、类型与取值范围。

#### Scenario: 管理端读取邮箱验证码配置字段

- **WHEN** 管理员选择邮箱验证码插件创建认证源
- **THEN** 管理页 MUST 按 schema 展示全部 SMTP 与验证码配置字段
- **AND** `smtpPassword` MUST 以只写控件展示
- **AND** 已配置密码的实例详情 MUST 只返回已配置状态

#### Scenario: 仅通过管理端完成 SMTP 配置

- **WHEN** 管理员在管理端填写 SMTP 主机、端口、发件人与验证码参数并保存
- **THEN** 系统 MUST 将配置持久化到该实例的私有配置
- **AND** 邮箱验证码发送 MUST 使用该实例配置
- **AND** 系统 MUST NOT 要求本地 `data/email-code-config.json` 才能发送

#### Scenario: 管理端更新保留已配置密码

- **WHEN** 管理员修改 SMTP 主机或验证码参数但未输入新密码
- **THEN** 系统 MUST 保留原 SMTP 密码
- **AND** 详情 MUST 继续显示密码已配置

#### Scenario: 默认实例通过实例 attributes 提供 SMTP 配置

- **WHEN** 使用全新数据库启动服务并查看 `email-code` 实例
- **THEN** 该实例的 `auth_plugin_attributes` MUST 包含 SMTP 主机、端口、加密方式、账号、密码、发件人与验证码参数
- **AND** 系统 MUST NOT 依赖 `data/email-code-config.json` 等实例外文件才能发送验证码

#### Scenario: 缺少邮件必填配置

- **WHEN** 管理员创建邮箱验证码实例时缺少 SMTP 主机、端口或发件人
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段与错误类型
