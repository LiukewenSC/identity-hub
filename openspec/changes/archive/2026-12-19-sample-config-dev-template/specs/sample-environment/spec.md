# Spec Delta

## MODIFIED Requirements

### Requirement: Sample 通知源必须由配置驱动

Sample 的邮件、短信、ServerChan 通知源与邮箱验证码 SMTP 配置 SHALL 默认不写入；`db-init.sh --include-sample` MUST 读取 `sample/config.properties`，存在本地 `sample/config-dev.properties` 时覆盖（`IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件时替代）。仓库仅提供脱敏模板 `sample/config-dev.properties.template`（全禁用、占位值、默认设置留空），本地 `sample/config-dev.properties` MUST 被 gitignore 且不入库。本地配置缺失 MUST 正常初始化成功并跳过可选配置数据；显式启用 MUST 在写库前校验必填/占位/格式，失败指出配置键且不写半套数据；启用成功写入通知实例（ID 自 `100001`）与可选默认设置；始终种入的两个 sample 邮箱认证源行保持现状。

#### Scenario: 默认不写入通知源

- **WHEN** 操作者使用仓库默认 `sample/config.properties` 且未创建本地 `sample/config-dev.properties`（且未设置可用的 `IDENTITY_HUB_CONFIG_DEV`）执行 `--include-sample`
- **THEN** 初始化 MUST 成功且 MUST NOT 报错
- **AND** `notification_plugin_instance` MUST 不包含 sample 通知实例
- **AND** `notification_setting` MUST NOT 写入 sample 默认通知设置
- **AND** `email-code` 认证源 MUST 保持未启用且 MUST NOT 写入占位 SMTP 配置
- **AND** 始终种入的 `email-code` 禁用行与 `email-code-notification` 启用行 MUST 保持现状
- **AND** 管理端通知源页 MUST 显示“该插件还没有配置”

#### Scenario: 入库模板已脱敏

- **WHEN** 操作者检查仓库内模板与忽略规则
- **THEN** 仓库 MUST 仅提供 `sample/config-dev.properties.template`
- **AND** `sample/config-dev.properties` MUST 被 gitignore 且 MUST NOT 被跟踪
- **AND** 模板全部 `enabled` MUST 为 `false`
- **AND** SMTP 用户名/密码、发件地址、ServerChan SendKey 与默认系统收件人 MUST 为空或占位值（如 `xxxxx`），且默认通知设置项 MUST 留空
- **AND** 模板 MUST NOT 包含真实凭据或真实邮箱

#### Scenario: 原样复制模板不实例化数据

- **WHEN** 操作者将 `sample/config-dev.properties.template` 原样复制为 `sample/config-dev.properties` 后执行 `--include-sample`
- **THEN** 初始化 MUST 成功
- **AND** 所有 sample 可选源 MUST 保持未启用
- **AND** MUST NOT 写入通知实例、通知设置或任何占位凭据

#### Scenario: config-dev 启用通知源

- **WHEN** 操作者在本地配置（`sample/config-dev.properties` 或 `IDENTITY_HUB_CONFIG_DEV` 指定的仓库外文件）启用邮件、短信与 ServerChan 并完整填写必填字段后执行 `--include-sample`
- **THEN** 三类通知实例 MUST 以 `100001-100003` 写入且 `enabled=1`
- **AND** `notification_plugin_attributes` MUST 为合法 JSON
- **AND** 配置的默认通知源与系统收件人 MUST 写入 `notification_setting`
- **AND** `email-code` 认证源 MUST 启用且写入对应 SMTP 配置

#### Scenario: 通知配置不完整

- **WHEN** 某配置 `enabled=true` 但缺少必填字段、字段格式非法或必填项仍为占位值 `xxxxx`
- **THEN** `db-init.sh` MUST 失败并指出配置键
- **AND** MUST NOT 写入与该次配置相关的任何半套数据（包括其他已启用源的实例与邮箱验证码 SMTP 更新）
