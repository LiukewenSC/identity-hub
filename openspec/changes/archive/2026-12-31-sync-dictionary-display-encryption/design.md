# Design

## Context

动机与范围见 `proposal.md`，行为契约见 `specs/**/spec.md`。当前实现与约束：

- `identity-hub` 数据字典已是独立宿主域：`host/identity-hub-dictionary-api`（契约/值对象/SPI）与 `host/identity-hub-dictionary-impl`（实现/持久化/自动装配），数据库位于中央 `relation/sql/schema.sql` 的 `dict_define` 与 `dict_value`。
- 当前定义只有 `encrypted` 落库标记：`DictionaryDefinitionView`、`CreateDictionaryDefinitionCommand`、管理端 Req/Resp、前端 `DataDictionaryPage.vue` 全部使用 `encrypted`；`DefaultDictionaryDefinitionService` 只对默认值做落库加解密，`DefaultDictionaryValueService` 只对值做落库加解密，所有读取返回明文。
- 已有 `DictionaryValueStrategy` 值存储策略与 `TextCipher` 落库加解密 SPI；`DictionaryAutoConfiguration` 用 `@ConditionalOnMissingBean` 注册默认实现；`DictionaryArchitectureTest` 约束 api 无 Spring/MyBatis/Jackson 依赖、api 不引用 internal 实体/Mapper。
- 参考实现 `kewen-framework` 的 `dict-core` 已把字典抽成独立模块，并把类型展示策略、脱敏规则策略、值存储策略分为三层；`kewen-web-admin` 已实现展示加密字段配置与脱敏回写交互。`identity-hub` 已有 api/impl 物理隔离，因此本次同步能力与策略分层，不照搬模块拆分和持久化实体签名。
- 项目基线：未发布、不保留向后兼容；数据库无自动迁移，开发/测试库按中央脚本重建；前端无 lint/typecheck 测试框架，构建产物需入库；注释与对象分层遵循仓库约定。

## Goals / Non-Goals

**Goals:**

- 用 `storageEncrypted` 与 `displayEncrypted`/`maskConfig` 拆分落库加密与展示脱敏，补齐类型策略与脱敏规则策略扩展点。
- 所有普通字典值读取统一执行展示脱敏；修改路径实现脱敏回写保护，新增路径不启用。
- 管理端字典定义页支持展示加密配置与校验，对象动态字段支持脱敏回填、重新填写、清除与撤销，且不泄露明文默认值。
- 以最小结构变化适配 identity-hub 的模块边界、错误体系与前端组件风格。

**Non-Goals:**

- 不新增 `/currentUser/dicts`、受信任明文服务或门户个人中心展示。
- 不引入任意开放字典类型；内置类型仍为 `USER` / `DEPT` / `ROLE`，默认值存储策略支持范围不变。
- 不提供旧 `encrypted` 字段或数据库旧列的兼容别名、迁移脚本、双写。
- 不修改统一加密服务契约、逻辑密钥 `dictionary` 的配置或信封格式；不新增前端脱敏算法实现。
- 不扩展角色/部门展示加密，不新增批量编辑或详情只读页。

## Decisions

### 1. 数据库与契约字段

- `dict_define`：`encrypted` 重命名为 `storage_encrypted TINYINT NOT NULL DEFAULT 0`，新增 `display_encrypted TINYINT NOT NULL DEFAULT 0` 与 `mask_config TEXT NULL`（JSON，与 `list_options` 同风格）。`relation/sql/schema.sql` 直接修改，不提供迁移脚本。
- 管理端 API 与字典域契约字段同步改名/新增：`storageEncrypted`、`displayEncrypted`、`maskConfig`。`maskConfig` 值对象为 `DictionaryMaskConfig(String type, Integer prefix, Integer suffix)`，放在 `dictionary-api`；`DictionaryDefinitionView`、`CreateDictionaryDefinitionCommand`、管理端 `CreateDictionaryDefinitionReq`/`UpdateDictionaryDefinitionReq`/`DictionaryDefinitionItemResp`/`DictionaryDefinitionDetailResp` 同步调整。
- `UpdateDictionaryDefinitionReq`/`UpdateDictionaryDefinitionCommand` 新增 `Boolean displayEncrypted` 与 `DictionaryMaskConfig maskConfig`，不包含 `storageEncrypted`（建档不可变）。`null` 语义沿用现有更新风格：`displayEncrypted` 为 `null` 保持原开关；开启状态下 `maskConfig` 为 `null` 保持原规则；显式关闭时规则清空。
- 管理端定义的 `defaultValue` 仍返回可读明文；管理端定义响应中的 `maskConfig` 仅在 `displayEncrypted=true` 时非空。

