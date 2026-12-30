# Design

## Context

identity-hub 当前有用户目录域（`ud_*`）、权限域（`authz_*`）和薄管理端 `identity-hub-admin-web`。所有宿主域按 `*-api` / `*-impl` 物理分离，数据库由中央 `relation/sql/schema.sql` 与 `data.sql` 初始化，主键使用雪花 ID、时间为毫秒 `BIGINT`、禁止外键；管理端菜单、功能操作和授权来自 `data.sql` 种子，接口按 `@AdminFunction` 失败关闭。需求与验收语义见 `proposal.md` 与 `specs/**/spec.md`。

kewen-framework / kewen-web-admin 已完整实现数据字典的定义管理、四值类型、默认值、落库加密、按类型分发存储策略和业务对象动态字段。本设计在保留这些行为与扩展点的前提下，适配 identity-hub 的模块边界、持久化基线、权限模型和管理端交互约束。

已确认的业务约束：

- 字典定义全局按 `(type, code)` 唯一，不按权限系统隔离；`ROLE` 目标指向 `authz_role.id`。
- 用户、部门归档保留字典值；角色物理删除在事务内清值；删除字典定义级联清值。
- `platform-admin` 与 `hr-admin` 拥有全部数据字典管理操作；`permission-admin` 只持有 `read`（可查看定义并加载 ROLE 定义）。
- 加密只保护落库；接口和页面保持明文，字段级隐藏/脱敏后续独立设计。

## Goals / Non-Goals

**Goals:**

- 建立独立的宿主数据字典域与两个中央表，支持全局定义和单值文本扩展值。
- 用一套共享规则统一后端定义校验、值校验和前端交互，覆盖 `TEXT`、`NUMBER`、`LIST`、`BOOLEAN`。
- 保留值存储策略 SPI 与可替换文本加解密 SPI，且业务接口不感知底层存储和加密实现。
- 用户、部门、角色的值写入、默认值装配、归档保留与删除清理都遵守各自领域事务边界。
- 管理端具备定义管理页，并在现有用户/部门抽屉与权限系统角色弹窗中接入动态字段，不新增独立对象详情页。

**Non-Goals:**

- 不实现字段级权限、界面隐藏、脱敏、历史版本、多值字典、按字典字段筛选或排序。
- 不实现密钥轮换、KMS、密钥版本管理或旧数据重加密。
- 不迁移历史数据，不保留旧接口/旧表兼容。
- 不提供对象字典值的独立增删改查 Controller；值只随对象生命周期维护。
- 不预置业务字典定义或 sample 字典值；初始定义由管理员创建。

## Decisions

### 1. 数据字典作为独立宿主域，而不是塞进用户目录或权限域

新增宿主域：

```text
host/
  identity-hub-dictionary-api
    com.cu.identityhub.host.dictionary
      DictionaryDefinitionService / DictionaryValueService
      CreateDictionaryDefinitionCommand / UpdateDictionaryDefinitionCommand
      DictionaryDefinitionQuery / DictionaryDefinitionView / DictionaryDefinitionPage
      DictionaryOption / DictionaryTypes / DictionaryErrors / DictionaryException
      DictionaryValueStrategy / TextCipher
  identity-hub-dictionary-impl
    com.cu.identityhub.host.dictionary.internal
      DefaultDictionaryDefinitionService / DefaultDictionaryValueService
      DictionaryValueRules / DefaultDictionaryValueStrategy / AesGcmCipher
      DictionaryAutoConfiguration
      entity / mapper / repository
```

- `dictionary-api` 只放服务契约、命令/查询/视图/值对象、错误定义与两个扩展 SPI，不依赖 Spring/MyBatis/Jackson 实现。
- `dictionary-impl` 依赖 `dictionary-api` 与 `identity-hub-core`，不依赖 `user-directory` 或 `permission` 的 impl，甚至不依赖它们的 api；目标对象存在性由业务域在调用前校验。这避免用户目录与权限域（两者已经存在跨 api 依赖）新增循环依赖。
- `user-directory-impl`、`permission-impl`、`admin-web` 只新增对 `dictionary-api` 的编译依赖；`starter` 依赖 `dictionary-impl`。字典模块按目标架构通过 `META-INF/spring/...AutoConfiguration.imports` 自注册。
- `DictionaryAutoConfiguration` 声明默认值存储策略、默认加解密实现及两个服务 Bean；不扫描包。

