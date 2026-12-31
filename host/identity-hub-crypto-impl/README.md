# identity-hub-crypto-impl 实现说明

> 面向开发者：说明统一加密模块的代码结构、调用关系、装配流程与加解密执行流程。面向使用者的密钥、配置与运维说明见 [`docs/统一加密服务.md`](../../docs/统一加密服务.md)。

## 1. 模块与文件地图

```text
host/
├── identity-hub-crypto-api/                    契约模块（零框架依赖）
│   └── src/main/java/com/cu/identityhub/host/crypto/
│       ├── SymmetricEncryptionService.java     对称 encryptText / decryptText
│       ├── AsymmetricEncryptionService.java    非对称 encryptText / decryptText
│       ├── HybridEncryptionService.java        混合 encryptText / decryptText
│       ├── SignatureService.java               签名 signText / 验签 verifyText
│       ├── CryptoException.java                归一化异常（继承 IdentityHubException）
│       └── CryptoErrors.java                   稳定错误码定义
│
└── identity-hub-crypto-impl/                   实现与装配模块
    ├── src/main/java/com/cu/identityhub/host/crypto/internal/
    │   ├── CryptoAutoConfiguration.java        共享自动装配入口
    │   ├── common/
    │   │   └── CryptoTokenFormat.java          token 字符集 / Base64URL 纯格式工具
    │   ├── symmetric/
    │   │   ├── SymmetricKeyProperties.java     @ConfigurationProperties 绑定
    │   │   ├── SymmetricKeyRing.java           密钥环：配置校验 / 版本解析 / 材料缓存
    │   │   ├── SymmetricEnvelopeCodec.java     信封格式编解码与校验
    │   │   ├── DefaultSymmetricEncryptionService.java 对称服务编排
    │   │   └── algorithm/
    │   │       ├── SymmetricAlgorithmProvider.java  对称认证加密算法 SPI
    │   │       ├── SymmetricAlgorithmRegistry.java  对称算法标识注册与分发
    │   │       ├── aes/
    │   │       │   ├── AesGcmAlgorithm.java        默认 AES-256-GCM 实现
    │   │       │   ├── Aes128GcmAlgorithm.java     AES-128-GCM 实现
    │   │       │   └── AesGcmCipher.java           包内共享的 JDK AES-GCM 运算
    │   │       ├── sm4/
    │   │       │   └── Sm4GcmAlgorithm.java        国密 SM4-GCM 实现（BouncyCastle 轻量 API）
    │   │       └── chacha/
    │   │           └── ChaCha20Poly1305Algorithm.java  ChaCha20-Poly1305 实现（JDK 原生）
    │   ├── asymmetric/
    │   │   ├── AsymmetricKeyProperties.java    @ConfigurationProperties 绑定
    │   │   ├── AsymmetricKeyRing.java          密钥对密钥环：配置校验 / 版本解析 / 解析缓存
    │   │   ├── AsymmetricEnvelopeCodec.java    iha1 信封格式编解码与校验
    │   │   ├── DefaultAsymmetricEncryptionService.java 非对称服务编排
    │   │   └── algorithm/
    │   │       ├── AsymmetricAlgorithmProvider.java 纯公钥块加解密 SPI
    │   │       ├── AsymmetricAlgorithmRegistry.java 非对称算法标识注册与分发
    │   │       ├── AsymmetricKeyPair.java           算法密钥对载体标记接口
    │   │       ├── rsa/
    │   │       │   └── RsaOaepSha256Algorithm.java  RSA-OAEP-SHA256（JDK JCA）
    │   │       └── sm2/
    │   │           └── Sm2EncryptionAlgorithm.java  SM2 C1C3C2（BouncyCastle 轻量 API）
    │   ├── signature/
    │   │   ├── SignatureKeyProperties.java    @ConfigurationProperties 绑定
    │   │   ├── SignatureKeyRing.java          签名密钥环：配置校验 / active 签名 / 版本验签 / 缓存
    │   │   ├── SignatureEnvelopeCodec.java    ihs1 信封编解码与签名输入帧构造
    │   │   ├── DefaultSignatureService.java   签名验签服务编排
    │   │   └── algorithm/
    │   │       ├── SignatureAlgorithmProvider.java 签名验签 SPI
    │   │       ├── SignatureAlgorithmRegistry.java 签名算法标识注册与分发
    │   │       ├── SignatureKeyMaterial.java       已解析公钥/可选私钥载体接口
    │   │       ├── rsa/
    │   │       │   └── RsaPssSha256SignatureAlgorithm.java RSA-PSS-SHA256（JDK JCA）
    │   │       └── sm2/
    │   │           └── Sm2Sm3SignatureAlgorithm.java       SM2-SM3 DER（BouncyCastle 轻量 API）
    │   └── hybrid/
    │       ├── HybridKeyProperties.java        @ConfigurationProperties 绑定（仅内容算法）
    │       ├── HybridEnvelopeCodec.java        ihh1 信封与长度前缀载荷编解码
    │       └── DefaultHybridEncryptionService.java 混合服务编排（DEK 封装 + 对称 AEAD）
    ├── src/main/resources/META-INF/spring/
    │   └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── src/test/java/com/cu/identityhub/host/crypto/
        ├── CryptoArchitectureTest.java
        └── internal/
            ├── CryptoAutoConfigurationTest.java
            ├── symmetric/
            │   ├── SymmetricEnvelopeCodecTest.java
            │   ├── SymmetricKeyRingTest.java
            │   ├── DefaultSymmetricEncryptionServiceTest.java
            │   └── algorithm/
            │       ├── aes/
            │       │   ├── AesGcmAlgorithmTest.java
            │       │   └── Aes128GcmAlgorithmTest.java
            │       ├── sm4/
            │       │   └── Sm4GcmAlgorithmTest.java
            │       └── chacha/
            │           └── ChaCha20Poly1305AlgorithmTest.java
            ├── asymmetric/
            │   ├── AsymmetricEnvelopeCodecTest.java
            │   ├── AsymmetricKeyRingTest.java
            │   ├── DefaultAsymmetricEncryptionServiceTest.java
            │   └── algorithm/
            │       ├── rsa/RsaOaepSha256AlgorithmTest.java
            │       └── sm2/Sm2EncryptionAlgorithmTest.java
            ├── signature/
            │   ├── SignatureEnvelopeCodecTest.java
            │   ├── SignatureKeyRingTest.java
            │   ├── DefaultSignatureServiceTest.java
            │   └── algorithm/
            │       ├── rsa/RsaPssSha256SignatureAlgorithmTest.java
            │       └── sm2/Sm2Sm3SignatureAlgorithmTest.java
            └── hybrid/
                ├── HybridEnvelopeCodecTest.java
                ├── HybridKeyPropertiesTest.java
                └── DefaultHybridEncryptionServiceTest.java
```

当前对称服务层（配置、密钥环、信封、服务）放在 `internal.symmetric`，对称算法按算法族放在 `internal.symmetric.algorithm.{aes,sm4,chacha}` 子包；非对称服务层放在 `internal.asymmetric`，非对称算法放在 `internal.asymmetric.algorithm.{rsa,sm2}` 子包；签名服务层放在 `internal.signature`，签名算法放在 `internal.signature.algorithm.{rsa,sm2}` 子包；混合编排层放在 `internal.hybrid`；`internal` 根包仅保留共享 `CryptoAutoConfiguration`，`internal.common` 只放跨各类实现复用的纯格式工具。`symmetric`、`asymmetric`、`signature` 三者互不依赖，只共享 api 与 `common`；`hybrid` 是唯一允许单向依赖 `symmetric`、`asymmetric` 与 `common` 的编排层，反向依赖被 ArchUnit 禁止。

后续新增 KEM/密钥协商等能力时：接口契约放在 `crypto-api`（独立服务接口），实现放在新的平行包与独立提供者接口，不要复用 `SymmetricEncryptionService`、`AsymmetricEncryptionService`、`HybridEncryptionService`、`SignatureService` 的语义或既有密钥环。混合加密不新增密钥类型或对称密钥环，只复用既有非对称密钥对与对称 AEAD provider；签名能力使用独立密钥配置，不复用加解密密钥。

模块依赖方向：

```mermaid
flowchart LR
    API["identity-hub-crypto-api"]
    IMPL["identity-hub-crypto-impl"]
    CORE["identity-hub-core"]
    DICT["identity-hub-dictionary-impl"]
    SSO["identity-hub-sso-impl"]
    ADMIN["identity-hub-admin-web"]
    STARTER["identity-hub-starter"]

    API --> CORE
    IMPL --> API
    DICT -->|compile| API
    SSO -->|compile| API
    DICT -.->|test| IMPL
    SSO -.->|test| IMPL
    ADMIN -.->|test| IMPL
    STARTER --> IMPL
```

