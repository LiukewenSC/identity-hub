# Design

## Context

- `identity-hub-crypto-impl` 已提供 `AsymmetricEncryptionService`：`iha1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>` 信封，内置 `RSA_OAEP_SHA256` 与 `SM2`（`sm2p256v1`、`C1C3C2`、C1 未压缩点 `04` 前缀、PKCS#8 私钥与 X.509 SPKI 公钥 Base64）。密钥按 `identity-hub.crypto.asymmetric.keys.<keyName>` 配置，active 版本加密、按 envelope keyId 解密且不回退 active。
- 当前密码登录：`PasswordForm.vue` 以明文 `credential.type=password`、`values.username/password` 提交到统一端点 `POST /api/bff/v2.0/public/authenticate/{instanceId}/authenticate`；`AuthenticateController` 将通用 `AuthCredential` 交给 `PasswordPlugin`，插件经宿主回调查用户并校验口令。
- `authentication-plugin-spi` 要求宿主认证端点与完成编排不按凭据类型分支，插件只能依赖 `authentication-plugin-core` 与 `identity-hub-core`，不能引用宿主类型；`InlineAuthenticationPlugin` 默认方法目前把 `values.username/password` 转为 `AuthRequest`。
- 现有 Web 基础设施：`CachedBodyFilter` 缓存 JSON 写请求体，`FilterExceptionBridge` 与 `GlobalExceptionHandler` 统一输出 `ApiResult`；`CachedBodyRequestWrapper` 保存原始请求体供参数解析器重复读取。
- 仓库约束：未发布，不留明文凭据兼容；不提交默认私钥；新增/修改行为走 OpenSpec；中文注释与 Checkstyle；前端构建产物入库。

## Goals / Non-Goals

**Goals:**

- 账号密码登录的整个业务 JSON 载荷（`traceId`、`username`、`password`）由浏览器使用服务端 SM2 公钥加密，服务端仅在密码插件认证阶段解密并校验 `traceId` 绑定。
- 提供可复用的 `@DecryptRequestBody` + `RequestBodyAdvice` 注解式整包请求体解密能力，供后续自有 JSON API 使用；本次不将其挂到 `authenticate` 上。
- 与标准协议端点（SAML、OIDC 等）和非密码凭据插件完全隔离，不改变其报文格式与流程。

**Non-Goals:**

- 不做签名/验签、混合加密、KEM/PQC、密钥管理后台或自动生成密钥；不改变现有 `iha1` 信封语义与算法。
- 不加密验证码发送/校验、SAML/OIDC 回调、token、管理端与门户其它请求。
- 不尝试替代 HTTPS；公钥加密只保护应用层请求体，不能防御 XSS 或可篡改前端脚本的主动中间人。

## Decisions

### 1. 密码登录采用凭据级加密，不使用整包注解

- `PasswordForm.vue` 将 `{traceId, username, password}` 序列化为 UTF-8 JSON 后加密成 `iha1.SM2.<keyName>.<keyId>.<base64url(payload)>`，提交：
  ```json
  {
    "traceId": "<原字段，保持接口 DTO 形状>",
    "credential": {
      "type": "password",
      "values": { "encryptedCredential": "iha1.SM2.login-credential.v1.<...>" }
    }
  }
  ```
- 为什么不做整包注解：`authenticate` 是密码与验证码插件共用的统一端点，方法级注解会把验证码校验也强制加密，或迫使宿主按凭据类型分支，违反 `authentication-plugin-spi`。凭据级方案只改密码插件，`AuthenticateController`、完成编排、验证码插件、标准协议端点都不变。
- 保留请求外层 `traceId` 供宿主既有轨迹校验使用；密文内再放一份 `traceId`，密码插件解密后必须与 `AuthTraceView.traceId` 相等，否则按 `INVALID_CREDENTIAL` 拒绝。这样即使旧密文被截获，也不能换到另一条登录轨迹重放。
- 明文凭据（直接提交 `username`/`password` 或明文 JSON）一律拒绝，不做兼容；`InlineAuthenticationPlugin` 的默认凭据适配逻辑不适用于密码插件，`PasswordPlugin` 覆写 `authenticate(AuthCredentialRequest, AuthTraceView)` 走加密凭据路径。

