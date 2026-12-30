# Design

## Context

数据字典菜单此前作为 `accounts-dictionary` 挂在账号管理目录（`parent_id=10001`），路由为 `/accounts/dictionary`。管理端侧栏分组完全由服务端菜单树决定，路由 `meta.group` 仅用于页面展示与导航高亮。

## Decisions

- **种子菜单直接调整**：数据字典能力尚在开发期且该守卫块刚引入，直接将 `authz_menu` 的 `parent_id` 改为设置目录 `10006`、`path` 改为 `/settings/dictionary`、菜单与按钮 code 改为 `settings-dictionary*.create|update|delete`，`sort_order=4`。不新增过渡迁移种子块；本地开发库按项目约定重建。
- **路由同步改名**：`frontend/admin/src/router/index.js` 中路由路径与 name 同步改为 `/settings/dictionary`、`settings-dictionary`，`meta.group` 改为“设置”，与种子菜单 path 保持一致。
- **权限不变**：功能码仍为 `data-dictionary`，操作与种子授权不变，因此 `hr-admin` 可见设置分组下唯一有权的数据字典页，`permission-admin` 仍只读。文档中的角色可见分组同步更新。

## Risks / Trade-offs

- 旧 `/accounts/dictionary` 路径不再存在；工程处于开发阶段，不保留旧路径重定向。
- 已初始化过的本地开发库因 `seed_state` 守卫不会自动改变菜单，需要执行 `scripts/db-init.sh --reset --yes` 重建。
