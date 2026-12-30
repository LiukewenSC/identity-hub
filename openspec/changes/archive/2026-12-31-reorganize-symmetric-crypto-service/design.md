# Design

## Context

见 `proposal.md` 的 Why。当前实现状态：

- `crypto-api` 根包 `com.cu.identityhub.host.crypto` 暴露 `EncryptionService`（可被宿主自定义 Bean 替换）、`CryptoException`、`CryptoErrors`。
- `crypto-impl` 根包 `com.cu.identityhub.host.crypto.internal` 同时放着 `CryptoAutoConfiguration`、`CryptoKeyProperties`、`CryptoKeyRing`、`EnvelopeCodec`、`DefaultEncryptionService`；算法实现在 `internal.algorithm.symmetric.{aes,sm4,chacha}`。
- 配置前缀 `identity-hub.crypto.keys.<keyName>`，环境变量占位为 `IDENTITY_HUB_CRYPTO_KEY_DICTIONARY_V1` / `IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1`。
- 调用方为 `identity-hub-dictionary-impl`（`CryptoTextCipher`、`DictionaryAutoConfiguration`）与 `identity-hub-sso-impl`（`SpCodeCipher`）；大量测试通过属性串 `identity-hub.crypto.keys.*` 与 `EncryptionService` 类型引用。
- 项目尚未发布，按仓库约束不保留旧接口名、旧配置前缀或环境变量别名；`ihc1` 密文格式与既有密文语义必须保持不变。

## Goals / Non-Goals

**Goals:**

- 让对称能力的契约、配置、密钥环、信封、服务实现与算法实现在命名和包路径上明确归属对称，为后续非对称能力留出平行的 `internal.asymmetric` 位置。
- 将逻辑密钥配置前缀收口到 `identity-hub.crypto.symmetric.keys`，环境变量占位名同步加上 `SYMMETRIC`。
- 保持 `ihc1` 密文、内置算法、密钥材料、轮转语义与失败关闭行为完全不变。

**Non-Goals:**

- 不新增任何非对称契约、算法、密钥环、信封、配置节点或空占位包。
- 不把对称密钥环/信封抽象成通用泛型框架，不改变现有类职责边界。
- 不兼容旧类名、旧配置前缀或旧环境变量名。
- 不改变 HTTP 接口、数据库表或存量密文。

## Decisions

### 1. 对称契约与实现命名

- `EncryptionService` → `SymmetricEncryptionService`（仍在 `com.cu.identityhub.host.crypto` 包，保持 `encryptText` / `decryptText` 签名）。
- `DefaultEncryptionService` → `DefaultSymmetricEncryptionService`，`EnvelopeCodec` → `SymmetricEnvelopeCodec`，`CryptoKeyRing` → `SymmetricKeyRing`，`CryptoKeyProperties` → `SymmetricKeyProperties`。
- 非对称后续使用同包的 `AsymmetricEncryptionService` 与 `internal.asymmetric.*` 平行实现。

理由：名字直接表达归属，避免后续误把 `EncryptionService`/`CryptoKeyRing` 当通用组件。备选方案是保留 `EncryptionService` 仅移动包，但契约名仍模糊，且项目未发布，重命名成本低，故不采用。

### 2. 包结构归位

```text
com.cu.identityhub.host.crypto.internal/
  CryptoAutoConfiguration          <- 共享自动装配入口，留在根包
  common/                          <- 仅放真正共享的 token 字符集/Base64URL 小工具
  symmetric/
    SymmetricKeyProperties
    SymmetricKeyRing
    SymmetricEnvelopeCodec
    DefaultSymmetricEncryptionService
    algorithm/{aes,sm4,chacha}
```

- 对称服务层与算法实现全部收进 `internal.symmetric`；算法子包由 `internal.algorithm.symmetric.*` 迁到 `internal.symmetric.algorithm.*`。
- `CryptoAutoConfiguration` 注册对称 provider 与 `SymmetricEncryptionService`，`@EnableConfigurationProperties(SymmetricKeyProperties.class)`；后续非对称 Bean 可继续在此或同域独立自动装配中登记。
- `EnvelopeCodec.isValidToken` 等 token 校验若被非对称复用，抽到 `internal.common` 的纯格式工具；不抽象通用密钥环或通用信封接口。

理由：根包表示跨对称/非对称共享，子包表示各自闭环，规则可从目录直接读出。备选方案是保留原 `internal.algorithm.symmetric` 路径减少改动，但会让“服务层”和“算法层”分属两套命名树，后续仍易混淆；项目未发布，一次迁清更划算。

### 3. 配置前缀与环境变量

- `SymmetricKeyProperties` 使用 `@ConfigurationProperties(prefix = "identity-hub.crypto.symmetric")`，字段 `keys` 不变，因此配置路径为 `identity-hub.crypto.symmetric.keys.<keyName>`。
- `application.yml` / `application-prod.yml` 中占位改为 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_DICTIONARY_V1` 与 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_SP_CODE_V1`；测试属性串同步迁移。
- 旧前缀 `identity-hub.crypto.keys.*` 与旧环境变量不提供别名；旧前缀下配置不会被绑定为对称逻辑密钥，首次用该密钥加解密时返回密钥不可用错误；新前缀下的 `required=true` 定义缺材料时按既有失败关闭语义拒绝启动。

理由：与属性路径 `crypto.symmetric.keys` 对齐，后续 `crypto.asymmetric.keys` 天然对称；不保留别名符合仓库“不保留向后兼容”的约束。

### 4. 调用方与文档迁移

- `CryptoTextCipher`、`DictionaryAutoConfiguration`、`SpCodeCipher` 改为注入/引用 `SymmetricEncryptionService`，行为不变；涉及自定义 Bean 替换的测试同步改用新接口类型。
- ArchUnit `CryptoArchitectureTest` 的规则随包移动复核（api 无框架/BC 依赖、public API 不引用 internal、impl 不反向依赖业务域），并按需调整包匹配。
- 更新 `openspec/specs/crypto-service/spec.md` 的配置前缀要求、`README.md`、`docs/统一加密服务.md`、`docs/密钥管理.md`、`docs/开发与运维参考.md`、`docs/登录流程详解.md`、`host/identity-hub-crypto-impl/README.md` 中的类名、包路径、配置示例与环境变量名。

## Risks / Trade-offs

- **[破坏性改名/改前缀]** → 项目未发布且明确不留别名；升级时同时改代码、配置与环境变量即可，密文无需迁移。
- **[包移动遗漏引用]** → 用全仓搜索与编译兜底，`mvn -q verify` 跑全量测试与 ArchUnit；重点检查测试属性串和文档示例。
- **[common 工具被过度抽象]** → 只抽纯格式校验/编码工具，禁止把密钥材料模型、版本解析或信封结构塞进 common。
- **[旧前缀被静默忽略难排查]** → 在单测中覆盖“仅旧前缀配置时密钥不被绑定、使用时返回密钥不可用”，并在文档说明旧前缀不再生效。

## Migration Plan

1. 重命名 `crypto-api` 契约并更新 `crypto-impl` 类名/包路径与自动装配。
2. 同步 `dictionary-impl`、`sso-impl` 调用方及所有测试的 `SymmetricEncryptionService` 引用与 `identity-hub.crypto.symmetric.keys.*` 属性串。
3. 更新 starter 的 `application.yml` / `application-prod.yml` 配置路径与环境变量占位名。
4. 更新文档与 `openspec` spec 中的命名、包路径和配置示例。
5. 运行相关模块测试、注释校验与 `mvn -q verify`；无需数据迁移，回滚为代码/配置整体回退（`ihc1` 密文与密文格式未变）。
