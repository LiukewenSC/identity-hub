# Tasks

## 1. 契约与持久化基础

- [x] 1.1 在 `application-plugin-core` 增加 `SigningKeyStatus`、key set 信封、`SigningKeyPluginDescriptor`、`SigningKeyDescriptor` 与 `ApplicationPluginSigningKeyManager` 契约；用 `mvn -pl application-plugin-core test` 验证序列化、状态枚举和 descriptor 不含私钥字段。
- [x] 1.2 在 `application-plugin-core` 增加 key set 状态机工具（rotate/activate/disable/destroy/emergency）与不变量校验；用单元测试覆盖唯一 `ACTIVE`、已有 `NEXT` 拒绝 rotate、`ACTIVE` 禁止 disable、非 `DISABLED` 禁止 destroy、最多 10 个条目与 tombstone 清理。
- [x] 1.3 给 `ApplicationPluginStateService` 增加 `compareAndSet`，在 `MybatisApplicationPluginStateService`、`PluginStateRepository` 与 mapper 中实现；用 `MybatisApplicationPluginStateServiceTest` 覆盖成功、期望值过期、并发更新不覆盖三种情况。
- [x] 1.4 为 key set 解析失败、版本不支持、两个 `ACTIVE` 等损坏状态定义归一化错误；用单元测试验证失败时不生成替代密钥、错误消息不含密钥材料。

## 2. OIDC 密钥集与发布

- [x] 2.1 重构 `OidcSigningKeyManager`：从 `plugin_state` 读取/写入 key set，缺失时生成单 `ACTIVE` key set、旧单密钥格式启动失败、损坏时启动失败；用 `OidcSigningKeyManagerTest` 覆盖拒绝旧格式、重启复用、损坏状态。
- [x] 2.2 在 `OidcSigningKeyManager` 实现 rotate/activate/disable/destroy/emergencyRotate，签名只选择 `ACTIVE`；用单元测试覆盖每次状态迁移、拒绝路径和紧急轮转使用已有 `NEXT`。
- [x] 2.3 让 `publicJwks()` 发布 `ACTIVE + NEXT + RETIRED` 公钥并排除 `DISABLED/DESTROYED`；用 `OidcEndpointTest` 验证多 `kid`、`ACTIVE` 与 `id_token` 头一致、停用后公钥移除。
- [x] 2.4 更新 `docs/OIDC应用插件.md` 的签名密钥与轮转章节，说明管理页面/API 轮转、重叠验签和紧急轮转；按文档步骤检查 JWKS 响应与 `kid` 变化。
- [x] 2.5 运行 `mvn -pl application-plugin-oidc test`，确认 OIDC 模块全部测试通过。

## 3. SAML 密钥集与发布

- [x] 3.1 重构 `SamlSigningKeyManager`：从 `plugin_state` 读写 key set，缺失时生成单 `ACTIVE` key set、旧 `{privateKey, certificate}` 格式启动失败、损坏时启动失败；用 `SamlSigningKeyManagerTest` 覆盖拒绝旧格式、重启复用、损坏状态。
- [x] 3.2 在 `SamlSigningKeyManager` 实现 rotate/activate/disable/destroy/emergencyRotate，断言签名只选择 `ACTIVE`；用单元测试覆盖状态迁移、拒绝路径和紧急轮转使用已有 `NEXT`。
- [x] 3.3 更新 `SamlMetadataController`，为 `ACTIVE + NEXT + RETIRED` 每把密钥输出一个 `KeyDescriptor`，`ACTIVE` 证书第一，排除 `DISABLED/DESTROYED`；用 `SamlMetadataControllerTest` 验证证书数量、顺序和私钥不泄露。
- [x] 3.4 更新 `SamlResponseBuilder` 使用当前 `ACTIVE` 密钥签名；用 `SamlApplicationIntegrationTest` 验证轮转前后断言验签、旧证书仍在 metadata 中。
- [x] 3.5 更新 `docs/SAML应用插件.md` 的签名密钥与轮转章节，补充多证书发布、SP 兼容性和维护窗口说明；按文档检查 metadata 证书顺序。
- [x] 3.6 运行 `mvn -pl application-plugin-saml test`，确认 SAML 模块全部测试通过。

## 4. 管理 API 与审计

- [x] 4.1 在 `sso-server` 增加 `SigningKeyAdminController` 与聚合服务，注入 `List<ApplicationPluginSigningKeyManager>`，提供列表、轮转、激活、停用、销毁、紧急轮转接口；用 MockMvc/单元测试验证 OIDC/SAML 两个签名密钥、状态字段和操作结果。
- [x] 4.2 增加 `SigningKeyErrors` 及错误映射，覆盖未找到、状态冲突、非法状态、参数缺失；用测试验证错误响应归一化且不含私钥或原始 key set。
- [x] 4.3 验证 `AdminTokenFilter` 覆盖新接口；用测试覆盖无令牌、错误令牌、未启用管理面三种情况，确认不返回密钥数据。
- [x] 4.4 为密钥操作增加结构化审计日志（动作、pluginId、keyId、结果、原因），成功 INFO、失败/紧急 WARN；用测试或日志断言验证不包含私钥、JWK 参数或证书私钥。
- [x] 4.5 新增 `docs/密钥管理.md`，说明页面入口、API、状态机、轮转步骤、紧急轮转、SAML SP 兼容性和回滚步骤；按文档执行一次本地轮转/停用流程。
- [x] 4.6 运行 `mvn -pl sso-server test`，确认管理 API、过滤器和现有集成测试通过。

