# 权限系统

面向配置者的操作手册见 [权限配置指南](权限配置指南.md)；本文是模型与接口的权威说明。

identity-hub 在单租户下支持多个权限系统。权限系统是顶层授权域，角色、功能资源、功能授权和菜单都按权限系统隔离；用户和部门继续复用 `identity-hub-user-directory-api` 的全局身份。identity-hub 管理端自身使用内置权限系统 `identity-hub`，外部应用通过 `application_plugin_instance.system_id` 绑定到自建权限系统。

## 数据模型

| 表 | 作用 | 关键约束 |
| --- | --- | --- |
| `authz_permission_system` | 权限系统 | `code` 全局唯一；`builtin=1` 至多一个 |
| `authz_role` | 角色 | `(system_id, code)` 唯一 |
| `authz_user_role` | 用户-角色 | `(system_id, user_id, role_id)` 唯一 |
| `authz_function` | 扁平功能资源 | `(system_id, code)` 唯一；`operations` 为操作目录 JSON |
| `authz_function_grant` | 功能授权 | `(system_id, function_id, operation_code, subject)` 唯一 |
| `authz_menu` | 层级菜单 | `(system_id, code)` 唯一；通过 `function_id + operation_code` 推导可见性 |

`authz_user_role` 和 `authz_function_grant` 的 `system_id` 是查询冗余列，写入时必须与角色/功能所在系统一致。所有引用都不使用数据库外键，由服务层校验。

## Code 规则

所有授权 code 使用同一规则：

```text
^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,62}[A-Za-z0-9])?$
```

- 1-64 字符，首尾必须是字母或数字。
- 中间允许 `.`、`_`、`-`，不允许 `:`。
- 大小写敏感，按 `utf8mb4_bin` 精确匹配。
- 权限系统 code 全局唯一；角色、功能、菜单 code 在权限系统内唯一。
- code 创建后不可修改、不可复用；角色、功能、菜单用禁用/软删保留唯一键。
- `employee_no`、`dept_code` 作为主体 code 使用时也必须满足该字符规则。

## 主体表达式

```text
<TYPE>:<code>[:<code>]                (USER / DEPT / RELATIONDEPT 不带系统段)
<TYPE>:<systemCode>:<roleCode>        (ROLE)
<TYPE>:<deptCode>:<systemCode>:<roleCode>  (DEPT_ROLE)
```

第一段恒为类型，解析按标识分派。用户与部门只带自身 code；系统 code 只出现在角色型表达式中并紧邻角色 code 前。

| 类型 | 示例 | 说明 |
| --- | --- | --- |
| `USER` | `USER:E0001` | 用户工号 |
| `ROLE` | `ROLE:hr:admin` | 角色 code（隶属 hr 系统） |
| `DEPT` | `DEPT:D001` | 直接部门成员 |
| `RELATIONDEPT` | `RELATIONDEPT:D001` | 部门严格子孙成员，不含本部门 |
| `DEPT_ROLE` | `DEPT_ROLE:D001:hr:admin` | 直接部门 + 角色组合 |

`USER` 使用 `employee_no`，`DEPT`/`RELATIONDEPT` 使用 `dept_code`，角色 code 必须属于同一权限系统。根部门 `id=0` 会被祖先链跳过，因此 `RELATIONDEPT:ROOT` 不会匹配任何人。

## 功能与授权

功能资源是扁平的，操作目录存放在 `authz_function.operations`：

```json
[
  {"code": "read", "name": "查看", "endpoint": "GET /api/admin/v1/users"},
  {"code": "create", "name": "新建"}
]
```

授权行以 `function_id + operation_code + subject` 为单位：

```text
user + read  + ROLE:hr:admin
user + *     + ROLE:hr:super-admin
user + update + DEPT_ROLE:D001:hr:user-admin
```

- `operation_code='*'` 表示该功能下所有操作。
- 具体操作必须出现在功能的 operations 目录中。
- 禁用功能不接受新增授权；已有授权保留但不生效。
- `endpoint` 只是可选的宿主匹配信息；权限身份是 `function_id + operation_code`，不是 URL。

## 菜单

`authz_menu` 使用 `parent_id` 形成单棵菜单树，`type` 为 `DIRECTORY` / `MENU` / `BUTTON` / `EXTERNAL`。菜单不单独维护权限值：

- 目录：`function_id` 为空，子节点可见时目录可见。
- 菜单：通常关联 `read`，也允许空或 `*`。
- 按钮：关联具体操作。
- `operation_code='*'` 或空：该功能下任意授权即可见。
- `hidden=1` 只影响侧栏展示，不影响路由和 API 授权。

