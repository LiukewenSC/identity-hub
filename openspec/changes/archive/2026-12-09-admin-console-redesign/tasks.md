# Tasks

## 1. 后端统计与过滤

- [x] 1.1 为 `DepartmentNode`、`DepartmentSummary`、`DepartmentDetail` 增加 `primaryUserCount` 和 `subtreePrimaryUserCount`，同步所有构造调用与测试；验证 `mvn -pl user-directory test` 编译与现有测试通过。
- [x] 1.2 扩展 `DeptRow` 与 `UdDeptMapper` 查询直接主部门人数；验证新增 SQL 测试覆盖主部门、兼职和归档用户。
- [x] 1.3 在 `MybatisOrganizationRepository` 组装树时自底向上计算 `subtreePrimaryUserCount`，并让扁平列表复用同一结果；验证含下级人数对同一用户只计一次。
- [x] 1.4 为 `UserQuery`、`UserListCriteria`、`UdUserMapper`、`DefaultUserManagement` 和 `UserAdminController` 增加 `primaryOnly`；验证 `GET /api/admin/v1/users?deptId=...&primaryOnly=true` 只返回主部门用户。
- [x] 1.5 补充 `sso-server` 控制器与集成测试，覆盖新增字段和 `primaryOnly` 参数；验证 `mvn -q verify` 通过。
- [x] 1.6 更新 `README.md` 的管理端 API 说明，记录新增字段与参数；验证文档中的接口与实际 Controller 一致。

## 2. 管理端壳层与路由

- [x] 2.1 在 `frontend/package.json` 增加 `element-plus`、`@element-plus/icons-vue`、`vue-router`，并更新锁文件；验证 `npm install` 与 `npm run build:admin` 成功。
- [x] 2.2 建立 `frontend/admin/src/styles/` 的 token、shell、components 和 Element Plus 覆盖样式，移除 `admin.css` 对登录页 `main.css` 的 import；验证管理端构建通过且登录页样式不变。
- [x] 2.3 创建 5A 菜单配置 `menu.js` 和路由表，覆盖 ready/planned 页面；验证每个菜单项都能导航到对应路由，未知路由回退到组织与人员。
- [x] 2.4 实现 `AdminShell`、`AdminSidebar`、`AdminTopbar`、`AdminPageHeader`，支持侧栏折叠、分组展开、面包屑和当前菜单高亮；验证刷新后折叠状态保留，窄屏侧栏可打开。
- [x] 2.5 实现 `AdminAuthGate`，并在 `api.js` 响应拦截器中集中处理 401/503；验证无令牌、错误令牌、503 三种状态。
- [x] 2.6 实现 `AdminPlaceholder` 和 planned 路由；验证每个占位页显示“规划中”且没有伪造数据或可执行按钮。
- [x] 2.7 将现有认证源、应用实例、通知源视图挂入新壳层，保持现有 API 调用；验证三个页面在壳层内仍能完成基本查询与打开表单。

## 3. 组织与人员工作台

- [x] 3.1 实现 `OrgTreePanel` / `OrgTreeNode` 的树渲染、选中与展开分离、包含归档开关；验证点击部门筛选人员、点击箭头不改变选中、归档部门只读。
- [x] 3.2 实现组织树搜索、命中祖先展开、匹配高亮和 hover 操作菜单；验证按名称/编码搜索、根部门限制和操作菜单项。
- [x] 3.3 实现 `OrgUserWorkspace` 的布局与 URL 状态同步（部门、含下级、关键字、状态、分页、仅主部门）；验证刷新/分享还原状态，无效部门回退到全部人员。
- [x] 3.4 实现 `UserTable` 与 `UserFilters`，包含状态筛选、兼职标识、分页页码和每页条数；验证按部门、关键字和状态过滤结果正确。
- [x] 3.5 实现 `DepartmentDrawer` 与 `MoveDepartmentDialog`，父部门使用树选择器并排除自身、后代和归档节点；验证创建、编辑、移动、根部门限制和归档冲突提示。
- [x] 3.6 实现 `UserDrawer` 与 `ResetPasswordDialog`，新建用户预选当前部门，主部门与兼职部门使用树选择器；验证表单校验、字段错误和密码不回显。
- [x] 3.7 为归档、禁用、锁定等破坏性操作接入统一确认弹窗；验证取消不发起请求，业务冲突信息直接展示。
- [x] 3.8 补齐树和用户列表的加载、空状态、请求取消；验证快速切换部门时旧响应不会覆盖新结果，三种空状态 CTA 正确。
- [x] 3.9 更新 `README.md` 的管理端使用说明，记录组织/人员工作台、URL 参数和人数口径；验证文档描述与实际页面一致。

## 4. 现有页面迁移与视觉统一

- [x] 4.1 将认证源列表和表单迁移到 `el-table` / `el-drawer` / `el-form`，保留密钥只写不回显逻辑；验证查询、创建、修改、启停、删除和字段错误。
- [x] 4.2 将应用实例列表和表单迁移到统一组件，保留默认应用、启停和删除行为；验证 OAuth2/OIDC/SAML 实例的现有操作。
- [x] 4.3 将通知源的分组列表和配置表单迁移到统一卡片、表格和抽屉；验证邮件与短信配置的创建、编辑、启停。
- [x] 4.4 将默认通知设置与测试发送迁移到统一弹窗和表单；验证用户默认、系统默认和测试发送行为。
- [x] 4.5 删除旧 `admin.css` 中不再使用的类和旧视图组件，确认没有残留引用；验证 `npm run build:admin` 通过。
- [x] 4.6 更新 `README.md` 的管理端导航与页面入口说明；验证文档中的路径与路由表一致。

## 5. 集成验证与打磨

- [x] 5.1 响应式检查：在 1440、1024、768 宽度下验证侧栏、组织面板、表格和抽屉可用；修复溢出和遮挡。
- [x] 5.2 键盘与无障碍检查：验证菜单、组织树、抽屉和确认弹窗的焦点顺序、可见焦点和 Esc 关闭行为。
- [x] 5.3 性能检查：用种子数据加载组织树和用户列表，验证切换部门、搜索和分页无明显卡顿；记录部门规模假设。
- [x] 5.4 全量构建与测试：运行 `mvn -q verify`、`npm run build`、`npm run build:admin`，确认全部通过。
- [x] 5.5 手工端到端检查：令牌门禁、5A 导航、组织/人员工作台、认证源、应用实例、通知源和占位页；记录检查结果。

## Workflow follow-up

- 按项目评审要求完成评审后归档变更。
- 归档后验证主 specs 已包含新增的 `admin-console` 能力和两个增量变更。
