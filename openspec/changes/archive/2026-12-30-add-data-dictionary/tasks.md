# Tasks

## 1. 数据库基线与权限种子

- [x] 1.1 在 `relation/sql/schema.sql` 新增 `dict_define`、`dict_value` 两张表（雪花 `BIGINT` 主键、毫秒 `BIGINT` 双时间、`utf8mb4_bin`、无外键、`(type, code)` 与 `(dict_id, target_id)` 唯一键、`(target_id, dict_id)` 索引），其余表不动；验证：本地执行 `bash scripts/db-init.sh --reset --yes` 成功，并用 `SHOW CREATE TABLE` 核对列与唯一键。
- [x] 1.2 在 `relation/sql/data.sql` 末尾追加 `builtin-data-dictionary-v1` 守卫块（不改已有 `builtin-admin-rbac-v1` 块）：按各表保留段下一号写入 `data-dictionary` 功能、账号管理下的 `/accounts/dictionary` 菜单与按操作按钮、`platform-admin`/`hr-admin` 的 `*` 授权与 `permission-admin` 的 `read` 授权、新 `seed_state` 标记；验证：重复执行基础初始化后新种子各表只有一份，且 `audit-admin`、`plugin-admin` 无新授权。

## 2. 数据字典宿主域

- [x] 2.1 新建 `host/identity-hub-dictionary-api` 与 `host/identity-hub-dictionary-impl` 模块，配置聚合 pom、starter 依赖、`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 与包结构（`com.cu.identityhub.host.dictionary` / `.internal`）；验证：`mvn -q -pl :identity-hub-dictionary-api,:identity-hub-dictionary-impl -am -DskipTests package` 通过。
- [x] 2.2 在 `dictionary-api` 定义服务契约、命令/查询/视图/分页模型、值对象、错误定义与异常、`DictionaryValueStrategy` 和 `TextCipher` SPI，保持 api 不依赖 Spring/MyBatis/Jackson 实现；验证：该模块编译通过且后续 ArchUnit 纯度检查无违规。
- [x] 2.3 在 `dictionary-impl` 实现实体、Mapper、Repository 与持久化装配，覆盖定义 CRUD/按类型列表/分页、值按 `(dict_id, target_id)` 原子 upsert、批量读取和按定义/目标删除；验证：新增契约测试（配置 `IDENTITY_HUB_TEST_MYSQL_URL` 时运行）覆盖唯一键覆盖写、级联清理、按目标隔离与默认值不落值表，测试通过。
- [x] 2.4 实现 `DictionaryValueRules`（编码/名称/备注校验、四值类型配置与值校验规范化、选项 JSON 序列化、默认值校验、数值等值比较）并补单元测试，覆盖 `0010.50 -> 10.5`、`-20 <= 100.5`、`100.01 > 100`、`1e3/1,000/+10/NaN` 拒绝、LIST 选项顺序与重复、BOOLEAN 严格值、TEXT 边界；验证：规则测试通过。
- [x] 2.5 实现 `DefaultDictionaryDefinitionService`（列表/分页/新增/修改/删除、不可变字段忽略、默认值加解密、删除前按策略清值）及单元测试，覆盖重复 `(type, code)`、修改语义、收紧限制不回查旧值、默认值随新约束校验、删除级联与失败回滚；验证：定义服务测试通过。
- [x] 2.6 实现 `DefaultDictionaryValueService`（`supportsType`、`replaceValues` 全量替换、`mapValuesByTargets` 默认值兜底、`deleteByTarget`）与 `DefaultDictionaryValueStrategy`，覆盖 `dicts=null` 保持、空映射清空、省略编码删除、空白/等于默认值归一化、四值类型、批量读取、默认值不回写、自定义策略按 `@Order` 优先且默认策略仅支持 `USER/DEPT/ROLE`；验证：值服务与策略测试通过。
- [x] 2.7 实现默认 `AesGcmCipher`、`DictionaryAutoConfiguration` 与 `identity-hub.dictionary.text-cipher-key` 配置（基础 `application.yml` 开发占位值、`application-prod.yml` 环境变量覆盖、空值在加密使用时失败关闭），并补测试覆盖加解密往返、随机 IV、版本前缀、缺失/非法密钥、密文篡改、默认 Bean 回退与自定义 `TextCipher`/自定义策略 Bean 接管；同时更新 `README.md` 配置表（密钥格式、生成方式、仅落库加密说明）；验证：加密与装配测试通过，`mvn -q -pl :identity-hub-dictionary-impl,:identity-hub-starter -am test` 通过，文档中的配置名与实际一致。
- [x] 2.8 为新增模块补 ArchUnit 边界测试并同步现有模块边界断言：api 无 Spring/MyBatis/Entity/Mapper 依赖，impl 不依赖 `user-directory`/`permission` impl，包根与目录对齐，自动配置自注册；验证：相关边界测试随 `mvn -q verify` 通过。

## 3. 业务域接入

- [x] 3.1 用户目录域：`CreateUserCommand`/`UpdateUserCommand` 增加可选 `dicts`，`UserDetail` 增加 `dicts`，`UserSummary`/`UserView` 不变；`DefaultUserManagement` 在现有创建/更新事务内调用字典值替换，详情装配 USER 有效值，归档/恢复不触碰字典值；更新自动配置、构造器与受影响测试，新增测试覆盖创建写值、更新保持/替换、非法值回滚、详情含默认值、列表摘要无 `dicts`、归档/恢复保留值；验证：`mvn -q -pl :identity-hub-user-directory-impl -am test` 通过。
- [x] 3.2 组织域：`CreateDepartmentCommand`/`UpdateDepartmentCommand` 增加可选 `dicts`，`DepartmentDetail` 增加 `dicts`，树节点与扁平列表不变；`DefaultOrganizationManagement` 在现有创建/更新事务内调用字典值替换，详情装配 DEPT 有效值，归档不触碰字典值；更新自动配置与测试，新增测试覆盖创建/更新/回滚、详情默认值、树/列表无 `dicts`、归档保留值与归档失败保留值；验证：`mvn -q -pl :identity-hub-user-directory-impl -am test` 通过。
- [x] 3.3 权限域：`CreateRoleCommand`/`UpdateRoleCommand` 增加可选 `dicts`，新增 `RoleDetailView` 与 `RoleService.getDetail`，`RoleView` 不变；`DefaultRoleService.create/update` 增加事务并在写入后替换 ROLE 值，`delete` 在通过守卫后同一事务内清理 ROLE 值；更新 `PermissionSystemAutoConfiguration`、构造器与测试，新增测试覆盖角色新增/修改/回滚、详情含默认值、列表与用户角色响应无 `dicts`、不同权限系统同 code 角色值隔离、删除清理、引用保护/内置保护失败保留值；验证：`mvn -q -pl :identity-hub-permission-impl -am test` 通过。

## 4. 管理接口、权限与文档

- [x] 4.1 新增 `admin.dictionary` 管理接口与服务（`GET /api/admin/v1/dictionary-definitions` 列表、`GET .../page` 分页、`POST` 新增、`PUT .../{id}` 修改、`DELETE .../{id}` 删除），使用独立 Req/Resp record、`@JsonLongString`、`@AdminFunction(function="data-dictionary", operation=read|create|update|delete)`、写操作 `@Audited`；验证：控制器与服务测试覆盖路径、状态码/业务错误映射、分页默认值与上限、审计和功能标注、请求/响应字段（明文默认值、毫秒时间）。
- [x] 4.2 管理端用户/部门/角色 DTO 与服务：`Create/UpdateUserReq`、`Create/UpdateDepartmentReq`、`Create/UpdateRoleReq` 增加可选 `dicts`，详情响应增加 `dicts`，角色 `GET .../roles/{roleId}` 返回新增 `RoleDetailResp`（角色列表、用户角色接口仍返回不含 `dicts` 的 `RoleResp`）；同步 admin service 映射并扩展管理员控制器测试验证 `dicts` 进出、列表不返回、角色详情返回；验证：`mvn -q -pl :identity-hub-admin-web -am test` 通过。
- [x] 4.3 更新 `README.md` 及相关模块/文档中的功能说明与权限种子说明：`data-dictionary` 功能与 `platform-admin`/`hr-admin` 全量、`permission-admin` 只读、自定义角色需单独授予 `data-dictionary.read` 才能在表单加载定义，以及加密仅落库、页面明文展示的边界；验证：文档与实际种子授权、接口路径、配置项一致，且不包含真实密钥或凭据。

## 5. 管理端前端

- [x] 5.1 新增 `frontend/admin/src/utils/dictionary.js`，迁移四值类型常量与标签、十进制字符串规范化/比较（不经 `Number`）、LIST 选项解析/回退、BOOLEAN 文案、限制与默认值展示、默认值等值判断（NUMBER 规范化比较）和值校验；验证：运行 Node 断言检查 `0010.50 -> 10.5`、`-20 <= 100.5`、`100.01 > 100`、`1e3/1,000/+10` 非法、LIST 标签回退、BOOLEAN 三态。
- [x] 5.2 在 `frontend/admin/src/api.js` 增加字典定义列表/分页/新增/修改/删除函数与角色详情 `getRole(systemId, roleId)` 封装，路径与后端管理接口及 CSRF 机制一致；验证：静态检查调用路径与请求方法，并在后续页面构建中无导入错误。
- [x] 5.3 新增 `frontend/admin/src/views/DataDictionaryPage.vue` 并注册路由 `/accounts/dictionary`（`meta.group='账号管理'`、标题“数据字典”），按最新源页面实现“用户 / 部门 / 角色”三个类型 Tab（默认用户、无全部类型与查询/重置、表格无类型列、工具栏显示当前类型条数与新增入口）、分页（切换 Tab 或每页条数回第一页并保留类型）、定义列表列、新增/编辑弹窗（新增标题与提交类型固定跟随打开弹窗时的当前 Tab 且无类型选择控件、类型专属配置、选项上移/下移/增删、编辑不可变字段只读、默认值条件控件、后端错误保留输入）、删除二次确认与级联提示、按 `data-dictionary` 操作显隐按钮、加载态/空态；验证：`npm run build:admin` 通过并手动核对页面路径、Tab 切换与菜单高亮。
- [x] 5.4 新增 `frontend/admin/src/components/dictionary/DictionaryFields.vue` 并接入 `UserDrawer.vue` 与 `DepartmentDrawer.vue`，实现按 USER/DEPT 加载定义、加载中/失败重试/无定义不渲染、默认值作为提示且等值按未覆盖回填、TEXT/NUMBER/LIST/BOOLEAN 控件与校验、旧 LIST 选项失效标记、完整映射提交、无效阻止保存及加载失败/无定义时省略 `dicts`；验证：`npm run build:admin` 通过并核对用户与部门抽屉的新增/编辑/加载失败/无定义路径。
- [x] 5.5 在 `PermissionSystemDetailPage.vue` 的角色创建/编辑弹窗接入 ROLE 动态字典字段，编辑时先调用 `getRole` 获取含 `dicts` 的角色详情，创建/更新请求仅在定义就绪且有效时携带完整 `dicts`，角色列表继续不携带 `dicts`；验证：`npm run build:admin` 通过并核对角色新增、编辑、加载失败与回滚保护场景。
- [x] 5.6 运行 `npm run build` 重新构建登录/管理/门户三端并提交受影响的静态产物，确认未手改生成文件；验证：构建成功，`apps/identity-hub-sso-impl`、`apps/identity-hub-admin-web`（及如受影响的门户模块）静态目录变更均在预期范围内。

## 6. 全量验证与走查

- [x] 6.1 配置测试用 MySQL 后运行 `mvn -q verify`，确认 Enforcer、ArchUnit、注释/Checkstyle、新增与既有测试全部通过；记录因无 Docker 自动跳过的 Redis/Rabbit 契约测试并不视为通过。验证：命令退出码为 0。
- [x] 6.2 初始化本地开发库并启动应用，使用 `platform-admin` 走查：创建 TEXT/NUMBER/LIST/BOOLEAN 定义（含加密与默认值）、在用户/部门/角色新增与编辑中读写和清空默认值、角色列表无 `dicts` 而详情有、用户/部门归档保留值、删除角色清理值、删除定义清值、无 `data-dictionary.read` 的表单加载失败仍可保存基础资料且保留原值、`permission-admin` 仅只读访问字典页并可编辑外部权限系统角色字段；验证：接口与页面结果符合 `specs/**/spec.md` 场景。
- [x] 6.3 运行 `openspec validate add-data-dictionary --strict` 并检查工作区仅包含本变更预期文件与构建产物，无密钥/测试凭据泄漏、无未跟踪临时文件；验证：校验通过且 diff 范围与任务一致。

## Workflow follow-up

- 实现并验证完成后，按项目流程归档 `add-data-dictionary`，将 delta specs 合并进 `openspec/specs/`。
- 归档后复核主规格中新增的 `data-dictionary` 能力与 `module-structure`、`user-management`、`organization-management`、`permission-system`、`admin-console` 的合并结果。
