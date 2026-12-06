# Proposal

## Why

identity-hub 当前仍以 Java 17 + Spring Boot 3.3.0 为基线，而团队框架 `kewen-framework` 已统一到 Java 21 + Spring Boot 4.1.2。继续停留在旧基线会让本项目与框架的依赖版本、Jackson 序列化实现和测试基础设施持续分叉，也错过 Spring Boot 4 / Spring Framework 7 的安全与维护窗口。

## What Changes

- **BREAKING**：构建与运行基线从 Java 17 升级到 Java 21，Spring Boot 从 3.3.0 升级到 4.1.2。
- **BREAKING**：随 Spring Boot 4 升级到 Spring Framework 7.0、Spring Security 7.1、Tomcat 11 和 JUnit Jupiter 6。
- **BREAKING**：JSON 处理从 Jackson 2 迁移到 Jackson 3（`tools.jackson` 包），包括 `ObjectMapper` 配置方式、异常类型和 OIDC 插件的 Jackson 依赖坐标。
- 将 `@MockBean` 迁移为 `@MockitoBean`，将 `JdbcClientAutoConfiguration` 导入更新到 Boot 4 的新包。
- 将 ArchUnit 从 `archunit-junit5:1.3.0` 升级为 `archunit-junit6:1.5.1`，以匹配 JUnit 6 测试平台。
- 移除各模块中 `sqlite-jdbc` 的显式版本，改由 Spring Boot 4.1.2 统一管理（3.53.4.0）。
- 保持 `nimbus-jose-jwt` 现有版本；本项目不使用 Spring Cloud、MyBatis-Plus，因此不引入参考框架中的对应 BOM。
- 同步更新 README 与登录流程文档中的 Java / Spring Boot 版本描述。

## Capabilities

### New Capabilities

- `runtime-baseline`: 定义项目的构建与运行基线，包括 Java 21、Spring Boot 4.1.2、Jackson 3、JUnit 6 / ArchUnit 6，以及升级后 JSON 契约和认证流程必须保持的兼容性。

### Modified Capabilities

无。本次升级不改变认证、用户目录或插件契约的对外行为，只替换实现所依赖的运行时与序列化库。

## Impact

- 构建文件：根 `pom.xml`、`sso-server/pom.xml`、`user-directory/pom.xml`、`authentication-plugin-oidc/pom.xml`。
- 主代码：OIDC 插件中的 Jackson 读取与配置、sso-server 中的 JSON 序列化/反序列化、自定义 Jackson 配置、`JdbcClientAutoConfiguration` 导入。
- 测试代码：`@MockBean` 使用点、ArchUnit 测试依赖。
- 文档：`README.md`、`docs/登录流程详解.md`、`docs/登录流程完全指南.md`。
- 运行时：需要 JDK 21；SQLite 驱动由 Boot 管理，现有 `data/login-demo.db` 数据文件保持兼容。
- 不改变对外 API、数据库表结构或认证流程语义。
