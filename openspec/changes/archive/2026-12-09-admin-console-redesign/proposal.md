# Proposal

## Why

管理端目前是单页横向 Tab 加全宽组织树的临时布局：切换 Tab 会丢失组织上下文，组织树每行堆叠操作按钮，人员管理与组织树彼此分离，样式还直接复用登录页。随着 5A 能力（账号、认证、授权、应用、审计）继续扩展，需要一个可扩展的管理端壳层，以及以组织树为中心的人员工作台。

## What Changes

- 新增管理端 5A 侧栏壳层：账号、认证、授权、应用、审计，再加设置；未实现能力提供可点击的“规划中”占位页。
- 将“用户管理”和“组织机构”合并为“账号管理 / 组织与人员”工作台：左侧组织树，右侧当前部门人员列表；选中部门驱动人员筛选，新建用户预选当前部门。
- 重构 UD 组织树交互：搜索、选中态、hover 操作、树选择器移动、确认弹窗、归档只读；去掉每行固定三个按钮。
- 用户列表操作收敛：行内编辑加“更多”菜单；表单抽屉化；补齐状态筛选、分页页码与每页条数、兼职标签。
- 管理端独立设计系统：现代极简浅色主题、Element Plus 主题化、独立 admin CSS token、系统字体；不再 import 登录页样式。
- 引入 vue-router 管理端路由；选中部门与筛选写入 URL；管理令牌门禁独立成屏。
- 明确组织树人数口径：节点返回主部门人数（直属与含下级），用户列表支持“仅主部门”过滤；列表默认包含兼职并标识。
- **BREAKING**（内部管理端）：移除现有横向 Tab 导航和独立的“用户管理”“组织机构”入口，统一到 5A 侧栏下的“组织与人员”。

## Non-goals

- 不实现授权、审计、账号策略、登录策略的真实功能，只提供占位页。
- 不引入管理员账号体系或角色权限，继续使用 `X-Admin-Token`。
- 不修改认证源、应用实例、通知源的协议行为与数据库表结构。
- 不做暗色模式、国际化或完整的移动端适配。

## Capabilities

### New Capabilities

- `admin-console`: 管理端壳层、5A 导航、占位页、组织/人员工作台、路由与令牌门禁、统一交互规范。

### Modified Capabilities

- `organization-management`: 部门树查询增加主部门人数（直属与含下级）口径，明确管理端树交互所依赖的数据语义。
- `user-management`: 用户列表增加“仅主部门”过滤，明确默认包含兼职关系并在管理端标识。

## Impact

- 前端：`frontend/admin` 的全部页面与样式；新增 `vue-router`、Element Plus 依赖；`frontend/package.json` 与 `vite.admin.config.js` 需要同步。
- 后端：`user-directory` 的 `DepartmentNode`、`DepartmentSummary`、`DepartmentDetail` 增加 `primaryUserCount`；`UserQuery` 与 `UdUserMapper` 增加 `primaryOnly`；`sso-server` 的部门、用户 Controller 传递新参数。无数据库表结构变更。
- API：`GET /api/admin/v1/departments/tree`、`GET /api/admin/v1/departments` 返回新字段；`GET /api/admin/v1/users` 新增 `primaryOnly` 查询参数。
- 文档：README 管理端入口说明、OpenSpec 规格同步更新。
- 认证、应用、通知插件的协议与运行时行为不变。
