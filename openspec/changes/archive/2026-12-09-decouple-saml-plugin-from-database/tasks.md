# Tasks

## 1. 契约与数据库基线

- [x] 1.1 在 `application-plugin-core` 新增 `ApplicationPluginStateStore` 契约（`get` / `put` / `putIfAbsent`，按 `pluginId + scope + stateKey` 隔离），补齐 `@author`、`@since` 与 public 方法 Javadoc；验证：`mvn -q -pl application-plugin-core -am test` 通过。
- [x] 1.2 在 `relation/sql/schema.sql` 新增 `plugin_state` 表并删除 `saml_idp_signing_key`；同步更新 `sso-server/src/test/java/.../DatabaseSchemaConventionTest.java` 的表清单与 `docs/登录流程完全指南.md` 的表说明；验证：`mvn -q -pl sso-server -Dtest=DatabaseSchemaConventionTest test` 通过，且 `rg "saml_idp_signing_key" relation/sql` 无结果。
- [x] 1.3 在 `sso-server` 实现 `MybatisApplicationPluginStateStore` 及对应 Repository / Mapper / Entity：`get` 返回值，`put` 使用 `INSERT ... ON DUPLICATE KEY UPDATE`，`putIfAbsent` 使用 `INSERT IGNORE` 并返回是否插入成功；验证：新增 `MybatisApplicationPluginStateStoreTest`，覆盖 get/put/putIfAbsent、插件隔离、scope 隔离，`mvn -q -pl sso-server -Dtest=MybatisApplicationPluginStateStoreTest test` 通过。
- [x] 1.4 修改 `ApplicationPluginBootstrap`：删除 `DataSource` 构造参数与 `dataSource()`，新增 `stateStore()`；同步修改 `ApplicationPluginRegistryConfig` 注入 `ApplicationPluginStateStore`；验证：`mvn -q -pl application-plugin-core,sso-server -am test-compile` 通过，且 `rg "dataSource\(\)" application-plugin-*/src` 无结果。

## 2. SAML 插件改造

- [x] 2.1 重构 `SamlIdpKeyService`：改为通过 `ApplicationPluginStateStore` 读写 `pluginId=saml`、`scope=global`、`stateKey=saml-idp-signing` 的 JSON bundle；首次生成使用 `putIfAbsent` 并在竞争失败时读取获胜值；删除 `JdbcClient`、`DataSource`、雪花 ID 与 `saml_idp_signing_key` 引用；更新 `SamlPluginAutoConfiguration` 注入；验证：`mvn -q -pl application-plugin-saml -Dtest=SamlIdpKeyServiceTest test` 通过，覆盖首次生成、重启复用、并发 `putIfAbsent` 失败读回、证书有效。
- [x] 2.2 在 `SamlTestSupport` 增加内存版 `ApplicationPluginStateStore` 夹具，更新 `SamlApplicationPluginTest`、`SamlMetadataControllerTest`、`SamlResponseBuilderTest` 不再使用 MySQL；验证：`mvn -q -pl application-plugin-saml test` 通过。
- [x] 2.3 更新 `SamlApplicationPluginArchitectureTest`：除禁止依赖 `com.cu.sso.server..` 外，禁止 SAML 插件依赖 `java.sql..`、`javax.sql..`、`org.springframework.jdbc..`；验证：`mvn -q -pl application-plugin-saml -Dtest=SamlApplicationPluginArchitectureTest test` 通过。
- [x] 2.4 从 `application-plugin-saml/pom.xml` 移除 `spring-jdbc`、测试 `mysql-connector-j` 与不再需要的 `test-support`；验证：`mvn -q -pl application-plugin-saml verify` 通过，且 `rg "spring-jdbc|mysql-connector-j|test-support" application-plugin-saml/pom.xml` 无结果。
- [x] 2.5 更新 `docs/SAML应用插件.md` 的签名密钥与轮换章节：改为 `plugin_state` 的 `plugin_id=saml`、`state_scope=global`、`state_key=saml-idp-signing`，说明删除该行会触发重新生成、SP 需重新拉取 metadata；同步修正 `docs/登录流程核心设计决策说明.md` 中“dataSource() 保留给签名密钥”的旧表述；验证：文档中的表名/字段与 `schema.sql`、实际 SQL 一致。

## 3. 宿主集成与全量验证

- [x] 3.1 更新 `SamlApplicationIntegrationTest`：断言 `plugin_state` 中存在 `saml-idp-signing` 行，并用同一个 `ApplicationPluginStateStore` 构造第二个 `SamlIdpKeyService` 验证证书跨实例一致；验证：`mvn -q -pl sso-server -Dtest=SamlApplicationIntegrationTest test` 通过。
- [x] 3.2 检索确认代码、schema 与当前文档无残留（排除 `openspec/changes/archive` 与本次 change 的规划/delta 文档）：`rg "saml_idp_signing_key" relation/sql application-plugin-*/src sso-server/src docs` 无结果，`rg "dataSource\(\)" application-plugin-saml` 无结果，`rg "JdbcClient|DataSource" application-plugin-saml/src/main` 无结果；验证：上述命令均无输出。
- [x] 3.3 运行全量构建与注释校验：`mvn -q verify`；验证：构建成功，SAML 模块与宿主状态存储相关测试全部通过。

## Workflow follow-up

- 实现完成后运行 `openspec validate decouple-saml-plugin-from-database --strict`，处理校验告警。
- 评审通过后归档 change，并确认 `openspec/specs/` 中三个 capability 的正式 spec 已更新。
