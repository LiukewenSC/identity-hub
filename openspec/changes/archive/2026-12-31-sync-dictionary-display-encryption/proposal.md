# Proposal

## Why

当前数据字典只有单一 `encrypted` 标记，只保护落库存储，所有对象详情与编辑表单始终返回明文，手机号、证件号等敏感字典值会对任意有查看权限的管理员可见。参考实现 `kewen-framework` 与 `kewen-web-admin` 已将落库加密与展示加密拆分为两个独立开关，并按类型与脱敏规则建立可扩展策略；`identity-hub` 需要同步这套数据字典能力，同时更新当前“只做落库加密、不做展示脱敏”的规格约束。

## What Changes

- **BREAKING**：字典定义字段 `encrypted` 重命名为 `storageEncrypted`（数据库列 `storage_encrypted`），语义明确为落库加密；管理端请求/响应与前端页面同步改名，不保留旧字段兼容。
- 新增字典定义字段 `displayEncrypted`（展示加密，默认 `false`）与 `maskConfig`（脱敏规则 `{ type, prefix, suffix }`）；`dict_define` 新增 `display_encrypted` 与 `mask_config` 两列。展示加密可随时开关，关闭时 `maskConfig` 归一化为 `null`；`storageEncrypted`、`type`、`code`、`valueType` 建档后不可修改。
- 新增字典类型策略与脱敏规则策略，与现有值存储策略相互独立：内置 `PHONE`、`EMAIL`、`NAME`、`ID_CARD`、`CUSTOM` 五种脱敏规则，宿主可注册自定义规则或类型策略；仅 `USER` 且值类型为 `TEXT`/`NUMBER` 的内置定义允许开启展示加密，`DEPT`/`ROLE` 拒绝开启。
- 普通字典读取在存储解密与默认值兜底后执行展示脱敏，所有调用者一致（含管理员与对象本人）；展示加密定义默认值在管理端定义接口中仍返回可读明文。规则缺失、未注册或配置损坏时失败关闭，不回退明文。
- 修改用户时启用脱敏回写保护：提交值等于当前生效值的脱敏形态时视为未修改，保留原显式值且不写入、不校验；新增用户不启用回写保护，空白提交仍按清除处理。
- 管理端字典定义页拆分“存储加密 / 展示加密”两列，新增与编辑弹窗支持展示加密开关、规则选择及 `CUSTOM` 保留位数校验，编辑时保留宿主自定义规则类型；对象动态字典字段对展示加密且已有有效值的字段采用“只读脱敏值 + 重新填写 / 清除 / 撤销”交互，未修改时原样回传脱敏值并跳过格式校验，隐藏明文默认值提示。
- 同步更新数据库脚本、管理端与领域层契约、管理端页面构建产物、规格与文档；不新增 `/currentUser/dicts` 或门户个人中心改动，字典类型仍限定为 `USER` / `DEPT` / `ROLE`，不引入无迁移脚本的存量数据兼容。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `data-dictionary`: 定义字段由单一 `encrypted` 拆分为 `storageEncrypted` 与 `displayEncrypted`/`maskConfig`；新增字典类型策略与脱敏规则策略、展示脱敏读取语义、脱敏回写保护及失败关闭约束。
- `admin-console`: 数据字典页面新增存储/展示加密列与展示加密配置编辑；组织对象动态字典字段新增脱敏值回填、重新填写、清除与撤销交互，并调整加密字段展示要求。
- `user-management`: 用户详情返回的 `dicts` 对展示加密定义返回脱敏值；修改用户启用脱敏回写保护，新增用户不启用。

## Impact

- 数据库：`relation/sql/schema.sql` 中 `dict_define` 列改名并新增两列；无自动迁移，本地/测试库按基线删库重建。
- 后端：`identity-hub-dictionary-api`、`identity-hub-dictionary-impl`、`identity-hub-admin-web`、`identity-hub-user-directory-impl`（用户读取与更新调用路径）及对应测试；新增策略 SPI 放在字典 api，保持 api 无框架依赖。
- 前端：`frontend/admin/src/views/DataDictionaryPage.vue`、`components/dictionary/DictionaryFields.vue`、`utils/dictionary.js` 及三端构建产物。
- 规格与文档：`openspec/specs/data-dictionary/spec.md`、`admin-console/spec.md`、`user-management/spec.md`，以及 `README.md`、`docs/开发与运维参考.md`、`docs/统一加密服务.md` 中加密字段名与展示语义说明。
- 不新增外部依赖；不改路由、权限种子、门户与 `/currentUser/dicts`。
