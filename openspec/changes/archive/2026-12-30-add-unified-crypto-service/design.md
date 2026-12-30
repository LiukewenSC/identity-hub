# Design

## Context

动机与范围见 `proposal.md`，对外行为契约见 `specs/crypto-service/spec.md`、`specs/data-dictionary/spec.md` 与 `specs/module-structure/spec.md`。当前实现背景：

- 数据字典域在 `dictionary-impl` 内置 `AesGcmCipher`：AES-256-GCM、`v1:` + Base64(IV || ciphertext || tag)、密钥来自 `identity-hub.dictionary.text-cipher-key`（Base64 32 字节），首次使用时才解析校验，未使用加密定义时允许缺失。
- SSO 内核在 `sso-impl` 内置 `SpCodeCipher`：AES-256-GCM、Base64URL(IV || ciphertext || tag)、无版本前缀，密钥来自 `login-demo.sp-code-secret`（32 字节 UTF-8 原文），构造 Bean 时校验长度，生产空值会阻断启动。
- 宿主域采用 `-api`/`-impl` 物理分离，api 不依赖 Spring/MyBatis/Jackson，impl 只由 starter 装配；宿主模块不能再反向依赖业务域 impl。当前基线为 Java 21、Spring Boot 4.1.2，工程未发布且不保留向后兼容。
- 插件只能依赖 `*-plugin-core` 与 `identity-hub-core`，不能依赖宿主域；本期统一加密域面向宿主与 apps，插件内的哈希、bcrypt、OIDC/SAML 签名密钥管理不在迁移范围。

## Goals / Non-Goals

**Goals:**

- 新建宿主域 `crypto`（api/impl），提供可被宿主域 impl 与 apps 直接注入的文本加解密契约。
- 密文自描述算法、逻辑密钥名与密钥版本，信封头参与 GCM 认证，支持同逻辑密钥多版本共存与配置化轮转。
- 默认算法 AES-256-GCM 使用 JDK 自带实现，不引入新外部依赖；算法实现以标识注册，后续算法可在不改既有信封语义的前提下扩充。
- 将数据字典默认加密与 `sp_code` 加解密迁移到统一服务，保持各自对外语义（字典明文展示、自定义 `TextCipher` 可覆盖、`sp_code` 密钥缺失阻断启动）不变，删除重复实现与旧配置。

**Non-Goals:**

- 不实现非对称加密、后量子密码（ML-KEM/ML-DSA）、签名/验签、KEM 或混合加密，不引入 BouncyCastle/JDK 24+ 特性。
- 不实现前后端传输加密、审计签名/审计静态加密。
- 不实现密钥管理后台、数据库密钥存储、KMS/KEK、自动轮换、旧密钥重加密或按租户/实例分密钥。
- 不迁移 `CacheKeyHasher`、短信验证码哈希、bcrypt、OIDC/SAML 全局签名密钥及其 `plugin_state` 存储。
- 不兼容旧 `v1:` 与无前缀 Base64URL 密文，不保留旧配置键别名。

## Decisions

### 1. 宿主域 crypto 的模块边界与装配

```text
host/
  identity-hub-crypto-api
    com.cu.identityhub.host.crypto
      EncryptionService
      CryptoException / CryptoErrors
  identity-hub-crypto-impl
    com.cu.identityhub.host.crypto.internal
      DefaultEncryptionService
      EnvelopeCodec
      CryptoKeyRing / CryptoKeyProperties
      CryptoAlgorithmProvider / AesGcmAlgorithm
      CryptoAutoConfiguration
    META-INF/spring/...AutoConfiguration.imports
```

- `crypto-api` 只依赖 JDK 类型，无 Spring/Jackson/MyBatis；契约仅包含文本加解密与归一化错误，不引入 Repository/Entity。
- `crypto-impl` 依赖 `crypto-api` 与 Spring Boot 自动配置/属性绑定；不依赖任何业务域、插件或 MySQL 驱动；无表、无 Mapper、无持久化装配。
- `dictionary-impl` 与 `sso-impl` 只新增对 `identity-hub-crypto-api` 的编译依赖；`identity-hub-starter` 登记 `identity-hub-crypto-impl` 并依赖其自动配置注册 `EncryptionService`。根聚合 pom 增加两个模块；公共 `host/pom.xml` 与 starter pom 同步；新增模块自带 ArchUnit 边界测试。
- `CryptoAlgorithmProvider` 作为 `crypto-impl` 内部扩展点放在本期即可；对外稳定契约是信封中的算法标识与 `EncryptionService`。未来非对称/后量子能力应新增独立服务契约（如签名、KEM），不把签名/KEM 塞进 `EncryptionService`。
- `README.md` 模块结构与配置表、`docs/开发与运维参考.md` 依赖归属/模块清单同步增加 crypto 域；本期无新增第三方依赖，BouncyCastle 继续只归 SAML 插件。

