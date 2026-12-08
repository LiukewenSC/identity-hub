# Design

## Context

当前 `user-directory` 只有一张 `ud_account`：`uuid` 同时是数据库主键和 OIDC `sub` / SAML NameID 等对外身份，密码哈希与账号状态混在同一张表，没有组织机构、主部门/兼职关系和任何管理写接口。用户目录只提供按用户名、UUID、邮箱、手机号查询的只读视图，演示用户由种子数据写入。

`uuid` 已经贯穿 `auth_trace`、`login_state`、`login_session`、`oauth_code`、`oauth_access_token` 以及 OIDC/SAML 的对外声明。`user_field_mapping` 中的 `id` 目前是 `uuid` 的别名，不是数字 ID。这些约束决定了本次不能只加两张表，而要同时调整身份键、插件契约和协议声明。

另外，`openspec/specs/oidc-application-plugin/spec.md` 与 `oauth2-application-plugin/spec.md` 存在历史编码损坏。本次已从归档 delta 恢复为可读 UTF-8，后续增量基于恢复后的文本编写。

## Goals / Non-Goals

**Goals:**

- 用 `ud_user` + `ud_user_credential` + `ud_dept` + `ud_user_dept` 支撑账号、凭据、组织树和主部门/兼职关系。
- 内部使用数字主键，对外使用稳定工号和部门编码。
- 提供完整的用户/组织管理 REST API 和管理端页面。
- 保持 `user-directory` 作为唯一数据归属，宿主和插件不直接访问新表。
- 让现有认证流程继续工作，只改变身份字段来源和插件契约。
- 用事务和业务校验弥补新表无外键的完整性风险。

**Non-Goals:**

- 角色、权限、租户、审计和 5A 的授权/审计域。
- JIT 自动建号、外部身份绑定表、批量导入。
- 密码过期拦截、失败计数、自动锁定和强制改密流程。
- OAuth2 访问令牌主动撤销。
- 头像文件存储；本期不引入文件服务。

## Decisions

### 1. 数字主键 + 工号对外

`ud_user.id` 使用 SQLite `INTEGER PRIMARY KEY`，只用于内部关联；`employee_no` 作为对外身份键，非空、唯一、创建后不可修改、不可复用。`ud_dept` 同理：`id` 内部使用，`dept_code` 对外使用。

选择这个方案而不是保留 `uuid`，是为了和参考模型 `SysUser` 的 `id` 语义一致，同时让 OIDC/SAML 不再依赖内部主键。代价是所有 `ud_account_uuid` 引用都要改成 `user_id`，下游应用的 `sub`/NameID 也要从旧 UUID 改为工号。

被否决的方案：

- 保留 `uuid` 作为外部标识，只新增 `id`：改动最小，但和「只保留 id」的决策冲突，且会长期保留两套身份键。
- 使用 `employee_no` 作为数据库主键：工号属于业务字段，不适合做数据库主键，也不利于后续变更。

### 2. 凭据与账号状态分层

`ud_user.enabled/locked/archived` 是账号级状态，所有认证方式都检查；`ud_user_credential.enabled` 只控制密码登录。`password_expired_time` 与 `account_locked_deadline` 只保存和展示，本期不参与认证判断。

选择分层而不是把 `SysUserCredential.enabled` 当作全局状态，是因为邮箱、短信和外部认证用户可能没有密码凭据；如果把全局启用放到凭据表，这些用户会被误判为禁用。

被否决的方案：

- 全部状态放 `ud_user_credential`：贴合参考实体，但会让无凭据用户无法通过其他方式登录。
- 本期实现密码过期和自动锁定：需要失败计数、改密流程和新的登录阶段，超出账号管理范围。

### 3. 主部门用关联表 `is_primary`

`ud_user_dept` 同时保存主部门和兼职部门，`is_primary=1` 表示主部门。数据库用部分唯一索引保证一个用户最多一个主部门，服务层事务保证至少一个主部门。

选择关联表而不是 `ud_user.primary_dept_id`，是为了让主部门和兼职部门使用同一套关系模型，后续可以在关联表上扩展岗位、职务、生效时间；也和参考模型 `SysUserDept.is_primary` 保持一致。

