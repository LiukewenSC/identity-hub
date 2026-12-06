# Design

## Context

当前工程已拆成 `authentication-plugin-core`、`authentication-plugin-oidc`、`authentication-plugin-password`、`sso-server` 四个模块。密码插件的 `authenticate` 只把用户名和密码转交给宿主的 `PasswordValidationService`；真正的用户查询、账号状态判断和 BCrypt 比对都在 `DefaultPasswordValidationService`。同时 `ud_account` 被 `LoginServiceImpl`、`LoginFlowEngine`、`OAuthServiceImpl`、`LocalUserResolver`、`DataInitializer` 直接查询，用户数据访问没有收口。

本次是开发阶段重构，不做兼容迁移：可以删除旧接口、重建开发库、调整模块依赖。认证轨迹、登录状态机、会话和 CSRD 的行为保持不变。需求见 `specs/`，动机见 `proposal.md`。

## Goals / Non-Goals

**Goals:**

- 新增单模块 `user-directory`，统一拥有用户账号和密码凭据数据，并为组织机构数据保留归属，对外只暴露稳定接口。
- 密码插件接管密码校验、账号状态判断和细粒度错误码，删除宿主 `PasswordValidationService` 链路。
- 主模块和插件不再直接访问 `ud_account`，所有用户数据读取通过 `user-directory`。
- `user-directory` 自己负责建表、演示种子数据和自动装配。
- 保持 OIDC 认证、登录状态机、trace 一次性消费、会话和 CSRD 行为不变。

**Non-Goals:**

- 不实现组织机构表的实际 DDL 与查询；当前仓库没有组织机构表，只预留 `OrganizationDirectory` 的位置。
- 不实现改密、密码过期、失败次数锁定等密码策略；`PasswordCredentialStore` 先只读。
- 不拆 `user-directory-api` / `user-directory-impl` 两个模块；本次选择单模块 + internal 包。
- 不做运行时外部插件隔离或独立数据库账号；包边界和架构测试是本次的约束手段。
- 不改变 OIDC 外部主体映射规则、登录阶段枚举和对外 HTTP 路径。

## Decisions

### D1 单模块 `user-directory` 的包结构

新增 Maven 模块 `user-directory`，包根 `com.cu.sso.user.directory`：

```
com.cu.sso.user.directory
  UserDirectory                  public 身份查询接口
  UserAccountView                public 只读身份视图
  PasswordCredentialStore        public 密码凭据读取接口（过渡）
  PasswordCredential             public 密码凭据视图
  UserDirectoryAutoConfiguration public 自动装配
  internal/
    JdbcUserDirectory
    JdbcPasswordCredentialStore
    UserDirectorySchemaInitializer
    UserDirectorySeeder
```

`internal` 类为了 Spring 装配仍然 `public`，但约定只允许 `user-directory` 内部引用。`sso-server` 通过 `AutoConfiguration.imports` 装配 UD，不依赖组件扫描。这样做的代价是插件会传递依赖 `spring-jdbc` 和 `spring-boot-autoconfigure`，可接受；如果以后第三方插件增多，再拆 API/impl。

替代方案：拆 `user-directory-api` + `user-directory-impl`。否决理由：当前只有两个认证插件和宿主使用，单模块更轻；用 ArchUnit 规则约束 internal 包即可。若未来需要编译器强制隔离，再拆分不影响公共接口。

### D2 数据归属：UD 拥有用户域，宿主保留认证编排

`user-directory` 拥有：

- `ud_account` 表及其 Jdbc 仓储；
- `password_hash` 列和密码凭据读取；
- 未来的组织机构表及其查询接口；
- 用户表的建表与演示种子数据。

`sso-server` 保留：

- `authentication_plugin_instance` 认证源实例配置；
- `login_state`、`auth_trace`、`login_session`、`oauth_code`、`oauth_application`；
- 登录状态机、trace 校验与回填、会话建立、CSRD、OAuth2 端点。

`LocalUserResolver` 仍留在宿主：它需要读取认证源实例的 `user_field_mapping`，再调用 UD 的字段查询。协议主体映射规则不进入 UD。

### D3 用户查询与密码凭据分成两组接口

```java
public interface UserDirectory {
    Optional<UserAccountView> findByUsername(String username);
    Optional<UserAccountView> findByUuid(String uuid);
    Optional<UserAccountView> findByEmail(String email);
    Optional<UserAccountView> findByPhone(String phone);
}

public interface PasswordCredentialStore {
    Optional<PasswordCredential> findByUserUuid(String userUuid);
}
```

