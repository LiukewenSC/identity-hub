# Proposal

## Why

当前 OIDC 认证源只是内部 Mock 页面与免密回调，无法证明真实 OIDC 登录、令牌验签或外部身份映射，也不具备接入 SAML 的协议边界。需要将其替换为可对接真实 IdP 的 OIDC 认证源，并用同一套跳转型插件扩展点为未来 SAML 留出接缝。

## What Changes

- **BREAKING** 删除 Mock OIDC 插件、免密回调接口、Vue 页面与路由、前端 Mock fallback、Mock 认证源种子数据及对应文档说明。
- 新增跳转型认证插件 SPI，统一 OIDC 与未来 SAML 的授权 URL 构造、回调处理与认证结果回填。
- 新增真实 OIDC 认证源，使用 Authorization Code、PKCE S256、state、nonce、Discovery 与 JWKS 验签。
- 新增 OIDC 回调端点，验证授权响应与 ID Token 后回填认证 trace，不直接建立会话。
- 新增外部身份绑定能力，以 `auth_id + issuer + sub` 映射本地账号；未绑定用户拒绝登录，不自动建号。
- 新增 OIDC 上下文持久化，保存 state、nonce、code_verifier，并保证一次性消费。
- 修正现有 finish 流程先消费 trace 后校验账号、缺少事务边界的问题，并补上外部身份 `open_id` 回写。
- 在 `idp-simple` 注册指向当前后端 `9001` 的 OIDC 客户端；不修改 IdP 源码。
- 将前端开发代理端口对齐到当前后端端口，补充 OIDC 正负路径与密码登录回归测试。

## Capabilities

### New Capabilities

- `oidc-authentication-source`: 定义跳转型认证插件扩展点、真实 OIDC 授权码登录、协议上下文、回调校验及 trace 回填契约。
- `external-identity-binding`: 定义外部身份与本地账号的显式绑定、未绑定拒绝及未来 SAML 复用规则。

### Modified Capabilities

无。项目主规格目录当前为空；本变更不修改既有主规格。

## Impact

- 后端：认证插件 SPI、OIDC 插件、回调控制器与服务、trace 仓储、登录完成事务、配置类与 `application.yml`。
- 数据库：新增 OIDC 上下文表与外部身份绑定表；清理 Mock 认证源种子数据，兼容已有本地 SQLite 数据库。
- 前端：删除 Mock 页面、路由、API 与 fallback；增加通用跳转回调完成页；修正内联认证类型判断。
- 依赖：新增 Nimbus JOSE/JWT；不引入完整 Spring Security Filter Chain。
- 外部系统：`idp-simple` 新增 OIDC 客户端配置，回调 URI 精确匹配 `9001`。
- API：删除 Mock OIDC 回调；新增 OIDC callback；现有密码登录、finish、fetch_result 与示例 SP 的 OAuth2 闭环保持兼容。
- 文档与测试：更新登录流程文档，新增 OIDC 安全校验、身份绑定、Mock 清除与回归测试。
