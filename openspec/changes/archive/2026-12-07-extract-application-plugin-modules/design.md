# Design

## Context

当前 `sso-server` 内同时存在登录编排与应用协议实现：

- `com.cu.sso.server.application` 下有 `ApplicationPlugin`、`ApplicationPluginRegistry`、`DefaultApplicationPluginRegistry` 与 `OAuth2ApplicationPlugin`。
- `/oauth/authorize` 的参数解析、登录态创建与 SSO 快速回跳在 `SecuritySSOFilter` 中。
- `/oauth/token`、`/oidc/userinfo`、授权码消费、access token 与 userinfo 声明在 `OAuthController`、`OAuthServiceImpl`、`OAuthCodeRepository` 中。
- `LoginServiceImpl.initLoginState` 直接依赖 `OAuthApplicationRepository`，并以 `demo_app` 作为默认应用。
- 应用注册表是 `oauth_application`，客户端密钥、单一回调地址与 OAuth2 语义直接写在宿主字段里。

认证源插件已经验证了“契约模块 + 独立插件模块 + 自动装配 + 插件私有状态”的边界。本设计沿用该模式，但应用插件比认证源插件多一层差异：不同应用协议有各自完全不同的 HTTP 端点和响应格式（OAuth2/OIDC 的 token/userinfo/discovery，SAML 的 metadata/ACS），因此不能把所有协议端点都做成宿主统一控制器。

约束：

- 现有静态 SP 的 OAuth2 授权码闭环必须继续工作。
- 登录状态机、会话建立、CSRF、认证源插件与前端登录页不改行为。
- SQLite 单写者；插件私有状态与宿主共享同一 DataSource 和事务边界。
- 本地演示库可能已存在旧 `oauth_application` / `oauth_code` 数据，不做破坏性迁移。
- `login-boot-sample` 位于外部仓库，可直接修改其配置用于联调。

## Goals / Non-Goals

**Goals:**

- 主模块只保留登录编排与通用应用授权入口，不包含具体应用协议类。
- `application-plugin-core` 成为应用插件的唯一契约来源，插件模块不依赖主模块。
- 现有 OAuth2 行为抽离后保持兼容，旧静态 SP 无需改代码。
- OIDC 应用插件具备标准 discovery、JWKS、token、userinfo 与 `id_token` 能力，可与真实 Spring Security OIDC SP 联调。
- 应用注册表支持同一插件的多个应用、不同插件复用 `client_id` 以及无 SP 的直接登录默认应用。
- 为后续 SAML 应用插件、用户端/管理端应用插件保留同一扩展点。

**Non-Goals:**

- 不实现应用管理 UI / Admin API；本次只落通用注册表与种子。
- 不实现 SAML 应用插件与用户端/管理端应用插件。
- 不实现 OIDC 的 RP-Initiated Logout、PKCE 强制校验、动态客户端注册、Refresh Token、Token 撤销等扩展能力。
- 不做多实例密钥共享或持久化签名密钥；演示环境使用进程内 RSA 密钥。
- 不迁移旧 `oauth_application` / `oauth_code` 数据；旧表保留但不读取。
- 不改变现有认证源插件 SPI 与认证源管理能力。

## Decisions

### D1 模块与包名布局

```text
identity-hub (parent pom)
 |- application-plugin-core        com.cu.sso.application.core[.model/.host]
 |- application-plugin-oauth2      com.cu.sso.application.oauth2
 |- application-plugin-oidc        com.cu.sso.application.oidc
 |- sso-server                     com.cu.sso.server
```

- `application-plugin-core` 只依赖 JDK（`javax.sql.DataSource` 属于 JDK 的 `java.sql` 模块），不依赖 Spring、JDBC 或任何主模块类型。
- `application-plugin-oauth2` 依赖 core、`spring-boot-autoconfigure`、`spring-jdbc`、`spring-webmvc`、Jackson。
- `application-plugin-oidc` 依赖 `application-plugin-oauth2`（复用授权码/token 支持）、`nimbus-jose-jwt`、`spring-webmvc`。
- `sso-server` 显式依赖 core、oauth2、oidc 三个模块；具体协议实现只存在于插件模块。

替代方案：把 OAuth2/OIDC 都放进 `sso-server` 的 `application` 包下按包隔离。否决理由——无法满足“主模块不再有强的应用插件实现”，也无法通过构建边界约束协议依赖。

