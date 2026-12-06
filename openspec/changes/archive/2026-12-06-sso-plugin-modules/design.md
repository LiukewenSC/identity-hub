# Design

## Context

当前工程是单 Maven 模块 `com.cu:login-demo`（Spring Boot 3.3.0 / Java 17 / 包根 `com.cu.sso`），108 个主源文件、22 个测试文件。认证源 SPI 已具备接口形态（`plugin/` 9 个文件），但实现与主模块同工程、同包根。

代码事实（已核对）：

- `OidcPlugin` 构造器注入 9 个依赖，其中 6 个是主模块类型：`AppProperties`、`AuthTraceRepository`、`OidcAuthContextRepository`、`OidcProtocolContextService`、`LocalUserResolver`、`OidcTraceService`。只有 `OidcAuthorizationUrlBuilder`、`OidcTokenClient`、`OidcIdTokenValidator` 是纯协议逻辑。
- 主流程对插件的调用面只有 3 处：`LoginServiceImpl.beginFirstAuth`（`buildAuthUrl`）、`AuthenticateController.validate_password`（`authenticate`）、`RedirectCallbackController.callback`（`handleCallback`）。编排、状态机、会话、CSRD 均不认识具体认证方式。
- `AuthTrace` 的完整生命周期已在主模块：`LoginServiceImpl.finishFirstAuth` 负责存在性、`authSuccess`、`loginStateId` 匹配、认证源白名单、账号状态与条件 UPDATE 原子消费。插件内的 trace 读取只做前置归属校验与 ID 回显。
- `OidcAuthContext` 在主模块无任何生产消费方，引用它的 7 个文件全部位于插件链路。
- 插件自行改写 trace 结果：`PasswordPlugin` 与 `OidcPlugin` 各自调用 `updateAuthResult`，且 OIDC 路径不校验 `status`，`updateAuthResult` 是无条件 UPDATE。
- `RedirectCallbackRequest.traceId` 字段实际恒为 `null`（控制器传 null，插件靠 state 反查）。
- 主类包名决定 `@SpringBootApplication` 扫描根。当前 `com.cu.sso` 覆盖 `com.cu.sso.plugin.impl`，包名改为 `com.cu.sso.server` 后插件不再被扫描。
- `oidc_auth_context` 以 `FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE` 依赖宿主表做清理。
- 依赖归属：`nimbus-jose-jwt` 仅 3 个 OIDC 文件使用；BCrypt 仅出现在主模块 `DataInitializer` 与 `DefaultPasswordValidationService`。

约束：对外 HTTP 接口与响应结构不变、前端不改、`login-demo.*` 配置前缀与既有表名不改、SQLite 单写者。

## Goals / Non-Goals

**Goals:**

- 认证源插件模块在构建层面与主模块断开：插件模块的编译期依赖只有 `authentication-plugin-core`、协议自身所需的库，以及仅用于装配与访问宿主数据源的框架库（`spring-boot-autoconfigure`、`spring-jdbc`）
- `authentication-plugin-core` 不引入 Spring、不引入 JDBC、不引用任何主模块类型
- 认证轨迹的读写权与归属校验收归主模块独占，插件在物理上无法改写他人轨迹或伪造成功
- 主模块仅新增一条插件依赖即可多一种认证源，不改主模块源码与配置
- OIDC 与密码插件按同一模式落地，作为后续 SAML 的形状校验样板

**Non-Goals:**

- 不编写任何 SAML 代码；SAML 仅用于检验 SPI 形状是否够用
- 不改动 `application/` 应用插件 SPI（`ApplicationPlugin`、CSRD、`OAuth2ApplicationPlugin`），其拆分由后续独立方案处理
- 不泛化 `buildAuthUrl` 的返回类型（保持 `String`），不引入 `AuthEntry`
- 不实现运行时外部 JAR 热加载（`PluginRegistry.register` 保留能力，但不做 ClassLoader 隔离）
- 不改动数据库表名、配置前缀、HTTP 路径与响应字段
- 不把 `AuthResult` 拆成 SPI 结果与 API DTO 两个类型

## Decisions

### D1 模块与包名布局

```
cu-sso                       聚合父工程 (packaging=pom, parent=spring-boot-starter-parent)
 |- sso-server               com.cu.sso.server.*                    可执行 jar
 |- authentication-plugin-core     com.cu.sso.plugin.core[.model/.host]   普通 jar, 零框架依赖
 |- authentication-plugin-oidc     com.cu.sso.plugin.oidc.*
 `- authentication-plugin-password  com.cu.sso.plugin.password.*
