# Proposal

## Why

统一加密服务已有对称、非对称与混合加密能力，但明确不包含签名/验签；浏览器前端无法安全持有签名私钥，自有系统间（尤其是未来微服务之间）的接口完整性、来源认证与不可抵赖需要一套独立的应用层签名能力。外部系统各自协议不同、通常不会遵循本系统信封格式，因此先建立自有系统可控制的密码能力内核，外部协议互通留作边界适配，不污染核心契约与密钥模型。

## What Changes

- 新增独立签名/验签契约 `SignatureService`（`signText(keyName, text)` / `verifyText(keyName, text, signature)`），与加解密服务平行，不复用对称/非对称/混合服务、算法 SPI 或密钥环。
- 新增独立签名信封 `ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>`：签名使用 active 版本私钥，验签校验调用方 `keyName` 与信封一致、算法与配置一致，并严格按信封 `keyId` 取对应公钥，不回退 active；信封头随原文一起参与签名输入做域分离与绑定。
- 新增独立签名配置前缀 `identity-hub.crypto.signature.keys.<keyName>`：每版本 `public-key` 必填（X.509 SPKI DER Base64），`private-key` 可选（PKCS#8 DER Base64，仅本服务签名需要）；支持纯验签公钥配置、多版本保留与轮转；同时配置公私钥时校验匹配，RSA 最低 2048 位，SM2 必须 `sm2p256v1`；`required=true` 启动校验，`required=false` 首次使用失败关闭。
- 首批内置两种签名算法：
  - `RSA_PSS_SHA256`：JDK 原生 JCA `RSASSA-PSS`，SHA-256 + MGF1-SHA-256 + 固定 32 字节 salt，RSA ≥ 2048 位。
  - `SM2_SM3`：BouncyCastle 轻量 API `SM2Signer`，曲线 `sm2p256v1`，SM3 摘要，ASN.1 DER `(r, s)` 签名编码，固定标准默认用户 ID `1234567812345678`。
- 新增归一化错误 `CRYPTO_SIGN_FAILED`、`CRYPTO_SIGNATURE_INVALID`；信封格式、算法不支持、密钥不可用/非法与配置非法复用现有错误语义；错误与日志不得包含私钥、待签原文或签名值。
- 签名密钥命名空间与用途独立：不复用 `identity-hub.crypto.asymmetric.keys.*` 等加解密密钥，也不复用 OIDC/SAML 插件全局签名密钥管理（`signing-key-management`）。
- 不预置逻辑密钥与调用方：`application.yml` / `application-prod.yml` 不新增签名密钥条目，不提交任何默认私钥；文档提供密钥生成与配置示例。
- 不实现：前端浏览器持私钥验签、外部协议适配（HTTP/MQ 规范化签名原文、防重放、时间戳/nonce）、mTLS、KMS、密钥自动生成/管理后台、其他算法（RSASSA-PKCS1-v1_5、ECDSA、Ed25519）、业务调用方接入；不改变既有 `ihc1` / `iha1` / `ihh1` 信封、配置与行为。

## Capabilities

### New Capabilities

- `asymmetric-signature`: 定义宿主独立签名/验签服务契约、`ihs1` 签名信封与头绑定、签名密钥配置与多版本轮转（支持纯验签公钥）、`RSA_PSS_SHA256` 与 `SM2_SM3` 两种内置算法、失败关闭与敏感信息保护，并明确与加密能力、插件协议签名及外部互通的边界。

### Modified Capabilities

无。

## Impact

- API：`host/identity-hub-crypto-api` 新增 `SignatureService` 契约与 `CryptoErrors` 中签名相关归一化错误；现有 `SymmetricEncryptionService`、`AsymmetricEncryptionService`、`HybridEncryptionService` 不变。
- 实现：`host/identity-hub-crypto-impl` 新增 `internal.signature`（配置属性、密钥环、信封编解码、默认服务、算法 SPI/注册表）及 `internal.signature.algorithm.{rsa,sm2}`；`CryptoAutoConfiguration` 注册签名算法提供者与 `SignatureService`；补充 ArchUnit 边界规则。BouncyCastle `bcprov-jdk18on:1.86` 已在依赖中，不新增依赖。
- 配置：新增 `identity-hub.crypto.signature.keys.<keyName>` 绑定前缀与 `SignatureKeyProperties`；starter 配置不新增默认密钥条目。
- 文档与规格：新增 `openspec/specs/asymmetric-signature/spec.md`；更新 `docs/统一加密服务.md`、`host/identity-hub-crypto-impl/README.md`、`README.md`、`docs/开发与运维参考.md` 中必要的加密服务说明。
- 数据：无数据库表结构变化，无存量数据或密文迁移。
- 非目标：浏览器端验签、微服务间 HTTP/MQ 签名协议与防重放、外部标准格式互通适配、密钥管理与 KMS、业务调用方接入。