**Alternatives considered:** 把工具类放进 `identity-hub-core`。core 只放跨模块共享的零框架抽象，且插件也依赖 core；密钥环、Spring 属性绑定和算法实现放 core 会污染共享内核，并让插件意外获得宿主加密实现。新增宿主域与现有八域模式一致。

### 2. 服务契约与归一化错误

- `EncryptionService` 提供：
  - `String encryptText(String keyName, String plaintext)`：按逻辑密钥加密 UTF-8 文本，返回信封字符串。
  - `String decryptText(String keyName, String ciphertext)`：按逻辑密钥解密信封，返回原文本。
- 明文为 `null` 或空字符串时加密直接拒绝（与现有 `AesGcmCipher` 的空明文语义一致，密码修改流程自身不会传空串）；解密空串/非信封同样归一化失败。
- 统一错误模型沿用宿主域模式：`CryptoErrors` 定义稳定错误定义，`CryptoException` 携带错误定义与固定安全 detail。错误码集合：`CRYPTO_KEY_UNAVAILABLE`、`CRYPTO_KEY_INVALID`、`CRYPTO_ALGORITHM_UNSUPPORTED`、`CRYPTO_ENVELOPE_INVALID`、`CRYPTO_CONFIG_INVALID`、`CRYPTO_ENCRYPT_FAILED`、`CRYPTO_DECRYPT_FAILED`。
- detail 只允许固定文案（如“key material must decode to 32 bytes”），不得拼接密钥、明文、密文、底层异常消息或配置原值；不记录密钥/明文/密文日志。为避免异常链在日志中展开泄露细节，统一转换为不带底层异常消息的 `CryptoException`，仅保留错误码与固定 detail。
- 调用方按原业务错误语义映射：字典适配器将 `CryptoException` 转为 `DictionaryException(CIPHER_FAILED)`，`SpCodeCipher` 继续抛出带静态消息的 `IllegalArgumentException`，保持上层 `INVALID_SP_CODE` 流程不变；不把加密域错误码直接暴露到 HTTP 响应。

### 3. 密文信封与 AES-256-GCM provider

信封格式固定为：

```text
ihc1.<algorithm>.<keyName>.<keyId>.<base64url-no-padding(12B IV || ciphertext || 16B tag)>
```

- 分隔符使用 `.`：`algorithm`、`keyName`、`keyId` 均限制为 `[A-Za-z0-9_-]`（不含 `.` 与 `:`），payload 为无填充 Base64URL（字母、数字、`-`、`_`），整个信封全部由 URL 非保留字符组成，`sp_code` 放入查询串或页面链接无需额外转义/编码差异。
- 信封段数恰为 5，使用 `split("\\.", -1)` 校验；段为空、前缀版本未知、字段字符集不合法或 Base64URL 解码失败均映射 `CRYPTO_ENVELOPE_INVALID`。
- 信封头即前四段拼接字符串 `ihc1.<algorithm>.<keyName>.<keyId>`，UTF-8 字节作为 GCM AAD；加密与解密都以重算后的头作为 AAD，因此篡改算法/keyName/keyId 或与配置不匹配都会认证失败（不是仅在解析阶段比对）。
- 默认算法标识 `AES_256_GCM`，JDK `AES/GCM/NoPadding`，256 位密钥（材料 Base64 解码后必须恰为 32 字节）、每次加密 `SecureRandom` 生成 12 字节 IV、128 位标签。载荷 = `IV || ciphertext || tag`（GCM `doFinal` 输出含 tag），最小长度 12 + 16 + 1 = 29 字节，过短直接判定非法。
- 算法提供者接口按 `algorithmId` 注册并查找；加密时要求逻辑密钥声明的算法与 active 材料匹配；解密时要求信封 `algorithm` 等于逻辑密钥声明的算法且存在对应 provider，任何未知/不一致都失败关闭，不回退其它算法。
- 解密解析顺序：格式校验 → 版本/算法检查 → 按 `keyName` 取逻辑密钥配置 → 校验信封算法与配置算法一致 → 按 `keyId` 取版本材料（可能非 active）→ 校验材料并解密。