### D2 通用授权入口保留在主模块，协议端点归插件

主模块新增：

```text
GET/POST /application/{applicationPluginId}/authorize
```

处理顺序：

```text
1. registry.findByApplicationPluginId(pluginId)
2. plugin.resolveApplication(applicationRegistry, requestParameters)
3. plugin.parseAuthorizationRequest(application, requestParameters)
4. loginService.initLoginState(application, authorizeRequest, request, response)
5. 若登录态已到 LOGIN_COMPLETE:
     csrd = plugin.finishAuthorization(sessionView)
     loginState -> FINISHED
     按 CSRD 回跳
   否则:
     302 /frontend/login/#/login?loginStateId=...
```

主模块只认识 `ApplicationPlugin` 契约，不认识 `client_id`、`response_type`、`scope`、`nonce`。

协议自身端点（OAuth2/OIDC 的 token、userinfo、JWKS、discovery）由插件模块的控制器提供。这样 OIDC discovery 可以精确声明插件端点，SAML 也可以自行提供 metadata/ACS/SLO，而无需把这些响应格式塞进宿主通用控制器。

替代方案：每个插件完全自持 authorize 端点，通过 core 的 `ApplicationLoginHost` 回调宿主创建登录态。否决理由——core 需要引入 servlet 上下文或额外的主机回调协议，插件与宿主反转更深；而且 SAML 的 POST SSO 入口也需要重复实现登录态创建。通用入口 + 插件解析可以在不引入 servlet 到 core 的前提下覆盖 GET/POST 授权请求。

### D3 core 契约

```java
public interface ApplicationPlugin {
    String applicationPluginId();
    String displayName();

    default void initialize(ApplicationPluginBootstrap bootstrap) {}
    default String configSchemaLocation() { ... }

    Optional<ApplicationInstanceView> resolveApplication(
            ApplicationRegistry registry,
            Map<String, String> parameters);

    ApplicationAuthorizeRequest parseAuthorizationRequest(
            ApplicationInstanceView application,
            Map<String, String> parameters);

    CrossSiteRedirectDirective finishAuthorization(
            ApplicationSessionView session);
}
```

跨边界类型：

- `ApplicationInstanceView`：`applicationId`、`applicationName`、`applicationPluginId`、`applicationKey`、`attributes`（JSON 字符串，插件自行解释）。
- `ApplicationAuthorizeRequest`：`redirectUri`、`httpMethod`、`parameters`（`List<KeyValue>`，保留完整授权参数）。
- `ApplicationSessionView`：`application`、`loginStateId`、`udAccountUuid`、`bindSessionId`、`redirectUri`、`httpMethod`、`parameters`。
- `ApplicationRegistry`：`findByApplicationId`、`findByPluginIdAndKey`、`findDefault`；只返回启用应用。
- `ApplicationUserDirectory`：按用户 UUID 返回 `ApplicationUserView`（uuid、username、displayName、email、phone）。
- `ApplicationPluginBootstrap`：`dataSource()`、`setting(key, default)`；插件据此建表与读取 TTL 等宿主参数。
- `CrossSiteRedirectDirective`、`KeyValue` 从主模块迁入 core。
- `ApplicationPluginRegistry` + `DefaultApplicationPluginRegistry` 放在 core，纯 Java 实现。
- `ApplicationPluginException` + `ApplicationPluginErrorCode` 放在 core，插件只表达协议失败类别与对外 wire code。

`ApplicationSessionView` 必须携带完整 `parameters`，不能只挑 `state`。OIDC 插件需要在登录完成时从参数中取出 `nonce` 与 `scope` 并写入授权码记录。

替代方案：沿用现有 `generateCsrd(loginState, userUuid, redirectUri, state)`。否决理由——参数不足以支持 OIDC 的 `nonce`，且把宿主 `LoginState` 交给插件会让插件依赖宿主模型。

### D4 通用应用注册表

新增宿主表：

```sql
CREATE TABLE IF NOT EXISTS application (
  application_id TEXT PRIMARY KEY,
  application_name TEXT NOT NULL,
  application_plugin_id TEXT NOT NULL,
  application_key TEXT NOT NULL,
  application_plugin_attributes TEXT NOT NULL DEFAULT '{}',
  enabled INTEGER NOT NULL DEFAULT 1,
  is_default INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  UNIQUE (application_plugin_id, application_key)
);
```

