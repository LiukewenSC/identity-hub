# Design

## Context

见 `proposal.md` 的 Why 与 `specs/asymmetric-signature/spec.md` 的行为契约。当前实现状态：

- `crypto-api` 已有 `SymmetricEncryptionService`、`AsymmetricEncryptionService`、`HybridEncryptionService`，共享 `CryptoException` / `CryptoErrors`（7 类错误码），但 `CryptoErrors` 尚无签名相关错误定义。
- `crypto-impl` 已按 `internal.symmetric`、`internal.asymmetric`、`internal.hybrid` 分族隔离，共享仅 `internal.common.CryptoTokenFormat`；`CryptoAutoConfiguration` 负责全部默认服务的条件装配；`CryptoArchitectureTest` 强制 api 无框架依赖、common 不依赖算法族、对称与非对称互不依赖。
- `crypto-impl` 已依赖 `bcprov-jdk18on:1.86`，SM2 加解密使用其轻量 API；不需要新增依赖。
- 现有 `asymmetric-encryption` 规格明确不包含签名/验签；`signing-key-management` 属于 OIDC/SAML 协议插件的持久化全局签名密钥管理，不适用于本能力。
- 项目未发布，不保留旧接口/旧配置别名；所有变更需满足中文注释、Checkstyle、ArchUnit 与 `mvn verify` 前置约束。

## Goals / Non-Goals

**Goals:**

- 新增与现有加密服务平行的独立签名契约 `SignatureService`、`ihs1` 签名信封、签名密钥配置/密钥环与算法 SPI。
- 内置 `RSA_PSS_SHA256`（JDK 原生 JCA）与 `SM2_SM3`（BouncyCastle 轻量 API），支持多版本密钥、纯验签公钥配置、`required` 启动校验与失败关闭。
- 信封头与原文共同参与签名输入，保持与现有信封一致的自描述、逻辑密钥隔离与轮转语义。
- 不改动既有 `ihc1` / `iha1` / `ihh1` 信封、密钥配置、调用方与插件签名密钥链路。

**Non-Goals:**

- 不实现前端浏览器持私钥签名、第三方标准签名协议适配、HTTP/MQ 签名原文规范化、时间戳/nonce 防重放或 mTLS。
- 不实现 `RSASSA-PKCS1-v1_5`、ECDSA、Ed25519、KEM/PQC、密钥自动生成、KMS 或管理后台。
- 不复用或抽象通用 KeyRing/Envelope 基类；`internal.common` 只保留纯文本格式工具。
- 不迁移业务调用方，不增加 HTTP 接口、数据库表或 starter 默认密钥配置。

## Decisions

### 1. 契约、错误码与包结构

- `crypto-api` 在 `com.cu.identityhub.host.crypto` 新增 `SignatureService`：
  - `String signText(String keyName, String plaintext)`：使用逻辑密钥 active 版本私钥签署 UTF-8 文本，返回 `ihs1` 信封；明文为 null/空抛 `SIGN_FAILED`。
  - `void verifyText(String keyName, String plaintext, String signature)`：校验调用方 keyName 与信封一致、算法与配置一致，按信封 keyId 取公钥验签；失败抛归一化 `CryptoException`（不返回 boolean，避免调用方漏判）。
  - Javadoc 明确本服务只做自有系统非对称签名/验签，不含混合加密、KEM、防重放与外部协议互通。
- `CryptoErrors` 新增：
  - `SIGN_FAILED`（`CRYPTO_SIGN_FAILED`）：空文本或签名运算失败。
  - `SIGNATURE_INVALID`（`CRYPTO_SIGNATURE_INVALID`）：验签不通过、签名值格式/长度非法或验签运算失败；统一文案，不泄露原文、签名或密钥细节。
  - 复用 `KEY_UNAVAILABLE`、`KEY_INVALID`、`ALGORITHM_UNSUPPORTED`、`ENVELOPE_INVALID`、`CONFIG_INVALID`。