- `crypto-api` 只依赖 `identity-hub-core`（用于 `IdentityHubException` / `ErrorDefinition`），不依赖 Spring、Jackson、MyBatis。
- `crypto-impl` 依赖 `crypto-api`、`spring-boot-autoconfigure` 与 BouncyCastle `bcprov-jdk18on`（SM4-GCM 与 SM2 轻量 API 使用），不依赖任何业务域、插件或持久化模块。
- 业务模块只能依赖 `crypto-api`；`crypto-impl` 只允许 `identity-hub-starter` 作为编译依赖装配（测试作用域依赖不在此限制内）。

## 2. 类职责一览

| 类 | 可见性 | 职责 |
|---|---|---|
| `SymmetricEncryptionService` | public 接口 | 对称文本加解密契约：`encryptText(keyName, plaintext)`、`decryptText(keyName, ciphertext)` |
| `AsymmetricEncryptionService` | public 接口 | 非对称文本加解密契约：`encryptText(keyName, plaintext)`、`decryptText(keyName, ciphertext)`，只做纯公钥块加解密 |
| `HybridEncryptionService` | public 接口 | 混合文本加解密契约：`encryptText(keyName, plaintext)`、`decryptText(keyName, ciphertext)`，复用非对称密钥对封装一次性 DEK 并加密任意长度正文 |
| `SignatureService` | public 接口 | 非对称文本签名验签契约：`signText(keyName, plaintext)`、`verifyText(keyName, plaintext, signature)`，输出 `ihs1` 信封，失败抛归一化异常 |
| `CryptoException` | public 异常 | 携带归一化错误定义与固定安全 detail，不含密钥/明文/密文/原文/签名 |
| `CryptoErrors` | public 常量 | 定义 `CRYPTO_KEY_UNAVAILABLE`、`CRYPTO_KEY_INVALID`、`CRYPTO_ALGORITHM_UNSUPPORTED`、`CRYPTO_ENVELOPE_INVALID`、`CRYPTO_CONFIG_INVALID`、`CRYPTO_ENCRYPT_FAILED`、`CRYPTO_DECRYPT_FAILED`、`CRYPTO_SIGN_FAILED`、`CRYPTO_SIGNATURE_INVALID` |
| `SymmetricKeyProperties` | public 配置类 | 绑定 `identity-hub.crypto.symmetric.keys.<keyName>`，含 `KeyDefinition` 四个属性 |
| `SymmetricKeyRing` | public 实现 | 构造时校验配置结构与 `required=true` 密钥；按 `keyName`/`keyId` 解析材料并缓存；加密取 active，解密按信封 keyId，不回退 |
| `SymmetricAlgorithmProvider` | public 内部 SPI | 算法提供者接口：`algorithmId()`、`keyLengthBytes()`、`encrypt(...)`、`decrypt(...)` |
| `SymmetricAlgorithmRegistry` | public 实现 | 收集容器内全部对称 provider，校验算法标识合法且不重复，按标识查找 |
| `AesGcmAlgorithm` | public 实现 | JDK `AES/GCM/NoPadding`，32 字节密钥、12 字节随机 IV、128 位标签，返回/接收 `IV \|\| ciphertext \|\| tag` |
| `Aes128GcmAlgorithm` | public 实现 | JDK `AES/GCM/NoPadding`，16 字节密钥，复用 `AesGcmCipher` |
| `Sm4GcmAlgorithm` | public 实现 | BouncyCastle `SM4Engine` + `GCMBlockCipher`，16 字节密钥、12 字节随机 IV、128 位标签，不注册全局 JCA provider |
| `ChaCha20Poly1305Algorithm` | public 实现 | JDK `ChaCha20-Poly1305`，32 字节密钥、12 字节随机 nonce、16 字节标签 |
| `AesGcmCipher` | 包内实现 | 共享的 JDK AES-GCM 运算，按构造声明的密钥长度校验材料并加解密 |
| `SymmetricEnvelopeCodec` | 包级工具 | `ihc1.<algorithm>.<keyName>.<keyId>.<payload>` 的编解码与格式校验 |
| `DefaultSymmetricEncryptionService` | public 实现 | 编排密钥环、信封编解码、算法注册表与 provider 加解密 |
| `AsymmetricKeyProperties` | public 配置类 | 绑定 `identity-hub.crypto.asymmetric.keys.<keyName>`，含 `KeyDefinition` 与 `KeyMaterial(private-key/public-key)` |
| `AsymmetricKeyRing` | public 实现 | 构造时校验配置与 `required=true` 密钥对；按 `keyName`/`keyId` 解析并缓存密钥对；加密取 active，解密按信封 keyId，不回退 |
| `AsymmetricAlgorithmProvider` | public 内部 SPI | 非对称算法提供者接口：`algorithmId()`、`parseKeyPair(...)`、`encrypt(...)`、`decrypt(...)`，只做纯块原语 |
| `AsymmetricAlgorithmRegistry` | public 实现 | 收集容器内全部非对称 provider，校验标识合法且不重复，按标识分发 |
| `AsymmetricKeyPair` | public 标记接口 | 各算法 provider 返回的已解析密钥对载体，密钥环不解释类型 |
| `RsaOaepSha256Algorithm` | public 实现 | JDK `RSA/ECB/OAEPPadding` + OAEP SHA-256/MGF1-SHA-256，RSA ≥ 2048 位，信封头作为 OAEP label |
| `Sm2EncryptionAlgorithm` | public 实现 | BouncyCastle 轻量 API `SM2Engine`，`sm2p256v1` 曲线，C1C3C2 布局，不注册全局 JCA provider |
| `AsymmetricEnvelopeCodec` | 包级工具 | `iha1.<algorithm>.<keyName>.<keyId>.<payload>` 的编解码与基础格式校验 |
| `DefaultAsymmetricEncryptionService` | public 实现 | 编排非对称密钥环、信封编解码、算法注册表与 provider 加解密 |
| `SignatureKeyProperties` | public 配置类 | 绑定 `identity-hub.crypto.signature.keys.<keyName>`，含 `KeyDefinition` 与 `KeyMaterial(private-key 可选/public-key 必填)` |
| `SignatureKeyRing` | public 实现 | 构造时校验配置与 `required=true` 全部版本材料/active 私钥；签名取 active 私钥，验签按信封 keyId 取保留公钥并缓存，纯验签配置可不设 active/私钥 |
| `SignatureEnvelopeCodec` | 包级工具 | `ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>` 编解码与签名输入帧 `header || 0x00 || plaintext` 构造 |
| `SignatureAlgorithmProvider` | public 内部 SPI | 签名算法提供者接口：`algorithmId()`、`parseKeyMaterial(privateDerOrNull, publicDer)`、`sign(...)`、`verify(...)` |
| `SignatureAlgorithmRegistry` | public 实现 | 收集容器内全部签名 provider，校验标识合法且不重复，按标识分发 |
| `SignatureKeyMaterial` | public 接口 | 各算法 provider 解析后的公钥/可选私钥载体，仅暴露 `hasPrivateKey()` |
| `RsaPssSha256SignatureAlgorithm` | public 实现 | JDK `RSASSA-PSS`，SHA-256/MGF1-SHA-256、固定 32 字节 salt，RSA ≥ 2048 位，支持纯公钥解析 |
| `Sm2Sm3SignatureAlgorithm` | public 实现 | BouncyCastle 轻量 API `SM2Signer`，`sm2p256v1`、SM3、DER `(r, s)`、默认用户 ID，支持纯公钥解析 |
| `DefaultSignatureService` | public 实现 | 编排签名密钥环、签名信封编解码、算法注册表与 provider 签名验签 |
| `HybridKeyProperties` | public 配置类 | 绑定 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm`，仅保存内容算法选择（缺省 `AES_256_GCM`），不含密钥材料 |
| `HybridEnvelopeCodec` | 包级工具 | `ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<payload>` 编解码与 `uint16 大端 wrappedLen` 切分校验 |
| `DefaultHybridEncryptionService` | public 实现 | 编排共享非对称密钥环/注册表与对称算法注册表：生成一次性 DEK、wrap/unwrap、内容 AEAD、AAD 绑定与 DEK 长度校验 |
| `CryptoAutoConfiguration` | public 自动配置 | 注册默认对称/非对称/签名算法提供者、共享算法注册表、非对称密钥环与签名密钥环，以及 `SymmetricEncryptionService`、`AsymmetricEncryptionService`、`SignatureService`、`HybridEncryptionService`；启用四类配置属性绑定 |

## 3. 启动装配流程

### 3.1 自动配置入口

`CryptoAutoConfiguration` 通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自注册，不依赖组件扫描：

```java
@AutoConfiguration
@EnableConfigurationProperties({SymmetricKeyProperties.class, AsymmetricKeyProperties.class,
        SignatureKeyProperties.class, HybridKeyProperties.class})
