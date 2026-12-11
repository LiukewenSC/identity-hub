# Tasks

## 1. 后端域服务守卫

- [x] 1.1 在 `DefaultApplicationInstanceManagementService` 的 `update()` 与 `setSystemId()` 加载实例后增加系统应用守卫，命中时以 `SYSTEM_APPLICATION_PROTECTED` 拒绝且不落库；普通应用路径不变。验证：域服务单元测试覆盖系统应用编辑与绑定变更被拒、普通应用编辑与绑定可达。
- [x] 1.2 在 `DefaultApplicationInstanceManagementServiceTest` 新增系统应用编辑被拒与绑定变更被拒用例，并确认既有停用、删除被拒用例不变。验证：`mvn -pl :identity-hub-application-impl -am test -Dtest=DefaultApplicationInstanceManagementServiceTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 1.3 同步 `ApplicationInstanceManagementService` 接口注释与 `ApplicationInstanceErrors.SYSTEM_APPLICATION_PROTECTED` 注释，覆盖编辑与绑定变更保护语义。验证：改动模块 `checkstyle:check` 通过。

## 2. 管理端 API 层同步

- [x] 2.1 在测试替身 `ApplicationAdminTestFixture.InMemoryApplicationInstanceManagementService` 的 `update()` 与 `setSystemId()` 镜像域服务守卫，避免控制器测试假通过。验证：替身与真实域服务行为一致（同一系统应用 ID 的编辑、绑定请求均被拒）。
- [x] 2.2 扩展 `ApplicationPluginInstanceAdminControllerTest` 系统应用保护用例：编辑与绑定系统应用返回 `SYSTEM_APPLICATION_PROTECTED` 且实例保持不变，普通应用编辑与绑定仍成功。验证：`mvn -pl :identity-hub-admin-web -am test -Dtest=ApplicationPluginInstanceAdminControllerTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。

## 3. 前端实例管理页

- [x] 3.1 在 `ApplicationInstancesPage.vue` 声明系统应用标识集合并对列表数据过滤后渲染（表格与空状态均以过滤后数据为准，空状态文案覆盖“尚无普通应用”情形），系统应用授权页不改。验证：页面只显示普通应用行，系统应用无编辑、停用、删除入口。
- [x] 3.2 在 `frontend/` 执行 `npm run build` 重新生成并提交管理端静态产物，确认产物变化仅限管理端构建输出且页面包含过滤逻辑。验证：构建成功，`apps/identity-hub-admin-web` 静态资源出现更新。

## 4. 集成验证

- [x] 4.1 运行受影响模块的定向测试与注释校验（应用域 impl、应用 api、管理端 web）。验证：全部通过，无新增警告性失败。
- [x] 4.2 手工核对三页行为：实例管理页不显示系统应用；系统应用授权页仍显示管理端与用户端并可维护准入角色；普通应用的编辑、启停、删除、绑定可用。验证：逐页观察结果与 delta spec 场景一致。
- [x] 4.3 执行 `openspec validate hide-system-apps-from-instance-page --strict`。验证：校验通过。

## 5. 后端列表过滤修订

- [x] 5.1 管理端列表服务 `listInstances()` 在映射前按 `SystemApplicationConstant.isSystem` 排除系统应用（域服务全量列表语义不变），并扩展控制器测试：列表只返回普通应用（含已禁用普通应用）、系统应用详情仍可读。验证：`mvn -pl :identity-hub-admin-web -am test -Dtest=ApplicationPluginInstanceAdminControllerTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.2 前端适配：实例管理页移除 3.1 的纯前端过滤、恢复直接绑定接口数据；系统应用授权页改按管理端、用户端标识逐个读取详情拼装系统应用行（部分失败只展示成功读取的行），不再从普通管理列表取系统应用。验证：两页源码不再以列表数据承担系统应用过滤，系统应用授权页的准入行操作入口保留。
- [x] 5.3 重新执行 `npm run build` 更新管理端静态产物，并重跑受影响模块定向测试、Checkstyle 与 `openspec validate hide-system-apps-from-instance-page --strict`。验证：全部通过，最终产物变化限于管理端。

## 6. 双列表接口修订

- [x] 6.1 后端写成两个列表接口：普通列表接口排除系统应用（5.1 已实现），新增系统应用专用列表接口只返回系统应用；两个接口在管理端 Service 层共用过滤与映射逻辑。验证：控制器测试断言普通列表不含系统应用、专用列表只含管理端与用户端系统应用，`ApplicationPluginInstanceAdminControllerTest` 通过。
- [x] 6.2 前端适配：`api.js` 新增系统应用列表调用，系统应用授权页恢复单次列表调用改用该接口（移除 5.2 的逐个详情读取），实例管理页与应用授权页继续走普通列表接口。验证：系统应用授权页源码不再逐个读取详情，普通列表调用方不变。
- [x] 6.3 重新执行 `npm run build` 更新管理端静态产物，并重跑受影响模块定向测试、Checkstyle 与 `openspec validate hide-system-apps-from-instance-page --strict`。验证：全部通过，最终产物变化限于管理端。

## Workflow follow-up

- 实现与验证完成并经评审后，归档本变更并将 delta 同步至主规格。
