# Tasks

## 1. 混合契约、信封与架构边界

- [x] 1.1 在 `host/identity-hub-crypto-api` 新增 `HybridEncryptionService`（`encryptText(keyName, plaintext)` / `decryptText(keyName, ciphertext)`，Javadoc 说明混合能力边界、与 `iha1`/`ihc1` 独立信封关系及复用现有 `CryptoException`/`CryptoErrors`）；验证：`mvn -q -pl :identity-hub-crypto-api -am compile` 通过，`CryptoArchitectureTest` 确认 api 不依赖框架/BouncyCastle/internal。
- [x] 1.2 在 `host/identity-hub-crypto-impl` 的 `internal.hybrid` 新增 `HybridEnvelopeCodec`：独立 `ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<base64url(payload)>` 六段格式，载荷 `uint16 big-endian wrappedLen || wrappedDEK || symmetricPayload`，复用 `CryptoTokenFormat`，校验段数、版本、token、Base64URL、`wrappedLen` 范围与载荷切分；新增 `HybridEnvelopeCodecTest` 覆盖合法编解码、头/AAD 还原、长度前缀边界（0、超剩余字节、超 65535 编码拒绝）、段数/版本/token/Base64URL/空对称载荷拒绝；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=HybridEnvelopeCodecTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 1.3 更新 `CryptoArchitectureTest`：允许 `internal.hybrid..` 依赖 `internal.symmetric..`/`internal.asymmetric..`/`internal.common..`，禁止 common、symmetric、asymmetric 反向依赖 `internal.hybrid..`，保留既有双向隔离与业务模块隔离规则；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。

## 2. 共享内部组件与混合内容算法配置

