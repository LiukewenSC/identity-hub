# Design

## Context

见 `proposal.md` 的 Why 与 `specs/asymmetric-encryption/spec.md` 的行为契约。当前实现状态：

- `crypto-api` 已把对称契约收口为 `SymmetricEncryptionService`，仍保留 `CryptoException` 与稳定错误定义 `CryptoErrors`（`CRYPTO_KEY_UNAVAILABLE`、`CRYPTO_KEY_INVALID`、`CRYPTO_ALGORITHM_UNSUPPORTED`、`CRYPTO_ENVELOPE_INVALID`、`CRYPTO_CONFIG_INVALID`、`CRYPTO_ENCRYPT_FAILED`、`CRYPTO_DECRYPT_FAILED`）。
- `crypto-impl` 的对称服务层在 `internal.symmetric`（`SymmetricKeyProperties`、`SymmetricKeyRing`、`SymmetricEnvelopeCodec`、`DefaultSymmetricEncryptionService`、`algorithm.*`），共享纯格式工具在 `internal.common.CryptoTokenFormat`，`CryptoAutoConfiguration` 留在 `internal` 根包。
- 对称配置前缀为 `identity-hub.crypto.symmetric.keys.<keyName>`；`CryptoArchitectureTest` 已约束 api 无框架/BouncyCastle 依赖、common 不依赖任何算法族、symmetric 不依赖 asymmetric。
- `crypto-impl` 已依赖 `org.bouncycastle:bcprov-jdk18on:1.86`，SM4-GCM 使用其轻量 API，不注册全局 JCA provider。
- 项目未发布，不保留旧接口/旧配置别名；所有变更需满足中文注释、Checkstyle 与 ArchUnit 约束。

## Goals / Non-Goals

**Goals:**

- 新增与对称能力平行的非对称契约、密钥对配置、密钥环、信封与算法 SPI，落在 `internal.asymmetric` 与 `internal.asymmetric.algorithm.{rsa,sm2}`。
- 实现 `RSA_OAEP_SHA256`（JDK 原生）与 `SM2`（BouncyCastle 轻量 API）两种纯公钥块加解密算法，支持多版本密钥、`required` 校验与失败关闭。
- 算法 SPI 只负责纯块加解密原语、密钥解析/匹配与长度约束，为后续混合加密编排留出可复用的 wrap/unwrap 能力，但不把混合逻辑塞进本能力。
- 不新增依赖、不改动既有对称契约/配置/密文/调用方，不在 starter 配置中预置非对称逻辑密钥或默认私钥。

**Non-Goals:**

- 不实现混合加密、签名/验签、KEM/PQC、公钥发布接口、管理后台、KMS 或自动生成密钥。
- 不做“仅公钥”配置模式（Hub 只加密给外部公钥、不持有私钥）——当前没有该场景，后续按需扩展配置模型。
- 不抽象通用 KeyRing/Envelope 基类；`internal.common` 只放纯文本格式工具。
- 不迁移任何业务调用方，不增加 HTTP 接口或数据库表。

## Decisions

### 1. 契约与包结构

- `crypto-api` 在 `com.cu.identityhub.host.crypto` 新增 `AsymmetricEncryptionService`：
  - `String encryptText(String keyName, String plaintext)`：使用逻辑密钥 active 版本公钥加密 UTF-8 文本，返回 `iha1` 信封。
  - `String decryptText(String keyName, String ciphertext)`：校验信封与调用方 keyName，按信封 keyId 对应私钥解密。
  - 复用 `CryptoException` 与现有 `CryptoErrors`，不新增错误码；非对称与对称共享归一化错误语义但不共享服务接口。
- `crypto-impl` 新增：
  ```text
  internal.asymmetric/
    AsymmetricKeyProperties          @ConfigurationProperties("identity-hub.crypto.asymmetric")
    AsymmetricKeyRing                密钥对解析缓存、required 校验、版本查找
    AsymmetricEnvelopeCodec          iha1 信封编解码与基础格式校验
    DefaultAsymmetricEncryptionService
    algorithm/
      AsymmetricAlgorithmProvider    纯块加解密 SPI
      AsymmetricAlgorithmRegistry    算法标识注册与分发
      rsa/RsaOaepSha256Algorithm
      sm2/Sm2EncryptionAlgorithm
  ```
