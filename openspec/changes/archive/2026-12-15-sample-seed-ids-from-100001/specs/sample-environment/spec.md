# Spec Delta

## MODIFIED Requirements

### Requirement: Sample 通知源必须由配置驱动

Sample 的邮件、短信与 ServerChan 通知源 SHALL 默认不写入；`scripts/db-init.sh --include-sample` MUST 读取 `sample/config.properties`，并在存在时用 `sample/config-dev.properties` 覆盖（该文件 MUST 被 gitignore）。启用某通知源时 MUST 校验其必填字段并写入 `notification_plugin_instance`（每表种子 ID 从 `100001` 起）与可选 `notification_setting`；未启用时 MUST NOT 写入该实例。

#### Scenario: 默认不写入通知源

- **WHEN** 操作者只使用 `sample/config.properties` 执行 `--include-sample`
- **THEN** `notification_plugin_instance` MUST 不包含 sample 通知实例
- **AND** 管理端通知源页 MUST 显示“该插件还没有配置”

#### Scenario: config-dev 启用通知源

- **WHEN** 操作者在 `sample/config-dev.properties` 启用邮件、短信与 ServerChan 并执行 `--include-sample`
- **THEN** 三类通知实例 MUST 以 `100001-100003` 写入且 `enabled=1`
- **AND** `notification_plugin_attributes` MUST 为合法 JSON
- **AND** 配置的默认通知源与系统收件人 MUST 写入 `notification_setting`

#### Scenario: 通知配置不完整

- **WHEN** 某通知源 `enabled=true` 但缺少必填字段或字段格式非法
- **THEN** `db-init.sh` MUST 失败并指出配置键
- **AND** MUST NOT 写入半套通知实例