**Alternatives considered:** JSON 信封更易扩展但冗长、占 URL 和数据库字段，且 `sp_code` 需要 URL 编码；冒号分隔对查询串允许但对部分代理/复制场景不如 `.` 稳妥。固定 5 段字符串格式简单、自描述且可逐步演进版本前缀。

### 4. 配置化密钥环与校验时机

配置结构（`CryptoKeyProperties`，前缀 `identity-hub.crypto`）：

```yaml
identity-hub:
  crypto:
    keys:
      dictionary:
        algorithm: AES_256_GCM
        active-key-id: dict-v1
        required: false
        materials:
          dict-v1: ${IDENTITY_HUB_CRYPTO_KEY_DICTIONARY_V1:}
      sp-code:
        algorithm: AES_256_GCM
        active-key-id: spcode-v1
        required: true
        materials:
          spcode-v1: ${IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1:}
```

- `keyName` 为配置 map 的键，也是信封中的逻辑密钥名；`keyId` 为 `materials` 的键与信封中的版本标识，均须匹配 `[A-Za-z0-9_-]{1,64}`；配置中出现非法名称或重复/缺失 active-key-id 时视为配置非法。
- `required` 缺省 `false`。启动时只校验 `required=true` 的逻辑密钥：active-key-id 非空且存在于 materials、材料非空、算法已注册、材料 Base64 解码为 32 字节；任一失败抛出带安全文案的配置异常使应用拒绝启动。
- 非 required 密钥（`dictionary`）保持懒校验：未使用时不要求材料存在，应用可启动；首次加密/解密时才解析 active 版本或信封指定版本，材料缺失/非法即失败关闭。非法材料解析失败不缓存为可用密钥。
- 加密始终取逻辑密钥的 `active-key-id`；解密只按信封 `keyId` 找材料，不使用 active 回退。删除旧版本材料后，引用该版本的密文立即解密失败。版本轮转只需配置新增材料并切换 `active-key-id`；旧密文保持可读，无需重加密。
- 密钥材料统一使用标准 Base64 编码的 32 字节（`openssl rand -base64 32` 生成）；数据库/日志/错误中均不出现材料。密钥材料只通过配置/环境变量注入：
  - `application.yml` 放两个彼此不同的开发占位密钥并明确注释仅限本地开发；
  - `application-prod.yml` 置空并由 `IDENTITY_HUB_CRYPTO_KEY_DICTIONARY_V1`、`IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1` 提供；`sp-code` 因 `required=true` 缺失即启动失败，`dictionary` 缺失仅影响加密字典读写。
- 解析后的 `SecretKeySpec` 只保存在 `crypto-impl` 内存缓存（按 keyName/keyId 懒加载或启动预加载），不暴露 getter；不写配置文件、不落库。

**Alternatives considered:** 每个用途保留单独配置键（现状）无法泛化轮转与新增算法；把密钥放数据库/KMS 超出本期最小闭环且需要管理后台与启动依赖设计，后续可由密钥环内部解析来源替换，调用方与信封不变。

### 5. 数据字典迁移

- `dictionary-api` 的 `TextCipher` SPI 原样保留（可替换契约不变）。
- 删除 `AesGcmCipher`；在 `dictionary-impl` 新增 `CryptoTextCipher` 适配器实现 `TextCipher`，固定使用逻辑密钥名 `dictionary`：
  - `encrypt(plaintext)` → `EncryptionService.encryptText("dictionary", plaintext)`；
  - `decrypt(ciphertext)` → `EncryptionService.decryptText("dictionary", ciphertext)`；
  - 捕获 `CryptoException` 并转为 `DictionaryException(DictionaryErrors.CIPHER_FAILED, null, 固定安全 detail)`，保持现有错误码与“不回退明文/密文”的行为。
