# Proposal

## Why

当前 `user-directory` 只有一张 `ud_account`：`uuid` 同时承担数据库主键和 OIDC `sub` / SAML NameID 等对外身份，密码哈希与账号状态混在同一张表，且没有组织机构、主部门/兼职关系和任何管理写接口。它只能支撑演示种子数据，无法支撑真实账号生命周期和身份系统的 5A 账号域。

这次把 `user-directory` 升级为「用户 + 凭据 + 组织机构」目录，并补齐管理端，使用户可以按工号和组织编码稳定对外，同时把内部数字主键限制在系统内部。

## What Changes

- **BREAKING** 删除 `ud_account.uuid`，账号表改名为 `ud_user`，以 `id`（Long）作为唯一主键；新增 `employee_no` 作为对外身份键，非空、唯一、创建后不可修改、不可复用。
- **BREAKING** 密码等凭据从账号表拆到 `ud_user_credential`，包含 `password`、`enabled`、`password_expired_time`、`account_locked_deadline`、`remark`；`password` 允许为空，支持外部认证账号。
- 新增 `ud_dept` 组织机构树：`dept_code` 非空、唯一、不可修改、不可复用；`id=0` 为根部门，`parent_id=0` 表示根；删除改为归档。
- 新增 `ud_user_dept`：`is_primary=1` 表示主部门，`0` 表示兼职部门；一个用户必须有且只有一个主部门。
- 本次新增/改动的四张表不使用外键，完整性由 `user-directory` 业务层保证；现有表已有外键保持不动。
- **BREAKING** 现有 `auth_trace`、`login_state`、`login_session`、`oauth_code`、`oauth_access_token` 的 `ud_account_uuid` / `user_uuid` 改为 `user_id`；内部关联统一使用数字用户 ID。
- **BREAKING** OIDC `sub`、SAML NameID 改为 `employee_no`；OIDC/SAML 追加 `employee_no`、`dept_code`、`dept_codes` 声明；数字 `user_id` 不对外暴露。
- 认证源本地映射字段改为 `employeeNo`、`username`、`email`、`phone`，移除 `uuid` 和 `id`。
- 新增管理端 `user-directory` 写接口和 `/api/admin/v1/users`、`/api/admin/v1/departments` REST API，覆盖用户 CRUD、启停/锁定/归档、密码创建/重置、部门树维护。
- 管理后台新增「用户管理」「组织机构」两个 Tab。
- 禁用/锁定/归档用户时立即删除该用户的 `login_session`；OAuth2 令牌暂不撤销，按过期时间失效。
- `password_expired_time`、`account_locked_deadline` 只建模和管理端只读展示，本期不改变登录拦截逻辑。
- **BREAKING** 旧演示库不迁移：删除 `data/login-demo.db` 重建，种子数据改用 `ud_user` / `ud_dept`。

## Capabilities

### New Capabilities

- `user-management`: 用户账号的管理端行为，包括用户 CRUD、工号、账号状态、密码凭据、主部门与兼职部门分配、归档和会话失效。
- `organization-management`: 组织机构树的管理端行为，包括部门编码、单根树、创建/修改/移动/排序/归档以及删除保护。

### Modified Capabilities

- `user-directory`: 用户目录的数据归属、表结构、查询接口和管理写接口从 `ud_account` + `uuid` 迁移到 `ud_user` + `id` + `employee_no`，并新增凭据和组织机构数据所有权。
- `password-authentication-plugin`: 密码插件按用户数字 ID 读取凭据，并遵守 `credential.enabled`；密码过期与自动锁定字段本期只建模不拦截。
- `authentication-plugin-spi`: `AuthResult` 和用户目录视图从 `uuid` 迁移到 `userId` + `employeeNo`，插件不得再依赖 `uuid`。
- `oidc-application-plugin`: OIDC `sub` 改为 `employee_no`，并追加 `employee_no`、`dept_code`、`dept_codes` 声明。
- `saml-application-plugin`: SAML NameID 和用户属性从 `uuid` 迁移到 `employee_no`，并追加主部门/全部部门编码属性。
- `oauth2-application-plugin`: OAuth2 userinfo 的 `sub` 改为 `employee_no`，追加部门和工号声明。
- `application-plugin-spi`: `ApplicationUserView` 和 `ApplicationSessionView` 从 `uuid` 迁移到 `userId` / `employeeNo` / 部门编码。
- `authentication-source-management`: 认证源本地用户映射字段白名单移除 `uuid`/`id`，新增 `employeeNo`。
- `local-user-field-mapping`: 外部认证主体到本地用户的映射字段改为 `employeeNo`、`username`、`email`、`phone`。

## Impact

- `user-directory`：新增四张表、根部门种子、管理写接口、密码哈希与凭据管理、组织树校验、唯一约束和事务测试。
- `sso-server`：新增用户/组织管理 Controller、Service、DTO、错误码；`LoginSessionRepository` 增加按用户删除；现有 schema 的账号引用列改为 `user_id`。
- `authentication-plugin-core` / 密码、邮箱、短信插件：`AuthResult` 和 `UserView` 契约变化。
- `application-plugin-core` / OAuth2、OIDC、SAML 插件：用户视图、会话视图、`sub`/NameID、声明和配置字段变化。
- `frontend/admin`：新增用户管理、组织机构页面和 API 客户端。
- 文档：`README.md`、`docs/登录流程*.md` 中 `ud_account`、`uuid`、子/NameID 的描述同步更新。
- 顺带修复 `oidc-application-plugin` 与 `oauth2-application-plugin` 主 spec 的历史编码损坏，内容取自对应归档 delta，不改变既有需求。
- **BREAKING**：现有数据库、OIDC/SAML 下游应用的用户绑定、管理 API 路径、插件契约、演示种子都不再兼容。
- 非目标：角色/权限、租户、审计、JIT 自动建号、外部身份绑定、批量导入、OAuth2 令牌主动撤销。
