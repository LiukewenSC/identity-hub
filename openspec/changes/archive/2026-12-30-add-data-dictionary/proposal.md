# Proposal

## Why

identity-hub 的用户、部门和权限系统角色目前只能保存固定字段；为不同组织扩展工号、职级、分类等管理信息时，只能修改数据库表和领域模型。需要搬入 kewen-framework 与 kewen-web-admin 已验证的数据字典能力，以可管理的全局字典定义驱动对象扩展字段，并保持值校验、默认值、落库加密、存储策略扩展和事务一致性。

## What Changes

- 新增数据字典定义与值能力：定义按 `(type, code)` 全局唯一，`type` 支持 `USER`、`DEPT`、`ROLE`；值类型支持 `TEXT`、`NUMBER`、`LIST`、`BOOLEAN`，并支持类型专属限制、`LIST` 选项、默认值、落库加密标记与备注。
- 新增中央表 `dict_define`、`dict_value`：值按 `(dict_id, target_id)` 唯一，单值文本存储；`ROLE` 目标指向权限系统下的 `authz_role.id`，定义不按权限系统拆分。
- 字典值随用户、部门、权限系统角色的新增/修改/详情和角色删除接入各自领域服务：新增/修改与主对象同事务；`dicts` 缺失或 `null` 保持原值，传入映射时全量替换当前类型值；默认值作为读取兜底且等于默认值的显式值按未覆盖处理；用户、部门归档保留字典值，角色物理删除同事务清理其字典值，删除字典定义级联清理其全部值。
- 保留按字典类型分发的值存储策略 SPI（自定义策略优先、默认策略读写 `dict_value`），以及独立的可替换文本加解密 SPI（默认 AES-256-GCM，版本前缀密文，密钥缺失或解密失败不回退明文）。
- 新增宿主数据字典域（`identity-hub-dictionary-api` / `identity-hub-dictionary-impl`），用户目录与权限域只依赖其 API；新增管理端字典定义接口、`data-dictionary` 内置功能与“账号管理 → 数据字典”菜单/按钮种子。
- 管理端新增数据字典定义页，并在用户、部门抽屉和权限系统角色弹窗中接入动态字典字段：按定义加载/校验/展示字段，定义加载失败时省略 `dicts` 保留后端原值，支持默认值回填与清空语义。
- 加密仅保护落库数据：接口与页面仍返回/展示明文，不做掩码、字段级隐藏或字段级授权；该能力后续单独立项。
- 非目标：不迁移任何历史数据、不做密钥轮换/KMS、不按权限系统拆分字典定义、不为字典值提供独立业务 CRUD 接口、不做字段级查看权限或界面脱敏。

## Capabilities

### New Capabilities

- `data-dictionary`: 全局数据字典定义、值类型规则、默认值与落库加密、按类型分发的值存储策略、字典值随业务对象的事务性维护，以及管理端定义管理与动态字段行为。

### Modified Capabilities

- `module-structure`: 新增第八个宿主域 `dictionary`（api/impl 双模块），并调整用户目录域与权限域对字典 API 的依赖边。
- `user-management`: 用户新增/修改接受可选 `dicts`，用户详情返回有效字典值，用户归档保留字典值。
- `organization-management`: 部门新增/修改接受可选 `dicts`，部门详情返回有效字典值，部门归档保留字典值。
- `permission-system`: 角色新增/修改接受可选 `dicts`，角色详情返回有效字典值，角色列表与轻量角色响应不含 `dicts`，角色删除同事务清理其字典值。
- `admin-console`: 新增“数据字典”正式页面与对应菜单/按钮权限；用户/部门抽屉与角色弹窗展示并编辑动态字典字段；继续遵守管理端按操作显隐、错误处理与页面解剖约束。

## Impact

- 数据库：`relation/sql/schema.sql` 新增 `dict_define`、`dict_value`；`relation/sql/data.sql` 以新的 `seed_state` 标记追加数据字典功能、菜单、按钮及 `platform-admin`、`hr-admin`、`permission-admin` 的种子授权。
- 模块：新增 `host/identity-hub-dictionary-api` 与 `host/identity-hub-dictionary-impl`；更新根聚合 pom、starter 依赖、自动配置与 ArchUnit 边界测试；`user-directory-impl`、`permission-impl`、`admin-web` 增加对字典 API 的依赖。
- 接口：新增 `/api/admin/v1/dictionary-definitions` 管理接口；用户、部门、角色新增/修改请求与详情响应增加 `dicts`；角色详情使用携带 `dicts` 的详情响应，角色列表不变。
- 配置：新增数据字典文本加解密密钥配置与环境变量覆盖说明，开发/生产默认值按项目 secret 约定处理。
- 前端：新增数据字典页面、共享字典字段组件与字典规则工具；改造 `UserDrawer`、`DepartmentDrawer`、`PermissionSystemDetailPage`；重新构建并提交三端静态产物。
- 兼容性：属于开发期新增能力，不保留旧字典接口路径或旧模型兼容层；既有不带 `dicts` 的请求保持原语义。