`UserAccountView` 包含 `uuid`、`username`、`displayName`、`email`、`phone`、`enabled`、`locked`、`archived`，不含密码哈希。`PasswordCredential` 只包含 `userUuid` 和 `passwordHash`。

为什么不让 `UserAccountView` 直接带 `passwordHash`：OIDC、OAuth2 userinfo、管理端等消费者不需要密码材料；独立接口让“身份目录”保持干净，也让未来把哈希迁到密码插件私有表时只需删除凭据接口。

替代方案：UD 直接提供 `validatePassword`。否决理由：密码插件会重新退化成转发层，和本次目标相反。

### D4 密码校验逻辑归密码插件

`PasswordPlugin.authenticate` 的新流程：

```text
UserAccountView user = userDirectory.findByUsername(request.username)
    不存在 -> USER_NOT_FOUND
    locked -> USER_IS_LOCKED
    !enabled -> USER_IS_NOT_ENABLED
    archived -> USER_IS_ARCHIVED

PasswordCredential credential = passwordCredentialStore.findByUserUuid(user.uuid)
    不存在 -> USER_ERROR_PASSWORD
    BCrypt.matches(request.password, credential.passwordHash) 失败 -> USER_ERROR_PASSWORD

AuthResult.success(user.username, user.uuid, user.displayName)
```

`BCryptPasswordEncoder` 从 `sso-server` 移到 `authentication-plugin-password`。`PasswordValidationService`、`PasswordValidateResult`、`DefaultPasswordValidationService` 删除。宿主 `finishFirstAuth` 仍会在消费 trace 前复核账号状态，作为最后一道防线；这层复核不替代插件内的状态判断。

### D5 命名冲突：core 的 `UserDirectory` 改名 `ExternalIdentityResolver`

`authentication-plugin-core` 现有的 `host.UserDirectory` 语义是“协议主体 → 本地账号”，不是通用用户目录。改名为 `ExternalIdentityResolver`，返回 `AuthenticatedPrincipal`（仅 uuid、username、displayName）。`LocalUserResolver` 实现该接口，内部用 `UserDirectory` 和认证源实例仓储完成映射。

这样：

- UD 的 `UserDirectory` 负责直接字段查询，协议中立；
- core 的 `ExternalIdentityResolver` 负责 OIDC/SAML 的实例映射，仍由宿主实现；
- OIDC 插件只依赖 core，不感知 UD；
- 密码插件依赖 core + UD，不经过外部主体映射。

### D6 宿主改造点

- `LoginServiceImpl`：构造器去掉 `UdAccountRepository`，增加 `UserDirectory`；`finishFirstAuth` 用 `findByUuid` 取账号状态。
- `LoginFlowEngine`：去掉 `UdAccountRepository`，增加 `UserDirectory`；建立会话时按 UUID 取 username。
- `OAuthServiceImpl`：去掉 `UdAccountRepository`，增加 `UserDirectory`；userinfo 用 `UserAccountView`。
- `LocalUserResolver`：改用 `UserDirectory` 的字段查询，保留实例映射 switch。
- `DataInitializer`：移除 `UdAccountRepository` 和密码初始化，只保留 OIDC 客户端密钥注入。
- `schema.sql` / `data.sql`：删除 `ud_account` 建表和用户种子；`data.sql` 只保留应用与认证源实例。
- 删除 `UdAccount`、`UdAccountRepository`、`JdbcUdAccountRepository` 及其测试。

### D7 建表与种子数据

`user-directory` 的 `UserDirectorySchemaInitializer` 负责：

```sql
CREATE TABLE IF NOT EXISTS ud_account (
  uuid TEXT PRIMARY KEY,
  username TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  display_name TEXT,
  email TEXT,
  phone TEXT,
  enabled INTEGER DEFAULT 1,
  locked INTEGER DEFAULT 0,
  archived INTEGER DEFAULT 0
);
```

`UserDirectorySeeder` 写入 `admin` / `user1`，密码哈希使用预计算 BCrypt 字符串，UD 不依赖 `spring-security-crypto`。宿主启动脚本不再插用户数据，因此 UD 初始化与宿主 SQL 初始化没有顺序耦合；UD 的自动装配在首次查询前完成建表和播种即可。

