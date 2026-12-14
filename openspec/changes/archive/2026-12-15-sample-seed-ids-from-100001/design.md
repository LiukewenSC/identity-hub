# Design

## Context

见 `proposal.md` 的 Why。当前基础种子每表从 `10001` 起（`relation/sql/data.sql`），sample 种子在同一号段内续号（`sample/sample-data.sql`，如用户 `10002/10003`、应用 `10003-10005`、`seed_state` `10006-10009`）。基础段已用至 `10005`（`seed_state`），后续新增基础行将不断顶推 sample 编号。

## Goals / Non-Goals

**Goals:**

- 基础段与 sample 段解耦：各自从固定起点（`10001` / `100001`）按表顺序分配，新增行不触发另一侧改号。
- 改号覆盖全部 sample 数值键：SQL 种子行主键与表内交叉引用、脚本生成的通知/设置行。

**Non-Goals:**

- 不改基础种子 ID、不改字符串业务键（`identity-hub-oidc-demo` 等实例标识不变，准入表按字符串引用应用，故准入行只改自身 `id`）。
- 不改运行时雪花分配与 `10000-99999` 保留区段对运行时数据的禁令。
- 不改测试自建夹具中任意选取的 ID（与种子无耦合）。

## Decisions

### 1. 每表重启而非整体平移

sample 每张表从 `100001` 独立起号（用户表 user1=`100001`、kewen=`100002`；部门表研发=`100001`、运维=`100002`、财务=`100003`；凭据/关系/认证源/应用/准入/`seed_state` 同理）。镜像基础段"每表从固定起点顺序分配"的规则，便于阅读与校验（`DatabaseSchemaConventionTest` 按表断言首行）。

替代方案：整体加偏移（旧 sample id +90000）。放弃原因是各表偏移不一致时仍需逐表算术，且读不出"第几个 sample 行"。

### 2. 号段合法性口径同步更新

规格中"每张表第一个种子行 `id` MUST 为 `10001`"改为按段断言：基础段首行 `10001`、sample 段首行 `100001`；"sample 从基础行之后续号"改为"sample 从 `100001` 起号、与基础段不复用"。`100001+` 位于保留区段之外，但为远小于雪花量级的固定小整数，与运行时分配无碰撞可能。

### 3. 存量 sample 库须重建

已执行过旧版 sample 种子的库，其 `seed_state` 键已存在，新版 `sample-data.sql` 会被守卫跳过，旧 ID 行保留且仍可运行（业务键均为字符串）。演示/开发库以 `--reset` 重建取得新号段；不提供原地改号脚本（改号需全表联动更新，无生产价值）。

## Risks / Trade-offs

- **改号漏改交叉引用** → 验证阶段在临时库执行基础+sample 初始化后逐表核对行数与引用（用户/凭据/部门关系齐全），并重跑幂等。
- **测试硬编码旧 ID** → 全仓检索数值 ID 引用，仅更新种子依赖断言（`ApplicationSeedTest` 下界、`OidcAuthenticationPluginInstanceTest` 的 user1 userId、`DatabaseSchemaConventionTest` 合并逻辑）。

## Migration Plan

1. 改 `sample/sample-data.sql`、`scripts/db-init.sh` 与测试断言、文档表述。
2. 临时库验证：`db-init.sh --include-sample --reset` 后查询各表 sample 行 ID 段正确，重复执行幂等。
3. 归档本变更同步主规格；已存在的本地 sample 库由使用者按需 `--reset` 重建。

## Open Questions

无。