- `CryptoAutoConfiguration` 同时 `@EnableConfigurationProperties({SymmetricKeyProperties.class, AsymmetricKeyProperties.class})`，注册 `RsaOaepSha256Algorithm`、`Sm2EncryptionAlgorithm`（均 `@ConditionalOnMissingBean` 具体类型）与 `AsymmetricEncryptionService`（`@ConditionalOnMissingBean(AsymmetricEncryptionService.class)`），签名与现有对称服务并列；自定义 Bean 可整体替换默认实现或追加算法提供者。
- `CryptoArchitectureTest` 增加双向隔离规则：`internal.asymmetric..` 不得依赖 `internal.symmetric..`（现有规则已禁止反向），保证未来混合加密只能放在新的独立编排包（如 `internal.hybrid`）。

理由：与已完成的重构命名/包路径平行，调用方与后续维护者一眼可辨；不抽通用密钥环或信封基类，因为对称（单份等长字节密钥、AEAD 载荷布局）与非对称（密钥对、算法自定义载荷长度与结构）假设差异大，抽象会泄漏语义。

### 2. `iha1` 信封与头绑定

- 信封格式：`iha1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>`，五段与对称一致，复用 `CryptoTokenFormat` 的 token 字符集（`[A-Za-z0-9_-]{1,64}`）与无填充 Base64URL；使用独立版本标识 `iha1` 与独立编解码器，不复用 `SymmetricEnvelopeCodec` 及其对称载荷最小长度（29 字节）假设。
- 载荷结构由算法决定，编解码器只做格式、令牌、Base64URL 与长度下限校验，具体载荷长度与结构由算法提供者校验：
  - `RSA_OAEP_SHA256`：`payload = RSA-OAEP 密文`（长度等于 RSA 模数字节数）。
  - `SM2`：`payload = C1 || C3 || C2`（`SM2Engine.Mode.C1C3C2`，C1 含未压缩点前缀 `04`，由 BouncyCastle 输出原样使用）。
- 头完整性绑定：
  - `RSA_OAEP_SHA256` 将信封头 UTF-8 字节作为 OAEP label（`OAEPParameterSpec` 的 `PSource.PSpecified`）参与加解密，头任一字段改动即解密失败；这是 JCA 标准能力，不增加自定义校验。
  - `SM2` 没有标准 label/AAD 参数；依赖信封解析与严格匹配（keyName 必须一致、算法必须与配置一致、keyId 必须命中保留版本且算法为 SM2）加上 SM2 自带 C3 摘要校验保证篡改失败。文档注明若未来出现跨系统互通需求，需评估以新算法标识承载不同绑定方案，不改变既有 `SM2` 语义。
- 解密流程与对称一致：解析信封 → 校验调用方 keyName 与信封一致 → 按 keyName+keyId+algorithm 找密钥材料（算法配置不一致报 `ALGORITHM_UNSUPPORTED`，版本不存在报 `KEY_UNAVAILABLE`）→ 注册表取 provider → 解密。任何阶段失败均不回退其它版本/算法。

### 3. 密钥对配置、格式与校验

- `AsymmetricKeyProperties` 绑定 `identity-hub.crypto.asymmetric`，字段 `keys`，配置结构：
  ```yaml
  identity-hub:
    crypto:
      asymmetric:
        keys:
          <keyName>:
            algorithm: RSA_OAEP_SHA256 # 或 SM2
            active-key-id: <keyId>
            required: false
            materials:
              <keyId>:
                private-key: <PKCS#8 DER Base64>
                public-key: <X.509 SubjectPublicKeyInfo DER Base64>
  ```
