# Design

## Context

见 `proposal.md` 的 Why 与 `specs/hybrid-encryption/spec.md` 的行为契约。当前实现状态：

- `crypto-api` 已有 `SymmetricEncryptionService`、`AsymmetricEncryptionService`、`CryptoException` 与 7 个稳定 `CryptoErrors`。
- `crypto-impl` 对称侧在 `internal.symmetric`（`SymmetricKeyProperties`、`SymmetricKeyRing`、`SymmetricEnvelopeCodec`、`DefaultSymmetricEncryptionService`、`algorithm.*`），非对称侧在 `internal.asymmetric`（`AsymmetricKeyProperties`、`AsymmetricKeyRing`、`AsymmetricEnvelopeCodec`、`DefaultAsymmetricEncryptionService`、`algorithm.{rsa,sm2}`），共享纯格式工具在 `internal.common.CryptoTokenFormat`。
- `AsymmetricAlgorithmProvider` 已是纯块原语 `encrypt(keyPair, plaintext, headerBytes)` / `decrypt(...)`，RSA 将 `headerBytes` 用作 OAEP label、SM2 忽略；`SymmetricAlgorithmProvider` 接受任意 `keyMaterial` 字节并产出 `IV || ciphertext || tag`，可直接用于一次性 DEK。
- `CryptoArchitectureTest` 已禁止 `internal.symmetric` 与 `internal.asymmetric` 互相依赖；`AsymmetricKeyRing.activeKey`/`decryptKey` 与 `ResolvedKey` 当前为包内可见，`CryptoAutoConfiguration` 中的算法注册表与密钥环是服务 Bean 方法内的局部变量。
- 既有 spec 明确纯非对称服务不实现混合加密，`iha1`/`ihc1` 语义不变；项目未发布，不保留旧接口别名。

## Goals / Non-Goals

**Goals:**

- 新增独立混合文本加解密契约 `HybridEncryptionService`、独立 `ihh1` 信封与 `internal.hybrid` 编排层，复用两侧既有 provider 原语。
- 复用 `identity-hub.crypto.asymmetric.keys.<keyName>` 密钥对配置与轮转语义，不新增密钥类型或密钥材料。
- 支持按逻辑密钥配置内容算法（默认 `AES_256_GCM`），信封自描述 `contentAlgorithm`，切换配置后旧密文在 provider 仍注册时可解密。
- 抽取模块内共享的算法注册表与密钥环组件，保证非对称服务与混合服务共用同一密钥解析缓存与 `required` 启动校验。
- 不改动既有 `ihc1`/`iha1` 信封、对称/非对称服务契约、内置算法实现与既有配置行为。

**Non-Goals:**

- 不实现仅公钥配置模式、公钥发布接口、外部标准工具互通格式、ECIES/ECDH+HKDF/HPKE、ML-KEM/PQC、签名/验签或 KMS。
- 不新增密钥材料配置、不预置逻辑密钥、不改 `application.yml` / `application-prod.yml` 默认内容。
- 不迁移任何业务调用方，不增加 HTTP 接口、数据库表或前端页面，不新增依赖。

## Decisions

### 1. 契约与包结构

- `crypto-api` 在 `com.cu.identityhub.host.crypto` 新增 `HybridEncryptionService`：
  - `String encryptText(String keyName, String plaintext)`：使用逻辑密钥 active 版本公钥封装一次性 DEK，并以配置的内容算法加密 UTF-8 文本，返回 `ihh1` 信封。
  - `String decryptText(String keyName, String ciphertext)`：校验信封与调用方 keyName，按信封 `keyId`、`wrapAlgorithm`、`contentAlgorithm` 解密。
  - 复用 `CryptoException` 与现有 `CryptoErrors`，不新增错误码。
- `crypto-impl` 新增：
  ```text
  internal.hybrid/
    HybridKeyProperties        @ConfigurationProperties("identity-hub.crypto.hybrid")
    HybridEnvelopeCodec        ihh1 信封编解码与载荷切分校验
    DefaultHybridEncryptionService
  ```