- `application_key`：OAuth2/OIDC 为 `client_id`，SAML 为 entityID，内部应用为稳定 key。
- `application_plugin_attributes`：插件私有 JSON。OAuth2/OIDC 使用 `clientSecret`、`redirectUris`、`scopes`、`idTokenTtlSeconds` 等字段；宿主不解析。
- `is_default`：无 SP 上下文的直接登录使用该应用；种子把 `demo_app` 标为默认。
- 旧 `oauth_application` 不再被读取；现有数据库中的旧表保留，不做删除或数据迁移。
- `sso-server` 新增 `JdbcApplicationRegistry`，把行映射为 `ApplicationInstanceView`。
- `LoginDataController` 从 `ApplicationRegistry.findDefault()` 取 `applicationKey`，不再硬编码 `demo_app`。

替代方案：保留 `oauth_application` 并增加 `application_plugin_id` / attributes 字段。否决理由——SAML 与内部应用没有 `client_secret`/`redirect_uri` 语义，继续保留这些列会把 OAuth2 形状固化进宿主表。

### D5 插件私有状态与事务

`ApplicationPluginBootstrap` 交付宿主 DataSource，插件用 `JdbcClient` / `JdbcTemplate` 访问自己的表。约束与认证源插件一致：

1. 插件不得自建连接池。
2. 插件不得裸调 `DataSource.getConnection()`，必须经 `JdbcTemplate` / `DataSourceUtils`，确保宿主事务可见。

OAuth2/OIDC 共用的授权码与 access token 表放在 `application-plugin-oauth2` 的 support 包内：

```sql
application_authorization_code (
  code TEXT PRIMARY KEY,
  application_plugin_id TEXT NOT NULL,
  client_id TEXT NOT NULL,
  ud_account_uuid TEXT NOT NULL,
  redirect_uri TEXT NOT NULL,
  state TEXT,
  session_id TEXT,
  protocol_data TEXT NOT NULL DEFAULT '{}',
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

application_access_token (
  token TEXT PRIMARY KEY,
  application_plugin_id TEXT NOT NULL,
  client_id TEXT NOT NULL,
  ud_account_uuid TEXT NOT NULL,
  scope TEXT,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);
```

- `protocol_data` 存 OIDC 的 `nonce`、`scope` 等插件私有字段，OAuth2 可为空 JSON。
- 授权码一次性消费：事务内 `SELECT ... WHERE expires_at > now` + `DELETE`，或 `DELETE ... RETURNING`（SQLite 版本允许时）。并发下只允许一个请求成功。
- access token 持久化而不是进程内 Map，避免进程重启后 userinfo 立即失效，也与插件私有状态归插件的边界一致。
- `finishAuthorization` 与宿主 `fetch_result` 处于同一事务；宿主登录态更新失败时授权码写入一并回滚。
- token 端点由插件控制器自行开启事务，消费授权码 + 写入 access token 原子完成。

替代方案：沿用当前 `oauth_code` 表与内存 token。否决理由——OIDC 需要 `nonce`/`scope`，给旧表加列会破坏已有数据库；内存 token 与“插件私有状态归插件、共享宿主事务”的目标不一致。

### D6 OAuth2 插件与 OIDC 复用

`application-plugin-oauth2` 包含：

- `OAuth2ApplicationPlugin`：实现 SPI，负责 `resolveApplication`、`parseAuthorizationRequest`、`finishAuthorization`。
- `OAuth2ApplicationConfig`：解析 `clientSecret`、`redirectUris`、`scopes`，供授权、token、userinfo 共用。
- `OAuth2AuthorizationCodeService`、`OAuth2AccessTokenService`、`OAuth2UserInfoService`：support 包内的共享协议逻辑。
- `OAuth2TokenController`：映射 `/oauth/token` 与 `/application/oauth2/token`。
- `OAuth2UserInfoController`：映射 `/oidc/userinfo` 与 `/application/oauth2/userinfo`。
- `OAuth2AuthorizationAliasController`：把 `/oauth/authorize` 302 到 `/application/oauth2/authorize` 并保留 query。
- 自动装配：注册 SPI Bean、support Bean、控制器；通过 `initialize` 建共享表。

`application-plugin-oidc` 包含：