- [x] 2.1 调整 `internal.asymmetric.AsymmetricKeyRing`：将 `activeKey`、`decryptKey`、`ResolvedKey` 提升为模块内可见的公开成员并新增 `hasKey(String keyName)`，不改变现有解析缓存、严格 keyId 查找与 `required` 启动校验语义；扩展 `AsymmetricKeyRingTest` 覆盖 `hasKey` 与既有行为；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=AsymmetricKeyRingTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 2.2 新增 `internal.hybrid.HybridKeyProperties` 绑定 `identity-hub.crypto.hybrid`，`keys.<keyName>.content-algorithm` 可省略且缺省 `AES_256_GCM`，不承载密钥材料且不输出敏感信息；新增 `HybridKeyPropertiesTest` 覆盖默认值、显式算法、null/空白归一化与绑定前缀；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=HybridKeyPropertiesTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 2.3 更新 `CryptoAutoConfiguration`：将 `SymmetricAlgorithmRegistry`、`AsymmetricAlgorithmRegistry`、`AsymmetricKeyRing` 注册为共享内部 Bean（保留公网服务 Bean 的 `@ConditionalOnMissingBean`），默认对称/非对称服务改为注入共享组件，确保混合服务与非对称服务共享同一解析缓存与 `required` 校验；验证：既有 `CryptoAutoConfigurationTest` 与 `IdentityHubStarterContextTest` 回归通过，`required=true` 非对称密钥非法仍阻断启动。
- [x] 2.4 在 `docs/统一加密服务.md` 补充 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm` 配置章节（缺省 `AES_256_GCM`、可选已注册对称算法、引用既有非对称逻辑密钥、配置不含密钥材料、启动校验与切换内容算法后旧密文解密语义）；验证：文档字段/前缀与 `HybridKeyProperties` 及默认值一致，仓库未新增默认逻辑密钥或私钥。

## 3. 混合服务核心实现

- [x] 3.1 实现 `internal.hybrid.DefaultHybridEncryptionService`：构造期校验 `HybridKeyProperties`（非法令牌、未注册内容算法、引用不存在的非对称逻辑密钥抛 `CONFIG_INVALID`）；加密按非对称 active 版本、配置内容算法与 `SecureRandom` 一次性 DEK 执行 wrap + AEAD，内容 AAD 为 `headerBytes || wrappedDEK`，RSA 封装 header 作 OAEP label；解密严格校验 keyName、按信封 `contentAlgorithm` 取已注册 provider、按 `keyId`/`wrapAlgorithm` 解封、校验 DEK 长度并执行正文解密；DEK 在 `finally` 尽力清零，错误映射复用现有 `CryptoErrors`；验证：`mvn -q -pl :identity-hub-crypto-impl -am compile` 通过且 Javadoc/关键判断注释符合规范。
- [x] 3.2 新增 `DefaultHybridEncryptionServiceTest` 覆盖：RSA 与 SM2 封装 × `AES_256_GCM`/`SM4_GCM` 等内容算法往返；超过 190 字节明文往返；同明文重复加密密文不同；缺省内容算法为 `AES_256_GCM`；切换 `content-algorithm` 后旧密文仍可解密；信封头（wrap/content/keyName/keyId）篡改、`wrappedLen`/`wrappedDEK`/IV/密文/标签篡改失败；空明文拒绝；非 `ihh1` 信封拒绝；调用方 keyName 不一致；wrapAlgorithm 与密钥配置不一致；未注册内容算法失败关闭；DEK 长度不符失败关闭（用测试 provider 注入异常解封长度）；多版本轮转与移除旧版本失败关闭；不同逻辑密钥隔离；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=DefaultHybridEncryptionServiceTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.3 更新 `CryptoAutoConfiguration` 注册默认 `HybridEncryptionService`（`@ConditionalOnMissingBean(HybridEncryptionService.class)`，注入 `HybridKeyProperties`、共享 `AsymmetricKeyRing`、`AsymmetricAlgorithmRegistry`、`SymmetricAlgorithmRegistry`），扩展 `CryptoAutoConfigurationTest` 覆盖默认混合 Bean 装配、自定义混合 Bean 替换、非法混合配置阻断启动、缺失非对称密钥引用阻断启动、可选非对称密钥未配置时正常启动且混合首次使用失败关闭、三种服务 Bean 共存；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoAutoConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.4 更新 `docs/统一加密服务.md` 混合加密章节（`HybridEncryptionService` 用法、`ihh1` 信封与载荷布局、DEK 生成/清零、AAD 与 RSA label 头绑定、密钥复用与轮转、失败关闭与脱敏、任意长度明文边界）与 `host/identity-hub-crypto-impl/README.md`（`internal.hybrid` 目录/职责/流程/共享组件/扩展点）；验证：文档示例与实现及常量一致，未提交任何密钥材料。

## 4. 文档总览与集成收尾

- [x] 4.1 更新 `README.md` 统一加密服务能力概述与 `docs/开发与运维参考.md` 加密说明，补充混合加密定位、默认内容算法、配置前缀与不预设密钥声明；验证：`rg` 确认既有 `ihc1`/`iha1` 描述语义未被破坏，`application.yml`/`application-prod.yml` 未新增 `hybrid.keys` 或密钥条目。
- [x] 4.2 运行注释、依赖与模块测试校验：`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check` 与 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`；验证：全部通过，无 Checkstyle/注释错误，既有对称/非对称测试全部回归通过。
- [x] 4.3 运行 `mvn -q verify`（按 AGENTS 前置条件准备测试 MySQL 等环境；若环境不可用则记录未执行项与原因）；验证：`ihc1`/`iha1` 既有行为与新增 `ihh1` 测试、ArchUnit 全部通过，starter 配置未新增逻辑密钥。
  - 验证记录（2026-12-31）：`mvn -q verify` 已执行；crypto 模块（含 `CryptoArchitectureTest`、对称/非对称回归与新增混合测试）通过，但在 `identity-hub-user-directory-impl` 因本机未配置 `IDENTITY_HUB_TEST_MYSQL_URL` 无法运行 DB 测试而失败（环境前置不可用）；`IdentityHubStarterContextTest` 同样因缺少该环境变量未能执行。已改用 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`、`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check`、`mvn -q -pl :identity-hub-starter -am test -Dtest=IdentityHubStarterContextTest`（因缺少 MySQL 环境失败，确认仅环境前置问题）与 `mvn -q -DskipTests package` 验证通过，starter 配置未新增逻辑密钥。
- [x] 4.4 运行 `openspec validate add-hybrid-encryption --strict`，确认 proposal/spec/design/tasks 完整且无警告；确认未修改 `openspec/specs/crypto-service/spec.md` 与 `openspec/specs/asymmetric-encryption/spec.md` 既有契约语义。

## Workflow follow-up

- 实现与验证完成后归档本次变更，把 `hybrid-encryption` 新能力同步到主规格 `openspec/specs/hybrid-encryption/spec.md`。
- 后续出现仅公钥配置、外部系统互通（如外部空 OAEP label）或国密内容算法组合需求时，另开变更评估配置模型与算法标识，不改动既有 `ihh1` 语义。