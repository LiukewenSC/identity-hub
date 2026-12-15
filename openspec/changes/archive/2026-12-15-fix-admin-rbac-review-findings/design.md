# Design

## Context

被评提交 `87aea7e` 已落地 `@AdminFunction` 判定、失败关闭、内置写保护与动态菜单，但评审发现五处边界未收紧（细节见 proposal.md）。关键既有事实：菜单服务允许 MENU 无功能绑定（`DefaultMenuService` 类型规则）、`replaceRoleGrants` 是整表替换契约且验收脚本依赖其清空语义、拦截器已有"内置目标写操作须持有 platform-admin"的目标-操作者式判定先例（`AdminFunctionInterceptor.assertBuiltinTargetWritable`）、会话同时携带 userId 与 sub（工号）。仓库处于开发期，不保留向后兼容。

## Goals / Non-Goals

**Goals:**

- 分工隔离无静默绕行：菜单树保存不丢授权、非平台管理员不能重置/开关平台持有者凭据、系统应用详情读按系统应用功能判定。
- 实现与已发布规格一致：未绑定菜单失败关闭、路由守卫覆盖初始导航、侧栏与守卫可见性口径统一。
- 顺手消除重复装载与代码重复（L1/L2/L3/L5/L6），不扩大范围。

**Non-Goals:**

- 不改种子授权矩阵：hr-admin 对 `user` 的 `*` 授权保持不变（决策见 D2 备选），不新增菜单节点去表示缺失的 5 个 `read`（由 D1 的保留语义覆盖）。
- 不删除两个规划菜单种子行，仅使其不可见，待对应功能落地时绑定。
- 不做菜单级授权表、不改 `replaceRoleGrants` 的整表替换后端契约、不做增量 diff 接口。
- L4（handler 方法 Javadoc 三件套）不全量清扫：存量控制器均为单行风格、checkstyle 显式放行缺失标签，本变更只记录豁免并保持一致风格，规范对齐另行处理。

## Decisions

### D1 H1 保存保留语义落在前端对话框，不改后端替换契约

对话框打开时已拉取角色既有授权（`listGrants`），保存时在此快照上计算：结果 = 树勾选（全选 + 半选）所表示的操作 ∪ 快照中未被任何节点表示的操作。`*` 快照授权按功能目录展开为操作码后参与上述并集（否则未表示的 `read` 会连同已取消勾选的操作一起被 `*` 复活）；展开后全部操作皆被勾选时可接受枚举形态，不再写回 `*`。无法重新授予的快照项（功能已删除/停用或不在当前目录）不纳入结果，避免整单替换因单个失效项被后端拒绝。后端 `replaceRoleGrants` 保持整表替换（原始授权列表管理与验收脚本依赖此语义）。

备选：后端新增"仅替换已表示范围"的接口——污染通用替换契约且把菜单语义耦合进授权域，否决。仅在种子补齐菜单节点——只能覆盖内置种子，自定义系统同样有损，否决单独采用（但 D1 同时加种子覆盖守护断言防漂移）。

### D2 H2 守卫落在拦截器，按"目标是否持有者 × 操作者是否持有者"判定

在 `AdminFunctionInterceptor` 增加与内置写保护同型的目标-操作者规则：`UserAdminController` 的 `reset-password` 与 `credential-enable` 操作，目标用户为 `platform-admin` 有效持有者而当前操作者不是持有者时拒绝。它复用判定服务主体装载（D6），不进 `UserAdminService`（域层无操作者上下文，注入会话反而破坏分层）。不采用"最后持有者"守卫形状：持有者有两人时重置其中一人仍是接管。种子排除两操作（枚举授权替代 `*`）被否决：HR 为普通用户重置口令是核心流程，且守卫对将来误授 `*` 免疫。`unlock`/`enable` 等其余操作维持现状（最后持有者守卫已覆盖清零风险，解锁不授予凭据知识）。

### D3 M1 只对 read 路径切换系统应用功能

`resolveFunction` 扩展到实例控制器但仅当本次操作为 `read` 时切判 `system-application-access`：写路径保持声明功能，使系统应用的 update/enable/delete/bind-system 仍到达域层 `SYSTEM_PROTECTED` 拒绝，错误语义不变。若全操作切换，`system-application-access` 目录没有 update/enable/bind-system，会对所有人（含平台管理员）产生拦截器层 403，掩盖域层保护。create/list 无 `instanceId` 路径变量，不受影响。