## 5. 管理端页面

- [x] 5.1 在 `frontend/admin/src/menu.js` 与 `router/index.js` 增加设置分组“密钥管理”和 `/settings/keys` 路由；运行 `npm run build:admin` 验证构建通过。
- [x] 5.2 在 `frontend/admin/src/api.js` 增加 signing-keys 列表与操作函数；在 `SigningKeysPage.vue` 实现 OIDC/SAML 两个签名密钥的卡片、状态标签、`keyId`/指纹、算法、时间戳、公钥/证书和发布端点链接。
- [x] 5.3 在页面实现轮转、激活、停用、销毁、紧急轮转按钮及状态启用规则；销毁要求输入 `keyId`，紧急轮转要求选择原因并展示旧令牌风险提示。
- [x] 5.4 验证页面 401/503 由管理端壳层统一处理，插件未加载时显示空状态，页面不展示私钥或实例级凭据；用 `npm run build:admin` 加本地后端联调检查。
- [x] 5.5 在 `docs/密钥管理.md` 补充页面截图级操作说明（轮转、激活、停用、销毁、紧急轮转）并核对文案与接口行为一致。

## 6. 集成与回归

- [x] 6.1 增加 OIDC 集成测试：登录签发 `id_token`，常规轮转并激活后新 `id_token` 使用新 `kid`，旧 `id_token` 仍可用 JWKS 中 `RETIRED` 公钥验签；运行 `mvn -pl sso-server test -Dtest=OidcApplicationIntegrationTest`（或对应测试类）验证。
- [x] 6.2 增加 SAML 集成测试：登录签发断言，常规轮转并激活后新断言使用新证书，旧断言仍可用 metadata 中 `RETIRED` 证书验签；运行对应 SAML 集成测试验证。
- [x] 6.3 增加多实例并发测试：两个密钥服务实例共享同一状态存储，并发轮转/激活后只产生一个 `NEXT`、一个 `ACTIVE`，无密钥丢失；运行对应单元/集成测试验证。
- [x] 6.4 增加紧急轮转集成测试：旧公钥从 JWKS/metadata 立即移除，新签名可用新公钥验证；同时验证停用/销毁不会重新启用密钥。
- [x] 6.5 增加敏感数据回归：管理 API、错误响应、应用日志和公开端点均不包含私钥、原始 key set、`clientSecret`、`smtpPassword` 或 `sendKey`；运行现有敏感数据测试及新增断言。
- [x] 6.6 运行 `mvn -q verify` 与 `npm run build:admin`，确认全量构建、注释校验和前端构建通过。

## Workflow follow-up

- 在实现与评审完成后归档本 change，并确认 `signing-key-management`、`oidc-application-plugin`、`saml-application-plugin`、`application-plugin-spi`、`admin-console` 的主 spec 已更新。
- 后续独立变更考虑私钥静态加密/KMS、自动轮转/到期提醒；本变更不包含。

## 后续 TODO：专用 `signing_key` 表（独立 change）

背景：当前签名密钥集通过 `ApplicationPluginStateService` 写入 `plugin_state`，状态值是插件私有的 key set JSON。这是 `application-plugin-spi` 和 `persist-oidc-signing-key` 的统一规划：插件不直接访问数据库，宿主只保存不透明值。

为什么现在不拆：

- 当前只有 OIDC/SAML 两把全局密钥，`plugin_state` 的容量和 CAS 足够。
- 拆表不是单纯建表：需要把密钥状态机、列表查询和审计从插件迁到宿主，或新增一套宿主密钥契约，改动明显更大。
- 当前 key set 的轮转、激活、停用、销毁、紧急轮转和旧格式拒绝逻辑已经稳定，先不混入结构性重构。

后续拆表建议（`signing_key`）：

- 一行一把密钥，建议字段：`plugin_id`、`key_id`、`status`、`algorithm`、`material`、`public_material`、`format`、`created_at`、`activated_at`、`retired_at`、`disabled_at`、`reason`、`not_after`、`version`、`create_time`、`update_time`。
- 宿主负责密钥列表、状态机、审计和后台查询；插件通过通用契约提供材料生成、解析和签名能力，宿主仍不解析 JWK/X.509。
- 用 `(plugin_id, key_id)` 唯一键和事务/CAS 保证同一插件只有一把 `ACTIVE`；不要把状态完全藏在 JSON 里。
- 迁移时从 `plugin_state` 的 key set 读取并写入新表，完成后删除旧 state 行；客户端可能需要重新拉取一次 JWKS/metadata。
- 需要同步更新 `application-plugin-spi`、`database-baseline`、`oidc-application-plugin`、`saml-application-plugin`、`admin-console` 及对应测试。
- 触发条件：需要 SQL 直接查询密钥状态、按密钥做审计/统计、接入 KMS/HSM、多租户或按应用实例分密钥时，再单独开 change。
