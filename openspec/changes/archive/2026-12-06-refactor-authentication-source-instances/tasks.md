# Tasks

## 1. 认证插件 SPI 与注册表

- [x] 1.1 将 `AuthenticationPlugin`、`PluginRegistry`、`DefaultPluginRegistry`、内置插件和测试插件的 `authId` 全量改为 `authenticationPluginId`，并删除插件 SPI 上的 `securityLevel()`；验证 `grep` 不再存在 `authId()`/`findByAuthId`，相关插件单元测试通过。
- [x] 1.2 将 `buildAuthUrl` 改为接收 `EnterpriseAuth`，并让 `AuthRequest`、`RedirectCallbackRequest` 携带实例、协议参数和 Cookie；为 `RedirectAuthenticationPlugin` 增加 `callbackCookieName()` 默认方法；验证项目编译和插件请求对象测试通过。
- [x] 1.3 更新 `docs/登录流程详解.md` 的认证插件 SPI 章节，说明 `authenticationPluginId`、实例上下文和插件能力来源；验证文档中不再描述 `authId()` 和插件级安全等级。

## 2. 认证源模型与持久化结构

- [x] 2.1 更新 `EnterpriseAuth`、`AuthTrace`、`AuthInfoDto`：插件字段改为 `authenticationPluginId`，实例新增 `authPluginAttributes` 与 `userFieldMapping`，移除实例 `authType`；验证模型编译和字段访问测试通过。
- [x] 2.2 重写 `schema.sql` 与 `data.sql`：`enterprise_auth` 使用新结构，`auth_trace` 使用 `authentication_plugin_id`，删除 `external_identity`，写入 Password/OIDC 实例种子；验证临时 SQLite 数据库可初始化且种子字段正确。
- [x] 2.3 更新 `JdbcEnterpriseAuthRepository` 与 `JdbcAuthTraceRepository` 的列映射和 SQL；验证仓储测试覆盖新字段读写、trace 保存与查询。
- [x] 2.4 从 `AppProperties` 和 `application.yml` 删除 `login-demo.oidc.*`，增加全局 `frontend-base-url`，并简化 `DataInitializer` 的认证源初始化职责；验证应用上下文可在临时数据库启动，`AppPropertiesTest` 通过。
- [x] 2.5 更新数据库结构文档，列出新 `enterprise_auth`/`auth_trace` 字段并删除 `external_identity` 说明；验证文档与 `schema.sql` 字段一致。

## 3. 登录服务与内联认证适配

- [x] 3.1 调整 `LoginServiceImpl.listFirstAuthns` 与 `beginFirstAuth`：按 `authenticationPluginId` 查找插件、从插件读取 `authType`、向 DTO 和 trace 写入新字段，并把实例传给 `buildAuthUrl`；验证列表与发起认证单元测试通过。
- [x] 3.2 调整 `AuthenticateController` 与 `PasswordPlugin`：按新插件标识查找插件、在 `AuthRequest` 中传递实例、按 `trace.authenticationPluginId` 校验归属；验证密码登录集成测试通过。
- [x] 3.3 更新 Open API/BFF 认证源列表文档，将 `authId` 改为 `authenticationPluginId`，确认路径、请求参数和其他响应字段不变；验证文档示例与接口测试一致。
- [x] 3.4 运行现有 `finishFirstAuth`、trace 消费、会话建立和 `fetchResult` 回归测试；验证 `LoginFlowEngine` 与状态机相关代码无行为改动。

## 4. 本地用户字段映射