**Alternatives considered:** 把字典实现并入 `user-directory-impl` 或 `permission-impl`。两种角色都属于角色/用户扩展字段的宿主，但权限域已被用户目录依赖，反向再让用户目录依赖权限域会形成模块语义纠缠；把字典放用户目录也会让权限域为了角色字段依赖“用户目录”的字典实现，边界不清晰。新增独立域同时满足两类对象共用，并需同步更新 `module-structure` 规格。

### 2. 数据模型与约束

新增两张表，直接写入 `relation/sql/schema.sql`，不保留 `sys_` 前缀。

`dict_define`：

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | `BIGINT NOT NULL` | 雪花主键 |
| `type` | `VARCHAR(32) NOT NULL` | `USER` / `DEPT` / `ROLE`，也允许自定义策略注册的类型 |
| `code` | `VARCHAR(64) NOT NULL` | 同类型内唯一，创建后不可变 |
| `name` | `VARCHAR(128) NOT NULL` | 展示名称 |
| `value_type` | `VARCHAR(16) NOT NULL DEFAULT 'TEXT'` | `TEXT` / `NUMBER` / `LIST` / `BOOLEAN` |
| `max_length` | `INT NULL` | `TEXT` 必填 |
| `max_value` | `VARCHAR(128) NULL` | `NUMBER` 规范化最大十进制值 |
| `list_options` | `TEXT NULL` | `LIST` 选项 JSON 数组 `[{value,label}]`，保持顺序 |
| `encrypted` | `TINYINT NOT NULL DEFAULT 0` | 是否落库加密 |
| `default_value` | `MEDIUMTEXT NULL` | 默认值，加密定义存密文 |
| `remark` | `VARCHAR(255) NULL` | 备注 |
| `create_time` / `update_time` | `BIGINT NOT NULL` | epoch 毫秒 |

唯一键 `uk_dict_define_type_code (type, code)`。`dict_value`：`id` 雪花主键、`dict_id BIGINT NOT NULL`、`target_id BIGINT NOT NULL`、`target_value MEDIUMTEXT NULL`、毫秒双时间；唯一键 `(dict_id, target_id)`，普通索引 `(target_id, dict_id)`。全部 `utf8mb4` + `utf8mb4_bin`，无外键。

- `target_id` 不冗余类型列：定义行的 `type` 已经决定目标域；不同定义类型下出现相同数值 ID 不会冲突，因为唯一键含 `dict_id`。
- `ROLE` 定义全局适用，目标 ID 为全局唯一的 `authz_role.id`；不增加 `system_id` 列。角色 code 可在不同权限系统重复，但值按角色主键隔离，互不影响。
- 默认策略写值使用唯一键上的原子 upsert（首次插入与覆盖更新共用一条语句或等效并发安全实现），避免先查后插的竞态。
- 字典定义与值由仓储在写库前生成雪花 ID；查询按定义主键升序稳定返回。

**Alternatives considered:** `VARCHAR(512)` 值列。加密后长度不可预测，且 `TEXT` 上限由定义决定，故沿用 `MEDIUMTEXT`。

### 3. 定义字段、共享值与编码规则

`DictionaryValueRules` 是定义校验和值校验唯一规则源，放在 `dictionary-impl`：

- `type`、`code`、`name` 去首尾空白后非空；`code` 匹配统一 code 规则 `^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,62}[A-Za-z0-9])?$`（最长 64，禁止冒号），`name` 最长 128，`remark` 最长 255。统一规则解决源实现数据库 `varchar(64)` 与前端 `maxlength=100` 不一致的问题。
- `valueType` 为空默认 `TEXT`，只允许四种；`encrypted` 缺省 `false`。建档后 `type`、`code`、`valueType`、`encrypted` 不接受修改。
- `TEXT`：`maxLength` 必须为正整数；值按明文 `String.length()` 计数（与前端 `.length` 一致），空白按清除处理，非空值原样保留。
- `NUMBER`：`maxValue` 与保存值只接受 `^-?\d+(\.\d+)?$`；用 `BigDecimal` 比较是否超过 `maxValue`（无下限）；用 `stripTrailingZeros().toPlainString()` 规范化，`-0` 归一为 `0`；接口始终字符串，避免 JS 精度丢失。
- `LIST`：至少一个选项，`value`/`label` trim 后非空且 `value` 唯一，保持提交顺序；保存值必须严格等于某个选项 `value`，返回 `value` 由前端解标签。
- `BOOLEAN`：仅接受小写字符串 `true`/`false`；无大小限制。
- 默认值走同一值规则；空白归一为 `null`（未配置）。`LIST`/`BOOLEAN` 的无关限制归一为空。
- 更新定义字段语义：`name == null` 保留、非空 trim；`remark`/`defaultValue` `null` 保留、空字符串清除；`maxLength`/`maxValue`/`options` `null` 保留、非空按最终配置整体校验；`defaultValue` 为 `null` 时用已存默认值（解密后）按新约束重新校验。修改不回查、不改写已有值。
- 前后端使用同一套规则：`NUMBER` 比较与规范化不经过 `Number`；`TEXT` 长度与 `LIST` 匹配规则与后端一致。

