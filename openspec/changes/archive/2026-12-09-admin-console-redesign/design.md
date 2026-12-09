# Design

## Context

当前管理端是 `frontend/admin` 下的单页 Vue 3 应用：`AdminApp.vue` 用 5 个横向 Tab 切换认证源、应用、通知源、用户和组织机构，没有路由；`OrganizationView` 渲染全宽树，每行三个按钮；`UserManagementView` 是独立 Tab，部门筛选使用扁平下拉；`admin.css` 直接 import 登录页的 `main.css`。后端已有部门树、部门 CRUD、用户分页与部门过滤接口，见 `proposal.md`。

约束：

- 前端保持 Vue 3 + Vite + JavaScript，不引入 TypeScript。
- 管理端继续使用 `X-Admin-Token`，本期不建设管理员账号与角色权限。
- 数据库不新增表、不加外键；部门与用户关系继续由 `user-directory` 维护。
- 现有认证源、应用实例、通知源的业务行为不变，只迁移展示与交互。

## Goals / Non-Goals

**Goals:**

- 用 5A 侧栏替换横向 Tab，形成可扩展的管理端壳层。
- 把组织树与人员列表合并成一个以部门为上下文的工作台。
- 用现代极简视觉和统一组件规范替换现有的文档式页面。
- 明确组织树人数口径，避免兼职关系造成数字歧义。

**Non-Goals:**

- 不实现授权、审计、账号策略、登录策略的真实能力。
- 不引入管理员登录、角色、菜单权限。
- 不做暗色模式、国际化、完整移动端适配。
- 不重构认证源、应用实例、通知源的协议实现。

## Decisions

### 1. 前端栈：Vue 3 + Element Plus + vue-router

管理端使用 Element Plus 提供表格、抽屉、表单、下拉、分页、弹窗等复杂控件；壳层、侧栏、组织树和页面布局使用自定义组件与 CSS token。路由使用 `vue-router` 的 hash 模式，避免静态部署时为 SPA fallback 改 Spring 映射。

选择 Element Plus 的原因：

- Vue 3 生态成熟，表格、表单、抽屉、树选择器等管理端控件齐全。
- 中文文档和团队认知成本低，适合当前 Java/Spring 团队。
- 可通过 CSS 变量覆盖主题，不必接受默认的“Ant 脸”。

备选：

- **Naive UI**：默认视觉更轻、虚拟滚动更好，但组件 API 与团队现有经验差异更大；作为后续可替换项。
- **Ant Design Vue**：与 Element Plus 类似，但依赖更重，当前没有明显收益。
- **纯自研**：树、表格、抽屉、表单全部自建，工作量和可访问性风险都偏高，不采用。

Element Plus 只影响管理端入口，登录页保持现状；管理端不再 import 登录页的 `main.css`。

### 2. 壳层与路由

壳层结构：

```text
+----------------------+--------------------------------------------------+
| 侧栏 240 / 64         | 顶栏 56: 面包屑                 令牌状态 [退出]  |
|                      +--------------------------------------------------+
| 账号管理              | 页面头: 标题 + 说明                 [主操作]      |
|   组织与人员          |--------------------------------------------------|
|   账号策略 规划中      | 页面内容                                           |
| 认证管理              |                                                  |
|   认证源              |                                                  |
|   登录策略 规划中      |                                                  |
| 授权管理              |                                                  |
| 应用管理              |                                                  |
| 审计管理              |                                                  |
| 设置                  |                                                  |
+----------------------+--------------------------------------------------+
```

路由表：

| 路由 | 页面 | 状态 |
|---|---|---|
| `/` | 重定向到 `/accounts/org-users` | ready |
| `/accounts/org-users` | 组织与人员工作台 | ready |
| `/accounts/policy` | 占位页 | planned |
| `/authentication/sources` | 认证源 | ready |
| `/authentication/policy` | 占位页 | planned |
| `/authorization/roles` | 占位页 | planned |
| `/authorization/apps` | 占位页 | planned |
| `/applications/instances` | 应用实例 | ready |
| `/audit/logins` | 占位页 | planned |
| `/audit/operations` | 占位页 | planned |
| `/settings/notifications` | 通知源 | ready |
| `/settings/system` | 占位页 | planned |

