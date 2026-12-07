# Design

## Context

见 `proposal.md - Why`。当前系统已有 OIDC 跳转型插件、通用 GET/POST 回调入口、两阶段轨迹校验、插件私有状态事务对齐和基于 NameID 的本地账号映射契约。SAML 插件应复用这些接缝，而不是在宿主增加协议分支。

约束：

- 插件模块只能依赖 `authentication-plugin-core`、OpenSAML、通用 Spring/Jackson 库，不能依赖主模块类型。
- 插件私有表在 `initialize(PluginBootstrap)` 中用宿主 `DataSource` 创建，不能改主模块 `schema.sql`。
- 认证轨迹的核验与回填由宿主独占，插件不得读写 `auth_trace`。
- 本地联调 IdP 为 kw-idp-simple，端口 `9010`，其 SAML SSO 支持 HTTP-Redirect 发起、HTTP-POST 回传签名 Assertion。
- 配置来源已确认按方案 A：全部 SAML 私有配置放在实例的 `auth_plugin_attributes`，使用显式 `idpCertificate`。

## Goals / Non-Goals

**Goals:**

- 新增 `authentication-plugin-saml` 模块，仅增加依赖即可被宿主发现并出现在认证源列表。
- 完成 SP 发起的 SAML 2.0 登录：AuthnRequest、IdP 跳转、SAMLResponse 回调、签名与协议校验、NameID 本地映射、trace 回填。
- 用 kw-idp-simple 真实签名断言完成端到端验证，并保留可重复执行的联调脚本。
- 不修改登录状态机、会话建立、结果获取接口和主模块源码。

**Non-Goals:**

- 不实现 IdP-Initiated（Unsolicited）SAML 登录。
- 不实现 SAML Single Logout、AttributeQuery、Artifact binding。
- 不对 AuthnRequest 做 XML 签名；kw-idp-simple 不校验请求签名。
- 不引入 SAML Metadata 自动拉取与缓存；IdP 证书在实例配置中显式维护。
- 不新增认证源管理页面。
- 不把 SAML 断言中的其它属性同步到本地用户资料，只读取展示名属性。

## Decisions

### D1: 独立模块与依赖

新增 Maven 模块 `authentication-plugin-saml`，父工程指向 `identity-hub`，在父 `pom.xml` 增加模块和 `opensaml.version=5.2.3`。模块依赖：

- `authentication-plugin-core`
- `opensaml-saml-api`、`opensaml-saml-impl`
- `bcprov-jdk18on`（OpenSAML EC 曲线注册的运行时依赖）
- `spring-boot-autoconfigure`、`spring-jdbc`、`spring-web`
- `tools.jackson.core:jackson-databind`
- 测试：`spring-boot-starter-test`、`sqlite-jdbc`

Shibboleth 仓库只在 SAML 模块 POM 声明，避免扩大其它模块的依赖解析面。插件通过 `@AutoConfiguration` 注册 `SamlPlugin`，并在 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 中声明。

**备选方案**：把 SAML 实现直接放进 `sso-server`。该方案会破坏“新增认证方式只加依赖”的既有边界，不采用。

### D2: 配置结构

`SamlPluginConfig.fromJson(instanceView.getAttributes())` 解析以下字段：

```json
{
  "idpEntityId": "idp-demo3",
  "idpSsoUrl": "http://localhost:9010/saml/sso",
  "spEntityId": "identity-hub-sp",
  "acsUrl": "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
  "idpCertificate": "MIIC...",
  "nameIdFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
  "displayNameAttribute": "displayName"
}
```

- 必填：`idpEntityId`、`idpSsoUrl`、`spEntityId`、`acsUrl`、`idpCertificate`。
- 可选：`nameIdFormat` 默认 `urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified`；`displayNameAttribute` 默认 `displayName`。
- `idpCertificate` 同时接受原始 Base64 与 PEM 文本，解析为 `X509Certificate` 后构造验签凭证。
- `user_field_mapping`、`enabled`、`display_order`、`security_level` 不进入插件视图，继续由宿主解释。
- 配置非法统一抛 `AuthenticationPluginException(INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, "INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG")`，不泄露字段值。