```

包根按模块划分：主模块搬入 `com.cu.sso.server` 后，`com.cu.sso.plugin` 整个命名空间归 core 与插件模块，不再有归属歧义。现有 `com.cu.sso.oidc` 8 个文件整包吸收进 `com.cu.sso.plugin.oidc`。

替代方案：core 沿用 `com.cu.sso.plugin`（少一层 `.core`）。否决理由——插件模块 `com.cu.sso.plugin.oidc` 与 core 的根包形成兄弟关系，`com.cu.sso.plugin.core` 让 import 自解释模块来源。

### D2 轨迹归属：`AuthTrace` 留在主模块，新建只读视图跨界

插件不再获得 `AuthTraceRepository`，改由主模块把只读投影 `AuthTraceView` 作为第二个参数交给插件。

```
AuthTraceView 提供：traceId, loginStateId, enterpriseAuthId, enterpriseAuthUuid,
                    redirectUri, createdAt, expiresAt
AuthTraceView 不提供：status（宿主已保证 PENDING）
                     username / userUuid / displayName / openId / authSuccess
                     —— 这些是认证的输出，交给插件等于允许读取上一条身份或伪造成功
```

形态选 `final` 类 + `private final` 字段 + 只有 getter，与现有 `RedirectCallbackRequest` 保持同一写法，不引入 record。

替代方案：

- **整体搬 `AuthTrace` 进 core**——改动最小，但 core 承载主模块持久化实体（状态机、setter 全公开），宿主 trace 表加字段就得动 SPI，且插件能 `setUsername` 后误以为生效。否决。
- **`AuthTrace implements` core 的投影接口**——零映射代码，但插件一句强转即可回到实体并调 setter，边界只靠约定；且实体从此绑定 SPI 接口。否决。
- **完全不传 trace，插件只用 traceId**——最彻底，但多数插件在协议处理中确实需要 loginStateId / redirectUri / 有效期，缺了就只能塞进 request 的零散字段。否决。

`TraceStatus` 继续留在主模块：视图不带 status，就不需要跨界枚举。

### D3 跳型回调改为两阶段契约

```
public interface RedirectAuthenticationPlugin extends AuthenticationPlugin {
    /** 从回调材料定位认证轨迹；只读，不得消费协议状态 */
    Optional<String> resolveTraceId(RedirectCallbackRequest request);

    /** 完成协议校验并返回认证结果；trace 已由宿主校验通过 */
    AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace);

    default String callbackCookieName() { return null; }
    @Override default AuthType authType() { return AuthType.REDIRECT; }
}
```

原 `handleCallback` 改名 `evaluateCallback`：语义从"处理回调并落库"变为"求值并返回结果"。`RedirectCallbackRequest` 删掉恒为 null 的 `traceId` 字段。

`trace` 作第二个参数而非塞进 request：request 在解析阶段就必须构造（那时还没有 trace），塞进去会产生"trace 为 null 的半成品对象"。内联路径对称改为 `authenticate(AuthRequest request, AuthTraceView trace)`。

失败语义分两类：解析返回 `Optional.empty()` 表示回调无法关联轨迹（宿主映射统一的轨迹失效错误，且不消费上下文，允许重试）；抛 `AuthenticationPluginException` 表示协议自身校验不通过（state 与浏览器绑定不符、实例配置非法）。

收益：宿主校验前置于协议动作——今天一条已 CONSUMED 或已过期的 trace 被重放，仍会向 IdP 打一次令牌交换。

### D4 插件私有状态归插件，事务由宿主边界覆盖

`oidc_auth_context` 的 DDL、读写与一次性消费全部移入 OIDC 插件模块，主模块 `schema.sql` 删除该表定义，`OidcAuthContextRepository` / `JdbcOidcAuthContextRepository` / `OidcProtocolContextService` 随插件走。

关键机理：**事务归属是运行时装配的结果，不是编译期依赖**。插件用宿主注入的同一个 `DataSource` 构造 `JdbcTemplate`，`JdbcTemplate` 内部经 `DataSourceUtils.getConnection` 取到 `DataSourceTransactionManager` 绑定在同一 `DataSource` 上的连接，因此宿主外层 `@Transactional` 天然覆盖插件写入。插件不需要知道事务存在。

由此产生两条 MUST 级约束，写入 core 的 javadoc 与验收清单：

1. 插件不得自建连接池（Hikari/DBCP）、不得裸调 `dataSource.getConnection()`——绕过 `DataSourceUtils` 即脱离宿主事务。
2. `DataSource` 与宿主参数由 `PluginBootstrap` 在初始化钩子中交付：

```
public interface AuthenticationPlugin {
    default void initialize(PluginBootstrap bootstrap) { }   // dataSource(), traceTtlSeconds(), setting(k)
}
```

宿主在自身库表初始化完成后统一调用该钩子（挂在现有 `DataInitializer` 之后）。插件在此执行 `CREATE TABLE IF NOT EXISTS`，因此能依赖 `auth_trace` 已存在，保留外键与 `ON DELETE CASCADE` 清理。

替代方案：

- **core 定义通用命名空间 KV 状态存储（`PluginStateStore`），宿主实现**——宿主完全掌握持久化与事务，但插件私有语义（state 唯一索引、过期索引、按 traceId 关联）会被压成 JSON 大字段，索引与外键能力丢失，宿主反而要理解插件的查询模式。否决。
- **core 暴露 `UnitOfWork.execute(Runnable)` 由插件包裹写操作**——保住原子性，但把事务传播语义漏给插件作者。否决。
- **插件返回 outcome 后宿主统一提交（完全无状态插件）**——边界最干净，但 state→traceId 映射只有插件能解析，宿主无法先行定位轨迹；且要求插件把待消费状态键回传，接口更绕。被 D3 的 `resolveTraceId` 取代。

### D5 编排落点与宿主侧类调整

新增宿主服务 `AuthenticationCompletionService`，承载回调的事务与业务判断：

```
@Transactional
completeRedirect(authSource, plugin, parameters, cookies)
  1. req = new RedirectCallbackRequest(authSourceView, parameters, cookies)
  2. traceId = plugin.resolveTraceId(req)              空 -> 抛业务异常
  3. trace = authTraceRepository.findById(traceId)     校验 存在/未过期/PENDING/pluginId/enterpriseAuthId
  4. result = plugin.evaluateCallback(req, view)       插件消费自身上下文
  5. authTraceRepository.updateAuthResult(...)         唯一写 trace 的地方
