# Proposal

## Why

统一加密服务已具备对称认证加密（`SymmetricEncryptionService`、`ihc1`）与纯公钥块加解密（`AsymmetricEncryptionService`、`iha1`），但纯非对称算法受单块明文长度限制（RSA-OAEP 2048 位仅 190 字节，SM2 也属纯块能力），无法处理任意长度文本。当前没有具体业务调用方，先按此前设计预留的边界补齐混合加密能力：复用现有非对称密钥对封装一次性数据密钥（DEK），复用现有对称 AEAD 加密正文，不新增密钥类型，不改变既有 `ihc1`/`iha1` 语义。

## What Changes

- 新增混合文本加解密契约 `HybridEncryptionService`（`encryptText(keyName, plaintext)` / `decryptText(keyName, ciphertext)`），实现放在独立 `internal.hybrid` 包，同时复用非对称与对称两侧 provider 原语，保持 `internal.symmetric` 与 `internal.asymmetric` 互不依赖。
- 新增独立混合信封 `ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<base64url(payload)>`，载荷布局为 `2 字节大端 wrappedLen || wrappedDEK || IV || ciphertext || tag`；信封版本与 `iha1`/`ihc1` 分离，未知版本、未知算法、篡改或密钥不匹配一律失败关闭。
- 混合加密复用 `identity-hub.crypto.asymmetric.keys.<keyName>` 的非对称密钥对配置与多版本轮转语义：加密使用 active 版本公钥，解密严格按信封 `keyId` 取保留版本私钥，不回退 active；每次加密用 `SecureRandom` 生成一次性 DEK，长度按内容算法要求，DEK 不进入配置、不落库、不缓存，用完尽力清零。
- 新增可选配置 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm`，默认 `AES_256_GCM`，可选任意已注册对称认证加密算法（`AES_256_GCM`、`AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305`）；该配置只决定加密所用内容算法，解密按信封 `contentAlgorithm` 选择已注册 provider，使切换内容算法后旧密文仍可解密。
- 信封头与 `wrappedDEK` 参与内容 AEAD 的 AAD，RSA 封装额外以信封头作为 OAEP label；SM2 无 AAD 参数，由内容 AAD 承担信封头绑定；解封后校验 DEK 长度与内容算法要求一致。
- 不新增密钥类型、密钥材料或对称密钥环配置；不预置任何逻辑密钥或默认私钥；不实现仅公钥模式、外部系统互通格式、ECIES/HPKE、ML-KEM/PQC、签名/验签或 KMS。
- 不改变既有对称服务、非对称服务、`ihc1`/`iha1` 信封、算法实现与密钥轮转行为。

## Capabilities

### New Capabilities

- `hybrid-encryption`: 定义混合文本加解密服务契约、独立 `ihh1` 信封与载荷布局、复用非对称密钥对与多版本轮转、一次性 DEK 与内容算法配置、信封头完整性绑定、失败关闭与敏感信息保护。

### Modified Capabilities

无。

## Impact

- API：`host/identity-hub-crypto-api` 新增 `HybridEncryptionService` 契约，复用现有 `CryptoException` 与 `CryptoErrors`；现有契约不变。
- 实现：`host/identity-hub-crypto-impl` 新增 `internal.hybrid`（混合信封编解码器、混合配置属性、默认混合服务）；两侧算法注册表/密钥环抽取为模块内共享组件供默认非对称服务与混合服务复用；`CryptoAutoConfiguration` 注册 `HybridEncryptionService` 与相关配置属性；`CryptoArchitectureTest` 补充混合包边界规则。
- 配置：新增可选绑定前缀 `identity-hub.crypto.hybrid.keys.<keyName>`（仅 `content-algorithm`，可选，缺省 `AES_256_GCM`）；starter 的 `application.yml` / `application-prod.yml` 不新增逻辑密钥或默认密钥材料。
- 文档与规格：新增 `openspec/specs/hybrid-encryption/spec.md`；更新 `docs/统一加密服务.md`、`host/identity-hub-crypto-impl/README.md`、`README.md` 及必要的运维参考说明。
- 数据：无数据库表结构变化，无存量密文迁移，无前端变化，不新增依赖。
- 非目标：业务调用方接入、仅公钥配置模式、外部工具互通格式、ECIES/ECDH+HKDF/HPKE、ML-KEM/PQC、签名/验签、KEM、KMS 或密钥管理后台。
