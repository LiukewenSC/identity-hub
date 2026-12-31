# Tasks

## 1. 平台骨架与模块搬迁

- [x] 1.1 新增 `platform/pom.xml`（artifactId `identity-hub-platform`，parent 根 pom）并更新根 pom 的 `<modules>` 与 `host/pom.xml`（仅保留 7 个宿主业务域与 `sso-api/-impl`）；创建 `identity-hub-cache-api`、`identity-hub-mq-api` 模块骨架（目录、leaf pom 的 `enforce-impl-ban`、仅依赖 `identity-hub-core` 与测试依赖）；验证 `mvn -q -pl :identity-hub-platform -am validate` 通过且两 api 模块 `mvn -q -pl :identity-hub-cache-api,:identity-hub-mq-api -am validate` 通过。
- [x] 1.2 将 `identity-hub-cache` 更名为 `identity-hub-cache-impl` 并连同 `mq-impl`、`crypto-api/-impl`、`file-api/-impl` 迁入 `platform/`（parent 改为 `identity-hub-platform`、`relativePath` 与根/宿主聚合清单更新）；将 `identity-hub-test-support` 迁至 `test-support/identity-hub-test-support`（parent 仍为根 pom，根 pom 登记路径模块）；验证所有模块 `mvn -q validate` 通过且 `rg "host/identity-hub-(cache|crypto|file|mq)|<module>identity-hub-(cache|crypto|file|mq)" pom.xml host apps platform` 无旧路径残留。
- [x] 1.3 更新根级结构与依赖说明：`AGENTS.md`（模块边界、共享内核、包结构）、`README.md`、`docs/开发与运维参考.md` 的模块树与“依赖归属”表改为 `platform/`、`host/`、`test-support/` 布局；验证 `rg "identity-hub-cache[^-]|第九个宿主域|host\\.(crypto|file)" AGENTS.md README.md docs/开发与运维参考.md` 无旧描述残留。

## 2. 契约迁入平台 api 与 core 收敛

- [x] 2.1 将 `com.cu.identityhub.core.cache` 下 6 个类型迁至 `identity-hub-cache-api` 的 `com.cu.identityhub.cache` 包，并将 `PrefixedCache`、`CacheKeyFactory` 从原 cache 实现模块移入 `identity-hub-cache-api` 同包；为 `identity-hub-cache-api` 增加零框架/无实现依赖 ArchUnit 测试；验证 `mvn -q -pl :identity-hub-cache-api -am test` 通过且该模块主源码无 Spring/Jackson/Redis 引用。
- [x] 2.2 将 `com.cu.identityhub.core.mq` 下 9 个类型迁至 `identity-hub-mq-api` 的 `com.cu.identityhub.mq` 包；为 `identity-hub-mq-api` 增加零框架/无实现依赖 ArchUnit 测试；验证 `mvn -q -pl :identity-hub-mq-api -am test` 通过且该模块主源码无 Spring/AMQP/Jackson 引用。
- [x] 2.3 将 `identity-hub-crypto-api` 的 8 个类型由 `com.cu.identityhub.host.crypto` 迁至 `com.cu.identityhub.crypto`，将 `identity-hub-file-api` 的 5 个类型由 `com.cu.identityhub.host.file` 迁至 `com.cu.identityhub.file`；同步更新两个 api 模块的 Javadoc/包声明；验证 `mvn -q -pl :identity-hub-crypto-api,:identity-hub-file-api -am test` 与 `checkstyle:check` 通过。
- [x] 2.4 将 `core.file` 的 `FileUtils`、`ImageContent` 改包至 `com.cu.identityhub.core.io` 并更新 core 内部测试及 `portal`/`sso-impl` 中引用该工具类的导入；重写 `CoreArchitectureTest` 断言 core 不包含缓存/消息/加密/文件能力契约或实现类型且无框架依赖；同步更新 `conventions/共享内核规范.md` 的 core 定位、包结构、依赖规则与新增能力流程；验证 `mvn -q -pl :identity-hub-core -am test` 与 `checkstyle:check` 通过，且 `rg "com\\.cu\\.identityhub\\.core\\.(cache|mq|file)\\."` 在 `host` 主源码无残留（除后续任务将迁移的引用）。

## 3. 平台实现模块改包与自动装配

- [x] 3.1 将 `identity-hub-cache-impl` 的实现与配置/自动配置类迁至 `com.cu.identityhub.cache.internal`，更新 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 的类名；重写缓存边界 ArchUnit 测试（api 包无框架依赖、impl 不依赖宿主域/内核/应用端/插件、api 包只由 api 模块持有）；同步更新缓存相关 Javadoc 中的模块/包引用；验证 `mvn -q -pl :identity-hub-cache-impl -am test` 通过（Redis 契约测试无 Docker 时按约定记录跳过）。
- [x] 3.2 将 `identity-hub-mq-impl` 全部实现类迁至 `com.cu.identityhub.mq.internal`，更新自动配置 imports；更新 `MqModuleBoundaryTest` 的包扫描范围与禁令；验证 `mvn -q -pl :identity-hub-mq-impl -am test` 与 `checkstyle:check` 通过。
- [x] 3.3 将 `identity-hub-crypto-impl` 全部类由 `com.cu.identityhub.host.crypto.internal.*` 迁至 `com.cu.identityhub.crypto.internal.*`，更新自动配置 imports 与 `CryptoArchitectureTest` 包/禁令；同步更新 `docs/统一加密服务.md` 与迁入 `platform/` 后的模块 README 中路径与包名；验证 `mvn -q -pl :identity-hub-crypto-impl -am test` 与 `checkstyle:check` 通过。
- [x] 3.4 将 `identity-hub-file-impl` 全部类由 `com.cu.identityhub.host.file.internal.*` 迁至 `com.cu.identityhub.file.internal.*`，并将 `FileAutoConfiguration` 移入 `com.cu.identityhub.file.internal` 后更新自动配置 imports；更新 `FileArchitectureTest` 与 `FileStorageGuardTest` 的包/禁令；验证 `mvn -q -pl :identity-hub-file-impl -am test` 通过（DB 与 MinIO/Testcontainers 用例按环境前置执行或记录跳过）且 `rg "com\\.cu\\.identityhub\\.host\\.(crypto|file)" platform` 无残留。