### D4 M2 通用菜单过滤失败关闭未绑定非 DIRECTORY 节点

`filterNode` 在 `functionId == null` 且非 DIRECTORY 时返回不可见（MENU/BUTTON/EXTERNAL 一律）。DIRECTORY 维持"有可见后代才呈现"不变。代价：依赖未绑定页面导航的外部系统在开发期即失去该模型（无兼容承诺）；内置两个规划页不可见，种子行保留待绑定。规格同步：`permission-system` 新增失败关闭要求，`admin-console` 的"无权菜单不出现"场景与占位页要求按此改写（现行场景特意祝福了仅含规划页分组的呈现，与新口径冲突，必须一并修改）。

### D5 M3 权限写入后重跑守卫，不改守卫为异步等待

`AdminApp.checkSession` 在 `setMyPermissions` 后以 `router.replace(route.fullPath)` 重跑守卫（加载失败置空的路径同样重跑，落空状态页）。守卫在 `loaded=true` 时只会放行可见路径或重定向至可见/空状态页，无循环风险。备选"守卫 await 权限 Promise"需在 `permissions.js` 铺设就绪 Promise 并处理回调页时序，侵入面更大，否决。

### D6 L1 新增按用户主键装载主体，拦截器与 D2 共用

`PermissionEvaluationService` 新增 `listSubjectsByUserId(systemId, userId)`，语义镜像 `previewByUserId`：用户不存在/不可用或系统不可用返回空集，否则按工号装载。`AdminFunctionInterceptor.isPlatformAdmin` 改用它（消除一次 `preview` 的三路重复装载），D2 的目标持有者与操作者判定共用同一接口；会话无 userId 时回落既有按 sub 装载（`listSubjects`），保留现有分支语义。直接用 `listSubjects(sub)` 替代判持有者不可行：它要求工号入参，且绕开 userId 主区分支会改变失效关闭语义。

### D7 L2/L3/L5/L6 低优打包方式

- L2：`builtinOrForbidden` 捕获后只记录异常类名（warn），不记消息与请求明细，维持失败关闭 403。
- L3：两选择器控制器共用一个选项投影组件（用户/部门选项查询与映射单点实现，两端 `contains` 随之消除）；菜单树响应映射单点化（建议在 `MenuTreeResp` record 上提供由 `MenuNode` 映射的静态工厂，两处控制器共用）；`PermissionSelectionController` 的 `systemId` 做存在性校验后再返回选项，避免任意路径值静默生效。
- L5：侧栏按"顶层祖先分组"扁平化渲染——递归遍历携带顶层目录，顶层 MENU 自成条目、嵌套 DIRECTORY 的后代归入顶层目录分组；不做递归子菜单（5A 两级视觉与折叠行为不变）。守卫本就扁平展开，修改后两端口径一致。
- L6：`verify_roles.py` 增加期望矩阵断言与非零退出码，JSON 解析失败计为失败项；`verify_replace_grants.py` 恢复授权放入 finally；`seed_test_users.sql` 改 `INSERT IGNORE` 可重跑。

## Risks / Trade-offs

- [H1] `*` 展开后枚举写回，新增目录操作不再自动覆盖——已接受：对话框场景以显式集合为准，原始授权列表仍可维护 `*` 行。
- [H1] 快照中已失效功能（删除/停用）的授权不纳入保存结果，静默丢弃——须在实现时过滤且不扩大到建表外操作；若目录含停用功能项需核对 `functions` 列表口径。
- [H2] 守卫依赖主体装载结果；装载失败方向是空集，目标侧空集会放行后续接口判定、操作者侧空集会拒绝，组合结果仍失败关闭。
- [M2] 通用域的未绑定菜单模型被收紧，外部系统接入方若已依赖将无声失效——开发期接受，变更说明中标注为行为变更。
- [前端] 构建产物入库，遗漏 `npm run build` 会出现源码与产物漂移——任务清单单列构建与产物核对，已有双层守卫测试可辅助发现后端漂移。