- `CryptoAutoConfiguration` 的 `@EnableConfigurationProperties` 增加 `HybridKeyProperties`，并注册默认 `HybridEncryptionService`（`@ConditionalOnMissingBean(HybridEncryptionService.class)`），允许宿主整体替换。
- `CryptoArchitectureTest` 增加规则：`internal.hybrid..` 允许依赖 `internal.symmetric..`、`internal.asymmetric..` 与 `internal.common..`；`internal.common..`、`internal.symmetric..`、`internal.asymmetric..` 均不得依赖 `internal.hybrid..`；既有反向隔离规则保持有效。
- 理由：独立服务与信封语义清晰，不触碰纯非对称契约；混合层作为唯一允许同时依赖两侧的编排包，依赖方向保持单向。

### 2. `ihh1` 信封与载荷布局

- 信封格式：`ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<base64url(payload)>`，六段结构复用 `CryptoTokenFormat` 的令牌字符集 `[A-Za-z0-9_-]{1,64}` 与无填充 Base64URL，但使用独立版本标识 `ihh1` 与独立编解码器，不复用 `SymmetricEnvelopeCodec` 的对称载荷最小长度假设。
- 载荷布局：`uint16 big-endian wrappedLen || wrappedDEK || symmetricPayload`：
  - `wrappedLen` 范围 1..65535；RSA（最多 512 字节）与 SM2（约 129 字节）封装 16/32 字节 DEK 远低于上限；编码时超限失败关闭。
  - `wrappedDEK` 为封装 provider 输出：RSA-OAEP 密文（等于模数字节数）或 SM2 `C1C3C2` 字节。
  - `symmetricPayload` 为对称 provider 输出：`IV || ciphertext || tag`。
  - 编解码器校验段数、版本、token、Base64URL、`wrappedLen` 非零且不超过剩余字节、切分后的 `symmetricPayload` 非空；具体算法内部长度与结构仍由算法 provider 校验。
- 独立版本与载荷结构避免修改 `iha1`/`ihc1` 解析语义；紧凑的 2 字节长度前缀避免编解码器依赖 RSA 模长、SM2 密文字节布局或 DEK 长度来反推切分点。

### 3. 加密/解密流程与完整性绑定

- 信封头字节 `headerBytes = UTF-8("ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>")`，同时用于：
  - 封装 provider 的 `headerBytes` 参数：RSA-OAEP 将其作为 OAEP label；SM2 无 AAD 参数，忽略该参数但保留统一 SPI。
  - 内容 AEAD 的 AAD：`headerBytes || wrappedDEK`（原始 `wrappedDEK` 字节，不含长度前缀；长度前缀由 `wrappedLen` 确定切分，篡改会导致切分/解封失败）。这样除 RSA OAEP label 外，内容 AEAD 也绑定完整信封头与 `wrappedDEK`，SM2 场景同样受保护。
- 加密步骤：
  1. 拒绝 null/空明文（`ENCRYPT_FAILED`）。
  2. `asymmetricKeyRing.activeKey(keyName)` 取 active 版本 `ResolvedKey`（含 keyId、wrapAlgorithm、keyPair）。
  3. 按 `HybridKeyProperties.contentAlgorithm(keyName)` 取内容算法（缺省 `AES_256_GCM`），`SymmetricAlgorithmRegistry.require(contentAlgorithm)` 取 provider。
  4. `SecureRandom` 生成 `contentProvider.keyLengthBytes()` 字节一次性 DEK。
  5. `wrapProvider.encrypt(keyPair, dek, headerBytes)` 得到 `wrappedDEK`。
  6. `contentProvider.encrypt(dek, plaintextBytes, concat(headerBytes, wrappedDEK))` 得到 `symmetricPayload`。
  7. 拼装 `uint16(wrappedDEK.length) || wrappedDEK || symmetricPayload` 并编码信封；`finally` 中对 DEK 字节数组尽力清零。