- `crypto-impl` 新增：
  ```text
  internal.signature/
    SignatureKeyProperties          @ConfigurationProperties("identity-hub.crypto.signature")
    SignatureKeyRing                签名密钥材料解析缓存、required 校验、active/版本查找
    SignatureEnvelopeCodec          ihs1 信封编解码、头拼接与签名输入帧构造
    DefaultSignatureService
    algorithm/
      SignatureAlgorithmProvider    签名验签 SPI
      SignatureAlgorithmRegistry    算法标识注册与分发
      SignatureKeyMaterial          算法解析后的公私钥载体（私钥可空）
      rsa/RsaPssSha256SignatureAlgorithm
      sm2/Sm2Sm3SignatureAlgorithm
  ```
- `CryptoAutoConfiguration` 同时启用 `SignatureKeyProperties`，注册 `RsaPssSha256SignatureAlgorithm`、`Sm2Sm3SignatureAlgorithm`（`@ConditionalOnMissingBean` 具体类型）、`SignatureAlgorithmRegistry`、`SignatureKeyRing` 与 `SignatureService`（`@ConditionalOnMissingBean` 对应类型），与现有服务并列；自定义 Bean 可替换默认实现或追加算法提供者。
- `CryptoArchitectureTest` 增加隔离规则：`internal.signature..` 不得依赖 `internal.symmetric..`、`internal.asymmetric..`、`internal.hybrid..`；反向同样禁止；api 仍不得依赖框架/BouncyCastle/internal。

理由：与现有加密能力保持完全平行的模块心智模型，可独立替换/扩展；不复用加密密钥环，因为纯验签允许仅公钥且签名密钥用途必须与加解密分离；不为当前两个算法强行抽象通用基类。

### 2. `ihs1` 信封与签名输入

- 信封格式：`ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>`，五段、`.` 分隔，复用 `CryptoTokenFormat` 的令牌字符集（`[A-Za-z0-9_-]{1,64}`）与无填充 Base64URL；载荷最小 1 字节；独立版本标识 `ihs1` 与独立编解码器，不复用加密信封解析语义。
- 签名输入帧（signing input）：
  ```text
  headerBytes = UTF-8("ihs1.<algorithm>.<keyName>.<keyId>")
  signedBytes = headerBytes || 0x00 || UTF-8(plaintext)
  ```
  信封头令牌不含 NUL，`0x00` 分隔无歧义；头参与签名可显式绑定算法、逻辑密钥与版本，形成域分离，防止同密钥跨用途或跨信封头替换。验签从解析后的信封重建 `headerBytes`，校验调用方 keyName 与信封一致后再构造相同 `signedBytes`。
- 验签流程：解析信封 → 校验版本/段数/令牌/Base64URL → 校验调用方 keyName == 信封 keyName（否则 `ENVELOPE_INVALID`）→ `SignatureKeyRing.verifyKey(keyName, keyId, algorithm)` 校验逻辑密钥存在、算法与配置一致（否则 `ALGORITHM_UNSUPPORTED`）、版本存在且公钥可用（否则 `KEY_UNAVAILABLE`）→ 注册表取 provider → 验签，失败统一 `SIGNATURE_INVALID`。严格不回退 active 或其它版本/密钥。
- 签名流程：校验明文非空（否则 `SIGN_FAILED`）→ `SignatureKeyRing.signingKey(keyName)` 要求 `active-key-id` 存在且该版本有私钥（否则 `KEY_UNAVAILABLE`）→ 用该版本算法生成信封头与 `signedBytes` → provider 签名 → `SignatureEnvelopeCodec.encode`；不感知调用方提供的 keyName 之外的任何密钥材料。
- 签名信封头不单独作为算法 AAD（签名算法无 AAD 参数），而是通过 `signedBytes` 中的 `headerBytes` 实现等价绑定；篡改信封头会改变重建的 `signedBytes` 或配置校验失败，导致验签失败。

