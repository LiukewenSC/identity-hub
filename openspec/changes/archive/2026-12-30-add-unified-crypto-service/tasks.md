# Tasks

## 1. 模块与构建骨架

- [x] 1.1 新增 `host/identity-hub-crypto-api` 模块（包根 `com.cu.identityhub.host.crypto`，含 `EncryptionService`、`CryptoException`、`CryptoErrors` 契约与模块级 Enforcer impl-ban），确认 `mvn -q -pl :identity-hub-crypto-api -am test` 通过且 api 不依赖 Spring/Jackson/MyBatis。
- [x] 1.2 新增 `host/identity-hub-crypto-impl` 模块（依赖 `identity-hub-crypto-api` 与 `spring-boot-autoconfigure`，含 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 占位注册）并加入 `host/pom.xml`；在 `apps/identity-hub-starter/pom.xml` 登记 `identity-hub-crypto-impl` 依赖；确认模块编译通过且 `apps/identity-hub-admin-web` 编译依赖树不出现任何 `-impl`。
- [x] 1.3 为 `crypto-impl` 增加 `CryptoArchitectureTest`：验证 api 无框架依赖、impl 不依赖任何业务域 impl/插件实现、包根与模块对齐；运行 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test` 通过。
- [x] 1.4 更新 `README.md` 模块结构图与 `docs/开发与运维参考.md` 模块清单/依赖归属说明，纳入 crypto 域（本期无新增外部依赖，BouncyCastle 仍只归 SAML 插件）；核对文中的模块/artifact 名与 pom 一致。

## 2. 统一加密域实现与测试

- [x] 2.1 实现 `EnvelopeCodec`、`AesGcmAlgorithm` 与算法提供者注册：输出 `ihc1.<algorithm>.<keyName>.<keyId>.<base64url(IV||ciphertext||tag)>`，校验 5 段格式、字符集、版本、算法，信封头作为 GCM AAD，加密拒绝 null/空明文，载荷最小长度 29 字节；补单测覆盖往返、随机 IV、相同明文不同密文、篡改信封头/标签/载荷、非法版本/算法/格式并运行 `mvn -q -pl :identity-hub-crypto-impl -am test` 通过。
- [x] 2.2 实现 `CryptoKeyProperties` 与 `CryptoKeyRing`：绑定 `identity-hub.crypto.keys.<keyName>`（`algorithm`、`active-key-id`、`required`、`materials`），校验名称/字符集/Base64 32 字节；`required=true` 启动即校验并拒绝缺失/非法配置，非 required 懒校验且首次使用失败关闭；加密取 active 版本、解密按信封 keyId 查历史版本、无 active 回退；补 `ApplicationContextRunner` 与单测覆盖启动失败/可选缺失/版本轮转/移除旧版本/跨逻辑密钥隔离/非法材料，测试通过。
- [x] 2.3 实现 `DefaultEncryptionService`、错误归一化与 `CryptoAutoConfiguration`（仅通过自动配置注册 `EncryptionService` Bean，不扫描包）：实现 `encryptText`/`decryptText`、未知密钥/算法/密文错误码与固定安全 detail；补测试断言异常与日志不含密钥、明文、完整密文，并确认 `CryptoAutoConfiguration` 装配后 `EncryptionService` 可用、未依赖 `crypto-impl` 的模块不会拿到实现 Bean；运行 crypto 模块测试通过。
- [x] 2.4 为算法扩展点补一个测试用/provider 注册用例，验证新增算法标识可被信封分发且既有 `ihc1` AES-256-GCM 行为不变、未注册算法失败关闭；运行 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test` 通过。

## 3. 数据字典迁移