**备选方案**：用 `idpMetadataUrl` 自动发现。该方案需要额外的网络调用、缓存、元数据信任与轮换处理；本次联调不需要，不采用。

### D3: AuthnRequest 使用 HTTP-Redirect binding

`SamlPlugin.buildAuthUrl`：

1. 解析实例配置。
2. 生成 `traceId` 关联的协议上下文：随机 `RelayState`、随机 AuthnRequest ID、有效期。
3. 保存上下文到 `saml_auth_context`。
4. 用 OpenSAML Builder 构造 AuthnRequest：
   - `ID` = 上下文中的请求 ID；
   - `IssueInstant` = 当前时间；
   - `Destination` = `idpSsoUrl`；
   - `Issuer` = `spEntityId`；
   - `AssertionConsumerServiceURL` = `acsUrl`；
   - `ProtocolBinding` = HTTP-POST；
   - `NameIDPolicy` = 配置的 `nameIdFormat`，`AllowCreate=true`。
5. Marshall 为 XML，Deflate + Base64 编码为 `SAMLRequest`。
6. 返回 `idpSsoUrl?SAMLRequest=...&RelayState=...`。

`SAMLRequest` 与 `RelayState` 使用 form/query 编码（`URLEncoder`），确保 Base64 中的 `+` 编码为 `%2B`，避免 IdP 的 `@RequestParam` 把 `+` 解析成空格。

`buildAuthUrl` 保持返回 `String`，不修改 SPI。AuthnRequest 不签名。

**备选方案**：HTTP-POST 发送 AuthnRequest。该方案需要返回 auto-submit 表单或泛化 `buildAuthUrl` 返回类型，超出本次范围，不采用。

### D4: 私有上下文表与事务

插件在 `initialize()` 中创建：

```sql
CREATE TABLE IF NOT EXISTS saml_auth_context (
  trace_id TEXT PRIMARY KEY,
  state TEXT NOT NULL UNIQUE,
  request_id TEXT NOT NULL UNIQUE,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_saml_auth_context_expires_at
  ON saml_auth_context(expires_at);
```

- `state` 即 RelayState，用于两阶段回调定位。
- `request_id` 用于校验 Response / Assertion 的 `InResponseTo`。
- `resolveTraceId` 只按 `state` 查询未过期上下文，返回 `trace_id`；不删除、不标记。
- `evaluateCallback` 在全部协议校验通过后执行 `DELETE ... WHERE state=? AND expires_at>?`；删除条数为 1 才继续返回成功。
- 所有 JDBC 操作通过宿主 `DataSource` 的 `JdbcClient`，与宿主 `AuthenticationCompletionService` 的 `@Transactional` 共享连接，宿主回填失败时删除回滚。

### D5: 两阶段回调与浏览器绑定

- 插件 `authenticationPluginId()` 返回 `system_plugin_saml`，`callbackCookieName()` 返回 `saml_relay_state`。
- `resolveTraceId`：
  1. 读取 `RelayState`；
  2. 校验它与 `saml_relay_state` Cookie 一致；
  3. 按 `state` 查询上下文，返回 `trace_id`。
- 宿主 `AuthenticationCompletionService.completeRedirect` 校验轨迹后调用 `evaluateCallback`。
- `evaluateCallback` 再次校验 RelayState、Cookie、上下文 traceId 与宿主 traceId 一致，防止两阶段之间切换上下文。

前端 `LoginPage.vue` 在跳转 REDIRECT 认证源时，如果 `locationURL` 带 `RelayState`，写入：

```js
const sameSite = location.protocol === 'https:' ? '; SameSite=None; Secure' : '; SameSite=Lax'
document.cookie = `saml_relay_state=${encodeURIComponent(relayState)}; Path=/${sameSite}`
```

本地 `localhost:9001` 与 `localhost:9010` 属于 same-site，`Lax` 可随跨端口 POST 发送；生产跨站 HTTPS 使用 `None; Secure`。

**备选方案**：不校验浏览器 Cookie，只依赖 trace 与 loginState 绑定。该方案允许其它浏览器触发回调并消耗轨迹，造成拒绝服务，不采用。