- 解密步骤：
  1. `HybridEnvelopeCodec.decode` 解析并切分信封。
  2. 校验调用方 `keyName` 与信封 `keyName` 一致，否则 `ENVELOPE_INVALID`。
  3. `SymmetricAlgorithmRegistry.require(envelope.contentAlgorithm)` 取内容 provider；未注册返回 `ALGORITHM_UNSUPPORTED`，不回退其它算法。
  4. `asymmetricKeyRing.decryptKey(keyName, keyId, wrapAlgorithm)` 严格校验信封 `wrapAlgorithm` 与密钥配置一致并取保留版本密钥对；版本缺失返回 `KEY_UNAVAILABLE`，不回退 active。
  5. `wrapProvider.decrypt(keyPair, wrappedDEK, headerBytes)` 解封 DEK；解封失败归一化为 `DECRYPT_FAILED`；校验 DEK 长度等于 `contentProvider.keyLengthBytes()`，不一致直接 `DECRYPT_FAILED`。
  6. `contentProvider.decrypt(dek, symmetricPayload, concat(headerBytes, wrappedDEK))` 还原明文；AEAD 失败归一化为 `DECRYPT_FAILED`；`finally` 尽力清零 DEK。
- RSA 封装 16/32 字节 DEK 远低于 2048 位密钥 190 字节上限；SM2 封装同样可行。混合服务本身支持任意长度非空 UTF-8 文本（受内容 provider 与 JVM 内存约束，不设人为上限）。
- RSA OAEP label 使用混合信封头，与纯 `iha1` 的 label 语义平行；外部通用工具默认空 label 无法直接解封，当前无外部互通场景。

### 4. 内容算法配置与自描述解密

- 新增 `HybridKeyProperties` 绑定前缀 `identity-hub.crypto.hybrid`：
  ```yaml
  identity-hub:
    crypto:
      hybrid:
        keys:
          <keyName>:
            content-algorithm: AES_256_GCM  # 可省略，缺省 AES_256_GCM
  ```
  仅承载内容算法选择，不承载任何密钥材料；`keys.<keyName>` 的逻辑密钥名对应 `identity-hub.crypto.asymmetric.keys.<keyName>`。
- 启动校验：
  - `keyName` 与 `content-algorithm` 令牌合法性非法、`content-algorithm` 未注册、或 `keyName` 在非对称密钥配置中不存在时，构造混合服务配置阶段抛 `CONFIG_INVALID` 拒绝启动（校验时使用共享的 `AsymmetricKeyRing` 暴露的 `hasKey(keyName)` 与 `SymmetricAlgorithmRegistry`）。
  - 未配置 `hybrid.keys.<keyName>` 的非对称逻辑密钥在混合加密时使用默认 `AES_256_GCM`，不要求额外配置。
  - 非对称密钥材料本身的合法性仍由非对称密钥环的 `required` 规则与首次使用校验负责，不在混合配置重复解析。
- 内容算法配置只决定加密使用的算法；解密按信封 `contentAlgorithm` 选择已注册 provider，不要求与当前配置相等：
  - 信封 `contentAlgorithm` 已由内容 AEAD 的 AAD 与 RSA OAEP label 绑定，篡改会认证失败，不存在降级风险。
  - 切换某密钥的 `content-algorithm` 后，旧密文在对应 provider 仍注册时可继续解密；移除 provider 后旧密文失败关闭。
  - 替代方案“解密要求信封内容算法等于当前配置”会在切换配置时使旧密文不可读，需要额外密钥版本轮转迁移，不采用。

### 5. 共享内部组件与可见性