- `DictionaryAutoConfiguration` 取消 `CIPHER_KEY_PROPERTY` 与 `Environment` 读取；默认 `TextCipher` Bean 改为注入 `EncryptionService` 创建 `CryptoTextCipher`，仍用 `@ConditionalOnMissingBean(TextCipher.class)`，宿主自定义 `TextCipher` Bean 时完全不触发默认适配器。
- 字典域自动配置依赖 crypto 自动配置提供的 `EncryptionService`；若宿主未装配 crypto-impl，启动会因缺少 `EncryptionService` Bean 明确失败（不静默回退旧实现）。
- 字典 `encrypted=true` 的定义默认值/值与 `dict_value` 中旧 `v1:` 密文不再可读，不提供旧格式解析；本地开发库删库重建或由管理员重新保存加密字段。
- 测试调整：`DictionaryAutoConfigurationTest` 改为验证默认 Bean 使用 `CryptoTextCipher`、密文带 `ihc1.` 前缀、自定义 `TextCipher` 仍可替换；`DefaultDictionaryValueServiceTest`/`DefaultDictionaryDefinitionServiceTest` 中直接 `new AesGcmCipher(...)` 的缺密钥场景改用 `CryptoTextCipher`（可接真实 key ring 或测试实现）；`AesGcmCipherTest` 移除，相关用例迁移到 crypto 域。

**Alternatives considered:** 保留 `AesGcmCipher` 并让它内部委托统一服务。会留下旧类名/旧测试语义，且新密文格式与类名 `AesGcmCipher` 的单一职责混淆；直接替换并删除旧实现更符合开发期无兼容约定。

### 6. `sp_code` 迁移

- `SpCodeCipher` 保留 `ObjectMapper` 的 `SpCodePayload` JSON 序列化/反序列化职责，密钥与 AES 逻辑全部移除：
  - 构造函数改为 `(EncryptionService encryptionService, ObjectMapper objectMapper)`；
  - `encrypt(SpCodePayload)` 仍在 JSON 序列化后调用 `EncryptionService.encryptText("sp-code", json)`；
  - `decrypt(String spCode)` 调用 `EncryptionService.decryptText("sp-code", spCode)` 后解析 JSON，失败继续抛出 `IllegalArgumentException("Invalid or tampered spCode")`（固定文案，不带底层异常消息与密文）。
- 删除 `AppProperties.spCodeSecret` 字段及 getter/setter；删除 `application*.yml` 与测试资源中的 `login-demo.sp-code-secret`。`sp-code` 密钥由 crypto 密钥环 `required=true` 在启动时校验，保持原先“缺失/非法即启动失败”的运维语义。
- `sp_code` 长度增加（信封含算法/keyName/keyId，且 Base64URL 载荷含统一格式），但全部为 URL 非保留字符，仍可放入 query 参数与登录回跳链接；`LoginServiceImpl`/controller 与 `SpCodePayload` 字段契约不变。
- 更新 `host/identity-hub-sso-impl/src/test/resources/application.yml`（及 `apps/identity-hub-admin-web/src/test/resources/application.yml`）等测试配置，改为新密钥环配置并提供 `sp-code`/`dictionary` 测试密钥；更新构造 `SpCodeCipher` 的测试装配与 `mvn verify` 覆盖的登录流程测试。
- 切换后旧密文格式的 `sp_code` 链接无法被新代码解析，按工程未发布约定不保留兼容；本地环境删库重建（如需）并重新从应用授权入口发起登录即可。

**Alternatives considered:** 为 `sp_code` 单独保留旧无前缀格式。会保留第二套密文/密钥约定，与“统一加密域”目标相反；工程未发布，直接切换。

### 7. 配置、文档与测试落点

- 配置修改：`apps/identity-hub-starter/src/main/resources/application.yml`（新增 `identity-hub.crypto.keys` 开发占位、删除 `dictionary.text-cipher-key` 与 `login-demo.sp-code-secret`）、`application-prod.yml`（空占位环境变量，删除旧项）、各模块 test resources 中的旧 `sp-code-secret`/旧字典密钥属性。
- 文档修改：`README.md` 配置表/轮换清单/密钥纪律、`docs/开发与运维参考.md`、`docs/登录流程详解.md`、`docs/登录流程完全指南.md`、`docs/密钥管理.md` 中涉及旧 `sp-code-secret` 与新密文/key ring 的说明；`sample/` 如引用旧配置一并更新。文档不记录真实生产密钥。
- 测试边界：
  - crypto-api 无 Spring/MyBatis/Jackson 依赖；crypto-impl 不依赖业务域 impl 或插件实现。
  - crypto-impl 单测覆盖信封往返、随机 IV、相同明文不同密文、信封头 AAD 篡改、格式/版本/算法非法、跨逻辑密钥隔离、版本轮转与移除旧版本、required 缺失启动失败、optional 懒失败、非加密字典不受缺少 dictionary 密钥影响、异常消息不含密钥/明文/密文。
  - 字典与 SSO 迁移测试覆盖默认委托、`TextCipher` 自定义覆盖、错误映射与登录 `sp_code` 往返/篡改；更新受构造签名/配置影响的测试夹具。
  - 不需要 MySQL 新表；完整 `mvn -q verify` 按仓库基线执行（DB/容器测试沿用既有前置条件）。