- [x] 3.1 在 `dictionary-impl` 新增 `CryptoTextCipher` 适配器实现 `TextCipher`（固定逻辑密钥 `dictionary`，捕获 `CryptoException` 转为 `DictionaryException(CIPHER_FAILED, 固定安全 detail)`）；删除 `AesGcmCipher`；`DictionaryAutoConfiguration` 改为注入 `EncryptionService` 并移除 `CIPHER_KEY_PROPERTY`/`Environment` 密钥读取；`dictionary-impl` pom 增加 `identity-hub-crypto-api` 编译依赖；确认字典模块主源码无旧 `AesGcmCipher`/`text-cipher-key` 引用并编译通过。
- [x] 3.2 更新数据字典测试：`DictionaryAutoConfigurationTest` 验证默认 `TextCipher` 为 `CryptoTextCipher`、密文以 `ihc1.` 开头、keyName 为 `dictionary`、缺少 `dictionary` 密钥时加密定义失败关闭且非加密定义正常、自定义 `TextCipher` Bean 仍可替换；改造 `DefaultDictionaryValueServiceTest`/`DefaultDictionaryDefinitionServiceTest` 中直接构造 `AesGcmCipher` 的用例；删除 `AesGcmCipherTest` 并迁移有效用例到 crypto 域；运行 `mvn -q -pl :identity-hub-dictionary-impl -am test` 通过。
- [x] 3.3 更新 `docs/开发与运维参考.md` 数据字典章节与 `README.md` 中字典加密说明，反映 `dictionary` 逻辑密钥、`ihc1` 信封与懒校验语义；核对文档中的配置名/密文前缀与实际实现一致。

## 4. sp_code 迁移、配置与文档

- [x] 4.1 改造 `SpCodeCipher` 为依赖 `EncryptionService` + `ObjectMapper`：`encrypt(SpCodePayload)` 走 `encryptText("sp-code", json)`，`decrypt(String)` 走 `decryptText("sp-code", spCode)` 后解析 JSON，失败统一抛固定文案 `IllegalArgumentException`；删除 `SpCodeCipher` 内联 AES 与密钥字段；删除 `AppProperties.spCodeSecret` 字段及存取器；`sso-impl` pom 增加 `identity-hub-crypto-api` 编译依赖；更新构造与相关测试，运行 `mvn -q -pl :identity-hub-sso-impl -am test` 通过。
- [x] 4.2 更新配置：`apps/identity-hub-starter/src/main/resources/application.yml` 增加两个不同的开发占位 `identity-hub.crypto.keys.dictionary`/`sp-code`（明确注释仅限本地开发）并删除 `dictionary.text-cipher-key`、`login-demo.sp-code-secret`；`application-prod.yml` 改为 `${IDENTITY_HUB_CRYPTO_KEY_DICTIONARY_V1:}` 与 `${IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1:}`（`sp-code` 标记 `required: true`）；更新 `host/identity-hub-sso-impl/src/test/resources/application.yml`、`application-prod.yml`、`apps/identity-hub-admin-web/src/test/resources/application.yml` 等所有测试资源中的旧密钥项；全仓检索确认主源码/配置/测试资源不再引用旧配置键，并运行 starter 及相关上下文装配测试通过。
- [x] 4.3 更新 `README.md`（配置表、轮换清单、密钥纪律）、`docs/开发与运维参考.md`（加密配置/轮换）、`docs/登录流程详解.md`、`docs/登录流程完全指南.md`、`docs/密钥管理.md` 中的 `sp_code`/字典密钥说明，统一为 `identity-hub.crypto.keys.*`、新环境变量与 `ihc1` 信封；核对文档不含真实生产密钥且配置名/生成方式（`openssl rand -base64 32`）与实际一致。

## 5. 集成验证

- [x] 5.1 运行完整构建校验 `mvn -q verify`（按仓库前置配置 `IDENTITY_HUB_TEST_MYSQL_URL` 等数据库测试环境；Docker 相关测试按既有跳过规则处理），确认 Enforcer、ArchUnit、注释校验与全部模块测试通过。
- [x] 5.2 启动冒烟：打包 `mvn -q -DskipTests package` 后以开发默认配置启动 starter，验证 `sp_code` 应用授权登录跳转正常、管理端创建/读取 `encrypted=true` 字典值正常且数据库中为 `ihc1.` 信封；再验证 `prod` profile 未提供 `IDENTITY_HUB_CRYPTO_KEY_SP_CODE_V1` 时启动失败、提供后启动成功（可在本地临时环境变量下验证，不提交任何真实密钥）。
- [x] 5.3 核对 `openspec/changes/add-unified-crypto-service/specs/` 与实现、测试一致，确认没有残余旧密文兼容分支、旧配置别名或新增外部依赖；如有偏差同步更新本变更设计/任务记录。