## 4. 消费方、插件与测试支持适配

- [x] 4.1 更新宿主业务域 impl、`sso-impl`、`admin-web`、`portal-web` 的 pom：按实际使用显式声明 `identity-hub-cache-api` / `identity-hub-mq-api` / `identity-hub-crypto-api` / `identity-hub-file-api`，移除对 `identity-hub-cache` 的编译依赖；将主源码与测试中的 `core.cache` / `core.mq` / `host.crypto` / `host.file` 导入改为新包；同步更新 `KernelModuleBoundaryTest`、`PackageBoundaryTest`、`PortalPackageBoundaryTest` 及相关域内边界测试的包清单；验证 `mvn -q -pl :identity-hub-sso-impl,:identity-hub-user-directory-impl,:identity-hub-application-impl,:identity-hub-authentication-impl,:identity-hub-audit-impl,:identity-hub-admin-web,:identity-hub-portal-web -am test` 通过（DB 前置按 `AGENTS.md` 配置）且上述模块主源码无旧包 import。
- [x] 4.2 更新 `apps/identity-hub-starter/pom.xml` 将缓存实现依赖改为 `identity-hub-cache-impl` 并保持 crypto/file/mq 等全部平台 impl 登记；更新 starter 测试中的导入（如 `crypto` 服务包与 `core.io`）；验证 `mvn -q -pl :identity-hub-starter -am test -Dtest=IdentityHubStarterContextTest,PluginDependencyBoundaryTest` 通过（按环境前置）且 `mvn -q -pl :identity-hub-starter dependency:tree` 包含全部平台与宿主 impl。
- [x] 4.3 为 `application-plugin-core`、`authentication-plugin-core` 增加 `identity-hub-cache-api` 编译依赖；保持其余插件不新增 `file-api`/`mq-api`/impl 依赖，`authentication-plugin-password` 保留 `identity-hub-crypto-api` 并改导入 `com.cu.identityhub.crypto.*`；更新 `PluginDependencyBoundaryTest`：允许 `cache` 与 `crypto` api 包、禁止 `file`/`mq` api、全部 `*.internal` 及宿主/内核/应用端包；同步更新 `README.md`、`docs/登录流程完全指南.md`、`docs/统一加密服务.md` 中的插件白名单与 `crypto-api` 依赖表述；验证 `mvn -q -pl :application-plugin-core,:authentication-plugin-core,:authentication-plugin-password -am test` 与 starter 的插件边界测试通过。
- [x] 4.4 确认 `identity-hub-test-support` 迁移后所有测试依赖仍解析正常（parent/relativePath、sample/sql 资源配置与 surefire `workingDirectory`）；同步检查新/移动模块的 leaf pom 均本地声明 `enforce-impl-ban`（starter 保持豁免）；验证 `mvn -q validate` 通过且 `mvn -q -pl :identity-hub-admin-web,:identity-hub-portal-web dependency:tree` 的编译依赖不含任何 `identity-hub-*-impl`。

## 5. 集成校验

- [x] 5.1 全仓扫描旧包/旧 artifact/旧文档引用：`rg "com\\.cu\\.identityhub\\.host\\.(crypto|file)|com\\.cu\\.identityhub\\.core\\.(cache|mq|file)|identity-hub-cache[^-]|identity-hub-crypto-api"` 核对剩余命中均为规范/历史文档中的合法说明；验证 `openspec validate restructure-platform-modules --strict` 通过，且 `rg` 结果逐项解释无遗漏代码引用。
- [x] 5.2 运行 `mvn -q validate`、受影响模块测试与全量 `mvn -q verify`（DB 测试按 `AGENTS.md` 配置固定 MySQL；Redis/RabbitMQ Testcontainers 无 Docker 时按约定记录跳过）、`mvn -q -DskipTests package`；验证全部通过并记录环境前置导致的跳过项。
- [x] 5.3 核对聚合装配与依赖树：确认 `identity-hub-admin-web`/`portal-web` 编译依赖树无任何 `*-impl`，`identity-hub-starter` 依赖树包含 `identity-hub-cache-impl`、`identity-hub-mq-impl`、`identity-hub-crypto-impl`、`identity-hub-file-impl`、全部宿主域 impl 与插件实现；验证前端构建产物与 HTTP/配置/协议行为无 diff（本次不运行前端改造）。

## Workflow follow-up

- 评审通过后归档本变更，将 `module-structure`、`authentication-plugin-spi`、`application-plugin-spi` 的增量同步回 `openspec/specs/`。
- 归档后复跑 `openspec validate --all --strict` 并确认归档目录状态。
