# SAML 应用插件（identity-hub 作为 IdP）

本文说明 `application-plugin-saml` 如何把 identity-hub 作为 SAML 2.0 IdP 接入标准 SP。插件只使用 OpenSAML，不依赖 Spring Security；示例 SP `login-boot-sample` 仍使用其自带的 Spring Security SAML 实现，只通过配置接入。

## 端点

| 用途 | 方法 | 路径 |
| --- | --- | --- |
| IdP metadata | GET | `/application/saml/metadata` |
| SP 发起 / IdP 发起入口 | GET | `/application/saml/authorize` |
| ACS 回调（由 SP 提供，不在 identity-hub） | POST | 应用配置的 `acsUrl` |

`/saml/metadata` 也提供同一份 metadata，便于兼容常见 IdP 路径；文档中的 entityID 始终使用 `/application/saml/metadata`。

## IdP metadata

`GET /application/saml/metadata` 返回：

- `entityID = {baseUrl}/application/saml/metadata`
- 一个 `IDPSSODescriptor`
- `WantAuthnRequestsSigned="false"`
- 签名证书（只含公钥证书）
- 四种 `NameIDFormat`：`unspecified`、`emailAddress`、`persistent`、`transient`
- 一个 HTTP-Redirect 的 `SingleSignOnService`，指向 `{baseUrl}/application/saml/authorize`
- 不发布 `SingleLogoutService`

`baseUrl` 从当前请求派生。生产环境必须使用稳定的外部域名；更换域名或端口后，SP 需要重新拉取 metadata。

## 应用配置

SAML 应用实例的 `application_plugin_instance_key` 就是 SP entityID。`application_plugin_attributes` 支持：

| 字段 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `acsUrl` | url | 是 | — | SP 的 ACS，必须与 AuthnRequest 中的值精确一致 |
| `nameIdFormat` | select | 是 | `unspecified` | SP 未请求格式时使用的默认格式 |
| `nameIdAttribute` | select | 是 | `username` | 仅 `unspecified` 格式使用：`employeeNo`、`username`、`email`、`displayName` |
| `signResponse` | boolean | 否 | `false` | 开启后除 Assertion 外同时签名 Response |
| `audience` | text | 否 | 应用 key | AudienceRestriction 覆盖值 |

示例：

```json
{
  "acsUrl": "http://localhost:8080/login/saml2/sso/identity-hub-saml",
  "nameIdFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
  "nameIdAttribute": "username"
}
```

### NameID 语义

| 格式 | 值 |
| --- | --- |
| `unspecified` | 按 `nameIdAttribute` 取 employeeNo / username / email / displayName |
| `emailAddress` | 用户邮箱；邮箱为空时拒绝签发 |
| `persistent` | 用户工号，同一用户跨登录稳定 |
| `transient` | 每次登录随机 UUID，不可关联 |

SP 在 `NameIDPolicy.Format` 中指定格式时优先使用该格式；格式不受支持时拒绝请求。

断言还包含标准 OID 属性：`uid`、`displayName`、`mail`、`telephoneNumber`，空值不输出。

## SP 发起流程

1. SP 通过 HTTP-Redirect 把 `SAMLRequest` 与可选 `RelayState` 发到
   `GET /application/saml/authorize`。
2. 插件解压并解析 AuthnRequest，校验版本、ID、IssueInstant（5 分钟窗口）、Destination、Issuer、ACS、ProtocolBinding、ForceAuthn、IsPassive、NameIDPolicy 与 RelayState 长度。
3. 宿主创建登录态；已有 identity-hub 会话时直接完成登录。
4. 登录完成后插件构造并签名 SAMLResponse，以 POST 表单回送 `acsUrl`，并原样带回 `RelayState`。

本版本只支持 HTTP-Redirect 的 AuthnRequest，且不接受签名 AuthnRequest；携带 `Signature`/`SigAlg` 的请求会被拒绝。

## IdP 发起流程

```text
GET /application/saml/authorize?sp=<SP entityID>&RelayState=<optional>
```

插件按 `sp` 找到已启用应用，使用其 `acsUrl` 作为回跳目标。登录完成后生成不含 `InResponseTo` 的未请求 SAMLResponse。没有 `SAMLRequest` 也没有 `sp` 时拒绝请求。

## Response 字段与签名

- `Issuer`：`{baseUrl}/application/saml/metadata`
- `Destination`：应用配置的 `acsUrl`
- `InResponseTo`：SP 发起时为 AuthnRequest ID；IdP 发起时省略
- `Audience`：`audience` 配置值，缺省为应用实例 key
- `Conditions.NotBefore`：当前时间减 60 秒
- `Conditions.NotOnOrAfter`：当前时间加 300 秒
- `SubjectConfirmationData.Recipient`：ACS
- `AuthnContextClassRef`：`urn:oasis:names:tc:SAML:2.0:ac:classes:unspecified`

默认签名 Assertion；`signResponse=true` 时同时对 Response 签名。签名算法为 RSA-SHA256，规范化算法为 Exclusive C14N。`KeyInfo` 只包含证书。

## 签名密钥与轮换

插件首次启动生成 RSA 2048 密钥与自签证书，通过宿主状态存储写入中央 `plugin_state` 表：`plugin_id='saml'`、`state_scope='global'`、`state_key='saml-idp-signing'`。后续启动复用同一密钥，metadata 与断言签名使用同一证书。插件不直接访问数据库。

轮换步骤：

1. 停止 identity-hub。
2. 删除 `plugin_state` 中的签名密钥行：

   ```sql
   DELETE FROM plugin_state
   WHERE plugin_id = 'saml'
     AND state_scope = 'global'
     AND state_key = 'saml-idp-signing';
   ```

3. 启动 identity-hub，确认 metadata 中的证书已变化。
4. 让 SP 重新拉取 metadata 并重启 SP。

生产环境建议把签名密钥放入受控 keystore/HSM；当前 `plugin_state` 持久化方案用于本地与演示环境。

## 本地联调脚本

先启动 identity-hub（9001）和 `login-boot-sample`（8080），再执行：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/saml-application-live-e2e.ps1
```

脚本会自动完成：

1. 从示例 SP 的 `/saml2/authenticate/identity-hub-saml` 发起 SP 流程；
2. 在 identity-hub 用 `admin/admin123` 完成密码登录；
3. 把返回的 `SAMLResponse` POST 到示例 SP 的 ACS，并断言 `/api/me = admin`；
4. 用 identity-hub 已有会话访问 IdP 发起入口，再把未请求响应 POST 到示例 ACS；
5. 再次断言 `/api/me = admin`。

## 限制

- 不支持 HTTP-POST 绑定的 AuthnRequest。
- 不支持签名 AuthnRequest 验签。
- 不支持 Single Logout、断言加密、Artifact/SOAP 绑定。
- 不提供应用门户；IdP 发起使用直接 URL。
- 示例 SP 的接入方式见 `login-boot-sample` 的 README。
