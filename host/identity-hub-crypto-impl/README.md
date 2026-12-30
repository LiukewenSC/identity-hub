# identity-hub-crypto-impl 实现说明

> 面向开发者：说明统一加密模块的代码结构、调用关系、装配流程与加解密执行流程。面向使用者的密钥、配置与运维说明见 [`docs/统一加密服务.md`](../../docs/统一加密服务.md)。

## 1. 模块与文件地图

```text
host/
├── identity-hub-crypto-api/                    契约模块（零框架依赖）
│   └── src/main/java/com/cu/identityhub/host/crypto/
│       ├── SymmetricEncryptionService.java     对称 encryptText / decryptText
│       ├── CryptoException.java                归一化异常（继承 IdentityHubException）
│       └── CryptoErrors.java                   稳定错误码定义
│
└── identity-hub-crypto-impl/                   实现与装配模块
    ├── src/main/java/com/cu/identityhub/host/crypto/internal/
    │   ├── CryptoAutoConfiguration.java        共享自动装配入口
    │   ├── common/
    │   │   └── CryptoTokenFormat.java          token 字符集 / Base64URL 纯格式工具
    │   └── symmetric/
    │       ├── SymmetricKeyProperties.java     @ConfigurationProperties 绑定
    │       ├── SymmetricKeyRing.java           密钥环：配置校验 / 版本解析 / 材料缓存
    │       ├── SymmetricEnvelopeCodec.java     信封格式编解码与校验
    │       ├── DefaultSymmetricEncryptionService.java 对称服务编排
    │       └── algorithm/
    │           ├── SymmetricAlgorithmProvider.java  对称认证加密算法 SPI
    │           ├── SymmetricAlgorithmRegistry.java  对称算法标识注册与分发
    │           ├── aes/
    │           │   ├── AesGcmAlgorithm.java        默认 AES-256-GCM 实现
    │           │   ├── Aes128GcmAlgorithm.java     AES-128-GCM 实现
    │           │   └── AesGcmCipher.java           包内共享的 JDK AES-GCM 运算
    │           ├── sm4/
    │           │   └── Sm4GcmAlgorithm.java        国密 SM4-GCM 实现（BouncyCastle 轻量 API）
    │           └── chacha/
    │               └── ChaCha20Poly1305Algorithm.java  ChaCha20-Poly1305 实现（JDK 原生）
    ├── src/main/resources/META-INF/spring/
    │   └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── src/test/java/com/cu/identityhub/host/crypto/
        ├── CryptoArchitectureTest.java
        └── internal/
            ├── CryptoAutoConfigurationTest.java
            └── symmetric/
                ├── SymmetricEnvelopeCodecTest.java
                ├── SymmetricKeyRingTest.java
                ├── DefaultSymmetricEncryptionServiceTest.java
                └── algorithm/
                    ├── aes/
                    │   ├── AesGcmAlgorithmTest.java
                    │   └── Aes128GcmAlgorithmTest.java
                    ├── sm4/
                    │   └── Sm4GcmAlgorithmTest.java
                    └── chacha/
                        └── ChaCha20Poly1305AlgorithmTest.java
```

当前对称服务层（配置、密钥环、信封、服务）放在 `internal.symmetric`，对称算法按算法族放在 `internal.symmetric.algorithm.{aes,sm4,chacha}` 子包；`internal` 根包仅保留共享 `CryptoAutoConfiguration`，`internal.common` 只放跨对称/非对称复用的纯格式工具。

后续新增非对称算法（签名/验签、非对称加解密、KEM/密钥协商等）时：接口契约放在 `crypto-api`（例如独立的非对称服务接口），实现放在 `internal.asymmetric.algorithm.<算法>` 子包，使用各自独立的提供者接口与密钥/配置模型；不要复用对称文本加解密 `SymmetricEncryptionService` 或 `SymmetricAlgorithmProvider`，也不要混入当前对称信封与密钥环。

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
- `crypto-impl` 依赖 `crypto-api`、`spring-boot-autoconfigure` 与 BouncyCastle `bcprov-jdk18on`（仅 SM4-GCM 轻量 API 使用），不依赖任何业务域、插件或持久化模块。
- 业务模块只能依赖 `crypto-api`；`crypto-impl` 只允许 `identity-hub-starter` 作为编译依赖装配（测试作用域依赖不在此限制内）。