### 3. 密钥配置、材料与角色模型

- `SignatureKeyProperties` 绑定 `identity-hub.crypto.signature`，结构：
  ```yaml
  identity-hub:
    crypto:
      signature:
        keys:
          <keyName>:
            algorithm: RSA_PSS_SHA256      # 或 SM2_SM3
            active-key-id: <keyId>         # 可选；仅签名需要
            required: false
            materials:
              <keyId>:
                public-key: <X.509 SPKI DER Base64>   # 必填
                private-key: <PKCS#8 DER Base64>      # 可选；仅签名需要
  ```
- 校验规则：
  - `keyName`、`algorithm`、各 `keyId` 必须满足 `CryptoTokenFormat.isValidToken`；`algorithm` 必须为已注册标识；不合法抛 `CONFIG_INVALID` 阻断启动。
  - `materials` 中每个版本 `public-key` 必填；`private-key` 可空。两端均为标准 Base64（非 URL 变体），分别按 X.509 SPKI DER 与 PKCS#8 DER 解析；空公钥/非法 Base64/非法 DER/公私钥不匹配/算法不匹配/强度不足均报 `KEY_INVALID`。
  - `active-key-id` 可省略；一旦配置必须是合法 token 且命中 `materials` 中存在非空合法私钥的版本，否则启动/首次使用失败关闭（无 active 时不允许签名）。
  - `required=true`：构造密钥环时校验全部已声明版本材料（公钥可解析且符合算法、若配置私钥则可解析且与公钥匹配）；若配置 active 还要求其具备合法私钥。任一非法阻断启动。`required=false`：允许缺失，首次签名/验签时按需解析并失败关闭。
  - 解析结果只缓存在 `SignatureKeyRing` 内部（按 `(keyName, keyId)`，含 `SignatureKeyMaterial`），不暴露私钥材料或输出日志；属性类不输出密钥材料到 `toString`。
- 角色语义：同一 `keyName` 一个算法（多版本不换算法）；纯验签配置只配公钥、不配 `active-key-id`，可正常启动和验签但签名报 `KEY_UNAVAILABLE`；签名配置 active 版本必须有私钥。轮转：新增版本公私钥并切换 active，验签方保留旧版本公钥，宽限期后移除旧公钥；删除版本后旧签名 `KEY_UNAVAILABLE`，不回退。
- 配置与加密配置完全独立：`identity-hub.crypto.signature` 不复用 `identity-hub.crypto.symmetric` / `asymmetric` / `hybrid` 的密钥、缓存与密钥环；文档明确签名密钥对不得与加解密密钥对或插件协议签名密钥共用。不预置任何逻辑密钥到 `application*.yml`，文档提供 `openssl` 生成命令（RSA 2048+、SM2 曲线）与轮转步骤。

### 4. 算法 SPI 与两种实现

- `SignatureAlgorithmProvider` SPI（不感知信封字符串、逻辑密钥名与配置）：
  ```text
  algorithmId()                                        -> 算法标识
  parseKeyMaterial(privateDerOrNull, publicDer)        -> SignatureKeyMaterial（校验公钥、可选私钥及匹配/强度/曲线）
  sign(keyMaterial, signedBytes)                       -> 签名字节（要求私钥存在）
  verify(keyMaterial, signedBytes, signatureBytes)     -> void，失败抛 SIGNATURE_INVALID
  ```
  provider 对私钥、原文、签名与底层异常保持静默，错误只用固定安全 detail；`SignatureAlgorithmRegistry` 与现有注册表同构：构造时校验非空、标识合法且不重复，未知标识报 `ALGORITHM_UNSUPPORTED`。
