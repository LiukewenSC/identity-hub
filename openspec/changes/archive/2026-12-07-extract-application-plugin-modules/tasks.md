# Tasks

## 1. 模块骨架与 core 契约

- [x] 1.1 在父 `pom.xml` 增加 `application-plugin-core`、`application-plugin-oauth2`、`application-plugin-oidc` 三个模块并创建各自 `pom.xml`；验证：`mvn -q -DskipTests package` 能完成聚合构建
- [x] 1.2 在 `application-plugin-core` 创建 `ApplicationPlugin`、`ApplicationPluginRegistry`、`DefaultApplicationPluginRegistry`、`ApplicationInstanceView`、`ApplicationAuthorizeRequest`、`ApplicationSessionView`、`ApplicationUserView`、`CrossSiteRedirectDirective`、`KeyValue`、`ApplicationPluginBootstrap`、`ApplicationRegistry`、`ApplicationUserDirectory`、`ApplicationPluginException`、`ApplicationPluginErrorCode`；验证：`mvn -q -pl application-plugin-core -am test` 编译通过
- [x] 1.3 为 core 增加注册表按插件标识索引、视图只读、错误码默认值、CSRD GET/POST 结构测试；验证：`mvn -q -pl application-plugin-core -am test` 通过
- [x] 1.4 在 core javadoc 写明插件不得自建连接池、不得裸调 `DataSource.getConnection()`，必须经 `JdbcTemplate`/`DataSourceUtils`；验证：`mvn -q -pl application-plugin-core dependency:tree` 不包含 Spring/JDBC 依赖

## 2. 通用应用注册表与授权入口

- [x] 2.1 在 `sso-server` 的 `schema.sql` 新增 `application` 表，在 `data.sql` 种子 `demo_app`、`demo_app_b` 与 OIDC sample 应用；验证：新增/更新种子测试，`mvn -q -pl sso-server -am test -Dtest=ApplicationSeedTest` 通过
- [x] 2.2 实现 `JdbcApplicationRegistry` 与 `DefaultApplicationUserDirectory`，按 `applicationPluginId + applicationKey`、`applicationId`、默认应用查询并过滤停用应用；验证：新增 `JdbcApplicationRegistryTest` 覆盖命中、未命中、停用、跨插件同键
- [x] 2.3 新增 `ApplicationAuthorizeController` 与 `ApplicationAuthorizationService`，映射 `GET/POST /application/{applicationPluginId}/authorize`，完成插件查找、应用解析、插件参数解析、登录态创建、快速回跳与登录页 302；验证：MockMvc 覆盖未知插件、未知应用、有效请求创建登录态、已有会话直接 CSRD
- [x] 2.4 重构 `LoginServiceImpl` 使用 core `ApplicationPluginRegistry` 与宿主 `ApplicationRegistry`，新增 `initLoginState(ApplicationInstanceView, ApplicationAuthorizeRequest, ...)` 重载，`fetchResult` 按应用插件调用 `finishAuthorization` 并标记事务；验证：`LoginServiceImplTest`、`LoginFinishTransactionTest` 通过，`LoginServiceArchitectureTest` 不依赖 `.oauth2`/`.oidc`
- [x] 2.5 新增 `ApplicationPluginRegistryConfig`，装配 `DefaultApplicationPluginRegistry` 与 `ApplicationPluginBootstrap`（透传授权码/access token TTL），并让 `LoginDataController` 返回默认应用 key；验证：Spring 上下文加载测试与 `LoginDataController` 测试通过
- [x] 2.6 更新 `docs/登录流程详解.md` 中应用注册表、通用授权入口与 `application` 表的描述；验证：文档中的路径与 `ApplicationAuthorizeController` 映射一致

## 3. 抽离 OAuth2 应用插件

