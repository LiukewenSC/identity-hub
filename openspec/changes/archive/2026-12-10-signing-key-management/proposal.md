# Proposal

## Why

OIDC 与 SAML 应用插件目前各自维护一把全局签名密钥，但只能通过删除 `plugin_state` 行并重启来轮转。这是单密钥硬切换：没有预发布、没有重叠验签期、没有停用/销毁语义，也没有管理页面。密钥一旦需要例行轮转或泄露处置，就必须停服并手工改库，容易造成客户端验签失败，或者旧密钥继续被信任。

## What Changes

- 新增管理端“设置 → 密钥管理”页面与 `/api/admin/v1/signing-keys` 管理接口，管理 OIDC `id_token` 签名和 SAML IdP 断言签名两把全局密钥。
- 引入密钥集与状态机：`NEXT`（已发布、未签名）、`ACTIVE`（唯一签名密钥）、`RETIRED`（停止签名、公钥继续发布）、`DISABLED`（不再发布、不可签名）、`DESTROYED`（私钥删除）。
- 支持轮转、激活、停用、销毁和紧急轮转。常规轮转先发布新公钥，再激活新密钥，旧密钥保留验签宽限期；紧急轮转立即激活新密钥并从发布中移除旧密钥。
- OIDC JWKS 同时发布 `ACTIVE + NEXT + RETIRED` 公钥；SAML metadata 同时发布多张签名证书，`ACTIVE` 证书排在最前。
- 在 `application-plugin-core` 增加通用 `ApplicationPluginSigningKeyManager` SPI；宿主只聚合和转发，不解析 JWK/X.509。
- `ApplicationPluginStateService` 增加 CAS 能力，支持多实例并发轮转；密钥集仍存储在 `plugin_state`，不新增密钥表。
- 现有单密钥 `plugin_state` 格式不再支持；开发库升级前需删除 OIDC/SAML 密钥行或重建数据库。状态损坏时启动失败，不静默换钥。
- **BREAKING**：显式轮转不再通过删除 `plugin_state` 行实现；旧单密钥 JSON 格式不再兼容。只支持单签名证书的 SAML SP 需要维护窗口或兼容性验证。
- **不在本次范围**：导入已有私钥/证书、密钥算法/长度/证书有效期配置、自动轮转、按应用实例或租户分密钥、实例级凭据与部署级密钥管理。

## Capabilities

### New Capabilities

- `signing-key-management`: 全局签名密钥的管理端页面、管理 API、密钥集状态机、轮转/激活/停用/销毁/紧急轮转与审计边界。

### Modified Capabilities

- `oidc-application-plugin`: JWKS 从单公钥改为发布 `ACTIVE/NEXT/RETIRED` 多把公钥；签名只使用 `ACTIVE`；补充轮转与紧急轮转语义。
- `saml-application-plugin`: metadata 从单证书改为发布 `ACTIVE/NEXT/RETIRED` 多张证书；断言签名只使用 `ACTIVE`；补充轮转与紧急轮转语义。
- `application-plugin-spi`: 新增 `ApplicationPluginSigningKeyManager` 契约；`ApplicationPluginStateService` 增加 CAS；明确密钥集状态与宿主不解析密钥材料。
- `admin-console`: 新增“设置 → 密钥管理”菜单与页面、状态展示、危险操作确认和轮转提示。

## Impact

- 模块：`application-plugin-core`、`application-plugin-oidc`、`application-plugin-saml`、`sso-server`（admin API）、`frontend/admin`。
- 数据库：不新增表；`plugin_state.state_value` 存储 key set JSON；旧单密钥值不再兼容，需删除或重建。
- API：新增 `/api/admin/v1/signing-keys` 系列接口；公开的 `/application/oidc/jwks` 与 `/application/saml/metadata` 路径不变，但可返回多个公钥/证书。
- 安全：私钥仍只通过 `ApplicationPluginStateService` 持久化；管理 API 只返回公钥/证书和元数据，不返回私钥；密钥操作写结构化日志。
- 兼容性：旧“删除 `plugin_state` 行 + 重启”轮转方式被管理 API 取代；旧单密钥状态需在升级前删除或重建，首次启动会生成新密钥，客户端需重新拉取一次 JWKS/metadata；只支持单签名证书的 SAML SP 需要维护窗口或兼容性验证。
- 文档：更新 `docs/OIDC应用插件.md`、`docs/SAML应用插件.md` 的密钥轮转章节。
