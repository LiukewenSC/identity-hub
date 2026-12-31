# Design

## Context

当前仓库根下只有 `host/`、`apps/`、`plugins/` 三个家族目录，`host/` 同时容纳平台契约（`identity-hub-core`）、平台实现（`identity-hub-cache`、`identity-hub-mq-impl`）、宿主业务域（7 个 api/impl 对）、SSO 内核（`identity-hub-sso-api/-impl`）、成对建制的 `host.crypto` / `host.file` 能力以及 `identity-hub-test-support`。

契约落位有两套范式：cache/mq 的契约在 `core.cache` / `core.mq`；crypto/file 的契约是独立的 `-api` 模块且包根在 `host.*`。同时 `PrefixedCache` 与 `CacheKeyFactory` 位于实现模块 `identity-hub-cache`，导致 `sso-impl` 与 `user-directory-impl` 编译依赖缓存实现；`core.file` 纯工具与 `host.file` 能力同名；密码插件依赖被描述为“宿主域”的 `identity-hub-crypto-api`。动机见 `proposal.md`，行为约束见本变更的 `specs/`。

## Goals / Non-Goals

**Goals:**

- 统一为“每个有运行期实现的基础能力 = 零框架 `-api` + 运行期 `-impl`；`identity-hub-core` 只保留无运行期实现的共享原语与纯工具”。
- 新增顶层 `platform/` 家族承载基础件，`host/` 只保留宿主业务域与内核；`identity-hub-test-support` 移出 `host/` 且不进入 `platform/`。
- 消费方按需显式依赖平台 `*-api`，只有 starter 编译依赖平台 `*-impl`；插件类路径只包含白名单平台 `*-api`。
- 行为、配置前缀、HTTP 路径、JSON 字段、错误码与协议端点保持不变。

**Non-Goals:**

- 不改变任何产品行为、配置前缀（`identity-hub.cache.*` / `identity-hub.mq.*` / `identity-hub.crypto.*` / `identity-hub.file.*`）或数据库表结构。
- 不拆分宿主业务域、不调整 SSO 内核与业务域之间的既有边界。
- 不为旧 artifactId、旧包名提供兼容别名、重定向模块或过渡期双模块。
- 不把业务域能力搬入 `platform/`，也不把 Redis/AMQP/BouncyCastle/S3/MyBatis 实现放进 `core` 或任何 `*-api`。

## Decisions

### 1. `platform/` 家族与模块清单

新增顶层 `platform/`，聚合 pom artifactId 为 `identity-hub-platform`（parent 为根 pom，聚合方式与 `identity-hub-host` / `identity-hub-apps` / `identity-hub-plugins` 一致）。平台模块全部以 `identity-hub-platform` 为 parent（相对路径 `../pom.xml`）：

```
platform/
+-- pom.xml                         identity-hub-platform (packaging=pom)
+-- identity-hub-core              共享原语（零框架、无运行期实现）
+-- identity-hub-cache-api         缓存契约 + namespacing 工具
+-- identity-hub-cache-impl        内存/Redis 实现与自动装配（原 identity-hub-cache）
+-- identity-hub-mq-api            消息契约
+-- identity-hub-mq-impl           内存/RabbitMQ 实现与自动装配
+-- identity-hub-crypto-api        加密契约（原 host/identity-hub-crypto-api）
+-- identity-hub-crypto-impl       加密实现（原 host/identity-hub-crypto-impl）
+-- identity-hub-file-api          文件契约（原 host/identity-hub-file-api）
+-- identity-hub-file-impl         文件实现（原 host/identity-hub-file-impl）
```

`host/pom.xml` 只登记 7 个业务域与 `sso-api/-impl`；`apps/`、`plugins/` 不变。`identity-hub-test-support` 移至顶层 `test-support/identity-hub-test-support`，parent 仍为根 pom（`relativePath` 为 `../../pom.xml`），根聚合 pom 以路径 `<module>test-support/identity-hub-test-support</module>` 登记（不新增中间聚合 artifact）。这样 `platform/` 不依赖 `host` 业务 api（`test-support` 依赖 `identity-hub-dictionary-api`）。

`identity-hub-cache` 更名为 `identity-hub-cache-impl`，与其余三个实现模块统一 `-impl` 后缀；不存在 `identity-hub-mq`、`identity-hub-cache` 等旧 artifact。

### 2. 包根与类归属