public class CryptoAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AesGcmAlgorithm.class)
    public AesGcmAlgorithm aesGcmAlgorithm() { ... }

    // 另注册 Aes128GcmAlgorithm、Sm4GcmAlgorithm、ChaCha20Poly1305Algorithm 等四个默认对称 provider

    @Bean
    @ConditionalOnMissingBean(SymmetricAlgorithmRegistry.class)
    public SymmetricAlgorithmRegistry symmetricAlgorithmRegistry(List<SymmetricAlgorithmProvider> providers) {
        return new SymmetricAlgorithmRegistry(providers);
    }

    @Bean
    @ConditionalOnMissingBean(SymmetricEncryptionService.class)
    public SymmetricEncryptionService symmetricEncryptionService(
            SymmetricKeyProperties properties,
            SymmetricAlgorithmRegistry registry) {
        SymmetricKeyRing keyRing = new SymmetricKeyRing(properties, registry);
        return new DefaultSymmetricEncryptionService(keyRing, registry);
    }

    // 另注册 RsaOaepSha256Algorithm、Sm2EncryptionAlgorithm、
    // 共享 AsymmetricAlgorithmRegistry / AsymmetricKeyRing 与 AsymmetricEncryptionService，详见第 11 节。

    @Bean
    @ConditionalOnMissingBean(HybridEncryptionService.class)
    public HybridEncryptionService hybridEncryptionService(
            HybridKeyProperties properties,
            AsymmetricKeyRing keyRing,
            AsymmetricAlgorithmRegistry asymRegistry,
            SymmetricAlgorithmRegistry symRegistry) {
        return new DefaultHybridEncryptionService(properties, keyRing, asymRegistry, symRegistry);
    }
}
```

装配要点：

1. `@EnableConfigurationProperties({SymmetricKeyProperties.class, AsymmetricKeyProperties.class, HybridKeyProperties.class})` 绑定 YAML 中 `identity-hub.crypto.symmetric.*`、`identity-hub.crypto.asymmetric.*` 与 `identity-hub.crypto.hybrid.*`；
2. Spring 收集所有 `SymmetricAlgorithmProvider` Bean（默认四个对称算法提供者 `AesGcmAlgorithm`、`Aes128GcmAlgorithm`、`Sm4GcmAlgorithm`、`ChaCha20Poly1305Algorithm` 加上用户/测试额外注册的 provider）；非对称侧收集 `AsymmetricAlgorithmProvider` Bean（默认 `RsaOaepSha256Algorithm`、`Sm2EncryptionAlgorithm` 加上额外注册的 provider）；
3. `SymmetricAlgorithmRegistry` / `AsymmetricAlgorithmRegistry` 作为共享内部 Bean 构造，校验列表非空、算法标识合法且不重复，重复抛 `CRYPTO_CONFIG_INVALID`；
4. `SymmetricKeyRing` / `AsymmetricKeyRing` 构造时做结构校验并对 `required=true` 的逻辑密钥执行启动期校验；`AsymmetricKeyRing` 是共享 Bean，默认非对称服务与混合服务复用同一解析缓存与启动校验；
5. 混合服务构造时校验 `HybridKeyProperties`：keyName/内容算法令牌合法、显式内容算法已注册、引用的非对称逻辑密钥存在，否则抛 `CRYPTO_CONFIG_INVALID` 阻断启动；未配置 `hybrid.keys.<keyName>` 的非对称密钥默认使用 `AES_256_GCM`；
6. 宿主声明自定义 `SymmetricEncryptionService`、`AsymmetricEncryptionService` 或 `HybridEncryptionService` Bean 可完全替换对应默认实现；额外算法可注册自定义 `SymmetricAlgorithmProvider` 或 `AsymmetricAlgorithmProvider` Bean。

```mermaid
flowchart TD
    A["Spring Boot 启动"] --> B["读取 AutoConfiguration.imports"]
    B --> C["加载 CryptoAutoConfiguration"]
    C --> D["绑定 SymmetricKeyProperties"]
    C --> E["注册四个默认算法提供者（缺省时）"]
    C --> F["收集全部 SymmetricAlgorithmProvider Bean"]
    F --> G["构造 SymmetricAlgorithmRegistry"]
    G --> G1{"providers 为空 / 标识非法 / 标识重复?"}
    G1 -- 是 --> E1["抛 CRYPTO_CONFIG_INVALID，启动失败"]
    G1 -- 否 --> H["构造 SymmetricKeyRing"]
    H --> H1["校验每个 keyName/algorithm/active-key-id/keyId 格式"]
    H1 --> H2{"存在 required=true 的密钥?"}
    H2 -- 否 --> I["创建 DefaultSymmetricEncryptionService Bean"]
    H2 -- 是 --> J["resolve active 版本：算法已注册 + 材料 Base64 长度等于算法密钥长度"]
    J --> J1{"校验通过?"}
    J1 -- 否 --> E2["抛 KEY_UNAVAILABLE / KEY_INVALID / ALGORITHM_UNSUPPORTED，启动失败"]
    J1 -- 是 --> I
```

### 3.2 密钥环配置校验细节

`SymmetricKeyRing` 构造时对每个配置项：

- `keyName` 必须是合法令牌（`[A-Za-z0-9_-]{1,64}`）；
- `algorithm`、`active-key-id`、每个 `materials` 的 keyId 必须合法令牌；
- `materials` 是可空 map，值 `null` 归一为 `""`；结构校验不提前解析非 required 的材料内容；
- 所有配置复制为不可变 `KeySettings(algorithm, activeKeyId, required, materials)` 保存；
- 对 `required=true` 的逻辑密钥立即执行一次 `resolve(keyName, activeKeyId)`，解析成功会缓存材料；任何异常向上抛出导致 Spring 上下文创建失败。

## 4. 加密执行流程

### 4.1 调用链

```text
DefaultSymmetricEncryptionService.encryptText(keyName, plaintext)
  ├─ 校验 plaintext 非 null/空 → 否则 CryptoException(CRYPTO_ENCRYPT_FAILED)
  ├─ SymmetricKeyRing.activeKey(keyName)
  │    ├─ 查找 KeySettings
  │    └─ resolve(keyName, activeKeyId)
  │         ├─ SymmetricAlgorithmRegistry.require(algorithm)
  │         ├─ 取 materials[activeKeyId]（空则 KEY_UNAVAILABLE）
  │         ├─ 命中 resolvedMaterials 缓存则复用
  │         └─ Base64 解码并按 provider.keyLengthBytes() 校验长度（失败 KEY_INVALID）并缓存
  ├─ SymmetricAlgorithmRegistry.require(key.algorithm)
  ├─ SymmetricEnvelopeCodec.header(algorithm, keyName, keyId) → 作为 AAD 的 UTF-8 字节
  ├─ provider.encrypt(material, plaintext UTF-8 字节, aad)
  │    └─ 算法提供者（AesGcmAlgorithm / Aes128GcmAlgorithm / Sm4GcmAlgorithm / ChaCha20Poly1305Algorithm）:
  │         ├─ 校验密钥长度
  │         ├─ SecureRandom 生成 12 字节随机 IV/nonce
  │         ├─ 使用各自 AEAD 变换加密并 updateAAD(header 字节)
  │         └─ 拼接 IV/nonce || ciphertext || tag
  └─ SymmetricEnvelopeCodec.encode(algorithm, keyName, keyId, payload)
       └─ 头部 + "." + Base64URL 无填充编码(payload) → 返回信封
```

### 4.2 加密时序图

```mermaid
sequenceDiagram
    participant Caller as 调用方
    participant Svc as DefaultSymmetricEncryptionService
    participant Ring as SymmetricKeyRing
    participant Reg as SymmetricAlgorithmRegistry
    participant Alg as 算法提供者
    participant Codec as SymmetricEnvelopeCodec

    Caller->>Svc: encryptText(keyName, plaintext)
    Svc->>Svc: 校验 plaintext 非空
    Svc->>Ring: activeKey(keyName)
    Ring->>Reg: require(algorithm)
    Reg-->>Ring: SymmetricAlgorithmProvider
    Ring->>Ring: 取 materials[activeKeyId] 并按算法密钥长度校验/缓存 Base64 材料
    Ring-->>Svc: KeyMaterial(keyName, keyId, algorithm, material)
    Svc->>Reg: require(algorithm)
    Reg-->>Svc: provider
    Svc->>Codec: header(algorithm, keyName, keyId)
    Codec-->>Svc: header
    Svc->>Alg: encrypt(material, plaintext UTF-8, header UTF-8)
    Alg->>Alg: 随机 IV/nonce + 所配置 AEAD（AAD=header）
    Alg-->>Svc: payload = IV || ciphertext || tag
    Svc->>Codec: encode(algorithm, keyName, keyId, payload)
    Codec-->>Svc: ihc1.<algorithm>.<keyName>.<keyId>.<base64url>
    Svc-->>Caller: 返回信封字符串
