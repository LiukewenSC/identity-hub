# Proposal

## Why

当前 sample 种子共用基础种子的编号段（在 `10001` 之后续号，如 sample 用户为 `10002/10003`），后续每往基础种子加一行，sample 全部 ID 就要跟着改一遍。把 sample 种子改到每表从 `100001` 起独立编号后，基础段（`10001` 起）与 sample 段（`100001` 起）互不影响，新增初始化数据或演示数据都不用再 renumber 另一侧。

## What Changes

- `sample/sample-data.sql` 按表重新编号：每张表 sample 行从 `100001` 起顺序分配（用户、凭据、部门、关系、认证源、演示应用、准入、`seed_state` 同规则），表内交叉引用同步改。
- `scripts/db-init.sh` 生成的 sample 通知实例与通知设置 ID 由 `10001-10003` 改为 `100001-100003`（每表独立从 `100001` 起，与 SQL 侧同规则）。
- 基础种子 ID 不变（仍每表从 `10001` 起、根部门 `0` 例外）；运行时雪花 ID 不变。
- 更新 `DatabaseSchemaConventionTest` 与种子相关测试对 sample ID 段的断言；测试自建夹具的任意 ID 不动。
- 更新根 `README.md`、`AGENTS.md`、`sample/README.md` 中种子 ID 段描述。
- 已初始化的 sample 库不做原地改号：`seed_state` 守卫会使新版 sample SQL 被跳过，演示库须 `--reset` 重建后取得新 ID 段（开发/演示环境可接受）。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `database-baseline`: 种子主键分配规则由"基础+sample 共用一段续号"改为"基础段从 `10001`、sample 段从 `100001`"双段分配。
- `sample-environment`: 通知源示例 ID 段由 `10001-10003` 改为 `100001-100003`，与 sample 统一号段一致。

## Impact

- 数据：`sample/sample-data.sql`（逐行改号 + 交叉引用）、`scripts/db-init.sh`（通知/设置 ID）。
- 测试：`DatabaseSchemaConventionTest`（合并校验逻辑）、`ApplicationSeedTest`（sample 应用 id 下界）、`OidcAuthenticationPluginInstanceTest`（user1 的 userId 断言）。
- 文档：`README.md`、`AGENTS.md`、`sample/README.md` 的 ID 段表述。
- 规格：本变更 delta 修改 `database-baseline` 与 `sample-environment`，归档时同步主规格。
- 不变项：`relation/sql/data.sql`、`relation/sql/schema.sql`、基础种子测试断言、测试自建夹具 ID、运行时雪花分配。