授权界面可以把菜单树作为勾选视图，但落库仍然是 function + operation 授权；菜单 code 不参与授权。

## 管理接口

所有接口位于 `/api/admin/v1/permission-systems/**`，由管理登录会话保护。

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/permission-systems` | 权限系统列表 |
| POST | `/permission-systems` | 创建权限系统 |
| GET | `/permission-systems/{systemId}` | 权限系统详情 |
| PUT | `/permission-systems/{systemId}` | 修改名称/描述 |
| PATCH | `/permission-systems/{systemId}/enabled` | 启用/禁用 |
| DELETE | `/permission-systems/{systemId}` | 删除（有引用时拒绝） |
| GET/POST | `/permission-systems/{systemId}/roles` | 角色列表/创建 |
| PUT/DELETE | `/permission-systems/{systemId}/roles/{roleId}` | 修改/删除角色 |
| PATCH | `/permission-systems/{systemId}/roles/{roleId}/enabled` | 启用/禁用角色 |
| GET/PUT | `/permission-systems/{systemId}/users/{userId}/roles` | 查询/批量替换用户角色 |
| GET/POST | `/permission-systems/{systemId}/functions` | 功能列表/创建 |
| PUT/DELETE | `/permission-systems/{systemId}/functions/{functionId}` | 修改/软删功能 |
| PATCH | `/permission-systems/{systemId}/functions/{functionId}/enabled` | 启用/禁用功能 |
| GET/POST | `/permission-systems/{systemId}/grants` | 授权查询/新增 |
| DELETE | `/permission-systems/{systemId}/grants/{grantId}` | 删除授权 |
| PUT | `/permission-systems/{systemId}/roles/{roleId}/grants` | 批量替换角色授权 |
| GET/POST | `/permission-systems/{systemId}/menus` | 菜单列表/创建 |
| GET | `/permission-systems/{systemId}/menus/tree` | 菜单树 |
| GET/PUT/DELETE | `/permission-systems/{systemId}/menus/{menuId}` | 菜单详情/修改/软删 |
| GET | `/permission-systems/{systemId}/preview?employeeNo=...` | 按工号预览授权 |
| GET | `/permission-systems/{systemId}/preview/users/{userId}` | 按用户主键预览授权 |

创建功能示例：

```json
POST /api/admin/v1/permission-systems/1/functions
{
  "code": "user",
  "name": "用户管理",
  "operations": [
    {"code": "read", "name": "查看"},
    {"code": "create", "name": "新建"}
  ]
}
```

新增授权示例：

```json
POST /api/admin/v1/permission-systems/1/grants
{
  "functionId": "30",
  "operationCode": "read",
  "subject": "ROLE:hr:admin"
}
```

预览返回用户主体、允许的操作集合和过滤后的菜单树：

```json
GET /api/admin/v1/permission-systems/1/preview?employeeNo=E0001
```

## 管理端页面

授权管理下提供“权限系统”入口：

- 列表页：`http://localhost:9001/frontend/admin/#/authorization/permission-systems`，展示全部权限系统，支持创建、编辑、启停、删除和“进入管理”。
- 单系统管理页：`http://localhost:9001/frontend/admin/#/authorization/permission-systems/{systemId}`，包含角色、功能资源、菜单、授权和预览标签页。

管理页使用的主键约定：

- `systemId` 放在路径中；标签页和预览用户写入 `tab`、`userId` 查询参数，刷新后还原选择。
- 角色、功能资源、菜单和授权操作都通过主键路径调用接口；`code` 只用于展示和创建/编辑输入。
- 授权标签页展示当前权限系统的全部授权，支持按主体类型筛选和关键字搜索，不再强制先选角色。
- 授权主体通过角色、用户、机构、上级机构、机构 + 角色选择器构建，不要求管理员手工输入 code。
- 预览调用 `GET /permission-systems/{systemId}/preview/users/{userId}`。

管理端登录门禁为 OIDC 登录会话；登录后侧栏按当前用户在内置系统下的可见菜单树渲染，接口按功能操作判定（见下文"内置管理端权限：种子、守卫与运维"）。

## 应用实例绑定

`application_plugin_instance.system_id` 表示应用实例绑定的权限系统。创建应用实例时可以携带 `systemId`；也可以通过：

```text
PATCH /api/admin/v1/application-plugin-instances/{instanceId}/system
{ "systemId": "1" }
```