- [x] 3.1 创建 `application-plugin-oauth2` 的 pom、自动装配与 `AutoConfiguration.imports`，声明 core、`spring-boot-autoconfigure`、`spring-jdbc`、`spring-webmvc`、Jackson 依赖；验证：`mvn -q -pl application-plugin-oauth2 -am test` 编译通过
- [x] 3.2 将 `OAuth2ApplicationPlugin`、`OAuth2ApplicationConfig`（`clientSecret`/`redirectUris`/`scopes`）、授权请求解析与 CSRD 生成迁入插件；验证：插件单测覆盖合法授权、未登记回调、GET CSRD、已有会话快速回跳
- [x] 3.3 在 oauth2 support 包实现 `application_authorization_code` 与 `application_access_token` 表、授权码一次性消费、access token 签发/过期校验；验证：SQLite 仓储与 service 测试覆盖过期、重放、客户端/回调不匹配、事务回滚
- [x] 3.4 实现 `/oauth/token`、`/oidc/userinfo`、`/application/oauth2/token`、`/application/oauth2/userinfo` 控制器与 `/oauth/authorize` 到 `/application/oauth2/authorize` 的兼容跳转；验证：MockMvc 覆盖 Basic 认证、错误密钥、`unsupported_grant_type`、userinfo 401
- [x] 3.5 删除主模块 `application/**`、`SecuritySSOFilter`、`OAuthController`、`OAuthService(Impl)`、`OAuthApplication`、`OAuthCode` 及对应仓储；验证：`mvn -q -pl sso-server -am test` 通过且主模块源码无 OAuth2 实现类引用
- [x] 3.6 跑现有静态 SP OAuth2 闭环回归：`/oauth/authorize` → `/sp/callback` → `/oauth/token` → `/oidc/userinfo`；验证：浏览器完成登录并看到 userinfo 页面
- [x] 3.7 增加架构测试，断言 `LoginServiceImpl`、`ApplicationAuthorizationService` 不依赖 `com.cu.sso.application.oauth2` 或 `.oidc` 实现类型；验证：架构测试通过
- [x] 3.8 更新 `docs/登录流程详解.md` 与 `docs/登录流程核心设计决策说明.md` 中 OAuth2 应用插件、兼容端点与授权码存储的描述；验证：文档不再引用主模块 `OAuth2ApplicationPlugin`/`OAuthServiceImpl`

## 4. 新增 OIDC 应用插件

- [x] 4.1 创建 `application-plugin-oidc` 的 pom、自动装配与 `AutoConfiguration.imports`，依赖 `application-plugin-oauth2` 与 `nimbus-jose-jwt`；验证：`mvn -q -pl application-plugin-oidc -am test` 编译通过
- [x] 4.2 实现 `OidcApplicationConfig`、`OidcApplicationPlugin` 与授权请求解析，校验 `response_type=code`、`openid` scope、`nonce` 与登记回调地址；验证：单测覆盖合法请求、缺少 openid、缺少 nonce、未登记回调
- [x] 4.3 实现 `OidcKeyService`、JWKS 控制器与 RS256 `id_token` 签名，`kid` 与 JWKS 公钥匹配；验证：单测用 JWKS 公钥验签 `id_token`，并断言不输出私钥参数
- [x] 4.4 实现 OIDC token 控制器与服务：消费授权码、读取 `protocol_data` 中的 `nonce`/`scope`、返回 access token 与 `id_token`，支持 `client_secret_basic`/`client_secret_post` 与错误响应；验证：MockMvc 覆盖成功、错误密钥、重放、过期、`unsupported_grant_type`
- [x] 4.5 实现 `/.well-known/openid-configuration` 与 `/application/oidc/userinfo`，discovery 发布 issuer、授权/token/JWKS/userinfo 端点与能力声明，userinfo 的 `sub` 与 `id_token` 一致；验证：MockMvc 覆盖 discovery 字段、issuer 精确匹配、合法/无效 token
- [x] 4.6 增加 OIDC 敏感材料测试：失败日志与错误响应不得出现 `id_token`、access token、`client_secret`、授权码、`nonce`、`state`；验证：`OidcSensitiveDataTest` 通过
- [x] 4.7 在 identity-hub 种子新增 OIDC 应用（`application_key=client_50d901b5844247df`，回调 `http://localhost:8080/login/oauth2/code/demo-oidc`），并把 `login-boot-sample` 的 `demo-oidc` issuer 改为 `http://localhost:9001`；验证：先启动 identity-hub 后 sample 能拉取 discovery 并启动
- [x] 4.8 完成真实 OIDC 联调：打开 sample 登录页 → OIDC 入口 → `admin / admin123` → 回到 sample；验证：sample `/api/me` 返回 admin，且再次发起 OIDC 登录走 identity-hub 快速回跳
- [x] 4.9 更新 OIDC 插件 README 或 `docs/` 中的 discovery/JWKS/token/userinfo 端点与 sample 联调步骤；验证：按文档中的命令可复现 discovery 与登录

## 5. 集成验证与收尾

- [x] 5.1 增加宿主集成测试：通用授权入口 → 登录态 → `fetch_result` → 插件 CSRD → token → userinfo；验证：测试在 `sso-server` 模块通过
- [x] 5.2 运行全仓 `mvn -q test`；验证：所有模块测试通过
- [x] 5.3 检查主模块不再包含具体应用插件实现：`rg "OAuth2ApplicationPlugin|OAuthController|SecuritySSOFilter|OAuthApplication|OAuthCode" sso-server/src/main` 无结果；验证：命令输出为空
- [x] 5.4 回归静态 SP OAuth2 闭环与 `login-boot-sample` OIDC 闭环；验证：两个 SP 均能完成登录并取得用户信息
- [x] 5.5 运行 `openspec validate extract-application-plugin-modules --strict`；验证：校验通过

## Workflow follow-up

- 在项目评审要求满足后归档本变更，并验证归档结果。