## 2. 类职责一览

| 类 | 可见性 | 职责 |
|---|---|---|
| `SymmetricEncryptionService` | public 接口 | 对外唯一文本加解密契约：`encryptText(keyName, plaintext)`、`decryptText(keyName, ciphertext)` |
| `CryptoException` | public 异常 | 携带归一化错误定义与固定安全 detail，不含密钥/明文/密文 |
| `CryptoErrors` | public 常量 | 定义 `CRYPTO_KEY_UNAVAILABLE`、`CRYPTO_KEY_INVALID`、`CRYPTO_ALGORITHM_UNSUPPORTED`、`CRYPTO_ENVELOPE_INVALID`、`CRYPTO_CONFIG_INVALID`、`CRYPTO_ENCRYPT_FAILED`、`CRYPTO_DECRYPT_FAILED` |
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
| `CryptoAutoConfiguration` | public 自动配置 | 注册默认 `AesGcmAlgorithm`、`Aes128GcmAlgorithm`、`Sm4GcmAlgorithm`、`ChaCha20Poly1305Algorithm` 与 `SymmetricEncryptionService`，启用 `SymmetricKeyProperties` 绑定 |

## 3. 启动装配流程

### 3.1 自动配置入口

`CryptoAutoConfiguration` 通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自注册，不依赖组件扫描：

```java
@AutoConfiguration
@EnableConfigurationProperties(SymmetricKeyProperties.class)
public class CryptoAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AesGcmAlgorithm.class)
    public AesGcmAlgorithm aesGcmAlgorithm() { ... }

    @Bean
    @ConditionalOnMissingBean(Aes128GcmAlgorithm.class)
    public Aes128GcmAlgorithm aes128GcmAlgorithm() { ... }

    @Bean
    @ConditionalOnMissingBean(Sm4GcmAlgorithm.class)
    public Sm4GcmAlgorithm sm4GcmAlgorithm() { ... }

    @Bean
    @ConditionalOnMissingBean(ChaCha20Poly1305Algorithm.class)
    public ChaCha20Poly1305Algorithm chaCha20Poly1305Algorithm() { ... }

    @Bean
    @ConditionalOnMissingBean(SymmetricEncryptionService.class)
    public SymmetricEncryptionService symmetricEncryptionService(
            SymmetricKeyProperties properties,
            List<SymmetricAlgorithmProvider> providers) {
        SymmetricAlgorithmRegistry registry = new SymmetricAlgorithmRegistry(providers);
        SymmetricKeyRing keyRing = new SymmetricKeyRing(properties, registry);
        return new DefaultSymmetricEncryptionService(keyRing, registry);
    }
}
```

装配要点：

1. `@EnableConfigurationProperties(SymmetricKeyProperties.class)` 绑定 YAML 中 `identity-hub.crypto.symmetric.*`；
2. Spring 收集所有 `SymmetricAlgorithmProvider` Bean（默认四个算法提供者 `AesGcmAlgorithm`、`Aes128GcmAlgorithm`、`Sm4GcmAlgorithm`、`ChaCha20Poly1305Algorithm` 加上用户/测试额外注册的 provider）；
3. `SymmetricAlgorithmRegistry` 构造时校验列表非空、算法标识合法且不重复，重复抛 `CRYPTO_CONFIG_INVALID`；
4. `SymmetricKeyRing` 构造时做结构校验并对 `required=true` 的逻辑密钥执行启动期校验；
5. 宿主声明自定义 `SymmetricEncryptionService` Bean 可完全替换默认实现；额外算法可注册自定义 `SymmetricAlgorithmProvider` Bean。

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
| `CryptoAutoConfigurationTest` | 默认四 provider 注册、可选/required 密钥按算法长度校验、可选密钥缺失可启动且使用时失败、required 缺失/非法启动失败、旧配置前缀不被绑定且使用时失败、自定义 `SymmetricEncryptionService` 覆盖、额外 provider 注册分发、重复 provider 配置错误 |
| `CryptoArchitectureTest` | api 无框架/算法库依赖、api 不引用 internal、common 不依赖 symmetric/asymmetric、symmetric 不依赖 asymmetric、impl 不依赖业务域/插件 |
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
