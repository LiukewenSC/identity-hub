# Proposal

## Why

identity-hub 目前只能作为 SAML 的 SP（`authentication-plugin-saml`）接入外部 IdP，缺少作为 IdP 向外部 SAML SP 下发断言的应用程序插件。因此标准 SAML SP（如 `login-boot-sample`）无法把 identity-hub 当作 IdP 接入，SP 发起与 IdP 发起两种 SAML 登录模式都不可用。

## What Changes

- 新增 `application-plugin-saml` 模块，作为独立应用插件实现 SAML 2.0 IdP 能力，宿主不出现 SAML 协议分支。
- 支持 **SP 发起**：SP 通过 HTTP-Redirect 绑定发送 `AuthnRequest`，插件解析并校验 Issuer、ACS、Destination、时间与 Request ID，登录完成后以 **HTTP-POST** 绑定回送签名 `SAMLResponse`。
- 支持 **IdP 发起**：通过通用授权入口 `GET /application/saml/authorize?sp=<SP entityID>` 直接发起，最终生成不含 `InResponseTo` 的未请求响应。
- 新增 IdP metadata 端点，发布 entityID、签名证书、HTTP-Redirect SSO 地址与 NameID 格式；**不发布** SingleLogoutService。
- 插件使用 **OpenSAML** 完成 XML 构造、签名与编码；**不引入 Spring Security**。
- IdP 签名密钥首次启动生成并以 RSA 2048 自签证书持久化到插件私有表，重启复用；metadata 只输出证书，不输出私钥。
- 新增 SAML 应用配置 schema：ACS、NameID 格式与属性来源、Response 签名开关、Audience 覆盖。
- 新增 identity-hub 应用实例种子与示例项目 `login-boot-sample` 的 `identity-hub-saml` registration 配置，使标准 SP 仅通过配置即可接入。
- 宿主授权编排、会话状态机与 `application-plugin-spi` 契约保持不变；因只使用 HTTP-Redirect AuthnRequest，不需要修改宿主 CSRF 豁免。

### Non-goals

- 不支持 HTTP-POST 绑定的 AuthnRequest。
- 不支持签名 AuthnRequest 的验签；携带 `Signature`/`SigAlg` 的请求会被拒绝，metadata 显式声明 `WantAuthnRequestsSigned=false`。
- 不支持 SAML Single Logout（SLO）、断言加密、Artifact/SOAP 绑定。
- 不新增应用门户或应用列表页面；IdP 发起使用直接 URL。
- 不做签名密钥轮换管理界面。
- 不把示例 SP 改为 OpenSAML 实现；示例 SP 继续使用其现有 Spring Security SAML 标准接入。

## Capabilities

### New Capabilities

- `saml-application-plugin`: identity-hub 作为 SAML IdP 的应用程序插件能力，包括 metadata 发布、SP 发起的 AuthnRequest 校验、签名 Response 下发、IdP 发起、应用配置与签名密钥生命周期。

### Modified Capabilities

无。宿主通用授权入口、应用插件 SPI 与应用实例管理契约均不需要改变。

## Impact

- 新增模块：`application-plugin-saml`，并加入根 `pom.xml` 与 `sso-server` 依赖。
- 新增插件私有表：`saml_idp_signing_key`，由插件在宿主 DataSource 上自建。
- 新增公开端点：`GET /application/saml/metadata`、`GET /application/saml/authorize`（复用通用入口）。
- 新增应用实例种子：`identity-hub-saml-demo`（`applicationPluginId=saml`，key=`identity-hub-saml-sp`）。
- 修改 `sso-server` 的 `db/data.sql`、`ApplicationSeedTest` 与相关集成测试。
- 修改示例项目 `C:\Users\kewen\Projects\kewen-framework\sample\login-boot-sample` 的 `application.yml` 与 README，仅增加 SAML 配置，不改 Java 代码。
- 新增依赖：OpenSAML 5、BouncyCastle（自签证书生成）、Spring JDBC/Web MVC（插件装配与端点），不引入 Spring Security。