### 4. 服务契约、值写入管道与默认值语义

`DictionaryDefinitionService` 管理定义：列表（可按 `type` 过滤，按 ID 升序）、分页、新增、修改、删除。删除在领域服务事务内先按定义 `type` 调存储策略 `deleteByDict(dictId)`，再删定义。

`DictionaryValueService` 提供：

- `supportsType(type)`：是否存在支持该类型的策略。
- `replaceValues(type, targetId, dicts)`：`dicts == null` 直接返回；传入映射（含空映射）按当前类型定义全量替换。
- `mapValuesByTargets(type, targetIds)`：批量返回 `targetId -> (code -> 有效字符串值)`，按定义 ID 升序。
- `deleteByTarget(type, targetId)`：按类型策略删除目标全部值，供角色删除等领域调用。

`replaceValues` 执行顺序：

1. 按类型加载全部定义并解密默认值，构建 `code -> 定义/约束/默认值`。
2. 遍历请求映射：空/未知/跨类型编码报错；空白值按清除；其余按规则校验并规范化；规范化后等于当前默认值的值不加入 upsert 集合（视为未覆盖）。
3. 批量读取目标当前已存原始值（加密定义先解密仅用于判断，删除逻辑基于字典 ID）。
4. 对需要保存的明文，如定义 `encrypted=true` 则加密，再调用策略 `save(dictId, targetId, stored)`。
5. 已存值中不在本次 upsert 集合内的字典 ID 全部 `delete`。空映射因此清空该类型显式值；等于默认值或清空的字段也因不在 upsert 集合而被删除。

校验全部在写策略前完成；调用方事务包含整个 `replaceValues`，任何校验或存储异常都使主对象与全部值变更一起回滚。值存储策略只接收/返回原始存储字符串（未加密为明文、加密为密文），不感知加解密、默认值和规则；`DictionaryValueService` 负责这些横切逻辑。

`mapValuesByTargets` 先加载定义和默认值，再向策略批量取原始值；已保存且解密后非空的值优先，否则使用非空默认值；两者皆空不放入映射；默认值不回写 `dict_value`。详情响应使用不可变映射；没有有效值时返回空映射（接口仍返回 `dicts: {}`）。

**Why not read-then-delete:** 值替换在同一事务内按“先校验、再 upsert、最后删除未出现项”处理；即使并发请求，唯一键与事务保证 `(dict_id, target_id)` 至多一行，且不会因提前删除造成部分写入。

### 5. 业务域与事务边界

依赖方向：

```text
user-directory-impl ──> dictionary-api <── permission-impl
        │                    ^
        │                    │
        └──> permission-api  │
admin-web ───────────────────┘（HTTP 映射 + DTO）
dictionary-impl ──> dictionary-api (只实现，不依赖业务域)
```