- 与对称一致：`required` 缺省 `false`；`required=true` 在密钥环构造时解析并校验 active 版本，失败抛 `CONFIG_INVALID`/`KEY_INVALID`/`KEY_UNAVAILABLE` 阻断启动；非 required 密钥首次使用时解析并失败关闭；config 对象的属性不重写 `toString` 输出材料，不记录密钥内容。
- 每个 keyId 必须同时提供私钥与公钥（纯加密/解密均在本服务内完成；没有场景时不做仅公钥模式）。私钥/公钥采用标准 Base64（非 URL 变体），解码后分别按 PKCS#8 与 X.509 SPKI DER 解析；空值、非法 Base64、非法 DER、算法不匹配（如声明 `SM2` 却给 RSA 密钥）、公私钥不匹配、RSA 低于 2048 位均报 `KEY_INVALID`。
- 校验与解析由各算法 provider 负责（见决策 4），`AsymmetricKeyRing` 负责配置结构校验（token 合法性、activeKeyId 存在性、required 启动校验）、版本缓存与查找；缓存按 `(keyName, keyId)` 存放 provider 解析后的密钥材料，不在外部暴露或打印。密钥轮转语义与对称一致：加密取 active，解密严格按信封 keyId 取保留版本，删除版本即无法解密历史信封。
- 不在 `application.yml` / `application-prod.yml` 新增任何 `identity-hub.crypto.asymmetric.keys.*` 条目：当前无调用方与逻辑密钥名，预置会凭空制造必须维护的密钥或私钥占位。文档提供 `openssl` 生成命令与示例配置（RSA 2048+ 与 SM2 曲线），部署方按实际场景再加密钥；仓库不提交任何真实或默认私钥。

### 4. 算法 SPI 与两种实现

- `AsymmetricAlgorithmProvider` 定义为纯公钥块原语，不感知信封字符串、逻辑密钥名与配置：

  ```text
  algorithmId()                                  -> 算法标识
  parseKeyMaterial(privateDer, publicDer)        -> 校验并解析密钥对（匹配、强度、曲线/算法）
  encrypt(keyMaterial, plaintext, headerBytes)   -> 密文字节
  decrypt(keyMaterial, ciphertext, headerBytes)  -> 明文字节
  ```

  `headerBytes` 为信封头 UTF-8 字节（RSA-OAEP 用作 label，SM2 忽略但保留参数以便未来混合/其它算法复用）。provider 对密钥材料、明文、密文和内部异常保持静默，统一抛出固定安全 detail 的 `CryptoException`（加密失败 `ENCRYPT_FAILED`，解密/认证/格式失败 `DECRYPT_FAILED`，密钥非法 `KEY_INVALID`）。`AsymmetricAlgorithmRegistry` 与 `SymmetricAlgorithmRegistry` 同构：构造时校验 provider 非空、标识合法且不重复，未知标识报 `ALGORITHM_UNSUPPORTED`。

- `RSA_OAEP_SHA256`：
  - JDK JCA `KeyFactory.getInstance("RSA")` 解析 PKCS#8 / X.509 SPKI DER；校验 RSA 模长 ≥ 2048 位；用私钥 `RSAPrivateCrtKey` 的模数与公钥指数同 `RSAPublicKey` 比对校验配对。
  - 加解密使用 `Cipher.getInstance("RSA/ECB/OAEPPadding")` 并显式传 `OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, new PSource.PSpecified(headerBytes))`；不使用 PKCS#1 v1.5。
  - 明文上限 `k - 2*32 - 2` 字节（k 为模数字节数，2048 位为 190 字节），超限直接报 `ENCRYPT_FAILED`，不截断、不自动混合加密；密文长度必须等于 k，否则解密报 `DECRYPT_FAILED`。
  - 随机性由 JCA OAEP 实现自带 `SecureRandom` 提供，同一明文重复加密密文不同。

- `SM2`：
  - 使用 BouncyCastle 轻量 API 解析 PKCS#8 / SPKI DER（`PrivateKeyFactory`/`PublicKeyFactory`），校验为 `ECPrivateKeyParameters`/`ECPublicKeyParameters` 且曲线域为 `sm2p256v1`（`GMNamedCurves.getByName("sm2p256v1")` 构造 `ECDomainParameters` 比对），以 `Q = [d]G` 推导公钥点校验配对；不注册全局 JCA provider。
  - 加解密使用 `SM2Engine(SM2Engine.Mode.C1C3C2)` + `ParametersWithRandom`，输出保持 BC 的 C1C3C2 字节布局（含 C1 未压缩点前缀），解密时用同一 mode；`InvalidCipherTextException` 归一化为 `DECRYPT_FAILED`，不泄漏密文细节。
  - 算法提供者不限制 SM2 明文长度上限（算法本身支持流式扩展），但仍属纯公钥块加解密，不承担混合加密职责；超大报文场景由后续混合加密能力解决。

### 5. 后续混合加密的接入边界（本期不实现）

