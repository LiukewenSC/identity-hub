# Design

## Context

见 `proposal.md` 的 Why。当前约束：

- `OidcSigningKeyManager` 与 `SamlSigningKeyManager` 各自在启动时读取 `plugin_state` 中的单把密钥，进程内长期持有，轮转只能删除状态行后重启。
- OIDC 的 `publicJwks()` 只返回当前一把公钥；SAML metadata 只返回一张证书；两者都没有“预发布”和“重叠验签”概念。
- `ApplicationPluginStateService` 只有 `get`、`put`、`putIfAbsent`，没有并发更新保护；多实例同时轮转可能丢更新。
- 宿主只做通用编排，不解释 JWK/X.509；插件只依赖 `application-plugin-core`，不能直接访问数据库。
- `plugin_state.state_value` 为 `TEXT`，当前单把 RSA 2048 密钥约 2KB，足够容纳 3～5 把密钥。
- 管理端已有 5A 壳层、静态管理令牌和统一的危险操作确认；新增页面应复用这些约束。

## Goals / Non-Goals

**Goals:**

- 为 OIDC `id_token` 签名和 SAML IdP 断言签名建立统一的密钥集状态机。
- 支持两阶段轮转：先发布新公钥，再激活新私钥，旧密钥保留验签宽限期。
- 支持停用、销毁和紧急轮转，并准确表达“停止新签名”和“追溯撤销”的区别。
- 管理 API 与页面只展示公钥/证书和元数据，永不返回私钥。
- 多实例并发轮转不丢密钥、不产生两个 `ACTIVE`。
- 旧单密钥格式不再迁移：开发库删除旧 `plugin_state` 行或重建数据库。

**Non-Goals:**

- 不导入已有私钥/证书（PEM/PKCS#12/JWK）。
- 不配置算法、密钥长度、证书有效期、轮转周期或自动轮转。
- 不按应用实例或租户分密钥；`scope` 仍为 `global`。
- 不管理实例级 `clientSecret`、`smtpPassword`、`sendKey` 或部署级密钥。
- 不引入 KMS/HSM 或私钥静态加密；当前 `plugin_state` 仍为明文存储。
- 不实现令牌撤销、内省或追溯作废。

## Decisions

### D1: 密钥集仍由插件拥有，存储在 `plugin_state`

- 每个插件继续使用自己的 `stateKey`：
  - OIDC：`pluginId=oidc`、`scope=global`、`stateKey=oidc-id-token-signing`
  - SAML：`pluginId=saml`、`scope=global`、`stateKey=saml-idp-signing`
- 状态值从单密钥 JSON 升级为版本化 key set JSON；宿主只保存和返回字符串，不解析内容。
- 不新增 `signing_key` 表。理由：宿主不需要理解 JWK/X.509；新增表会迫使宿主或插件增加 codec/生成器契约，收益不足以抵消复杂度。
- 替代方案：
  - 宿主密钥表：统一元数据和审计，但宿主需要解析或代理密钥格式，改动面更大，拒绝。
  - 混合模式（宿主存元数据、插件存材料）：为未来 KMS 留空间，但当前两把密钥不值得，拒绝。

### D2: 在 `application-plugin-core` 增加通用密钥管理契约

新增 `ApplicationPluginSigningKeyManager`（名称可在实现时微调），由 OIDC/SAML 密钥服务实现：

```text
ApplicationPluginSigningKeyManager
  - pluginId()
  - pluginDescriptor() -> SigningKeyPluginDescriptor
  - listKeys() -> List<SigningKeyDescriptor>
  - rotate() -> SigningKeyDescriptor
  - activate(keyId) -> SigningKeyDescriptor
  - disable(keyId) -> SigningKeyDescriptor
  - destroy(keyId) -> SigningKeyDescriptor
  - emergencyRotate(reason) -> SigningKeyDescriptor
```

