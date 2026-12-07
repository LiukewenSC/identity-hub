# Design

## Context

见 `proposal.md` 的 Why。当前实现的关键约束：

- `AuthenticationSourceAdminService.create()` 在创建任何实例前调用 `requireSchema(pluginId)`；schema 状态不是 `OK` 时直接返回 `SCHEMA_UNAVAILABLE`。
- `update()` 在 schema 不可用时只允许改宿主字段，任何 `configValues` 都会被拒绝。
- `PluginConfigSchemaCatalog` 按 `META-INF/authentication-plugin/{pluginId}/schema.json` 加载资源；OIDC 与密码已有资源，SAML 与邮箱验证码没有。
- SAML / 邮箱插件的认证逻辑已经按实例 `auth_plugin_attributes` 工作，缺的只是管理面描述。
- 本地 `kw-idp-simple` 已存在 `identity-hub-sp` SAML 应用（`application.id=6`），ACS 指向 `http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback`，NameID 为 `unspecified`，证书位于其 `cert_key_pair` 表。
- 当前本地 `data/login-demo.db` 没有 `auth-instances-v1` 标记；开发阶段允许重建数据库，不需要兼容迁移。

## Goals / Non-Goals

**Goals:**

- 四个内置插件在管理目录中都有可用 schema，SAML / 邮箱实例可以在管理端创建和修改。
- SAML 默认实例开箱即用，直接对接本地 `kw-idp-simple`。
- 管理表单不再覆盖插件未设置的布尔默认值，并支持清除可选密钥。
- OIDC / 密码只做回归验证，不改变协议行为。

**Non-Goals:**

- 不实现 IdP 证书自动发现、自动轮换或后台定时同步。
- 不实现 SMTP 连接测试、OIDC Discovery 测试连接。
- 不引入多租户、密钥加密或数据库迁移框架。
- 不修改 `kw-idp-simple` 的协议实现；当前 SAML 应用已满足 identity-hub 的配置需求。

## Decisions

### D1: SAML schema 使用 7 个通用字段

新增 `authentication-plugin-saml/src/main/resources/META-INF/authentication-plugin/system_plugin_saml/schema.json`：

| key | type | 必填 | 说明 |
|---|---|---|---|
| `idpEntityId` | text | 是 | IdP EntityID |
| `idpSsoUrl` | url | 是 | IdP SSO 端点 |
| `spEntityId` | text | 是 | SP EntityID，本默认实例为 `identity-hub-sp` |
| `acsUrl` | url | 是 | identity-hub SAML 回调地址 |
| `idpCertificate` | textarea | 是 | IdP 签名证书，支持 Base64 或 PEM |
| `nameIdFormat` | text | 否 | 默认 `urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified` |
| `displayNameAttribute` | text | 否 | 默认 `displayName` |

`idpCertificate` 不使用 `secret`：证书是公开材料，管理端需要展示和轮换它。字段类型均为现有 schema v1 已支持的 `text`/`url`/`textarea`，宿主 parser 和 admin 服务都不需要新增类型。

选择 text 而非 select 作为 `nameIdFormat`：不同 IdP 可能使用自定义 URI，select 会把配置锁死在内置选项。

### D2: 邮箱验证码 schema 覆盖现有插件配置

新增 `authentication-plugin-email-code/src/main/resources/META-INF/authentication-plugin/system_plugin_email_code/schema.json`，字段与 `EmailCodePluginConfig` 完全对齐：

| key | type | 必填 | 默认 |
|---|---|---|---|
| `smtpHost` | text | 是 | - |
| `smtpPort` | number (1-65535) | 是 | 587 |
| `smtpSsl` | boolean | 否 | false |
| `smtpStarttls` | boolean | 否 | **不声明默认值** |
| `smtpUsername` | text | 否 | - |
| `smtpPassword` | text, secret | 否 | - |
| `smtpTimeoutMillis` | number (1000-60000) | 否 | 5000 |
| `fromAddress` | text, email pattern | 是 | - |
| `fromName` | text | 否 | Identity Hub |
| `subject` | text | 否 | Identity Hub login code |
| `codeLength` | number (4-10) | 否 | 6 |
| `codeTtlSeconds` | number (30-3600) | 否 | 300 |
| `resendIntervalSeconds` | number (0-3600) | 否 | 60 |
| `maxAttempts` | number (1-10) | 否 | 5 |

