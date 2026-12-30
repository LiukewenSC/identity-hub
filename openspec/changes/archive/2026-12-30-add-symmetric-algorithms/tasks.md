# Tasks

## 1. 依赖与密钥长度校验改造

- [x] 1.1 在 `host/identity-hub-crypto-impl/pom.xml` 增加 `org.bouncycastle:bcprov-jdk18on:1.86`（与 SAML 插件同版本），运行 `mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且依赖树中 `bcprov-jdk18on` 只有 1.86 一个版本。
- [x] 1.2 修改 `CryptoKeyRing`：解析材料前通过算法注册表取 provider，并按 `provider.keyLengthBytes()` 校验 Base64 解码后的字节长度，不匹配抛固定文案 `CRYPTO_KEY_INVALID`；更新 `CryptoKeyRingTest` 中 AES 密钥长度用例（16 字节拒绝、32 字节通过），运行 `mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoKeyRingTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 1.3 更新依赖归属约定：`AGENTS.md` 中 BouncyCastle 归属说明与 `docs/开发与运维参考.md` 依赖归属表补充 `identity-hub-crypto-impl` 使用 `bcprov-jdk18on` 实现 SM4-GCM；核对文档中不再存在“BouncyCastle 仅归 SAML 插件”的过时表述。

## 2. AES-128-GCM 算法

- [x] 2.1 复用包内 AES-GCM 逻辑并新增 `Aes128GcmAlgorithm`（算法标识 `AES_128_GCM`、16 字节密钥、12 字节随机 IV、128 位标签、AAD 信封头），保持 `AesGcmAlgorithm` 的 `AES_256_GCM` 行为不变，补全中文类/方法 Javadoc；`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过。
- [x] 2.2 新增 `Aes128GcmAlgorithmTest` 覆盖往返、相同明文不同密文、16 字节密钥通过/32 字节拒绝、信封头 AAD 与载荷/标签篡改、短载荷拒绝；保留 `AesGcmAlgorithmTest` 全绿，运行 `mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=AesGcmAlgorithmTest,Aes128GcmAlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 2.3 在 `docs/统一加密服务.md` 与 `host/identity-hub-crypto-impl/README.md` 补充 `AES_128_GCM` 标识与 16 字节密钥材料说明，核对文档与实现一致。

## 3. SM4-GCM 算法（国密）

- [x] 3.1 使用 BouncyCastle 轻量 API（`SM4Engine` + `GCMBlockCipher` + `AEADParameters`）实现 `Sm4GcmAlgorithm`（标识 `SM4_GCM`、16 字节密钥、12 字节随机 IV、128 位标签、AAD 信封头，不注册全局 JCA provider），补全中文 Javadoc；`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过。
- [x] 3.2 新增 `Sm4GcmAlgorithmTest` 覆盖往返、相同明文不同密文、16 字节密钥通过/32 字节拒绝、信封头 AAD 与载荷/标签篡改、短载荷拒绝；运行 `mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=Sm4GcmAlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.3 在 `docs/统一加密服务.md` 与 `host/identity-hub-crypto-impl/README.md` 补充 `SM4_GCM` 用途、BouncyCastle 实现来源与 16 字节密钥生成方式（`openssl rand -base64 16`），核对文档与实现一致。

## 4. ChaCha20-Poly1305 算法

- [x] 4.1 使用 JDK 原生 `Cipher.getInstance("ChaCha20-Poly1305")` 实现 `ChaCha20Poly1305Algorithm`（标识 `CHACHA20_POLY1305`、32 字节密钥、12 字节随机 nonce、16 字节标签、AAD 信封头），补全中文 Javadoc；`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过。
- [x] 4.2 新增 `ChaCha20Poly1305AlgorithmTest` 覆盖往返、相同明文不同密文、32 字节密钥通过/16 字节拒绝、信封头 AAD 与载荷/标签篡改、短载荷拒绝；运行 `mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=ChaCha20Poly1305AlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 4.3 在 `docs/统一加密服务.md` 与 `host/identity-hub-crypto-impl/README.md` 补充 `CHACHA20_POLY1305` 标识与 32 字节密钥材料说明，核对文档与实现一致。

## 5. 默认装配、跨算法集成与文档收尾

- [x] 5.1 在 `CryptoAutoConfiguration` 注册 `AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305` 默认 provider Bean，并更新 `CryptoAutoConfigurationTest` 验证默认收集到 4 个算法、可选/required 密钥按新算法长度校验、自定义 provider 叠加与重复标识拒绝；运行 `mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoAutoConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.2 扩展 `DefaultEncryptionServiceTest` 覆盖新算法的 `ihc1.<algorithm>.*` 信封往返、信封头/载荷篡改失败关闭、跨逻辑密钥隔离与既有 AES-256-GCM 行为不变；运行 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test` 通过。
- [x] 5.3 收尾文档：`docs/统一加密服务.md` 的算法列表、密钥材料长度与生成方式、配置字段可选值、流程图与排障说明（替换“只能是 AES_256_GCM / 材料固定 32 字节”表述），`host/identity-hub-crypto-impl/README.md` 的文件地图/类职责/测试对应关系，`README.md` 中加密配置说明；用关键词检索确认无过时描述。
- [x] 5.4 运行加密域注释校验 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check` 与仓库级 `mvn -q verify`（按仓库前置条件配置 MySQL/Docker）通过，并确认 `application.yml`、`application-prod.yml`、`dictionary` 与 `sp-code` 配置及既有密文行为未被改动。

## Workflow follow-up

- 评审通过后将变更归档（`openspec archive`），同步 `crypto-service` 主规范。
- 如需使用新算法，仅为新逻辑密钥配置对应 `algorithm` 与正确长度的 Base64 密钥材料，不改现有逻辑密钥。
