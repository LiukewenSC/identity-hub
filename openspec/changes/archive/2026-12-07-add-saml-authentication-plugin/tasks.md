# Tasks

## 1. 模块与构建接线

- [x] 1.1 新建 `authentication-plugin-saml` Maven 模块，父工程指向 `identity-hub`，在父 `pom.xml` 注册模块并增加 `opensaml.version=5.2.3`；验证方式：`mvn -q -pl authentication-plugin-saml -am -DskipTests package` 成功，且 `target/classes` 下存在模块包目录。
- [x] 1.2 在 SAML 模块声明 `authentication-plugin-core`、`opensaml-saml-api`、`opensaml-saml-impl`、`spring-boot-autoconfigure`、`spring-jdbc`、`spring-web`、`jackson-databind` 及测试依赖，并只在本模块 POM 声明 Shibboleth 仓库；验证方式：`mvn -q -pl authentication-plugin-saml dependency:tree -Dincludes=org.opensaml` 能解析 5.2.3 依赖。
- [x] 1.3 实现 `SamlPluginAutoConfiguration` 与 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`，先注册一个最小 `SamlPlugin` Bean；验证方式：新增 `ApplicationContextRunner` 测试，断言上下文中存在 `system_plugin_saml` 插件 Bean。
- [x] 1.4 在 `sso-server/pom.xml` 增加 `authentication-plugin-saml` 依赖；验证方式：`mvn -q -pl sso-server -am -DskipTests package` 成功，且 `sso-server` 测试上下文能加载 SAML 插件。

## 2. 配置与私有上下文

- [x] 2.1 实现 `SamlPluginConfig`：解析并校验 `idpEntityId`、`idpSsoUrl`、`spEntityId`、`acsUrl`、`idpCertificate`，支持原始 Base64 与 PEM 证书；补充 `SamlPluginConfigTest` 覆盖完整配置、缺字段、非法 JSON、非法证书。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlPluginConfigTest` 通过。
- [x] 2.2 实现 `SamlAuthContext`、`SamlAuthContextRepository`、`JdbcSamlAuthContextRepository`，在 `initializeSchema()` 中创建 `saml_auth_context` 表与过期索引；补充仓储测试覆盖保存、按 state 查询、过期不可见、一次性消费。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=JdbcSamlAuthContextRepositoryTest` 通过。
- [x] 2.3 实现 `SamlProtocolContextService`，生成随机 RelayState、AuthnRequest ID 和有效期；补充测试断言值与有效期。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlProtocolContextServiceTest` 通过。
- [x] 2.4 在 README 的模块结构与依赖归属表补充 SAML 模块、OpenSAML 依赖和 `auth_plugin_attributes` 字段说明；验证方式：按 README 的字段示例能构造一个可被 `SamlPluginConfig` 解析的 JSON。

## 3. 授权发起与轨迹绑定

