# Proposal

## Why

密钥与加解密相关代码的方法体流程注释大面积缺失，只能靠类/方法 Javadoc 理解契约，校验顺序、失败不回退、AAD 绑定、缓存竞态、DEK 清零、secret keep/replace/clear 三态等关键判断为什么这样写无从查证。实测 `platform/identity-hub-crypto-{api,impl}` 共 43 文件、4477 行，Javadoc 1297 行而方法体行内 `//` 注释仅 14 处（如 `DefaultSymmetricEncryptionService` 64 行、行内 0 处；`SymmetricKeyRing` 215 行、行内 1 处）；这与 `conventions/代码注释规范.md` §4「密码、密钥、签名、加解密」核心流程必须在关键判断处写行内注释的要求不符。现一次性补齐全部密钥相关代码的流程注释，降低后续维护与联调的理解成本。

## What Changes

- 平台加密层（`platform/identity-hub-crypto-impl`，含 api 契约）：为 symmetric/asymmetric/hybrid/signature 四个子域的 KeyRing 构造与 `resolve`、EnvelopeCodec 编解码、Default*Service 加解密/签名编排、各算法实现（AES-GCM/SM4/ChaCha20-Poly1305、RSA-OAEP、SM2 加解密、RSA-PSS、SM2-SM3 签名）、Properties 与 `CryptoAutoConfiguration` 的非自解释流程补行内流程注释。`CryptoAutoConfiguration` 的单行 `@Bean` 转发与 getter/setter 不补行内注释（已有方法 Javadoc）。
- 签名密钥管理：`plugins/application-plugin-core` 的 `signing/` 状态机与编解码、OIDC/SAML 的 `OidcSigningKeyManager`/`SamlSigningKeyManager`、`apps/identity-hub-admin-web` 的 `SigningKeyAdminService` 仅 spot-check 补漏（这些文件行内注释已达 19–25 处/文件，不重写）。
- 插件配置 secret 合并：`PluginConfigAttributesCodec`（444 行、行内 2 处）与 `PluginConfigSchemaParser`（382 行、行内 3 处）的创建/更新合并、secret keep/replace/clear 三态、字段可见性（`visibleWhen`）重求值与不可见 secret 移除、详情只回状态不回值等流程补注释。
- 直接消费方：`SpCodeCipher` 异常归一、`CryptoTextCipher` 错误转换、`DecryptRequestBodyAdvice` 的大小/Content-Type 校验顺序、`PasswordPlugin` 的信封解密与 traceId 核验段、前端 `frontend/src/utils/loginCrypto.js` 与后端 SM2 C1C3C2 的互通布局说明。
- 注释口径：遵循 `conventions/代码注释规范.md` §4，只写「为什么／约束／失败含义」，不复述代码字面；不改动任何逻辑、签名、信封格式或配置语义。

非目标：不改行为与接口、不新增 spec 要求；不含口令哈希（`PasswordEncoder`）、缓存 HMAC 键处理、测试代码、前端构建产物（`static/frontend/**`）与生成文件。

## Capabilities

### New Capabilities

- 无。本变更为纯注释补齐，不引入新能力。

### Modified Capabilities

- 无。本变更不改变任何 spec 级行为（契约、信封格式、错误语义、轮转与合并规则均不变），故不创建 delta spec，并在 `.openspec.yaml` 声明 `skip_specs: true`。

## Impact

- 受影响代码：`platform/identity-hub-crypto-impl`（及 api 契约注释口径）、`plugins/application-plugin-core` signing 包、`plugins/application-plugin-oidc`、`plugins/application-plugin-saml`、`plugins/authentication-plugin-password`、`apps/identity-hub-admin-web` pluginconfig/settings、`host/identity-hub-sso-impl`（`SpCodeCipher`、`DecryptRequestBodyAdvice`）、`host/identity-hub-dictionary-impl`（`CryptoTextCipher`）、`frontend/src/utils/loginCrypto.js`。仅注释行变更，预计约 70 文件 / 8300 行存量代码中补漏。
- 无 API、无数据库、无配置、无依赖变更；不影响已发布契约与信封格式。
- 验证：`git diff` 应只含注释行增改；各受影响模块 `checkstyle:check` 与既有测试全绿（见 tasks.md）。