```

## 5. 解密执行流程

### 5.1 调用链

```text
DefaultSymmetricEncryptionService.decryptText(keyName, ciphertext)
  ├─ SymmetricEnvelopeCodec.decode(ciphertext)
  │    ├─ 空串/段数不为 5 → ENVELOPE_INVALID
  │    ├─ 第 1 段必须为 ihc1 → 否则 ENVELOPE_INVALID
  │    ├─ 第 2/3/4 段必须为合法令牌
  │    ├─ 第 5 段必须匹配 Base64URL 字符集并解码成功
  │    └─ payload 长度必须 ≥ 29 字节
  ├─ 校验入参 keyName 与信封 keyName 相等 → 否则 ENVELOPE_INVALID
  ├─ SymmetricKeyRing.decryptKey(keyName, keyId, algorithm)
  │    ├─ 逻辑密钥不存在 → KEY_UNAVAILABLE
  │    ├─ 信封算法 ≠ 配置算法 → ALGORITHM_UNSUPPORTED
  │    └─ resolve(keyName, keyId)
  │         ├─ 算法已注册校验
  │         ├─ materials[keyId] 必须存在且非空（不查 active，不回退）
  │         └─ Base64 解码并按算法密钥长度校验与缓存
  ├─ provider.decrypt(key.material, payload, header 作为 AAD)
  │    └─ 算法提供者:
  │         ├─ 拆分 IV/nonce(12) / ciphertext+tag
  │         ├─ AEAD 解密 + 校验认证标签与 AAD
  │         └─ 失败 → DECRYPT_FAILED
  └─ UTF-8 解码返回明文
```

### 5.2 解密时序图

```mermaid
sequenceDiagram
    participant Caller as 调用方
    participant Svc as DefaultSymmetricEncryptionService
    participant Codec as SymmetricEnvelopeCodec
    participant Ring as SymmetricKeyRing
    participant Reg as SymmetricAlgorithmRegistry
    participant Alg as 算法提供者

    Caller->>Svc: decryptText(keyName, ciphertext)
    Svc->>Codec: decode(ciphertext)
    Codec->>Codec: 校验 5 段/版本/令牌/Base64URL/最小长度
    Codec-->>Svc: ParsedEnvelope(algorithm, keyName, keyId, payload)
    Svc->>Svc: 校验入参 keyName == envelope.keyName
    Svc->>Ring: decryptKey(keyName, keyId, algorithm)
    Ring->>Ring: 校验 keyName 存在、配置算法一致、keyId 材料存在且长度合法
    Ring-->>Svc: KeyMaterial
    Svc->>Reg: require(algorithm)
    Reg-->>Svc: provider
    Svc->>Codec: envelope.aad()（重新拼装 header）
    Svc->>Alg: decrypt(material, payload, aad)
    Alg->>Alg: 拆分 IV/nonce，解密并校验认证标签与 AAD
    Alg-->>Svc: 明文字节
    Svc-->>Caller: new String(明文, UTF_8)
```

### 5.3 信封头为什么能防篡改

信封头由 `SymmetricEnvelopeCodec.header(algorithm, keyName, keyId)` 生成：

```text
ihc1.<algorithm>.<keyName>.<keyId>
```

加密时将该字符串的 UTF-8 字节传给 `Cipher.updateAAD(...)`；解密时从解析后的字段重新拼接头，再作为 AAD 传给解密。AES-GCM 会把 AAD 纳入认证标签计算，因此：

- 修改 `algorithm`：就算配置算法检查放过，GCM 认证也会失败；
- 修改 `keyName`：要么在 `decryptText` 的 keyName 匹配检查失败，要么认证失败；
- 修改 `keyId`：如果新版本存在，AAD 不同导致认证失败；如果新版本不存在，在密钥解析阶段失败；
- 修改 payload/IV/tag：GCM 标签校验失败，统一返回 `CRYPTO_DECRYPT_FAILED`。

## 6. 信封格式与校验器细节

`SymmetricEnvelopeCodec` 是纯工具类（无状态、无 Spring 依赖），常量：

| 常量 | 值 | 用途 |
|---|---|---|
| `VERSION` | `ihc1` | 当前信封版本前缀 |
| `SEPARATOR` | `.` | URL 非保留字符，所有段用点分隔 |
| `TOKEN_PATTERN` | `[A-Za-z0-9_-]{1,64}` | `algorithm` / `keyName` / `keyId` 合法字符 |
| `PAYLOAD_PATTERN` | `[A-Za-z0-9_-]+` | 无填充 Base64URL 字符集，拒绝 `=` |
| `IV_LENGTH_BYTES` | 12 | GCM IV 长度 |
| `TAG_LENGTH_BYTES` | 16 | GCM 认证标签长度 |
| `MIN_PAYLOAD_LENGTH_BYTES` | 29 | `12 + 16 + 至少 1 字节密文` |

`decode` 流程：

```mermaid
flowchart TD
    A["输入 ciphertext"] --> B{"null 或空串?"}
    B -- 是 --> X["CryptoException(ENVELOPE_INVALID)"]
    B -- 否 --> C["split('\\.', -1) 得到恰好 5 段?"]
    C -- 否 --> X
    C -- 是 --> D{"第 1 段 == ihc1?"}
    D -- 否 --> X
    D -- 是 --> E{"第 2/3/4 段匹配 TOKEN_PATTERN?"}
    E -- 否 --> X
    E -- 是 --> F{"第 5 段匹配 PAYLOAD_PATTERN?"}
    F -- 否 --> X
    F -- 是 --> G["Base64URL 解码 payload"]
    G --> G1{"解码成功且长度 >= 29?"}
    G1 -- 否 --> X
    G1 -- 是 --> H["返回 ParsedEnvelope(algorithm, keyName, keyId, payload)"]
```

`ParsedEnvelope.aad()` 重新调用 `header(algorithm, keyName, keyId)` 得到 AAD 字节，保证加解密两端使用完全相同的头部绑定。

## 7. 算法实现与注册

### 7.1 `AesGcmAlgorithm`

- 算法标识：`AES_256_GCM`；
- 密钥长度：32 字节；
- 变换名：`AES/GCM/NoPadding`；
- 加密：
  1. 校验材料长度为 32 字节，否则 `CRYPTO_KEY_INVALID`；
  2. `SecureRandom` 生成 12 字节随机 IV；
  3. 初始化 `Cipher.ENCRYPT_MODE`，`GCMParameterSpec(128, iv)`；
  4. `updateAAD(aad)`；
  5. `doFinal(plaintext)` 得到 `ciphertext || tag`，与 IV 拼成 payload。
- 解密：
  1. 校验材料长度与 payload 长度（至少 28 字节，实际由信封校验保证 ≥ 29）；
  2. 用前 12 字节作为 IV 初始化 `DECRYPT_MODE`；
  3. `updateAAD(aad)` 后 `doFinal(ciphertextAndTag)`；
  4. 任何 `GeneralSecurityException` 转为 `CRYPTO_DECRYPT_FAILED`，不带底层异常消息。
- 所有失败异常 detail 都是固定文案，不透出密钥、明文、密文或 JCE 细节。

`SM4_GCM` 由 `Sm4GcmAlgorithm` 实现：使用 BouncyCastle 轻量 API `SM4Engine` + `GCMBlockCipher`（`AEADParameters` 指定 128 位标签、12 字节随机 IV 与信封头 AAD），16 字节密钥，每次调用创建独立对象，不注册全局 JCA provider；载荷布局与失败语义同 AES-GCM。

`AES_128_GCM` 由 `Aes128GcmAlgorithm` 实现，与 `AesGcmAlgorithm` 共用包内 `AesGcmCipher`，差异仅在算法标识与 16 字节密钥长度。

`CHACHA20_POLY1305` 由 `ChaCha20Poly1305Algorithm` 实现：使用 JDK 原生 `Cipher.getInstance("ChaCha20-Poly1305")`，32 字节密钥（`SecretKeySpec(..., "ChaCha20")`）、12 字节随机 nonce（`IvParameterSpec`）、16 字节标签与信封头 AAD，载荷布局与失败语义同 AES-GCM。

### 7.2 `SymmetricAlgorithmRegistry`

- 构造输入是 Spring 收集的 `List<SymmetricAlgorithmProvider>`；
- 列表为空、存在 `null` provider、算法标识不合法或重复 → `CRYPTO_CONFIG_INVALID`；
- 内部保存 `Map<String, SymmetricAlgorithmProvider>`，按 `algorithmId` 查找；
- `require(algorithmId)` 未命中 → `CRYPTO_ALGORITHM_UNSUPPORTED`。

扩展新算法的时候：

1. 实现 `SymmetricAlgorithmProvider`（当前接口是**对称认证加密**语义，返回 `IV || ciphertext || tag` 载荷）；
2. 作为 Spring Bean 注册（或由 `CryptoAutoConfiguration` 的替代配置提供）；
3. 在 `identity-hub.crypto.symmetric.keys.<keyName>.algorithm` 使用新算法标识，并在 `materials` 中提供符合该算法要求的材料；
4. `SymmetricKeyRing` 按 provider 的 `keyLengthBytes()` 校验材料解码后的长度，新算法提供者只需声明正确的密钥长度，无需改动密钥环；
5. 后续如果要支持非对称签名、非对称加解密或 KEM，**不要修改 `SymmetricEncryptionService` 的文本加解密语义，也不要复用 `SymmetricAlgorithmProvider` 与对称密钥环**，应新增独立契约与服务，实现放在 `internal.asymmetric.algorithm.<算法>` 子包。

## 8. 密钥环实现细节

### 8.1 数据结构与缓存

```text
SymmetricKeyRing
 ├── settingsByName: Map<keyName, KeySettings>
 │     KeySettings(algorithm, activeKeyId, required, materials: Map<keyId, materialText>)
 └── resolvedMaterials: ConcurrentHashMap<VersionKey(keyName, keyId), byte[]>（长度按算法要求）