开发库 `data/login-demo.db` 直接删除重建；`data/oidc-client-secret.txt` 保留。不写迁移脚本。

### D8 错误码保持细粒度

密码插件继续返回 `USER_NOT_FOUND`、`USER_IS_LOCKED`、`USER_IS_NOT_ENABLED`、`USER_IS_ARCHIVED`、`USER_ERROR_PASSWORD`。这些字符串通过现有 `AuthResult.failure(String, String)` 返回，HTTP 响应结构不变。密码插件内用常量集中定义，避免散落魔法字符串。宿主 `AuthenticationCompletionService` 的成功/失败编排不变。

### D9 单模块隔离约束

在 `user-directory` 的测试中增加 ArchUnit 规则：

- 除 `com.cu.sso.user.directory` 自身外，不允许引用 `..internal..`；
- `user-directory` 不得依赖 `com.cu.sso.server`、`com.cu.sso.plugin` 或插件模块；
- `authentication-plugin-password` 不得引用 `com.cu.sso.server`。

如果 ArchUnit 依赖成本不可接受，退化为一个基于编译产物扫描的轻量测试；不接受只靠注释约定。

## Risks / Trade-offs

- [单模块 internal 包不是编译器强制] → ArchUnit 规则 + 代码评审；未来需要硬隔离时再拆 API/impl。
- [密码插件传递依赖 Spring JDBC] → 接受；插件本来就可能需要宿主 DataSource 写私有状态，OIDC 插件已依赖 `spring-jdbc`。
- [`PasswordCredentialStore` 对整个 classpath 可见] → 约定只允许密码插件使用；后续可把哈希迁入密码插件私有表并删除该接口。
- [UD 建表/播种晚于首次查询] → 自动装配中把 schema 初始化与 seed 放在同一个初始化器，并加启动测试；宿主 SQL 不再碰用户表。
- [开发库重建导致演示数据丢失] → 仅删除 `data/login-demo.db*`，保留 `data/oidc-client-secret.txt`；种子数据由 UD 重建。
- [宿主 `finishFirstAuth` 与插件重复检查账号状态] → 保留宿主复核作为 defense in depth，避免插件漏检导致锁定账号建立会话。
- [OIDC 插件重命名接口产生改动] → 仅改 import 与实现类名，认证行为不变；OIDC 测试覆盖映射与回调。
- [文档仍描述宿主 BCrypt 校验] → 在同一变更中更新三份登录流程文档的相关段落。

## Migration Plan

开发阶段，无生产数据，按以下顺序执行：

1. 新建 `user-directory` 模块骨架、公共接口、internal Jdbc 实现、自动装配和测试。
2. 把 `UdAccount`、`UdAccountRepository`、`JdbcUdAccountRepository` 及测试迁入 UD；新增 UD schema 与 seed。
3. 宿主 `schema.sql` / `data.sql` 删除用户表与用户种子；删除旧仓储。
4. 改造 `LoginServiceImpl`、`LoginFlowEngine`、`OAuthServiceImpl`、`LocalUserResolver`、`DataInitializer` 使用 `UserDirectory`。
5. 密码插件改造：注入 UD 接口，接管 BCrypt、状态判断和错误码；删除 `PasswordValidationService` / `PasswordValidateResult` / `DefaultPasswordValidationService`。
6. core 的 `UserDirectory` 改名 `ExternalIdentityResolver`，更新 OIDC 插件与 `LocalUserResolver`。
7. 删除开发库 `data/login-demo.db`、`-wal`、`-shm`，启动应用让 UD 重建；跑全量测试和一次密码/OIDC 手工登录。
8. 更新 specs 归档前的文档与测试。

回滚：整体 revert 本变更即可；开发库可由旧宿主的 `schema.sql` / `data.sql` 重建，没有不可逆数据迁移。

## Open Questions

- 组织机构表的实际字段和接口形状未知；本次只保留 `OrganizationDirectory` 的位置，不写 DDL。等有真实组织数据模型时再补 spec 和实现。
- 改密流程是否需要 `PasswordCredentialStore.updatePasswordHash`，以及密码策略（过期、失败次数）是否也归密码插件，留到下一个变更。
- 是否需要在架构测试中禁止非密码插件引用 `PasswordCredentialStore`；当前先靠命名和评审，等出现第二个密码类插件时再收紧。
