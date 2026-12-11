# Tasks

## 1. 数据基线与种子

- [x] 1.1 核定 `schema.sql` 中 authz 种子已用 ID（系统行 70001 等），选定 `platform-admin` 角色与种子用户角色关系及 `seed_state` 守卫键的未占用保留区段 ID；验证：`grep` 已用 ID 清单无冲突
- [x] 1.2 `schema.sql` 新增 `application_access_grant` 表（五列：id、应用实例标识、subject、毫秒时间；无外键、无系统列、`application_plugin_instance_id + subject` 唯一）；验证：脚本可重复执行且 `openspec validate` 通过
- [x] 1.3 `data.sql` 新增 `platform-admin` 角色与 id=30001 种子用户的角色关系种子（`INSERT IGNORE` + `seed_state` 守卫）；验证：全新库启动两次后角色与关系各一行，移除种子关系后重启不复活（集成测试断言）
- [x] 1.4 主体格式翻转的存量处理：确认开发库 `authz_function_grant` 旧格式行随删库重建清除（不写迁移脚本，种子无授权行）；验证：重建后集成测试夹具全部使用新格式且无旧格式残留断言通过

## 2. 应用域准入服务

- [x] 2.1 `identity-hub-application-api` 新增准入契约：授予/列表/删除命令与视图、判定服务端口、`APP_ACCESS_DENIED` 错误定义；验证：ArchUnit 模块边界测试通过（仅依赖 core 与 permission-api/user-directory-api）
- [x] 2.2 `identity-hub-application-impl` 实现准入行 Entity/Mapper/仓储与授予校验：服务端按 userId/deptId/roleId 解析稳定 code 拼表达式、校验存在性与可用性、角色型校验其系统等于应用绑定系统、重复拒绝；验证：单元/仓储测试覆盖未知工号、归档部门、未绑定加角色、跨系统角色、重复行场景
- [x] 2.3 实现判定服务：用户/部门型比对目录事实（直属与祖先部门），角色型经 `PermissionEvaluationService.listSubjects` 比对（系统禁用天然不命中），系统应用特判（admin 走 `findBuiltin()` 的 platform-admin、portal 任意已认证），零行与无命中失败关闭；验证：单测覆盖五型命中/不命中、零行、禁用系统、归档用户、系统管理员不豁免场景
- [x] 2.4 应用管理服务的绑定变更（更新与独立 set-system 操作）增加守卫：存在角色型准入行时拒绝换绑/解绑；验证：管理端控制器测试覆盖拒绝与清除成功（无角色型行）两场景
- [x] 2.5 应用删除联动清理：删除普通应用同事务删除其全部准入行，并对外暴露按（系统 id、角色 code）查准入引用的端口供角色删除守卫（见 3.4）；验证：删除后准入行计数为零且重启不复活、引用查询命中/未命中用例通过

## 3. platform-admin 角色保护（权限域）

- [x] 3.1 权限域强制：`platform-admin` 角色的删除与禁用被拒绝；验证：服务测试覆盖删/禁被拒且角色保持启用（code 不可改由既有规则覆盖）
- [x] 3.2 有效持有者计数（仅计启用/未锁/未归档用户与启用角色的真实关系）与用户角色整体更新守卫：移除最后一个持有者整单拒绝，事务内完成（并发撤不同持有者亦不得归零）；验证：服务测试覆盖最后一人被拒、两名时撤一放行、并发双撤仅一成功
- [x] 3.3 用户管理编排层守卫：归档/锁定/禁用用户前经权限 API 计数校验，命中最后一个持有者则拒绝且状态不变；验证：控制器/服务测试覆盖三路径被拒与非持有者放行
- [x] 3.4 角色删除守卫扩展：删除角色除功能授权引用外增查应用准入引用（2.5 端口），被任一引用时拒绝；验证：服务测试覆盖准入引用下删除被拒、两类引用皆无时删除成功
- [x] 3.5 主体表达式格式翻转（权限域）：`PermissionSubject.value()`、`PermissionSubjectCodec.parse/format`、`loadSubjects` 拼装改为类型打头（USER/DEPT/RELATIONDEPT 只带自身 code 不带系统段；ROLE/DEPT_ROLE 系统:角色相邻成对；`PermissionSubject.systemCode` 仅角色型有值），同步翻转 permission-impl 与 admin-web 测试固件全部旧字面量，并翻转手工拼串点位（`DefaultGrantService` 角色主体拼装、`DefaultRoleService` 删除守卫拼串、`MybatisAuthzRepository` 按主体查询拼串）；验证：`PermissionSubjectCodecTest` 覆盖五型按标识分派解析与 `format(parse(x))==x` 往返、旧格式与 USER 三段伪系统段被拒、系统段位置按型断言（ROLE 第2段/DEPT_ROLE 第3段），`DefaultPermissionEvaluationServiceTest` 新格式断言全过，删除守卫改为解析后结构比对，`grep` 旧格式（`hr:ROLE:` 等系统打头字面量，含手工拼串与 docs）无残留（归档变更除外）

