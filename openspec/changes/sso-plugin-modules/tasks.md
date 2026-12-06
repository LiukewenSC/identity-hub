# Tasks

## 1. 骨架与包名迁移

- [x] 1.1 将根 pom 改为 `packaging=pom` 的聚合工程 `cu-sso`，声明 `sso-server`、`authentication-plugin-core`、`authentication-plugin-oidc`、`authentication-plugin-password` 四个 module，并验证 `mvn -q -N validate` 通过
- [x] 1.2 创建 `authentication-plugin-core` 模块骨架，pom 只声明 JDK 与测试依赖（无 spring-*、无 jdbc、无主模块 artifact），验证 `mvn -q -pl authentication-plugin-core dependency:tree` 输出中不含 spring 与 `sso-server`
- [x] 1.3 将现有 `src/main`、`src/test` 移入 `sso-server` 模块目录，`spring-boot-maven-plugin` 仅保留在 `sso-server`，验证 `mvn -q -pl sso-server -am -DskipTests package` 产出可执行 jar
- [x] 1.4 主模块包名 `com.cu.sso.*` → `com.cu.sso.server.*`（含 `@SpringBootApplication` 主类、测试与资源内引用），验证 `mvn -q -pl sso-server -am test` 全绿且 `grep -r "com\.cu\.sso\.\(model\|plugin\|service\|repository\|controller\)"` 在 sso-server 源码中无残留
- [x] 1.5 确认 `login-demo.*` 配置前缀、`data/login-demo.db`、HTTP 路径与 `schema.sql` 表名均未改动，验证方式：`git diff --stat` 仅覆盖包声明与 import，`application.yml` 无变化

## 2. core 契约定型

- [x] 2.1 将 `plugin/` 下 9 个 SPI 文件迁入 `com.cu.sso.plugin.core` 与 `.model`，`application/` 应用插件 SPI 保持留在主模块，验证 core 编译通过且 sso-server 编译通过
- [x] 2.2 在 core 定义 `AuthType`、`AuthSource`、`AuthTraceView`、`AuthenticatedPrincipal`，替换 SPI 对主模块 `AuthType`/`EnterpriseAuth`/`UdAccount` 的引用；`AuthTraceView` 为 final 类、只有 getter、不含 status 与身份回填字段，`AuthSource` 视图不含 `userFieldMapping`/`enabled`/`displayOrder`；验证方式为 core 新增单元测试断言这两个类型不暴露被排除字段
- [x] 2.3 在主模块实现 `AuthTraceView.from(AuthTrace)` 与 `AuthSource` 视图映射，验证 sso-server 测试全绿且 `AuthTrace`、`TraceStatus`、`UdAccount` 仍留在主模块包内
- [x] 2.4 在 `com.cu.sso.plugin.core.host` 定义宿主回调契约：`UserDirectory`（`resolve(AuthSource, externalSubject) → Optional<AuthenticatedPrincipal>`）、`PasswordValidationService` / `PasswordValidateResult`（原样搬入不改名）、`PluginBootstrap`（`dataSource()`、`traceTtlSeconds()`、`setting(k)`），验证 core 编译通过且 `user_field_mapping` 白名单逻辑仍在宿主实现内
- [x] 2.5 在 core 定义 `AuthenticationPluginException` 与 `PluginErrorCode`（`INVALID_PROTOCOL_STATE` / `INVALID_AUTH_SOURCE_CONFIG` / `AUTHENTICATION_FAILED`），插件链路代码不再 import 主模块 `BusinessException` / `ErrorCode`，验证方式为 `grep -r "com\.cu\.sso\.server\.exception" authentication-plugin-core/src` 无结果
- [x] 2.6 将 `DefaultPluginRegistry` 改为 core 内纯 Java 实现（保留 `register` 能力），主模块只做 Bean 装配，验证注册表单测在无 Spring 上下文时通过
- [x] 2.7 改造 `RedirectAuthenticationPlugin` 为两阶段契约：新增 `Optional<String> resolveTraceId(RedirectCallbackRequest)`、`handleCallback` 改名并改为 `evaluateCallback(RedirectCallbackRequest, AuthTraceView)`、`RedirectCallbackRequest` 删除恒为 null 的 `traceId` 字段；`InlineAuthenticationPlugin.authenticate` 增加 `AuthTraceView` 参数；`buildAuthUrl` 返回类型保持 `String`，验证方式为全仓编译通过（过渡实现先保持旧行为）
- [x] 2.8 为 core 增加契约文档注释（含两条硬约束：不得自建连接池、不得裸调 `getConnection()`），验证方式：`grep -n "getConnection" authentication-plugin-core/src` 命中的仅为约束说明文字

