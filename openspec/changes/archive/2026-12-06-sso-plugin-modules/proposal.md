# Proposal

## Why

认证源目前只做到了"接口插件化"，没有做到"模块插件化"：`OidcPlugin` 构造器注入的 9 个依赖中有 6 个是主模块的仓储与服务，插件直接读写 `auth_trace`、直接读主模块 `AppProperties` 与 `ErrorCode`。新增一种认证方式必须在主模块工程内编写，无法独立发布。

更严重的是这条边界同时是信任边界：认证轨迹的一次性凭据不变量（`authenticationPluginId` / `enterpriseAuthId` / `PENDING` 归属校验）目前托管在插件代码里。第三方插件只要跳过校验直接调用 `updateAuthResult`，就能把一条不属于自己的 PENDING 轨迹改写为认证成功。把轨迹读写权收归主模块，解耦与加固是同一刀。

## What Changes

- 单 Maven 模块 `com.cu:login-demo` 拆为父子结构：聚合父工程 `cu-sso`，下挂主模块 `sso-server` 与插件模块 `authentication-plugin-core`、`authentication-plugin-oidc`、`authentication-plugin-password`
- 新增 `authentication-plugin-core`：纯 Java，零 Spring、零 JDBC 依赖，承载插件侧契约（`AuthenticationPlugin` 及其分支接口、跨边界模型）与宿主回调契约（本地账号解析、凭据校验、运行时引导）
- 认证轨迹的读写权收归主模块：插件不再获得 `AuthTraceRepository`，也不再获得含 `passwordHash` 的 `UdAccount`
- **BREAKING**（仅内部 SPI）跳转型认证回调改为两阶段：插件先 `resolveTraceId`，主模块定位并校验轨迹，再以 `evaluateCallback(request, traceView)` 交给插件求值协议；原 `handleCallback` 改名
- OIDC 协议上下文（`oidc_auth_context`）归属 OIDC 插件模块：建表、读写与一次性消费全部在插件内，主模块 `schema.sql` 移除该表定义
- 主模块包名 `com.cu.sso.*` → `com.cu.sso.server.*`；`com.cu.sso.plugin.*` 命名空间归 core 与插件模块使用。因主模块扫描根收窄，插件必须通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自注册
- `nimbus-jose-jwt` 依赖从主 pom 移入 `authentication-plugin-oidc`；`spring-security-crypto` 保留在主模块（BCrypt 位于宿主侧凭据校验实现）
- 明确排除：`application/` 应用插件 SPI（`ApplicationPlugin` / CSRD）本变更不动；不编写任何 SAML 代码，SAML 仅作为 SPI 的形状校验依据；`buildAuthUrl` 返回类型保持 `String`
- 保持不变：对外 HTTP 接口路径与响应结构、`login-demo.*` 配置前缀与既有表名、前端代码、`local-user-field-mapping` 的映射与账号状态校验行为

## Capabilities

### New Capabilities

- `authentication-plugin-spi`: 认证源插件与宿主之间的构建边界与运行时契约——插件侧接口与跨边界模型、宿主必须提供的回调能力、认证轨迹与插件私有状态的归属、插件发现与注册方式、插件失败语义到宿主错误码的映射

### Modified Capabilities

- `oidc-authentication-source`: 跳转型认证接入改为"插件解析轨迹标识 → 宿主校验轨迹 → 插件求值协议"两阶段；协议上下文归属插件私有存储且解析阶段不得消费；轨迹回填与上下文消费必须在宿主事务内原子完成
- `authentication-source-instance`: 实例配置改为通过宿主侧中立视图交付插件，`user_field_mapping` 不再暴露给插件，本地账号定位改由宿主回调能力承担

## Impact

**代码**：108 个主源文件、22 个测试文件。整块搬移约 20 个文件（`oidc/` 8 个、`OidcPlugin`、`OidcAuthContext` 及其仓储、`OidcProtocolContextService`、`plugin/` 9 个 SPI 文件）；需重写逻辑的主模块文件约 12 个（`LoginServiceImpl`、`AuthenticateController`、`RedirectCallbackController`、`GlobalExceptionHandler`、`DataInitializer`、`AppProperties`、`DefaultPluginRegistry`、新增 `AuthenticationCompletionService`、删除 `OidcTraceService` / `LocalUserResolver` 改为实现 core 接口）。

**新增**：`AuthenticationCompletionService`（宿主侧回调编排与事务边界），吸收并删除 `OidcTraceService`。

**依赖**：主 pom 的 `packaging` 改为 `pom` 聚合；`spring-boot-maven-plugin` 仅保留在 `sso-server`；core 与插件模块产出普通 jar。

**数据库**：`schema.sql` 移除 `oidc_auth_context`；该表 DDL 由插件在宿主初始化后自建，保留对 `auth_trace` 的外键与级联清理，因此插件必须复用宿主注入的同一 `DataSource`，且不得自建连接池或裸调 `getConnection()`，否则脱离宿主事务。

**行为收紧**：跳转回调路径新增 `status == PENDING` 校验，重放与已消费轨迹不再触发令牌交换；OIDC 插件不再获得 `AuthTrace` 的身份回填字段。

**不受影响**：登录状态机、会话建立、`fetch_result`、CSRD 与应用插件链路、前端页面与接口契约、`.gitignore` 与 `data/` 本地密钥文件机制。

**风险**：Step 1（建父子模块与包名迁移）完成后工程才恢复可构建，中途需分次提交；组件扫描根变更若遗漏自动配置文件，表现为认证源列表静默缺失该插件，需在验收任务中显式检查。