- 现状 `AsymmetricKeyRing.activeKey/decryptKey` 与 `ResolvedKey` 为包内可见，`internal.hybrid` 无法调用；自动装配中注册表与密钥环为局部变量，若混合服务重新构造会产生重复解析缓存与重复 `required` 校验。
- 调整方案：
  - 将 `AsymmetricKeyRing` 的 `activeKey`、`decryptKey`、`ResolvedKey` 以及新增 `hasKey(String keyName)` 调整为 `internal.asymmetric` 包内的公开成员（类本身在 internal 包下，不属于公网 API）；`SymmetricAlgorithmRegistry` 已是公开类型。
  - `CryptoAutoConfiguration` 把 `SymmetricAlgorithmRegistry`、`AsymmetricAlgorithmRegistry`、`AsymmetricKeyRing` 注册为共享内部 Bean（保留 `@ConditionalOnMissingBean` 于公网服务类型 `SymmetricEncryptionService`、`AsymmetricEncryptionService`、`HybridEncryptionService` 上，允许宿主替换默认服务）；默认对称服务、默认非对称服务与默认混合服务注入同一组注册表/密钥环。
  - 必要时为共享组件的 Bean 方法添加 `@ConditionalOnMissingBean` 以免与测试或宿主自定义内部类型冲突；`required` 非对称密钥的启动校验仍由共享密钥环构造触发，与现有行为一致。
- 理由：共享同一份解析缓存与配置校验结果，避免同一密钥对在不同服务中被解析两次或行为分叉。

### 6. 自动装配与文档

- `CryptoAutoConfiguration` 新增 `HybridEncryptionService` Bean 方法，注入 `HybridKeyProperties`、`AsymmetricKeyRing`、`AsymmetricAlgorithmRegistry`、`SymmetricAlgorithmRegistry`，构造 `DefaultHybridEncryptionService`；不新增算法 provider Bean，直接复用既有对称/非对称 provider。
- 更新文档：`docs/统一加密服务.md`（混合加密章节、`ihh1` 信封、配置示例、DEK 与轮转说明、与纯算法边界）、`host/identity-hub-crypto-impl/README.md`（`internal.hybrid` 目录、流程、共享组件、ArchUnit 规则）、`README.md`（能力概述）；`docs/开发与运维参考.md` 同步统一加密服务说明。
- 不在 `apps/identity-hub-starter` 的 `application.yml` / `application-prod.yml` 预置 `hybrid.keys` 或非对称密钥。

## Risks / Trade-offs

- **[应用共享组件重构影响既有自动装配]** → 保留公网服务 Bean 的 `@ConditionalOnMissingBean` 与现有自定义替换测试；补充共享密钥环/注册表及混合服务条件装配测试，确保对称/非对称既有行为不变。
- **[`wrappedLen` 为 16 位长度上限]** → RSA 4096 位密文 512 字节、SM2 封装 16/32 字节 DEK 约 129 字节，远低于 65535；编码器显式校验输出长度，超限失败关闭；未来若引入大封装算法需升级信封版本。
- **[SM2 封装层无 AAD]** → 信封头与 `wrappedDEK` 已由内容 AEAD AAD 绑定，DEK 每次随机生成；测试覆盖篡改任一信封段、`wrappedDEK`、长度前缀与内容载荷均失败。
- **[DEK 清零仅尽力而为]** → JVM 堆上无法保证中间副本完全清除，`finally` 中对 DEK 字节数组清零，与原明文 String 处理边界一致；不在日志、异常或响应暴露 DEK。
- **[外部工具互通不兼容]** → 混合信封为 Hub 自描述格式，RSA OAEP label 绑定完整信封头；当前无外部互通场景，未来需要时新增算法标识或导入导出路径，不改动既有 `ihh1` 语义。
- **[移除内容算法 provider 使旧密文不可读]** → 与移除对称算法/密钥版本一致，失败关闭不降级；文档说明切换内容算法前应确认旧密文处理策略。

## Migration Plan

1. `crypto-api` 新增 `HybridEncryptionService` 与 Javadoc；`crypto-impl` 抽取共享注册表/密钥环组件并调整可见性，新增 `internal.hybrid`（配置、信封编解码、默认服务），更新 `CryptoAutoConfiguration`。
2. 更新 `CryptoArchitectureTest` 与单元/自动装配测试（含既有对称/非对称回归），运行 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`、Checkstyle 校验及 `mvn -q verify`。
3. 更新文档与 OpenSpec spec，确认未预置任何逻辑密钥、默认私钥或既有信封语义变化。
4. 无数据库、前端、部署配置与存量数据迁移；回滚即整体回退本次代码与文档，不影响既有 `ihc1`/`iha1` 密文与对称/非对称调用方。
