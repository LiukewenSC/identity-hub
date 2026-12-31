# Tasks

## 1. 签名契约、错误码、信封与隔离规则

- [x] 1.1 在 `host/identity-hub-crypto-api` 新增 `SignatureService`（`signText(keyName, plaintext)` 返回 `ihs1` 信封；`verifyText(keyName, plaintext, signature)` 失败抛 `CryptoException`，Javadoc 说明非空文本、UTF-8、与加解密能力及外部协议互通的边界），并在 `CryptoErrors` 新增 `CRYPTO_SIGN_FAILED`、`CRYPTO_SIGNATURE_INVALID` 归一化错误定义；验证：`mvn -q -pl :identity-hub-crypto-api -am compile` 通过，`CryptoArchitectureTest` 确认 api 不依赖框架/BouncyCastle/internal。
- [x] 1.2 在 `host/identity-hub-crypto-impl` 的 `internal.signature` 新增 `SignatureEnvelopeCodec`：独立 `ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>` 五段格式，复用 `CryptoTokenFormat`，提供信封头重建与签名输入帧 `headerBytes || 0x00 || UTF-8(plaintext)`；补充 `SignatureEnvelopeCodecTest` 覆盖合法编解码、签名输入帧构造、段数/版本/token/Base64URL/空签名拒绝；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=SignatureEnvelopeCodecTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 1.3 更新 `CryptoArchitectureTest`：新增 `internal.signature..` 与 `internal.symmetric..`、`internal.asymmetric..`、`internal.hybrid..` 互不依赖的隔离规则，并复核 api 与 common 规则覆盖新包；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。

## 2. 签名密钥配置与密钥环

- [x] 2.1 新增 `internal.signature.SignatureKeyProperties`（绑定 `identity-hub.crypto.signature`，`keys.<keyName>` 含 `algorithm`、可选 `active-key-id`、`required`、`materials.<keyId>` 的必填 `public-key` 与可选 `private-key`；不输出密钥材料到 `toString`/日志；字段与类级中文 Javadoc 符合注释规范）；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 与 `mvn -q -pl :identity-hub-crypto-impl checkstyle:check` 通过。
- [x] 2.2 新增 `internal.signature.algorithm.SignatureAlgorithmProvider` SPI、`SignatureAlgorithmRegistry` 与 `SignatureKeyMaterial`；新增 `internal.signature.SignatureKeyRing`：结构/token/algorithm 校验、`required=true` 全版本材料与 active 私钥启动校验、`required=false` 首次使用失败关闭、按 `(keyName, keyId)` 缓存、签名取 active 且要求私钥、验签按信封 `keyId` 取保留版本公钥且不回退 active/其它版本、算法与配置不一致拒绝、仅验签无 active/私钥配置可运行但签名返回 `KEY_UNAVAILABLE`；补充 `SignatureKeyRingTest` 使用测试 provider 覆盖上述分支（含 Base64/DER 非法、公私钥不匹配、required 缺失阻断、可选延迟失败、轮转与移除版本失败关闭、算法不匹配）；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=SignatureKeyRingTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 2.3 在 `docs/统一加密服务.md` 补充签名配置章节（`identity-hub.crypto.signature.keys.<keyName>` 结构、PKCS#8 DER 私钥与 X.509 SPKI DER 公钥格式、纯验签公钥用法、RSA/SM2 `openssl` 生成命令、密钥轮转与旧公钥保留步骤、与加解密密钥及插件签名密钥隔离要求）；验证：文档字段/前缀与 `SignatureKeyProperties` 一致，仓库不新增默认签名私钥或 `application*.yml` 签名密钥条目。

## 3. RSA_PSS_SHA256 算法

- [x] 3.1 实现 `internal.signature.algorithm.rsa.RsaPssSha256SignatureAlgorithm`：算法标识 `RSA_PSS_SHA256`，JCA `KeyFactory("RSA")` 解析可选 PKCS#8 私钥与必填 X.509 SPKI 公钥、校验 RSA ≥ 2048 位及公私钥模数/公钥指数匹配、`RSASSA-PSS` 使用 `PSSParameterSpec(SHA-256, MGF1-SHA-256, salt 32, trailer 1)`、签名/验签失败归一化为 `SIGN_FAILED`/`SIGNATURE_INVALID` 且不泄露密钥/原文/签名；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且未新增依赖。
- [x] 3.2 新增 `RsaPssSha256SignatureAlgorithmTest` 覆盖仅公钥解析、合法公私钥签名验签往返、重复签名不同、签名长度校验、原文/签名/信封头篡改失败、公私钥不匹配、1024 位密钥拒绝、非 RSA 密钥拒绝、非法 Base64/DER 拒绝；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=RsaPssSha256SignatureAlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.3 在 `docs/统一加密服务.md` 补充 `RSA_PSS_SHA256` 算法说明（RSASSA-PSS、SHA-256、MGF1-SHA-256、固定 32 字节 salt、RSA ≥ 2048 位、与 PKCS1v1.5 及外部互通边界）；验证：文档参数与实现常量一致，未提交任何密钥材料。

## 4. SM2_SM3 算法