设置或清除绑定。绑定必须指向存在且启用的非内置权限系统；未绑定的应用没有业务权限，但公开授权与登录保持可用。identity-hub 自己不在应用实例表建行，宿主固定使用 `builtin=1` 的内置系统。

## 内置管理端权限：种子、守卫与运维

> 菜单、功能资源与角色的完整关联总表（可维护版）见 [内置权限关联总表](内置权限关联总表.md)，新增内置功能/菜单时两处同步更新。

内置权限系统（`code=identity-hub`）承载 identity-hub 自身管理端的授权。管理端登录只决定"能否进入"，能否调用某个接口、看到哪个菜单与按钮，由本节描述的种子授权决定。

### 三层模型

```
导航层 authz_menu：DIRECTORY 分组 → MENU 页面入口 → BUTTON 页内动作
判定层 authz_function + operation：read=能进页面查数据，create/update/...=能执行动作
执行层 接口标注：@AdminFunction(function, operation) 贴在控制器方法上
```

- 菜单的 `path` 是前端路由（如 `#/accounts/org-users`），只决定跳到哪个页面；接口 URL（如 `/api/admin/v1/users`）只决定数据请求归属哪个操作，两者不要混用。
- DIRECTORY 不绑定功能，子节点可见时才出现；MENU 绑页面主功能的 `read`；BUTTON 绑具体动作操作。
- 按钮显隐只是体验层：无操作时按钮不呈现，但直接调接口仍会被后端以 403 `ADMIN_FUNCTION_FORBIDDEN` 拒绝。

### 内置种子清单

初始化脚本 `relation/sql/data.sql` 以守卫键 `builtin-admin-rbac-v1` 种入基础内置清单，并以追加块守卫键 `builtin-data-dictionary-v1` 种入数据字典功能及授权（各表主键从 10001 段续号）：

| 角色 | 职责 | 种子授权 |
| --- | --- | --- |
| `platform-admin` 系统管理员 | 全部管理功能（唯一可改内置系统） | 每个内置功能一条 `*` 授权 |
| `hr-admin` 人力资源管理员 | 账号、组织、账号策略、数据字典 | `user`/`department`/`user-policy`/`data-dictionary` 全部操作 |
| `audit-admin` 审计管理员 | 审计只读 | `audit.read` |
| `plugin-admin` 插件管理员 | 认证源、应用实例、通知源 | 三个功能全部操作 |
| `permission-admin` 权限系统管理员 | 非内置权限系统及其角色/功能/授权/菜单、应用准入 | `authz-*` 五功能与 `application-access` 全部操作；`data-dictionary.read` 只读 |

要点：

- `platform-admin` 没有任何代码特判，它能通吃是因为种子给它写了每功能一行的 `*` 授权；预览页看到的全部操作就是真实来源。这些 `*` 行在接口上不可删除、不可经批量替换清空。
- 数据字典定义管理按 `data-dictionary` 的 `read/create/update/delete` 判定；`platform-admin` 与 `hr-admin` 持有 `*`，`permission-admin` 仅持有 `read`（可只读查看数据字典页并在权限系统角色弹窗中加载 ROLE 定义）。自定义角色若未授予 `data-dictionary.read`，对象表单扩展字段会加载失败并省略 `dicts`，基础资料仍可保存且已有字典值保留；按需在权限系统中为角色授予该操作。
- 签名密钥（`signing-key`）与系统应用准入（`system-application-access`）只有 `platform-admin` 能执行，分工角色种子均无这两类授权。
- 种子只有管理员能分配分工角色：新角色初始化时无人持有，先由系统管理员在"权限系统 → 内置系统 → 分配用户角色"中授予用户；准入行（谁能登录管理端）已为五个角色各种一条。
- `permission-admin` 在内置系统上只能看不能改：以内置系统为目标的写操作（角色、用户角色、功能、菜单、授权）会被拒绝；管理非内置权限系统不受此限。

### 日常操作：给用户分配分工角色

1. 在"账号管理 → 组织与人员"建好用户（无密码凭据也可，经其它认证源登录后自设密码）。
2. 在"授权管理 → 权限系统 → 内置权限系统（identity-hub）→ 角色"页签点"分配用户角色"，选该用户并勾选如 `hr-admin`，保存。
3. 用该用户登录管理端：能进入且只看到对应分组；到"权限系统 → 内置系统 → 预览"选该用户，可核对允许操作与可见菜单。

### 开发者流程：新增一个管理接口

