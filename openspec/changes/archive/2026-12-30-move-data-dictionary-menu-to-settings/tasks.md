# Tasks

## 1. 种子与路由调整

- [x] 1.1 修改 `relation/sql/data.sql` 的 `builtin-data-dictionary-v1` 种子块：数据字典菜单移到设置目录 `parent_id=10006`，路径改为 `/settings/dictionary`，菜单/按钮 code 改为 `settings-dictionary*`，排序为 4；验证：重置本地库后菜单树中数据字典位于设置下且四个节点存在。
- [x] 1.2 修改 `frontend/admin/src/router/index.js`：路径改为 `/settings/dictionary`、name 改为 `settings-dictionary`、`meta.group` 改为“设置”；验证：路由 path 与种子菜单 path 一致。

## 2. 测试、构建与文档

- [x] 2.1 更新 `DictionaryRepositoryContractTest` 的种子断言，校验新 code、父节点、路径与排序，并运行该测试；验证测试通过。
- [x] 2.2 更新 `docs/内置权限关联总表.md` 菜单树与角色可见分组说明；验证文档与种子一致。
- [x] 2.3 执行 `npm run build` 重建管理端静态产物并运行 `BuiltinSeedGuardTest` 与 `openspec validate move-data-dictionary-menu-to-settings --strict`；验证构建与校验通过。
- [x] 2.4 归档 OpenSpec 变更、同步主规格并提交到 `main`；验证 `openspec validate --specs --strict` 通过且工作区干净。

## Workflow follow-up

- 归档 `move-data-dictionary-menu-to-settings` 后将 `admin-console` delta 合并进 `openspec/specs/admin-console/spec.md`。