`SigningKeyDescriptor` 只包含宿主可安全展示的字段：`keyId`、`algorithm`、`status`、`createdAt`、`activatedAt`、`retiredAt`、`disabledAt`、`reason`、`notAfter`、`publicMaterial`、`publicMaterialFormat`、`publicationPath`。`SigningKeyStatus` 枚举放在契约模块，供插件和宿主共用。

宿主 `SigningKeyAdminController` 注入 `List<ApplicationPluginSigningKeyManager>`，按 `pluginId` 建立路由；每个插件只暴露一个全局签名密钥描述。宿主不解析 JWK 或 X.509，只把 `publicMaterial` 原样交给前端展示。

替代方案：宿主直接读写 `plugin_state` 并内置 key set JSON schema。拒绝，因为宿主会解释协议私有密钥格式，违反插件边界。

### D3: 共用 key set 信封，材料保持插件私有

key set JSON 采用通用信封，`material` 为插件私有字符串：

```json
{
  "version": 1,
  "keys": [
    {
      "keyId": "AbC...",
      "status": "ACTIVE",
      "createdAt": "2026-12-10T08:00:00Z",
      "activatedAt": "2026-12-10T08:05:00Z",
      "retiredAt": null,
      "disabledAt": null,
      "reason": null,
      "notAfter": null,
      "material": "{...插件私有...}"
    }
  ]
}
```

- OIDC `material`：Nimbus `RSAKey` 的 JWK JSON（含私钥参数）；`keyId` 使用 JWK thumbprint。
- SAML `material`：`{privateKey, certificate}` 的 Base64 JSON；`keyId` 使用证书 SHA-256 指纹；`notAfter` 为证书到期时间。
- `DESTROYED` 保留无 `material` 的 tombstone，供页面历史展示；密钥集最多保留 10 个条目，超过时优先清理最旧的 `DESTROYED` tombstone。
- 共用信封与状态机工具放在 `application-plugin-core` 的 support 包；材料序列化仍由各插件负责。
- 替代方案：每个插件自定义完整 JSON。拒绝，状态语义容易漂移，管理端 descriptor 也要重复映射。

### D4: 状态机与操作不变量

| 当前状态 | 操作 | 结果 |
|---|---|---|
| — | rotate | 生成 `NEXT`；已有 `NEXT` 时拒绝 |
| `NEXT` | activate | `NEXT` → `ACTIVE`；原 `ACTIVE` → `RETIRED` |
| `NEXT` | disable | `NEXT` → `DISABLED` |
| `RETIRED` | disable | `RETIRED` → `DISABLED` |
| `ACTIVE` | disable | 拒绝；必须先激活另一把或紧急轮转 |
| `ACTIVE` | emergencyRotate | 使用已有 `NEXT` 或生成新密钥 → 新 `ACTIVE`；旧 `ACTIVE` → `DISABLED`（`COMPROMISED`） |
| `DISABLED` | destroy | 删除材料，状态 → `DESTROYED` |

不变量：

- 每个插件恰好一把 `ACTIVE`。
- `rotate` 遇到已有 `NEXT` 时拒绝，避免覆盖已预发布但尚未激活的密钥。
- `ACTIVE` 不允许直接停用，避免管理操作造成签名中断。
- `DISABLED`/`DESTROYED` 不提供重新启用；如需恢复只能生成新密钥。
- `emergencyRotate` 必须有原因；有 `NEXT` 时优先使用，避免浪费已发布密钥。

替代方案：停用 `ACTIVE` 时自动生成替代密钥。拒绝，因为这是隐藏轮转，客户端无感知，且不符合“显式操作”原则。

### D5: 用 CAS 保证多实例密钥集更新

给 `ApplicationPluginStateService` 增加：

```text
boolean compareAndSet(pluginId, scope, stateKey, expectedValue, newValue)
```

宿主实现 `MybatisApplicationPluginStateService` 委托 `PluginStateRepository`，SQL 语义为：

