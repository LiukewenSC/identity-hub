# Tasks

## 1. SAML schema 与默认实例

- [x] 1.1 新增 `authentication-plugin-saml/src/main/resources/META-INF/authentication-plugin/system_plugin_saml/schema.json`，声明 `idpEntityId`、`idpSsoUrl`、`spEntityId`、`acsUrl`、`idpCertificate`、`nameIdFormat`、`displayNameAttribute`；验证方式：在 `sso-server` 的 schema parser 测试中解析该资源，断言字段数量、必填项、类型与 `pluginId` 均正确。
- [x] 1.2 确认 `C:\Users\kewen\Projects\kw-idp-simple` 中 `identity-hub-sp` 应用（当前 id=6）的 ACS、EntityID、NameID 配置；从 `cert_key_pair.certificate` 读取当前签名证书，验证方式：与 `http://localhost:9010/saml/metadata?id=6` 返回的证书一致。
- [x] 1.3 在 `sso-server/src/main/resources/db/data.sql` 的 `auth-instances-v1` 种子中增加 `saml` 实例，使用 1.2 的配置与证书、`display_order=4`、`user_field_mapping=username`；验证方式：`AuthenticationPluginInstanceSeedTest` 断言新库包含 `saml`，并用 `SamlPluginConfig.fromJson` 解析其 attributes 成功。
- [x] 1.4 更新依赖种子数量的仓储与种子测试（当前期望 password/oidc/email-code），验证方式：`JdbcAuthenticationPluginInstanceRepositoryTest` 与 `AuthenticationPluginInstanceSeedTest` 通过，且删除 password 后重跑种子不会复活 password、SAML 仍只播一次。
- [x] 1.5 增加公开认证源列表回归：新库 `listFirstAuthns` 包含默认 `saml` 实例且不返回 `auth_plugin_attributes`；验证方式：新增或扩展 `@SpringBootTest` 断言 SAML 项存在、`authType=REDIRECT` 且响应无配置值。
- [x] 1.6 更新 `README.md` 与 `docs/SAML本地联调.md`：默认 SAML 实例说明、管理端配置优先、kw-idp-simple 证书轮换后通过管理端或 `scripts/saml-live-e2e.ps1` 更新；验证方式：按文档步骤能从零确认默认实例配置。

## 2. 邮箱验证码 schema 与管理端配置

- [x] 2.1 新增 `authentication-plugin-email-code/src/main/resources/META-INF/authentication-plugin/system_plugin_email_code/schema.json`，覆盖 SMTP、发件人、验证码参数共 14 个字段，`smtpPassword` 标记 `secret`；验证方式：schema parser 测试断言字段数量、`smtpPassword.secret=true`、必填项与数值范围正确。
- [x] 2.2 扩展管理端测试夹具的插件目录，加入 `system_plugin_email_code`；验证方式：`AuthenticationSourceAdminControllerTest` 断言插件目录返回邮箱 schema 字段，且状态为 OK。
- [x] 2.3 增加邮箱实例创建/更新测试：创建时 `smtpPassword` 只返回已配置状态，更新时不传密码保留原值，显式 `null` 清除可选密码；验证方式：`AuthenticationSourceAdminControllerTest` 覆盖三种密钥语义并通过。
- [x] 2.4 更新邮箱验证码文档与 `README.md`：说明 SMTP 配置统一存放在实例 `auth_plugin_attributes`，删除 `data/email-code-config.json` 兜底描述；验证方式：文档中的管理端字段与 schema 一致。

## 3. 管理表单布尔与可选密钥语义

