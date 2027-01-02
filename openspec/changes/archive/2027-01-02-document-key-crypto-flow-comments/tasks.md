# Tasks

## 1. 平台密钥环与信封编解码注释

- [x] 1.1 为 `SymmetricKeyRing`、`AsymmetricKeyRing`、`SignatureKeyRing` 的构造校验次序、required 启动校验时机、`resolve` 双键缓存竞态、`decryptKey` 不回退语义补行内流程注释（只写为什么，不复述代码），验证：`mvn -pl :identity-hub-crypto-impl -am test -Dtest=SymmetricKeyRingTest,AsymmetricKeyRingTest,SignatureKeyRingTest -Dsurefire.failIfNoSpecifiedTests=false` 通过且 `mvn -pl :identity-hub-crypto-impl checkstyle:check` 通过
- [x] 1.2 为 symmetric/asymmetric/hybrid/signature 四个 `EnvelopeCodec` 与 `CryptoTokenFormat` 的 decode 校验次序、AAD 重构、hybrid 长度前缀切分补行内流程注释，验证：`mvn -pl :identity-hub-crypto-impl -am test -Dtest=*EnvelopeCodecTest -Dsurefire.failIfNoSpecifiedTests=false` 通过

## 2. 平台服务编排、算法与装配注释

- [x] 2.1 为 `DefaultSymmetricEncryptionService`、`DefaultAsymmetricEncryptionService`、`DefaultHybridEncryptionService`、`DefaultSignatureService`、`DefaultAsymmetricPublicKeyService` 的加解密/签名编排步骤与混合 DEK 生命周期（生成、封装长度上界、AAD 组成、`finally` 清零）补行内流程注释，验证：`mvn -pl :identity-hub-crypto-impl -am test -Dtest=DefaultSymmetricEncryptionServiceTest,DefaultAsymmetricEncryptionServiceTest,DefaultHybridEncryptionServiceTest,DefaultSignatureServiceTest -Dsurefire.failIfNoSpecifiedTests=false` 通过
- [x] 2.2 为 AES-GCM/SM4/ChaCha20-Poly1305、RSA-OAEP、SM2 加解密、RSA-PSS、SM2-SM3 签名算法实现与三类 AlgorithmRegistry 的 IV 生成、载荷拼接/切分、公私钥匹配、label/AAD 绑定、未知算法失败关闭补行内流程注释，验证：`mvn -pl :identity-hub-crypto-impl -am test -Dtest=*AlgorithmTest -Dsurefire.failIfNoSpecifiedTests=false` 通过
- [x] 2.3 为 `CryptoAutoConfiguration` 共享注册表/密钥环复用点与各 `*KeyProperties` 中非样板校验逻辑补组间/流程注释（单行 `@Bean` 与 getter/setter 不补），验证：`mvn -pl :identity-hub-crypto-impl -am test -Dtest=CryptoAutoConfigurationTest,HybridKeyPropertiesTest -Dsurefire.failIfNoSpecifiedTests=false` 通过且 `mvn -pl :identity-hub-crypto-impl checkstyle:check` 通过

## 3. 签名密钥管理 spot-check 补漏

- [x] 3.1 对照 `plugins/application-plugin-core` 的 `signing/` 包（`SigningKeySetTransitions`、`SigningKeySetCodec`、`ApplicationPluginSigningKeyManager`）仅补仍无注释的关键分支，不重写已有注释，验证：`mvn -pl :application-plugin-core -am test -Dtest=SigningKeySet*Test -Dsurefire.failIfNoSpecifiedTests=false` 通过且 `mvn -pl :application-plugin-core checkstyle:check` 通过
- [x] 3.2 对 `OidcSigningKeyManager`、`SamlSigningKeyManager` 与 admin-web 的 `SigningKeyAdminService`/`SigningKeyAdminController` 仅补漏（私钥不进响应/日志、旧单密钥格式拒绝、紧急轮转原因语义等落点），验证：`mvn -pl :application-plugin-oidc,:application-plugin-saml,:identity-hub-admin-web -am test -Dtest=*SigningKey*Test -Dsurefire.failIfNoSpecifiedTests=false` 通过且三模块 `checkstyle:check` 通过

## 4. 插件配置 secret 合并注释

- [x] 4.1 为 `PluginConfigAttributesCodec` 的创建/更新构建、secret keep/replace/clear 三态、`visibleWhen` 重求值与不可见字段（含 secret）移除、详情只回 `secretStates` 不回值补行内流程注释，验证：`mvn -pl :identity-hub-admin-web -am test -Dtest=PluginConfigAttributesCodecTest -Dsurefire.failIfNoSpecifiedTests=false` 通过且 `mvn -pl :identity-hub-admin-web checkstyle:check` 通过
- [x] 4.2 为 `PluginConfigSchemaParser` 的 secret 默认值拒绝、`visibleWhen` 须引用更早字段、类型/取值范围校验次序补行内流程注释，验证：`mvn -pl :identity-hub-admin-web -am test -Dtest=PluginConfigSchemaParserTest -Dsurefire.failIfNoSpecifiedTests=false` 通过

## 5. 直接消费方注释

- [x] 5.1 为 `SpCodeCipher`（吞异常只抛固定文案）、`CryptoTextCipher`（错误归一）、`DecryptRequestBodyAdvice` 与 `DecryptRequestBody`（先限大小与 Content-Type 再解密）补行内流程注释，验证：`mvn -pl :identity-hub-sso-impl -am test -Dtest=SpCodeCipherTest,DecryptRequestBodyAdviceTest -Dsurefire.failIfNoSpecifiedTests=false` 与 `mvn -pl :identity-hub-dictionary-impl -am test -Dsurefire.failIfNoSpecifiedTests=false` 通过
- [x] 5.2 为 `PasswordPlugin` 的信封解密与 traceId 核验段补行内流程注释（仅此段，不改插件其余逻辑），验证：`mvn -pl :authentication-plugin-password -am test -Dtest=PasswordPluginTest -Dsurefire.failIfNoSpecifiedTests=false` 通过且 `mvn -pl :authentication-plugin-password checkstyle:check` 通过
- [x] 5.3 为 `frontend/src/utils/loginCrypto.js` 补与后端互通的布局注释（SM2 C1C3C2、标准公钥点提取、信封拼装，沿用文件内既有注释风格），验证：在 `frontend/` 执行 `node scripts/verify-login-crypto.mjs` 通过（纯注释不跑构建、不改构建产物）

## 6. 收尾整合验证

- [x] 6.1 审计实现 diff：`git diff`（排除本 change 目录）全部增删行均为注释行、无逻辑/签名/格式变更，验证：逐行核查输出且非注释变更为 0
- [x] 6.2 全量校验，验证：`mvn -q verify` 通过（DB/Redis/RabbitMQ 契约测试缺环境时按 AGENTS.md 约定记录跳过，不以跳过冒充通过）。实际执行记录：本机未设 `IDENTITY_HUB_TEST_MYSQL_URL` 且 3306 不可达，`mvn -q verify` 在 file 模块 DB 测试以缺环境变量失败（与本变更无关），`mvn -q verify -DskipTests` 全仓通过；受影响模块的定向测试与 Checkstyle 已在各组逐一跑绿

## Workflow follow-up

- 评审通过后归档本 change（`openspec archive`），纯注释变更无需合并 spec。
- 归档后执行 `openspec validate --all` 确认无残留问题。