- [x] 3.1 实现 `SamlAuthnRequestBuilder`，使用 OpenSAML 构造 AuthnRequest（Destination、Issuer、ACS、ProtocolBinding、NameIDPolicy），Deflate + Base64 后拼接 `SAMLRequest` 与 `RelayState`；补充测试解码 URL 并断言各字段。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlAuthnRequestBuilderTest` 通过。
- [x] 3.2 实现 OpenSAML 初始化引导（`InitializationService.initialize()`），在插件 `initialize(PluginBootstrap)` 中调用，测试在 `@BeforeAll` 中初始化；验证方式：Builder/Unmarshaller 测试在无 Spring Web 环境下可重复通过。
- [x] 3.3 实现 `SamlPlugin.buildAuthUrl`：解析实例配置、创建并保存协议上下文、返回带 `SAMLRequest` 和 `RelayState` 的 IdP SSO URL；补充测试断言上下文已保存且只使用当前实例配置。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlPluginTest` 通过。
- [x] 3.4 实现 `resolveTraceId`：校验 `RelayState` 与 `saml_relay_state` Cookie 一致，按 state 查询未过期上下文并返回 traceId，且不消费上下文；补充测试覆盖正常、Cookie 缺失、Cookie 不匹配、上下文过期。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlPluginTest` 通过。

## 4. 回调校验与身份映射

- [x] 4.1 实现 SAMLResponse 的 Base64 解码与安全 XML 解析，禁用 DOCTYPE、外部实体和外部 DTD，并用 OpenSAML Unmarshaller 解析为 `Response`；补充测试覆盖合法响应、畸形 Base64、XXE 载荷。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlResponseParserTest` 通过。
- [x] 4.2 实现签名校验：支持 Response 签名与 Assertion 签名，必须使用实例配置证书，使用 `SAMLSignatureProfileValidator` 与 `SignatureValidator`，不信任 KeyInfo；补充测试覆盖合法签名、篡改断言、无签名、错误证书。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlSignatureValidatorTest` 通过。
- [x] 4.3 实现协议字段校验：Status、Issuer、Audience、Destination/Recipient、InResponseTo、Conditions 与 SubjectConfirmationData 时间窗口（允许 60 秒偏差）；补充每个失败场景的测试。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlResponseValidatorTest` 通过。
- [x] 4.4 实现 NameID、展示名属性提取与本地账号映射：NameID 交给 `ExternalIdentityResolver`，展示名优先取 `displayNameAttribute`，缺失时回退本地账号展示名；补充测试覆盖映射成功、展示名命中、回退、用户不存在。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlIdentityExtractorTest` 通过。
- [x] 4.5 实现 `evaluateCallback` 完整编排：二次校验 RelayState/Cookie/trace、协议校验、消费上下文、返回 `AuthResult`；补充测试覆盖成功、重放、trace 不匹配、敏感材料不进入异常消息。验证方式：`mvn -q -pl authentication-plugin-saml test -Dtest=SamlPluginTest,SamlPluginSensitiveDataTest` 通过。

## 5. 宿主集成与文档

- [x] 5.1 在 `sso-server` 新增 `SamlAuthenticationPluginIntegrationTest`：测试内生成 RSA 密钥与自签证书，用 OpenSAML 构造并签名 SAMLResponse，插入 `system_plugin_saml` 实例，走 `init_login_state → list_first_authns → begin_first_auth → completeRedirect → finish_first_auth → fetch_result`；验证方式：`mvn -q -pl sso-server -am test -Dtest=SamlAuthenticationPluginIntegrationTest` 通过，断言 trace 成功、本地用户 `admin`、阶段 `LOGIN_COMPLETE`。
- [x] 5.2 补一个宿主架构断言，确认 `LoginServiceImpl` 与主流程不引用 `com.cu.sso.plugin.saml` 或 SAML 专用类型；验证方式：`mvn -q -pl sso-server -am test -Dtest=LoginServiceArchitectureTest` 通过。
- [x] 5.3 更新 `README.md`：新增 SAML 模块、依赖归属、插件 ID、实例配置示例和本地联调前置条件；验证方式：按 README 步骤能解释/复现一次 SAML 实例配置。
- [x] 5.4 更新 `docs/登录流程完全指南.md`（或新增 SAML 专题文档）：补充 SAML 发起、回调、验签、NameID 映射与 SameSite 说明；验证方式：文档中的端点和字段与实现代码一致。

## 6. 前端浏览器绑定

- [x] 6.1 修改 `frontend/src/views/LoginPage.vue`：REDIRECT 认证源跳转前，若 `locationURL` 含 `RelayState`，写入 `saml_relay_state` Cookie；HTTPS 使用 `SameSite=None; Secure`，HTTP 使用 `SameSite=Lax`。验证方式：代码审查确认 OIDC `state` 行为不变，且 SAML 分支不读取/覆盖 `oidc_state`。
- [x] 6.2 修改 `frontend/src/views/AuthCallback.vue`：为 `INVALID_PROTOCOL_STATE` 增加通用“回调已过期或已使用”提示，不影响现有 OIDC 错误码；验证方式：`npm run build` 成功。
- [x] 6.3 重新构建前端静态资源到 `sso-server/src/main/resources/static/frontend/login`；验证方式：构建产物中存在 `saml_relay_state` 字符串，且页面可正常加载。
- [x] 6.4 在 README 或联调文档说明前端 Cookie 构建步骤与跨站 SameSite 要求；验证方式：按文档执行 `npm run build` 后产物路径正确。

## 7. 本地 IdP 应用与实例数据

- [x] 7.1 在 kw-idp-simple 创建 SAML 应用：`sso_type=saml`、`client_id=identity-hub-sp`、`client_name=Identity Hub`、`sub=username`，`protocol_config.acsUrl=http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback`，并配置 `displayName` 属性映射；验证方式：`GET http://localhost:9010/saml/metadata?id=<id>` 返回 200，且包含 X509 证书与 Redirect SSO 端点。
- [x] 7.2 从 IdP 元数据提取证书，向 identity-hub 的 `authentication_plugin_instance` 插入 `saml` 实例，写入 D2 配置与 `user_field_mapping=username`；验证方式：`list_first_authns` 返回 `system_plugin_saml`，且响应不包含 `auth_plugin_attributes`。
- [x] 7.3 提供 `scripts/saml-live-e2e.ps1`（或等价脚本）完成：登录 IdP、发起 identity-hub SAML、解析 auto-post HTML、POST 回调、finish、fetch；验证方式：脚本输出 trace `auth_success=true`、username `admin`、stage `LOGIN_COMPLETE`。
- [x] 7.4 在联调文档记录 IdP 应用创建、证书轮换和实例配置步骤；验证方式：按文档从零执行一次配置，能得到可用的 SAML 实例。

## 8. 端到端验收

- [x] 8.1 执行全量构建与测试：`mvn test`；验证方式：所有模块测试通过，默认测试不依赖 9010 的 kw-idp-simple。
- [x] 8.2 执行真实联调：使用 kw-idp-simple 的 `admin/admin123` 完成一次完整 SP 发起流程；验证方式：认证轨迹 `auth_success=true`、本地用户为 `admin`、登录态进入 `LOGIN_COMPLETE`，且日志不含 SAMLResponse、RelayState、NameID 或证书。
- [x] 8.3 验证失败路径：篡改 SAMLResponse 签名、缺失 Cookie、重复回调各一次；验证方式：均被拒绝，未建立会话，未回填成功身份。
- [x] 8.4 验证多实例隔离：配置两个 SAML 实例并使用不同证书/Endpoint 发起；验证方式：各自使用自己的配置，互不串用。

## Workflow follow-up

- 在项目评审要求满足后归档本变更。
- 归档后验证 `openspec/specs/saml-authentication-plugin/spec.md` 已生成。
