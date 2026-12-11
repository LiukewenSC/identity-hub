# Tasks

## 1. 平台管理员保护收拢（permission-impl）

- [x] 1.1 新增 `PlatformAdminProtection` 守卫类集中平台管理员规则（删/禁保护、最后持有者计数与断言），`DefaultRoleService` 的 setEnabled/delete/replaceUserRoles/isLastPlatformAdminHolder 委托之，行为不变；验证：既有平台管理员守卫单测全过

## 2. 管理端准入角色集合（application 域 + 判定 + 种子）

- [x] 2.1 授予服务：管理端应用放开 ROLE-only 行（系统恒内置）、删最后一行拒绝、用户端维持拒绝；验证：单测覆盖四路径（ROLE 成功、非 ROLE 拒绝、删最后一行拒绝、用户端拒绝）
- [x] 2.2 判定服务：管理端分支改判 ROLE 行集合命中任一即放行；验证：单测覆盖默认 platform-admin、自定义角色行、集合外角色拒绝、无行失败关闭
- [x] 2.3 `data.sql` 预置管理端默认 ROLE 准入行种子（新 seed_state 守卫）；验证：集成测试 schema 启动后行存在且重复启动不重复

## 3. 系统应用授权页

- [x] 3.1 新增菜单与路由（授权管理下、应用授权下方）、页面只列两系统应用：管理端行管准入角色（列表/新增 ROLE-only/删除），用户端行只读规则说明；共享选择器增加 ROLE-only 模式；验证：`frontend/admin` 构建通过
- [x] 3.2 构建产物同步 admin-web 静态资源；验证：浏览器三页签（管理端/用户端渲染）可见且零控制台错误

## 4. 验收与归档

- [x] 4.1 相关模块测试与 `mvn -q verify` 通过；浏览器验收：新增内置角色并加入准入集合 → 该角色用户登录管理端成功 → 移出集合后被拒；删最后一行被拒提示；平台管理员默认路径不变
- [x] 4.2 归档变更并同步主规格，提交后合并本地 master 并推送远程
