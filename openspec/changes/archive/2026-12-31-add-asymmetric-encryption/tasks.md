# Tasks

## 1. 非对称契约、信封与包结构

- [x] 1.1 在 `host/identity-hub-crypto-api` 新增 `AsymmetricEncryptionService`（`encryptText`/`decryptText`，Javadoc 说明与对称契约、混合加密的边界，复用 `CryptoException`/`CryptoErrors`）；验证：`mvn -q -pl :identity-hub-crypto-api -am compile` 通过，`CryptoArchitectureTest` 确认 api 不依赖框架/BouncyCastle/internal。
- [x] 1.2 在 `host/identity-hub-crypto-impl` 的 `internal.asymmetric` 新增 `AsymmetricEnvelopeCodec`（独立 `iha1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>` 五段格式，复用 `CryptoTokenFormat`，不引入对称载荷长度假设）并补充 `AsymmetricEnvelopeCodecTest`（合法编解码、信封头/AAD 还原、段数/版本/token/Base64URL/空载荷拒绝）；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=AsymmetricEnvelopeCodecTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 1.3 更新 `CryptoArchitectureTest`：新增 `internal.asymmetric..` 不得依赖 `internal.symmetric..` 的双向隔离规则，复核 api 与 common 规则对新包的覆盖；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。

## 2. 非对称密钥配置与密钥环

- [x] 2.1 新增 `internal.asymmetric.AsymmetricKeyProperties`（绑定 `identity-hub.crypto.asymmetric`，`keys.<keyName>` 含 `algorithm`、`active-key-id`、`required`、`materials.<keyId>` 的 `private-key`/`public-key`，不输出材料到日志/`toString`）；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且类 Javadoc/字段注释符合注释规范。
- [x] 2.2 新增 `internal.asymmetric.algorithm.AsymmetricAlgorithmProvider` 纯块加解密 SPI 与 `AsymmetricAlgorithmRegistry`（非空/标识合法/重复检测，未注册报 `ALGORITHM_UNSUPPORTED`）；新增 `internal.asymmetric.AsymmetricKeyRing`（结构校验、`required=true` 启动解析校验、非 required 首次使用失败关闭、按 keyId 严格查找、算法不匹配拒绝、版本缓存且不回退 active）；补充 `AsymmetricKeyRingTest` 用测试 provider 覆盖合法解析、required 缺失阻断、非 required 延迟失败、Base64/DER 非法、公私钥不匹配、多版本轮转/移除后失败关闭、算法不匹配；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=AsymmetricKeyRingTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 2.3 在 `docs/统一加密服务.md` 补充非对称配置章节（`identity-hub.crypto.asymmetric.keys.<keyName>` 结构、PKCS#8 DER 私钥与 X.509 SPKI DER 公钥的 Base64 格式、RSA/SM2 `openssl` 生成命令、密钥轮转与版本保留步骤）；验证：文档字段/前缀与 `AsymmetricKeyProperties` 一致，仓库不新增默认私钥或 `application*.yml` 非对称密钥条目。

## 3. RSA_OAEP_SHA256 算法

- [x] 3.1 实现 `internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm`：算法标识 `RSA_OAEP_SHA256`，JDK JCA 解析 PKCS#8/SPKI DER、校验 RSA 最低 2048 位与公私钥配对、显式 `OAEPParameterSpec(SHA-256, MGF1-SHA-256, PSource.PSpecified(headerBytes))`、拒绝超过 `k - 2*32 - 2` 字节明文、固定安全 detail 的归一化错误；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且未引入新依赖。
- [x] 3.2 新增 `RsaOaepSha256AlgorithmTest` 覆盖往返解密、同明文重复加密密文不同、信封头标签不一致/篡改解密失败、最大明文可加密与超限拒绝、错误公钥/私钥、公私钥不匹配、1024 位密钥拒绝、非法 Base64/DER、密文篡改失败；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=RsaOaepSha256AlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.3 在 `docs/统一加密服务.md`（及需要同步的算法列表文档）补充 `RSA_OAEP_SHA256` 说明：密钥位数、OAEP 摘要/MGF1、明文上限与超限失败、信封头作为 OAEP label 的绑定语义及外部互通注意点；验证：文档数值与实现常量一致，未提交任何密钥材料。

## 4. SM2 算法

