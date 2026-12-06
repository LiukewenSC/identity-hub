# Tasks

## 1. user-directory 模块骨架与公共契约

- [x] 1.1 在根 `pom.xml` 注册 `user-directory` 模块，创建模块 `pom.xml`（`spring-jdbc`、`spring-boot-autoconfigure`、测试依赖），运行 `mvn -q -pl user-directory -am -DskipTests package` 验证模块可构建。
- [x] 1.2 创建公共类型 `UserDirectory`、`UserAccountView`、`PasswordCredentialStore`、`PasswordCredential`，为字段语义和空结果写单元测试，运行 `mvn -q -pl user-directory test`。
- [x] 1.3 创建 `internal` 包的 `JdbcUserDirectory`、`JdbcPasswordCredentialStore`、`UserDirectoryAutoConfiguration` 和 `AutoConfiguration.imports`，用最小 Spring 上下文测试验证接口 Bean 与初始化器可装配。
- [x] 1.4 添加 ArchUnit 测试：外部包不得引用 `com.cu.sso.user.directory.internal`，`user-directory` 不得依赖 core/server/plugin 包；运行 `mvn -q -pl user-directory test` 验证规则生效。

## 2. 用户数据迁入 user-directory

- [x] 2.1 将 `UdAccount`、`UdAccountRepository`、`JdbcUdAccountRepository` 迁入 `user-directory` 的 internal 包，并把 `JdbcUdAccountRepositoryTest` 一并迁移；运行 `mvn -q -pl user-directory test` 验证按 username/uuid/email/phone 查询。
- [x] 2.2 实现 `UserDirectorySchemaInitializer` 与 `UserDirectorySeeder`，用预计算 BCrypt 哈希写入 admin/user1；用内存 SQLite 测试验证建表、幂等 seed，以及哈希能被 BCrypt 匹配。
- [x] 2.3 从宿主 `schema.sql` 删除 `ud_account` DDL，从 `data.sql` 删除用户种子；检查宿主 SQL 资源不再包含 `ud_account` 表的建表/插入语句（`ud_account_uuid` 引用列保留）。
- [x] 2.4 更新 `docs/登录流程完全指南.md` 中用户表、`UdAccountRepository` 和种子数据归属段落，检查文档描述的归属已改为 `user-directory`。

## 3. 主模块改用 UserDirectory

- [x] 3.1 `LoginServiceImpl` 构造器以 `UserDirectory` 替换 `UdAccountRepository`，`finishFirstAuth` 用 `findByUuid` 取账号状态；更新所有构造 `LoginServiceImpl` 的测试，运行 `mvn -q -pl sso-server -am test` 验证。
- [x] 3.2 `LoginFlowEngine` 以 `UserDirectory` 替换 `UdAccountRepository`，建立会话时按 UUID 取 username；补充或更新测试验证会话中的用户名正确。
- [x] 3.3 `OAuthServiceImpl` 以 `UserDirectory` 替换 `UdAccountRepository`，userinfo 从 `UserAccountView` 组装；补充 token 兑换与 userinfo 测试。
- [x] 3.4 将 core 的 `host.UserDirectory` 重命名为 `ExternalIdentityResolver`，`LocalUserResolver` 改为实现它并用 UD 字段查询；更新 OIDC 插件 import 与 `LocalUserResolverTest`、`OidcPluginTest`。
- [x] 3.5 `DataInitializer` 移除 `UdAccountRepository` 与密码初始化，只保留 OIDC 客户端密钥注入；更新 `DataInitializerTest`，运行 `mvn -q -pl sso-server test`。
- [x] 3.6 删除宿主 `UdAccount`、`UdAccountRepository`、`JdbcUdAccountRepository` 及旧测试，确认 `sso-server/src` 中不再出现 `UdAccountRepository` 引用；运行 `mvn -q -pl sso-server test`。
- [x] 3.7 更新 `docs/登录流程详解.md` 中 finish/auth/userinfo 流程段落，检查文档不再写 `udAccountRepository` 直查。

## 4. 密码插件接管校验

- [x] 4.1 `authentication-plugin-password` 增加 `user-directory` 与 `spring-security-crypto` 依赖；运行 `mvn -q -pl authentication-plugin-password -am -DskipTests package` 验证依赖与编译。
- [x] 4.2 `PasswordPlugin` 改为注入 `UserDirectory` + `PasswordCredentialStore`，实现查用户、状态判断、BCrypt 比对和错误码；`PasswordPluginAutoConfiguration` 同步注入；单元测试覆盖成功、密码错误、用户不存在、locked/disabled/archived、凭据缺失。
- [x] 4.3 删除 core 的 `PasswordValidationService`、`PasswordValidateResult` 和宿主 `DefaultPasswordValidationService`，确认全仓不再引用这些类型；运行模块全量编译。
- [x] 4.4 从 `sso-server` 的 `pom.xml` 移除 `spring-security-crypto`，运行 `mvn -q -pl sso-server dependency:tree` 确认该依赖只出现在密码插件。
- [x] 4.5 更新 `docs/登录流程核心设计决策说明.md` 中 D8/BCrypt 与插件边界段落，检查文档不再写“BCrypt 留在宿主”。

## 5. 集成验证

- [x] 5.1 在项目根运行 `mvn -q test`，确认 `authentication-plugin-core`、`authentication-plugin-password`、`authentication-plugin-oidc`、`sso-server` 全部通过。
- [x] 5.2 删除 `data/login-demo.db`、`login-demo.db-wal`、`login-demo.db-shm`，启动应用，确认 UD 自动建表并 seed，`admin/admin123` 与 `user1/password1` 可完成密码登录。
- [x] 5.3 本地 OIDC IdP 可用时手工走一次 OIDC 登录；至少运行 OIDC 相关测试，确认登录态、trace、会话和错误码行为未变。
- [x] 5.4 运行 `openspec validate refactor-user-directory-module --json` 与 `openspec status --change refactor-user-directory-module --json`，确认 change 可以进入 apply。

## Workflow follow-up

- Archive the change after implementation and review are complete.
- Verify the archived specs and change status after archive.