```

内联路径 `validate_password` 同样先由宿主完成第 3 步校验再调插件。

- `OidcTraceService` 整类删除，职责被 `AuthenticationCompletionService` 吸收。
- `LocalUserResolver` 改为 core 接口 `UserDirectory` 的宿主实现（保留类名 `LocalUserResolver` 作为实现）。`user_field_mapping` 的白名单 switch 留在宿主，插件只交协议主体：`UserDirectory.resolve(AuthSource, String externalSubject) -> Optional<AuthenticatedPrincipal>`。
- `PasswordValidationService` / `PasswordValidateResult` 原样搬进 `com.cu.sso.plugin.core.host`，不改名——改名收益不足以抵消实现类与测试的连带修改，后续 OTP 类插件再引入各自的校验契约。
- `RedirectCallbackController` 与 `AuthenticateController` 退化为"取实例、取插件、调编排服务、拼前端跳转"。
- `AuthResult` 字段保持不变以维持 `validate_password` 响应结构；其中 `traceId` / `loginStateId` 改由宿主回填，插件返回值中的这两个字段被忽略。

### D6 core 零框架依赖与插件自注册

core 只写 Java 接口与 POJO。注册表接口留 core，`DefaultPluginRegistry` 改为 core 内的纯 Java 实现（`register` 已为外部插件预留），宿主只做 Bean 装配。

因主模块扫描根收窄到 `com.cu.sso.server`，插件必须自带 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 声明其配置类。这不是可选优化而是必需项，否则表现为认证源列表静默缺失该插件。插件配置类负责声明 Bean 并调用 `initialize(PluginBootstrap)`。

### D7 异常与错误码映射

core 定义 `AuthenticationPluginException` + `PluginErrorCode`（协议中立的最小集合：`INVALID_PROTOCOL_STATE`、`INVALID_AUTH_SOURCE_CONFIG`、`AUTHENTICATION_FAILED`）。插件不再引用主模块 `BusinessException` / `ErrorCode`（当前 24 / 25 个文件在用，但插件链路只涉及其中 7 处）。

映射表放在 `AuthenticationCompletionService` 与 `GlobalExceptionHandler`，把 `PluginErrorCode` 翻成既有 `ErrorCode`，保留 `OIDC_INVALID_STATE` 这类对外细粒度码不变。未预期的运行时异常统一归一为认证失败，不外泄堆栈与协议材料。

### D8 依赖归属

`nimbus-jose-jwt` 从主 pom 移入 `authentication-plugin-oidc`（现仅 3 个 OIDC 文件使用）。`spring-security-crypto` 留主模块（BCrypt 在宿主侧实现）。`sqlite-jdbc`、`spring-boot-starter-*` 留主模块。core 的 pom 只保留 JDK，测试依赖除外。插件模块额外声明 `spring-boot-autoconfigure` 与 `spring-jdbc`（`JdbcTemplate` 访问宿主 `DataSource` 所需），仅用于装配与数据访问，不引入宿主任何类型。`spring-boot-maven-plugin` 只出现在 `sso-server`。

### D9 显式不做

`buildAuthUrl` 保持返回 `String`：SAML 的 POST 表单绑定需要泛化返回类型，但那属于引入 SAML 时的变更，本次不动。`user_field_mapping` 保留在 `enterprise_auth` 表与主模块 `EnterpriseAuth` 实体上，只是不再进入插件视图。

## Risks / Trade-offs

- [Step 1 完成后工程才恢复可构建，中途不可运行] → 按 Step 提交，每个 Step 结束跑 `mvn -q -DskipTests package` 与全量测试；Step 1 与 Step 2 合并提交以减少不可构建窗口。
- [遗漏 `AutoConfiguration.imports` 导致插件静默不生效] → 验收任务显式断言认证源列表包含新插件的实例，并检查 `mvn dependency:tree` 与最终 jar 内含插件模块。
- [插件绕过 `DataSourceUtils` 导致脱离宿主事务，出现"上下文已消费但轨迹未成功"] → 在 core javadoc 写明约束；插件模块测试用宿主事务模板包裹，断言回滚时插件表行仍存在。
- [SQLite 单写者 + 插件表外键依赖 `auth_trace`，DDL 时序敏感] → 插件建表只在宿主 `initialize` 钩子内执行，不依赖 `spring.sql.init` 的资源加载顺序。
- [`PluginBootstrap` 交出 `DataSource` 等于给插件全库读写能力] → 接受：进程内同库场景无法用类型系统约束，边界靠"轨迹写入只在宿主编排服务内"这条代码事实保证；真正的隔离需要独立进程/DB 账号，超出本变更范围。
- [trace 校验前置于令牌交换改变失败时点] → 属行为收紧，重放不再消耗 IdP 配额；`oidc-authentication-source` delta 已固化该行为。
- [`AuthResult` 同时是 SPI 返回体与 API 响应体，边界不纯] → 为守住"对外响应不变"暂不拆分；后续若前端确认不读该结构，可在独立变更中拆开。
- [一次性重构涉及 108 个文件] → Step 3 只搬 OIDC 先跑通依赖方向，Step 4 的密码插件是同模式复制，风险集中在 Step 3。

## Migration Plan

```
Step 1  骨架与包名迁移
        父 pom 改聚合；建 4 个模块目录；主模块 com.cu.sso.* -> com.cu.sso.server.*
        主模块暂以依赖方式引用插件实现所在包（此步不可运行）