理由：显式区分两种语义，避免继续用 `encrypted` 混淆落库与展示；使用 JSON 列承载规则配置，避免为规则参数增加列。旧字段直接删除，符合项目“不保留向后兼容”的约束。

### 2. 策略分层与 SPI 边界

在 `dictionary-api` 新增两个框架无关 SPI 与配置值对象，保留现有 `DictionaryValueStrategy`：

- `DictionaryTypeStrategy`：按类型封装“是否允许展示加密”“校验并规范化展示配置”“读取展示转换”“修改回写保护开关”。方法接收 API 层 `DictionaryDefinitionView`/`DictionaryMaskConfig`，不接收实体。
- `DictionaryMaskStrategy`：按规则类型声明 `type()`、`normalize(config)`、`mask(config, plainValue)`，只处理字符串与配置。
- 内置类型策略放在 `dictionary-impl`：`USER` 仅允许 `TEXT`/`NUMBER` 开启展示加密；`DEPT`/`ROLE` 不允许；兜底策略拒绝开启并在遇到异常开启数据时仍按规则脱敏/失败关闭。内置规则策略实现 `PHONE`、`EMAIL`、`NAME`、`ID_CARD`、`CUSTOM`。
- `dictionary-impl` 提供类型解析与脱敏解析两个内部组件，收集容器内策略 Bean 并按 `@Order` 排序（自定义优先），负责策略查找、配置规范化、JSON 解析与脱敏调用；不把解析逻辑复制进定义/值服务。是否对外暴露服务接口遵循现有 API 最小化原则：扩展点 SPI 放 api，编排仅在 impl 内使用。
- `DictionaryAutoConfiguration` 注册内置类型策略、五个规则策略与内部解析组件，并更新定义/值服务构造装配；宿主声明自定义策略 Bean 即可扩展规则或类型展示行为。

理由：与 `DictionaryValueStrategy` 的扩展方式一致，展示规则、脱敏算法与存储实现互不耦合。未照搬参考的 `DictTypeStrategy` 接收持久化实体 `SysDictDefine` 的签名，否则会破坏 identity-hub 的 api 无持久化依赖 ArchUnit 规则；也未照搬模块拆分，因为现有 api/impl 已满足边界。

**Alternatives considered:** 把展示逻辑直接写进定义/值服务的 `if ("USER")` 分支。实现更少，但后续扩展规则或类型时修改面集中到服务类，无法由宿主插拔，因此不采用。

### 3. 定义创建与修改流程

- 创建：校验基础字段与值类型约束、规范化默认值后，先用类型解析器校验 `displayEncrypted` 与 `maskConfig`，不合法即拒绝且不落库；再按 `storageEncrypted` 加密默认值，持久化 `displayEncrypted` 与序列化后的 `maskConfig`（关闭时为 `null`）；返回视图时解密默认值并返回规范化规则对象。
- 修改：加载原定义及明文默认值；按值类型与现有 `null` 语义合并可编辑字段；展示配置按“提交值/原值”合并后交类型解析器按最终状态校验，关闭时规则归一化为 `null`；默认值仍只受建档 `storageEncrypted` 控制；更新列不包含 `storageEncrypted`、`type`、`code`、`valueType`；不回查或改写 `dict_value`。
- 删除逻辑不变，仍按类型策略清理值后删定义。
- `mask_config` JSON 编解码放在 `dictionary-impl`，与 `DictionaryOptionCodec` 同风格；读取空白/关闭状态视为 `null`，损坏或规则类型未注册在需要展示时失败关闭，不静默回退明文。所有展示配置错误统一抛 `DictionaryException`（新增稳定错误码如 `DICTIONARY_DISPLAY_CONFIG_INVALID` / `DICTIONARY_MASK_FAILED`），消息不回显明文、密文或密钥。

### 4. 值读取、写入与脱敏回写保护

