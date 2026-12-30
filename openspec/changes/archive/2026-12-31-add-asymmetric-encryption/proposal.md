# Proposal

## Why

统一加密服务目前只有对称文本加解密能力（`SymmetricEncryptionService`、`ihc1` 信封、对称密钥环与对称算法 SPI），且已完成对称包与配置前缀收口。后续业务需要公钥加密、私钥解密的非对称能力，但当前没有具体调用方；先补齐两种常用纯非对称算法作为独立、可配置的基础能力，避免到时再临时设计契约与密钥模型，同时不污染既有对称契约和 OIDC/SAML 签名密钥链路。

## What Changes

- 新增非对称文本加解密契约 `AsymmetricEncryptionService`（`encryptText(keyName, plaintext)` / `decryptText(keyName, ciphertext)`），与 `SymmetricEncryptionService` 平行，不复用对称服务、对称算法 SPI 或对称密钥环。
- 新增独立非对称信封 `iha1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>` 与独立编解码器；信封头参与完整性绑定，未知版本、未知算法、篡改或密钥不匹配一律失败关闭。
- 新增非对称配置前缀 `identity-hub.crypto.asymmetric.keys.<keyName>`：每个 keyId 配置 PKCS#8 DER Base64 私钥与 X.509 SPKI DER Base64 公钥；启动校验/首次使用校验公私钥可解析且匹配、RSA 最低 2048 位；支持多版本保留、active 加密、按信封 keyId 解密且不回退 active；`required=true` 启动失败关闭。
- 内置两种纯非对称算法：
  - `RSA_OAEP_SHA256`：JDK 原生 JCA，显式 OAEP + SHA-256 + MGF1-SHA-256，默认推荐，覆盖通用互通与短数据加密。
  - `SM2`：BouncyCastle 1.86 轻量 API，曲线 sm2p256v1，C1C3C2 密文布局，不注册全局 JCA provider，覆盖国密/合规场景。
- 算法提供者 SPI 只承载纯公钥块加解密原语与长度校验，不把信封布局或混合加密写入 provider，为后续混合加密组合留出复用点。
- 不预置逻辑密钥与调用方：当前无业务使用场景，`application.yml` / `application-prod.yml` 不新增非对称密钥条目，不提交任何私钥；文档提供 `openssl` 生成与配置示例。
- 不实现混合加密（后续作为独立编排层或非对称服务下新算法标识再引入，不新增密钥类型与密钥环模型）、签名/验签、KEM/PQC、公钥发布接口、KMS 或管理后台。
- 不改变既有对称服务契约、配置、`ihc1` 信封、内置算法与 `dictionary` / `sp-code` 行为。

## Capabilities

### New Capabilities

- `asymmetric-encryption`: 定义非对称文本加解密服务契约、非对称密钥对配置与多版本密钥环、独立 `iha1` 信封、`RSA_OAEP_SHA256` 与 `SM2` 内置算法、失败关闭与敏感信息保护，并明确混合加密不属于本期能力。

### Modified Capabilities

无。

## Impact

- API：`host/identity-hub-crypto-api` 新增 `AsymmetricEncryptionService` 契约，复用现有 `CryptoException` / `CryptoErrors`；现有 `SymmetricEncryptionService` 不变。
- 实现：`host/identity-hub-crypto-impl` 新增 `internal.asymmetric`（配置、密钥环、信封、服务、算法 SPI/注册表）及 `internal.asymmetric.algorithm.{rsa,sm2}`；`CryptoAutoConfiguration` 注册非对称算法提供者与 `AsymmetricEncryptionService`；补充 ArchUnit 边界规则。BouncyCastle `bcprov-jdk18on:1.86` 已在依赖中，不新增依赖。
- 配置：新增 `identity-hub.crypto.asymmetric.keys.<keyName>` 绑定前缀与 `AsymmetricKeyProperties`；starter 的 `application.yml` / `application-prod.yml` 不新增逻辑密钥与默认私钥。
- 文档与规格：新增 `openspec/specs/asymmetric-encryption/spec.md`；更新 `docs/统一加密服务.md`、`host/identity-hub-crypto-impl/README.md`、`README.md` 及必要的密钥管理说明。
- 数据：无数据库表结构变化，无存量密文迁移。
- 非目标：混合加密、签名/验签、KEM/PQC、非对称公钥发布/管理接口、非对称密钥自动生成或轮换管理后台、业务调用方接入。
