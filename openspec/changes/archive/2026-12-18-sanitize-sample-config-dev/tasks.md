# Tasks

## 1. 备份与历史清理

- [x] 1.1 将原始 `sample/config-dev.properties`、仓库全量 bundle 与元数据备份到仓库外临时目录，清理 `.git` 中 `._*` 垃圾文件、非法 `._master` ref 与无对应 `.idx` 的 pack。
- [x] 1.2 使用 `git filter-repo --replace-text` 替换全部历史中的旧 SMTP 密码、ServerChan SendKey（→ `xxxxx`）与旧邮箱（→ `kewen@example.com`），不删除 `sample/config-dev.properties` 路径；验证：当前与可达历史检索旧值均为 0，提交信息/日期/merge 拓扑保留。
- [x] 1.3 清理重写后的 reflog、旧 pack 与 multi-pack-index 残留并执行 gc，确认仓库连通性正常。

## 2. 当前文件脱敏与文档口径

- [x] 2.1 `sample/config-dev.properties`：4 个 `enabled` 均改为 `false`，SMTP 用户名/密码、发件地址、ServerChan SendKey、默认系统收件人均改为 `xxxxx`，更新文件头注释。
- [x] 2.2 确认当前 8 个文件（文档、静态页、测试、openspec 归档、`sample-data.sql`）中演示用户邮箱均为 `kewen@example.com`。
- [x] 2.3 更新 `.gitignore` 注释、`AGENTS.md`、`README.md`、`sample/README.md`、`sample/config.properties` 注释、`scripts/lib/common.sh` 注释与静态页提示，统一为入库脱敏模板 + `IDENTITY_HUB_CONFIG_DEV` 仓库外覆盖口径。

## 3. OpenSpec 与 Bug 记账

- [x] 3.1 创建 OpenSpec 变更 `sanitize-sample-config-dev`，修订 `sample-environment` 规格中 config-dev 必须被 gitignore 的旧要求，改为入库脱敏模板要求。
- [x] 3.2 更新 `docs/Bug修复跟踪.md` 中 BUG-064 的汇总状态与详情修复/验证记录。

## 4. 验证与归档

- [x] 4.1 执行本地可运行验证：全仓当前文件与可达历史检索旧值均为 0；三个 shell 脚本 `bash -n` 通过；`openspec validate sanitize-sample-config-dev` 通过；`UserDirectoryAutoConfigurationTest` 编译通过并已同步 `kewen@example.com` 断言，因本机缺少 `IDENTITY_HUB_TEST_MYSQL_URL` 未执行（环境依赖，不视为通过）。
- [x] 4.2 归档本变更并同步 `openspec/specs/sample-environment/spec.md`，确认主规格不再要求 config-dev 被 gitignore。

## Workflow follow-up

- 实现与验收完成后归档本变更（`openspec archive`），确认 `sample-environment` 主规格已吸收脱敏模板口径。
- 远程推送、Gitee 历史强推/重建与旧凭据轮换由操作者另行确认。
