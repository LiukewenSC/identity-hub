# Tasks

## 1. 数据模型与用户目录基础

- [x] 1.1 在 `UserDirectorySchemaInitializer` 创建 `ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 及唯一索引，预置 `id=0` 根部门；验证建表语句不包含外键，`user-directory` 集成测试通过。
- [x] 1.2 在 `UserDirectorySchemaInitializer` 增加旧 `ud_account` 结构检测和重建提示；用旧库 fixture 验证启动失败且错误信息包含 `data/login-demo.db`。
- [x] 1.3 更新 `UserDirectorySeeder`，写入演示用户、凭据、部门、主部门和兼职部门；验证种子幂等、根部门唯一、用户工号和部门编码唯一。
- [x] 1.4 将 `UserAccountView` 重命名为 `UserView`，增加数字 ID 和工号，移除 UUID；更新 `UserDirectory` 查询方法和内部仓储，验证单元测试和 ArchUnit。部门编码由管理详情和 `ApplicationUserView` 提供，不塞进认证只读视图。
- [x] 1.5 使用 Spring Security `PasswordEncoder`（`PasswordEncoderFactories.createDelegatingPasswordEncoder()`）和 `PasswordCredentialManager`，把 `spring-security-crypto` 依赖从密码插件迁移到 `user-directory`；验证哈希和重置密码测试，更新依赖归属文档。
- [x] 1.6 为四张表补唯一约束测试：工号、部门编码、用户名、非空邮箱、非空手机号、用户部门对、单主部门；验证重复写入被拒绝。
- [x] 1.7 为无外键引用完整性补测试：创建用户引用不存在/已归档部门、归档有子部门/有用户的部门、事务中途失败回滚；验证不产生孤儿数据。

## 2. 用户与组织管理服务

- [x] 2.1 实现 `UserManagement` 公共接口和内部实现：创建、修改、详情、列表、启用/禁用、锁定/解锁、归档/恢复；验证服务测试覆盖字段校验和状态迁移。
- [x] 2.2 实现用户部门分配：提交完整的主部门 + 兼职部门集合，事务内替换关联；验证至少一个主部门、单主部门、重复部门、归档部门被拒绝。
- [x] 2.3 实现密码设置/重置接口，密码可空、哈希落库、响应不含密码材料；验证创建无密码用户和重置密码测试。
- [x] 2.4 实现用户列表搜索、状态过滤、部门过滤（含/不含子部门）和分页；验证 SQL 参数化、默认排除归档用户、分页上下界。
- [x] 2.5 实现 `OrganizationManagement` 公共接口和内部实现：树查询、扁平列表、创建、改名、移动、排序、归档；验证服务测试。
- [x] 2.6 实现组织树规则：根部门不可移动/归档/改编码、禁止成环、禁止移动到归档部门、同父节点名称唯一；验证负向测试。
- [x] 2.7 实现部门归档保护：有子部门或有主部门/兼职用户时拒绝归档；验证冲突错误并返回可识别数量。
- [x] 2.8 为所有公共接口和实现补齐类级/方法级 Javadoc，关键判断写中文行内注释；运行 `mvn -pl user-directory checkstyle:check` 通过。

## 3. 宿主模型与认证链路

- [x] 3.1 将宿主表列 `auth_trace.user_uuid`、`login_state.ud_account_uuid`、`login_session.ud_account_uuid` 改为 `user_id`，同步模型、仓储、SQL 和测试；验证 `mvn -pl sso-server test`。
- [x] 3.2 更新 `LoginState`、`LoginSession`、`AuthTrace`、`ApplicationSessionView` 等模型，把 UUID 字段改为数字 `userId`，并保留工号用于显示/声明；验证登录状态机测试。
- [x] 3.3 更新 `AuthResult`，用 `userId` + `employeeNo` 替换 `uuid`；同步密码、邮箱、短信、OIDC、SAML 认证插件和测试；验证各插件单元测试。
- [x] 3.4 更新 `PasswordCredentialStore` 按数字 `userId` 查询，密码插件检查 `credential.enabled` 并按需新增 `USER_CREDENTIAL_DISABLED` 错误码；验证密码插件测试。
- [x] 3.5 更新 `LocalUserResolver` 和认证源映射白名单为 `employeeNo`、`username`、`email`、`phone`，移除 `uuid`/`id`；同步管理端表单选项和测试。
- [x] 3.6 更新 OAuth2 插件授权码/令牌表和模型，将用户引用改为 `userId`；验证授权码、令牌、userinfo 测试。
- [x] 3.7 更新 OIDC `id_token` 与 userinfo：`sub` 使用 `employee_no`，增加 `employee_no`、`dept_code`、`dept_codes`，禁止数字 ID；验证 token、userinfo 和 discovery 测试。
- [x] 3.8 更新 SAML NameID 和属性：`persistent` 使用 `employee_no`，属性来源移除 `uuid` 并新增 `employeeNo`，输出 `employeeNo`、`deptCode`、`deptCodes`；验证 SAML 断言和配置解析测试。
- [x] 3.9 更新 `ApplicationUserDirectory` 和 `DefaultApplicationUserDirectory`，组合用户与部门数据生成 `ApplicationUserView`；验证应用用户视图和 OIDC/SAML 联调测试。
- [x] 3.10 更新 `LoginSessionRepository`，增加按 `userId` 删除会话；用集成测试验证删除数量和多会话场景。
- [x] 3.11 更新 `README.md`、`docs/登录流程*.md` 中的 `ud_account`、`uuid`、OIDC sub、SAML NameID 和插件依赖描述；验证文档中的命令和字段与实际实现一致。

## 4. 管理端 REST API

- [x] 4.1 新增 `/api/admin/v1/users` Controller、Service 和 DTO：列表、详情、创建、修改、启用/禁用、锁定/解锁、归档/恢复；验证 Controller 测试覆盖成功和字段错误。
- [x] 4.2 新增用户密码重置端点，接收新密码并只返回状态；验证响应和日志不含密码材料。
- [x] 4.3 新增 `/api/admin/v1/departments` Controller、Service 和 DTO：树、扁平列表、创建、修改、移动、归档；验证 Controller 测试。
- [x] 4.4 在用户状态变更事务中调用 `LoginSessionRepository.deleteByUserId`；验证禁用/锁定/归档会删除会话，失败时整体回滚。
- [x] 4.5 实现用户列表的 `keyword`、`deptId`、`includeDescendants`、`enabled`、`locked`、`archived`、`page`、`size` 参数；验证分页和过滤测试。
- [x] 4.6 增加用户/组织错误码和字段级错误映射，确保不回显密码、哈希或敏感配置；验证统一异常响应测试。
- [x] 4.7 更新 README 的管理 API 列表和示例，验证文档中的 curl/HTTP 示例与实现一致。

## 5. 管理端前端

- [x] 5.1 在 `frontend/admin/src/api.js` 增加用户和组织 API 客户端；验证 `npm run build`。
- [x] 5.2 新增用户管理视图、用户表单和密码重置弹窗，覆盖主部门/兼职部门选择；验证构建和手工创建/修改/归档流程。
- [x] 5.3 新增组织机构树视图和部门表单，覆盖创建子部门、改名、移动、排序、归档；验证构建和手工操作。
- [x] 5.4 在 `AdminApp.vue` 增加「用户管理」「组织机构」两个 Tab，并接入错误/令牌门禁处理；验证构建和页面切换。
- [x] 5.5 复用并补充 `admin.css` 的树形、分页和表单样式；验证管理页在桌面和窄屏下可用。
- [x] 5.6 重新构建前端产物到 `sso-server/src/main/resources/static/`，验证管理页由服务端正常提供。

## 6. 集成与回归

- [x] 6.1 运行 `mvn -q verify`，修复所有测试、Javadoc 和 checkstyle 问题。
- [x] 6.2 使用新种子数据验证密码、邮箱验证码、短信验证码、OIDC、SAML 登录；确认认证结果使用 `userId` + `employeeNo`。
- [x] 6.3 验证 OIDC `id_token`/userinfo、OAuth2 userinfo、SAML 断言的 `sub`/NameID 和部门声明，确认不包含数字 ID。
- [x] 6.4 验证用户管理：创建带主部门和兼职部门的用户、禁用后会话失效、归档后不可登录、恢复后可登录、密码重置。
- [x] 6.5 验证组织管理：创建子部门、移动、排序、同级重名拒绝、成环拒绝、有子部门/有用户时归档拒绝。
- [x] 6.6 验证旧库启动失败提示、全新库初始化、根部门唯一和种子幂等。
- [x] 6.7 运行 `openspec validate "add-user-organization-management" --strict`，确认规格和场景通过校验。

## 7. 文档与规格一致性

- [x] 7.1 搜索 `ud_account`、`ud_account_uuid`、`user_uuid`、`user_field_mapping=uuid` 和 SAML `uuid` 属性，清理用户身份相关的过期引用；保留认证源/应用实例的 UUID 列和历史归档内容。
- [x] 7.2 核对 `openspec/specs/oidc-application-plugin/spec.md` 和 `oauth2-application-plugin/spec.md` 的 UTF-8 编码已恢复，`openspec show` 可读且与本次 delta 基线一致。
- [x] 7.3 更新 `AGENTS.md` 或 README 中的表命名、依赖归属和认证声明说明，验证新成员可按文档启动和联调。

## Workflow follow-up

- 在项目评审通过后归档该变更，并确认主规格已应用所有 delta。
- 归档后再次运行 `openspec validate --strict` 和 `mvn -q verify`。