- `RSA_PSS_SHA256`：
  - JCA `KeyFactory.getInstance("RSA")` 解析公钥（必需）与私钥（可选）；RSA 模长必须 ≥ 2048 位；两者同时提供时用 `RSAPrivateCrtKey` 的模数/公钥指数与 `RSAPublicKey` 比对匹配；非 RSA 材料（如 SM2 密钥）报 `KEY_INVALID`。
  - 使用 `Signature.getInstance("RSASSA-PSS")`，显式 `PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1)`；签名随机 salt 由 JCA 提供；验签使用相同参数，签名长度必须等于模数字节数（否则 `SIGNATURE_INVALID`）。`InitSign/initVerify` 异常归一化为 `SIGN_FAILED` / `SIGNATURE_INVALID`。
- `SM2_SM3`：
  - 使用 BouncyCastle 轻量 API `PrivateKeyFactory` / `PublicKeyFactory` 解析 PKCS#8 / SPKI DER；校验 `ECPrivateKeyParameters` / `ECPublicKeyParameters`、曲线域为 `sm2p256v1`；私钥标量范围合法；同时有私钥时以 `Q = [d]G` 校验与公钥点一致；不注册全局 JCA provider。
  - 使用 `SM2Signer(StandardDSAEncoding.INSTANCE)`，签名编码为 ASN.1 DER `(r, s)`；签名与验签都通过 `ParametersWithID` 使用固定标准默认用户 ID `1234567812345678` 的 UTF-8/ASCII 字节；签名使用 `ParametersWithRandom` + `SecureRandom`；`InvalidCipherTextException`/编码异常/校验失败归一化为 `SIGNATURE_INVALID`。SM2 密钥材料与现有 SM2 加解密密钥格式一致，但属于独立密钥配置，不复用其密钥环。
- 算法常量与文档保持一致：RSA ≥ 2048 位、PSS salt 32 字节、SM2 id 字符串、SM2 DER 编码；两种算法每次签名随机化，同一原文重复签名不同。

### 5. 与协议接入层及外部系统的边界

- 核心只接受调用方传入的待签文本并产出/验证自描述信封；HTTP 的 method/path/header/body、MQ 的 topic/消息属性等“签什么”，以及时间戳窗口、nonce 防重放、调用身份映射、错误码到 HTTP 响应映射，均由未来接入层或适配器负责。
- 外部系统若使用标准签名格式（如 JWS、HTTP Signature、自有 header、不同 SM2 用户 ID 或 RSA PKCS1v1.5），不改变本签名服务信封与算法语义；届时新增独立适配层、算法提供者或导入/导出工具，作为后续 OpenSpec 变更处理。
- 不建设密钥分发基础设施；微服务间共享公钥先通过部署配置/环境变量，后续如规模扩大再评估 JWKS/配置中心分发，核心密钥配置结构可被外部分发源填充。

### 6. 错误语义、文档与测试覆盖

- 新错误统一归一化：`verifyText` 任何验签不通过（篡改、错误密钥、错误原文、签名格式坏）返回 `SIGNATURE_INVALID`；信封结构/版本/字段/Base64URL 非法返回 `ENVELOPE_INVALID`；信封 keyName 与调用方不一致返回 `ENVELOPE_INVALID`；算法与配置不一致或未注册返回 `ALGORITHM_UNSUPPORTED`；密钥/版本缺失返回 `KEY_UNAVAILABLE`；材料非法返回 `KEY_INVALID`；配置结构/启动校验失败返回 `CONFIG_INVALID`（材料错误可按现有风格返回 `KEY_INVALID`）。错误 detail 只含固定英文短语，不含密钥、原文或签名值。
- 更新文档：`docs/统一加密服务.md` 新增签名章节（能力边界、`ihs1` 信封与签名输入帧、配置示例、密钥生成/轮转、纯验签公钥用法、算法参数、错误语义、与外部协议适配边界）；`host/identity-hub-crypto-impl/README.md` 补充 `internal.signature` 目录/流程/SPI 扩展；`README.md` 与 `docs/开发与运维参考.md` 同步能力概述与依赖说明；明确不在 `application*.yml` 预置签名密钥。
- 测试：新增 `SignatureEnvelopeCodecTest`、`SignatureKeyRingTest`、`RsaPssSha256SignatureAlgorithmTest`、`Sm2Sm3SignatureAlgorithmTest`、`DefaultSignatureServiceTest`，扩展 `CryptoAutoConfigurationTest` 与 `CryptoArchitectureTest`（含隔离、自定义 provider/替换服务、required 启动失败、纯验签配置、轮转、纯验签无 active 拒绝签名、头篡改、签名载荷/原文/版本/算法/keyName 篡改失败、空文本拒绝、重复签名不同、脱敏断言）。

