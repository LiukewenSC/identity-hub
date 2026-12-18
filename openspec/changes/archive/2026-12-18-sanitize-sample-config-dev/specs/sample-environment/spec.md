# Spec Delta

## MODIFIED Requirements

### Requirement: Sample 通知源必须由配置驱动

Sample 的邮件、短信与 ServerChan 通知源 SHALL 默认不写入；`scripts/db-init.sh --include-sample` MUST 读取 `sample/config.properties`，并在存在时用 `sample/config-dev.properties` 覆盖。仓库内 `sample/config-dev.properties` MUST 为脱敏模板：全部 `enabled` MUST 为 `false`，敏感项 MUST 为占位值且 MUST NOT 包含真实凭据或真实邮箱；本地真实配置 MUST 通过 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件覆盖（存在时替代仓库内模板），MUST NOT 提交到仓库。启用某通知源时 MUST 校验其必填字段并写入 `notification_plugin_instance`（每表种子 ID 从 `100001` 起）与可选 `notification_setting`；未启用时 MUST NOT 写入该实例。

#### Scenario: 默认不写入通知源

- **WHEN** 操作者使用仓库默认的 `sample/config.properties` 与脱敏 `sample/config-dev.properties` 执行 `--include-sample`
- **THEN** `notification_plugin_instance` MUST 不包含 sample 通知实例
- **AND** 管理端通知源页 MUST 显示“该插件还没有配置”

#### Scenario: 入库模板已脱敏

- **WHEN** 操作者检查仓库内 `sample/config-dev.properties`
- **THEN** 全部 `enabled` MUST 为 `false`
- **AND** SMTP 用户名/密码、发件地址、ServerChan SendKey 与默认系统收件人 MUST 为占位值（如 `xxxxx`）
- **AND** 文件 MUST NOT 包含真实凭据或真实邮箱

#### Scenario: config-dev 启用通知源

- **WHEN** 操作者在本地配置（`sample/config-dev.properties` 或 `IDENTITY_HUB_CONFIG_DEV` 指定的仓库外文件）启用邮件、短信与 ServerChan 并执行 `--include-sample`
- **THEN** 三类通知实例 MUST 以 `100001-100003` 写入且 `enabled=1`
- **AND** `notification_plugin_attributes` MUST 为合法 JSON
- **AND** 配置的默认通知源与系统收件人 MUST 写入 `notification_setting`

#### Scenario: 通知配置不完整

- **WHEN** 某通知源 `enabled=true` 但缺少必填字段或字段格式非法
- **THEN** `db-init.sh` MUST 失败并指出配置键
- **AND** MUST NOT 写入半套通知实例