### 2. 密码插件直接依赖统一加密基础契约解密

- `authentication-plugin-password` 增加对 `identity-hub-crypto-api` 的编译依赖（白名单无状态基础契约 api，仅 api、不依赖 `crypto-impl`），由 `PasswordPluginAutoConfiguration` 注入 starter 装配的 `AsymmetricEncryptionService` 与 `ObjectMapper`。
- `PasswordPlugin` 自行调用 `AsymmetricEncryptionService.decryptText("login-credential", envelope)`、解析 `{traceId, username, password}` JSON、映射所有解密/解析失败为 `INVALID_CREDENTIAL`，并校验 `traceId` 与字段完整后再走 `PasswordVerifier`、`LocalAccountLookup`、失败上报与过期判断。
- 不在 `authentication-plugin-core` 新增密码专用回调/模型，也不在 `identity-hub-authentication-impl` 放置解析密码载荷的适配器：密码凭据格式归密码插件所有，`plugin-core` 只保留跨插件的宿主业务回调；宿主侧仅通过 `crypto-api` 契约提供实现 Bean（`crypto-impl` 仍只由 starter 装配）。
- 边界规则同步调整：插件只能依赖 `identity-hub-core`、自身 `*-plugin-core` 与白名单基础契约 api（初期仅 `identity-hub-crypto-api`）；`identity-hub-cache` 是运行时实现，插件继续经 `PluginBootstrap.cacheFor` 使用 scoped cache；`dictionary-api`/`file-api` 等宿主业务域 api 不在此次白名单，需要时走插件自有端口或另行评审。新增 starter ArchUnit 守卫锁定白名单并禁止插件依赖宿主业务域/impl/内核/应用端。
- 为什么不让 `plugin-core` 放通用加解密回调：虽然可避免密码专用词汇，但仍会为单一插件制造宿主回调并让宿主适配器承载解密编排；直接依赖稳定、无状态、零框架的 `crypto-api` 更符合契约方向，也与 `crypto-api` 作为宿主基础安全服务的定位一致。若未来强制“插件零宿主 api”才考虑退回通用 `SecretDecryptor` 端口。

### 3. SM2 与前端实现

- 选定 `SM2`：`RSA_OAEP_SHA256` 在 2048 位下明文上限 190 字节，放不下包含 32 位 `traceId` 与结构字段的完整 JSON；SM2 对载荷长度不敏感且后端已有实现与测试。
- 前端在 `frontend/package.json` 引入轻量 SM2 JS 库（优先 `sm-crypto`，锁定版本）并封装 `frontend/src/utils/loginCrypto.js`：
  - 从公钥端点响应取 X.509 SPKI DER Base64，解析出未压缩 EC 公钥点（`04 || X || Y`，130 位十六进制）；
  - `sm2.doEncrypt(jsonText, publicKeyHex, 1)`（`cipherMode=1`，C1C3C2，载荷 C1 保留 `04` 前缀）；
  - 将密文字节做无填充 Base64URL，拼装 `iha1.SM2.<keyName>.<keyId>.<payload>`。
- 需用固定测试向量验证 `sm-crypto` 输出可被后端 `Sm2EncryptionAlgorithm` 解密（含 `04` 前缀与 C1C3C2 布局）；若互通不通过，则在保持同一信封格式前提下更换 SM2 JS 实现，不改后端契约。
- 加密失败或公钥获取失败时，密码表单阻止提交并显示通用登录失败提示，不降级为明文，不回显密文。

### 4. 公钥导出与端点的边界