## Risks / Trade-offs

- **[固定 RSA-PSS salt=32 与 SM2 默认用户 ID]** → 本能力定位自有系统内部协议，固定参数换取确定性和简洁配置；未来外部系统约定不同 salt 或 SM2 ID 时新增算法标识/适配器，不修改既有语义。
- **[签名信封头通过拼接原文绑定，而非算法原生 AAD]** → 用 `header || 0x00 || text` 显式构造签名输入并固定格式测试；所有 provider 只接收最终 `signedBytes`，避免各实现拼接不一致；文档说明该帧格式。
- **[纯验签配置与签名配置共用 keyName 模型]** → `active-key-id` 可选、签名前强制存在且带私钥，启动时对 `required=true` 校验全部公钥材料；避免为纯验签强塞无用 active，同时保留轮转期间多版本并行验签。
- **[微服务调用量与验签成本]** → 只对文本做纯密码原语，不做请求级缓存/限流；接入层负责限制请求体大小、失败速限与协议防重放；RSA-2048 验签成本在可接受范围，必要时可切 SM2 或更高性能方案。
- **[签名密钥与加密密钥复用风险]** → 用独立配置前缀与密钥环从结构上隔离，并在文档/评审中明确同一密钥对不得跨用途复用；代码不跨配置读取密钥。
- **[基于预置能力目前无业务调用方]** → 不预置逻辑密钥、不增加 starter 默认配置；空配置下自动装配不阻断启动，后续微服务接入时再配置密钥与接入层。
- **[签名只证明持有私钥，不解决浏览器/终端信任或防重放]** → 明确不做前端浏览器验签，微服务协议层必须补齐时间戳/nonce/规范化与传输层安全；本能力不承诺替代 mTLS 或会话鉴权。

## Migration Plan

1. 在 `crypto-api` 新增 `SignatureService` 与签名错误码；在 `crypto-impl` 新增 `internal.signature`（配置、信封、密钥环、服务、算法 SPI/注册表与 RSA/SM2 实现），更新 `CryptoAutoConfiguration` 与 `CryptoArchitectureTest`。
2. 补充单元/自动装配/隔离测试与注释校验；运行 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`、`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check`，并按环境条件运行 `mvn -q verify`（DB 测试需按 AGENTS 准备 MySQL 前置，不可用则记录未执行项）。
3. 更新文档与 `openspec` 规格，确认既有 `ihc1`/`iha1`/`ihh1` 测试与行为不变；启动配置不新增签名密钥条目。
4. 无数据库结构与存量数据迁移；回滚即整体回退本次代码/文档，不影响既有加密密文、加解密契约与插件签名密钥管理。实现验证完成后归档变更并同步 `asymmetric-signature` 到主规格。

## Open Questions

- 未来微服务数量增多后公钥如何分发（共享配置、配置中心或 JWKS-like 端点）暂不决定，属部署/接入层问题，不影响本次 `SignatureKeyProperties` 结构。
- 外部第三方若要求 `RSASSA-PKCS1-v1_5`、ECDSA、自定义 SM2 用户 ID、JWS 或 HTTP Signature，需在有真实对接对象时单独开变更评估适配方式；本次不预先实现。