- **读取**：`DefaultDictionaryValueService` 仍先用值存储策略批量取原始值，按 `storageEncrypted` 解密、非空默认值兜底；对每个非空生效值调用类型解析器的展示转换，再将结果放入 `targetId -> (code -> value)`。所有现有读取入口（用户/部门/角色详情）自然统一脱敏，不做“是否管理员/本人”的分支。定义列表不经过值服务，默认值保持明文。
- **写入**：`DictionaryValueService` 保留 `replaceValues` 作为新增/普通全量替换入口，并新增 `replaceValuesOnUpdate` 作为修改路径入口；两者共用内部实现，仅修改路径开启回写保护。业务域调用约定：新增路径（用户、部门、角色）用 `replaceValues`；修改路径（用户、部门、角色）用 `replaceValuesOnUpdate`。内置类型策略只对 USER 展示加密定义启用回写保护，因此部门/角色当前行为无变化，同时为宿主自定义类型策略保留正确语义。
- **回写保护流程**：先解析定义与当前目标已有原始值（该查询原本就用于全量替换删除差集，只是提前到构造 upsert 前，不增加查询次数）；遍历提交映射时，对启用回写保护的定义，在值规范化之前计算当前生效明文（已有值解密或默认值）的脱敏形态并与原始提交值精确比较；相等则记入保留集合跳过校验、规范化、默认值比较与写入。保存阶段只写 upsert；删除阶段删除既不在 upsert 也不在保留集合中的已有显式值。因此脱敏回写不会误删原值，也不会因 NUMBER 脱敏形态含 `*` 抛数字格式错误；空白不参与回写比较，仍按清除走。
- **为什么不在前端计算脱敏值**：后端是规则与配置的唯一来源，前端只原样回传接口给出的脱敏值，能兼容宿主自定义规则类型，也不会因复制 PHONE/EMAIL 等算法产生漂移。

**Alternatives considered:** 单独提供“查询当前明文/脱敏值”接口给前端做比较。增加接口面与权限泄露风险，且多一次往返；利用现有全量替换存储查询更简单。

### 5. 管理端接口与前端结构

- **管理端服务**：`DictionaryDefinitionAdminService` 修改字段映射；DTO 沿用独立 Req/Resp record 与 `@JsonLongString`；错误处理沿用现有全局异常映射。
- **前端工具**：`frontend/admin/src/utils/dictionary.js` 增加与后端对齐的规则常量与纯函数：`MASK_RULE_TYPES`/`MASK_RULE_OPTIONS`、`maskRuleLabel`、`isDisplayEncryptionAllowed`（内置 `USER + TEXT/NUMBER`）、`normalizeMaskConfig`、`validateMaskConfig`、`formatMaskConfig`；`buildDefaultHint` 对展示加密定义改为“存在默认值（脱敏展示）”，不再输出明文默认值。
- **定义页 `DataDictionaryPage.vue`**：列拆为“存储加密”“展示加密”（展示加密列用规则文案，未知自定义规则原样显示）；表单字段 `encrypted` 改 `storageEncrypted`，新增 `displayEncrypted`、`maskType`、`maskPrefix`、`maskSuffix`；仅 USER Tab 且值类型为 TEXT/NUMBER 渲染可编辑展示加密配置；切换值类型离开适用值时重置展示配置；`CUSTOM` 校验非负整数且和大于 0，其它规则不提交 prefix/suffix；编辑时回填 `maskConfig` 并把不认识的规则类型作为额外选项保留原样提交；关闭展示加密提交 `displayEncrypted=false, maskConfig=null`；更新提示文案说明只有存储加密不可变、展示加密可随时开关。identity-hub 更新接口以路径 id 定位，载荷不写 `id`，与参考前端不同。
- **动态字段 `DictionaryFields.vue`**：仅用于 identity-hub 的用户/部门/角色编辑或新增表单，无独立只读详情模式，因此只适配可编辑模式。新增 `echoValues`、`fieldStates` 状态机：展示加密且 `modelValue[code]` 非空时初始为 `echo`（只展示脱敏值，提供“重新填写”“清除”），`editing`（空白明文输入，按现有规则校验/规范化/等于默认值归一化为空白，提供“取消修改”），`cleared`（提交空串，提供“撤销”）。`echo`/`cleared` 状态跳过文本/数字校验；`emitValues` 始终输出全部定义编码，`echo` 原样输出脱敏值、`cleared`/空白输出空串、`editing` 输出规范化新值；新增或无有效值时走普通空白输入，不启用回写保护。父组件提交保护（`status=ready` 且定义非空才携带 `dicts`）保持不变。
- **关键字与构建**：身份枢纽前端使用 `<script setup>` 与 `admin-*` token，移植参考交互但重写为现有风格；不新增依赖与测试框架；最后执行 `npm run build` 更新入库的登录/管理/门户三端静态产物。
- **规格与文档**：归档同步主规格 `data-dictionary`、`admin-console`、`user-management`；更新 `README.md`、`docs/开发与运维参考.md`、`docs/统一加密服务.md` 中 `encrypted` 字段名与“始终明文/不做脱敏”的旧口径；补充展示加密适用范围、默认值明文与密钥失败关闭说明。行为变更本身已属需求变更，不登记到 `docs/Bug修复跟踪.md`。