- 在 `identity-hub-crypto-api` 新增只读公钥查询契约（如 `AsymmetricPublicKeyService` + `ActivePublicKey(keyName, keyId, algorithm, publicKey)`），实现复用 `AsymmetricKeyRing`：先按既有校验解析 active 版本密钥对，再返回配置中的 SPKI DER Base64 公钥与元数据；绝不返回私钥，缺失/非法密钥抛归一化 `CryptoException`。
- 不修改 `SymmetricEncryptionService`/`HybridEncryptionService`，也不改变 `AsymmetricEncryptionService.encryptText/decryptText` 语义；新增公钥查询服务与 `DefaultAsymmetricEncryptionService` 共享同一 `AsymmetricKeyRing`，自动配置中注册。
- 公开端点：`GET /api/open/v2.0/public/login/credential-key`（置于 `LoginAuthController` 或独立登录控制器，返回 `ApiResult<LoginCredentialKeyResp>`，字段 `keyName`、`keyId`、`algorithm`、`publicKey`）。公钥公开、不可缓存过久（响应 `Cache-Control: no-store` 或等价短缓存），前端在密码表单加载/提交前实时获取，轮转期间后端保留旧版本私钥；密钥不可用时返回归一化错误，前端按登录失败处理。

### 5. 密钥配置与本地开发现状

- 复用既有非对称配置，逻辑密钥名 `login-credential`：
  ```yaml
  identity-hub.crypto.asymmetric.keys.login-credential:
    algorithm: SM2
    active-key-id: login-v1
    required: false   # 基线 application.yml；application-prod.yml 设为 true
    materials:
      login-v1:
        private-key: ${IDENTITY_HUB_CRYPTO_ASYMMETRIC_LOGIN_CREDENTIAL_V1_PRIVATE_KEY:}
        public-key: ${IDENTITY_HUB_CRYPTO_ASYMMETRIC_LOGIN_CREDENTIAL_V1_PUBLIC_KEY:}
  ```
- 基线 `required: false` 保证未配置密钥时应用仍可启动（密码登录密钥缺失时失败关闭）；生产 profile 配 `required: true`，私钥缺失即启动失败，禁止默认私钥入库。
- 提供本地密钥生成脚本（如 `scripts/generate-login-credential-key.sh`，调用 `openssl` 生成 SM2 密钥并输出 PKCS#8/SPKI Base64 及环境变量片段，写入被忽略的本地配置或提示导出）；同步更新 `docs/统一加密服务.md`、sample 说明与 README。测试用测试内生成的 SM2 密钥对，不共享生产材料。

### 6. 通用 `@DecryptRequestBody` + `RequestBodyAdvice`

- 在 `identity-hub-sso-impl` 的 `kernel/web` 包新增注解 `@DecryptRequestBody`（属性 `keyName`，必填或设计默认 `login-credential`）与 `RequestBodyAdvice` 实现，使用 `RequestBodyAdviceAdapter` + `@RestControllerAdvice`/自动配置注册：
  - `supports` 仅在方法（或其参数）带注解且目标为 `@RequestBody` 时返回 true；
  - `beforeBodyRead` 读取原始请求体（限制大小，例如 64 KiB）、校验为单个 `iha1` 信封文本，调用 `AsymmetricEncryptionService.decryptText(keyName, envelope)`，返回携带解密字节与原请求头的 `HttpInputMessage`；Content-Type 需为 `application/json` 以便 Jackson 被选中，解密后 JSON 由现有 Jackson 反序列化为原 DTO；
  - 明文/非法信封/密钥不匹配直接抛 `CryptoException` 交 `GlobalExceptionHandler` 返回统一 `ApiResult`，不调用控制器；不回退明文字段解析，不记录密文/明文。
- 该能力当前不在 `AuthenticateController` 上标注（密码登录走凭据级方案）；未标注端点完全不受影响，标准协议端点零改动。若将来有整包加密端点，再在方法上添加注解。
- 请求体解析失败（解密出的非法 JSON）由 MVC 参数绑定拒绝；如现有 `GlobalExceptionHandler` 未将 `HttpMessageNotReadableException` 归一为 400，则补充处理避免落入 500。测试用测试 Controller + MockMvc 覆盖注解生效、未标注不受影响、明文拒绝、密钥不匹配与篡改失败。

