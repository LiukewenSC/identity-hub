# 权限系统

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

当前页面只做权限配置，管理端登录门禁为 OIDC 登录会话，也不根据 `authz_menu` 动态渲染侧栏。

## 应用实例绑定

`application_plugin_instance.system_id` 表示应用实例绑定的权限系统。创建应用实例时可以携带 `systemId`；也可以通过：

```text
PATCH /api/admin/v1/application-plugin-instances/{instanceId}/system
{ "systemId": "1" }
```

设置或清除绑定。绑定必须指向存在且启用的非内置权限系统；未绑定的应用没有业务权限，但公开授权与登录保持可用。identity-hub 自己不在应用实例表建行，宿主固定使用 `builtin=1` 的内置系统。

## 本次不包含

- 数据权限（按业务数据 ID/行级范围授权）。
- 字段/列级权限。
- 对外权限校验 API。
- 管理端用户级权限拦截，以及从静态菜单切换到 `authz_menu` 的动态侧栏接管。
- 内置权限系统的功能、操作和菜单种子数据。
- 多租户。