- 混合加密不新增密钥类型与密钥环模型：仍复用 `identity-hub.crypto.asymmetric.keys.<keyName>` 的 RSA/SM2 密钥对。每次加密随机生成一次性对称数据密钥（DEK），用非对称 provider 做 wrap/unwrap，用现有 `SymmetricAlgorithmProvider`（如 `AES_256_GCM`）做正文 AEAD；DEK 不进入配置。
- 本期把 provider SPI 定义为纯块原语并保留 `headerBytes` 参数，混合层可直接用同一 provider 加密/解密 32 字节 DEK，无需改 RSA/SM2 实现。
- 后续混合编排应放在新的独立包（建议 `internal.hybrid`）与独立契约（如 `HybridEncryptionService`），或作为非对称服务下的新算法标识引入；`internal.symmetric` 与 `internal.asymmetric` 继续保持互不依赖，只有混合层允许同时依赖两者，并同步补 ArchUnit 规则。具体契约形态与算法标识在首个混合加密场景明确后另行开变更，不在本期提前造接口。

### 6. 错误语义与文档

- 错误码沿用 `CryptoErrors` 既有 7 类，不新增错误定义；错误消息只含固定安全 detail（如 `key version is unavailable`、`key material is invalid`、`ciphertext decryption failed`），不得带密钥、明文、完整密文。
- 更新文档：`docs/统一加密服务.md` 增加非对称章节（能力边界、`iha1` 信封、配置示例、密钥生成命令、轮转步骤、混合加密定位）；`host/identity-hub-crypto-impl/README.md` 增加 `internal.asymmetric` 目录职责/流程/扩展说明；`README.md` 补充统一加密服务能力与非对称算法说明；`docs/开发与运维参考.md` 若涉及依赖/BouncyCastle 说明则同步。

## Risks / Trade-offs

- **[RSA 明文长度上限]** → 只提供纯块算法并在超限时失败关闭；文档明确需要任意长度时等待后续混合加密，不自动切换。
- **[OAEP label 使用信封头]** → 标准外部工具默认空 label 无法直接解密本服务生成的信封；当前无外部互通场景，换取信封头绑定。未来若需外部互通，新增独立算法标识或导入路径，不改变现有 `RSA_OAEP_SHA256` 语义。
- **[SM2 无标准 AAD]** → 头绑定依赖严格配置匹配与 C3 校验；若同一密钥对被配置成多个 keyId，keyId 的密码学绑定会减弱。文档约定同一逻辑密钥的不同版本应使用不同密钥对，测试覆盖跨 keyId 篡改失败。
- **[私钥材料较长，环境变量体积大]** → RSA PKCS#8 Base64 约 1.6KB，仍在常见环境变量限制内；文档给出单行 Base64 示例与文件注入方式；KMS/密钥托管明确不在本期。
- **[BouncyCastle 轻量 API 的 SM2 布局差异]** → 显式使用 `C1C3C2` 并在测试中验证布局与往返、篡改失败，避免与旧 `C1C2C3` 混用。
- **[基于预置能力无调用方]** → 不预置逻辑密钥、不增加 starter 配置，服务 Bean 在无密钥配置时不影响启动；后续场景接入时只新增逻辑密钥与调用方。

## Migration Plan

1. 在 `crypto-api` 新增 `AsymmetricEncryptionService`；在 `crypto-impl` 新增 `internal.asymmetric` 与 `algorithm.{rsa,sm2}`，更新 `CryptoAutoConfiguration` 与 `CryptoArchitectureTest`。
2. 补充单元/自动装配测试与注释校验，运行 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test`、checkstyle 与 `mvn -q verify`（按环境条件）。
3. 更新文档与 `openspec` spec，验证无既有对称行为/配置/`ihc1` 密文变化。
4. 无数据库变更、无存量数据迁移；回滚即整体回退本次代码与文档，不影响现有对称密文与签名密钥管理。

## Open Questions

- 首个真实场景如果要求与外部标准工具互通（如外部用空 OAEP label 的 RSA-OAEP 加密后交给 Hub 解密），需要届时决定是新增带空 label 的算法标识还是提供导入路径；不影响本次实现。
- 若未来需要 Hub 仅凭外部公钥加密（不持有私钥），需扩展密钥材料模型以允许仅公钥配置；当前无该场景，不预先实现。
- 混合加密最终采用独立 `HybridEncryptionService` 还是非对称服务下的复合算法标识，待首个混合场景明确后决定；本次仅保证 provider SPI 可复用。