- [x] 3.1 修改 `frontend/admin/src/components/AuthenticationSourceForm.vue`：没有 schema 默认值的 boolean 初始化为未设置，`submit()` 跳过未设置字段；验证方式：`npm run build:admin` 成功，并在浏览器创建邮箱实例时不操作 `smtpStarttls`，确认请求体不含该字段。
- [x] 3.2 修改 `frontend/admin/src/components/DynamicField.vue` 与 `AuthenticationSourceForm.vue`：对已配置、可选且非必填的 secret 字段提供“清除已保存值”控件，勾选后提交 `null` 并禁用输入；验证方式：浏览器中清除邮箱 `smtpPassword` 后，详情 `secretStates.smtpPassword=false`。
- [x] 3.3 重新构建管理前端产物到 `sso-server/src/main/resources/static/frontend/admin`，验证方式：`npm run build:admin` 成功、产物 hash 更新、访问 `/frontend/admin/` 能正常加载并完成一次邮箱实例编辑。

## 4. 集成回归

- [x] 4.1 更新 `AdminTestFixture` 与 `AuthenticationSourceAdminControllerTest`：四个插件目录均 OK；分别创建 SAML 与邮箱实例，断言 SAML 证书可见、邮箱密码不可见；验证方式：`mvn -q -pl sso-server -am test -Dtest=AuthenticationSourceAdminControllerTest,PluginConfigSchemaCatalogTest` 通过。
- [x] 4.2 增加内置 schema 全量测试：OIDC、密码、SAML、邮箱四个资源均能被 `PluginConfigSchemaParser` 解析，验证方式：新增 bundled schema 测试并在 `mvn test` 中通过。
- [x] 4.3 回归 OIDC 与密码：现有创建、密钥保留/替换/清除、公开登录测试不修改协议逻辑并全部通过；验证方式：`mvn test` 全绿。
- [x] 4.4 全新数据库启动验证：删除本地 `data/login-demo.db` 后启动 9001，公开列表包含 password、oidc、email-code、saml 四项，SAML 配置不泄露；验证方式：调用 `init_login_state` + `list_first_authns` 检查返回项。
- [x] 4.5 使用 `kw-idp-simple` 完成 SAML 端到端：启动 9010 与 9001，选择 SAML Login，用 `admin/admin123` 登录 IdP，确认回调、`finish_first_auth`、`fetch_result` 与本地用户 `admin`；验证方式：浏览器手工流程或 `scripts/saml-live-e2e.ps1` 输出 `auth_success=true`、`username=admin`、最终阶段 `FINISHED`。
- [x] 4.6 运行完整构建 `mvn test` 与 `npm run build`，验证方式：两条命令均成功，管理页与登录页产物均已更新。

## 5. 邮件 SMTP 配置与 kewen 用户

- [x] 5.1 将 QQ SMTP 配置写入 `data.sql` 的 `email-code` 实例 `auth_plugin_attributes`，验证方式：`AuthenticationPluginInstanceSeedTest` 用 `EmailCodePluginConfig.fromJson` 解析种子并通过。
- [x] 5.2 删除 `DataInitializer` 的邮箱 JSON 注入逻辑、`AppProperties.emailCodeConfigFile`、`data/email-code-config.example.json` 与 `.gitignore` 条目，验证方式：全仓不再引用 `email-code-config`，`DataInitializerTest` 通过。
- [x] 5.3 在 `UserDirectorySeeder` 增加 `kewen` 用户（邮箱 `kewen@example.com`，演示密码 `kewen123`），验证方式：`UserDirectorySeederTest` 断言三条账号、邮箱匹配且密码哈希可用。
- [x] 5.4 更新当前本地数据库的 `email-code` attributes 与 `kewen` 账号，调用 `send_verification_code` 验证 QQ SMTP 返回 `resendAfterSeconds` 且无 `EMAIL_SEND_FAILED`。

## Workflow follow-up

- 归档前确认 `kw-idp-simple` 的 `identity-hub-sp` 证书未被轮换；若已轮换，先更新默认种子或通过管理端同步。
- 归档该 change，并验证归档后的 `openspec/specs` 包含新增的 SAML/邮箱 schema 与默认实例要求。
