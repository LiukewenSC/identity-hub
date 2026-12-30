# Proposal

## Why

统一加密服务当前只有对称能力，但对称专属的契约、配置模型、密钥环、信封编解码与服务实现都放在 `crypto-api` 根包和 `internal` 根包下，配置也直接占用 `identity-hub.crypto.keys` 顶层前缀。非对称能力即将加入，如果不先把对称边界收口，后续容易把对称专属组件误当成可共享基础设施，或被迫让对称与非对称共用不适合的单一密钥材料模型与 `ihc1` 信封语义。

## What Changes

- **BREAKING** 对称服务契约重命名：`EncryptionService` 改为 `SymmetricEncryptionService`；`DefaultEncryptionService` 改为 `DefaultSymmetricEncryptionService`。调用方 `CryptoTextCipher`、`SpCodeCipher` 及全部测试同步更新。
- **BREAKING** 对称服务层归位到 `internal.symmetric`：`CryptoKeyProperties` 改为 `SymmetricKeyProperties`，`CryptoKeyRing` 改为 `SymmetricKeyRing`，`EnvelopeCodec` 改为 `SymmetricEnvelopeCodec`，`DefaultEncryptionService` 改为 `DefaultSymmetricEncryptionService`；对称算法实现从 `internal.algorithm.symmetric` 收进 `internal.symmetric.algorithm`。
- `CryptoAutoConfiguration` 保留在 `internal` 根包作为共享自动装配入口；仅把真正跨对称/非对称可复用的 token 字符集与 Base64URL 校验等小工具抽到 `internal.common`，不抽象通用密钥环或通用信封。
- **BREAKING** 对称配置前缀改为 `identity-hub.crypto.symmetric.keys.<keyName>`，环境变量占位名同步改为 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_DICTIONARY_V1` 与 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_SP_CODE_V1`；旧前缀与旧环境变量名不保留别名。
- 不改变 `ihc1` 信封格式、算法标识、密钥材料格式、密钥轮转语义、错误码/异常或现有 `dictionary` / `sp-code` 的加解密行为。
- 不新增非对称契约、算法、密钥环、信封或配置节点。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `crypto-service`: 逻辑密钥配置前缀由 `identity-hub.crypto.keys.<keyName>` 改为 `identity-hub.crypto.symmetric.keys.<keyName>`，并明确该能力范围是对称文本加解密服务；信封格式、内置算法集合、失败关闭与密钥轮转语义保持不变。

## Impact

- API：`host/identity-hub-crypto-api` 的 `EncryptionService` 重命名为 `SymmetricEncryptionService`；调用方 `host/identity-hub-dictionary-impl`（`CryptoTextCipher`、`DictionaryAutoConfiguration`）与 `host/identity-hub-sso-impl`（`SpCodeCipher`）及对应测试同步更新。
- 实现：`host/identity-hub-crypto-impl` 的对称配置、密钥环、信封、服务与算法包移动/重命名，自动装配与 ArchUnit 边界测试同步调整；不新增依赖。
- 配置：`apps/identity-hub-starter` 的 `application.yml`、`application-prod.yml` 及所有测试属性串改为新前缀。
- 文档与契约：`openspec/specs/crypto-service/spec.md`、`README.md`、`docs/统一加密服务.md`、`docs/密钥管理.md`、`docs/开发与运维参考.md`、`docs/登录流程详解.md`、`host/identity-hub-crypto-impl/README.md` 同步更新名称、包路径与配置示例。
- 数据：无表结构变化，无存量密文迁移；`ihc1` 密文重命名后仍按原语义解密。
- 非目标：不实现非对称加密、签名/验签、KEM/PQC、非对称密钥管理或非对称配置结构。
