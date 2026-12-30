# Tasks

## 1. 数据库与契约

- [x] 1.1 更新 `relation/sql/schema.sql` 的 `dict_define`：`encrypted` 改名为 `storage_encrypted`，新增 `display_encrypted TINYINT NOT NULL DEFAULT 0` 与 `mask_config TEXT NULL`；执行 `rg -n "storage_encrypted|display_encrypted|mask_config|dict_define" relation/sql/schema.sql` 确认列定义与注释完整且仍符合数据库基线（雪花主键、无外键、`utf8mb4_bin`）。
- [x] 1.2 在 `identity-hub-dictionary-api` 新增 `DictionaryMaskConfig`、`DictionaryTypeStrategy`、`DictionaryMaskStrategy`，扩展 `DictionaryDefinitionView`、`CreateDictionaryDefinitionCommand`、`UpdateDictionaryDefinitionCommand` 与 `DictionaryValueService.replaceValuesOnUpdate` 契约，并补充 `DictionaryErrors` 展示配置/脱敏失败错误定义；运行 `mvn -pl :identity-hub-dictionary-api -am test-compile` 确认无 Spring/MyBatis/Jackson 依赖且编译通过。
- [x] 1.3 扩展 `DictionaryArchitectureTest`（或补充契约测试）确认新 SPI 位于 api 且不依赖 internal/持久化类型；运行 `mvn -pl :identity-hub-dictionary-impl -am test -Dtest=DictionaryArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。

## 2. 字典域持久化与策略实现

- [x] 2.1 更新 `DictDefineEntity`、`DictionaryDefinitionCreate`、`DictionaryDefinitionUpdate`、`MybatisDictionaryRepository`、持久化 Mapper/记录与 `maskConfig` JSON 编解码，完成列读写与规范化规则对象的映射；运行 `DictionaryRepositoryContractTest` 与 `InMemoryDictionaryRepository` 相关单测，确认新列读写、展示配置为 null/JSON 读回及旧方法参数全部适配。
- [x] 2.2 实现五种内置脱敏规则策略（PHONE/EMAIL/NAME/ID_CARD/CUSTOM）、字典类型策略（USER 仅 TEXT/NUMBER 允许展示加密；DEPT/ROLE 拒绝；兜底策略失败关闭）及策略解析组件（`@Order` 优先、未注册规则拒绝、损坏配置失败关闭）；新增/更新对应单测覆盖五条规则边界、CUSTOM prefix/suffix、非 CUSTOM 携带保留位数拒绝、类型允许范围与自定义策略扩展，并运行 `mvn -pl :identity-hub-dictionary-impl -am test -Dtest='*Mask*Test,*Type*Test,DictionaryAutoConfigurationTest' -Dsurefire.failIfNoSpecifiedTests=false`。
- [x] 2.3 更新 `DefaultDictionaryDefinitionService`：创建/修改校验并持久化 `storageEncrypted`、`displayEncrypted`、`maskConfig`，实现修改时 `displayEncrypted/maskConfig` 的 `null` 保持、关闭归一化为 null、默认值仅受存储加密控制、定义响应默认值保持明文与不回写值；补充/更新 `DefaultDictionaryDefinitionServiceTest` 覆盖合法/非法配置、关闭清空、两类加密独立组合与默认值明文，并运行该测试通过。
- [x] 2.4 更新 `DefaultDictionaryValueService`：普通读取在存储解密与默认值兜底后执行展示脱敏；实现 `replaceValuesOnUpdate` 的脱敏回写保护（先读已有值、保留集合、跳过校验与删除、空白清除、新增路径不保护）；补充/更新 `DefaultDictionaryValueServiceTest` 覆盖已存值/默认值脱敏、存储+展示叠加、失败关闭、NUMBER 脱敏回写、脱敏回写默认值不落显式值、新明文保存与空白清除，并运行该测试通过。
- [x] 2.5 更新 `DictionaryAutoConfiguration` 注册内置脱敏规则、类型策略、解析组件并构造新的定义/值服务；更新 `DictionaryAutoConfigurationTest` 验证默认装配、自定义 `DictionaryMaskStrategy`/`DictionaryTypeStrategy` 覆盖与缺失/非法配置失败关闭，并运行该测试通过。
- [x] 2.6 更新字典相关文档（`README.md`、`docs/开发与运维参考.md`、`docs/统一加密服务.md` 等）中的字段名、展示加密适用范围、默认值明文与失败关闭说明；执行 `rg -n "encrypted=true|字段级隐藏|始终明文|不做脱敏" README.md docs host/identity-hub-crypto-impl/README.md` 确认无与新契约矛盾的旧口径残留（historical archive 除外）。

## 3. 管理端接口与业务域接入

- [x] 3.1 更新 `identity-hub-admin-web` 字典 DTO（`CreateDictionaryDefinitionReq`、`UpdateDictionaryDefinitionReq`、`DictionaryDefinitionItemResp`、`DictionaryDefinitionDetailResp`）与 `DictionaryDefinitionAdminService` 字段映射，改用 `storageEncrypted` 并传递 `displayEncrypted`/`maskConfig`；更新 `DictionaryDefinitionAdminControllerTest` 覆盖新请求/响应字段、展示配置校验失败与默认值明文，并运行 `mvn -pl :identity-hub-admin-web -am test -Dtest=DictionaryDefinitionAdminControllerTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 3.2 更新用户、部门、角色领域更新路径调用 `replaceValuesOnUpdate`，新增路径继续调用 `replaceValues`；同步 `host/identity-hub-test-support` 中 `InMemoryDictionaryValueService`/`NoopDictionaryValueService` 与 mock/stub；补充用户详情展示脱敏、修改用户脱敏回写、创建用户不启用回写保护的测试，并运行 `DefaultUserManagementTest`、`DomainDictionaryIntegrationTest`、`DefaultRoleServiceDictionaryTest` 通过（`DataDictionaryFlowTest` 在步骤 5 统一运行）。
- [x] 3.3 更新 `DataDictionaryFlowTest` 与需要的集成 fixture：创建展示加密定义后验证普通读取脱敏、存储加密值落库密文、修改用户提交脱敏值保持原值、重新填写/清除生效及定义删除清理；在具备 MySQL 测试环境时运行该测试通过。

