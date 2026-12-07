# Proposal

## Why

当前应用注册使用 `application` 表，并把 `application_key`（OAuth2/OIDC 的 `client_id`、未来 SAML 的 `entityID`）固化成宿主字段；同时没有管理端，应用只能靠 `data.sql` 种子维护。认证源已经有完整的实例模型和管理闭环，应用侧需要对齐：稳定的 `application_plugin_instance_id`、插件私有 attributes、schema 驱动的配置和 admin CRUD，避免两套实例概念继续分叉。

## What Changes

- **BREAKING** 用 `application_plugin_instance` 替代 `application`；删除旧 `oauth_application` 表及其种子；开发阶段不做数据迁移。
- **BREAKING** 新增宿主字段 `application_plugin_instance_key`，承载协议侧标识（OAuth2/OIDC 的 `client_id`、SAML 的 `entityID`）；同一插件内唯一，创建后不可变。`clientId` / `entityId` 不再写入 `application_plugin_attributes`。
- **BREAKING** 登录态、`sp_code` 载荷和前端登录步骤中的 `applicationId` 改名为 `applicationPluginInstanceId`。
- 新增通用应用插件 schema 目录，复用认证源侧的 schema 解析、配置校验和密钥保留/替换/清除逻辑。
- 新增管理 API 和管理页：应用插件目录、实例列表、创建、详情、修改、启用/禁用、默认应用和永久删除；密钥只写不读回；插件配置由 schema 驱动动态表单。
- 默认应用通过独立端点切换；设置默认要求实例已启用；禁用或删除默认实例允许但强提示；部分唯一索引保证最多一个默认。
- 重写应用种子并加 `seed_state` 守卫，删除种子实例后重启不复活；同时统一现有 OIDC `client_id` 漂移。
- 移除 `login_data` 中的 `clientId` 暴露和密码表单中的死 `clientId` 参数；直接登录页展示默认应用名称或实例标识。

## Capabilities

### New Capabilities
- `application-plugin-instance-management`: 管理面发现已加载应用插件，按插件 schema 管理应用实例的列表、创建、详情、修改、启停、默认应用、永久删除和密钥保护。

### Modified Capabilities
- `application-plugin-instance`: 应用实例的注册来源、字段模型、协议标识、启用状态和默认应用语义。
- `application-plugin-spi`: 应用插件视图与注册表契约改用 `applicationPluginInstanceId` 和 `applicationPluginInstanceKey`。

## Impact

- 数据库：删除 `application` 与 `oauth_application`，新增 `application_plugin_instance`，重写应用种子。
- 后端：`application-plugin-core`、`application-plugin-oauth2`、`application-plugin-oidc`、`sso-server` 的应用模型、仓储、注册表、管理接口、登录态与登录数据端点。
- 管理前端：`frontend/admin` 新增应用管理 tab 和表单，复用 `DynamicField.vue`。
- 测试与文档：重写应用实例/SPI 相关测试，更新仍引用 `application` / `application_key` 的 OIDC、SAML 与登录流程文档。
- 不提供数据迁移；开发库可直接删除后重建。