```sql
UPDATE plugin_state
SET state_value = :newValue, update_time = :now
WHERE plugin_id = :pluginId
  AND state_scope = :scope
  AND state_key = :stateKey
  AND state_value = :expectedValue
```

- 以 `state_value` 作为乐观锁，不新增 `version` 列，避免 schema 变更。
- `plugin_state` 使用 `utf8mb4_bin`，`TEXT` 精确比较可行；key set 约 2～20KB，更新频率低，性能足够。
- 插件密钥服务采用“读取 → 修改 → CAS”重试循环（最多 3 次）；持续冲突返回 `SIGNING_KEY_STATE_CONFLICT`，由管理员重试。
- 首次创建仍用 `putIfAbsent`；竞争失败方读取获胜值。
- 替代方案：新增 `version` 列。更高效，但需要 schema 变更；当前 key set 规模小，先用 CAS on value，后续有性能问题再加版本列。

### D6: 签名与发布每次读取最新密钥集

当前密钥服务在构造时把密钥读入 final 字段。多实例轮转后，其他实例必须尽快看到新状态，因此改为：

- `signIdToken` / SAML 断言签名：每次签名前从 `ApplicationPluginStateService` 读取密钥集，选择 `ACTIVE`。
- JWKS / metadata：每次请求读取密钥集，发布 `ACTIVE + NEXT + RETIRED`。
- 不保留长期进程内密钥缓存。理由是 RSA 签名/断言生成成本高于一次小数据量 DB 读取；避免缓存导致轮转或紧急轮转在部分实例上延迟生效。
- 如果后续 JWKS 访问量导致 DB 压力，可增加 1～5 秒本地缓存，并明确记录“轮转传播延迟”；本次不引入。

替代方案：启动时加载并长期缓存。拒绝，无法保证多实例一致性和紧急轮转及时性。

### D7: 公开端点发布规则

- OIDC `GET /application/oidc/jwks`：
  - 发布状态为 `ACTIVE`、`NEXT`、`RETIRED` 的公钥。
  - 每把公钥保留自己的 `kid`、`kty=RSA`、`use=sig`、`alg=RS256`。
  - 顺序为 `ACTIVE` 优先，其次 `NEXT`，最后 `RETIRED`。
  - `DISABLED`、`DESTROYED` 不发布。
- SAML `GET /application/saml/metadata`：
  - 为每把 `ACTIVE`、`NEXT`、`RETIRED` 密钥输出一个 `<md:KeyDescriptor use="signing">`。
  - `ACTIVE` 证书排在第一位。
  - `DISABLED`、`DESTROYED` 不发布。
- 签名只使用 `ACTIVE`；`NEXT`、`RETIRED` 仅用于验证方验签。
- JWKS 与 metadata 建议返回 `Cache-Control: no-cache`，减少轮转/紧急轮转后的陈旧密钥窗口；验证方仍可能自行缓存，文档需说明。
- SAML SP 若只取第一张证书，轮转需要维护窗口；页面与文档提示，不提供自动单证书模式。

### D8: 管理 API 与页面

管理 API：

```text
GET    /api/admin/v1/signing-keys
POST   /api/admin/v1/signing-keys/{pluginId}/rotate
POST   /api/admin/v1/signing-keys/{pluginId}/{keyId}/activate
POST   /api/admin/v1/signing-keys/{pluginId}/{keyId}/disable
DELETE /api/admin/v1/signing-keys/{pluginId}/{keyId}
POST   /api/admin/v1/signing-keys/{pluginId}/emergency-rotate
```

- `emergency-rotate` 请求体包含 `reason` 枚举；日志只记录枚举，避免附带敏感信息。
- 所有接口由现有 `AdminTokenFilter` 保护。
- 响应使用 `SigningKeyPluginView` / `SigningKeyView`，不包含 `material` 或原始 key set。
- 领域错误新增 `SigningKeyErrors`：`SIGNING_KEY_NOT_FOUND`、`SIGNING_KEY_STATE_CONFLICT`、`SIGNING_KEY_OPERATION_NOT_ALLOWED`、`SIGNING_KEY_INVALID_STATE`。