- [x] 4.1 为 `UdAccountRepository` 增加 `findByEmail` 与 `findByPhone`，使用固定 SQL 查询；验证仓储测试覆盖邮箱和手机号命中及未命中。
- [x] 4.2 新增 `LocalUserResolver`，支持 `username`、`uuid`/`id`、`email`、`phone` 白名单映射，非法字段和未命中账号统一拒绝；验证解析器单元测试覆盖全部白名单值与非法值。
- [x] 4.3 删除 `ExternalIdentity`、其仓储与解析器、`EXTERNAL_IDENTITY_NOT_BOUND` 错误码和前端旧提示；验证全仓 `grep` 不再存在 `ExternalIdentity` 或 `external_identity` 引用，相关测试移除并通过。
- [x] 4.4 更新登录流程文档中的身份映射章节，说明 OIDC `sub`/SAML `NameID` 到本地字段的直接映射及未匹配拒绝；验证文档示例与 `LocalUserResolver` 行为一致。

## 5. OIDC 多实例配置与协议组件

- [x] 5.1 新增 OIDC 插件内部配置对象，从实例 `authPluginAttributes` 解析并校验 `issuer`、`clientId`、`clientSecret`、`redirectUri`、`scopes`；验证缺失字段、非法 JSON 和默认 scope 测试通过。
- [x] 5.2 调整 `OidcDiscoveryClient` 与 `OidcJwksClient` 为按实例配置获取 Discovery/JWKS，并以 issuer 和 `jwks_uri` 作为缓存键；验证双 issuer 测试不会串用发现文档或公钥。
- [x] 5.3 调整 `OidcAuthorizationUrlBuilder`、`OidcTokenClient`、`OidcIdTokenValidator` 使用本次实例配置；验证授权 URL、Token 交换和 ID Token issuer/audience/nonce 校验测试通过。
- [x] 5.4 调整 `OidcPlugin` 使用实例配置和 `LocalUserResolver`，移除对 `AppProperties.Oidc` 与 `ExternalIdentityResolver` 的依赖；验证两个 OIDC 实例可独立发起授权并完成回调。
- [x] 5.5 更新 OIDC 文档，说明实例 attributes、标准 Discovery/JWKS 获取和多客户端缓存共享边界；验证文档不要求保存端点或公钥。

## 6. 通用跳转回调与前端契约

- [x] 6.1 用通用 `RedirectCallbackController` 替换 OIDC 专用控制器，保留原回调路径并支持 GET/POST，按实例查找 `RedirectAuthenticationPlugin`；验证控制器测试覆盖正确分发、未知实例和插件类型不匹配。
- [x] 6.2 将 OIDC state Cookie 校验下沉到插件，并由控制器按 `callbackCookieName()` 通用清理协议 Cookie；验证浏览器不匹配、重复回调和成功回调测试通过。
- [x] 6.3 更新前端 `AuthSourceList.vue` 的 `authId` 判断为 `authenticationPluginId`，并清理 `AuthCallback.vue` 中已删除的绑定错误提示；验证前端构建通过且认证源列表展示正常。
- [x] 6.4 更新回调接口文档，说明 GET/POST、实例分发和协议校验下沉；验证文档路径与控制器映射一致。

## 7. 集成回归与验收

- [x] 7.1 更新 `FakeRedirectPluginIntegrationTest` 使用新 schema、新 SPI 和实例上下文；验证新增跳转插件仍无需修改主流程即可完成登录。
- [x] 7.2 增加双 OIDC 实例集成测试，覆盖列表、发起认证、回调分发、各自客户端配置和本地用户映射；验证测试通过且不存在配置串用。
- [x] 7.3 运行完整 Maven 测试与前端构建；验证所有测试通过、前端产物生成成功。
- [x] 7.4 运行 `openspec validate refactor-authentication-source-instances --strict`；验证变更规格校验通过。
- [x] 7.5 使用临时数据库启动后端与前端，验证密码登录、OIDC 跳转回调、trace 消费、会话建立和 SP 回跳；记录实际验证结果，未执行项明确标注。

## 8. 本地 OIDC 密钥注入修正

- [x] 8.1 将真实 OIDC 演示密钥从 `data.sql` 中移除，由 `DataInitializer` 从环境变量或本地忽略文件读取并注入实例 `auth_plugin_attributes`；验证 Token 端点使用注册密钥认证通过、密钥不进入版本库且启动初始化幂等。
