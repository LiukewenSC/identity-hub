# Proposal

## Why

`application-plugin-saml` 是当前唯一直接访问数据库的应用插件：`SamlIdpKeyService` 通过 JDBC 读写 `saml_idp_signing_key`。这把协议插件绑在宿主持久化实现上，插件测试必须启动 MySQL，也破坏了“插件只依赖契约模块”的边界。

同时，SAML IdP 签名密钥是 **IdP entity / 租户级** 的签名身份，不是某个应用实例的配置，不能放进 `application_plugin_instance`。当前单密钥硬切换的轮换方式还会让所有 SP 同时重新信任，运维成本高。

本次把持久密钥的读写收敛到宿主提供的插件状态契约：插件不再接触 JDBC，metadata、entityID、SSO 地址和 SP 的 ACS 都不变。

## What Changes

- 在 `application-plugin-core` 新增 `ApplicationPluginStateStore` 契约：按 `pluginId + scope + stateKey` 读写不透明字符串，提供 `get`、`put`、`putIfAbsent`。
- `ApplicationPluginBootstrap` 移除 `dataSource()`，应用插件不再获得任何 JDBC 入口；持久状态只能通过 `ApplicationPluginStateStore` 访问。
- 中央 `schema.sql` 新增 `plugin_state` 表，由宿主实现状态存储；删除 `saml_idp_signing_key` 表。
- `SamlIdpKeyService` 改为通过状态存储加载/生成密钥，状态键为 `pluginId=saml`、`scope=global`、`key=saml-idp-signing`；删除 SQL、雪花 ID 和 `DataSource` 依赖。
- 首次启动并发安全：生成密钥后使用 `putIfAbsent`，未抢到写入的节点读取已获胜的值，保证多实例使用同一张证书。
- `application-plugin-saml/pom.xml` 移除 `spring-jdbc` 和测试 MySQL 驱动；插件测试不再依赖 MySQL。
- 保持 `GET /application/saml/metadata` 路径、entityID、单证书、`ApplicationPluginInstance.attributes.acsUrl` 和 OIDC 进程内密钥不变。
- **BREAKING**：删除 `ApplicationPluginBootstrap.dataSource()`；删除 `saml_idp_signing_key`；升级后首次启动会重新生成 IdP 密钥，证书轮换一次，SP 必须重新拉取 metadata。
- **不在本次范围**：JSON 拆表、OIDC 密钥持久化、多租户实现、SAML 多密钥滚动。只预留 `scope` 参数（当前固定 `global`）和独立 key purpose（`saml-idp-signing`）。

## Capabilities

### New Capabilities

无。本次不引入新的业务能力，只调整插件持久状态契约和既有 SAML 能力的存储方式。

### Modified Capabilities

- `application-plugin-spi`：持久插件状态改由 `ApplicationPluginStateStore` 提供；应用插件不得直接访问数据库；`ApplicationPluginBootstrap` 不再暴露 `DataSource`。
- `database-baseline`：`saml_idp_signing_key` 由 `plugin_state` 取代；插件状态表由中央 `schema.sql` 拥有，插件只通过宿主契约读写。
- `saml-application-plugin`：IdP 签名密钥通过宿主状态存储持久化；密钥是 IdP/租户级而非应用实例级；明确并发首次生成和独立 key purpose 的行为。

## Impact

- 模块：`application-plugin-core`、`application-plugin-saml`、`sso-server`、`relation/sql`。
- 代码：`ApplicationPluginBootstrap`、`ApplicationPluginRegistryConfig`、`SamlPluginAutoConfiguration`、`SamlIdpKeyService`、新增状态存储接口与宿主实现、`schema.sql`、架构与密钥测试、SAML 文档。
- 依赖：`application-plugin-saml` 移除 `spring-jdbc` 与测试用 `mysql-connector-j`；插件测试不再需要 `test-support` 的 MySQL 夹具。
- 接口：公开 SAML 端点、metadata 内容、entityID、SSO 地址和 ACS 行为不变。
- 数据：新增 `plugin_state`，删除 `saml_idp_signing_key`；无数据迁移，开发库直接重建；升级后 SP 需要重新拉取一次 metadata。
- 安全：私钥仍保存在宿主数据库，但不再经过插件 SQL；SAML 与 OIDC 使用独立 key purpose，不共用签名密钥。