- 菜单配置集中在 `menu.js`，包含分组、标题、图标、路由、`ready|planned` 状态；侧栏根据当前路由计算高亮和展开分组。
- 占位页由同一个 `AdminPlaceholder` 组件渲染，读取路由 meta 的标题和说明，并显示“规划中”；不展示伪造数据。
- 侧栏折叠状态写 `localStorage`；当前分组默认展开，其他分组可折叠。
- 面包屑由路由 meta 和当前部门动态生成，例如“账号管理 / 组织与人员 / 研发中心 / 前端组”。
- 令牌门禁独立成屏：无令牌时只渲染 `AdminAuthGate`，有令牌后才挂载壳层。`api.js` 的响应拦截器在 401/503 时调用壳层注册的处理器，视图不再各自 emit `auth-error`。

### 3. 组织与人员工作台

页面布局为 `320px` 组织面板 + 自适应内容区，两端都是白色卡片，页面背景为中性灰。

```text
+----------------------+--------------------------------------------+
| 组织机构             | 研发中心 / 前端组         [编辑] [移动]     |
| [搜索部门...]  [+][-]| D0011 | 前端组 | 直属 8 | 含下级 8          |
|----------------------|--------------------------------------------|
| 全部人员        128  | [搜索姓名/工号...] [含下级] [仅主部门]      |
| v 总部 ROOT     128  | [状态] [新建用户]                           |
|   v 研发中心     42  |--------------------------------------------|
|     * 前端组      8  | 工号   姓名    状态    操作                 |
|     * 后端组     12  | E0001  张三    启用    [编辑] [...]         |
|   > 市场部       18  | E0002  李四    锁定    [编辑] [...]         |
|   > 财务部        6  | ...                                        |
|----------------------| 第 1 / 3 页                  20 条/页      |
| [ ] 包含归档部门     |                                            |
+----------------------+--------------------------------------------+
```

状态模型：

| 状态 | 来源 | 默认 | 说明 |
|---|---|---|---|
| `deptId` | route query | 无 | 无值表示“全部人员” |
| `includeDescendants` | route query | `true` | 是否包含下级部门 |
| `keyword` | route query | `''` | 用户搜索关键字 |
| `status` | route query | `all` | `all / enabled / disabled / locked / archived` |
| `page` | route query | `1` | 页码 |
| `size` | route query | `20` | 每页条数，允许 20/50/100 |
| `primaryOnly` | route query | `false` | 仅主部门；仅在选中部门时生效 |
| `includeArchived` | 组件状态 + localStorage | `false` | 组织树是否显示归档部门 |
| `expandedKeys` | 组件状态 | 根和第一层 | 组织树展开项 |

行为：

- 点击部门行选中并更新 `deptId`；点击展开图标只展开/收起，不改变选中项。
- 选中部门后，右侧标题、面包屑和部门操作更新；选择“全部人员”时隐藏部门操作。
- 新建用户默认主部门为当前选中部门；新建子部门默认父部门为当前选中部门。
- 用户列表请求带 `AbortController`，快速切换部门时取消上一个请求，避免旧响应覆盖新结果。
- 用户列表默认包含兼职关系；管理端根据 `primaryDeptId` 是否落在当前部门子树判断“兼职”标识，不新增响应字段。
- 空状态分三种：全部人员为空、该部门暂无人员、搜索无结果；后两者提供对应 CTA。

组件拆分：

- `OrgUserWorkspace.vue`：持有查询状态、加载数据和组合子组件。
- `OrgTreePanel.vue` / `OrgTreeNode.vue`：组织树、搜索、选中、hover 操作。
- `DepartmentDrawer.vue`：部门创建/编辑。
- `MoveDepartmentDialog.vue`：树选择器移动部门。
- `UserTable.vue` / `UserFilters.vue` / `UserDrawer.vue` / `ResetPasswordDialog.vue`：人员列表与表单。
- `StatusTag.vue`、`EmptyState.vue`、`PageSkeleton.vue`：共享展示组件。

旧的 `OrganizationView.vue`、`UserManagementView.vue`、`DepartmentTreeNode.vue` 由新组件替代；现有 `api.js` 保留并扩展。

### 4. 组织树交互

组织树使用自研递归组件，而不是 `el-tree`。原因是树是工作台的核心：需要精确控制选中与展开分离、hover 操作、搜索高亮、键盘导航和空状态；现有 `DepartmentTreeNode.vue` 已有递归基础。Element Plus 继续用于表格、抽屉、下拉、弹窗和表单。

