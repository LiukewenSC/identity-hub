# Design

## Context

参见 `proposal.md` 的动机。当前实现约束如下：

- identity-hub 使用 `application-plugin-core` 的 `ApplicationPlugin` SPI，宿主通过 `GET/POST /application/{applicationPluginId}/authorize` 分发应用协议；宿主不解释协议字段。
- identity-hub 没有引入 Spring Security；现有 `authentication-plugin-saml` 是 SP 方向（identity-hub 作为 SP 访问外部 IdP），不能作为本插件的基础。
- `login-boot-sample` 是独立的 Spring Security SAML SP 验证端。它通过 IdP metadata 构建 `RelyingPartyRegistration`，使用 HTTP-Redirect 或 HTTP-POST 发送 AuthnRequest，并在 ACS 校验签名、Audience、Destination 与 `InResponseTo`。
- 宿主把请求参数以 `Map<String, String>` 交给插件；插件可以在当前 HTTP 请求上下文中读取 base URL。`ApplicationPluginBootstrap` 提供宿主 DataSource，用于插件私有状态。
- identity-hub 的会话 Cookie 未显式设置 `SameSite`，现代浏览器默认按 `Lax` 处理。跨站 HTTP-POST 不会携带该 Cookie，因此本设计选择 Redirect AuthnRequest，避免 SSO 会话复用退化。

```text
application-plugin-core
        ^
        | 实现 ApplicationPlugin
        |
application-plugin-saml  ---> OpenSAML 5（XML/签名）
        |
        | 只使用 ApplicationPluginBootstrap / ApplicationRegistry / ApplicationUserDirectory
        v
identity-hub 宿主（无 SAML 协议分支）
```

## Goals / Non-Goals

**Goals:**

- 新增一个可独立构建、自动装配的 SAML IdP 应用插件。
- 支持 SP 发起的 HTTP-Redirect AuthnRequest，登录完成后以 HTTP-POST 下发签名 SAMLResponse。
- 支持 IdP 发起的直接入口，不依赖 AuthnRequest。
- 发布标准 IdP metadata，使 `login-boot-sample` 仅改配置即可接入。
- 签名密钥跨重启复用，metadata 与断言使用同一证书。
- 保持宿主协议中立：不新增宿主 SAML 分支，不修改 `application-plugin-spi`。
- 用真实 SP 验证 SP 发起与 IdP 发起两条链路。

**Non-Goals:**

- HTTP-POST 绑定的 AuthnRequest；因此不需要修改宿主 CSRF 豁免。
- 签名 AuthnRequest 的验签；携带 `Signature`/`SigAlg` 的请求直接拒绝。
- SAML Single Logout、断言加密、Artifact/SOAP 绑定。
- 应用门户、应用列表或管理员“启动应用”页面。
- 签名密钥轮换管理界面。
- 把 `login-boot-sample` 改为 OpenSAML 实现；它继续作为 Spring Security 标准 SP 验证端。
- 修改 identity-hub 的登录状态机或会话 Cookie 策略。

## Decisions

### D1: 新增 `application-plugin-saml` 模块，只使用 OpenSAML

新增模块：