## 4. SSO 签发拦截与登录页终态

- [x] 4.1 `ApplicationAuthorizationService` 快速路径在调用 `finishAuthorization`/CAS 之前接入准入判定，拒绝抛 `APP_ACCESS_DENIED` 且不改登录态终态；验证：`ApplicationAuthorizeControllerTest` 扩展覆盖无准入快速路径拒绝与有权放行
- [x] 4.2 `LoginServiceImpl.fetchResult` 在插件签发前接入同一判定；验证：登录完成链路集成测试覆盖认证后无命中被拒（无授权码、无回调重定向）与命中放行
- [x] 4.3 登录前端（`frontend/` 登录页）把 `APP_ACCESS_DENIED` 渲染为终态文案（无此应用访问权限、联系管理员）且不自动重试；验证：前端构建通过并在浏览器中拒绝场景可见终态（见第 7 组）

## 5. 管理端准入维护接口与应用授权页

- [x] 5.1 admin-web 新增准入行接口（列表/新增/删除，Req 用结构化选择字段，Resp 返回类型/表达式/展示名），错误走统一 `ApiResult`；验证：控制器测试覆盖增删查、未绑定加角色被拒、重复被拒、对系统应用写准入被拒
- [x] 5.2 前端抽取主体选择建构为共享组件（权限系统详情页与应用授权页共用），实装 `/authorization/apps`：应用选择、准入行维护、未绑定时角色选项禁用提示、绑定状态展示；菜单项转 ready；验证：`frontend/admin` 构建通过且页面路由可达
- [x] 5.3 主页构建产物同步到 admin-web 静态资源并在浏览器走通配准入全流程；验证：内置浏览器操作（见第 7 组）无控制台错误、保存回显正确
- [x] 5.4 前端主体格式翻转：`PermissionSystemDetailPage` 建构表达式改为类型打头（系统段插到类型后）、类型解析 `split(':')[1]` 改为 `[0]`，与共享选择器一并完成；验证：前端构建通过，权限页授权列表类型筛选与预览主体展示正确（浏览器见第 7 组）

## 6. 门户列表过滤

- [x] 6.1 门户应用服务接收当前会话用户，按应用分组批量判定（目录事实一次、每系统一次主体装载）后过滤列表，接口行为不变；验证：服务测试覆盖有权可见、无权隐藏、系统应用不出现、零命中空列表
- [x] 6.2 门户前端空状态文案改为“暂无可访问的应用，请联系管理员授权”；验证：`frontend/portal` 构建通过，浏览器中零授权用户看到新文案

## 7. 集成与浏览器验收

- [x] 7.1 受影响模块全量校验：`mvn -q verify`（含注释校验与 ArchUnit）；验证：构建成功、既有登录/应用授权/权限测试无回归
- [x] 7.2 内置浏览器端到端验收：种子管理员登录管理端 → 给测试用户按角色、按上级部门（RELATIONDEPT）各授一应用 → 门户以测试用户登录仅见被授权应用 → 无权直连 authorize 被拒且登录页终态 → 撤权后立即不可见 → 禁用绑定系统后角色型准入失效而用户型仍可进 → 普通已认证用户进入管理端被拒而门户可进；验证：逐项截图/操作记录与预期一致，无伪造数据

## Workflow follow-up

- 验收完成后归档本变更（`openspec archive add-application-access-authorization`）并由用户确认是否另行立项管理端功能级判定（路线乙）。