```

- 构造时把 `SymmetricKeyProperties.KeyDefinition` 复制成不可变 `KeySettings`，避免后续外部修改配置对象影响运行期；
- 解析材料时先判断 `materials[keyId]` 是否为空，再查 `resolvedMaterials` 缓存；缓存 miss 时 Base64 解码校验并 `putIfAbsent`；
- 解析失败不写入缓存，下次仍会失败关闭；
- 缓存的生命周期与 `SymmetricKeyRing` Bean 相同，配置更新需要重启应用（当前没有热刷新）。

### 8.2 加密与解密解析路径对比

```mermaid
flowchart LR
    subgraph ENC["加密路径"]
        A1["keyName"] --> A2["settingsByName.get(keyName)"]
        A2 --> A3["读取 settings.activeKeyId"]
        A3 --> A4["materials.get(activeKeyId)"]
        A4 --> A5["按算法长度校验并缓存材料"]
    end
    subgraph DEC["解密路径"]
        B1["keyName + envelope.keyId + envelope.algorithm"] --> B2["settingsByName.get(keyName)"]
        B2 --> B3{"algorithm 与配置一致?"}
        B3 -- 否 --> BX["ALGORITHM_UNSUPPORTED"]
        B3 -- 是 --> B4["materials.get(envelope.keyId)"]
        B4 --> B5["按算法长度校验并缓存材料（不回退 active）"]
    end
```

### 8.3 校验时机对照

| 阶段 | 校验内容 | 失败结果 |
|---|---|---|
| `SymmetricKeyRing` 构造 | 所有配置项名称/标识字符集、active-key-id 存在字段、materials keyId 字符集 | 上下文创建失败 |
| `SymmetricKeyRing` 构造（仅 `required=true`） | algorithm 已注册、active 版本材料非空、Base64 解码长度等于所声明算法密钥长度 | 上下文创建失败 |
| 加密时 | 逻辑密钥存在、active 版本存在且材料合法、算法已注册 | `CryptoException` |
| 解密时 | 信封格式、keyName 匹配、逻辑密钥存在、算法一致、keyId 版本存在且材料合法、GCM 认证 | `CryptoException` |

## 9. 调用方集成关系

### 9.1 数据字典

```text
DefaultDictionaryDefinitionService / DefaultDictionaryValueService
  └─ 依赖 TextCipher（dictionary-api 的 SPI）
        └─ DictionaryAutoConfiguration 注册默认 Bean：
              @ConditionalOnMissingBean(TextCipher.class)
              TextCipher textCipher(SymmetricEncryptionService encryptionService) {
                  return new CryptoTextCipher(encryptionService);
              }
                    └─ CryptoTextCipher.encrypt / decrypt
                          └─ encryptionService.encryptText / decryptText("dictionary", ...)
```

错误映射：

```text
CryptoException → DictionaryException(DictionaryErrors.CIPHER_FAILED, field=null, 固定安全 detail)
```

注意：

- `DictionaryAutoConfiguration` 的 `@AutoConfiguration(afterName = ...)` 列表包含 `com.cu.identityhub.host.crypto.internal.CryptoAutoConfiguration`，保证装配顺序可预期；
- 如果宿主自定义了 `TextCipher` Bean，`@ConditionalOnMissingBean(TextCipher.class)` 使默认 `CryptoTextCipher` 不创建，字典服务完全使用自定义实现；
- `dictionary` 是 `required=false`，所以字典模块在未配置密钥时也能启动，但一旦读写 `storageEncrypted=true` 的定义/值，`CryptoTextCipher` 会接收 `CryptoException` 并转为 `DICTIONARY_CIPHER_FAILED`；
- 非加密定义不经过 `TextCipher`，因此缺少字典密钥不影响普通字典功能。

调用流程图：

```mermaid
sequenceDiagram
    participant Svc as 字典服务
    participant Cipher as CryptoTextCipher
    participant Enc as SymmetricEncryptionService
    participant Ring as SymmetricKeyRing

    Svc->>Cipher: encrypt(plaintext)
    Cipher->>Enc: encryptText("dictionary", plaintext)
    Enc->>Ring: activeKey("dictionary")
    alt 密钥可用
        Ring-->>Enc: KeyMaterial(dict-vN)
        Enc-->>Cipher: ihc1.AES_256_GCM.dictionary.dict-vN.<...>
        Cipher-->>Svc: 信封字符串
    else 密钥缺失/非法
        Ring-->>Enc: CryptoException
        Enc-->>Cipher: CryptoException
        Cipher-->>Svc: DictionaryException(DICTIONARY_CIPHER_FAILED)
    end
```

### 9.2 `sp_code`

```text
SpCodeCipher(SymmetricEncryptionService encryptionService, ObjectMapper objectMapper)
  ├─ encrypt(SpCodePayload payload)
  │    ├─ objectMapper.writeValueAsString(payload)
  │    ├─ encryptionService.encryptText("sp-code", json)
  │    └─ 失败：序列化 → RuntimeException("Failed to serialize SpCodePayload to JSON")
  │            加密 CryptoException → RuntimeException("Failed to encrypt spCode")
  └─ decrypt(String spCode)
       ├─ encryptionService.decryptText("sp-code", spCode)
       ├─ objectMapper.readValue(json, SpCodePayload.class)
       └─ 任意异常 → IllegalArgumentException("Invalid or tampered spCode")
```

流程特点：

- `SpCodeCipher` 不再持有密钥、不直接使用 `Cipher`，只负责 JSON 序列化和 `sp-code` 逻辑密钥名的绑定；
- `sp-code` 密钥 `required=true`，所以缺失/非法材料时 `SymmetricKeyRing` 在启动阶段就失败，不会等到登录时才发现；
- `decrypt` 刻意捕获所有异常并抛固定文案、不附带 cause，避免把 JSON 内容、密文或底层错误泄露到日志/响应；上层依赖现有行为将非法 `sp_code` 映射为登录流程错误。

```mermaid
sequenceDiagram
    participant Login as LoginServiceImpl / 调用方
    participant Sp as SpCodeCipher
    participant Json as ObjectMapper
    participant Enc as SymmetricEncryptionService

    Login->>Sp: encrypt(payload)
    Sp->>Json: writeValueAsString(payload)
    Json-->>Sp: json
    Sp->>Enc: encryptText("sp-code", json)
    Enc-->>Sp: ihc1.AES_256_GCM.sp-code.spcode-v1.<...>
    Sp-->>Login: spCode 信封

    Login->>Sp: decrypt(spCode)
    Sp->>Enc: decryptText("sp-code", spCode)
    alt 解密与 JSON 均成功
        Enc-->>Sp: json
        Sp->>Json: readValue(json, SpCodePayload.class)
        Json-->>Sp: payload
        Sp-->>Login: SpCodePayload
    else 任一失败
        Enc-->>Sp: CryptoException / JSON 异常
        Sp-->>Login: IllegalArgumentException("Invalid or tampered spCode")
    end