- **用户**：`CreateUserCommand`、`UpdateUserCommand` 末尾增加 `Map<String, String> dicts`；`UserDetail` 增加 `dicts`，`UserSummary`/`UserView` 不变。`DefaultUserManagement.createUser` 在现有 `TransactionTemplate` 块内、主对象及部门写入之后调用 `replaceValues("USER", userId, dicts)`；`updateUser` 同样在现有事务块内调用。`getUser(id)` 读取详情后通过 `mapValuesByTargets("USER", List.of(id))` 装配 `dicts`。归档/恢复不触碰字典值。
- **部门**：`CreateDepartmentCommand`、`UpdateDepartmentCommand` 增加 `dicts`；`DepartmentDetail` 增加 `dicts`，树节点与摘要不变。`DefaultOrganizationManagement` 在现有创建/更新事务内写值，`getDepartment` 装配 `dicts`。归档不触碰字典值，归档守卫失败自然保留原值。
- **角色**：`CreateRoleCommand`、`UpdateRoleCommand` 增加 `dicts`；新增 `RoleDetailView`（字段与 `RoleView` 相同并增加 `dicts`），`RoleService` 增加 `getDetail(systemId, roleId)` 供详情接口使用。`RoleView`、角色列表、用户角色列表与替换角色授权响应保持原形状，不携带 `dicts`。`DefaultRoleService` 的 `create`/`update` 增加事务边界（`@Transactional`），在仓储写入后调用 `replaceValues("ROLE", roleId, dicts)`；`delete` 已处于事务中，在通过删除守卫并删除角色后调用 `deleteByTarget("ROLE", roleId)`，字典删除失败会回滚角色删除；守卫拒绝时不会触碰值。
- 角色编辑弹窗使用 `getDetail`；`createRole`/`updateRole` 继续返回轻量 `RoleResp`，前端保存后刷新列表即可。`RoleService.get` 继续返回 `RoleView` 供权限域守卫使用，避免列表查询附加字典查询。
- 领域异常统一用 `DictionaryException` + `DictionaryErrors`（带字段名与稳定错误定义）表达；管理端依赖现有错误映射输出 `ApiResult` 业务错误，不回显 SQL、表名或加密材料。
- 更新现有构造器签名与测试调用点（`DefaultUserManagement`、`DefaultOrganizationManagement`、`DefaultRoleService` 及其自动配置、控制器测试），不保留旧构造器。

### 6. 落库加密与加解密扩展点

- `dictionary-api` 定义 `TextCipher`（`encrypt(String plaintext)`、`decrypt(String ciphertext)`），不绑定字典模型。
- 默认实现 `AesGcmCipher`：AES-256-GCM，`SecureRandom` 生成 12 字节 IV，128 位认证标签；密文格式 `v1:` + Base64(IV || ciphertext || tag)。密钥为 Base64 编码的 32 字节值；首次加解密时解析并校验，缺失/非法/损坏/认证失败均抛出不带密文内容的错误，不回退明文。
- `DictionaryAutoConfiguration` 注册 `@ConditionalOnMissingBean(TextCipher.class)` 的默认实现，读取 `identity-hub.dictionary.text-cipher-key`；宿主声明自定义 `TextCipher` Bean 时完全替换。配置键支持环境变量 `IDENTITY_HUB_DICTIONARY_TEXT_CIPHER_KEY`。
- 配置分层沿用现有密钥模式：`application.yml` 仅放开发用默认 Base64 密钥（明确注释不可用于生产），`application-prod.yml` 改为 `${IDENTITY_HUB_DICTIONARY_TEXT_CIPHER_KEY:}` 空值，由环境变量提供。未使用加密定义时不依赖密钥；一旦读取/保存加密定义，失败关闭。密钥与明文值不得写入日志、异常消息、审计详情或响应。
- 加密范围：定义 `default_value` 与 `dict_value.target_value`。定义查询/列表响应中的 `defaultValue` 与对象详情 `dicts` 始终返回明文，管理端明文展示，不做掩码。密钥丢失、密文损坏会使对应读取/写入失败，无法回退明文。

**Alternatives considered:** 直接复用 `sso-impl` 的 `SpCodeCipher`。它服务于 `sp_code` 登录载荷、密钥来源和密文编码不同且位于内核实现模块，不适合作为可替换的宿主 SPI；因此按源方案把独立 `TextCipher` 放入字典域。

### 7. 管理端接口、DTO 与权限种子

新增 `admin.dictionary` 包（`DictionaryDefinitionAdminController`、`DictionaryDefinitionAdminService`、DTO 与可选的列表/分页映射）。接口均以 `/api/admin/v1` 为前缀：

| 方法与路径 | 功能操作 | 审计 action | 说明 |
|---|---|---|---|
| `GET /dictionary-definitions?type=` | `data-dictionary.read` | — | 列表，可按类型过滤，按 ID 升序 |
| `GET /dictionary-definitions/page?type=&page=&size=` | `data-dictionary.read` | — | 分页，`items/total/page/size` 与用户分页一致；默认 `page=1,size=20`，上限 200 |
| `POST /dictionary-definitions` | `data-dictionary.create` | `admin.dictionary_definition.created` | 新增，返回定义详情响应 |
| `PUT /dictionary-definitions/{id}` | `data-dictionary.update` | `admin.dictionary_definition.updated` | 修改，路径 ID 为雪花 ID 字符串；返回定义详情响应 |
| `DELETE /dictionary-definitions/{id}` | `data-dictionary.delete` | `admin.dictionary_definition.deleted` | 删除，返回空结果 |

