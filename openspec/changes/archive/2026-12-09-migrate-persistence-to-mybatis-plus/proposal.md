# Proposal

## Why

当前关系库访问由 `JdbcClient` 直接写在仓储和部分 service 实现中，行映射、目标列更新、upsert 和动态查询存在大量重复；团队希望统一到 MyBatis-Plus，降低手写映射和 SQL 维护成本。本次变更只替换持久化实现，不改变对外行为、数据库结构或业务流程。

## What Changes

- 在 `sso-server` 与 `user-directory` 引入 MyBatis-Plus 3.5.19 的 Spring Boot 4 starter；保留 `spring-jdbc`/`JdbcClient` 用于 DDL、种子数据和插件私有密钥。
- 为 `application_plugin_instance`、`authentication_plugin_instance`、`notification_plugin_instance`、`notification_setting`、`ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 增加 Mapper 与实体。
- 用 `Mybatis*Repository` 替换纯仓储的 `Jdbc*` 实现，Repository 接口与 Service 调用方保持不变。
- `UserManagement`、`OrganizationManagement`、`PasswordCredentialManager` 保留现有业务校验、事务和返回结构，只把内部 SQL 下沉到 Mapper；不引入 MyBatis-Plus 的 `IService`/`ServiceImpl`。
- 删除被替换的 `Jdbc*` 实现；`JdbcUserDirectory`、`JdbcApplicationRegistry` 不包含 SQL，分别改名为 `DefaultUserDirectory`、`RepositoryApplicationRegistry`。
- 更新仓储/服务测试与持久化文档；行为覆盖仍以现有 OpenSpec 能力为准。

**BREAKING**：无。数据库 schema、REST 契约、错误码、JSON 载荷和登录流程均不变。

## Capabilities

### New Capabilities

无。本次是纯实现重构，不新增系统行为。

### Modified Capabilities

无。现有 `user-management`、`organization-management`、`application-plugin-instance-management`、`authentication-source-management`、`notification-source-management`、`user-directory`、`runtime-baseline` 的行为要求不变；因此本变更在 `.openspec.yaml` 中设置 `skip_specs: true`。

## Impact

- 代码：`sso-server`、`user-directory` 的 repository/internal 包、测试与文档。
- 依赖：新增 `com.baomidou:mybatis-plus-spring-boot4-starter`（目标 3.5.19）；`spring-boot-starter-jdbc` 保留。
- 数据：不新增或修改表结构，不迁移数据；现有 SQLite 文件可直接复用。
- 行为：所有 API、状态机、事务边界、唯一约束与敏感信息保护保持不变。