### D6: SAMLResponse 校验

解析与验签顺序：

1. 校验 `SAMLResponse` 非空，Base64 解码。
2. 使用禁用 DOCTYPE、外部实体和外部 DTD 的 `DocumentBuilderFactory` 解析 XML。
3. 用 OpenSAML Unmarshaller 解析为 `Response`。
4. 校验 `Status` 为 Success。
5. 定位 Assertion；要求恰好一个断言（本次 IdP 行为）。
6. 验签：
   - 若 Response 带签名，使用配置证书校验 Response 签名；
   - 若 Assertion 带签名，使用配置证书校验 Assertion 签名；
   - 至少一个签名有效，且被读取身份的 Assertion 必须位于已验证的 Response 内，或自身签名已验证；
   - 使用 `SAMLSignatureProfileValidator` 校验签名结构，使用 `SignatureValidator` 校验密码学签名；
   - 不信任断言内 `KeyInfo` 提供的证书。
7. 校验 `Issuer`（Response 与 Assertion）等于 `idpEntityId`。
8. 校验 `InResponseTo` 等于上下文 `request_id`。
9. 校验 `Destination` 与 `SubjectConfirmationData@Recipient` 等于 `acsUrl`。
10. 校验 `Conditions@NotBefore`、`Conditions@NotOnOrAfter`、`SubjectConfirmationData@NotOnOrAfter`，允许 60 秒时钟偏差。
11. 校验 `AudienceRestriction` 包含 `spEntityId`。
12. 读取 NameID；为空则拒绝。
13. 读取 `displayNameAttribute` 对应的 Attribute 值（取第一个非空值）；没有则使用本地账号展示名。
14. 调用 `ExternalIdentityResolver.resolve(instanceView, nameId)`；未命中则失败。
15. 消费上下文，返回 `AuthResult.success(...)` 并设置 `externalSubject=nameId`。

**备选方案**：用 JAXB 或字符串解析断言。该方案容易引入 XML 签名包装与命名空间问题，不采用。

### D7: 本地账号映射与展示名

- 本地账号定位只使用 NameID，符合 `local-user-field-mapping` 现有规范。
- 插件不读取 `user_field_mapping`，由宿主 `LocalUserResolver` 按实例配置解析。
- 展示名只作为 `AuthResult.displayName` 的增强，不参与账号定位；属性缺失时回退到 `AuthenticatedPrincipal.getDisplayName()`。
- 未命中本地账号时不自动建号，返回 `AUTHENTICATION_FAILED`。

### D8: 错误语义

- 协议状态问题（RelayState 缺失/不匹配、Cookie 不匹配、上下文过期/已消费、InResponseTo 不匹配）使用 `INVALID_PROTOCOL_STATE`。
- 配置问题使用 `INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG`。
- 签名失败、状态失败、断言字段不匹配、NameID 缺失、本地账号未命中、IdP 返回失败使用 `AUTHENTICATION_FAILED`。
- 宿主新增通用错误码 `INVALID_PROTOCOL_STATE`，用于把 RelayState/Cookie/上下文失效映射为可理解的认证失败；其它 SAML 细粒度 wire code 未匹配时仍归一为 `AUTHENTICATION_FAILED`。前端补一条 `INVALID_PROTOCOL_STATE` 的通用提示。
- 异常消息不包含 SAMLResponse、RelayState、NameID、证书或 XML 片段。

### D9: 测试策略

1. **插件单测**（`authentication-plugin-saml`）
   - 配置解析与默认值。
   - AuthnRequest URL 构造、Deflate 解码后的字段校验。
   - 上下文仓储保存、过期、一次性消费。
   - 回调：有效签名、签名篡改、Issuer/Audience/Recipient/InResponseTo 不匹配、过期、状态失败、缺少 NameID、Cookie 不匹配、重放。
   - 敏感数据不进入异常消息。
2. **sso-server 集成测试**
   - 测试内生成 RSA 密钥与自签证书，用 OpenSAML 构造并签名 SAMLResponse。
   - 插入 `system_plugin_saml` 实例，走 `init → list → begin → completeRedirect → finish → fetch`。
   - 断言 trace 成功、本地用户正确、阶段进入 `LOGIN_COMPLETE`。