- 请求与响应使用 admin 包内的独立 record：`CreateDictionaryDefinitionReq`、`UpdateDictionaryDefinitionReq`（不含 id/type/code/valueType/encrypted）、`DictionaryDefinitionItemResp`（列表/分页项）、`DictionaryDefinitionDetailResp`（创建/修改返回）、`DictionaryDefinitionPageResp`；DTO 转换只在 admin service 边界完成。`id` 和雪花字段用 `@JsonLongString`；`defaultValue` 为明文或 `null`；`options` 仅 `LIST` 返回非空数组，其他类型为 `null`；时间字段为 `createdAt`/`updatedAt` 毫秒数值。
- 定义详情 / 列表包括 `type`、`code`、`name`、`valueType`、`maxLength`、`maxValue`、`options`、`encrypted`、`defaultValue`、`remark`、`createdAt`、`updatedAt`。
- `UpdateDictionaryDefinitionReq` 的 `id` 从路径取；`null` 语义按设计 3，空字符串清除 `remark`/`defaultValue`。
- 管理端服务将领域异常映射为现有错误响应；字段级校验错误保留字段名，错误消息不回显密文或密钥。

**种子追加**：在 `relation/sql/data.sql` 末尾追加独立守卫块，新增 `seed_state` 键 `builtin-data-dictionary-v1`，块内所有 INSERT 以该键不存在的条件守卫，不改旧块。每个表在基础种子保留段 `10001+` 内取当前最大 ID 的下一号：

- 新功能 `data-dictionary`（名称“数据字典”），operations 含 `read`（GET 列表/分页）、`create`、`update`、`delete` 及对应端点说明。
- 新菜单 `accounts-dictionary`：`parent_id=10001`（账号管理）、`type=MENU`、`path=/accounts/dictionary`、名称“数据字典”、`sort_order=3`、绑定新功能 `read`；其下三个隐藏 `BUTTON` 节点分别绑定 `create`、`update`、`delete`。
- 授权行：`platform-admin` 对新功能 `*`、`hr-admin` 对新功能 `*`、`permission-admin` 对新功能 `read`；`audit-admin` 与 `plugin-admin` 不授予。已有管理端应用准入行不变。
- 种子只写入功能、菜单、按钮、授权和 `seed_state`，不写入业务字典定义或字典值。

`permission-admin` 因持有 `read` 会看到只读数据字典页（无新增/编辑/删除按钮），同时可在权限系统角色弹窗中加载 ROLE 定义；自定义角色若只持有用户/部门/角色操作而无 `data-dictionary.read`，不会导致基础资料保存失败：定义加载失败会省略 `dicts`，保留已有值。此行为在权限文档中说明。

### 8. 管理端前端结构与交互

新增/修改文件（`frontend/admin/src`）：

- `views/DataDictionaryPage.vue`：定义管理页，路由 `/accounts/dictionary`（`meta.group='账号管理'`），注册到 `router/index.js`；由服务端菜单树控制可见性。
- `components/dictionary/DictionaryFields.vue`：共享动态字典字段组件，用户抽屉（USER）、部门抽屉（DEPT）、角色弹窗（ROLE）共用。
- `utils/dictionary.js`：从源 `utils/dict.js` 迁移的四值类型常量、标签、十进制字符串规范化/比较、选项 label 解析、布尔文案、默认值提示、等值判断与值校验。
- `api.js`：增加字典定义 CRUD、分页/列表接口函数，以及已有角色详情 `getRole(systemId, roleId)` 封装（后端接口已存在但管理端 API 未导出）。
- `components/user/UserDrawer.vue`、`components/org/DepartmentDrawer.vue`、`views/PermissionSystemDetailPage.vue`：加入扩展字段区、状态与有效性跟踪、提交时条件附加 `dicts`。
- `styles`/页面使用现有管理端设计 token、`AdminPageHeader` 和统一卡片/表单结构，不复制 `kewen-web-admin` 的 `kw-*` 样式。

页面行为（按 `kewen-web-admin` 最新“按类型 Tab 展示”调整）：

