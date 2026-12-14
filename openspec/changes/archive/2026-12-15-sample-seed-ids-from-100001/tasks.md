# Tasks

## 1. sample 种子改号

- [x] 1.1 `sample/sample-data.sql` 按表从 `100001` 重新编号（用户、凭据、部门、用户部门关系、认证源、演示应用、应用准入、`seed_state`），同步表内交叉引用（`user_id`、`dept_id`）；验证：在临时库执行 `--include-sample --reset` 初始化后，各表 sample 行 id 均在 `100001` 起顺序段内且引用齐全，重复执行初始化行数不变
- [x] 1.2 `scripts/db-init.sh` 通知实例与通知设置 ID 由 `10001-10003` 改为 `100001-100003`（每表独立）；验证：`--include-sample` 后启用类的通知实例/设置行 id 落在 `100001` 段，`bash -n` 通过

## 2. 测试与文档同步

- [x] 2.1 更新种子依赖断言：`DatabaseSchemaConventionTest`（分段校验：基础首行 10001、sample 首行 100001、区段规则）、`ApplicationSeedTest`（sample 应用 id 下界）、`OidcAuthenticationPluginInstanceTest`（user1 userId）；验证：三类测试通过（DB 测试以本机 MySQL 实跑）
- [x] 2.2 更新文档 ID 段表述：`README.md`、`AGENTS.md`、`sample/README.md`（如涉及 sample 号段处）；验证：全仓检索（排除 archive 与测试夹具）无"sample 从 10001 续号"旧表述残留

## 3. 归档准备

- [x] 3.1 `openspec validate sample-seed-ids-from-100001` 通过，两份 delta 需求名与主规格逐字一致；验证命令输出 valid 且无 issue

## Workflow follow-up

- 实现与验证完成后归档本变更并同步 `database-baseline`、`sample-environment` 主规格；归档后复查主规格无旧号段表述（"从基础行之后续号"、`10001-10003` 通知示例）。
- 已初始化的本地演示库须 `--reset` 重建才能取得新 sample 号段，README/提交说明中提示。