```

## 10. 测试对应关系

| 测试类 | 覆盖点 |
|---|---|
| `SymmetricEnvelopeCodecTest` | 信封编解码、AAD 头、段数/版本/令牌/Base64URL/短载荷/非法输入 |
| `AesGcmAlgorithmTest` | 随机 IV、相同明文不同密文、AAD 绑定、篡改标签/AAD、非法密钥、短载荷 |
| `Aes128GcmAlgorithmTest` | 16 字节密钥通过/32 字节拒绝、随机 IV、AAD 绑定、篡改标签/AAD、短载荷 |
| `Sm4GcmAlgorithmTest` | 16 字节密钥通过/32 字节拒绝、随机 IV、AAD 绑定、篡改标签/AAD、短载荷 |
| `ChaCha20Poly1305AlgorithmTest` | 32 字节密钥通过/16 字节拒绝、随机 nonce、AAD 绑定、篡改标签/AAD、短载荷 |
| `SymmetricKeyRingTest` | optional 懒校验、required 启动失败（缺材料/坏 Base64/长度不符/未知算法）、按算法密钥长度校验、版本轮转与历史版本、无 active 回退、非法配置结构 |
| `DefaultSymmetricEncryptionServiceTest` | 信封字段、新算法 `ihc1.<algorithm>` 信封往返、历史版本解密、删除旧版本失败、头/载荷篡改、同材料版本切换仍因 AAD 失败、跨逻辑密钥隔离、空明文、错误消息不泄露密钥/明文/密文 |
| `CryptoAutoConfigurationTest` | 默认对称/非对称/签名 provider 注册、三类服务可选/required 密钥校验与缺失行为、纯验签公钥配置、旧配置前缀不被绑定且使用时失败、自定义对称/非对称/签名服务覆盖、额外 provider 注册分发、四类服务共存 |
| `CryptoArchitectureTest` | api 无框架/算法库依赖、api 不引用 internal、common 不依赖 symmetric/asymmetric/signature、symmetric/asymmetric/signature 相互隔离、impl 不依赖业务域/插件 |
| `AsymmetricEnvelopeCodecTest` | `iha1` 信封编解码、信封头/AAD 还原、段数/版本/令牌/Base64URL/空载荷与非法输入拒绝 |
| `AsymmetricKeyRingTest` | optional 懒校验、required 启动失败（缺材料/坏 Base64/公私钥不匹配/不完整/未知算法）、多版本轮转与不回退、非法配置结构、算法注册表校验 |
| `RsaOaepSha256AlgorithmTest` | 往返与随机密文、OAEP label 头绑定、明文上限 190 字节与超限拒绝、公私钥不匹配、弱密钥/非法 DER、错误密钥与篡改失败 |
| `Sm2EncryptionAlgorithmTest` | 往返与 C1C3C2 布局/C1 前缀、命名曲线密钥解析、C1/C3/C2 篡改失败、错误密钥/不匹配/非 SM2 曲线/非法 DER 拒绝 |
| `DefaultAsymmetricEncryptionServiceTest` | `iha1` 信封字段、两种算法往返、版本轮转/删除失败、头与载荷篡改、RSA 同材料 keyId 头绑定、跨密钥隔离、空明文、未知算法、错误材料与错误消息脱敏 |
| `SignatureEnvelopeCodecTest` | `ihs1` 信封编解码、信封头还原、签名输入帧 `header || 0x00 || plaintext`、段数/版本/令牌/Base64URL/空签名拒绝 |
| `SignatureKeyRingTest` | 纯验签公钥、active 签名/历史版本验签、required 全版本启动校验、optional 懒校验、Base64/DER 非法、公私钥不匹配、算法不匹配、配置结构校验与签名算法注册表校验 |
| `RsaPssSha256SignatureAlgorithmTest` | 仅公钥解析、签名验签往返与随机化、签名长度、原文/信封头/签名篡改、公私钥不匹配、弱密钥/非 RSA/非法 DER 拒绝 |
| `Sm2Sm3SignatureAlgorithmTest` | 仅公钥解析、SM2 签名验签往返与随机化、ASN.1 DER `(r,s)` 编码、原文/信封头/签名/截断 DER 篡改、公私钥不匹配、非 `sm2p256v1`/非 SM2/非法 DER 拒绝 |
| `DefaultSignatureServiceTest` | `ihs1` 信封字段、两种算法签名验签往返、版本轮转与纯验签配置、删除旧版本失败、头/签名/原文/算法/keyName 篡改、同材料 keyId 绑定、空原文、未知算法、错误材料与错误消息脱敏 |
| `DictionaryAutoConfigurationTest` / `DefaultDictionaryValueServiceTest` | 字典默认 `CryptoTextCipher`、`ihc1.` 落库、缺少 dictionary 密钥时仅加密定义失败、自定义 `TextCipher` 覆盖 |
| `SpCodeCipherTest` | `ihc1.AES_256_GCM.sp-code` 信封、JSON 往返、篡改/非法密文固定异常文案 |

局部验证命令：

```bash
mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test
mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl checkstyle:check
mvn -q -pl :identity-hub-dictionary-impl -am test
mvn -q -pl :identity-hub-sso-impl -am test
```

真实运行环境还需按 `AGENTS.md` 设置 MySQL 测试环境变量；Docker 相关契约测试按既有规则在没有 Docker 时跳过。

## 11. 非对称加密实现

### 11.1 契约与包边界

- 契约 `AsymmetricEncryptionService` 与 `SymmetricEncryptionService` 同处 `com.cu.identityhub.host.crypto`，复用 `CryptoException` / `CryptoErrors`，但实现、密钥模型与信封完全独立。
- 服务层 `internal.asymmetric`：`AsymmetricKeyProperties`、`AsymmetricKeyRing`、`AsymmetricEnvelopeCodec`、`DefaultAsymmetricEncryptionService`。
- 算法层 `internal.asymmetric.algorithm`：`AsymmetricAlgorithmProvider`、`AsymmetricAlgorithmRegistry`、`AsymmetricKeyPair` 与子包 `rsa` / `sm2`。
- `CryptoArchitectureTest` 强制 `internal.symmetric..` 与 `internal.asymmetric..` 双向互不依赖；`internal.common.CryptoTokenFormat` 只放 token/Base64URL 纯格式工具，不抽象通用密钥环或信封。

### 11.2 `iha1` 信封与头绑定

- 格式 `iha1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>`，复用 `CryptoTokenFormat` 的令牌与无填充 Base64URL 约定，不使用对称信封的 29 字节最小载荷假设（非对称载荷最小 1 字节，具体长度由算法校验）。
- `AsymmetricEnvelopeCodec` 只做格式/令牌/Base64URL/非空校验并还原信封头字节；不持有密钥，不解释算法载荷结构。
- `RSA_OAEP_SHA256`：信封头 UTF-8 字节作为 `OAEPParameterSpec` 的 `PSource.PSpecified`（OAEP label）参与加解密，头任一字段被改都会解密失败；同时固定 `SHA-256` 摘要与 `MGF1-SHA-256`。
- `SM2`：SM2 标准没有 AAD/label 参数，provider 保留 `headerBytes` 参数但不参与算法运算；头绑定由服务层 keyName 一致校验、`AsymmetricKeyRing` 算法/版本严格匹配以及 SM2 自身 C3 摘要校验共同承担，因此不同密钥版本应使用不同密钥对。
- 解密时先检查入参 `keyName` 与信封一致，再按 keyName+keyId+algorithm 查找密钥版本；版本缺失或算法不匹配分别报 `KEY_UNAVAILABLE` / `ALGORITHM_UNSUPPORTED`，不回退 active 或其它算法。

### 11.3 密钥环与配置校验

- `AsymmetricKeyProperties` 绑定 `identity-hub.crypto.asymmetric.keys.<keyName>`，`materials.<keyId>` 下含 `private-key` 与 `public-key` 两个 Base64 文本字段。
- `AsymmetricKeyRing` 构造时校验 keyName/algorithm/active-key-id/keyId 均为合法令牌；`materials` 值缺失或私钥公钥均为空视为版本不可用（`KEY_UNAVAILABLE`），仅一侧为空视为材料不完整（`KEY_INVALID`）。
- 材料文本先做标准 Base64 解码，再交给算法 provider 的 `parseKeyPair(privateDer, publicDer)` 校验：RSA 检查 PKCS#8 为 `RSAPrivateCrtKey`、SPKI 为 `RSAPublicKey`、模长 ≥ 2048 且模数与公钥指数一致；SM2 检查解析结果为 EC 参数、曲线为 `sm2p256v1`，并以 `Q = [d]G` 验证公钥点匹配。
- 解析结果按 `(keyName, keyId)` 缓存在 `AsymmetricKeyRing` 内部（`ConcurrentHashMap` + `putIfAbsent`），不暴露给调用方或日志；`required=true` 的逻辑密钥在构造期解析 active 版本，失败阻断启动，`required=false` 首次使用时解析并失败关闭。
- `AsymmetricKeyRing` 的 active 版本用于加密，解密严格按信封 keyId 取对应版本，绝不回退 active 或其他密钥。

### 11.4 加解密执行流程

```text
encryptText(keyName, plaintext)
  -> 校验 plaintext 非空
  -> AsymmetricKeyRing.activeKey(keyName)（解析 active 版本密钥对）
  -> AsymmetricAlgorithmRegistry.require(algorithm)
  -> AsymmetricEnvelopeCodec.header(algorithm, keyName, keyId)
  -> provider.encrypt(keyPair, plaintext UTF-8, header UTF-8)
  -> AsymmetricEnvelopeCodec.encode(...) 返回 iha1 信封

decryptText(keyName, ciphertext)
  -> AsymmetricEnvelopeCodec.decode(ciphertext)
  -> 校验入参 keyName 与信封 keyName 一致
  -> AsymmetricKeyRing.decryptKey(keyName, keyId, algorithm)（算法一致、版本命中）
  -> AsymmetricAlgorithmRegistry.require(algorithm)
  -> provider.decrypt(keyPair, payload, header UTF-8)
  -> UTF-8 解码返回原明文