- [x] 4.1 实现 `internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm`：算法标识 `SM2`，使用 BouncyCastle 轻量 API 解析 PKCS#8/SPKI DER，校验曲线为 `sm2p256v1` 并以公钥点推导校验密钥对，`SM2Engine.Mode.C1C3C2` + `ParametersWithRandom`，保持 C1 未压缩点前缀布局，解密异常归一化为 `DECRYPT_FAILED`，不注册全局 JCA provider；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且 `CryptoArchitectureTest` 仍通过。
- [x] 4.2 新增 `Sm2EncryptionAlgorithmTest` 覆盖往返、同明文重复加密密文不同、C1C3C2 布局校验（含 C1 长度/前缀）、C1/C3/C2 或信封头篡改失败、错误密钥对、公私钥不匹配、非 sm2p256v1 曲线密钥拒绝、非法 DER 拒绝；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=Sm2EncryptionAlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 4.3 在 `docs/统一加密服务.md` 补充 `SM2` 说明：国密定位、曲线与 C1C3C2 布局、密钥生成/转换命令、无标准 AAD 的头绑定说明与同版本密钥对使用约定；验证：文档与实现一致。

## 5. 非对称服务与自动装配

- [x] 5.1 实现 `internal.asymmetric.DefaultAsymmetricEncryptionService`：校验明文非空、取 active 公钥、按信封 `keyName`/算法/keyId 解析、未知算法/密钥/版本/篡改失败关闭且不回退；新增 `DefaultAsymmetricEncryptionServiceTest` 覆盖信封字段、往返、调用方 keyName 不一致拒绝、未知算法拒绝、信封头/载荷篡改拒绝、版本移除后失败关闭、错误密钥材料失败；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=DefaultAsymmetricEncryptionServiceTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.2 更新 `CryptoAutoConfiguration`：同时启用 `SymmetricKeyProperties` 与 `AsymmetricKeyProperties`，注册 `RsaOaepSha256Algorithm`、`Sm2EncryptionAlgorithm`（`@ConditionalOnMissingBean` 具体类型）与 `AsymmetricEncryptionService`（`@ConditionalOnMissingBean(AsymmetricEncryptionService.class)`）；扩展 `CryptoAutoConfigurationTest` 覆盖默认非对称 Bean 装配、自定义 Bean 替换、`required=true` 非对称密钥非法阻断启动、可选密钥未配置正常启动且首次使用失败、对称与非对称 Bean 共存；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoAutoConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.3 更新 `docs/统一加密服务.md`（非对称章节：`iha1` 信封、头绑定、密钥环与轮转、错误语义、安全边界、混合加密留作后续独立编排的定位）、`host/identity-hub-crypto-impl/README.md`（`internal.asymmetric` 目录/职责/自动装配/流程/扩展点）、`README.md`（统一加密服务能力与非对称算法概述）及 `docs/开发与运维参考.md` 中必要的依赖/BouncyCastle 说明；验证：文档示例与代码/配置一致，`rg` 确认对称 `ihc1` 描述未被改动且未预置非对称逻辑密钥。

## 6. 集成校验与收尾

- [x] 6.1 运行注释、依赖与模块测试校验：`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check` 与 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`；验证：全部通过，无 Checkstyle/注释错误。
- [x] 6.2 运行 `mvn -q verify`（按 AGENTS 前置条件准备测试 MySQL 等环境；若环境不可用则记录未执行项与原因）；验证：既有对称加解密、`ihc1` 信封、ArchUnit 与新增非对称测试全部通过，starter 配置未新增非对称密钥条目、仓库无私钥材料。
  - 验证记录（2026-12-31）：`mvn -q verify` 已执行，crypto 模块与 ArchUnit 通过，但在 `identity-hub-user-directory-impl` 及后续模块因本机未配置 `IDENTITY_HUB_TEST_MYSQL_URL` 无法运行 DB 测试而失败（环境前置不可用）；已改用 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`、`DefaultDictionaryValueServiceTest`、`SpCodeCipherTest`、`mvn -q -DskipTests package` 验证通过，starter 配置未新增非对称密钥条目。
- [x] 6.3 运行 `openspec validate add-asymmetric-encryption --strict`，确认 proposal/spec/design/tasks 完整且无警告；同时确认未修改 `openspec/specs/crypto-service/spec.md` 既有对称语义、未新增调用方或接口。

## Workflow follow-up

- 实现与验证完成后归档本次变更，把 `asymmetric-encryption` 新能力同步到主规格 `openspec/specs/asymmetric-encryption/spec.md`。
- 首个业务使用场景明确后，再按需新增 `identity-hub.crypto.asymmetric.keys.<keyName>` 逻辑密钥配置与调用方注入；混合加密作为后续独立变更评估，届时再决定采用独立 `HybridEncryptionService` 或非对称服务下复合算法标识，并补齐对应 ArchUnit 规则。
