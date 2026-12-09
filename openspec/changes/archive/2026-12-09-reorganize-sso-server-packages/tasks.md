# Tasks

## 1. 基线、清理与规则骨架

- [x] 1.1 运行 `mvn -q verify` 记录当前基线；验证：命令退出码为 0，现有测试与 Checkstyle 全部通过。
- [x] 1.2 新增 `sso-server/src/test/java/com/cu/sso/server/architecture/PackageBoundaryTest.java`，先落地当前已满足的 Entity/Mapper 边界规则，并为后续功能边界规则预留 `@ArchTest` 方法；验证：`mvn -pl sso-server test -Dtest=PackageBoundaryTest` 通过。
- [x] 1.3 删除无引用 DTO `FinishAuthRequest`、`TokenResponse`、`UndoRequest`；验证：全仓搜索三个类名无结果，`mvn -pl sso-server test` 通过。

## 2. login 分包

- [x] 2.1 创建 `login/api`，迁入 `LoginAuthController`、`LoginStateController`、`LoginResultController`、`LoginDataController`、`PortalController` 及请求/响应 DTO；验证：`mvn -pl sso-server test -Dtest=LoginDataControllerTest` 通过，`controller` 包下不再有 Login/Portal 控制器。
- [x] 2.2 创建 `login/service`，迁入 `LoginService`、`LoginServiceImpl`、`LoginFlowEngine`、`LoginStateBindingService`、`SpCodeCipher` 及 `BeginAuthResult`、`ListAuthResult`、`LoginInitResult`、`FinishAuthResult`、`FetchResultResponse`、`LogoutResponse`；验证：`mvn -pl sso-server test -Dtest=LoginFlowEngineTest,LoginFinishTransactionTest,LoginStateBindingServiceTest` 通过，`login` 内不再 import `controller.dto`。
- [x] 2.3 创建 `login/domain` 与 `login/store`，迁入 `LoginState`、`LoginSession`、`LoginStage`、`LoginStateContext`、`LoginSteps`、`SpCodePayload`、`AuthInfoDto` 及三个登录 Store；验证：`mvn -pl sso-server test -Dtest=LoginFlowEngineTest,RedisMultiInstanceLoginTest` 通过，`model`/`store` 中不再有登录类型。
- [x] 2.4 创建 `login/web`，迁入 `LoginStateParam`、`LoginStateResolver`；拆分 `WebMvcConfig`，登录参数解析器注册放 `login/config`，静态资源与页面路由放 `web/config`；验证：Spring MVC 上下文测试通过，登录接口的 `@LoginStateParam` 仍可解析。
- [x] 2.5 创建 `login/error`，迁入 `LoginErrors`、`LoginStateException`；验证：`mvn -pl sso-server test -Dtest=LoginFinishTransactionTest,GlobalExceptionHandlerTest` 通过。
- [x] 2.6 迁移登录相关测试到 `login` 对应包，并更新 `TestLoginStates` 等夹具引用；验证：`mvn -pl sso-server test -Dtest='Login*Test'` 通过。
- [x] 2.7 在 `PackageBoundaryTest` 增加 `login` 内部规则：`login/domain` 不依赖 `login/api`/`login/service`，`login/api` 不依赖 `repository.mybatis.entity/mapper`；验证：`mvn -pl sso-server test -Dtest=PackageBoundaryTest` 通过。

## 3. authentication 分包