## 3. OIDC 插件模块落地

- [x] 3.1 创建 `authentication-plugin-oidc` 模块，依赖 `authentication-plugin-core`、`nimbus-jose-jwt`（从主 pom 移除该依赖）与装配用 `spring-boot-autoconfigure`、`spring-jdbc`，验证 `mvn -pl authentication-plugin-oidc dependency:tree` 不含 `sso-server`，且 spring 依赖仅为 `spring-boot-autoconfigure` 与 `spring-jdbc`
- [x] 3.2 将 `com.cu.sso.oidc` 8 个文件、`OidcPlugin`、`OidcAuthContext`、`OidcAuthContextRepository(+impl)`、`OidcProtocolContextService` 迁入 `com.cu.sso.plugin.oidc`，验证插件模块编译通过
- [x] 3.3 插件在 `initialize(PluginBootstrap)` 中用宿主 `DataSource` 经 `JdbcTemplate` 执行 `CREATE TABLE IF NOT EXISTS oidc_auth_context`（保留对 `auth_trace` 的外键与级联），并从主模块 `schema.sql` 删除该表定义；验证方式为启动应用后表结构与索引存在、且插件未创建自有连接池（`grep -rn "new HikariDataSource\|getConnection()" authentication-plugin-oidc/src` 无命中）
- [x] 3.4 插件改用 `AuthSource` 视图读取 `auth_plugin_attributes`，用 `UserDirectory.resolve(...)` 换取 `AuthenticatedPrincipal`，不再引用 `UdAccount`/`LocalUserResolver`/`AppProperties`；验证方式为新增插件单测断言 `user_field_mapping` 非法时由宿主返回配置非法错误、插件侧不感知该字段
- [x] 3.5 实现 `resolveTraceId`：state 缺失或与浏览器绑定 cookie 不符时抛 `AuthenticationPluginException(INVALID_PROTOCOL_STATE)`，上下文缺失或过期时返回 `Optional.empty()`，命中时返回 traceId 且**不删除不标记**该上下文；验证方式为插件单测覆盖三种分支并断言解析后上下文仍可被再次读取
- [x] 3.6 实现 `evaluateCallback`：令牌交换、ID Token 校验、`consume(state)`，返回 `AuthResult` 且不再写 `auth_trace`；验证方式为 `OidcPluginTest` 调整后全绿，并断言插件不再持有任何轨迹仓储依赖
- [x] 3.7 主模块新增 `AuthenticationCompletionService`：`@Transactional` 内完成 resolve → 加载 trace → 校验存在/未过期/`status == PENDING`/`authenticationPluginId`/`enterpriseAuthId` → `evaluateCallback` → `updateAuthResult`，并删除 `OidcTraceService`；验证方式为新增编排服务单测覆盖校验失败分支（含已 CONSUMED 轨迹被拒绝且未触发令牌交换，用 IdP 客户端 mock 断言零调用）
- [x] 3.8 `RedirectCallbackController` 改为调用编排服务，保留 GET/POST 分发、`callbackCookieName` cookie 清理、前端 hash 跳转与错误码结构；验证方式为 `RedirectCallbackControllerTest` 全绿且响应 302 目标 URL 与重构前逐字段一致
- [x] 3.9 实现 `PluginErrorCode` → `ErrorCode` 映射（编排服务与 `GlobalExceptionHandler`），保留 `OIDC_INVALID_STATE` 等既有对外细粒度码；验证方式为 `OidcSensitiveDataTest` 全绿且断言响应与日志不含 code/token/client_secret/state/nonce/code_verifier
- [x] 3.10 插件模块添加 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自注册配置类，主模块只新增依赖、不改 `@ComponentScan` 与任何源码；验证方式为删除该文件后 OIDC 实例从认证源列表消失、恢复后重新出现
- [x] 3.11 迁移并调整 OIDC 相关测试到插件模块（协议单元）与主模块（编排集成），验证 `mvn -q -pl authentication-plugin-oidc,sso-server -am test` 全绿

