# Proposal

## Why

当前密码插件只是把凭据校验转发给宿主的 `PasswordValidationService`，插件本身几乎没有认证逻辑；同时 `ud_account` 被主模块直接查询，用户数据访问散落在 `LoginServiceImpl`、`LoginFlowEngine`、`OAuthServiceImpl`、`LocalUserResolver` 和 `DataInitializer` 中。随着认证方式和用户数据增长，这会让插件边界形同虚设，也让用户域难以独立演进。

## What Changes

- 新增 `user-directory` 模块，拥有 `ud_account`、密码凭据数据，并为未来的组织机构数据保留归属；对外只暴露 `UserDirectory`、`UserAccountView`、`PasswordCredentialStore`、`PasswordCredential` 接口，主模块和插件不再直接查询 `ud_account`。
- 密码插件改为通过 `UserDirectory` 查用户、通过 `PasswordCredentialStore` 读密码哈希，并在插件内完成 BCrypt 比对、账号状态判断和错误码生成。
- **BREAKING** 删除 `authentication-plugin-core` 中的 `PasswordValidationService`、`PasswordValidateResult`，删除宿主 `DefaultPasswordValidationService`；密码校验不再由宿主提供。
- **BREAKING** 将 `authentication-plugin-core` 的 `host.UserDirectory` 重命名为 `ExternalIdentityResolver`，避免与 `user-directory` 模块的 `UserDirectory` 重名；OIDC 外部主体映射仍由宿主实现。
- **BREAKING** 从宿主 `schema.sql` / `data.sql` 移除 `ud_account` 的建表和种子数据，改由 `user-directory` 自己初始化；开发库直接重建，不做数据迁移。
- `spring-security-crypto` 依赖从 `sso-server` 移到 `authentication-plugin-password`。
- 主模块的 `LoginServiceImpl`、`LoginFlowEngine`、`OAuthServiceImpl`、`LocalUserResolver`、`DataInitializer` 改为使用 `user-directory` 的接口。
- 更新 `authentication-plugin-spi` 的宿主回调与凭据边界要求；新增 `user-directory` 与 `password-authentication-plugin` 两个能力规范。

## Capabilities

### New Capabilities

- `user-directory`: 用户身份目录与密码凭据数据的封装边界：账号查询、账号状态、密码凭据读取、组织机构数据归属，以及“外部模块不得直接访问用户表”的约束。
- `password-authentication-plugin`: 密码认证插件的可观察行为：通过用户目录定位用户、校验账号状态与密码、返回细粒度错误码，以及密码哈希不进入通用身份视图。

### Modified Capabilities

- `authentication-plugin-spi`: 宿主回调能力从“提供密码校验服务”改为“提供用户目录与密码凭据读取”；通用账号引用仍不得含密码材料，密码插件通过独立的凭据接口读取哈希。

## Impact

- `authentication-plugin-core`: 删除 `host.PasswordValidationService`、`host.PasswordValidateResult`，`host.UserDirectory` 改名 `ExternalIdentityResolver`。
- 新模块 `user-directory`: 新增公共接口、Jdbc 实现、自动装配、schema 与种子数据；依赖 `spring-jdbc`、`spring-boot-autoconfigure`，不依赖 core 和插件。
- `authentication-plugin-password`: 改为依赖 `user-directory` 和 `spring-security-crypto`，`PasswordPlugin` 接管校验逻辑，自动装配注入 UD 接口。
- `authentication-plugin-oidc`: 仅调整 `ExternalIdentityResolver` 引用，认证行为不变。
- `sso-server`: 移除 `UdAccount`、`UdAccountRepository`、`JdbcUdAccountRepository`、`DefaultPasswordValidationService` 及对 `ud_account` 的直接查询；`schema.sql` / `data.sql` 移除用户表与种子；`spring-security-crypto` 依赖移除；测试与文档更新。
- 数据库：开发库 `data/login-demo.db` 可直接重建，不保留旧数据。
- 文档：`docs/登录流程核心设计决策说明.md`、`docs/登录流程详解.md`、`docs/登录流程完全指南.md` 中涉及 BCrypt/宿主校验/`ud_account` 的描述需要同步。