- `OidcApplicationPlugin`：复用 support 的授权码/access token 服务，`protocol_data` 写入 `nonce`、`scope`。
- `OidcApplicationConfig`：解析 `clientSecret`、`redirectUris`、`scopes`、`idTokenTtlSeconds`。
- `OidcAuthorizationRequestParser`：校验 `response_type=code`、`openid` scope、`nonce`、回调地址。
- `OidcKeyService`：启动时生成 RSA 2048 密钥对与 `kid`，提供 JWKS 与 `SignedJWT` 签名。
- `OidcTokenService`：消费授权码、签发 access token 与 RS256 `id_token`。
- 控制器：`/.well-known/openid-configuration`、`/application/oidc/jwks`、`/application/oidc/token`、`/application/oidc/userinfo`。
- discovery 的 `authorization_endpoint` 指向 `/application/oidc/authorize`（主模块通用入口）。
- 自动装配：注册 SPI Bean、控制器、密钥服务；依赖 oauth2 模块的 support Bean。

为什么 OIDC 依赖 OAuth2 模块而不是复制代码：OIDC 的授权码、客户端认证、access token 与 userinfo 与 OAuth2 高度重合；复制会让两套实现逐渐漂移。当前只有两个插件，跨插件依赖可接受；如果后续出现外部插件复用或需要 OIDC 单独安装，再把 support 包抽成独立 `application-plugin-oauth2-support` 模块。

替代方案：

- **OIDC 复制 OAuth2 逻辑**：模块最独立，但两套授权码/token 校验与安全修复要同步。否决。
- **support 放 core**：core 会引入 Spring JDBC 与 OAuth2 语义，破坏“契约模块零框架依赖”。否决。

### D7 OIDC 关键协议细节

Discovery 至少返回：

```json
{
  "issuer": "http://localhost:9001",
  "authorization_endpoint": "http://localhost:9001/application/oidc/authorize",
  "token_endpoint": "http://localhost:9001/application/oidc/token",
  "jwks_uri": "http://localhost:9001/application/oidc/jwks",
  "userinfo_endpoint": "http://localhost:9001/application/oidc/userinfo",
  "response_types_supported": ["code"],
  "subject_types_supported": ["public"],
  "id_token_signing_alg_values_supported": ["RS256"],
  "scopes_supported": ["openid", "profile", "email"],
  "grant_types_supported": ["authorization_code"],
  "token_endpoint_auth_methods_supported": ["client_secret_basic", "client_secret_post"]
}
```

- `issuer` 从当前请求的 base URL 派生（`scheme://host[:port]`），保证与 sample 的 `issuer-uri` 精确匹配；不在代码中写死 `localhost:9001`。
- 授权码记录 `protocol_data` 保存 `nonce` 与 `scope`；token 端点从记录中读取并写入 `id_token`。
- `id_token` 使用 RS256，claims 至少包含 `iss`、`sub`（用户 UUID）、`aud`（client_id）、`exp`、`iat`、`nonce`；可附加 `preferred_username`、`name`、`email`。
- JWKS 只发布公钥参数（`n`、`e`、`kid`、`alg`、`use`），私钥只保留在 `OidcKeyService` 内。
- userinfo 返回 `sub`、`preferred_username`、`name`、`email`、`phone_number`，`sub` 与 `id_token` 一致。
- token 端点支持 HTTP Basic 与 form 两种客户端认证；`grant_type` 只支持 `authorization_code`。
- OIDC 不强制 PKCE（Spring Security 默认不启用），也不实现 refresh token / logout / dynamic registration。

替代方案：用进程内自签 JWT 不做 JWKS。否决理由——sample 的 `OidcUserService` 会用 discovery 的 `jwks_uri` 验签，必须提供可解析的 JWKS。

### D8 自动装配与注册

每个插件模块提供：

```text
META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

自动配置类负责：

- 创建 SPI Bean 并调用 `initialize(ApplicationPluginBootstrap)`。
- 创建插件控制器 Bean。
- 创建 support Bean（oauth2）。

`sso-server` 的组件扫描根仍是 `com.cu.sso.server`，不会扫描 `com.cu.sso.application.*`；因此 `AutoConfiguration.imports` 是必需项，不是可选优化。

宿主新增 `ApplicationPluginRegistryConfig`：

```java
@Bean
ApplicationPluginRegistry applicationPluginRegistry(List<ApplicationPlugin> plugins) {
    return new DefaultApplicationPluginRegistry(plugins);
}