- [x] 3.1 创建 `authentication/api`，迁入 `AuthenticateController`、`RedirectCallbackController` 及 `AuthenticateRequest`、`AuthenticateResponse`、`Credential`、`SendVerificationCodeRequest`、`SendVerificationCodeResponse`；验证：`mvn -pl sso-server test -Dtest=AuthenticateControllerUnifiedEndpointTest,AuthenticateControllerVerificationCodeTest,RedirectCallbackControllerTest` 通过。
- [x] 3.2 创建 `authentication/domain`、`authentication/store`、`authentication/support`，迁入 `AuthenticationPluginInstance`、`AuthTrace`、`TraceStatus`、`AuthTraceStore`、`PluginParamsConverter`；验证：`mvn -pl sso-server test -Dtest=AuthenticationCompletionServiceTest,LocalUserResolverTest` 通过。
- [x] 3.3 创建 `authentication/repository`，迁入 `AuthenticationPluginInstanceRepository`、`MybatisAuthenticationPluginInstanceRepository`、`AuthenticationPluginInstanceEntity`、`AuthenticationPluginInstanceMapper`；新增 `AuthenticationPersistenceConfiguration` 并配置本功能 `@MapperScan`；验证：`mvn -pl sso-server test -Dtest=MybatisAuthenticationPluginInstanceRepositoryTest` 通过，主类不再扫描该 Mapper 包。
- [x] 3.4 创建 `authentication/service`，迁入 `AuthenticationCompletionService`、`LocalUserResolver`；验证：相关测试通过，`LoginServiceImpl` 仍能完成认证轨迹校验。
- [x] 3.5 新增 `authentication/error/AuthTraceErrors`，从 `LoginErrors` 拆出 `LOGIN_TRACE_ID_EXPIRED`、`TRACE_NOT_MATCH_LOGIN_STATE`、`TRACE_ALREADY_CONSUMED`，更新登录与认证调用方；验证：`authentication` 主代码不再 import `login`，`mvn -pl sso-server test -Dtest=LoginFinishTransactionTest,AuthenticationCompletionServiceTest` 通过。
- [x] 3.6 创建 `authentication/config`，迁入 `PluginRegistryConfig`、`DataInitializer`；验证：Spring 上下文测试通过，OIDC 密钥初始化测试 `DataInitializerTest` 通过。
- [x] 3.7 更新 `admin/authentication` 的 import 与测试；验证：`mvn -pl sso-server test -Dtest=AuthenticationSourceAdminControllerTest` 通过。
- [x] 3.8 在 `PackageBoundaryTest` 增加规则：`authentication` 不依赖 `login`，`authentication/api` 不依赖 MyBatis Entity/Mapper；验证：`mvn -pl sso-server test -Dtest=PackageBoundaryTest` 通过。

## 4. application 与 notification 分包

- [x] 4.1 创建 `application/api`、`application/service`、`application/registry`、`application/web`、`application/domain`，迁入 `ApplicationAuthorizeController`、`ApplicationAuthorizationService`、`ApplicationSessionViewFactory`、`DefaultApplicationUserDirectory`、`RepositoryApplicationRegistry`、`CrossSiteRedirectDirectiveWriter`、`ApplicationPluginInstance`；验证：`mvn -pl sso-server test -Dtest=ApplicationPluginIntegrationTest,RepositoryApplicationRegistryTest,DefaultApplicationUserDirectoryTest` 通过。
- [x] 4.2 创建 `application/repository`，迁入 `ApplicationPluginInstanceRepository`、`MybatisApplicationPluginInstanceRepository`、`ApplicationPluginInstanceEntity`、`ApplicationPluginInstanceMapper`；新增 `ApplicationPersistenceConfiguration` 并配置本功能 `@MapperScan`；验证：`mvn -pl sso-server test -Dtest=MybatisApplicationPluginInstanceRepositoryTest` 通过。
- [x] 4.3 创建 `application/error`、`application/config`，迁入 `ApplicationInstanceErrors`、`ApplicationPluginRegistryConfig`；验证：`ApplicationSeedTest` 与 Spring 上下文测试通过。
- [x] 4.4 创建 `notification/service`、`notification/domain`，迁入 `NotificationService`、`NotificationSendResult`、`SystemNotificationRequest`、`UserNotificationRequest`、`NotificationPluginInstance`；验证：`mvn -pl sso-server test -Dtest=NotificationServiceTest` 通过。
- [x] 4.5 创建 `notification/repository`，迁入 `NotificationPluginInstanceRepository`、`NotificationSettingRepository` 及 MyBatis 实现/Entity/Mapper；新增 `NotificationPersistenceConfiguration` 并配置本功能 `@MapperScan`；验证：`mvn -pl sso-server test -Dtest=MybatisNotificationPluginInstanceRepositoryTest,MybatisNotificationSettingRepositoryTest` 通过。
- [x] 4.6 创建 `notification/error`、`notification/config`，迁入 `NotificationSourceErrors`、`NotificationPluginRegistryConfig`；验证：`NotificationSourceAdminServiceTest` 通过。
- [x] 4.7 更新 `admin/application`、`admin/notification` 的 import 与测试；验证：`mvn -pl sso-server test -Dtest=ApplicationPluginInstanceAdminControllerTest,NotificationSourceAdminControllerTest` 通过。
- [x] 4.8 在 `PackageBoundaryTest` 增加 `application`/`notification` 的 API 与 Entity/Mapper 隔离规则；验证：`mvn -pl sso-server test -Dtest=PackageBoundaryTest` 通过。