1. 给控制器方法加 `@AdminFunction(function = "...", operation = "...")`（一个方法恰好一个；会话与当前用户自身端点豁免）。
2. 在 `data.sql` 的内置种子块补齐该操作：功能的操作目录（带 endpoint 提示）、平台管理员的 `*`（新功能时）、对应分工角色的授权、MENU/BUTTON 菜单节点。**只能选新守卫键追加新种子块，不要改已发布守卫块**——守卫键已存在时整块跳过。
3. 跑 `mvn -pl :identity-hub-admin-web -am test "-Dtest=AdminFunctionAnnotationGuardTest,BuiltinSeedGuardTest"`，按失败信息逐项补齐（守卫会列出缺失的接口与操作）。
4. 前端页面按钮按 `hasOperation(function, operation)` 加 `v-if` 显隐；跨页面选择器走已有的 options 接口或按消费页面新增，不要复用整表列表接口。

守卫分两层：无 DB 层断言每个接口标注恰好一次；DB 层断言全部标注操作存在于种子目录、种子管理员判定为真、菜单绑定不悬空。漏标注、漏种子、漏授权都会在构建期失败，不再依赖人工记忆。

### 生产部署：执行种子 SQL 的程序

应用启动不执行任何 SQL。每次发布若本次变更包含种子或表结构变化，部署顺序固定为：

1. 备份目标数据库。
2. 在部署机执行初始化脚本（不要加 `--reset`，不要加 `--include-sample`；连接参数按环境传）：

   ```bash
   ./scripts/db-init.sh --mysql-exe <mysql客户端> --db-host <host> --db-port <port> --db-user <user> --db-password <password> --db-name <name>
   ```

   脚本顺序执行 `schema.sql` 后 `data.sql`；对已有库可重复执行：表用 `IF NOT EXISTS`、种子用守卫键，重复执行只补新键的种子。内部系统应用（管理端/用户端）的种子 `redirectUris` 只登记同源相对路径（`/frontend/admin/#/oidc/callback`、`/frontend/portal/#/oidc/callback`），正式部署更换域名或端口无需改种子；历史库中若残留 localhost 绝对条目可经应用实例编辑删除。种子 `clientSecret` 为开发期已知值，正式部署前必须轮换。注意 `schema.sql` 不会给已有表加列——将来改表结构需按发布说明手工执行 ALTER 或另行引入迁移机制（当前基线为无自动迁移，改表直接重建仅限开发环境）。
3. 验证种子落地（计数应与发布说明一致），例如：

   ```sql
   SELECT seed_key FROM seed_state WHERE seed_key = 'builtin-admin-rbac-v1';
   SELECT code FROM authz_role WHERE system_id = 10001 ORDER BY id;
   SELECT COUNT(*) FROM authz_function_grant
     WHERE subject = 'ROLE:identity-hub:platform-admin' AND operation_code = '*';
   ```

4. 部署新 jar，启动后以种子管理员登录冒烟：侧栏应与升级前一致（分组与页面齐全），随机打开一页确认数据可加载。
5. 如需在全新库上完整验收五角色权限面，按 `relation/script/README.md` 的步骤跑 `python relation/script/verify_roles.py`（含测试用户种子与启动命令）。

### 故障排查

| 现象 | 常见成因 | 处理 |
| --- | --- | --- |
| 接口返回 403 `ADMIN_FUNCTION_FORBIDDEN` | 当前用户无该操作授权；或接口未登记标注（默认拒绝） | 用预览确认该用户操作集；开发者按守卫失败信息补标注与种子 |
| 登录后侧栏为空 | 用户已准入但无任何角色授权 | 分配分工角色（见日常操作）；顶栏退出后重新登录 |
| 权限系统管理员改内置系统被拒 | 内置目标写保护（设计内行为） | 该类修改只能由系统管理员执行 |
| 种子未生效（计数为 0） | 目标库先于本次发布被初始化且守卫块的 `WHERE` 依赖内置系统行（`id=10001, builtin=1`）未满足，或脚本未对该库执行 | 对该库重跑初始化脚本并核对验证 SQL；已写入守卫键但无种子行的库需按发布说明处理（删除该守卫键行后重跑，或直接补种） |

破窗恢复（系统管理员全部失效时）：优先确认种子管理员账号状态（未归档/未锁定/已启用）与持有关系；确需直改数据时，先备份，再以受控 SQL 恢复 `authz_user_role` 持有关系或 `authz_function_grant` 的 `*` 行，完成后用预览核对并留痕。程序不会自动修复被直改坏的数据。

## 本次不包含

- 数据权限（按业务数据 ID/行级范围授权）。
- 字段/列级权限。
- 对外权限校验 API。
- 审计读的 IP/UA 掩码（审计管理员本期返回原文）。
- 多租户。