```

`AsymmetricAlgorithmProvider` 不感知信封字符串、逻辑密钥名与配置，只处理纯块原语和密钥解析；provider 失败统一抛固定安全 detail 的 `CryptoException`（密钥材料非法 `KEY_INVALID`、加密失败 `ENCRYPT_FAILED`、解密失败 `DECRYPT_FAILED`），不泄露密钥、明文或密文。

### 11.5 算法实现要点

- `RsaOaepSha256Algorithm`（`algorithmId = RSA_OAEP_SHA256`）：JDK `KeyFactory.getInstance("RSA")` 解析 PKCS#8 / X.509 SPKI；`Cipher.getInstance("RSA/ECB/OAEPPadding")` 并显式传入 `OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified(headerBytes))`；明文上限按模长计算 `k - 2 * 32 - 2`，超限报 `ENCRYPT_FAILED`，不截断、不切换混合加密；密文长度必须等于模数字节数，`BadPaddingException` 等统一映射 `DECRYPT_FAILED`。
- `Sm2EncryptionAlgorithm`（`algorithmId = SM2`）：BouncyCastle `GMNamedCurves.getByName("sm2p256v1")` 构造 `ECDomainParameters`；`PrivateKeyFactory.createKey` / `PublicKeyFactory.createKey` 解析 PKCS#8 / SPKI，校验椭圆曲线域并推导公钥点验证密钥对；`SM2Engine(SM2Engine.Mode.C1C3C2)` + `ParametersWithRandom`，密文布局为 `C1 || C3 || C2`（C1 保持未压缩点 `04` 前缀），`InvalidCipherTextException` 统一映射 `DECRYPT_FAILED`；不调用 `Security.addProvider`，不注册全局 JCA provider。

### 11.6 自动配置、扩展点与混合加密接口

- `CryptoAutoConfiguration` 额外注册 `RsaOaepSha256Algorithm`、`Sm2EncryptionAlgorithm`（均 `@ConditionalOnMissingBean` 具体类型）、共享 `AsymmetricAlgorithmRegistry` / `AsymmetricKeyRing` 与 `AsymmetricEncryptionService`（`@ConditionalOnMissingBean(AsymmetricEncryptionService.class)`）；无任何非对称逻辑密钥配置时启动无副作用。
- 扩展新非对称算法：实现 `AsymmetricAlgorithmProvider` 并注册为 Bean，在配置中使用新算法标识；`AsymmetricAlgorithmRegistry` 构造期拒绝空列表、非法标识与重复标识（`CRYPTO_CONFIG_INVALID`），未知标识报 `ALGORITHM_UNSUPPORTED`。
- 混合加密不新增密钥类型，复用 `AsymmetricKeyRing` 中 RSA/SM2 密钥对做 DEK wrap/unwrap，复用 `SymmetricAlgorithmProvider` 做正文加密；编排在独立 `internal.hybrid` 包与 `HybridEncryptionService` 契约中实现，详见第 12 节。`AsymmetricKeyRing.activeKey/decryptKey` 与 `ResolvedKey` 已对模块内公开，供混合服务只读复用；`symmetric` 与 `asymmetric` 本身继续保持隔离，不修改既有 `iha1` 纯算法信封语义。

## 12. 混合加密实现

### 12.1 契约与包边界

- 契约 `HybridEncryptionService` 与另外两个服务同处 `com.cu.identityhub.host.crypto`，复用 `CryptoException` / `CryptoErrors`，不新增错误码。
- 包结构：`internal.hybrid` 下 `HybridKeyProperties`、`HybridEnvelopeCodec`、`DefaultHybridEncryptionService`；不复制密钥材料，不新增密钥环。
- 依赖规则：`internal.hybrid..` 允许依赖 `internal.symmetric..`、`internal.asymmetric..`、`internal.common..`；ArchUnit 强制 `common`、`symmetric`、`asymmetric` 均不得依赖 `internal.hybrid..`，既有对称/非对称双向隔离规则保留。

### 12.2 `ihh1` 信封与载荷布局

- 格式 `ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<base64url(payload)>`；`HybridEnvelopeCodec` 校验六段结构、版本、token 字符集、无填充 Base64URL 与长度前缀切分，不复用对称/非对称编解码器的载荷最小长度假设。
- 载荷 `uint16 大端 wrappedLen || wrappedDEK || 对称载荷`：`wrappedLen` 范围 1..65535，编码时超限抛 `ENVELOPE_INVALID`；`wrappedDEK` 为封装 provider 输出，对称载荷为内容 provider 输出 `IV || ciphertext || tag`；解码拒绝 `wrappedLen = 0`、长度超出剩余字节或切分后对称载荷为空。
- 信封头 `ihh1.wrapAlgorithm.contentAlgorithm.keyName.keyId` 的 UTF-8 字节同时作为封装 provider 的 `headerBytes`（RSA 为 OAEP label）与内容 AAD 的前缀；内容 AAD 为 `headerBytes || wrappedDEK`，保证 RSA label 与 SM2 AAD 场景下信封头、封装 DEK 与正文都被完整绑定。

### 12.3 配置校验与内容算法选择

- `HybridKeyProperties` 绑定 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm`，仅保存内容算法标识；`DEFAULT_CONTENT_ALGORITHM = AES_256_GCM`，未配置或空白值回退默认。
- `DefaultHybridEncryptionService` 构造时遍历配置：校验 keyName 为合法令牌、`AsymmetricKeyRing.hasKey(keyName)` 为真、显式内容算法为合法令牌且 `SymmetricAlgorithmRegistry.require` 可找到，任一失败抛 `CRYPTO_CONFIG_INVALID`；校验通过的显式配置复制为不可变 map，不在运行期读取可变属性对象。
- 加密时按 keyName 查显式内容算法或默认 `AES_256_GCM`；解密时按信封 `contentAlgorithm` 调用 `SymmetricAlgorithmRegistry.require`，不要求等于当前配置——信封头已被 AAD/OAEP label 绑定，篡改会导致认证失败，因此允许切换内容算法后旧密文仍按原算法解密；对应 provider 被移除后旧密文自然失败关闭。

### 12.4 加解密执行流程

```text
encryptText(keyName, plaintext)
  -> 校验 
  非空（ENCRYPT_FAILED）
  -> AsymmetricKeyRing.activeKey(keyName) 取 active 版本 ResolvedKey
  -> 取内容算法（显式配置或默认 AES_256_GCM）并 require 对称 provider
  -> AsymmetricAlgorithmRegistry.require(wrapAlgorithm) 取封装 provider
  -> 拼装 header = ihh1.wrapAlgorithm.contentAlgorithm.keyName.keyId
  -> SecureRandom 生成 contentProvider.keyLengthBytes() 字节一次性 DEK
  -> wrapProvider.encrypt(keyPair, dek, headerBytes) 得 wrappedDEK（校验非空且 <= 65535）
  -> contentProvider.encrypt(dek, plaintext UTF-8, headerBytes || wrappedDEK) 得对称载荷
  -> HybridEnvelopeCodec.encode(...) 返回 ihh1 信封；finally 清零 DEK

decryptText(keyName, ciphertext)
  -> HybridEnvelopeCodec.decode(ciphertext) 校验格式与长度前缀切分
  -> 校验入参 keyName 与信封 keyName 一致（ENVELOPE_INVALID）
  -> SymmetricAlgorithmRegistry.require(envelope.contentAlgorithm)（ALGORITHM_UNSUPPORTED）
  -> AsymmetricKeyRing.decryptKey(keyName, keyId, wrapAlgorithm) 严格匹配配置与保留版本
  -> AsymmetricAlgorithmRegistry.require(wrapAlgorithm)
  -> wrapProvider.decrypt(keyPair, wrappedDEK, headerBytes) 解封 DEK
  -> 校验 DEK 长度等于 contentProvider.keyLengthBytes()（不符 DECRYPT_FAILED）
  -> contentProvider.decrypt(dek, symmetricPayload, headerBytes || wrappedDEK)
  -> UTF-8 解码返回原明文；finally 清零 DEK
```

- 加密/解密均只使用 provider 纯原语，不把混合逻辑写入对称或非对称 provider；`RSA_OAEP_SHA256` 的明文上限只作用于被封装的 DEK（16/32 字节），因此正文不受 190 字节限制。
- 任一步骤失败都抛固定安全 detail 的 `CryptoException`，不包含 DEK、密钥材料、明文或完整密文；`finally` 对 DEK 字节数组尽力清零。

### 12.5 自动装配与扩展点