- 页头含标题、说明、刷新操作；卡片顶部横向 Tab 固定为“用户 / 部门 / 角色”（对应 `USER`/`DEPT`/`ROLE`），默认选中“用户”，无“全部类型”、类型下拉、查询/重置或关键字搜索。Tab 下工具栏显示“当前：用户/部门/角色字典 · 共 N 条”，右侧为“新增字典”主操作。表格不展示类型列，从字典编码开始按规格展示其余列，时间用现有管理端格式化方式。分页始终携带当前 Tab 的 `type`；切换 Tab 或修改每页条数回第一页；创建/编辑/删除成功刷新当前页并保留当前 Tab，失败展示后端原因且不改变列表。
- 新增弹窗标题按当前 Tab 显示“新增用户字典 / 新增部门字典 / 新增角色字典”，不提供类型选择控件；打开弹窗时将当前 Tab 类型固化到表单，提交 `type` 使用该固化值，避免弹窗打开后切换 Tab 造成串类型。新增/编辑弹窗按值类型条件渲染：TEXT 最大明文长度、NUMBER 最大十进制值、LIST 有序 `value/label` 选项编辑器（增删、上移/下移、重复与空值校验）、BOOLEAN 无大小限制；默认值控件按类型变化（文本/数字输入、LIST 选项下拉、BOOLEAN 未设置/是/否）；备注可清空。编辑时 type/code/valueType/encrypted 只读；提交载荷不含这些不可变字段。后端业务错误原样展示并保留弹窗输入。
- 删除前用二次确认框提示“会同时清空所有对象上该字段已填的值”，确认后调用删除接口。
- 管理员打开弹窗时当前 Tab 的类型传给 `DictionaryFields` 的 `type`，组件只负责对应类型定义加载；新增/编辑弹窗不跨类型切换。
- 按钮用 `hasOperation('data-dictionary', 'create'|'update'|'delete')` 控制显隐；只读用户仅能看列表。

动态字段组件行为：

- 打开时按 `type` 请求字典定义列表；props 接收对象当前 `dicts`（无则为空映射）。加载中显示 loading；失败显示错误与“重试”；成功且无定义时不渲染任何字典输入。组件对外发出 `update:modelValue`（完整 `code -> string` 映射）、`status-change`（loading / ready / error）和 `validity-change`。
- 回填：定义就绪后按每个定义构造草稿；已有有效值若与当前默认值规范化后相等（NUMBER 按十进制字符串比较，其它字符串精确比较），视为未覆盖并回填为空/未设置；否则以显式值回填。默认值只作为 placeholder/说明文字展示，不写入草稿。
- 控件与校验：TEXT 输入框 `maxlength=maxLength`；NUMBER 用字符串输入（`inputmode=decimal`）避免浮点/科学计数法，校验非法格式与 `maxValue`；LIST 显示 option label、提交 value、可清空，加载到已移除的旧选项值时附加失效项标记并令组件无效直到清空或改选；BOOLEAN 为未设置/是/否三态；所有非空值按后端同一规则检查。非法时发出无效状态，父组件阻止保存并显示字段错误。
- 提交保护：`status=ready` 且存在定义时，父组件仅在有效时附加完整 `dicts`（所有定义 code 均出现，未填/清空/未覆盖为 `""`）；状态为 loading/error 或类型无定义时完全不携带 `dicts` 字段，保证后端保留原值。新增时也按此规则；编辑时若定义加载失败，用户仍可提交基础资料。
- 角色编辑：`openRoleDialog(role)` 在编辑模式先调用 `getRole` 取含 `dicts` 的角色详情，再打开弹窗并加载 ROLE 定义；角色列表仍只取列表接口。用户/部门编辑现有 `openEditUser`/`openEditDepartment` 已先取详情，直接把详情的 `dicts` 传入抽屉即可。
- 组件实现用 Vue 3 `<script setup>`，与管理端现有组件风格一致；不复用源 Options API 写法。

### 9. 测试与文档边界

