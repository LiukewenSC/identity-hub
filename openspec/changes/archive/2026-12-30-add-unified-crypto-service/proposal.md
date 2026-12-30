# Proposal

## Why

当前仓库的加密能力分散在数据字典与 SSO 内核：两处各自实现 AES-256-GCM，密文格式、密钥编码、密钥配置和失败语义互不一致；密文也不携带算法与密钥标识，无法平滑演进到非对称与后量子算法或轮换密钥。需要先建立一个宿主侧统一加密域，收口现有 AES 用途，并为后续算法扩展提供稳定契约。

## What Changes

- 新增宿主域 `crypto`（`identity-hub-crypto-api` / `identity-hub-crypto-impl`）：提供文本加密/解密服务契约、归一化加密错误与可扩展算法注册，验证密钥与运行期配置均不泄露敏感材料。
- 定义统一密文信封 `ihc1.<algorithm>.<keyName>.<keyId>.<base64url(12B IV || ciphertext || 16B tag)>`，分隔符全部为 URL 非保留字符；信封头作为 AES-GCM 的 AAD，解密按信封中的 keyId 定位密钥并校验 keyName，支持同一逻辑密钥保留多个版本。
- 新增配置化密钥环 `identity-hub.crypto.keys.<keyName>`：声明算法、active keyId、各版本材料与 `required` 标记；密钥材料统一为 Base64 编码的 32 字节值。`dictionary` 密钥按现契约允许未使用时缺失（使用时失败关闭），`sp-code` 标记必须在启动时校验。
- 默认算法实现为 JDK 原生 AES-256-GCM（12 字节随机 IV、128 位认证标签）；非对称、后量子算法、签名/KEM 契约不在本期实现，仅在模型上预留算法标识。
- **BREAKING** 数据字典默认加密改为委托统一加密服务，移除 `AesGcmCipher` 及其独立密钥配置；`TextCipher` 作为字典可替换 SPI 保留，自定义 `TextCipher` Bean 仍可完全接管。
- **BREAKING** `SpCodeCipher` 改为委托统一加密服务，移除 `AppProperties.spCodeSecret` 与内置 AES 实现；密钥材料由 32 字节 UTF-8 原文改为 Base64 编码的 32 字节值。
- **BREAKING** 删除旧配置键 `identity-hub.dictionary.text-cipher-key`（环境变量 `IDENTITY_HUB_DICTIONARY_TEXT_CIPHER_KEY`）与 `login-demo.sp-code-secret`，不设别名；新增 `IDENTITY_HUB_CRYPTO_KEY_DICTIONARY_V1` 与 `IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1`。新旧密文格式不兼容，本地数据库按仓库约定删库重建，不提供旧密文解密或迁移。
- 更新 `application.yml` / `application-prod.yml`、sample 配置模板、README 与相关运维文档；开发环境保留可用占位密钥并明确不可用于生产，`prod` 下密钥只经环境变量注入。
- 非目标：不实现非对称/后量子加密、签名、KEM、前后端传输加密、审计签名或审计静态加密；不做密钥管理后台、数据库密钥存储、KMS/KEK、自动轮换或旧密钥重加密；不迁移 `CacheKeyHasher`、bcrypt、OIDC/SAML 签名密钥管理和其它插件内部哈希。

## Capabilities

### New Capabilities

- `crypto-service`: 统一加密域的服务契约、密文信封、配置化密钥环与版本轮转、AES-256-GCM 默认实现、失败关闭与敏感信息保护约束。

### Modified Capabilities

- `data-dictionary`: 默认落库加解密实现改为委托统一加密服务，密文形态与密钥配置切换到统一信封与密钥环，同时保留可替换 `TextCipher` 扩展点和明文展示边界。
- `module-structure`: 新增第九个宿主域 `crypto`（api/impl 双模块），明确字典域与 SSO 内核只依赖 `crypto-api`、starter 装配 `crypto-impl` 及新域包名与自动配置边界。

## Impact

- 模块：新增 `host/identity-hub-crypto-api`、`host/identity-hub-crypto-impl`；根聚合 pom、starter 依赖与自动配置、项目 README 模块结构更新；`dictionary-impl` 与 `sso-impl` 增加对 `identity-hub-crypto-api` 的编译依赖。
- 代码：删除 `AesGcmCipher` 与 `SpCodeCipher` 内联 AES 逻辑、`SpCodeCipher` 对 `AppProperties.spCodeSecret` 的依赖；新增统一加密域测试、字典/登录流程迁移测试与 ArchUnit 边界测试。
- 配置：`application.yml`、`application-prod.yml`、sample 配置模板及文档中的加密密钥配置切换到 `identity-hub.crypto.keys.*` 与新环境变量；旧配置键直接移除。
- 数据：无表结构变更；已有加密字典值与旧 `sp_code` 密文不再兼容，本地环境按约定删库重建与重新登录。
- 依赖：本期不新增外部依赖（AES-256-GCM 使用 JDK 自带实现，不引入 BouncyCastle 或后量子库）。