`smtpStarttls` 故意不声明默认值，让插件保留 `!smtpSsl` 的条件默认规则；这要求 D3 的表单语义同步修复。`smtpPassword` 标记 `secret: true`，schema 不提供默认值。

跨字段约束（`smtpUsername` 与 `smtpPassword` 必须同时为空或同时非空）继续由插件在认证时校验，schema v1 不引入条件字段。

### D3: 布尔字段“未操作”不等于 false

当前 `AuthenticationSourceForm.defaultValueFor()` 对所有没有默认值的 boolean 返回 `false`，`submit()` 又会把 `false` 放进 `configValues`。修复为：

- `defaultValueFor(field)` 对 boolean 返回 `field.defaultValue`（可能为 `null`/`undefined`），不再强制 `false`。
- 表单内部以 `undefined` 表示“未操作”；`DynamicField` 的 checkbox 仍显示未选中。
- `submit()` 跳过值为 `undefined` 的字段；`false` 只有在用户显式切换（或 schema 声明 `default: false`）时才提交。
- 从已有实例回填时，存储中的 `false` 是显式值，继续提交。

这样创建邮箱实例时，若用户不触碰 `smtpStarttls`，请求中不出现该 key，插件按 `!smtpSsl` 决定 STARTTLS；用户显式勾选/取消时才写入显式布尔值。

替代方案是把 `smtpStarttls` 改成必填字段并强制用户选择；这会改变现有插件配置语义和默认行为，且不能修复其他未来插件的 boolean 默认值，故不采用。

### D4: 可选密钥通过显式 checkbox 清除

管理表单在编辑模式下，对 `secret=true` 且 `required=false` 且已配置的字段显示“清除已保存值”复选框。勾选后：

- 禁用对应密钥输入；
- 提交时写入 `configValues[field.key] = null`；
- 后端现有 `mergeAttributesForUpdate` 会把 null 解释为清除可选密钥；
- 详情刷新后 `secretStates[field.key]` 变为 `false`。

必填密钥不显示该控件；即使 API 直接提交 null，后端仍按现有规则拒绝并保留原值。

替代方案是空字符串即清除；这与当前“空字符串=保留”的密钥更新契约冲突，也会让未修改的密码框误清密钥，故不采用。

### D5: 默认 SAML 种子直接使用 kw-idp-simple 当前证书

在 `sso-server/src/main/resources/db/data.sql` 的 `auth-instances-v1` 种子中增加：

```text
authentication_plugin_instance_id = saml
authentication_plugin_id        = system_plugin_saml
name                            = SAML Login
display_order                   = 4
user_field_mapping              = username
```

`auth_plugin_attributes` 使用当前 `kw-idp-simple` 应用 `identity-hub-sp`（id=6）的配置与 `cert_key_pair.certificate`：

```json
{
  "idpEntityId": "idp-demo3",
  "idpSsoUrl": "http://localhost:9010/saml/sso",
  "spEntityId": "identity-hub-sp",
  "acsUrl": "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
  "idpCertificate": "<来自 kw-idp-simple 证书>",
  "nameIdFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
  "displayNameAttribute": "displayName"
}
```

证书是公钥材料，可以进入种子 SQL；私钥不会离开 `kw-idp-simple`。不采用启动时自动拉取 IdP 元数据，因为：

- 会引入宿主启动时对 `http://localhost:9010` 的网络依赖；
- `kw-idp-simple` 的 metadata 端点需要应用主键，identity-hub 不应硬编码 IdP 数据库主键；
- 当前开发环境证书已存在，直接种子更简单、可离线启动。

证书轮换时通过管理端更新 `saml` 实例，或运行现有 `scripts/saml-live-e2e.ps1` 重新同步；文档记录该流程。