- `CryptoAutoConfiguration` 启用 `HybridKeyProperties` 绑定，注册 `HybridEncryptionService`（`@ConditionalOnMissingBean(HybridEncryptionService.class)`），注入共享的 `AsymmetricKeyRing`、`AsymmetricAlgorithmRegistry` 与 `SymmetricAlgorithmRegistry`，因此无需额外 provider Bean，也无配置时启动无副作用。
- 扩展封装算法：实现 `AsymmetricAlgorithmProvider` 并注册 Bean，在 `identity-hub.crypto.asymmetric.keys.<keyName>` 中使用新算法标识；混合层自动复用。
- 扩展内容算法：实现 `SymmetricAlgorithmProvider` 并注册 Bean，在 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm` 选用；解密按信封算法标识分发，未知标识失败关闭。

## 13. 签名与验签实现

### 13.1 契约与包边界

- 契约 `SignatureService` 与另外三个服务同处 `com.cu.identityhub.host.crypto`，方法为 `signText(keyName, plaintext)`（返回 `ihs1` 签名信封）与 `verifyText(keyName, plaintext, signature)`（验签失败抛归一化 `CryptoException`，不返回 boolean）；新增 `CryptoErrors.SIGN_FAILED` 与 `CryptoErrors.SIGNATURE_INVALID`。
- 服务层 `internal.signature`：`SignatureKeyProperties`、`SignatureKeyRing`、`SignatureEnvelopeCodec`、`DefaultSignatureService`。
- 算法层 `internal.signature.algorithm`：`SignatureAlgorithmProvider`、`SignatureAlgorithmRegistry`、`SignatureKeyMaterial` 与子包 `rsa` / `sm2`。
- 依赖规则：`internal.signature..` 与 `internal.symmetric..`、`internal.asymmetric..`、`internal.hybrid..` 双向互不依赖；`internal.common` 不依赖签名实现；签名密钥配置与加解密密钥配置独立，不复用 `AsymmetricKeyRing` 或 `SymmetricKeyRing`，也不复用 OIDC/SAML 插件签名密钥管理。

### 13.2 `ihs1` 信封与签名输入帧

- 格式 `ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>` 五段，复用 `CryptoTokenFormat` 的 token 字符集与无填充 Base64URL；载荷最小 1 字节，只做格式/版本/令牌/编码校验，不持有密钥、不签名验签。
- 签名输入帧固定为 `headerBytes || 0x00 || UTF-8(plaintext)`，其中 `headerBytes = UTF-8("ihs1.<algorithm>.<keyName>.<keyId>")`；信封头 token 不含 NUL，分隔无歧义。`SignatureEnvelopeCodec` 同时提供头重建与输入帧构造，`ParsedEnvelope.signingInput(plaintext)` 用于验签侧重建相同字节。
- 验签流程：`SignatureEnvelopeCodec.decode` → 校验调用方 `keyName` 与信封一致（不一致 `ENVELOPE_INVALID`）→ `SignatureKeyRing.verifyKey(keyName, keyId, algorithm)` 校验算法一致与版本存在 → 注册表取 provider → `provider.verify(publicKey, signedBytes, signature)`；任一步失败失败关闭，不回退 active 或其它版本/算法。
- 签名流程：校验原文非空（否则 `SIGN_FAILED`）→ `SignatureKeyRing.signingKey(keyName)` 要求 active 存在且带私钥 → 按配置算法注册表取 provider → 拼装头与 `signedBytes` → `provider.sign(privateKey, signedBytes)` → `SignatureEnvelopeCodec.encode(...)`。

### 13.3 密钥环与配置校验

- `SignatureKeyProperties` 绑定 `identity-hub.crypto.signature.keys.<keyName>`，每个版本 `public-key` 必填、`private-key` 可选；`active-key-id` 可省略以支持纯验签公钥配置。
- `SignatureKeyRing` 构造时校验 keyName/algorithm/keyId 为合法 token（否则 `CONFIG_INVALID`）；`active-key-id` 若配置必须为合法 token。材料文本先做标准 Base64 解码（公钥必填、私钥非空时可解码），再交给 `provider.parseKeyMaterial(privateDerOrNull, publicDer)` 校验算法、强度与配对关系。
- `required=true` 时在构造期校验全部已声明版本材料；材料为空报 `KEY_UNAVAILABLE`，版本公钥为空/Base64 或 DER 非法/公私钥不匹配/强度不足报 `KEY_INVALID`；若配置 `active-key-id` 还要求该版本具备合法私钥（缺私钥报 `KEY_UNAVAILABLE`）。`required=false` 延迟到首次使用并按需解析缓存。
- 解析结果按 `(keyName, keyId)` 缓存在 `SignatureKeyRing` 内部（`ConcurrentHashMap` + `putIfAbsent`），仅暴露 `hasPrivateKey()`；不对外暴露私钥材料或输出日志。`signingKey` 只取 active 版本并要求 `hasPrivateKey()`，`verifyKey` 按信封 keyId 严格取保留版本，不回退 active。

### 13.4 签名与验签执行流程

```text
signText(keyName, plaintext)
  -> 校验 plaintext 非空（SIGN_FAILED）
  -> SignatureKeyRing.signingKey(keyName) 取 active 版本 ResolvedKey（必须带私钥）
  -> SignatureAlgorithmRegistry.require(algorithm)
  -> header = SignatureEnvelopeCodec.header(algorithm, keyName, keyId)
  -> signedBytes = header UTF-8 || 0x00 || plaintext UTF-8
  -> provider.sign(material, signedBytes)
  -> SignatureEnvelopeCodec.encode(...) 返回 ihs1 信封

verifyText(keyName, plaintext, signature)
  -> 校验 plaintext 非空（SIGNATURE_INVALID）
  -> SignatureEnvelopeCodec.decode(signature)（ENVELOPE_INVALID）
  -> 校验入参 keyName 与信封 keyName 一致（ENVELOPE_INVALID）
  -> SignatureKeyRing.verifyKey(keyName, keyId, algorithm)（算法不匹配 ALGORITHM_UNSUPPORTED、版本缺失 KEY_UNAVAILABLE）
  -> SignatureAlgorithmRegistry.require(algorithm)
  -> signedBytes = 重建信封头 UTF-8 || 0x00 || plaintext UTF-8
  -> provider.verify(material, signedBytes, envelope.signature())（失败 SIGNATURE_INVALID）
```

- `SignatureAlgorithmProvider` 不感知信封字符串、逻辑密钥名与配置，只负责密钥解析、纯签名字节操作；provider 失败统一抛固定安全 detail 的 `CryptoException`（密钥非法 `KEY_INVALID`、密钥不可用 `KEY_UNAVAILABLE`、签名失败 `SIGN_FAILED`、验签失败 `SIGNATURE_INVALID`），不泄露私钥、原文或签名值。
- 签名头通过输入帧绑定，而不是算法原生 AAD；两种算法都不做外部协议适配或防重放，微服务接入层需自行规范化签名原文并校验时间戳/nonce。

### 13.5 算法实现要点

- `RsaPssSha256SignatureAlgorithm`（`algorithmId = RSA_PSS_SHA256`）：JCA `KeyFactory("RSA")` 解析可选 PKCS#8 私钥与必填 X.509 SPKI 公钥；RSA 模长 ≥ 2048 位；同时提供公私钥时校验模数与公钥指数匹配；`Signature.getInstance("RSASSA-PSS")` 显式 `PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, 32, 1)`，签名使用 `SecureRandom`，验签前校验签名长度等于模数字节数，非法/截断/异常统一 `SIGNATURE_INVALID`。
- `Sm2Sm3SignatureAlgorithm`（`algorithmId = SM2_SM3`）：BouncyCastle `PrivateKeyFactory` / `PublicKeyFactory` 解析 PKCS#8 / SPKI；校验 `sm2p256v1` 曲线域、私钥标量范围，有私钥时以 `Q = [d]G` 校验配对；`SM2Signer(StandardDSAEncoding.INSTANCE)` 输出 ASN.1 DER `(r, s)`；签名使用 `new ParametersWithID(new ParametersWithRandom(privateKey, secureRandom), DEFAULT_USER_ID)`（外层必须为 `ParametersWithID`），验签使用 `ParametersWithID(publicKey, DEFAULT_USER_ID)`；固定用户 ID `1234567812345678`，不注册全局 JCA provider。

### 13.6 自动装配与扩展点

- `CryptoAutoConfiguration` 启用 `SignatureKeyProperties`，注册 `RsaPssSha256SignatureAlgorithm`、`Sm2Sm3SignatureAlgorithm`（`@ConditionalOnMissingBean` 具体类型）、共享 `SignatureAlgorithmRegistry` / `SignatureKeyRing` 与 `SignatureService`（`@ConditionalOnMissingBean(SignatureService.class)`）；无任何签名密钥配置时启动无副作用，不影响既有对称/非对称/混合服务。
- 扩展签名算法：实现 `SignatureAlgorithmProvider` 并注册 Bean，在 `identity-hub.crypto.signature.keys.<keyName>.algorithm` 使用新算法标识；注册表构造期拒绝空列表、非法标识与重复标识（`CRYPTO_CONFIG_INVALID`），未知标识报 `ALGORITHM_UNSUPPORTED`。
- 外部协议适配（JWS、HTTP Signature、自定义 SM2 用户 ID、PKCS1v1.5 等）不在 provider 内硬编码；需要时在独立接入层转换或新增算法提供者与 OpenSpec 变更，不改变既有 `RSA_PSS_SHA256` / `SM2_SM3` 语义。
