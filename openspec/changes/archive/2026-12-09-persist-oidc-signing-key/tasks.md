# Tasks

## 1. OIDC 密钥持久化

- [x] 1.1 重构 `OidcKeyService`：构造时通过 `ApplicationPluginStateStore` 读取 `pluginId=oidc`、`scope=global`、`stateKey=oidc-id-token-signing`；缺失时生成 RSA 2048 密钥、使用 RFC 7638 thumbprint 作为 `kid`、通过 `putIfAbsent` 写入并在竞争失败时读取获胜值；更新 `OidcPluginAutoConfiguration` 注入状态存储；验证：`mvn -q -pl application-plugin-oidc -Dtest=OidcKeyServiceTest test` 通过。
- [x] 1.2 在 OIDC 测试包增加内存版 `ApplicationPluginStateStore` 夹具，扩展 `OidcKeyServiceTest` 覆盖：首次生成并持久化、同状态存储二次构造复用同一 `kid`/公钥、两个实例并发时失败方读回获胜值、JWKS 不含私钥参数；验证：`mvn -q -pl application-plugin-oidc -Dtest=OidcKeyServiceTest test` 通过。
- [x] 1.3 更新 `OidcEndpointTest` 等直接构造 `OidcKeyService` 的测试，改用内存状态存储；验证：`mvn -q -pl application-plugin-oidc test` 通过。
- [x] 1.4 更新 `OidcApplicationPluginArchitectureTest`：除禁止依赖 `com.cu.sso.server..` 外，禁止 OIDC 插件依赖 `java.sql..`、`javax.sql..`、`org.springframework.jdbc..`；验证：`mvn -q -pl application-plugin-oidc -Dtest=OidcApplicationPluginArchitectureTest test` 通过。
- [x] 1.5 更新 `docs/OIDC应用插件.md` 的“说明与限制”密钥章节：改为 `plugin_state` 的 `plugin_id=oidc`、`state_scope=global`、`state_key=oidc-id-token-signing`，说明重启/多实例复用、显式轮换 SQL 以及客户端需重新拉取 JWKS；验证：文档中的表名/字段与 `schema.sql`、实际 SQL 一致。

## 2. 集成与全量验证

- [x] 2.1 运行 `mvn -q -pl application-plugin-oidc verify`，确认 OIDC 模块测试、注释校验与架构约束全部通过。
- [x] 2.2 运行全量构建 `mvn -q verify`（使用测试 MySQL 环境变量），确认 OIDC 改动不影响其他模块；验证：构建成功且无 surefire failure/error。
- [x] 2.3 检索确认无残留：`rg "new OidcKeyService\\(\\)" application-plugin-oidc/src` 无结果，`rg "JdbcClient|DataSource" application-plugin-oidc/src/main` 无结果；验证：上述命令均无输出。

## Workflow follow-up

- 实现完成后运行 `openspec validate persist-oidc-signing-key --strict`。
- 评审通过后归档 change，并同步 `oidc-application-plugin` 主 spec。
