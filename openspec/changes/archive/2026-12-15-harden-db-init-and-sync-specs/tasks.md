# Tasks

## 1. 脚本修复

- [x] 1.1 `scripts/sample-run.sh`：`--init-only` 跳过运行时工具与三端 jar 存在性检查（检查移入非 `--init-only` 路径，端口检查现状不变）；验证：在未构建 Hub jar 的工作树执行 `bash scripts/sample-run.sh --init-only`（指向临时测试库）完成基础+sample 初始化并退出 0，不启动任何进程
- [x] 1.2 `scripts/lib/common.sh` 的 `detect_legacy_seed`：改为任一旧分段主键标记命中即拒绝——`ud_user.id=30001`（不再按用户名查）、`authz_permission_system.id=70001`、`seed_state.id>=90000`，目标表不存在按未命中处理；验证：在临时库手工造数（管理员改名后 id=30001、仅旧权限系统行、仅旧 seed_state 行各一例）无 `--reset` 均被拒并提示 `--reset`，`--reset --yes` 后初始化成功，新库重复执行不被误拒
- [x] 1.3 `scripts/saml-application-live-e2e.ps1`：默认 `SampleBaseUrl` 由 `http://localhost:8080` 改为 `http://localhost:8081`，注释中的先决条件端口同步；验证：`grep 8080 scripts/saml-application-live-e2e.ps1` 无残留默认值，脚本能以默认参数连到 sample-run 启动的 SP

## 2. 文档补正

- [x] 2.1 `sample/README.md`：补两处说明——(a) 初始化后改端口/回调/证书/密码等种子值，仅改 SQL 文件不会在重跑初始化时生效（`seed_state` 守卫），须 `--reset` 重建或在管理端修改对应实例；(b) 只启动 identity-hub 的路径为先执行 `db-init.sh`（基础种子）再手工启动 Hub jar，`sample-run.sh` 固定为 sample 三端入口；验证：文档命令可照抄执行，`db-init.sh` + 手工 `java -jar` 启动 Hub 健康检查通过
- [x] 2.2 规格文本落点确认：`database-baseline` 与 `sample-environment` delta 已在本变更中创建（SP=8081、无-sample 场景删除、空库启动口径降格、旧种子标记口径）；验证：`openspec validate harden-db-init-and-sync-specs` 通过，两份 delta 的需求名与前置变更 delta 逐字一致

## 3. 集成验证

- [x] 3.1 全量校验：`bash -n scripts/db-init.sh scripts/sample-run.sh scripts/sample-stop.sh scripts/lib/common.sh` 通过；`mvn -q -pl :identity-hub-sso-impl -am test -Dtest=DatabaseSchemaConventionTest -Dsurefire.failIfNoSpecifiedTests=false` 通过（规则：本机 PowerShell 下该 `-D` 参数须加引号）
- [x] 3.2 sample 闭环回归：在临时库执行 `sample-run.sh --reset --yes`，IdP→Hub→SP 三健康检查通过后停止；验证：`sample/sample-data.sql` 演示用户可登录 Hub、SP `/login.html` 可达，停止后无残留 Java 进程

## Workflow follow-up

- 归档顺序：先归档 `rebuild-init-and-sample-environment` 并同步主规格，检查 `openspec/specs/database-baseline` 已无 `spring.sql.init`/`id=30001` 残留文本、`openspec/specs/sample-environment` 已生成；再归档本变更并二次同步纠偏文本；每步归档后运行 `openspec validate` 与 `openspec list --json` 复核。
- 归档后复查：全仓 grep（排除 `openspec/changes/archive/` 与测试夹具自造数据）无 `localhost:8080` 环境口径、旧 `relation/sql/sample-data.sql` 路径与 `DataInitializer` 活引用残留。