## 4. 密码插件模块落地

- [x] 4.1 创建 `authentication-plugin-password` 模块并迁入 `PasswordPlugin` 至 `com.cu.sso.plugin.password`，验证插件模块依赖树不含 `sso-server` 且 `spring-security-crypto` 仍留在主模块
- [x] 4.2 从 `PasswordPlugin.authenticate` 移除 trace 查询、三条件归属校验与 `updateAuthResult` 调用，改由 `AuthenticationCompletionService` 的内联路径承担；验证方式为 `PasswordPlugin` 仅依赖 core 类型且行数明显收敛
- [x] 4.3 `AuthenticateController.validate_password` 接入编排服务的内联路径，保持 `ApiResult<AuthResult>` 响应字段不变（`traceId`/`loginStateId` 由宿主回填）；验证方式为该端点集成测试断言响应结构与重构前一致
- [x] 4.4 `DefaultPasswordValidationService` 改为实现 core 的 `PasswordValidationService` 并留在主模块，插件不自建账号查询；验证方式为密码错误与账号禁用/锁定/归档三类场景的返回码与重构前一致
- [x] 4.5 密码插件添加 `AutoConfiguration.imports` 自注册，验证 `system_plugin_password` 实例在仅添加依赖的前提下出现在认证源列表
- [x] 4.6 迁移 `PasswordPluginTest` 到插件模块（脱离宿主仓储），验证 `mvn -q -pl authentication-plugin-password -am test` 全绿

## 5. 事务与边界一致性验证

- [x] 5.1 验证插件私有写入参与宿主事务：在编排服务测试中让 `updateAuthResult` 之后抛异常，断言 `oidc_auth_context` 对应行仍存在（未消费）且 trace 仍为 PENDING
- [x] 5.2 验证重放与并发：同一 state 二次回调被拒；轨迹已 CONSUMED 后回调被拒且不触发令牌交换；`mvn -q -pl sso-server -am test` 全绿
- [x] 5.3 端到端手工验证 OIDC 全流程（list_first_authns → begin_first_auth → IdP 授权 → callback → finish_first_auth → fetch_result）与密码全流程，验证浏览器可正常登录并建立会话、回调页不泄露协议材料。2026-12-06 以重构后 jar 在内置浏览器实测通过：OIDC 轨迹 `3adda8fb…` 状态 CONSUMED 且回填 `open_id`/`user_uuid`，成功后 `oidc_auth_context` 残留 0 行（仅 PENDING 轨迹留有上下文），login_state `LS_622bee…` 为 FINISHED 并绑定 `SS_a2356d…`，SP 回调页显示 IdP 身份 `usr_admin_001`；密码轨迹 `4b79e670…` CONSUMED 并绑定 `SS_5195c8…`；已有会话再次访问登录页直接下发新 code（SSO 免登复用）；服务端日志命中授权码/state/traceId/id_token/client_secret/code_verifier/明文密码均为 0 次
- [x] 5.4 验证主模块未被反向污染：`mvn -q dependency:tree` 断言插件与 core 均无 `sso-server` 依赖；确认主流程代码中不存在 OIDC 协议分支，验证方式为 `grep -rn "oidc" sso-server/src/main/java` 仅命中编排与错误码映射处

## 6. 文档与收尾

- [x] 6.1 更新 `docs/登录流程核心设计决策说明.md` 的插件章节，补充"接口插件化 → 模块插件化"的边界与轨迹归属变化，验证方式为文档中的两阶段时序与 `AuthenticationCompletionService` 实际代码一致
- [x] 6.2 更新 `docs/登录流程完全指南.md` 的模块布局与 OIDC 回调小节（含 `oidc_auth_context` 归属插件、接口清单不变），验证方式为文档所述接口路径与响应示例与实测一致
- [x] 6.3 在仓库根新增或更新构建说明（4 模块结构、各模块依赖归属、如何新增一个认证源插件模块），验证方式是按文档步骤从零执行 `mvn -q -DskipTests package` 成功

## Workflow follow-up

- 由用户以 `/opsx:apply` 启动实施；实施阶段仅按本 tasks 推进，不在 explore 结论之外扩展范围。
- 实施完成并通过全量测试后，再执行 `openspec archive` 将三个 delta 合入主 specs。
