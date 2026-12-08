# Tasks

## 1. 模块与依赖

- [x] 1.1 创建 `application-plugin-saml` 模块目录与 `pom.xml`，引入 `application-plugin-core`、OpenSAML 5.2.3、Spring Boot 自动装配/Web MVC/JDBC、Jackson 与 BouncyCastle 依赖；验证：`mvn -q -pl application-plugin-saml -am compile` 通过
- [x] 1.2 在根 `pom.xml` 注册新模块，并在 `sso-server/pom.xml` 增加对新模块的依赖；验证：`mvn -q -pl sso-server -am compile` 通过
- [x] 1.3 添加自动装配入口 `SamlPluginAutoConfiguration` 与 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`；所有新增类型与 public/protected 方法按注释规范写 Javadoc（`@author kewen`、`@since 2026-12-07`），验证：`mvn -pl application-plugin-saml checkstyle:check` 通过
- [x] 1.4 创建 `META-INF/application-plugin/saml/schema.json` 初版并在宿主 `PluginConfigSchemaParser` 测试中确认可解析；验证：新增/执行 schema 解析测试通过

## 2. 签名密钥与 IdP metadata

- [x] 2.1 实现 `SamlIdpKeyService`：首次启动生成 RSA 2048 密钥与自签证书，建 `saml_idp_signing_key` 表并持久化，后续启动复用；验证：首次生成、重复初始化、证书可解析的单元测试通过
- [x] 2.2 实现 `SamlMetadataController`，发布 entityID、IDPSSODescriptor、签名证书、四种 NameIDFormat、HTTP-Redirect SingleSignOnService 与显式 `WantAuthnRequestsSigned="false"`；验证：MockMvc 测试断言 XML 字段与无 SingleLogoutService
- [x] 2.3 为 metadata 增加安全断言：响应不包含私钥、密钥库口令或对称密钥；验证：敏感数据测试通过
- [x] 2.4 在 `docs/SAML应用插件.md` 记录 metadata 端点、entityID 来源、`WantAuthnRequestsSigned=false` 与密钥轮换步骤；验证：文档中的命令和 URL 与实际端点一致

## 3. 应用配置与插件注册

- [x] 3.1 实现 `SamlApplicationConfig` 与 `SamlApplicationConfigParser`，解析 `acsUrl`、`nameIdFormat`、`nameIdAttribute`、`signResponse`、`audience`，对缺失/非法配置抛 `ApplicationPluginException(INVALID_APPLICATION_CONFIG)`；验证：合法与非法配置单元测试通过
- [x] 3.2 完成 `schema.json` 的字段、必填、默认值、select options 与 `help` 文案，确保宿主管理面能渲染和校验；验证：schema 解析测试与宿主应用实例创建测试通过
- [x] 3.3 实现 `SamlApplicationPlugin` 的 `applicationPluginId()`、`displayName()`、`configSchemaLocation()` 与 `resolveApplication()`；验证：插件标识、schema 路径与按 SP entityID 解析应用的单元测试通过
- [x] 3.4 在 `SamlPluginAutoConfiguration` 中装配配置解析器、密钥服务、AuthnRequest 解析器、Response 构造器与插件 Bean，并在启动时执行密钥初始化；验证：Spring 上下文加载测试能取得 `saml` 插件
- [x] 3.5 在 `docs/SAML应用插件.md` 记录应用配置字段、默认值与 NameID 语义；验证：文档字段与 `schema.json` 一致

## 4. AuthnRequest 解析与校验

- [x] 4.1 实现 Redirect 绑定解码：Base64 解码、`Inflater(nowrap=true)` 解压、UTF-8 XML 安全解析（禁用 DOCTYPE、外部实体与外部 DTD）；验证：合法压缩请求可解析、损坏 Base64/XML 被拒绝的测试通过
- [x] 4.2 实现 AuthnRequest 校验：版本、ID、IssueInstant 5 分钟窗口、Destination、Issuer、ACS、ProtocolBinding、ForceAuthn、IsPassive、NameIDPolicy、`Signature`/`SigAlg` 拒绝与 RelayState 80 字节限制；验证：每条规则至少一个单元测试
- [x] 4.3 实现 `resolveApplication` 的两种解析路径：有 `SAMLRequest` 时按 Issuer 查应用，无 `SAMLRequest` 时按 `sp` 查应用；验证：未知 Issuer、未知 sp、两者都缺失的测试通过
- [x] 4.4 为合法 SP 发起请求增加集成测试：`ApplicationAuthorizationService.authorize` 能创建登录态并保存 requestId、ACS、RelayState；验证：`sso-server` 中 SAML 授权入口测试通过

## 5. SAMLResponse 构造与回跳

- [x] 5.1 实现 NameID 映射：`unspecified` 按 `nameIdAttribute`，`emailAddress` 用邮箱，`persistent` 用 UUID，`transient` 每次随机；验证：四种格式的单元测试通过
- [x] 5.2 实现用户属性声明：uid、displayName、mail、telephoneNumber 使用标准 OID 与 FriendlyName，空值不输出；验证：属性断言测试通过
- [x] 5.3 实现 `SamlResponseBuilder`：构造 Response/Assertion/Subject/Conditions/AuthnStatement，签名 Assertion，`signResponse=true` 时同时签名 Response；验证：OpenSAML 解析生成结果并验证签名、Audience、Destination、NotOnOrAfter 的测试通过
- [x] 5.4 实现 CSRD：POST 到登记 ACS，`postParameters` 包含 `SAMLResponse` 与可选 `RelayState`；SP 发起写入 `InResponseTo`，IdP 发起省略；验证：两种流程的 `finishAuthorization` 单元测试通过
- [x] 5.5 增加敏感数据测试：错误消息与日志不包含完整 `SAMLRequest`、`SAMLResponse`、`RelayState`、断言 XML 或私钥；验证：`SamlApplicationPluginSensitiveDataTest` 通过
- [x] 5.6 在 `docs/SAML应用插件.md` 记录 Response 字段、签名策略、有效期与 IdP 发起入口；验证：文档与实现常量一致

## 6. 宿主装配、种子与集成测试

- [x] 6.1 在 `sso-server/src/main/resources/db/data.sql` 使用独立 seed key 增加 `identity-hub-saml-demo` 应用实例，key 为 `identity-hub-saml-sp`，attributes 指向示例 ACS；验证：重复执行 `data.sql` 不产生重复行
- [x] 6.2 更新 `ApplicationSeedTest` 的应用实例数量与 SAML 行断言；验证：`mvn -pl sso-server test -Dtest=ApplicationSeedTest` 通过
- [x] 6.3 在宿主应用插件目录测试中确认 `saml` 插件及其 schema 可见；验证：`ApplicationPluginInstanceAdminControllerTest` 或 schema catalog 测试通过
- [x] 6.4 扩展 `ApplicationPluginArchitectureTest`，确认宿主 `ApplicationAuthorizationService` 与 `LoginServiceImpl` 不引用 `.saml` 实现类型；验证：架构测试通过
- [x] 6.5 新增 SAML 全链路集成测试：授权入口 → 登录态 → finishFirstAuth → fetchResult → 解析 SAMLResponse 并验证签名/Audience/InResponseTo；验证：`mvn -pl sso-server test -Dtest=ApplicationPluginIntegrationTest` 通过
- [x] 6.6 运行 `mvn -q -pl sso-server -am test`，确认既有 OAuth2/OIDC/SAML 认证源测试不受影响；验证：全部测试通过

## 7. 示例 SP 接入

- [x] 7.1 在 `login-boot-sample/src/main/resources/application.yml` 增加 `identity-hub-saml` registration：`sp-entity-id=identity-hub-saml-sp`、`metadata-resource=http://localhost:9001/application/saml/metadata`，保留原 `demo-saml`；验证：identity-hub 启动后示例应用启动无配置错误
- [x] 7.2 在示例 README 增加 Identity Hub SAML 联调章节，写明启动顺序、SP 入口、IdP 发起入口与预期 `/api/me`；验证：按文档步骤可以复现
- [x] 7.3 启动 identity-hub 与示例 SP，浏览器访问 `http://localhost:8080/saml2/authenticate/identity-hub-saml`，完成 `admin/admin123` 登录；验证：示例 `/api/me` 返回 `admin`，无签名/Audience/Destination/InResponseTo 错误
- [x] 7.4 在 identity-hub 已有会话时访问 `http://localhost:9001/application/saml/authorize?sp=identity-hub-saml-sp`；验证：示例接受未请求响应，`/api/me` 返回 `admin`

## 8. 自动化联调与全量校验

- [x] 8.1 新增 `scripts/saml-application-live-e2e.ps1`，自动完成 identity-hub 登录、SP 发起流程、IdP 发起流程与 `/api/me` 断言；验证：脚本在本地启动的两个服务上退出码为 0
- [x] 8.2 检查 `application-plugin-saml` 的依赖树不包含 Spring Security；验证：`mvn -pl application-plugin-saml dependency:tree` 中无 `spring-security-*`
- [x] 8.3 运行全量构建与注释校验；验证：`mvn -q verify` 通过
- [x] 8.4 手动复查 `docs/SAML应用插件.md` 与示例 README 的 URL、端口、账号与配置键；验证：文档中的每条命令/URL 可执行或可访问