管理页面：

- `frontend/admin/src/menu.js`：设置分组新增“密钥管理”，路径 `/settings/keys`。
- `frontend/admin/src/router/index.js`：新增 `SigningKeysPage.vue` 路由。
- `frontend/admin/src/views/settings/SigningKeysPage.vue`：按插件展示卡片/表格。
- `frontend/admin/src/api.js`：新增 list/rotate/activate/disable/destroy/emergency 函数。
- 状态标签：`NEXT`（info）、`ACTIVE`（success）、`RETIRED`（warning）、`DISABLED`（info/danger）、`DESTROYED`（danger，历史区）。
- 操作按钮按状态启用；`ACTIVE` 的“停用”禁用并提示先激活另一把或使用紧急轮转。
- 危险操作：
  - 激活：确认后原 `ACTIVE` 转 `RETIRED`；SAML 提示 SP 必须先信任新证书。
  - 停用：说明公钥移除，已签发令牌在到期前仍可能被接受。
  - 销毁：要求输入 `keyId`，说明私钥永久删除。
  - 紧急轮转：要求选择原因，警告旧公钥立即移除、旧令牌可能验签失败。
- 页面展示 `kid`/证书指纹、算法、创建/激活/退役时间、证书到期时间、公钥/证书复制、JWKS/metadata 链接。
- 不展示私钥、原始 key set、实例级凭据。

### D9: 启动、旧格式与回滚

启动行为：

1. 读取 `plugin_state` 状态值。
2. 不存在：生成密钥，构造单 `ACTIVE` key set，`putIfAbsent`；竞争失败方读取获胜值。
3. 已是新 key set：校验版本、状态、唯一 `ACTIVE`、材料可解析；失败则启动失败，不静默换钥。
4. 存在但不是 key set 信封（旧单密钥 JWK 或 `{privateKey, certificate}`）：启动失败，返回归一化错误。本工程未发布，不写迁移代码；开发库删除旧行或重建数据库。

回滚：

- 旧代码不认识新 key set JSON，直接回滚会启动失败或误生成新密钥。回滚前必须从数据库备份恢复 OIDC/SAML 两行旧 `plugin_state` 值，再部署旧代码。
- 生产部署前备份 `plugin_state` 中 `plugin_id IN ('oidc','saml')` 的行。

### D10: 安全与审计

- 私钥只存在于 `plugin_state`，管理 API 与页面只接触 `publicMaterial`。
- 错误消息归一化，不回显密钥、原始 key set、口令。
- 结构化日志示例：

```text
signing-key action=ROTATE pluginId=oidc keyId=AbC result=SUCCESS
signing-key action=EMERGENCY_ROTATE pluginId=saml keyId=New result=SUCCESS reason=PRIVATE_KEY_LEAK
```

- 成功操作 INFO，失败/紧急操作 WARN；日志不包含私钥、JWK 参数、证书私钥或口令。
- 管理端仍是静态 `admin-token`，审计只能记录“管理端操作”，不能定位具体人员；这是现有管理面的限制。

### D11: 测试策略

单元测试：

- key set 状态机：rotate/activate/disable/destroy/emergency 的正常与拒绝路径；唯一 `ACTIVE`；已有 `NEXT` 时拒绝 rotate；`ACTIVE` 禁止直接 disable；非 `DISABLED` 禁止 destroy。
- 旧格式拒绝：OIDC 旧 JWK、SAML 旧 `{privateKey, certificate}` 必须启动失败；缺失状态生成、损坏状态失败。
- CAS 重试：模拟竞争失败后重读成功；持续冲突返回错误。
- OIDC：JWKS 包含 active/next/retired，不包含 disabled/destroyed；`id_token` 的 `kid` 指向 active。
- SAML：metadata 输出多个 `KeyDescriptor`，active 第一；断言使用 active 签名。
- 管理 API：列表、操作、鉴权、私钥不泄露、错误映射。
- 页面：沿用现有管理端手工/组件测试方式，至少覆盖加载、操作确认、401/503。

