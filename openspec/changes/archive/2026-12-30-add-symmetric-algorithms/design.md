# Design

## Context

动机与范围见 `proposal.md`，行为契约见 `specs/crypto-service/spec.md`。当前实现背景：

- 统一加密域只有 `AES_256_GCM` 一个算法提供者（`AesGcmAlgorithm`，JDK `AES/GCM/NoPadding`），信封格式 `ihc1.<algorithm>.<keyName>.<keyId>.<base64url(12B IV || ciphertext || 16B tag)>`，信封头作为 AAD。
- `CryptoKeyRing` 的密钥材料长度校验写死为 32 字节，未调用 `CryptoAlgorithmProvider.keyLengthBytes()`；`EnvelopeCodec` 最小载荷长度固定为 12 + 16 + 1 = 29 字节。
- 算法按逻辑密钥配置（`identity-hub.crypto.keys.<keyName>.algorithm`），解密要求信封算法与配置一致；现有 `dictionary`（`required=false`）与 `sp-code`（`required=true`）均保持 `AES_256_GCM`。
- 仓库已按约定仅在 SAML 插件中使用 `org.bouncycastle:bcprov-jdk18on:1.86`；当前 `crypto-impl` 不引外部加密库，`crypto-api` 公共包由 ArchUnit 禁止依赖 `org.bouncycastle`。

## Goals / Non-Goals

**Goals:**

- 新增 `AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305` 三个默认算法提供者，与既有 `AES_256_GCM` 一起按信封算法标识分发。
- 密钥材料长度校验改为按逻辑密钥声明的算法（`keyLengthBytes()`）决定，启动期与运行期校验统一。
- SM4 使用已入仓的 BouncyCastle 1.86 实现，不全局注册 JCA provider；其余新算法使用 JDK 原生实现。
- 既有 `ihc1` 信封、配置结构、`dictionary` / `sp-code` 配置与密文完全不变。

**Non-Goals:**

- 不把算法下沉到 keyId 级，不支持同一逻辑密钥混用多算法或切换算法，不做旧密文迁移/重加密。
- 不改变 `CryptoAlgorithmProvider` 的方法签名与载荷布局约定，不引入 `ihc2` 或按算法变长 nonce/tag 的通用化。
- 不加入 CBC+HMAC、XChaCha20-Poly1305、Camellia/ARIA、3DES/RC4 等其它算法。
- 非对称、后量子、签名/KEM 与插件内部加解密不在本期。

## Decisions

### 1. 算法提供者与实现选型

四个内置算法共享同一 AEAD 语义：12 字节每次随机生成的 nonce、16 字节认证标签、AAD = 信封头、载荷 `nonce || ciphertext || tag`，因此 `EnvelopeCodec` 与 `CryptoAlgorithmProvider` 契约均不改动，只在 `crypto-impl` 内部新增/调整实现：

| 算法标识 | 密钥长度 | 实现 | 要点 |
|---|---|---|---|
| `AES_256_GCM`（默认） | 32 字节 | JDK `AES/GCM/NoPadding` | 维持现有 `AesGcmAlgorithm` 行为 |
| `AES_128_GCM` | 16 字节 | JDK `AES/GCM/NoPadding` | 与 AES-256 共用包内 GCM 逻辑，仅算法标识与密钥长度不同 |
| `SM4_GCM` | 16 字节 | BouncyCastle `SM4Engine` + `GCMBlockCipher` | 轻量 API、显式构造参数，不注册全局 JCA provider |
| `CHACHA20_POLY1305` | 32 字节 | JDK `ChaCha20-Poly1305` | `SecretKeySpec(..., "ChaCha20")` + `IvParameterSpec(12B)` + `updateAAD` |

- AES-256 与 AES-128 共用同一段 JCA GCM 加解密实现（包内助手或构造参数化的 AES-GCM provider），避免复制两份；保持 `AES_256_GCM` 的算法标识与外部行为不变。
- SM4 采用 BC 轻量 API（`AEADParameters(new KeyParameter(key), 128, iv, aad)` 包装 `GCMBlockCipher(SM4Engine)`）：每次调用创建独立对象，无线程安全问题、无注册全局 provider 的副作用，也不依赖容器内其它模块对 `Security` provider 顺序的影响。
- `CryptoAutoConfiguration` 的默认 provider Bean 由 1 个增为 4 个；`@ConditionalOnMissingBean(EncryptionService.class)` 与 `List<CryptoAlgorithmProvider>` 收集逻辑不变，宿主自定义 provider 仍可叠加注册，重复算法标识仍启动失败。
- 所有 provider 按信封算法标识 `algorithmId` 命名：`AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305`，均满足 `EnvelopeCodec` 的令牌字符集。

**Alternatives considered:** 让 SM4 走 `Cipher.getInstance("SM4/GCM/NoPadding", new BouncyCastleProvider())`。需持有/注册 BC provider，且不同 JDK/容器已注册 provider 可能改变解析结果；轻量 API 更可控。自行实现 SM4 算法不可接受。引入第二套加密工具库（如 hutool）会增加无关依赖并与已有 BC 重复。

### 2. 密钥长度校验改为按算法

`CryptoKeyRing.resolve` 先通过算法注册表取到 provider，再用 `provider.keyLengthBytes()` 校验 Base64 解码后的字节长度；不匹配抛 `KEY_INVALID`，固定安全文案不拼接材料内容。`required=true` 的启动期校验与 `dictionary` 的懒校验都走 `resolve`，自然获得同一规则；provider 内部仍在加解密入口校验自身密钥长度作为纵深防御。缓存键仍为 `(keyName, keyId)`（同一逻辑密钥版本只属于一个算法，无需把算法并入键）。