| 现有位置 | 新模块 | 新包 |
|---|---|---|
| `core.cache`（6 类） | `identity-hub-cache-api` | `com.cu.identityhub.cache` |
| `identity-hub-cache` 的 `PrefixedCache`、`CacheKeyFactory` | `identity-hub-cache-api` | `com.cu.identityhub.cache` |
| `identity-hub-cache` 的 InMemory/Redis/配置/自动装配 | `identity-hub-cache-impl` | `com.cu.identityhub.cache.internal` |
| `core.mq`（9 类） | `identity-hub-mq-api` | `com.cu.identityhub.mq` |
| `identity-hub-mq-impl` 全部实现类 | `identity-hub-mq-impl` | `com.cu.identityhub.mq.internal` |
| `host.crypto` 契约（8 类） | `identity-hub-crypto-api` | `com.cu.identityhub.crypto` |
| `host.crypto.internal.*` | `identity-hub-crypto-impl` | `com.cu.identityhub.crypto.internal.*` |
| `host.file` 契约（5 类） | `identity-hub-file-api` | `com.cu.identityhub.file` |
| `host.file.internal.*` 与 `FileAutoConfiguration` | `identity-hub-file-impl` | `com.cu.identityhub.file.internal.*` |
| `core.file` 的 `FileUtils`、`ImageContent` | `identity-hub-core` | `com.cu.identityhub.core.io` |
| `host` 业务域、`kernel` 等 | 不变 | 不变 |