集成测试：

- 两个密钥服务实例共享同一状态存储，模拟并发轮转/激活。
- OIDC 登录后轮转，旧 `id_token` 仍可用 JWKS 中 `RETIRED` 公钥验签；新 `id_token` 用新 `kid`。
- SAML 登录后轮转，旧断言仍可用 metadata 中 `RETIRED` 证书验签；新断言用新证书。
- 紧急轮转后旧公钥从 JWKS/metadata 消失，新签名可用新公钥验证。

需要更新的现有测试：`OidcSigningKeyManagerTest`、`OidcEndpointTest`、`SamlSigningKeyManagerTest`、`SamlMetadataControllerTest`、`SamlApplicationIntegrationTest`、`MybatisApplicationPluginStateServiceTest`。

## Risks / Trade-offs

- [SAML SP 只支持单签名证书] → 页面警告 + 文档说明；必要时使用维护窗口：先发布新证书、SP 更新、再激活，最后停用旧证书。
- [OIDC 客户端缓存 JWKS] → 两阶段轮转保留 `RETIRED` 公钥；紧急轮转仍可能让缓存旧 JWKS 的客户端短暂接受旧令牌；文档说明，不承诺即时撤销。
- [无状态令牌无法追溯撤销] → UI 明确“停用只阻止新签名”，不声称已签发令牌立即失效。
- [每次签名/发布读取 DB] → key set 小、操作频率低于 RSA 运算；若 JWKS 压力大，后续加短 TTL 缓存并记录传播延迟。
- [`plugin_state` 私钥明文] → 保持现有风险；管理页面不扩大私钥暴露面，但增加操作入口；后续用 KEK/KMS 解决。
- [回滚后旧代码不识别新格式] → 部署前备份 `plugin_state` 两行；回滚恢复旧值，不做双格式兼容。
- [管理令牌无人身份] → 审计只能记录动作与时间，不能记录具体管理员；后续管理端认证增强。
- [key set 体积增长] → 最多 10 个条目，优先清理最旧 `DESTROYED` tombstone；`TEXT` 足够。
- [并发轮转冲突] → CAS + 重试；持续冲突返回明确错误，管理员重试。
- [SAML 自签证书 10 年有效期] → 沿用现有行为；页面展示到期时间，轮转仍由管理员手动触发；后续再做策略配置。

## Migration Plan

1. 开发/部署前备份 `plugin_state` 中 `plugin_id IN ('oidc','saml')` 的行（仅用于回滚）。
2. 部署新代码前，删除旧的 OIDC/SAML `plugin_state` 行或重建开发库；新代码只接受 key set JSON，旧格式会启动失败。
3. 首次启动生成新的单 `ACTIVE` key set；验证 `/application/oidc/jwks` 与 `/application/saml/metadata` 发布新公钥/证书。
4. 打开设置 → 密钥管理，确认 OIDC/SAML 两个签名密钥和 `ACTIVE` 状态。
5. 后续轮转全部走管理 API/页面，不再删除 `plugin_state` 行。
6. 回滚：恢复备份的旧 `plugin_state` 值，再部署旧代码；客户端可能需要重新拉取一次 JWKS/metadata。

## Open Questions

- 目标 SAML SP 是否支持 metadata 中多张签名证书：需要在实际 SP 上验证；若不支持，按维护窗口流程执行，不改变本设计的状态机。
- 是否在后续变更中引入私钥静态加密或 KMS/HSM：本变更保持明文 `plugin_state`，不阻塞页面与轮转能力。
- 是否在后续变更中引入自动轮转/到期提醒：本变更只做手动生命周期操作。
