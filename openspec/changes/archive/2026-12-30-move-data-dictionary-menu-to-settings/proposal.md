# Proposal

## Why

数据字典维护的是全局基础数据定义，并不属于账号管理职责；当前挂在“账号管理”下与页面定位不一致，应归入“设置”分组。

## What Changes

- 将内置种子中的数据字典菜单从账号管理目录移动到设置目录（`parent_id=10006`），前端路径改为 `/settings/dictionary`，菜单与按钮 code 同步改为 `settings-dictionary` 系列，排序置于设置分组末尾。
- 管理端数据字典路由的 `path`、`name` 与 `meta.group` 同步改为 `/settings/dictionary`、`settings-dictionary` 与“设置”。
- 同步更新内置权限关联文档、种子契约测试与管理端构建产物。
- 不改变数据字典功能码 `data-dictionary`、操作、授权与接口行为。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `admin-console`: 数据字典页面的菜单位置与前端路径从账号管理移动到设置分组。

## Impact

- `relation/sql/data.sql`：调整近期新增的 `builtin-data-dictionary-v1` 种子块中数据字典菜单的父节点、路径、code 与排序。
- `frontend/admin/src/router/index.js` 及 `apps/identity-hub-admin-web` 静态产物。
- `docs/内置权限关联总表.md`、`DictionaryRepositoryContractTest` 与 `openspec/specs/admin-console/spec.md`。