实现模块的自动配置类与实现类型统一位于对应能力的 `.internal`（或 `.internal.config`）子包，不进入 api 根包，保证同一包不被多个模块拆分持有。`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 中的类名同步更新为新的全限定名。

### 3. 依赖规则

- `identity-hub-core` 不依赖任何项目模块或框架；只保留 `exception`、`id`、`json`、`web` 与 `io`（纯资源/图片工具）子包，删除 `core.cache`、`core.mq` 与 `core.file`。
- 四个平台 `*-api` 只依赖 `identity-hub-core`（以及测试依赖），不依赖 Spring/MyBatis/Jackson/Redis/AMQP/BouncyCastle/S3；`PrefixedCache`/`CacheKeyFactory` 仅使用 JDK 与 core 类型。
- 四个平台 `*-impl` 依赖各自的 `*-api` 与 `identity-hub-core` 及自身所需框架库，不得依赖宿主域实现、内核或插件；只有 `identity-hub-starter` 在 compile 作用域依赖它们（其他模块仅测试作用域）。
- 宿主域 impl、`sso-impl`、admin/portal 在 pom 中按实际使用声明 `identity-hub-cache-api` / `identity-hub-mq-api` / `identity-hub-crypto-api` / `identity-hub-file-api`（不得声明 `-impl`）；`plugin-core`（`application-plugin-core`、`authentication-plugin-core`）因 `Bootstrap` 公开 API 暴露 `Cache`/`CacheFactory` 而依赖 `identity-hub-cache-api`；`authentication-plugin-password` 继续直接依赖 `identity-hub-crypto-api`，其余插件不新增平台 api 依赖。
- 插件白名单只允许 `identity-hub-core`、自身 `*-plugin-core` 暴露的 `identity-hub-cache-api` 与 `identity-hub-crypto-api`；`file-api`、`mq-api` 与全部 `*-impl` 不进入插件类路径。
- Maven Enforcer 的 `identity-hub-*-impl` 禁令覆盖平台与宿主域全部 impl（含 `identity-hub-sso-impl`）；新建/移动后的每个非 starter leaf 模块本地声明 `enforce-impl-ban`，starter 保持 `<skip>true</skip>`。
- 各模块 ArchUnit 边界测试按新包根重写：核心不引用任何平台能力包；平台能力 api 无框架/实现依赖；平台 impl 不依赖宿主域/内核/应用端/插件；starter 插件守卫允许 `cache-api` 与 `crypto-api` 并禁止 `file-api`、`mq-api` 及所有 impl。

### 4. 与路线 A / 路线 C 的取舍

- 不采用“契约全部并入 core + 仅实现独立”（A）：core 会聚合无业务关联的多个能力，任何能力契约变更都成为 core 变更；所有模块只能依赖 core，无法通过 pom 看出使用了哪些能力，插件可见面只能靠测试拦截，且 core 失去稳定内核定位。
- 不采用“只把目录搬到 platform、保留两套契约范式”（C）：无法消除 cache/mq 与 crypto/file 的范式分裂和 `PrefixedCache` 的依赖泄漏。
- 采用 B：每个能力自成 api/impl 对，与宿主业务域形状一致；依赖在 pom 中显式可见，插件边界可由编译器强制，变更半径按能力隔离。

### 5. 不改变的内容

配置前缀、Bean 名称、自动配置注册方式、服务接口方法签名、信封格式、错误码与 HTTP 行为保持不变；`PrefixedCache` 与 `CacheKeyFactory` 只是从 impl 模块移到 api 模块并保持 API 兼容语义。`identity-hub-starter` 仍登记全部实现模块完成自装配，`starter` 源码只改依赖 artifact 名称（`cache` → `cache-impl`）与必要的 package import（starter 主源码无业务逻辑改动）。

## Risks / Trade-offs

- **[全仓包名与 import 变更面大]** 约 150 个文件引用 `host.crypto` / `host.file`，约 90 个文件引用 `core.cache` / `core.mq`，容易漏改测试与自动配置 imports → 用 `rg` 按旧包前缀全仓扫描清零，按模块编译（`mvn -pl :<artifactId> -am test`）逐个确认，再跑全量 `mvn -q verify`。
- **[新增模块样板多]** `cache-api`、`mq-api` 与移动后的模块都需要 leaf pom 的 Enforcer 声明、ArchUnit 边界测试与自动配置注册 → 以现有 `identity-hub-crypto-api/-impl`、`identity-hub-mq-impl` 为模板复制并逐项核对准入清单（`conventions/共享内核规范.md` 第 11 节）。
- **[包拆分冲突]** 旧 `host.file.FileAutoConfiguration` 与新 `com.cu.identityhub.file` api 包可能落在同一包 → 所有平台 impl 的自动配置移入 `.internal` 子包，并在包归属 ArchUnit 测试中断言 api 根包只有 api 模块持有。
- **[插件边界变宽]** `plugin-core` 依赖 `cache-api` 后，插件类路径会包含 `com.cu.identityhub.cache` 契约 → 插件守卫测试显式白名单 `cache`/`crypto` 包并禁止 `file`/`mq`/`*.internal`，同时在插件 pom 审查中确认未声明 `file-api`/`mq-api`/impl。
- **[文档与规范漂移]** 多份文档仍写“第九个宿主域”“消费方只依赖 core”“插件不能依赖 crypto-api” → 在任务中单列文档同步项，以 `rg 'identity-hub-cache\\b|host\\.crypto|host\\.file|core\\.cache|core\\.mq'` 与人工审阅 `conventions/共享内核规范.md`、`README.md`、`docs/*.md` 收尾。

## Migration Plan

1. **建骨架**：新增 `platform/pom.xml` 与 `test-support/` 目录布局，调整根 pom 模块清单与 `host/pom.xml`；创建 `identity-hub-cache-api`、`identity-hub-mq-api` 模块骨架与 leaf pom（Enforcer、测试依赖）。
2. **迁契约与工具**：移动 `core.cache` → `cache-api`、`core.mq` → `mq-api`，移动 `PrefixedCache`/`CacheKeyFactory` 到 `cache-api`；将 `core.file` 改包为 `core.io`；各 api 模块补 ArchUnit 纯度测试。
3. **迁实现与改名**：`identity-hub-cache` 更名 `identity-hub-cache-impl` 并移入 `platform/`；`mq-impl`、`crypto-api/-impl`、`file-api/-impl` 迁入 `platform/` 并改包根；实现自动配置迁入 `.internal` 子包并更新 `AutoConfiguration.imports`；`test-support` 迁至 `test-support/identity-hub-test-support`。
4. **更新消费方**：宿主域 impl、`sso-impl`、admin/portal、`starter`、三个插件 core 与密码插件的 pom 与 import 全量更新；`starter` 依赖改为 `identity-hub-cache-impl` 并保持其余 impl 登记；扫描并清零旧包引用。
5. **更新守卫**：各模块 ArchUnit 边界测试、`CoreArchitectureTest`、`PluginDependencyBoundaryTest`、`KernelModuleBoundaryTest`、admin/portal 包边界测试按新包根与白名单调整；确认 Enforcer 在非 starter 模块拦截 impl 依赖。
6. **同步文档**：`openspec/specs/` 经本变更归档同步；更新 `AGENTS.md`、`conventions/共享内核规范.md`、`README.md`、`docs/开发与运维参考.md`、`docs/统一加密服务.md`、`docs/登录流程完全指南.md`、`host/identity-hub-crypto-impl/README.md` 等处的模块路径、包名、依赖说明与白名单表述。
7. **验证**：`mvn -q validate`、受影响模块与全量 `mvn -q verify`（DB 测试按 `AGENTS.md` 配置 MySQL 前置；Redis/RabbitMQ 契约测试无 Docker 时按约定记录跳过）、`mvn -q -DskipTests package`，并用 `mvn dependency:tree` 核对 `identity-hub-admin-web`/`portal-web` 编译树无任何 `*-impl`、`identity-hub-starter` 含全部平台与宿主 impl；`openspec validate restructure-platform-modules --strict` 通过。

本变更无数据库、配置、HTTP 与协议兼容迁移；回滚即回退变更提交，不保留旧 artifact 或双模块过渡态。