@Bean
ApplicationPluginBootstrap applicationPluginBootstrap(DataSource dataSource, AppProperties properties) {
    return new ApplicationPluginBootstrap(dataSource, Map.of(
        "authorization-code-ttl-seconds", String.valueOf(properties.getOauthCodeTtlSeconds()),
        "access-token-ttl-seconds", String.valueOf(properties.getAccessTokenTtlSeconds())
    ));
}
```

保留 `login-demo.oauth-code-ttl-seconds` / `access-token-ttl-seconds` 配置键，避免破坏现有配置；主模块只把它们作为插件参数透传。

### D9 主模块改造

删除：

- `com.cu.sso.server.application/**`
- `filter/SecuritySSOFilter`
- `controller/OAuthController`
- `service/OAuthService`、`service/impl/OAuthServiceImpl`
- `model/OAuthApplication`、`model/OAuthCode`
- `repository/OAuthApplicationRepository`、`repository/OAuthCodeRepository` 及 JDBC 实现

新增：

- `controller/ApplicationAuthorizeController`：`GET/POST /application/{applicationPluginId}/authorize`
- `service/ApplicationAuthorizationService`：通用授权编排、快速回跳、CSRD 执行
- `application/JdbcApplicationRegistry`：通用应用查询
- `application/ApplicationPluginRegistryConfig`：注册表与 bootstrap 装配
- `application/DefaultApplicationUserDirectory`：把 user-directory 的 `UserAccountView` 映射为 `ApplicationUserView`

`LoginServiceImpl`：

- 删除 `OAuthApplicationRepository` 依赖。
- 新增 `initLoginState(ApplicationInstanceView application, ApplicationAuthorizeRequest request, HttpServletRequest, HttpServletResponse)` 重载，供通用授权入口使用。
- 保留 `initLoginState(String spCode, ...)` 兼容旧 `sp_code` 入口；内部复用同一创建逻辑。
- `fetchResult`：从 `sp_code_payload` 还原回跳地址与参数，按 `loginState.applicationId` 查 `ApplicationRegistry`，再按 `applicationPluginId` 查插件，构造 `ApplicationSessionView` 调用 `finishAuthorization`。该方法标记 `@Transactional`，覆盖插件授权码写入。
- 直接登录（无 SP 上下文）使用 `ApplicationRegistry.findDefault()`；默认应用缺失时返回 `APP_NOT_FOUND`。

`SecuritySSOFilter` 的快速回跳逻辑移入 `ApplicationAuthorizationService`：创建登录态后若状态机已到 `LOGIN_COMPLETE`，调用插件生成 CSRD、把登录态置为 `FINISHED` 并 302。

`GlobalExceptionHandler` 增加 `ApplicationPluginException` 映射，沿用认证插件的“只记录错误码、不记录协议材料”策略。

### D10 示例与联调

`login-boot-sample` 最小改动：

- 把 `demo-oidc` 的 `issuer-uri` 从 `http://localhost:9010` 改为 `http://localhost:9001`。
- identity-hub 种子新增 OIDC 应用：`application_key=client_50d901b5844247df`，secret 与 sample 一致，`redirectUris=["http://localhost:8080/login/oauth2/code/demo-oidc"]`，`scopes=["openid","profile","email"]`。
- 若要保留 sample 现有 OAuth2 入口，则把 `authorization-uri` / `token-uri` / `user-info-uri` 一并改到 9001，并为 oauth2 插件登记三个 registration 的回调地址；否则只保留 `demo-oidc` 用于联调。
- 启动顺序：identity-hub 先启动（sample 启动期拉 discovery），再启动 sample。
- 验证：打开 `http://localhost:8080/login.html` → 点击 OIDC 入口 → `admin / admin123` → 回到 sample → `/api/me` 返回 admin；再次点击应走 SSO 快速回跳。

### D11 测试策略

- core：`DefaultApplicationPluginRegistryTest`、契约视图与错误码测试。
- oauth2 插件：授权请求解析、回调地址校验、授权码一次性消费、token 交换、userinfo、兼容端点、敏感材料不落地日志。
- oidc 插件：discovery 字段、issuer 精确匹配、JWKS 验签、`id_token` claims、`nonce` 透传、token 错误、userinfo 子声明一致性。
- 宿主：`ApplicationAuthorizationService` 的通用入口、快速回跳、默认应用、插件未注册、应用停用；`LoginServiceImpl` 不再依赖 `.oauth2` / `.oidc` 实现类型。
- 回归：现有静态 SP 的 `/oauth/authorize` → `/sp/callback` → `/oauth/token` → `/oidc/userinfo` 闭环。
- 手工联调：按 D10 与 sample 完成真实 OIDC 登录。

## Risks / Trade-offs

- [OIDC 细节不满足 Spring Security 校验，sample 启动或回调失败] → 用 Nimbus 签发 RS256 `id_token`，discovery/JWKS/issuer/nonce 全部按标准实现；先跑 discovery 与 token 单元测试，再做真实 sample 联调。
- [OIDC 插件依赖 OAuth2 插件，安装 OIDC 会同时启用 OAuth2 端点] → 当前仓库同时需要两者，接受该依赖；若后续要求单插件安装，再抽 `application-plugin-oauth2-support`。
- [进程内 RSA 密钥重启后失效] → 演示环境接受；如需持久化，在 `OidcKeyService` 中通过 `ApplicationPluginBootstrap.setting` 指向本地密钥文件，后续独立变更。
- [旧 `oauth_application` / `oauth_code` 数据不再读取] → 不做破坏性删除；新 `application` 表用 `INSERT OR IGNORE` 种子，旧表保留便于回滚。旧授权码在升级后无法兑换，符合短 TTL 语义。
- [主模块删除 OAuth2 类后，静态 SP 或测试仍引用旧路径] → 保留 `/oauth/authorize`、`/oauth/token`、`/oidc/userinfo` 兼容端点；先跑通静态 SP 回归，再删旧类。
- [插件私有表与宿主事务边界不一致] → 插件只通过 `ApplicationPluginBootstrap.dataSource()` 取连接，禁止裸调 `getConnection()`；`fetchResult` 与 token 服务使用 `@Transactional`，并用回滚测试验证。
- [自动装配遗漏导致插件静默不生效] → 每个插件模块显式提供 `AutoConfiguration.imports`；验收断言 `/application/{plugin}/authorize` 与插件端点可访问。
- [应用键跨插件冲突] → 唯一约束为 `(application_plugin_id, application_key)`，解析必须同时带插件标识。
- [SQLite 单写者与插件建表时序] → 插件在 `initialize` 中执行 `CREATE TABLE IF NOT EXISTS`，不依赖宿主 `spring.sql.init` 的资源顺序；插件表不建跨宿主表的外键。

## Migration Plan

```text
Step 1  契约与模块骨架
        父 pom 增加三个模块；建 application-plugin-core 的 SPI、模型、注册表、宿主接口
        主模块暂不切换，保证可编译

Step 2  通用应用注册表与授权入口
        新增 application 表、JdbcApplicationRegistry、默认应用
        新增 ApplicationAuthorizeController / ApplicationAuthorizationService
        LoginServiceImpl 改依赖 ApplicationRegistry 与 core 注册表
        旧 SecuritySSOFilter 删除或降级为兼容转发

Step 3  抽离 OAuth2 插件
        把 OAuth2ApplicationPlugin、授权码/token/userinfo 逻辑迁入 application-plugin-oauth2
        保留 /oauth/authorize、/oauth/token、/oidc/userinfo 兼容端点
        删除主模块 OAuth2 类与 oauth_application/oauth_code 读写
        跑静态 SP 闭环回归

Step 4  OIDC 插件
        实现 discovery、JWKS、token、userinfo、id_token、nonce 透传
        新增 OIDC 应用种子
        改 login-boot-sample issuer，启动两边做真实联调

Step 5  清理与文档
        更新登录流程文档中指向主模块应用插件的描述
        补架构测试与敏感材料测试
        归档变更
```

回滚：每个 Step 独立提交，可 `git revert` 回到上一状态。Step 2/3 之前旧表与旧代码仍在；Step 3 之后回滚需要恢复旧 `SecuritySSOFilter`、OAuth2 类与 `data.sql` 种子。旧 `oauth_application` / `oauth_code` 表不删除，回滚后仍可读取旧数据。

## Open Questions

- 是否需要把签名密钥持久化到本地文件，以支持进程重启后已签发 `id_token` 仍可验签？当前按演示环境接受进程内密钥，不影响本次规格。
- 应用管理 UI 何时引入？本次只提供通用注册表与插件 schema 声明，管理面后续复用认证源管理的 schema 渲染模式。