### D6: 种子标记不做兼容迁移

新的 SAML 种子和 `email-code` SMTP 配置放在现有 `auth-instances-v1` 守卫内。全新数据库会得到 password、oidc、email-code、saml 四条种子。已有开发库如果已经写入 `auth-instances-v1`，不会自动更新 `email-code` 配置或补 SAML；按 proposal 的 BREAKING 说明删除本地 SQLite 后重启，或按联调步骤直接更新实例。

不新增 `auth-instances-v2`，避免为一次性开发数据引入第二套标记和“删除种子后复活”的例外。

### D7: 邮箱 SMTP 配置只走实例 attributes

`email-code` 实例的 SMTP 配置与其他认证源一致，直接存放在 `auth_plugin_attributes`。删除 `DataInitializer.initializeEmailCodeConfig()`、`AppProperties.emailCodeConfigFile`、`data/email-code-config.example.json` 和 `.gitignore` 中的对应条目。

这样启动期不再有“先读文件、再合并进实例”的第二套配置来源，管理端、种子数据和插件读取路径完全一致。代价是种子会包含实际的临时 SMTP 授权码；用户已确认这是本地联调密钥并会在测试后轮换。

### D8: 增加 kewen 邮箱联调账号

在 `UserDirectorySeeder` 中新增 `kewen` 用户，UUID `usr_kewen_001`、邮箱 `kewen@example.com`、演示密码 `kewen123`。邮箱验证码插件按邮箱定位本地账号，因此必须有该账号才能发送验证码；密码仅用于完整的本地演示。已有数据库通过 `INSERT OR IGNORE` 在下次启动时补插。

## Risks / Trade-offs

- [默认证书随 kw-idp-simple 重建或轮换而失效] → 文档提供管理端更新与 `scripts/saml-live-e2e.ps1` 同步方式；种子证书只服务本地开发。
- [种子 SQL 中的证书与环境绑定] → 接受；证书公开、仅开发默认值，真实部署应通过管理端配置 IdP。
- [布尔字段未操作时无法显式提交 false] → 需要用户先勾选再取消，或对已有实例回填的 false 直接提交；这是保留插件默认值的代价。
- [可选密钥清除依赖前端改动] → 后端 null 语义已存在；必须重新构建 `static/frontend/admin`，避免运行旧 bundle。
- [种子标记导致旧库不自动补 SAML 或更新邮件 SMTP] → proposal 已声明 BREAKING；开发阶段重建数据库，或直接更新当前实例。
- [SAML 默认实例启用后，若 kw-idp-simple 未启动，登录页仍显示 SAML 但点击失败] → 与 OIDC 默认实例一致；认证失败返回归一错误，不影响其他认证源。
- [SMTP 授权码进入种子 SQL] → 用户已确认这是临时本地联调密钥，测试完成后轮换；后续真实环境应改用管理端配置或外部密钥管理。
- [kewen 演示密码固定] → 仅用于本地联调，生产环境必须替换种子用户和密码。

## Migration Plan

1. 新增 SAML / 邮箱 schema 资源。
2. 修改管理表单并重新构建 admin 前端。
3. 从 `kw-idp-simple` 当前 `identity-hub-sp` 应用读取证书，写入 `data.sql` 的 SAML 种子；同时把 `email-code` SMTP 配置写入其 `auth_plugin_attributes` 种子。
4. 删除 `data/email-code-config.example.json`、`.gitignore` 条目和 `DataInitializer` 邮箱注入逻辑。
5. 在 `UserDirectorySeeder` 增加 `kewen` 用户并更新种子测试。
6. 删除本地 `data/login-demo.db`（若已存在 `auth-instances-v1`），或直接更新当前 `email-code` 实例并补插 `kewen` 用户。
7. 启动 identity-hub 与 kw-idp-simple，验证 SAML 完整登录和邮箱验证码发送。
8. 回滚：移除 SAML 种子与 schema 资源，恢复 admin 前端构建和邮箱文件注入逻辑；数据库可直接重建，无表结构变更。
