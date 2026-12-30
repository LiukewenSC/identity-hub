# Tasks

## 1. 对称契约与实现包归位

- [x] 1.1 将 `crypto-api` 的 `EncryptionService` 重命名为 `SymmetricEncryptionService`（保持同包与 `encryptText`/`decryptText` 签名不变），更新 Javadoc 说明对称边界；验证：`rg "interface SymmetricEncryptionService"` 命中且 `crypto-api` 无旧接口名残留，`mvn -q -pl :identity-hub-crypto-api -am compile` 通过。
- [x] 1.2 将 `crypto-impl` 的 `DefaultEncryptionService`、`EnvelopeCodec`、`CryptoKeyRing`、`CryptoKeyProperties` 迁入 `internal.symmetric` 并重命名为 `DefaultSymmetricEncryptionService`、`SymmetricEnvelopeCodec`、`SymmetricKeyRing`、`SymmetricKeyProperties`，把 `internal.algorithm.symmetric.*` 迁到 `internal.symmetric.algorithm.*`；`CryptoAutoConfiguration` 保留在 `internal` 根包并改为注册新类型；同步更新 `crypto-impl` 全部测试的包名/类名；验证：`mvn -q -pl :identity-hub-crypto-impl -am test` 通过且无旧类名残留。
- [x] 1.3 将可跨对称/非对称复用的纯格式工具（token 字符集校验、Base64URL 约定等，不含密钥材料与信封结构）抽到 `internal.common` 供 `SymmetricEnvelopeCodec` 使用；更新 `CryptoArchitectureTest` 的包边界断言以覆盖新包结构；验证：`CryptoArchitectureTest` 及 `crypto-impl` 单测通过。

## 2. 对称配置前缀迁移

- [x] 2.1 将 `SymmetricKeyProperties` 的绑定前缀改为 `identity-hub.crypto.symmetric`（配置路径 `identity-hub.crypto.symmetric.keys.<keyName>`）；更新 `CryptoAutoConfigurationTest` 与 `crypto-impl` 单测中的属性串；新增用例验证“仅配置旧前缀 `identity-hub.crypto.keys.*` 时该密钥不被绑定、使用时返回密钥不可用，新前缀正常绑定”；验证：`mvn -q -pl :identity-hub-crypto-impl -am test -Dtest=CryptoAutoConfigurationTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 2.2 将 `apps/identity-hub-starter/src/main/resources/application.yml` 与 `application-prod.yml` 的密钥配置迁到 `identity-hub.crypto.symmetric.keys.*`，环境变量占位改为 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_DICTIONARY_V1` 与 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_SP_CODE_V1`；验证：两个配置文件不再出现旧前缀/旧环境变量名，`mvn -q -pl :identity-hub-starter -am -DskipTests package` 通过。

## 3. 调用方迁移

- [x] 3.1 更新 `identity-hub-dictionary-impl` 的 `CryptoTextCipher`、`DictionaryAutoConfiguration` 及测试为 `SymmetricEncryptionService` 与新配置前缀；验证：`mvn -q -pl :identity-hub-dictionary-impl -am test -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.2 更新 `identity-hub-sso-impl` 的 `SpCodeCipher` 及 `SpCodeCipherTest` 为 `SymmetricEncryptionService` 与新配置前缀；验证：`mvn -q -pl :identity-hub-sso-impl -am test -Dtest=SpCodeCipherTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.3 全仓检索并清理剩余的旧接口名、旧包路径、旧配置前缀与旧环境变量名（历史归档 `openspec/changes/archive/` 除外）；验证：`rg` 检索无残留且 `mvn -q -DskipTests test-compile` 通过。

## 4. 文档同步

- [x] 4.1 更新 `docs/统一加密服务.md`、`host/identity-hub-crypto-impl/README.md`、`README.md`、`docs/密钥管理.md`、`docs/开发与运维参考.md`、`docs/登录流程详解.md` 中的 `SymmetricEncryptionService`、包路径、`identity-hub.crypto.symmetric.keys.*` 配置示例与 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_*` 环境变量名；验证：文档示例与 `application.yml` 一致，检索旧名称无残留（归档除外）。

## 5. 集成验证

- [x] 5.1 运行 `mvn -q verify`（按 AGENTS 前置条件准备测试 MySQL 等环境；若环境不可用则记录未执行项与原因）；验证：编译、Enforcer、ArchUnit、注释校验与既有加解密往返/篡改失败关闭测试全部通过，`ihc1` 密文行为未变。
- [x] 5.2 运行 `openspec validate reorganize-symmetric-crypto-service --strict` 验证变更工件完整；确认未新增任何非对称契约、算法、配置或空占位包。

## Workflow follow-up

- 实现与验证完成后归档本次变更，归档时同步 `crypto-service` 规格的配置前缀要求。
