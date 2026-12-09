# Proposal

## Why

`sso-server` 当前同时使用两套分包轴：`admin`、`application`、`notification`、`cache` 按功能/基础设施分包，而 `controller`、`service`、`model`、`repository`、`store`、`resolver`、`filter` 按技术层分包。登录相关 40 多个类散落在 8 个包，`model` 同时承载登录态、会话、认证轨迹、三种插件实例和 `ApiResult`，`repository` 同时承载认证源、应用实例、通知源和通知设置。按业务定位代码需要在多个包之间跳转，包边界也无法约束依赖方向。

刚完成 MyBatis-Plus 持久化迁移，仓储实现和实体/Mapper 已集中到新的持久化结构；工程仍处于开发阶段、尚未发布，适合一次性完成包结构规整，不需要保留兼容路径。

## What Changes

- 将 `sso-server` 顶层包调整为功能优先：`login`、`authentication`、`application`、`notification`、`admin`、`cache`、`web`、`error`、`config`。
- 业务功能内部统一为 `api`、`service`、`domain`、`repository` 或 `store`、`config`；`login` 额外保留 `web` 存放登录态参数解析。
- `admin` 保持独立交付层，保留 `user`、`department`、`authentication`、`application`、`notification`、`pluginconfig` 子包；`admin` 可以依赖业务功能，业务功能不得依赖 `admin`。
- `store` 与 `repository` 保持分离：`store` 承载缓存中的短期权威状态，`repository` 承载数据库持久配置。
- 将 MyBatis 实体、Mapper、Repository 实现迁入对应功能的 `repository` 包；用功能自己的 `*PersistenceConfiguration` 和 `@MapperScan` 替代主类中的集中扫描。
- 将 `ApiResult`、`GlobalExceptionHandler`、过滤器、Cookie 管理等通用 Web 类型迁入 `web`；将通用异常迁入 `error`；将 `AppProperties` 保留在 `config`。
- 删除无引用的 `FinishAuthRequest`、`TokenResponse`、`UndoRequest`。
- `IdentityHubServerApp` 保留在 `com.cu.sso.server` 根包，保证组件扫描范围不变。

**BREAKING**：无。本次只调整内部包结构，不改变 REST 契约、错误码、JSON 载荷、数据库 schema、登录流程或部署方式。

## Capabilities

### New Capabilities

无。本次是纯结构重构，不新增系统行为；`.openspec.yaml` 设置 `skip_specs: true`。

### Modified Capabilities

无。现有能力的行为要求不变，不创建 delta spec。

## Impact

- 代码：`sso-server` 主代码与测试代码的包声明、import、ArchUnit 规则、测试夹具和 `@MapperScan` 配置。
- API：无变化。
- 依赖：不新增或删除 Maven 依赖。
- 数据：不修改 schema、不迁移数据。
- 风险：机械搬迁可能遗漏 `@MapperScan`、Spring 组件扫描、测试包路径或架构规则；通过分阶段迁移和 `mvn -q verify` 收口。