```text
application-plugin-saml/
  pom.xml
  src/main/java/com/cu/sso/application/saml/
    SamlApplicationPlugin.java
    SamlApplicationConfig.java
    SamlApplicationConfigParser.java
    SamlAuthnRequest.java
    SamlAuthnRequestParser.java
    SamlResponseBuilder.java
    SamlIdpKeyService.java
    SamlMetadataController.java
    SamlPluginAutoConfiguration.java
  src/main/resources/META-INF/application-plugin/saml/schema.json
  src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

依赖：

- `application-plugin-core`
- OpenSAML 5.2.3（`opensaml-saml-api`、`opensaml-saml-impl`，使用 Shibboleth 仓库）
- `spring-boot-autoconfigure`、`spring-webmvc`、`spring-jdbc`
- `jakarta.servlet-api`（provided）
- `tools.jackson.core:jackson-databind`
- BouncyCastle（`bcprov-jdk18on`、`bcpkix-jdk18on`，用于生成自签证书）。`sso-server` 如果直接声明 `bcpkix`，必须保持 compile 作用域；test 作用域会覆盖插件的传递依赖，导致运行期 `NoClassDefFoundError`。
- 测试依赖：`spring-boot-starter-test`、`sqlite-jdbc`

**为什么不复用 `authentication-plugin-saml`：** 该模块是 SP 方向，依赖 `authentication-plugin-core` 和认证源宿主契约。应用插件依赖认证插件会打破模块边界，也会把两套协议上下文耦合在一起。OpenSAML 初始化、XML 安全解析、Redirect 解码等小工具在应用插件内单独实现，保持应用插件只依赖 `application-plugin-core`。

**为什么不用 Spring Security：** identity-hub 当前没有 Spring Security；引入它会带来过滤器链、Cookie、CSRF 与现有自定义登录编排的冲突。OpenSAML 足以完成断言构造、签名与 metadata 输出；示例 SP 继续使用它自己的 Spring Security。

### D2: AuthnRequest 只支持 HTTP-Redirect，Response 固定 HTTP-POST

选择理由：

- SAML 2.0 要求 AuthnRequest 支持 HTTP-Redirect；标准 SP 都能使用。
- 不需要修改宿主 `CsrfFilter`，因为 Redirect 是 GET。
- 跨站场景下 `SameSite=Lax` 会话 Cookie 能随顶层 GET 导航发送，已有 identity-hub 会话可以复用。
- Response 使用 POST 是 SAML 的常规做法，也避免 URL 长度限制。

解码与校验：

```text
SAMLRequest (query parameter, URL-decoded by servlet)
    -> Base64 decode
    -> Inflater(nowrap=true)
    -> UTF-8 XML
    -> 安全 XML 解析（禁用 DOCTYPE / 外部实体 / 外部 DTD）
