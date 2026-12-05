# Proposal

## Why

当前认证源插件、认证源实例和协议配置的边界不清：`authId` 同时承担插件类型与实例关联键，OIDC 客户端配置被绑定在单例配置类上，本地用户又依赖 `external_identity` 显式绑定。需要重构成“插件定义 + 租户认证源实例”的模型，使一个插件可以配置多个 OIDC/SAML/CAS 实例，同时保持现有登录状态机、trace 生命周期和会话建立逻辑不变。

## What Changes

- **BREAKING** 将认证插件标识 `authId` 全量改为 `authenticationPluginId`，覆盖 SPI、注册表、`EnterpriseAuth`、`AuthTrace`、DTO、数据库列和前端字段。
- 认证插件不再需要数据库表；`AuthenticationPlugin` 提供 `authenticationPluginId`、展示名称、交互类型和认证能力，注册表按插件标识查找实现。
- `EnterpriseAuth` 明确为租户下的认证源实例，保存 `authenticationPluginId`、实例名称、安全等级、启用状态、排序、`auth_plugin_attributes` 和 `user_field_mapping`；`authType` 从插件获取，不再冗余存储。
- `auth_plugin_attributes` 使用 JSON 文本保存插件私有配置，由具体插件解释；宿主不解析、不返回、不记录敏感内容。
- OIDC 客户端配置从 `application.yml` 和 `AppProperties.Oidc` 迁移到认证源实例 attributes；Discovery 与 JWKS 仍从实例 issuer 的标准发现端点获取，缓存按 issuer/jwksUri 隔离。
- **BREAKING** 删除 `ExternalIdentity` 模型、仓储、解析器和 `external_identity` 表，改为按 `user_field_mapping` 将 OIDC `sub` 或 SAML `NameID` 直接映射到本地账号白名单字段。
- 将 OIDC 专用回调控制器改为通用跳转回调入口，按 `enterpriseAuthId` 加载实例并分发给 `RedirectAuthenticationPlugin`，支持 GET/POST；协议校验、浏览器绑定和上下文消费由插件负责。
- 保持登录状态机、trace 状态流转、`finishFirstAuth`、会话建立、`fetchResult`、应用插件和安全过滤器不变。
- 开发阶段不兼容旧 SQLite 结构，实施时按新 schema 重建开发库。

## Capabilities

### New Capabilities

- `authentication-source-instance`: 定义认证插件与租户认证源实例的边界、实例属性、安全等级、交互类型来源及多实例配置契约。
- `local-user-field-mapping`: 定义协议主体到本地账号字段的直接映射、字段白名单、未匹配拒绝和未来 SAML 复用规则。

### Modified Capabilities

- `oidc-authentication-source`: 将 OIDC 客户端配置改为认证源实例属性，明确 Discovery/JWKS 仍走标准发现端点，并增加通用回调分发要求。
- `external-identity-binding`: 移除基于 `auth_id + issuer + sub` 的显式绑定要求，由 `local-user-field-mapping` 取代。

## Impact

- 后端：认证插件 SPI、注册表、认证源模型与仓储、trace 模型与仓储、登录服务、内联与跳转插件、OIDC 协议组件、回调控制器、用户解析服务。
- 数据库：重建 `enterprise_auth`，重命名 `auth_trace.auth_id`，新增实例 attributes 与用户映射字段，删除 `external_identity`。
- 配置：删除 `login-demo.oidc.*`，保留全局前端回调地址等通用配置。
- API：认证源列表字段 `authId` 改为 `authenticationPluginId`；现有路径、状态机接口和响应结构保持不变。
- 前端：认证源列表的插件字段判断同步改名。
- 测试与文档：更新插件、OIDC、回调、仓储和集成测试；更新受影响的 OpenSpec 主规格与登录流程文档。
- 依赖：不新增依赖，继续使用现有 Nimbus JOSE、Spring `RestClient` 和 SQLite/JdbcClient。