**Alternatives considered:** 在配置里显式写 `key-length` 字段，或在密钥环里按算法标识维护一张长度表。前者新增配置面且可能与 provider 声明冲突；后者把算法知识复制出注册表。直接复用已有 `keyLengthBytes()` 最贴合扩展点设计。

### 3. 依赖归属与 BouncyCastle 约定修订

- `host/identity-hub-crypto-impl/pom.xml` 新增 `org.bouncycastle:bcprov-jdk18on:1.86`（与两个 SAML 插件声明的版本一致）；不修改根 pom 的 dependencyManagement，延续各拥有模块内联声明版本的现状，并在依赖归属表注明共享归属。
- 修订 `AGENTS.md` 中“OpenSAML+BouncyCastle 仅 SAML 插件”的表述与 `docs/开发与运维参考.md` 依赖归属表：`bcprov-jdk18on` 归 `authentication-plugin-saml`（OpenSAML EC 曲线）与 `identity-hub-crypto-impl`（SM4-GCM）共同使用；`bcpkix-jdk18on` 仍只归应用端 SAML 插件与测试。
- `crypto-api` 无新增依赖；`CryptoArchitectureTest` 继续禁止 api 公共包依赖 `org.bouncycastle` 与框架，impl 不反向依赖业务域/插件。Enforcer 规则不受影响。

**Alternatives considered:** 把 SM4 provider 放进独立可选模块以隔离 BC 依赖。模块结构规范固定九个宿主域（crypto 为 `-api`/`-impl` 双模块），新增模块属于更大的结构变更且部署需要额外装配步骤；当前定位只是“加入可选算法”，直接放入 `crypto-impl` 更简单。

### 4. 信封、配置与调用方保持不动

- `EnvelopeCodec` 的 12 字节 IV、16 字节标签、29 字节最小载荷与 `ihc1` 版本前缀继续适用，不重构为按算法声明长度；若未来接入不同布局的算法，再随该算法变更调整契约。
- 配置结构 `identity-hub.crypto.keys.<keyName>` 不变，无新增字段、环境变量或预置逻辑密钥；`application.yml` 与 `application-prod.yml` 中的 `dictionary`、`sp-code` 仍是 `AES_256_GCM`。
- 新算法只通过新配置的逻辑密钥选用；已有 `EncryptionService` 调用方无需改动，现有 AES 密文与配置完全兼容。
- 文档统一说明：`algorithm` 可取四个内置标识；16 字节算法密钥用 `openssl rand -base64 16` 生成，32 字节算法用 `openssl rand -base64 32` 生成；同步修正“当前只注册了 AES_256_GCM / 材料固定 32 字节”的表述。

### 5. 测试策略

- 新增三个 provider 的单测：密钥长度合法/非法、加密解密往返、相同明文两次密文不同、篡改信封头 AAD/载荷/标签失败关闭、载荷过短拒绝、错误消息不含密钥与明文。
- 更新 `CryptoKeyRingTest`、`DefaultEncryptionServiceTest`、`CryptoAutoConfigurationTest`：密钥长度按算法区分（例如 AES 算法 16 字节拒绝、SM4/AES-128 16 字节通过 32 字节拒绝）、required 启动校验、默认收集到 4 个 provider、新算法标识分发与跨逻辑密钥隔离；既有 `AES_256_GCM` 用例与 `EnvelopeCodecTest` 保持语义不变。
- 验证命令：`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test` 与 `-am checkstyle:check`；文档改动完成后运行 `mvn -q verify`（按仓库既有 DB/Docker 前置条件）。

## Risks / Trade-offs

- **[BouncyCastle 进入宿主加密底座]** 依赖归属约定变化，starter 同时包含 crypto-impl 与 SAML 插件的 BC 依赖 → 统一锁定 1.86 并同步修订 `AGENTS.md`、依赖归属表；后续升级 BC 需同时覆盖三处声明。
- **[SM4 性能低于 AES]** BC 软件实现无 AES-NI 类硬件加速 → 定位为按需配置的国密选项，不作为高吞吐默认；默认仍为 `AES_256_GCM`。
- **[密钥长度错误语义变化]** 原先所有非 32 字节材料都报错，现按算法判定合法长度 → 通过算法专属单测覆盖 16/32 字节边界，错误文案保持固定且不泄露材料内容。
- **[SM4 仅 128 位密钥]** 量子 Grover 模型下有效强度约 64 位；本期只提供可选用算法，不改变默认算法与长期机密性策略 → 文档在算法说明中提示，防护升级留给后续后量子变更。
- **[回滚窗口]** 若新算法已写入密文，回退到只支持 AES 的旧构建后这些密文无法解密 → 滚动前不要配置新算法逻辑密钥，回滚前先确认无新算法密文或清理对应数据；既有 AES 密文不受影响。

## Migration Plan

1. 修改 `crypto-impl` pom 引入 `bcprov-jdk18on:1.86`，调整 `CryptoKeyRing` 密钥长度校验，新增三个算法提供者并更新 `CryptoAutoConfiguration` 注册。
2. 更新/补充 crypto 域单测，并同步截图中受密钥长度语义影响的用例；运行模块测试与注释校验。
3. 更新 `docs/统一加密服务.md`、`host/identity-hub-crypto-impl/README.md`、`README.md`、`docs/开发与运维参考.md` 与 `AGENTS.md` 中算法列表、密钥材料长度与依赖归属表述。
4. 部署无需配置/数据迁移：既有 `dictionary`、`sp-code` 按原样启动；需要使用时再为新逻辑密钥配置 `algorithm` 为 `AES_128_GCM` / `SM4_GCM` / `CHACHA20_POLY1305` 并提供对应长度材料。
5. 回滚：回退代码与 pom 并重启；既有 AES 密文保持可读，曾用新算法写入的密文需在回滚前清理或重新加密。