- 节点内容：展开箭头、名称、主部门人数徽标、归档标签；编码在选中后的部门摘要和 tooltip 中展示，避免每行过宽。
- 搜索：按名称或编码匹配，计算命中节点及祖先集合；过滤可见节点，展开命中祖先，使用 `HighlightText` 高亮匹配文本。
- 操作：hover 或键盘聚焦时显示 `+` 和 `...`；`...` 菜单包含编辑、移动、排序、归档。根部门不显示移动/归档；归档部门只显示只读提示。
- 移动：弹窗内使用同一棵树，禁用自身、后代和归档部门；提交前展示“从 A 移动到 B”的确认。
- 排序：`...` 菜单提供上移/下移；排序值仍可在部门抽屉中精确修改。上移/下移通过两次更新实现时，需要处理部分失败；若后端增加原子排序接口，优先使用该接口。
- 归档：确认弹窗说明影响；后端返回“存在子部门/用户”时，直接把业务错误展示在弹窗内。
- 键盘与无障碍：`role="tree"` / `role="treeitem"`，支持上下移动焦点、左右展开/收起、回车选中；焦点状态可见。
- 第一版不做拖拽移动，避免误操作和跨浏览器/键盘体验问题；后续可在移动弹窗之外增加拖拽作为快捷方式。

### 5. 用户列表与表单

- 表格使用 `el-table`，列：工号、姓名/用户名、联系方式、主部门（全部人员时显示）、兼职、状态、操作。
- 行点击打开用户详情抽屉；行内保留“编辑”，其余操作进入 `...`：启用/禁用、锁定/解锁、归档/恢复、重置密码、密码凭据开关。
- 状态筛选补齐启用、禁用、锁定、归档；归档状态与“包含归档”语义保持一致。
- 分页使用 `el-pagination`，包含总数、每页条数、页码和跳页。
- 用户表单使用 `el-drawer` + `el-form`：身份信息、部门归属、初始密码三段；主部门用单选树选择器，兼职部门用多选树选择器，主部门不能重复出现在兼职中。
- 部门表单使用 `el-drawer`：编码创建后只读、名称、父部门（树选择器）、排序值；根部门不可移动。
- 破坏性操作使用统一确认弹窗；表单字段错误显示在字段旁；成功操作用轻量消息提示。

### 6. 数据口径与后端改动

保留 `userCount` 作为“全部关联数”（含兼职、含归档用户），用于归档保护；新增两个统计字段：

- `primaryUserCount`：直接归属该部门且未归档的主部门用户数。
- `subtreePrimaryUserCount`：该部门及全部未归档后代的主部门用户数，同一用户只计一次。因为每个用户只有一个主部门，按子树求和即可去重。

`DepartmentNode`、`DepartmentSummary`、`DepartmentDetail` 增加这两个字段。树查询仍返回扁平部门行，由 `MybatisOrganizationRepository` 组装树并自底向上计算 `subtreePrimaryUserCount`；扁平列表与详情复用同一口径。

用户列表增加 `primaryOnly` 查询参数：

- `primaryOnly=false`（默认）：按部门过滤时匹配主部门或兼职部门，保持现有行为。
- `primaryOnly=true`：只匹配 `ud_user_dept.is_primary = 1` 的部门关系。
- 未指定 `deptId` 时，`primaryOnly` 不生效。

接口变化：

- `GET /api/admin/v1/departments/tree`、`GET /api/admin/v1/departments`、`GET /api/admin/v1/departments/{id}` 返回新增字段。
- `GET /api/admin/v1/users` 新增可选 `primaryOnly`。
- 无数据库表结构变化。

兼职标识由前端判断：当前选中部门及其后代 ID 集合中不包含用户的 `primaryDeptId` 时，标记为“兼职”。这避免为列表响应增加新的匹配类型字段。

### 7. 视觉系统

管理端独立维护 `frontend/admin/src/styles/`：

- `tokens.css`：颜色、间距、圆角、阴影、字体、布局尺寸。
- `shell.css`：侧栏、顶栏、页面头、内容区。
- `components.css`：卡片、表格、表单、状态标签、空状态。
- `element-overrides.css`：Element Plus 主题变量。

核心 token：

| Token | 值 | 用途 |
|---|---|---|
| `--admin-primary` | `#1a6dff` | 主色、链接、选中态 |
| `--admin-primary-hover` | `#0f52cc` | 悬停 |
| `--admin-canvas` | `#f5f7fa` | 页面背景 |
| `--admin-surface` | `#ffffff` | 卡片、面板 |
| `--admin-border` | `#e5e7eb` | 边框、分割线 |
| `--admin-text` | `#1d2129` | 主文本 |
| `--admin-text-secondary` | `#6b7785` | 次要文本 |
| `--admin-success` | `#30a46c` | 成功 |
| `--admin-warning` | `#d97706` | 警告 |
| `--admin-danger` | `#e5484d` | 危险 |
| `--admin-radius-sm` | `6px` | 按钮、输入框 |
| `--admin-radius-md` | `8px` | 卡片、面板 |
| `--admin-radius-lg` | `10px` | 抽屉、弹窗 |
| `--admin-shadow` | `0 1px 2px rgba(16,24,40,.04), 0 1px 3px rgba(16,24,40,.06)` | 卡片 |
| `--admin-sidebar-width` | `240px` | 侧栏展开 |
| `--admin-sidebar-collapsed` | `64px` | 侧栏折叠 |
| `--admin-topbar-height` | `56px` | 顶栏 |
| `--admin-org-panel-width` | `320px` | 组织面板 |