## Risks / Trade-offs

- **[破坏性密文与配置变更]** 旧 `v1:`/无前缀密文无法解密，旧配置键被移除 → 按仓库开发期约定删库重建与重新配置环境变量；文档明确说明，不提供兼容层。
- **[`sp_code` 链接变长]** 信封头使密文长度增加约 40 字符 → 仍为 URL 安全字符，常规浏览器/代理/邮件链接长度余量充足；不引入额外存储。
- **[可选密钥懒校验]** `dictionary` 密钥非法但未使用加密定义时启动仍成功，问题延后到首次读写加密字典 → 与数据字典现契约一致；运维文档说明需在启用加密定义前配置并验证密钥。
- **[密钥材料只在配置/环境变量]** 每次轮转与多版本维护需要改配置并重启，没有后台与 KMS → 本期最小闭环够用；后续接入 KMS/管理后台只需替换 key ring 的材料来源，信封与调用方契约不变。
- **[仅绑定信封头、不绑定业务对象上下文]** 同一逻辑密钥下，合法密文若被替换到另一字典字段仍可能通过验签（GCM 只校验信封头） → 现有实现同样无 AAD 绑定；密钥按用途隔离已阻止跨用途挪用，对象级绑定可作为后续演进在信封/调用参数增加，不阻塞本期。
- **[尚未覆盖后量子算法]** 本期没有 PQC/非对称实现与依赖 → 信封算法标识、provider 注册与密钥环为后续扩展留位；届时单独变更处理 JDK/BC 依赖归属和签名/KEM 契约。
- **[测试与文档面较广]** 旧配置出现在 starter、admin-web、sso-impl 测试资源与多份文档 → 任务拆解逐项列出并纳入 `mvn verify`/文档核查，避免遗漏导致启动失败或文档漂移。

## Migration Plan

1. 在 `host/` 新增 `identity-hub-crypto-api` 与 `identity-hub-crypto-impl` 模块，更新根聚合/`host` pom、`identity-hub-starter` 依赖与自动配置导入；实现 `EncryptionService`、信封编解码、AES-256-GCM provider、配置密钥环与 ArchUnit 边界测试。
2. 迁移数据字典默认 `TextCipher` 为 `CryptoTextCipher`，删除 `AesGcmCipher` 与旧配置属性引用；迁移 `SpCodeCipher` 并删除 `AppProperties.spCodeSecret`；更新对应单元/装配/登录测试。
3. 更新 `application.yml`（开发占位，两个不同 Base64 32 字节密钥并注释仅限本地）、`application-prod.yml`（空环境变量占位）及所有受影响的 test resources；删除旧配置键。
4. 更新 `README.md`、`docs/开发与运维参考.md`、`docs/登录流程详解.md`、`docs/登录流程完全指南.md`、`docs/密钥管理.md` 等文档中的旧密钥/密文说明与新轮换方式。
5. 验证：运行 crypto 模块与字典/sso/starter 相关单测及完整 `mvn -q verify`；本地重建数据库并重新初始化 sample（如有），手工验证密码登录/应用授权 `sp_code` 流程与加密数据字典读写/展示。
6. 部署（开发环境）：设置 `IDENTITY_HUB_CRYPTO_KEY_DICTIONARY_V1`、`IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1` 为生产生成的 Base64 32 字节密钥后启动；已有旧密文/`sp_code` 不做迁移，必要时清理旧加密字典数据。
7. 回滚：回退代码与配置到旧密钥方案并重启；新格式密文无法被旧代码解密，若回滚前已写入统一信封的加密字典需重新保存或清理，`sp_code` 重新生成即可。工程未发布，无需在线数据迁移。