### 7. 前端与脚本改造

- `frontend/src/api/login.js` 新增 `fetchLoginCredentialKey()`；`PasswordForm.vue` 在加载或提交前获取公钥，调用 `loginCrypto.js` 构造信封提交；`VerificationCodeForm.vue` 与现有验证码流程保持不变。
- `scripts/saml-application-live-e2e.ps1`、`relation/script/verify_roles.py` 等密码登录调用方改为获取公钥并用外部 SM2 工具/Node 辅助脚本加密（不在脚本中手写密码算法），同步更新 `docs/登录流程完全指南.md`、`docs/统一加密服务.md`、`docs/开发与运维参考.md` 与示例配置说明。
- 前端改动后执行 `npm run build` 更新 `host/identity-hub-sso-impl/src/main/resources/static/frontend/login` 构建产物，不手改产物文件。

## Risks / Trade-offs

- **前端 SM2 库互通差异**（C1C3C2 顺序、`04` 前缀、公钥编码、Base64URL 填充）→ 固定测试向量 + 前后端联合互通测试，并使用真实浏览器/脚本验证；不通过则替换前端库但不改信封契约。
- **公钥端点被缓存导致轮转瞬间失败** → 响应禁用长缓存、前端每次表单加载获取；轮转保留旧版本私钥，确认旧密文不再需要后再删除。
- **密码登录失败路径变化**：解密失败在密码插件内映射为 `INVALID_CREDENTIAL`，不触发原有账号查找/失败计数（与用户不存在同类失败）；需在测试中确认错误码与审计一致，不泄露解密细节。
- **插件依赖边界放宽**：白名单允许插件直接依赖 `identity-hub-crypto-api`，插件整组搬出时需要一并提供该契约与 `identity-hub-core`；通过白名单规格与 starter ArchUnit 守卫防止其余宿主 api/impl 渗透，业务域能力仍走 `plugin-core` 回调。
- **未配置密钥导致登录不可用**：基线 `required=false` 不影响启动，但密码登录会失败关闭；通过文档、sample 生成脚本与启动自检提示降低运维风险，生产 `required=true` 提前阻断。
- **RequestBodyAdvice 与现有缓存过滤器的交互**：`CachedBodyFilter` 已缓存原始密文，advice 解密后只替换传给参数解析的 `HttpInputMessage`；如果未来标注方法又手工读取 `CachedBodyRequestWrapper.getCachedBody()` 会拿到密文，需在设计使用约定/测试中避免。
- **脚本兼容性**：Python/PowerShell 没有内置 SM2，需要引入 Node 辅助工具或第三方库；会增加脚本运行前置依赖，更新对应 README。
- **安全边界**：应用层加密无法防御 XSS 与可篡改前端脚本，仍需 HTTPS、CSP 与同源公钥下发；公钥接口仅暴露公钥，不构成认证。

## Migration Plan

1. 先落密钥配置占位与公钥查询契约/端点，确认未标注端点行为不变；为测试与本地生成提供 SM2 密钥材料机制。
2. 后端完成密码插件直接依赖 `identity-hub-crypto-api` 的解密、`traceId` 绑定与错误映射，更新插件依赖白名单规格/守卫和单元/集成测试（明文凭据测试改为断言拒绝）。
3. 前端引入 SM2 helper、密码表单加密提交并重建登录静态资源；同步更新登录 E2E 脚本与文档。
4. 通用 `@DecryptRequestBody` + `RequestBodyAdvice` 作为独立基础设施落地并仅由测试端点验证，不修改 `authenticate`。
5. 发布无向后兼容：后端与前端静态产物需一起部署；回滚时同时回退两者。密钥轮转按新增版本、保留旧版本、切 `active-key-id`、确认旧密文过期后移除旧版本的流程执行。

## Open Questions

无阻塞性开放问题；前端 SM2 库最终版本与脚本所用外部加密工具在实现验证阶段锁定，不改变本设计的契约与任务拆分。
