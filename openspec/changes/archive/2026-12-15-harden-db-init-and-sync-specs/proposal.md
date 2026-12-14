# Proposal

## Why

审查 `rebuild-init-and-sample-environment`（代码与 SQL 已落地、任务全绿）发现一批收口缺口：主规格未同步归档、delta 规格与实现漂移（SP 端口 8080 幽灵文本、`sample-run.sh` 无 sample 场景不存在、「数据库未初始化」明确错误无实现）、`sample-run.sh --init-only` 被 jar 存在性检查挡死、旧库检测只认单个管理员行、SAML e2e 脚本默认端口仍为 8080。先把这些收干净，再归档前置变更同步主规格，避免把错误规格同步进 `openspec/specs/`。

## What Changes

- 修正 delta 规格漂移：SP 端口统一 `8081`；删除 `sample-run.sh`「不启用 sample 只启动 Hub」场景（实现写死 `--include-sample`，Hub-only 启动回归 `db-init.sh` + 手工启动 jar 的文档路径）；「应用启动不写库」场景从"明确的数据库未初始化错误"降格为"启动失败"（不新增启动期探活，实现以缺表自然失败）。
- 修复 `scripts/sample-run.sh --init-only`：jar 与运行时工具检查只在真正启动进程时执行；`--init-only` 只要求 MySQL 客户端与配置可用。
- 加固旧库检测（`scripts/lib/common.sh` 的 `detect_legacy_seed`）：由仅查 `admin` 用户名对应 `id=30001`，扩大为任一旧分段主键标记命中即拒绝并提示 `--reset`（管理员改名后的旧库不再被静默"成功"）。
- 修正 `scripts/saml-application-live-e2e.ps1` 默认 SP 地址为 `http://localhost:8081`，与 sample 环境定版一致。
- 文档补正（`sample/README.md`）：明确初始化后修改端口/回调/证书/密码等种子值时，仅改 SQL 文件不会在重跑时生效（`seed_state` 守卫），须 `--reset` 或在管理端修改实例。
- 归档顺序：先修正 `rebuild-init-and-sample-environment` 的 delta 或经本变更 delta 纠正，再归档前置变更并同步主规格，最后归档本变更；归档后 `openspec/specs/` 与实现一致（`sample-environment` 入主规格、旧 `spring.sql.init`/`id=30001` 文本消除）。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `database-baseline`: 「应用启动不写库」场景的失败口径与实现对齐（缺表时启动失败，不承诺专用错误文案）；重申种子删除不复活对根部门与内置权限系统的存在性守卫例外。
- `sample-environment`: SP 健康端口更正为 8081；`sample-run.sh` 固定为 sample 环境启动入口，删除其无-sample 场景；`--init-only` 不依赖三端 jar。

## Impact

- 规格：`openspec/changes/harden-db-init-and-sync-specs/specs/{database-baseline,sample-environment}/spec.md`，以及归档时同步 `openspec/specs/`（含新增 `sample-environment` 主规格）。
- 脚本：`scripts/sample-run.sh`、`scripts/lib/common.sh`、`scripts/db-init.sh`（旧库检测调用点不变）、`scripts/saml-application-live-e2e.ps1`。
- 文档：`sample/README.md`（种子值修改生效方式、Hub-only 启动路径说明）。
- 不改：`relation/sql/*`、`sample/sample-data.sql`、`sample/idpdemo/*` 的数据与 ID；不改应用代码；不改变初始化的成功路径行为（均为收口修复）。
- 明确不在本变更范围（审查记录，另行决策）：通知/email 配置重跑覆盖与复活语义、IdP `idp.demo.*` 残留配置、`docs/登录流程详解.md` 遗留文档、临时 SQL 文件失败残留、运行时密码上命令行。
