# Design

## Context

identity-hub 当前基线是 Java 17 + Spring Boot 3.3.0，配合 Jackson 2、JUnit 5 和 ArchUnit 1.3.0。代码中 Jackson 的使用集中在 OIDC 插件与 sso-server 的 JSON 持久化/解析：2 处 `new ObjectMapper()`、1 处链式配置、4 处 `JsonProcessingException` 捕获，以及 1 处 `Jackson2ObjectMapperBuilderCustomizer`。

参考框架 `kewen-framework` 的实际版本表位于 `dependencies/pom.xml`：Spring Boot 4.1.2、Spring Framework 7.0.10、Spring Security 7.1.2、Jackson 3.1.7、JUnit Jupiter 6.0.3、Tomcat 11.0.27。identity-hub 不使用 Spring Cloud、Spring Cloud Alibaba、MyBatis-Plus 或 MyBatis，因此只需要对齐其中与本项目相关的部分。当前开发机的 Maven 3.9.16 已运行在 JDK 21 上。

需求见 `specs/runtime-baseline/spec.md`，动机见 `proposal.md`。

## Goals / Non-Goals

**Goals:**

- 在 Java 21 上完成所有模块的编译、测试和可执行 jar 构建。
- 对齐 Spring Boot 4.1.2 及其管理的 Spring Framework 7、Spring Security 7、Jackson 3、JUnit 6、Tomcat 11。
- 将 Jackson 2 的运行时依赖和源码导入完整迁移到 Jackson 3，避免两套 mapper 共存。
- 保持既有 REST JSON、数据库 JSON 载荷和认证流程行为不变。
- 让测试基础设施与 JUnit 6 对齐，包括 ArchUnit 集成。

**Non-Goals:**

- 不引入 Spring Cloud、Spring Cloud Alibaba、MyBatis-Plus 或 MyBatis。
- 不重构认证状态机、插件 SPI、数据库表结构或对外 API。
- 不为了使用 Java 21 新特性而改写业务代码（虚拟线程、record pattern、switch pattern 等）。
- 不升级 Nimbus JOSE，除非升级过程中发现兼容性问题。
- 不修改已归档的 OpenSpec 变更文档。

## Decisions

### D1：直接升级到 Spring Boot 4.1.2 + Java 21

采用参考框架的 Spring Boot 4.1.2，并将根 POM 的 `java.version` 设为 21。Spring Boot 4.1.2 的 `spring-boot-starter-parent` 会把 `maven.compiler.release` 推导为 `${java.version}`，并已开启 `-parameters`，因此不需要额外复制参考框架的编译配置。

**替代方案**：先升到 Spring Boot 3.5.x + Java 21，再择机升 4.1。该方案风险更低，但会多一次迁移，且与参考框架继续分叉；本项目代码量不大，直接升级更划算。

### D2：完整迁移到 Jackson 3，不使用 `spring-boot-jackson2` 兼容层

Spring Boot 4 默认自动配置 Jackson 3 的 `JsonMapper`，参考框架也已经使用 `tools.jackson`。采用兼容层会让项目同时保留 Jackson 2 的 mapper/配置路径，后续仍要再迁移一次，因此直接迁移。

具体改动：

- `com.fasterxml.jackson.databind.*` → `tools.jackson.databind.*`。
- `com.fasterxml.jackson.core.JsonProcessingException` → `tools.jackson.core.JacksonException`。Jackson 3 的异常是 unchecked，原有 catch 可以保留，也可以按需简化。
- `com.fasterxml.jackson.core.type.TypeReference` → `tools.jackson.core.type.TypeReference`。
- `@JsonProperty`、`@JsonIgnore` 等注解仍使用 `com.fasterxml.jackson.annotation.*`，不迁移。
- `OidcDiscoveryClient` 的 `new ObjectMapper().setPropertyNamingStrategy(...).disable(...)` 改为 `JsonMapper.builder().propertyNamingStrategy(...).disable(...).build()`；Jackson 3 的 mapper 不可变，构建后不能再调用 setter。
- `PluginContractSerializationConfig` 的 `Jackson2ObjectMapperBuilderCustomizer` 改为 `JsonMapperBuilderCustomizer`，mixin 使用 `builder.addMixIn(AuthResult.class, AuthResultMixin.class)`。
- `authentication-plugin-oidc` 的显式依赖从 `com.fasterxml.jackson.core:jackson-databind` 改为 `tools.jackson.core:jackson-databind`；版本由 Boot 4.1.2 管理。

**替代方案**：引入 `spring-boot-jackson2` 并保留 Jackson 2 导入。该方案改动更小，但 Boot 4 的默认路径是 Jackson 3，兼容层只是过渡，不推荐作为最终状态。

### D3：保留 `spring-boot-starter-parent`，不导入 `cu-dependencies` BOM

