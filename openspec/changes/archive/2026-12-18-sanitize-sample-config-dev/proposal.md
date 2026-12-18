# Proposal

## Why

`sample/config-dev.properties` 当前被跟踪且包含本地真实 SMTP/ServerChan 凭据与个人邮箱，并已随历史提交推送到远端；多处文档却宣称其已 gitignore。需求方决定不删除该文件，而是保留为入库脱敏模板（`enabled=false`、敏感项 `xxxxx`），同时清理 Git 历史并统一演示邮箱，以准备推送 GitHub。

## What Changes

- `sample/config-dev.properties` 原地脱敏：4 个 `sample.*.enabled` 改为 `false`；SMTP 用户名/密码、发件地址、ServerChan SendKey、默认系统收件人改为 `xxxxx`；标题与相关文档同步说明为脱敏模板，本地真实值通过 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件。
- 使用 `git filter-repo --replace-text` 清理全部 Git 历史中的真实 SMTP 密码、SendKey 与旧邮箱（保留提交信息、提交日期与 merge 拓扑；受影响提交哈希重算），当前其他文件中演示用户邮箱统一改为 `kewen@example.com`。
- 修订 `sample-environment` 规格与相关文档：`sample/config-dev.properties` 不再要求被 gitignore，改为入库脱敏模板；真实密钥不得提交，本地通过 `IDENTITY_HUB_CONFIG_DEV` 覆盖；更新 `docs/Bug修复跟踪.md` 的 BUG-064 记录。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `sample-environment`：修改「Sample 通知源必须由配置驱动」要求，将 `sample/config-dev.properties` 从 gitignored 本地文件改为入库脱敏模板，并允许通过 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件覆盖。

## Impact

- 配置与文档：`sample/config-dev.properties`、`sample/config.properties`、`sample/README.md`、`README.md`、`AGENTS.md`、`scripts/lib/common.sh` 注释、`host/identity-hub-sso-impl/src/main/resources/static/index.html`、`docs/Bug修复跟踪.md`。
- 样例数据与测试：`sample/sample-data.sql` 与 `UserDirectoryAutoConfigurationTest` 中的演示用户邮箱改为 `kewen@example.com`；历史归档文档同步替换旧邮箱。
- Git 历史与本地仓库：重写 `ec674a9` 起的受影响提交、清理旧对象与 `.git` 残留；不推送远程。
- 不涉及后端/API/数据库结构变更。