- 字典域单测覆盖：四值类型与规范化、默认值/清空/全量替换、旧值只读不回查、分页/过滤、删除级联、策略优先与自定义策略、加解密默认实现（随机 IV、版本前缀、缺密钥、非法密钥、篡改密文）与替换实现、服务 Bean 装配与自定义 Bean 回退。
- 持久化合同测试（需要 `IDENTITY_HUB_TEST_MYSQL_URL`）覆盖两张表 DDL、唯一键覆盖写入、按目标/定义查询、删除级联与新的 `data.sql` 种子幂等。
- 领域与接口测试覆盖用户/部门/角色新增、修改、详情、角色删除和用户/部门归档的字典语义与回滚；验证列表轻量响应无 `dicts`；验证 `@AdminFunction` 与 `@Audited` 标注、种子授权。
- 新增模块自带 ArchUnit 边界测试，验证 api 无 Spring/MyBatis/Entity/Mapper 依赖、impl 不依赖业务域 impl、用户目录/权限只依赖字典 api；同步修正既有构造器与 DTO 测试。
- 前端无 lint/typecheck 脚本，运行 `npm run build` 提交更新后的三端静态产物；按规格手动走查定义页、三个对象弹窗的类型控件、默认值回填、加载失败/无定义保护、旧 LIST 选项与加密明文字段。
- 更新 `README.md` 的数据字典配置说明（`IDENTITY_HUB_DICTIONARY_TEXT_CIPHER_KEY`、密钥格式与生成方式、加密只保护落库、权限种子说明）；更新受影响模块 README/配置说明。文档不记录任何真实密钥。

## Risks / Trade-offs

- **[修改定义后旧值不再满足新约束]** 旧值保留可读，但再次保存会被新校验拒绝；LIST 旧选项值前端以失效项展示并阻止保存直到清空或改选 → 在规格和前端提示中明确；定义更新不回查值表，避免全表扫描和隐式数据变更。
- **[默认值明文出现在定义读写接口]** 加密只保护落库，接口与页面返回明文的约束是有意设计 → 后续字段级隐藏功能独立实现；审计不记录请求体明文，日志不打印默认值和字典值。
- **[加密密钥丢失或配置错误]** 所有 `encrypted=true` 定义及其值不可读、不可写，且失败关闭 → 文档说明密钥备份与生产环境变量；非加密定义不受影响。
- **[加密定义列表需要密钥]** 定义列表/详情会解密默认值，任一加密默认值损坏会使列表整体报错 → 符合失败关闭；错误不返回密文。
- **[用户/部门归档保留值]** 归档对象重新启用/恢复后值仍可用，但长期归档值占用空间 → 保留身份连续性优先；不设自动清理。
- **[角色列表不返回 `dicts`]** 角色弹窗多一次详情请求 → 保持列表轻量并遵循规格；角色数量通常很小，详情请求只在打开弹窗时发生。
- **[自定义角色缺少 `data-dictionary.read`]** `permission-admin` 以外的自定义角色可能看不到/提交字典字段 → 前端定义加载失败即省略 `dicts`，基础资料仍可保存；管理员可在权限系统为角色授予 `data-dictionary.read`。
- **[前端与后端规则漂移]** 四值类型校验规则重复实现 → 共享 `utils/dictionary.js` 并增加用例走查；关键边界与后端单元测试保持一致。
- **[新域增加构建与测试成本]** 新增模块需要 pom、自动配置、ArchUnit 与种子更新 → 模块边界清晰，符合现有宿主域规范；所有校验由 `mvn -q verify` 覆盖。
- **[并发写入与唯一键]** 同一对象并发修改字典值 → 值写入在业务对象事务内完成，唯一键与原子 upsert 兜底；冲突时事务回滚返回业务错误，不产生重复行。

## Migration Plan

1. 直接更新 `relation/sql/schema.sql` 新增 `dict_define`、`dict_value`；在 `relation/sql/data.sql` 末尾追加 `builtin-data-dictionary-v1` 种子块（不改旧块）。
2. 开发数据库按基线要求删除并重建（`scripts/db-init.sh --reset` 或等价流程）；没有历史数据迁移、旧值回填或重加密步骤。既有数据库仅执行 schema 变更不会被自动迁移。
3. 部署前配置 `IDENTITY_HUB_DICTIONARY_TEXT_CIPHER_KEY`（Base64 编码 32 字节 AES-256 密钥）；仅使用未加密定义时可留空，但加密定义的读写会失败关闭。本地开发默认密钥仅用于开发，不可用于生产。
4. 后端与前端配套发布，并重新执行/确认新种子块在目标数据库生效；前端静态产物随代码构建提交。
5. 回滚：回退前后端代码并停止使用数据字典接口；新表不影响既有表，可按需保留以备恢复，不自动删除已写入的字典值。
