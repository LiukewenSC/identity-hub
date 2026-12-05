# Design

## Context

当前实现将认证插件标识、认证源实例关联键和 trace 插件标识统称为 `authId`，并由单例 `AppProperties.Oidc` 提供 OIDC 客户端配置。本地用户通过 `external_identity(auth_id, issuer, sub)` 显式绑定，回调入口也是 OIDC 专用控制器。

项目使用 Java 17、Spring Boot 3.3、SQLite/JdbcClient、Nimbus JOSE 和 Spring `RestClient`，没有 Flyway/Liquibase。登录状态机、trace 原子消费、会话建立和结果获取已经形成稳定链路，本变更只重构认证源模型及其周边适配层。动机见 `proposal.md`，行为契约见 `specs/`。

## Goals / Non-Goals

**Goals:**

- 将认证插件定义与租户认证源实例彻底分离。
- 支持同一 OIDC 插件配置多个 issuer/client credentials 实例。
- 将协议私有配置收敛到实例 `auth_plugin_attributes`。
- 用 `user_field_mapping` 取代 `external_identity`。
- 提供可承接 OIDC 与未来 SAML/CAS 的通用跳转回调入口。
- 保持现有登录状态机、trace 生命周期、会话和结果获取逻辑不变。

**Non-Goals:**

- 本次不实现 SAML/CAS 协议，只保留扩展契约。
- 不实现动态插件加载或外部插件市场。
- 不引入插件配置表、端点表或公钥表。
- 不实现 secret 加密、外部密钥库或配置管理界面。
- 不兼容旧 SQLite 结构，不编写自动迁移。
- 不修改应用插件、OAuth2 授权码闭环和安全过滤器链。

## Decisions

### D1: 插件标识统一为 `authenticationPluginId`，插件方法接收实例上下文

`AuthenticationPlugin.authId()` 改为 `authenticationPluginId()`，`PluginRegistry`、`DefaultPluginRegistry`、`EnterpriseAuth`、`AuthTrace`、`AuthInfoDto`、数据库列和前端字段同步改名。

`buildAuthUrl` 改为接收完整 `EnterpriseAuth`，使插件直接读取所选实例的 attributes。`AuthRequest` 与 `RedirectCallbackRequest` 同样携带 `EnterpriseAuth`；后者额外保留协议参数和 Cookie 映射，供 OIDC state Cookie 或未来 SAML RelayState 校验使用。

备选方案是插件只接收 `enterpriseAuthId` 后自行查询仓储。该方案会让插件依赖宿主仓储，并增加回调链中的重复查询，因此不采用。

### D2: `EnterpriseAuth` 只保存实例数据，交互类型从插件读取

`enterprise_auth` 新结构包含：

- `enterprise_auth_uuid`
- `enterprise_auth_id`
- `authentication_plugin_id`
- `name`
- `security_level`
- `enabled`
- `display_order`
- `auth_plugin_attributes`
- `user_field_mapping`

`auth_type` 从表删除，列表接口通过插件的 `authType()` 返回值填充。`securityLevel()` 从插件 SPI 删除，安全等级完全由实例决定。

`auth_plugin_attributes` 在实体和仓储中保持 JSON 字符串，由具体插件解析。宿主不将其反序列化为通用 Map，避免悄悄形成第二套跨协议配置模型。备选方案是在实体中保存 `Map<String, Object>`，但会增加宿主对插件私有结构的感知，因此不采用。

### D3: OIDC 配置按实例解析，Discovery/JWKS 仍使用标准发现端点

新增插件内部的 `OidcPluginConfig`，从实例 attributes 解析以下字段：

- `issuer`
- `clientId`
- `clientSecret`
- `redirectUri`
- `scopes`

不保存 `authorization_endpoint`、`token_endpoint`、`jwks_uri` 或公钥。这些数据继续从 `issuer + "/.well-known/openid-configuration"` 获取，JWKS 从发现文档的 `jwks_uri` 下载。

OIDC 协议组件改为接收本次实例配置：

- `OidcDiscoveryClient.getDocument(config)`：按 issuer 获取并缓存 Discovery 文档。
- `OidcJwksClient.getRsaKey(config, keyId)`：按该 issuer 的 `jwks_uri` 获取并缓存 JWKS。
- `OidcAuthorizationUrlBuilder.build(config, context)`：使用实例 clientId、redirectUri、scope。
- `OidcTokenClient.exchangeCode(config, code, codeVerifier)`：使用实例凭据和发现文档中的 token endpoint。
- `OidcIdTokenValidator.validate(config, idToken, nonce)`：使用实例 issuer/clientId 和对应 JWKS。

Discovery 缓存键为 issuer；JWKS 缓存键为 `jwks_uri`。同一 issuer 的多个客户端实例可以安全共享 Discovery/JWKS，但 Token 交换和 audience 校验仍使用各自实例配置。

备选方案是为每个实例创建独立组件 Bean，但数据库实例是运行时数据，无法在启动时静态注册；将端点和公钥复制到 attributes 也会破坏 OIDC 发现机制，因此均不采用。

### D4: 本地用户解析收敛为白名单字段映射

新增 `LocalUserResolver.resolve(String sub, String userFieldMapping)`。参数名保留协议原生术语 `sub`，SAML 插件传入 `NameID`。

解析器只接受：

- `username` -> `findByUsername`
- `uuid` 或 `id` -> `findByUuid`
- `email` -> `findByEmail`
- `phone` -> `findByPhone`