被否决的方案：

- `ud_user.primary_dept_id` + 兼职关联表：主部门有数据库非空保证，但关系分两处，查询全部部门需要 UNION，扩展岗位信息也没有自然落点。
- 账号表同时存主部门和关联表：两份数据容易不一致。

### 4. 单根树、根部门 `id=0`、无外键

`ud_dept` 预置 `id=0`、`dept_code=ROOT`、`parent_id=0` 的根部门。所有非根部门的 `parent_id` 最终指向 `0`，因此系统只有一棵树。根部门不可移动、不可归档、编码不可修改。

新表不声明数据库外键。`user-directory` 在创建、移动、归档和分配时用业务查询校验父部门、子部门和用户引用，并在同一事务内完成多表写入。现有 `login_state_binding` 外键保持不动。

选择 `id=0` 根部门而不是 `parent_id=NULL`，是为了保留参考模型 `parentId == 0` 的遍历语义，同时避免 `0` 作为不存在的哨兵导致父子完整性无法通过业务查询判断。

无外键的代价是孤儿数据风险。缓解方式：

- 所有写操作经过 `user-directory` 管理服务，不暴露仓储给宿主或插件。
- 归档代替物理删除，用户/部门引用不会因删除而悬空。
- 归档前检查子部门和用户关联。
- 集成测试覆盖缺失父部门、缺失用户、事务回滚。

### 5. 模块边界与事务

`user-directory` 拥有四张表和所有读写实现，对外暴露：

- `UserDirectory`：认证读取（按 ID、工号、用户名、邮箱、手机号）。
- `PasswordCredentialStore`：密码凭据读取。
- `UserManagement`：用户管理读写。
- `OrganizationManagement`：组织树读写。
- `PasswordCredentialManager`：密码设置/重置。

`sso-server` 只做 Web 层：DTO、校验、错误码映射、调用 `user-directory` 管理接口，并在用户状态变更时删除 `login_session`。用户、凭据、部门关联的写入事务由 `user-directory` 管理服务负责；宿主删除会话加入同一事务，保证状态和会话一起提交或回滚。

选择把管理服务放在 `user-directory` 而不是 `sso-server`，是为了让「至少一个主部门」「部门归档保护」「工号不可复用」等不变量只有一个实现点，避免宿主或其他调用方绕过。

### 6. 密码哈希归属

`user-directory` 提供 Spring Security 的 `PasswordEncoder` Bean，使用 `PasswordEncoderFactories.createDelegatingPasswordEncoder()` 创建（默认 bcrypt，带 `{bcrypt}` 前缀）。管理端创建/重置密码时在 `user-directory` 内完成编码；密码插件注入同一个 `PasswordEncoder` 校验密码，不再自带 BCrypt 实例。

选择这个方案而不是自定义哈希接口，是因为 `PasswordEncoder` 是 Spring Security 的标准契约，委托编码器支持后续平滑切换算法；放在 `user-directory` 可以避免哈希值跨接口传递，也避免宿主和插件使用不同实现。

代价是 `spring-security-crypto` 依赖从密码插件迁移到 `user-directory`，需要同步更新依赖归属文档和插件自动装配。

### 7. 会话失效与 OAuth2 令牌

用户被禁用、锁定或归档时，宿主在同一个事务里删除该用户的 `login_session`。`login_session` 的账号列从 `ud_account_uuid` 改为 `user_id`，因此可以按数字 ID 精确删除。

OAuth2 访问令牌存放在应用插件自己的表中，宿主没有撤销接口。本期不扩展插件撤销能力，令牌按过期时间自然失效；这一限制写入文档和测试。

### 8. 管理 API 与前端

管理接口统一挂在 `/api/admin/v1`：

- `/users`：列表、详情、创建、修改、启用、锁定、归档、恢复、重置密码。
- `/departments`：树、扁平列表、创建、修改、移动、排序、归档。

用户列表支持关键字、部门、状态过滤和服务端分页；按部门过滤默认包含子部门。删除按钮调用归档接口，不提供物理删除。