3. **kw-idp-simple 真实联调**
   - 在 IdP 创建 `identity-hub-sp` SAML 应用，`sub=username`，ACS 指向 identity-hub。
   - 从 `/saml/metadata?id=<id>` 提取证书，写入 identity-hub 实例配置。
   - 使用 `admin/admin123` 登录 IdP，解析 auto-post HTML，POST SAMLResponse 到 identity-hub，完成 finish/fetch。
   - 以脚本或显式 profile 提供，不纳入默认 `mvn test`。

### D10: 本地数据准备

kw-idp-simple 侧应用：

- `sso_type=saml`
- `client_id=identity-hub-sp`（SP EntityID）
- `client_name=Identity Hub`
- `sub=username`（NameID=admin）
- `protocol_config`：
  ```json
  {
    "acsUrl": "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
    "nameidFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
    "attributeMappings": [
      {"samlAttr": "displayName", "userAttr": "displayName"}
    ]
  }
  ```

identity-hub 侧实例：

- `authentication_plugin_instance_id=saml`
- `authentication_plugin_id=system_plugin_saml`
- `name=SAML Login`
- `security_level=5`、`enabled=1`、`display_order=3`
- `user_field_mapping=username`
- `auth_plugin_attributes` 使用 D2 的 JSON，证书来自 IdP 元数据。

准备方式：优先通过 kw-idp-simple 的登录接口 + `/clients` API 创建应用并校验配置；如果直接写 SQLite，先停止 IdP 或使用其 WAL/忙等待配置，避免与运行中的应用争用写锁。

## Risks / Trade-offs

- [显式证书轮换] 证书更新后必须同步 identity-hub 实例配置 → 提供联调脚本从 metadata 重新提取证书；在 README 说明轮换步骤。
- [跨站 POST 的 SameSite] 生产 SP 与 IdP 不同站时 `Lax` Cookie 不会发送 → 前端按 HTTPS 使用 `None; Secure`；文档说明跨站部署要求。
- [XML 签名包装] 只校验存在签名不足以证明被读取的断言受保护 → 使用 `SAMLSignatureProfileValidator`，并要求被读取的 Assertion 位于已验证 Response 内或自身签名有效；不信任 KeyInfo 证书。
- [XXE 与实体扩展] 默认 XML 解析器可能解析外部实体 → 显式禁用 DOCTYPE、外部实体和外部 DTD。
- [OpenSAML 全局初始化] 未初始化时 Builder/Unmarshaller 不可用 → 在插件 `initialize()` 中调用 `InitializationService.initialize()`，测试在 `@BeforeAll` 中初始化。
- [AuthnRequest URL 过长] 实体标识或证书过长可能超过 URL 限制 → 当前 IdP 配置规模远低于常见 8KB 限制；文档提示保持 EntityID 简短。
- [真实联调依赖外部服务] 默认 `mvn test` 不应要求 9010 运行 → 单测与集成测试使用本地签名断言；真实联调脚本显式执行。
- [前端构建产物] 修改 `LoginPage.vue` 后必须重新构建静态资源，否则浏览器不写 `saml_relay_state` → 任务中固定执行 `npm run build`；后端测试可手动构造 Cookie。
- [IdP 元数据 HTTP] 本地通过 HTTP 获取证书，生产存在中间人风险 → 本次仅用于 localhost 联调；生产使用 HTTPS 或显式证书配置。

## Migration Plan

1. 新增模块并加入父工程与 `sso-server` 依赖；启动时插件自动创建 `saml_auth_context`。
2. 在 kw-idp-simple 创建 SAML 应用，并确认 `/saml/metadata?id=<id>` 可返回证书。
3. 在 identity-hub 插入 `system_plugin_saml` 实例，写入 D2 配置。
4. 重新构建前端静态资源。
5. 重启 identity-hub，确认认证源列表出现 SAML。
6. 执行真实联调，验证发起、回调、finish、fetch。
7. 回滚：移除 `sso-server` 的 SAML 依赖并重建；`saml_auth_context` 表可保留，不影响其它插件。认证源实例可停用或删除。