```

校验规则：

| 项目 | 规则 |
| --- | --- |
| XML 根元素 | `AuthnRequest` |
| Version | 必须为 `2.0` |
| ID | 非空，作为后续 `InResponseTo` |
| IssueInstant | 与当前时间偏差不超过 5 分钟 |
| Destination | 存在时必须精确等于 `{baseUrl}/application/saml/authorize` |
| Issuer | 必须等于应用实例 key（SP entityID） |
| `AssertionConsumerServiceURL` | 存在时必须等于应用配置的 `acsUrl`；缺失时使用配置值 |
| `ProtocolBinding` | 存在时必须为 HTTP-POST；否则拒绝 |
| `ForceAuthn` | 为 `true` 时拒绝，宿主当前不支持强制重新认证 |
| `IsPassive` | 为 `true` 时拒绝，宿主无法保证无交互 |
| `NameIDPolicy.Format` | 存在时必须是支持的四种格式之一；否则拒绝 |
| `Signature` / `SigAlg` | 存在时拒绝；本版本不支持签名 AuthnRequest |
| `RelayState` | 原样保存；长度不超过 80 字节，超长拒绝 |

保存到登录态的协议材料（通过 `ApplicationAuthorizeRequest.parameters`）：

```text
saml.requestId              AuthnRequest.ID，SP 发起时用于 InResponseTo
saml.acsUrl                 本次请求确认的 ACS
saml.relayState             可选，原样回传
saml.idpInitiated           false
saml.requestedNameIdFormat  可选，SP 在 NameIDPolicy 中请求的格式
```

`resolveApplication` 需要先解析 `SAMLRequest` 取得 Issuer；这会让同一份 XML 被解析两次。为避免重复解析带来的不一致，解析器内部可以把“解析结果”缓存到当前请求的属性中，或让 `parseAuthorizationRequest` 重新解析并再次校验。实现时优先选择无状态、可测试的重复解析，不引入跨请求缓存。

**替代方案：同时支持 HTTP-POST AuthnRequest。** 需要宿主豁免 `/application/*/authorize` 的 CSRF，并处理跨站 POST 下 `SameSite=None; Secure` 的会话 Cookie；还会改变“已有会话直接签发”的语义。本版本不做，留作后续独立变更。

### D3: IdP 发起复用通用授权入口

入口：

```text
GET /application/saml/authorize?sp=<SP entityID>&RelayState=<optional>
```

流程：

```text
没有 SAMLRequest
    -> 从 sp 参数取 SP entityID
    -> registry.findByApplicationPluginIdAndKey("saml", sp)
    -> 读取应用配置的 acsUrl
    -> 记录 idpInitiated=true
    -> 宿主创建登录态（无会话则进入登录页）
    -> 登录完成后生成无 InResponseTo 的 SAMLResponse
```

不新增宿主 SPI，也不新增“应用启动”服务。`ApplicationAuthorizationService` 仍然只做通用编排；SAML 的 `sp` 参数含义完全由插件解释。

**替代方案：宿主新增通用 `/application/{pluginId}/initiate` 接口。** 这需要修改 SPI、宿主服务和测试；当前通用授权入口已经足够，没必要扩大宿主契约。

### D4: 签名密钥持久化到插件私有表

表由插件在 `initialize` 时自建：

```sql
CREATE TABLE IF NOT EXISTS saml_idp_signing_key (
  id INTEGER PRIMARY KEY,
  private_key TEXT NOT NULL,
  certificate TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
```

- 固定 `id = 1`，只保存一套当前签名密钥。
- 首次启动生成 RSA 2048 密钥对与自签 X.509 证书（有效期 10 年），私钥与证书分别以 Base64 DER 存储。
- 后续启动读取并复用；若表为空则重新生成。
- metadata 只输出证书 Base64；断言签名的 `KeyInfo` 也只包含证书。
- 私钥不进入响应、日志、metadata 或异常消息。

**替代方案：进程内生成（类似 OIDC 插件）。** 重启后证书变化，示例 SP 已加载的 metadata 会失效，必须重新拉取并重启 SP，不适合作为可反复验证的 IdP。**替代方案：外部 keystore/PEM。** 更适合生产，但增加配置与运维步骤；本版本用数据库持久化，后续可替换为 keystore。

### D5: IdP metadata 端点

```text
GET /application/saml/metadata
```

文档结构：

```xml
<md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata"
                     entityID="{baseUrl}/application/saml/metadata">
  <md:IDPSSODescriptor WantAuthnRequestsSigned="false"
                       protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
    <md:KeyDescriptor use="signing">
      <ds:KeyInfo xmlns:ds="http://www.w3.org/2000/09/xmldsig#">
        <ds:X509Data>
          <ds:X509Certificate>{certificateBase64}</ds:X509Certificate>
        </ds:X509Data>
      </ds:KeyInfo>
    </md:KeyDescriptor>
    <md:NameIDFormat>urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified</md:NameIDFormat>
    <md:NameIDFormat>urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress</md:NameIDFormat>
    <md:NameIDFormat>urn:oasis:names:tc:SAML:2.0:nameid-format:persistent</md:NameIDFormat>
    <md:NameIDFormat>urn:oasis:names:tc:SAML:2.0:nameid-format:transient</md:NameIDFormat>
    <md:SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect"
                            Location="{baseUrl}/application/saml/authorize"/>
  </md:IDPSSODescriptor>
</md:EntityDescriptor>
```

- `WantAuthnRequestsSigned` 必须显式写值，否则示例的 `IdpMetadataParser` 会 NPE。
- 只发布 HTTP-Redirect，不发布 HTTP-POST；示例的 `IdpMetadataParser` 会因此选择 Redirect。
- 不发布 `SingleLogoutService`；示例的本地登出不依赖 identity-hub SLO。
- entityID 与 SSO 地址从当前请求 base URL 派生，与 OIDC discovery 的 issuer 处理方式一致。生产部署必须使用稳定的外部域名；更换域名后需要让 SP 重新拉取 metadata。

### D6: 响应构造与签名

固定字段：

```text
Response.Issuer            = {baseUrl}/application/saml/metadata
Response.Destination       = 应用配置的 acsUrl
Response.InResponseTo      = SP 发起时 = AuthnRequest.ID；IdP 发起时省略
Response.Status            = Success
Assertion.Issuer           = 同上
Assertion.Subject.NameID   = 按 D7 映射
Assertion.Audience         = 应用配置的 audience，缺省为应用实例 key
Conditions.NotBefore       = now - 60s
Conditions.NotOnOrAfter    = now + 300s
SubjectConfirmationData    = Recipient=acsUrl, NotOnOrAfter=now+300s,
                             InResponseTo=同上（IdP 发起时省略）
AuthnStatement.AuthnInstant= now
AuthnStatement.SessionIndex= 宿主 bindSessionId；缺失时用 Assertion ID
AuthnContextClassRef       = urn:oasis:names:tc:SAML:2.0:ac:classes:unspecified
```

签名：

- 默认只签 Assertion；`signResponse=true` 时同时对 Response 签名。
- 使用 `SignatureConstants.ALGO_ID_SIGNATURE_RSA_SHA256` 与 `ALGO_ID_C14N_EXCL_OMIT_COMMENTS`。
- `KeyInfo` 放 IdP 证书；不包含私钥。
- 先签名 Assertion，再把 Assertion 放入 Response；如果签名 Response，再对 Response 签名。
- Base64 编码后放入 CSRD 的 `postParameters`：

```json
{
  "method": "POST",
  "action": "<acsUrl>",
  "postParameters": [
    {"key": "SAMLResponse", "value": "<base64>"},
    {"key": "RelayState", "value": "<optional>"}
  ]
}
```

### D7: NameID 与用户属性

NameID 格式映射：

| 格式 | 值来源 |
| --- | --- |
| `urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified` | `nameIdAttribute`：`username`（默认）、`email`、`uuid`、`displayName` |
| `urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress` | 用户邮箱 |
| `urn:oasis:names:tc:SAML:2.0:nameid-format:persistent` | 用户 UUID |
| `urn:oasis:names:tc:SAML:2.0:nameid-format:transient` | 每次登录随机 UUID |

如果 SP 在 `NameIDPolicy.Format` 中指定格式，优先使用该格式；未指定时使用应用配置的 `nameIdFormat`。`emailAddress` 格式下邮箱为空时，登录失败并返回归一化配置/用户错误，不回显用户信息。

属性声明（`NameFormat=urn:oasis:names:tc:SAML:2.0:attrname-format:uri`）：

| Name | FriendlyName | 值 |
| --- | --- | --- |
| `urn:oid:0.9.2342.19200300.100.1.1` | `uid` | username |
| `urn:oid:2.16.840.1.113730.3.1.241` | `displayName` | displayName |
| `urn:oid:0.9.2342.19200300.100.1.3` | `mail` | email |
| `urn:oid:2.5.4.20` | `telephoneNumber` | phone |

用户字段通过 `ApplicationUserDirectory.findByUuid(session.getUdAccountUuid())` 获取。用户不存在时拒绝签发，不生成部分断言。

### D8: 应用配置 schema

`META-INF/application-plugin/saml/schema.json`：

| 字段 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `acsUrl` | url | 是 | — | SP ACS，必须精确匹配 |
| `nameIdFormat` | select | 是 | `unspecified` | 四种支持格式 |
| `nameIdAttribute` | select | 是 | `username` | 仅 `unspecified` 格式使用 |
| `signResponse` | boolean | 否 | `false` | 是否同时签名 Response |
| `audience` | text | 否 | 应用 key | AudienceRestriction 覆盖 |

不提供 `wantAuthnRequestsSigned` 或 `spSigningCertificate`：metadata 统一声明不要求 AuthnRequest 签名；带签名的请求直接拒绝。这样避免了“全局 metadata 开关”和“单应用开关”语义冲突。

### D9: 种子数据与示例 SP 配置

identity-hub 新增应用实例（使用新的 seed key，保证已有数据库也能补种）：

```text
applicationPluginInstanceId    = identity-hub-saml-demo
applicationPluginId            = saml
applicationPluginInstanceKey   = identity-hub-saml-sp
name                           = Identity Hub SAML Sample
attributes                     = {
  "acsUrl": "http://localhost:8080/login/saml2/sso/identity-hub-saml",
  "nameIdFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
  "nameIdAttribute": "username"
}
```

`login-boot-sample` 的 `application.yml` 增加：

```yaml
cu:
  security:
    login:
      saml:
        registrations:
          - registration-id: identity-hub-saml
            sp-entity-id: identity-hub-saml-sp
            display-name: Identity Hub（SAML 测试）
            metadata-resource: "http://localhost:9001/application/saml/metadata"
```

- `sp-entity-id` 与 identity-hub 应用实例 key 精确一致。
- ACS 由 `login-processing-url` 模板自动展开为
  `http://localhost:8080/login/saml2/sso/identity-hub-saml`。
- `metadata-resource` 使用 URL 资源，启动时拉取当前 metadata；要求先启动 identity-hub。
- 保留原有 `demo-saml`（9010）配置，互不影响。
- 原 `demo-oidc` 改为手动 OAuth2 占位端点，避免 9010 不在线时示例应用无法启动；需要测 9010 自动发现时再改回 `protocol-type: oidc`。
- 不修改示例 Java 代码；登录页会根据 registration 自动出现 SAML 按钮。

### D10: 错误处理与敏感数据

插件通过 `ApplicationPluginException` 表达失败，宿主映射为 400：

| 场景 | 错误码建议 |
| --- | --- |
| 缺少 `SAMLRequest` 且缺少 `sp` | `INVALID_AUTHORIZATION_REQUEST` |
| 解码/XML/格式错误 | `INVALID_AUTHORIZATION_REQUEST` |
| Issuer 或应用不存在 | `INVALID_AUTHORIZATION_REQUEST` |
| ACS 不匹配 | `INVALID_REDIRECT_URI` |
| Destination/时间/ID 校验失败 | `INVALID_PROTOCOL_STATE` |
| 带签名 AuthnRequest | `UNSUPPORTED_RESPONSE_TYPE` |
| 应用配置缺失/非法 | `INVALID_APPLICATION_CONFIG` |

约束：

- 不把 `SAMLRequest`、`SAMLResponse`、`RelayState`、断言 XML、用户属性写入日志。
- 错误消息只使用归一化描述，例如 `Invalid SAML AuthnRequest`。
- 签名失败、用户不存在、应用停用等失败不生成部分 SAMLResponse。
- 测试中增加敏感数据扫描，确认日志和响应不包含完整协议材料。

## Risks / Trade-offs

- **entityID / ACS / Destination 必须逐字匹配** → 示例统一使用 `localhost` 与固定端口；文档明确不要混用 `127.0.0.1`、不同端口或末尾斜杠。失败时错误码归一化，不泄露具体配置。
- **OpenSAML 签名/规范化差异可能导致 SP 验签失败** → 用 OpenSAML 单元测试验证签名，再用 `login-boot-sample` 做真实 SP 验签；必要时对 Assertion 与 Response 的签名组合做联调。
- **密钥存在 SQLite 中** → 数据库文件已 gitignore；生产应替换为 keystore/HSM。删除 `saml_idp_signing_key` 行会触发重新生成，SP 必须重新拉取 metadata。
- **IdP 发起的未请求响应存在重放窗口** → Response 有效期默认 5 分钟；SP 侧应做一次性校验。文档明确这是 SP 责任，identity-hub 不承诺跨 SP 的重放检测。
- **RelayState 可能被 SP 用于重定向** → identity-hub 只做 80 字节长度限制和原样回传；是否允许目标地址由 SP 校验。后续可增加应用级 `allowedRelayStatePrefixes`。
- **只支持 Redirect AuthnRequest** → 少数只支持 POST AuthnRequest 的 SP 无法接入；这是本版本的明确取舍。后续支持 POST 时需要同时处理宿主 CSRF 豁免与跨站 Cookie。
- **不支持签名 AuthnRequest** → 对要求 SP 签名的 IdP 场景不兼容；请求会被明确拒绝，不会静默忽略。后续可增加 SP 证书配置与 Redirect 签名验签。
- **metadata 的 entityID 随 base URL 变化** → 生产必须使用稳定域名；更换域名后需要 SP 重新拉取 metadata。
- **示例 SP 使用 Spring Security** → 仅作为验证端，不进入 identity-hub 依赖；identity-hub 的新插件只依赖 OpenSAML。
- **新增种子会改变 `ApplicationSeedTest` 的数量断言** → 同步更新测试，并验证 data.sql 可重复执行。

## Migration Plan

1. 新增 `application-plugin-saml` 模块并加入根 `pom.xml`、`sso-server` 依赖。
2. 插件启动时自建 `saml_idp_signing_key`，不影响现有表。
3. 在 `db/data.sql` 增加独立 seed key 的 SAML 应用实例；已有数据库下次启动自动补种。
4. 更新 `login-boot-sample` 的 `application.yml`，增加 `identity-hub-saml` registration；先启动 identity-hub，再启动示例。
5. 运行单元测试、`sso-server` 集成测试和真实 SP 联调。
6. 回滚：移除 `sso-server` 对插件的依赖与模块；`saml_idp_signing_key` 表和种子行保留不会影响其他插件。示例配置可回退为原 `demo-saml`。

## Open Questions

无。后续独立变更再讨论 HTTP-POST AuthnRequest、签名 AuthnRequest、SLO 与应用门户。
