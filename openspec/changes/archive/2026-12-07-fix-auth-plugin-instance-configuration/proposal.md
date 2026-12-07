# Proposal

## Why

认证源实例管理能力上线后，宿主只允许通过插件声明的 `schema.json` 创建认证源和修改插件私有配置。当前只有 OIDC 与密码插件提供了 schema，SAML 与邮箱验证码插件没有，导致这两个插件在管理端显示“配置描述不可用”，创建请求被 `SCHEMA_UNAVAILABLE` 拒绝，已有实例也无法在管理端查看或修改协议配置。

同时，管理表单把未显式设置的布尔字段强制提交为 `false`，并缺少清除可选密钥的入口。这会让邮件插件的 STARTTLS 默认值失效，也会让已配置的 SMTP 密码无法通过管理端清除。

本次修复要让 SAML、OIDC、邮箱验证码、密码四个插件都符合新的实例管理逻辑，并保留一个可直接对接本地 `kw-idp-simple`（`http://localhost:9010`）的默认 SAML 认证源。

## What Changes

- 为 SAML 插件增加配置 schema：IdP EntityID、IdP SSO URL、SP EntityID、ACS URL、IdP 签名证书、NameID 格式与展示名属性。
- 为邮箱验证码插件增加配置 schema：SMTP 主机、端口、SSL/STARTTLS、账号密码、发件人、验证码长度/有效期/重发间隔/尝试次数/超时；`smtpPassword` 按密钥字段处理。
- 将邮箱验证码的 SMTP 配置与其他认证源一样写入 `email-code` 实例的 `auth_plugin_attributes` 种子；删除 `DataInitializer` 从 `data/email-code-config.json` 注入配置的逻辑、模板文件与 `.gitignore` 条目。
- 在 `data.sql` 增加默认 `saml` 认证源实例，使用 `kw-idp-simple` 当前 `identity-hub-sp` 应用的 EntityID、SSO URL、ACS URL 与签名证书，默认启用并排在邮件认证源之后。
- 在 `user-directory` 的演示种子中增加本地用户 `kewen`，邮箱为 `kewen@example.com`，用于邮箱验证码登录联调。
- 修正管理表单对布尔字段的提交语义：schema 未声明默认值且用户未操作时不提交该字段，避免覆盖插件默认值。
- 为可选密钥增加显式清除能力：用户可以选择清除已保存的可选密钥并提交 `null`；必填密钥仍不允许清除。
- 增加回归测试：四个内置插件的 schema 均可加载；管理端可创建/修改 SAML 与邮箱实例；SAML/邮箱密钥不回显；默认 SAML 种子可直接出现在公开认证源列表。
- 更新 README、SAML 本地联调文档和邮箱验证码配置说明，改为优先通过管理端配置，并记录 `kw-idp-simple` 证书轮换后的更新方式。
- **BREAKING**：不提供旧数据兼容迁移。已有开发库如果已经写入 `auth-instances-v1` 种子标记，需要删除本地 SQLite 数据库后重启，才能获得新的默认 SAML 实例。

OIDC 与密码插件没有发现被实例管理直接打断的行为缺陷，本次只补回归验证，不改变其协议逻辑。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `authentication-source-management`: 增加管理表单布尔默认值保留、可选密钥清除与内置插件 schema 完整性要求。
- `saml-authentication-plugin`: 增加 SAML 插件配置 schema 与默认 `kw-idp-simple` 实例可直接使用的行为要求。
- `email-code-authentication-plugin`: 增加邮箱验证码插件配置 schema 与管理端 SMTP 配置能力要求。

## Impact

- `authentication-plugin-saml`：新增 `META-INF/authentication-plugin/system_plugin_saml/schema.json`；插件协议实现不变。
- `authentication-plugin-email-code`：新增 `META-INF/authentication-plugin/system_plugin_email_code/schema.json`；插件协议实现不变。
- `sso-server`：`db/data.sql` 增加默认 SAML 实例与 `email-code` 的 SMTP 配置；删除 `DataInitializer` 的邮箱 JSON 文件注入逻辑与相关配置属性；管理端 schema 目录、创建/更新与种子回归测试调整。
- `user-directory`：演示种子增加 `kewen` 用户，邮箱 `kewen@example.com`，密码 `kewen123`。
- `frontend/admin`：`AuthenticationSourceForm.vue` 与 `DynamicField.vue` 调整布尔字段与可选密钥交互，重新构建 `static/frontend/admin` 产物。
- 数据库：不改表结构；增加 SAML 种子和 `email-code` 实例 SMTP 配置。SMTP 授权码为用户确认的临时联调密钥，已按要求写入种子，测试完成后由用户轮换。
- `kw-idp-simple`：不需要改代码；当前库里已有 `identity-hub-sp` SAML 应用（id=6）及签名证书。若 IdP 证书轮换，需要重新同步 `data.sql` 中的默认证书或通过管理端更新实例。
- 文档：`README.md`、`docs/SAML本地联调.md`、邮箱验证码配置说明更新为管理端优先流程。
