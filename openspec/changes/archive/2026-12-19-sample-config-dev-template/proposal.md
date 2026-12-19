# Proposal

## Why

仓库此前将本地覆盖配置 `sample/config-dev.properties` 以脱敏模板形式入库并纳入规格，部署者在受跟踪文件中填写真实 SMTP/ServerChan 凭据时容易再次把密钥带回版本库；同时“未创建配置”与“原样复制模板”两种未填场景行为不一致：可能写入 `xxxxx` 占位凭据、写入指向不存在实例的 `notification_setting`，或在 ServerChan 校验处报错并留下半套已更新数据。

## What Changes

- 仓库仅保留 `sample/config-dev.properties.template` 作为脱敏模板；`sample/config-dev.properties` 改为本地文件并由 `.gitignore` 忽略，由部署者按模板自行复制填写。
- 模板恢复为默认全部 `sample.*.enabled=false`，敏感项仅保留占位值（`xxxxx`），`sample.notification.default-*` 留空；原样复制模板不会写入通知实例或默认设置。
- `scripts/db-init.sh --include-sample`（以及调用它的 `sample-run.sh`）在未创建 `sample/config-dev.properties`、且 `IDENTITY_HUB_CONFIG_DEV` 未指向可用文件时照常初始化成功，跳过 config-dev 控制的邮箱验证码 SMTP 更新、通知插件实例与通知设置数据，并输出可复制模板的提示。
- 保持严格校验：显式 `sample.*.enabled=true` 但必填字段缺失或仍为占位值（`xxxxx`）时失败并指出配置键；非占位但格式非法同样失败。校验在任何配置写库前完成，失败不留下半套数据。
- Sample 始终种入的 `email-code` 禁用占位认证源与启用的 `email-code-notification` 认证源保持现状，本次不按配置按需实例化。
- 同步修订 `sample-environment` 规格及 README、AGENTS、sample 文档、配置/脚本注释与前端静态提示中的旧“入库模板”口径。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `sample-environment`: 通知源配置契约从“入库脱敏 `sample/config-dev.properties` 模板”改为“仓库仅提供 `sample/config-dev.properties.template`，本地 `sample/config-dev.properties` 被 gitignore”；新增缺失配置成功初始化并跳过可选数据的行为，明确未填/占位值不实例化对应数据、显式启用配置不完整必须失败且不得写入半套数据。

## Impact

- 配置与脚本：`sample/config-dev.properties.template`、`sample/config.properties`、`scripts/lib/common.sh`、`scripts/db-init.sh`、`.gitignore` 注释
- 规格与文档：`openspec/specs/sample-environment/spec.md`、`AGENTS.md`、`README.md`、`sample/README.md`、`host/identity-hub-sso-impl/src/main/resources/static/index.html`（若改动前端静态文件需重建产物）
- 无数据库结构、运行时 API 与生产部署配置变更；非 sample 初始化路径不受影响