为账号仓储补充 `findByEmail` 与 `findByPhone`。映射字段通过固定分支选择固定 SQL，绝不把配置值直接拼入 SQL。未匹配账号统一返回 `AUTHENTICATION_FAILED`，避免泄露本地账号是否存在。

删除 `ExternalIdentity`、`ExternalIdentityRepository`、`JdbcExternalIdentityRepository`、`ExternalIdentityResolver`、`external_identity` 表、`EXTERNAL_IDENTITY_NOT_BOUND` 错误码及前端对应提示。issuer 仍由 OIDC/SAML 协议层校验，但不参与本地用户查询。

### D5: 跳转回调控制器通用化，协议校验下沉到插件

`OidcCallbackController` 改为通用 `RedirectCallbackController`，保留路径：

```text
/api/bff/v2.0/public/authenticate/{enterpriseAuthId}/callback
```

控制器同时支持 GET 与 POST，处理流程为：

1. 按 `enterpriseAuthId` 加载 `EnterpriseAuth`。
2. 按 `authenticationPluginId` 查找插件。
3. 校验插件实现 `RedirectAuthenticationPlugin`。
4. 将实例、协议参数和 Cookie 封装为 `RedirectCallbackRequest`。
5. 调用插件 `handleCallback`。
6. 统一捕获业务异常并跳转前端回调页。

OIDC state Cookie 校验、SAML RelayState/Response 校验、协议上下文消费均由插件负责。为让控制器通用清理协议 Cookie，`RedirectAuthenticationPlugin` 增加 `default String callbackCookieName()`，OIDC 返回 `oidc_state`，SAML 可返回自己的名称或 `null`。

前端回调根地址从 OIDC 实例配置移到全局 `login-demo.frontend-base-url`，避免不同 IdP 实例覆盖彼此的回调落地页。

### D6: 登录服务只做字段与上下文适配

`LoginServiceImpl` 的改动限定为：

- `listFirstAuthns` 使用 `findByAuthenticationPluginId`，从插件读取 `authType`，DTO 返回 `authenticationPluginId`。
- `beginFirstAuth` 将实例的 `authenticationPluginId` 写入 trace，并调用 `buildAuthUrl(enterpriseAuth, traceId, redirectUri)`。
- `AuthenticateController` 使用新插件标识，并将 `EnterpriseAuth` 放入 `AuthRequest`。
- `PasswordPlugin` 使用 `trace.getAuthenticationPluginId()` 校验 trace 归属。

`finishFirstAuth`、`LoginFlowEngine`、trace 状态条件更新、会话建立、`fetchResult` 和安全过滤器不改。

### D7: 种子配置与开发库重建

从 `application.yml` 删除 `login-demo.oidc.*`，从 `AppProperties` 删除嵌套 `Oidc` 配置，只保留全局前端回调地址和现有 TTL/密钥配置。

`data.sql` 直接写入新结构种子：

- Password 实例：`auth_plugin_attributes = '{}'`，`user_field_mapping = 'username'`。
- OIDC 实例：attributes 保存演示 issuer、clientId、redirectUri、scopes，并将 `clientSecret` 留空，`user_field_mapping = 'username'`。

`DataInitializer` 不再负责外部身份绑定或完整 OIDC 实例种子，但会在启动后从 `LOGIN_DEMO_OIDC_CLIENT_SECRET` 或本地忽略文件读取真实演示密钥，并把它注入 OIDC 实例的 `auth_plugin_attributes`，避免真实密钥进入版本库。开发阶段不提供旧库迁移，实施时重建 SQLite 文件。

### D8: 测试覆盖多实例与主流程回归

测试重点包括：

- 两个 OIDC 实例使用不同 issuer/client 配置发起授权，URL 不串配置。
- Discovery/JWKS 缓存按 issuer/jwksUri 隔离。
- 通用回调 GET/POST 能按 `enterpriseAuthId` 分发到正确插件。
- `user_field_mapping` 四种白名单字段及非法字段行为。
- 列表响应不包含 attributes，且不返回旧 `authId`。
- 密码登录、OIDC 登录、trace 消费、会话建立和 SP 回跳回归通过。

## Risks / Trade-offs

- [客户端密钥以 JSON 明文存入 SQLite] → 当前仅限开发阶段；宿主不返回、不记录 attributes，生产化时再引入加密或密钥引用。
- [直接字段映射不包含 issuer 命名空间] → 这是本次明确选择；issuer 仍参与协议校验，但相同 `sub` 会按各自实例映射到同一本地字段值。
- [删除实例 `auth_type`] → 列表和发起认证都依赖插件注册表；未注册插件仍按现有逻辑跳过或拒绝。
- [通用回调需要协议 Cookie 扩展] → 通过 `callbackCookieName()` 保留插件自定义能力，控制器不硬编码 OIDC 语义。
- [Discovery/JWKS 缓存键错误会导致跨 IdP 串用] → 增加双 issuer 实例测试，并确保缓存键只由发现元数据决定。
- [旧开发库无法直接启动新代码] → 用户已确认不迁移；实施前重建 `data/login-demo.db`、WAL 和 SHM 文件。

## Migration Plan

1. 停止应用并备份现有 `data/login-demo.db`。
2. 删除或移走旧 SQLite 主文件、`-wal` 和 `-shm` 文件。
3. 应用代码与 schema 变更后重新启动，由 `schema.sql` 和 `data.sql` 生成新库。
4. 验证 Password 与 OIDC 两个种子实例、Discovery/JWKS 获取和登录回归。
5. 如需回滚，恢复旧代码与旧数据库备份；本次不提供在线迁移。