排版：

- 系统字体栈：`-apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", sans-serif`。
- 代码/编码：`"SFMono-Regular", Consolas, "Liberation Mono", monospace`。
- 正文 14px，页面标题 20px，区块标题 16px，辅助文本 12px，表格 13px；表格行高 40px，输入框 32px，按钮 36px。

Element Plus 覆盖 `--el-color-primary`、`--el-border-radius-base`、`--el-font-size-base`、`--el-border-color` 等变量；壳层和页面布局不使用 `el-container` 默认样式。管理端不再加载 Google Fonts 的 DM Sans。

### 8. 错误处理与状态

- `api.js` 响应拦截器识别 401/503，调用壳层注册的 `onAuthError`；401 清除 sessionStorage 令牌并回到门禁，503 显示管理接口未启用提示。
- 业务错误继续通过 `errorMessage` 提取；字段级错误在表单内展示，不关闭抽屉、不丢失输入。
- 列表加载使用骨架屏；树加载使用轻量占位；空状态使用统一 `EmptyState`。
- 成功操作使用 `ElMessage`；破坏性操作使用 `ElMessageBox.confirm` 或统一封装的确认弹窗。
- 网络超时和未知错误显示可重试提示，不直接暴露堆栈。

### 9. 实施阶段

| 阶段 | 内容 | 交付 |
|---|---|---|
| 1 | 壳层、路由、5A 菜单、令牌门禁、占位页、设计 token | 可导航的管理端骨架，现有页面先挂入壳层 |
| 2 | 组织/人员工作台、组织树、用户表格、部门/用户抽屉、后端统计与过滤 | 核心工作台可用 |
| 3 | 认证源、应用实例、通知源迁移到统一表格/抽屉/确认弹窗 | 全管理端视觉与交互统一 |
| 4 | 响应式、键盘/无障碍、空状态/骨架屏、细节打磨 | 可交付的完整管理端 |

## Risks / Trade-offs

- **范围较大，容易一次改太多** → 按四阶段交付，前两阶段先形成可用闭环；其他页面只换壳和组件，不改业务逻辑。
- **Element Plus 默认视觉仍显通用** → 自定义壳层、token 和表格密度，限制默认组件外观；阶段 1 先做视觉走查。
- **自研组织树的键盘与无障碍成本** → 树组件保持单一职责，补 ARIA 与键盘测试；如果复杂度失控，退回 `el-tree` + 自定义节点，但保留搜索/选中行为。
- **统计字段增加查询成本** → 先按当前组织规模实现；部门/用户量大时再评估索引、缓存或递归 CTE，不在本期做过度优化。
- **兼职语义可能让管理员困惑** → 树徽标只显示主部门人数，列表明确标识兼职，并提供“仅主部门”过滤。
- **hash 路由 URL 不够美观** → 管理端优先保证静态部署可靠；需要干净 URL 时再加 Spring fallback。
- **旧页面迁移可能回归** → 保留原 API 调用与业务分支，只替换展示层；每个页面迁移后做手工回归。
- **移除登录页 CSS 可能缺少基础样式** → 管理端建立最小 reset 和 token，阶段 1 做全页面视觉检查。

## Migration Plan

1. 后端先发布新增字段和 `primaryOnly` 参数；旧管理端忽略新增字段，不受影响。
2. 前端阶段 1 上线新壳层，现有页面挂入 5A 路由；令牌门禁与 401/503 处理切换到壳层。
3. 阶段 2 上线组织/人员工作台，旧的组织机构/用户管理入口下线。
4. 阶段 3 逐页迁移认证源、应用实例、通知源；每页迁移后保留旧页面组件直到验证完成。
5. 阶段 4 完成响应式与无障碍打磨，删除旧 CSS 和无用组件。
6. 回滚：后端新增字段/参数为增量，可保留；前端回滚到上一版静态资源即可，无数据库迁移。

## Open Questions

- 当前组织规模是否稳定在千级部门以内？如果是，先不做虚拟滚动；超过时在阶段 4 增加树虚拟化和用户列表性能测试。
- 后续是否引入管理员账号与菜单权限？本期按全量菜单可见处理，授权能力上线后再加菜单级权限。
