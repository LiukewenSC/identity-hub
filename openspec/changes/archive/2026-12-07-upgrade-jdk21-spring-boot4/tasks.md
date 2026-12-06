# Tasks

## 1. 构建基座

- [x] 1.1 根 `pom.xml` 将 `spring-boot-starter-parent` 升到 4.1.2、`java.version` 设为 21；运行 `mvn -q help:evaluate -Dexpression=maven.compiler.release -DforceStdout` 验证输出为 `21`
- [x] 1.2 `sso-server/pom.xml` 将 `spring-boot-starter-web` 换成 `spring-boot-starter-webmvc`；运行 `mvn -q -pl sso-server dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-webmvc` 验证依赖存在
- [x] 1.3 删除 `sso-server`、`authentication-plugin-oidc`、`user-directory` 中 `sqlite-jdbc` 的显式版本；运行 `mvn -q dependency:tree -Dincludes=org.xerial:sqlite-jdbc` 验证解析为 3.53.4.0
- [x] 1.4 将 `sso-server`、`user-directory` 的 ArchUnit 依赖改为 `archunit-junit6:1.5.1`；运行 `mvn -q -pl sso-server,user-directory dependency:tree -Dincludes=com.tngtech.archunit` 验证 artifact 为 `archunit-junit6`
- [x] 1.5 `authentication-plugin-oidc/pom.xml` 将 Jackson 依赖改为 `tools.jackson.core:jackson-databind`（版本交给 Boot 管理）；运行 `mvn -q -pl authentication-plugin-oidc dependency:tree -Dincludes=tools.jackson.core:jackson-databind` 验证依赖存在

## 2. Boot 4 API 与测试适配

- [x] 2.1 `UserDirectoryAutoConfiguration` 改用 `afterName = "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration"`，避免 `user-directory` 硬依赖 Boot 4 的 `spring-boot-jdbc` 模块；运行 `mvn -q -pl user-directory -DskipTests compile` 验证编译通过
- [x] 2.2 将 `PluginStateTransactionBoundaryTest` 与 `OidcAuthenticationPluginInstanceTest` 中的 `@MockBean` 改为 `@MockitoBean`；运行 `mvn -q -pl sso-server -am -Dtest=PluginStateTransactionBoundaryTest,OidcAuthenticationPluginInstanceTest -Dsurefire.failIfNoSpecifiedTests=false test` 验证两个测试类通过

## 3. Jackson 3 源码迁移

- [x] 3.1 迁移 OIDC 插件的 Jackson 导入，并把 `OidcDiscoveryClient` 的 mapper 配置改为 `JsonMapper.builder().propertyNamingStrategy(...).disable(...).build()`；运行 `mvn -q -pl authentication-plugin-oidc -am test` 验证全部 OIDC 测试通过
- [x] 3.2 迁移 sso-server 中的 `ObjectMapper` / `JsonNode` / `TypeReference` 导入，并将 `JsonProcessingException` 捕获改为 `JacksonException`；运行 `mvn -q -pl sso-server -am -DskipTests compile` 验证编译通过
- [x] 3.3 将 `PluginContractSerializationConfig` 改为 `JsonMapperBuilderCustomizer` 并使用 `builder.addMixIn(...)`；运行 `mvn -q -pl sso-server -am -Dtest=OidcSensitiveDataTest,RedirectCallbackControllerTest,MockOidcRemovalTest -Dsurefire.failIfNoSpecifiedTests=false test` 验证序列化与回调测试通过
- [x] 3.4 运行 `mvn -q -pl sso-server -am test`，验证登录状态、会话、sp_code、认证轨迹等 JSON 持久化相关测试全部通过

## 4. 文档

- [x] 4.1 更新 `README.md`、`docs/登录流程详解.md`、`docs/登录流程完全指南.md` 中的 Java / Spring Boot 版本描述，并确认不再出现当前基线为 Java 17 或 Spring Boot 3.3 的表述

## 5. 集成验证

- [x] 5.1 在仓库根目录运行 `mvn clean verify`，验证所有模块编译、测试和打包通过
- [x] 5.2 运行依赖检查：确认不存在 `com.fasterxml.jackson.core:jackson-databind`，存在 `tools.jackson.core:jackson-databind`，JUnit Jupiter 为 6.x，ArchUnit 为 1.5.1 的 `archunit-junit6`
- [x] 5.3 启动 `sso-server`，使用预置账号完成密码登录，验证会话建立与结果获取正常
- [x] 5.4 使用已配置的 OIDC 认证源完成一次授权、回调、轨迹回填和结果获取，验证 Discovery、Token 解析与敏感字段保护正常
- [x] 5.5 使用现有 `data/login-demo.db` 启动并重复一次登录流程，验证升级后的驱动可以读取既有数据

## Workflow follow-up

- 项目评审通过后归档本变更，并确认归档后的 `runtime-baseline` 规格生效。
