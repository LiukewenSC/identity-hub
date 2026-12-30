# Proposal

## Why

统一加密服务当前只注册了 `AES_256_GCM`，且密钥材料长度校验写死为 32 字节，无法按配置选用国密 SM4 或其他常用对称算法。需要在不改动既有 `ihc1` 信封、配置模型和现有 `dictionary` / `sp-code` 调用的前提下，扩充可配置选用的内置对称认证加密算法集合。

## What Changes

- 新增内置对称认证加密算法：`SM4_GCM`（国密，16 字节密钥）、`CHACHA20_POLY1305`（32 字节密钥）、`AES_128_GCM`（16 字节密钥），与既有 `AES_256_GCM` 并存；算法标识写入信封第二段，信封仍为 `ihc1` 且语义不变，四种算法统一 12 字节随机 nonce、16 字节认证标签与 `nonce || ciphertext || tag` 载荷布局。
- 密钥材料长度校验从固定 32 字节改为按逻辑密钥声明的算法（算法提供者的 `keyLengthBytes()`）校验：`AES_256_GCM` / `CHACHA20_POLY1305` 要求 32 字节，`AES_128_GCM` / `SM4_GCM` 要求 16 字节；`required=true` 的启动期校验与首次使用校验遵循同一规则。
- `SM4_GCM` 由 BouncyCastle `bcprov-jdk18on:1.86` 实现（与 SAML 插件现有版本一致），在 `identity-hub-crypto-impl` 内显式使用 provider/轻量 API，不全局注册 JCA provider；相应修订“BouncyCastle 只归 SAML 插件”的依赖归属约定与相关规范说明。
- 现有 `dictionary` / `sp-code` 逻辑密钥继续使用 `AES_256_GCM`，配置与已加密密文保持不变；算法仍绑定在逻辑密钥级，不做现有密钥的算法切换、不迁移或重加密旧密文。
- 更新文档与运维说明中的内置算法列表、各算法密钥材料长度与生成方式（16 字节用 `openssl rand -base64 16`、32 字节用 `openssl rand -base64 32`）、排障说明与依赖归属表。
- 非目标：不新增 CBC+HMAC、XChaCha20-Poly1305 等其他算法；不实现非对称/后量子/签名/KEM；不新增配置结构、环境变量或逻辑密钥；不提供按调用选择算法或按版本切换算法的能力。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `crypto-service`: 密钥材料长度要求由固定 32 字节改为按算法校验，并明确内置算法集合（`AES_256_GCM` 默认、`AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305`）及各自的密钥长度约束；既有 `ihc1` 信封、信封头 AAD、未知算法失败关闭与密钥隔离要求保持不变。

## Impact

- 代码：`host/identity-hub-crypto-impl` 的 `CryptoKeyRing` 改为按算法提供者校验密钥长度；新增 `AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305` 三个默认算法提供者（AES 两种可共用包内 AES-GCM 逻辑）；`CryptoAutoConfiguration` 注册新增默认提供者；补充/调整 crypto 域单测。
- 依赖：`host/identity-hub-crypto-impl/pom.xml` 新增 `org.bouncycastle:bcprov-jdk18on:1.86`；修订 `AGENTS.md` 与 `docs/开发与运维参考.md` 依赖归属表中 BouncyCastle 的归属表述。`crypto-api` 公共包仍禁止依赖 BouncyCastle 与框架，`crypto-impl` 仍不得依赖业务域 impl 或插件实现。
- 配置：无配置结构变化，无新增环境变量；`application.yml` / `application-prod.yml` 现有 `dictionary`、`sp-code` 配置不变。
- 数据：无表结构变更、无密文格式变更、无数据迁移。
- 文档：`docs/统一加密服务.md`、`host/identity-hub-crypto-impl/README.md`、`README.md` 更新内置算法、密钥材料长度与生成方式、排障说明。