### 6. 测试与验证边界

- 字典域单测：类型策略与规则策略校验（含五种规则算法与边界、CUSTOM 配置、未知规则拒绝、类型允许范围）、定义创建/修改的 `null` 语义与关闭归一化、读取脱敏（已存值/默认值/存储加密叠加/失败关闭/非展示加密明文）、修改回写保护（`echo`、默认值、新明文、空白、NUMBER 脱敏、新增不保护）、策略优先级与替换。
- 持久化与装配：`DictionaryRepositoryContractTest`/合同测试覆盖新增列与 JSON 读回；`DictionaryAutoConfigurationTest` 覆盖新默认策略 Bean、自定义策略 Bean 与缺失策略失败关闭；`DictionaryArchitectureTest` 继续验证 api 无框架/持久化依赖。
- 领域与接口：`DefaultUserManagement` 读取脱敏与更新调用 `replaceValuesOnUpdate`、创建仍 `replaceValues`；`DomainDictionaryIntegrationTest`、`DefaultRoleServiceDictionaryTest` 更新桩与断言；`DictionaryDefinitionAdminControllerTest` 覆盖新 DTO 字段、校验拒绝与默认值明文；`DataDictionaryFlowTest` 覆盖展示加密创建、脱敏读取、脱敏回写、清除与存储加密密文检查。
- 前端：无自动化测试框架，按规格手动走查字典定义页列表/新增/编辑（含 CUSTOM、未知规则保留、非适用 Tab 禁用）与用户抽屉脱敏回填/重新填写/清除/撤销/默认值占位，再执行三端构建确认产物。
- 全量校验：`mvn -q verify`；需要 MySQL 的测试按仓库前置配置执行；若本地无 Docker 无法跑 Redis/RabbitMQ 契约测试则明确记录未覆盖项，不将其视为通过。

## Risks / Trade-offs

- **[旧 `encrypted` 契约破坏]** 前后端与数据库列同时改名，旧前端/旧客户端无法对接新后端 → 按项目未发布约定不做兼容壳，部署时数据库重建、前后端同步发布；文档与示例同步清理旧字段名。
- **[管理员无法再看到明文展示加密值]** 展示加密定义在对象详情只返回脱敏值，管理员只能通过“重新填写”覆盖或“清除” → 与参考契约一致，明确为预期安全取舍；字典定义管理的默认值仍明文展示，权限由 `data-dictionary` 控制。
- **[修改规则与页面旧脱敏值不一致]** 加载编辑页后管理员修改了脱敏规则，页面回传的旧脱敏值不再等于新规则脱敏形态，可能被当作新明文校验 → 沿用参考边界，文档与交互提示说明可重新填写；前端不做版本校验。
- **[脱敏值恰好等于真实新明文]** 回写保护可能把真实新明文误判为未修改 → 概率极低且不泄露、不损坏已有值，接受并在规格中明确。
- **[默认值明文仍可能出现在管理接口]** 定义列表/详情按规格仍返回明文默认值，且动态字段 placeholder 必须改为不展示明文默认值 → 通过前端 `buildDefaultHint` 修改与测试/走查覆盖；若需连管理员也隐藏默认值需另立规格。
- **[规则损坏或未注册导致读取失败]** `mask_config` 损坏或宿主移除自定义规则策略后，展示加密定义读取直接报错而非明文 → 符合失败关闭要求；定义保存时已校验，运维需保证自定义规则 Bean 在位。
- **[前后端规则漂移]** 前端仅覆盖内置 USER+TEXT/NUMBER 入口与五种规则校验 → 后端仍为最终校验方，共享 `utils/dictionary.js` 工具并在测试中对照边界；宿主自定义类型/规则的前端入口不在本次范围。

## Migration Plan

1. 更新 `relation/sql/schema.sql` 中 `dict_define` 列定义与名称；无存量数据迁移脚本。
2. 本地与测试环境删除并重建数据库，执行 `scripts/db-init.sh`（测试使用 `MySqlTestSchema` 中央脚本）；`relation/sql/data.sql` 无需新增种子（当前种子不含字典定义）。
3. 后端按模块实现并更新全部调用方、测试与文档；前端同步更新并执行 `npm run build` 提交新静态产物。
4. 发布需后端、数据库初始化与前端静态产物作为同一批次上线，避免旧前端用 `encrypted` 读写新契约。
5. 回滚时前后端与数据库脚本一起回退并重建库；新表没有新增其它业务表，不需要数据迁移回滚。
