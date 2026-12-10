# admin-console Spec Delta

## MODIFIED Requirements

### Requirement: 未实现能力提供占位页

侧栏 SHALL 展示已规划但未实现的菜单项，并标记为“规划中”。点击后 MUST 进入占位页；占位页 MUST 说明能力尚未实现，MUST NOT 展示伪造数据或可执行操作。

#### Scenario: 访问授权管理

- **WHEN** 管理员点击授权管理下的应用授权
- **THEN** 系统显示应用授权占位页
- **AND** 页面显示“规划中”标识和未实现说明
- **AND** 页面不显示业务数据或新建按钮

#### Scenario: 直接访问占位路由

- **WHEN** 管理员直接打开占位页 URL
- **THEN** 系统仍显示对应占位页
- **AND** 侧栏高亮对应菜单

## ADDED Requirements

### Requirement: 权限系统列表与管理页必须按主键组织

管理端 SHALL 在授权管理下提供“权限系统”菜单，进入 `/authorization/permission-systems` 展示权限系统列表；列表 MUST 支持创建、编辑、启停、删除和进入单个权限系统。单个权限系统管理页 MUST 位于 `/authorization/permission-systems/{systemId}`，提供角色、功能资源、菜单、授权和预览标签页，其中“功能资源”标签页 MUST 使用该名称，“菜单”标签页 MUST 紧随其后。页面查询和 URL 状态 MUST 使用 `systemId`、`userId` 等主键；MUST NOT 使用 code 作为查询或选择键。code 只用于展示和创建/编辑输入。

#### Scenario: 查看权限系统列表

- **WHEN** 管理员点击授权管理下的权限系统
- **THEN** 页面 MUST 展示全部权限系统及其描述、状态和更新时间
- **AND** 每个权限系统 MUST 提供“进入管理”入口

#### Scenario: 进入单个权限系统

- **WHEN** 管理员在列表点击某个权限系统的“进入管理”
- **THEN** URL MUST 写入 `/authorization/permission-systems/{systemId}`
- **AND** 页面 MUST 加载该系统的角色、功能资源和菜单
- **AND** 侧栏 MUST 继续高亮“权限系统”菜单

#### Scenario: 角色管理

- **WHEN** 管理员创建、编辑、启停或删除角色
- **THEN** 页面 MUST 使用 `roleId` 执行对应操作
- **AND** 刷新后 MUST 保持当前 `systemId`

#### Scenario: 功能资源与菜单管理

- **WHEN** 管理员创建或编辑功能资源或菜单
- **THEN** 页面 MUST 允许维护功能资源的操作目录
- **AND** 父菜单和关联功能资源 MUST 通过主键选择
- **AND** 菜单树 MUST 按 `id` 稳定渲染

#### Scenario: 功能授权

- **WHEN** 管理员新增或删除授权
- **THEN** 授权列表 MUST 展示当前权限系统的全部授权，并支持按主体类型筛选和关键字搜索
- **AND** 功能资源 MUST 通过主键选择，主体 MUST 通过角色、用户、机构、上级机构或机构 + 角色选择器构建
- **AND** 保存后 MUST 展示主体类型和完整主体表达式

#### Scenario: 授权预览

- **WHEN** 管理员选择用户并请求预览
- **THEN** 请求 MUST 使用 `userId`
- **AND** 页面 MUST 展示主体、允许的操作和可见菜单

#### Scenario: URL 状态还原

- **WHEN** 管理员刷新带 `systemId`、`tab` 或 `userId` 的 URL
- **THEN** 页面 MUST 还原对应的权限系统、标签页或用户选择