## 5. web、error 与 config 收口

- [x] 5.1 创建 `web/api`、`web/error`、`web/filter`、`web/security`，迁入 `ApiResult`、`GlobalExceptionHandler`、`CachedBodyFilter`、`CachedBodyRequestWrapper`、`FilterExceptionBridge`、`CsrfFilter`、`SessionCookieManager`；验证：`mvn -pl sso-server test -Dtest=GlobalExceptionHandlerTest,CsrfFilterAdminExemptionTest` 通过。
- [x] 5.2 创建 `error`，迁入 `BusinessException`、`AuthorizationException`、`CommonErrors`；业务错误保留在各功能 `error` 包；验证：`mvn -pl sso-server test` 通过。
- [x] 5.3 将 `AppProperties` 保留在 `config`，更新所有功能对配置的 import；验证：`mvn -pl sso-server test -Dtest=AppPropertiesTest` 通过。
- [x] 5.4 删除空的旧包 `controller`、`service`、`model`、`repository`、`store`、`resolver`、`filter`、`plugin`、`exception`；验证：全仓搜索无旧包声明，`mvn -pl sso-server test` 通过。
- [x] 5.5 在 `PackageBoundaryTest` 增加规则：`web`、`cache`、`error` 不依赖业务功能包；业务功能不依赖 `admin`；验证：`mvn -pl sso-server test -Dtest=PackageBoundaryTest` 通过。

## 6. admin 收口

- [x] 6.1 创建 `admin/security`，迁入 `AdminTokenFilter`；验证：`mvn -pl sso-server test -Dtest=AdminTokenFilterTest,CsrfFilterAdminExemptionTest` 通过。
- [x] 6.2 更新 `admin/user`、`admin/department`、`admin/authentication`、`admin/application`、`admin/notification`、`admin/pluginconfig` 对业务功能的 import，保持子包结构不变；验证：`mvn -pl sso-server test -Dtest='*Admin*Test'` 通过。
- [x] 6.3 验证业务功能没有反向依赖 `admin`；验证：`rg "com\\.cu\\.sso\\.server\\.admin" sso-server/src/main/java/com/cu/sso/server/login sso-server/src/main/java/com/cu/sso/server/authentication sso-server/src/main/java/com/cu/sso/server/application sso-server/src/main/java/com/cu/sso/server/notification` 无结果，`PackageBoundaryTest` 通过。

## 7. 集成校验与文档

- [x] 7.1 更新 `docs/登录流程详解.md`、`docs/登录流程完全指南.md` 及 `conventions` 中出现的旧包名与类名；验证：文档中不再出现 `com.cu.sso.server.controller`、`com.cu.sso.server.service`、`com.cu.sso.server.model`、`com.cu.sso.server.repository` 等旧路径。
- [x] 7.2 更新 `PersistenceBoundaryTest` 与其余 ArchUnit 测试的包路径；验证：`mvn -pl sso-server test -Dtest='*ArchitectureTest,*BoundaryTest,PackageBoundaryTest'` 通过。
- [x] 7.3 运行关键集成测试 `LoginFinishTransactionTest`、`ApplicationPluginIntegrationTest`、`UserAdminTransactionTest`；验证：三个测试全部通过，登录闭环、应用授权和管理端事务无回归。
- [x] 7.4 运行全量 `mvn -q verify`；验证：命令退出码为 0，编译、测试、Checkstyle 全部通过。
- [x] 7.5 运行 `openspec validate reorganize-sso-server-packages --type change --strict`；验证：无校验错误。

## Workflow follow-up

- 项目评审通过后归档本 change：`openspec archive reorganize-sso-server-packages`。
- 归档后运行 `openspec validate --all --strict` 验证归档结果。