identity-hub 只使用 Boot 管理的 Web、JDBC、Validation、Test、Security Crypto、SQLite 和 Jackson，直接使用 `spring-boot-starter-parent:4.1.2` 即可获得依赖与插件管理。`cu-dependencies` 还管理 Spring Cloud、MyBatis-Plus、Guava 等本项目未使用的依赖，导入后不会带来实际收益，反而增加版本来源的耦合。

**替代方案**：导入 `cu-dependencies:0.2.1` 以统一版本表。等 identity-hub 真正依赖框架模块时再引入更合适。

### D4：`spring-boot-starter-web` 改为 `spring-boot-starter-webmvc`

Boot 4 已把 `spring-boot-starter-web` 标记为 deprecated，并推荐 `spring-boot-starter-webmvc`。两者在 Boot 4.1.2 中的传递依赖相同，切换不会改变运行行为。

**替代方案**：保持 `spring-boot-starter-web` 以减少 diff。它可以继续工作，但会保留一个弃用入口。

### D5：SQLite 驱动版本交给 Boot 管理

Boot 4.1.2 管理 `sqlite-jdbc` 3.53.4.0。删除 `sso-server`、`authentication-plugin-oidc`、`user-directory` 中三个显式 `<version>3.45.3.0</version>`，避免手工版本与平台版本漂移。SQLite 文件格式向后兼容，现有 `data/login-demo.db` 不需要迁移。

### D6：ArchUnit 换用 `archunit-junit6:1.5.1`

JUnit 6 使用 JUnit Platform 6，ArchUnit 1.5.x 提供独立的 `archunit-junit6` 集成。`@AnalyzeClasses`、`@ArchTest` 的包名和用法不变，只替换两个模块的测试依赖坐标与版本。

**替代方案**：`archunit-junit5:1.5.1` 在 1.5.1 中也可以运行在 JUnit 6 Platform 上，但 `archunit-junit6` 语义更明确，避免未来再次调整。

### D7：Nimbus JOSE 保持 10.9.1

Nimbus 不依赖 Spring Boot 或 Jackson，10.9.1 在 Java 21 上可用。升级到 10.11 不是本次迁移的必需项，保持版本可以缩小变更面。

### D8：测试继续使用 `spring-boot-starter-test`

现有测试只使用 `MockMvcBuilders.standaloneSetup(...)`，不依赖 `@AutoConfigureMockMvc` 或 `@WebMvcTest`。`spring-boot-starter-test` 仍然提供 `spring-test`、JUnit 6、Mockito 和 AssertJ，因此不需要额外引入 `spring-boot-starter-webmvc-test`。如果后续引入自动配置的 MockMvc 测试，再补该 starter。

## Risks / Trade-offs

- **Jackson 3 默认行为变化** → 运行现有 MockMvc、JSON 契约测试和登录冒烟；如出现输出差异，可临时使用 `spring.jackson.use-jackson2-defaults` 定位，但最终以测试通过的 Jackson 3 默认值为准。
- **Boot 4 还可能有未扫描到的包移动或 API 移除** → 以 `mvn clean verify` 的编译错误为准逐项修复，不预先猜测。
- **JUnit 6 与 ArchUnit 1.5.1 的兼容性** → 使用 `archunit-junit6` 并执行全部架构测试；本地仓库未缓存时首次构建需要联网。
- **`@SpringBootTest` 的 Mock Web 环境变化** → 现有测试使用独立 `MockMvc`，不依赖 Boot 的 MockMvc 自动配置；若出现上下文启动问题，再按 Boot 4 测试 starter 拆分调整。
- **开发/CI 环境仍是 JDK 17** → `maven.compiler.release=21` 会让构建明确失败；需要在开发机和 CI 中安装 JDK 21。
- **Spring Security 7 的 BCrypt 行为** → `BCryptPasswordEncoder` 与既有哈希格式保持兼容；用预置账号测试覆盖。
- **Nimbus 版本未升级** → 不影响本次迁移；如后续有安全通告再单独升级。

## Migration Plan

1. 根 POM：Spring Boot 4.1.2、`java.version=21`。
2. 模块 POM：切换 `webmvc`、移除 SQLite 显式版本、ArchUnit 换 `archunit-junit6:1.5.1`、OIDC 模块 Jackson 坐标切换。
3. 先编译，集中修复 Boot 4 包移动、`@MockBean` 移除、Jackson 2 导入和配置方式。
4. 运行全部测试，修复 Jackson 3 行为差异与 JUnit 6/ArchUnit 集成问题。
5. 更新 README 和登录流程文档中的版本描述。
6. 启动 `sso-server`，做密码登录与 OIDC 登录冒烟。

**回滚策略**：本次不改数据库结构，回滚只需还原 POM 与源码改动并重新构建；现有 SQLite 数据文件与旧版本兼容。

## Open Questions

无。