前端管理端新增「用户管理」「组织机构」两个 Tab，复用现有 `admin.css` 和表格/弹窗风格。用户表单包含工号、用户名、姓名、昵称、邮箱、手机号、性别、主部门、兼职部门、启用状态和可选初始密码；组织页用树形结构展示，节点显示用户数和归档状态。

### 9. 协议声明

- OIDC `sub`、SAML NameID `persistent`、OIDC `employee_no` 均使用 `employee_no`。
- OIDC/SAML/OAuth2 同时输出 `dept_code`（主部门）和 `dept_codes`（主部门 + 兼职部门）。
- 数字 `user_id` 和 `dept_id` 不进入任何对外声明。
- `user_field_mapping` 白名单改为 `employeeNo`、`username`、`email`、`phone`；旧的 `uuid`/`id` 直接拒绝。

SAML 的 `persistent` 格式使用工号不是严格意义上的 opaque 标识，但工号在本系统中被定义为不可变、不复用的稳定身份键，因此可以接受。若未来需要更强隐私，可另加不透明 subject 字段，本次不做。

### 10. 数据初始化与旧库处理

`UserDirectorySchemaInitializer` 创建四张表、唯一索引和根部门；`UserDirectorySeeder` 写入演示用户、凭据和部门关系。初始化器检测到旧 `ud_account` 结构时启动失败，提示删除 `data/login-demo.db`。

不做自动迁移，原因是：

- 工程处于开发阶段，尚未发布，按项目约定不保留向后兼容。
- 旧 `uuid` 到新 `id` 的映射还涉及下游 OIDC/SAML 应用的用户绑定，自动迁移无法保证外部系统同步。
- 演示库可以直接重建。

## Risks / Trade-offs

- [工号或部门编码变更导致 SSO 断链] → 两者都设为不可变、不可复用；管理端拒绝修改；归档保留编码。
- [无外键导致孤儿数据] → 所有写操作经过 `user-directory` 管理服务；归档代替删除；事务和集成测试覆盖引用检查。
- [旧库启动失败] → 初始化器检测旧结构并给出明确重建提示；部署前备份并重建演示库。
- [下游 OIDC/SAML 应用仍按旧 UUID 绑定用户] → 这是破坏性变更；发布说明要求下游改用工号并重新绑定；开发期可直接重建。
- [OAuth2 令牌无法立即撤销] → 文档明确为已知限制；后续通过应用插件撤销接口补齐。
- [密码过期/锁定字段只建模] → 管理端只读展示，文档说明本期不拦截；后续改密和失败计数变更再启用。
- [归档用户保留唯一邮箱/手机号，可能阻碍联系方式复用] → 本期保留全局唯一；若后续需要复用，改为仅对未归档用户生效的部分唯一索引。
- [OIDC/OAuth2 主 spec 历史编码损坏] → 已从归档 delta 恢复；后续编辑继续使用 UTF-8 无 BOM。

## Migration Plan

1. 停止服务，备份 `data/login-demo.db`。
2. 部署新版本；`user-directory` 初始化器创建四张表、索引和根部门。若检测到旧 `ud_account`，启动失败并提示重建。
3. 删除旧演示库并重启，写入新的演示用户、凭据和部门。
4. 重建前端 `frontend` 产物到 `sso-server/src/main/resources/static/`。
5. 更新下游 OIDC/SAML 应用：`sub`/NameID 从旧 UUID 改为 `employee_no`，按需读取 `dept_code`/`dept_codes`；重新绑定本地用户。
6. 验证密码、邮箱、短信、OIDC、SAML 登录和用户/组织管理页面。

回滚策略：恢复旧数据库备份并回退到上一个 jar。由于没有原地迁移，回滚不涉及数据转换；但旧版本无法识别新表和新 `user_id` 列，必须同时回退代码和数据库。

## Open Questions

- 是否需要在后续变更中为密码重置也删除已有会话？本期只对禁用/锁定/归档做强制失效。
- 是否需要在后续变更中把邮箱/手机号唯一约束改为仅对未归档用户生效？本期保留全局唯一，避免历史身份被复用。
- 是否需要在后续变更中为部门编码增加不透明 subject 或编码版本？本期按不可变、不复用处理。