## 4. 前端管理端

- [x] 4.1 在 `frontend/admin/src/utils/dictionary.js` 增加脱敏规则常量/标签、`isDisplayEncryptionAllowed`、`normalizeMaskConfig`、`validateMaskConfig`、`formatMaskConfig`，并调整 `buildDefaultHint` 对展示加密定义隐藏明文默认值；对照后端规则检查 CUSTOM 非负整数与和大于 0、非 CUSTOM 不带 prefix/suffix。
- [x] 4.2 更新 `frontend/admin/src/views/DataDictionaryPage.vue`：列表拆为“存储加密 / 展示加密”两列；新增/编辑弹窗改用 `storageEncrypted`，按 USER + TEXT/NUMBER 条件渲染展示加密开关与规则编辑器，支持 CUSTOM、关闭清空、未知自定义规则保留、必填与非法校验，提交载荷不包含不可变字段；按规格手动检查或通过 `npm run build` 静态编译验证模板/脚本无错误。
- [x] 4.3 更新 `frontend/admin/src/components/dictionary/DictionaryFields.vue`：实现展示加密字段的 `echo`/`editing`/`cleared` 状态机（只读脱敏值、重新填写、清除、撤销/取消修改、回显跳过校验、`dicts` 全量映射、空白清除），保证新增与无有效值字段走普通明文输入、placeholder 不泄露明文默认值；与现有用户/部门/角色表单的 `status-change`/`validity-change`/提交保护兼容。
- [x] 4.4 执行 `cd frontend && npm run build` 生成并提交三端最新静态产物；核对 `apps/identity-hub-admin-web/src/main/resources/static/frontend/admin` 等产物更新，并按规格人工走查字典定义页与用户抽屉的展示加密配置、脱敏回填、重新填写、清除、撤销和默认值占位场景。

## 5. 集成验证

- [x] 5.1 运行 `mvn -q verify`（配置好 `IDENTITY_HUB_TEST_MYSQL_URL` 等测试环境变量），确认 Enforcer、ArchUnit、注释校验、单测与集成测试全部通过；记录因本地缺少 Docker/MySQL 未能执行的契约测试或跳过项，不将跳过视为通过。
- [x] 5.2 全仓检查旧字段名与旧语义残留：运行 `rg -n '"encrypted"|\\.encrypted\\(|getEncrypted\\(|setEncrypted\\(|isEncrypted\\(' host apps frontend/admin/src` 与 `rg -n "encrypted=true|接口与页面始终明文|不做掩码" README.md docs`，确认当前源码与文档中不再存在需要迁移的旧契约（历史 archive 与归档前主规格除外，主规格由归档步骤同步）。

## Workflow follow-up

- 归档变更：实现与验证完成后运行 `openspec archive sync-dictionary-display-encryption`，把三份规格增量同步到 `openspec/specs/data-dictionary/spec.md`、`admin-console/spec.md`、`user-management/spec.md`。
- 归档后复查规格与文档口径一致，并在变更记录中说明前端静态产物已随构建提交。