Step 2  core 契约定型
        AuthenticationPlugin / Inline / Redirect / PluginRegistry + 纯 Java 注册表
        model: AuthType, AuthSource, AuthTraceView, AuthenticatedPrincipal,
               AuthRequest, RedirectCallbackRequest, AuthResult,
               AuthenticationPluginException, PluginErrorCode
        host:  UserDirectory, PasswordValidationService(+Result), PluginBootstrap
Step 3  搬 OIDC（验证依赖方向）
        插件模块只依赖 core；nimbus 依赖随迁；AutoConfiguration.imports 就位
        宿主新增 AuthenticationCompletionService，删 OidcTraceService 与 OidcAuthContext 链路
        schema.sql 移除 oidc_auth_context；插件 initialize 自建表（保留外键）
        跑通 OIDC 端到端 + 两阶段/只读解析/回滚一致性测试
Step 4  搬密码
        前置校验从 PasswordPlugin 移除（瘦至约 40 行）
        DefaultPasswordValidationService 作为宿主侧 PasswordValidationService 实现保留
        内联路径接入统一轨迹校验
```

回滚：每个 Step 独立提交，任意 Step 失败可 `git revert` 该提交回到上一状态；Step 3 之前主模块行为不变，Step 3 之后若需回滚，需同时恢复 `schema.sql` 中的 `oidc_auth_context` 定义。

## Open Questions

- 插件模块是否需要发布到私服供外部工程复用（影响 core 是否需要语义化版本与 API 兼容性策略）——不影响本变更的模块划分与接口形状，引入外部插件时再定。
- `AuthenticatedPrincipal` 是否需要预留 email / phone 等声明字段——当前 OIDC 只用到 uuid / username / displayName，等有插件真正读取时再加。