- [x] 4.1 实现 `internal.signature.algorithm.sm2.Sm2Sm3SignatureAlgorithm`：算法标识 `SM2_SM3`，使用 BouncyCastle 轻量 API 解析可选 PKCS#8 私钥与必填 X.509 SPKI 公钥、校验 `sm2p256v1` 曲线与私钥标量范围、有私钥时以 `Q = [d]G` 校验匹配、`SM2Signer(StandardDSAEncoding.INSTANCE)` 使用固定默认用户 ID `1234567812345678` 与 `ParametersWithRandom`/`SecureRandom`、不注册全局 JCA provider、失败归一化且不泄露敏感信息；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且 `CryptoArchitectureTest` 仍通过。
- [x] 4.2 新增 `Sm2Sm3SignatureAlgorithmTest` 覆盖仅公钥解析、合法公私钥签名验签往返、重复签名不同、ASN.1 DER `(r, s)` 签名编码校验、原文/签名/DER 截断篡改失败、公私钥不匹配、非 `sm2p256v1` 曲线密钥拒绝、非 SM2 密钥拒绝、非法 DER 拒绝；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=Sm2Sm3SignatureAlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 4.3 在 `docs/统一加密服务.md` 补充 `SM2_SM3` 算法说明（曲线、SM3、ASN.1 DER 编码、固定默认用户 ID、与 SM2 加解密密钥格式一致但配置独立、自定义用户 ID/外部互通留作后续扩展）；验证：文档参数与实现常量一致。

## 5. 默认签名服务、自动装配与整体文档

- [x] 5.1 实现 `internal.signature.DefaultSignatureService`：`signText` 校验非空原文、取 active 私钥、构造 `signedBytes`、产出自描述信封；`verifyText` 解析信封并校验调用方 keyName 一致、按信封算法/keyName/keyId 取保留公钥、重建 `signedBytes` 验签、失败按协议归一化且不回退；补充 `DefaultSignatureServiceTest` 覆盖签名/验签往返、`ihs1` 信封字段、重复签名不同、空文本/调用方 keyName 不一致/信封头与载荷篡改/算法不一致/版本移除/纯验签配置拒绝签名/错误密钥材料失败；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=DefaultSignatureServiceTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.2 更新 `CryptoAutoConfiguration`：启用 `SignatureKeyProperties`，注册 `RsaPssSha256SignatureAlgorithm`、`Sm2Sm3SignatureAlgorithm`（`@ConditionalOnMissingBean` 具体类型）、`SignatureAlgorithmRegistry`、`SignatureKeyRing` 与 `SignatureService`（`@ConditionalOnMissingBean` 对应类型）；扩展 `CryptoAutoConfigurationTest` 覆盖默认签名 Bean 装配、自定义算法提供者/替换 `SignatureService`、`required=true` 密钥非法阻断启动、可选/纯验签密钥未配置正常启动且首次使用失败、签名与既有加密 Bean 共存且互不干扰；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoAutoConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.3 更新 `docs/统一加密服务.md`（`ihs1` 信封与签名输入帧、错误语义、能力边界、外部协议/微服务接入层职责）、`host/identity-hub-crypto-impl/README.md`（`internal.signature` 目录/职责/流程/自动装配/SPI 扩展点）、`README.md` 与 `docs/开发与运维参考.md`（签名能力概述、依赖与运维说明）；验证：文档示例与代码/配置一致，`rg` 确认未预置签名逻辑密钥或私钥，既有 `ihc1`/`iha1`/`ihh1` 描述未被改动。

## 6. 集成校验与收尾

- [x] 6.1 运行注释与模块测试校验：`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check` 与 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`；验证：全部通过，无 Checkstyle/注释错误。
- [x] 6.2 运行 `mvn -q verify`（按 AGENTS 前置条件准备测试 MySQL；若环境不可用则记录未执行项与原因），并确认既有对称/非对称/混合加解密与 ArchUnit 测试、新增签名测试全部通过，starter 配置未新增签名密钥条目、仓库无签名私钥材料；验证：命令结果与记录。
  - 验证记录（2026-12-31）：`mvn -q verify` 已执行，crypto 模块与 ArchUnit 通过，但在 `identity-hub-user-directory-impl` 因本机未配置 `IDENTITY_HUB_TEST_MYSQL_URL` 无法运行 DB 测试而失败（环境前置不可用）；已改用 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`、`mvn -q -pl :identity-hub-dictionary-impl,:identity-hub-sso-impl -am test -Dtest=DefaultDictionaryValueServiceTest,SpCodeCipherTest -Dsurefire.failIfNoSpecifiedTests=false`、`mvn -q -DskipTests package` 验证通过，starter 配置未新增签名密钥条目。
- [x] 6.3 运行 `openspec validate add-asymmetric-signature --strict`，确认 proposal/spec/design/tasks 完整且无警告；验证：命令输出通过，未修改 `openspec/specs/asymmetric-encryption/spec.md`、`crypto-service/spec.md`、`hybrid-encryption/spec.md` 既有要求。

## Workflow follow-up

- 实现与验证完成后归档本次变更，将 `asymmetric-signature` 新能力同步到主规格 `openspec/specs/asymmetric-signature/spec.md`。
- 微服务拆分或首个签名调用场景明确后，再按需新增 `identity-hub.crypto.signature.keys.<keyName>` 配置、接入层签名协议与调用方；外部协议互通/自定义 SM2 用户 ID/额外算法另开变更评估。
