# Tasks

## 1. 模块骨架与管理端代码搬迁

- [x] 1.1 在父 `pom.xml` 注册 `admin-web`、`portal-web`、`identity-hub-starter` 三模块并创建空模块骨架（`portal-web` 本组仅占位包结构）；验证：`mvn -q -pl admin-web,portal-web,identity-hub-starter -am verify -DskipTests` 构建通过
- [x] 1.2 将 `sso-server` 的 `admin/**` 代码与对应测试整体迁入 `admin-web`（包名不变），`admin-web` 声明对 `sso-server` 及所用库模块（user-directory、permission-system、notification 等）的编译依赖；验证：`mvn -pl admin-web test` 通过且 `sso-server` 源码不再包含 `admin` 包
- [x] 1.3 迁移架构测试中涉及 `admin` 包的规则到 `admin-web` 并更新模块边界断言（`sso-server` 不得依赖 `*-web`）；验证：`mvn -q verify -Dtest=ArchitectureTest`（以实际架构测试类名为准）通过
- [x] 1.4 将管理端前端构建输出（`vite.admin.config.js` 的 `outDir`）改指向 `admin-web/src/main/resources/static/frontend/admin`，删除 `sso-server` 下的 `static/frontend/admin` 旧产物；验证：`npm run build:admin` 后新目录出现构建产物且旧目录无残留

## 2. Starter 装配与配置收口

- [x] 2.1 在 `identity-hub-starter` 落地启动类 `IdentityHubStarterApp`（包 `com.cu.sso.server`），依赖 `admin-web` 与 `portal-web`，迁入 spring-boot 打包插件；删除 `sso-server` 的 `IdentityHubServerApp` 与打包插件；验证：`mvn -pl identity-hub-starter -am package` 生成可执行 jar，`sso-server` 为普通 jar
- [x] 2.2 将完整 `application.yml`/`application-prod.yml` 移入 starter 主资源，`sso-server` 主资源删除配置文件；为 `sso-server`/`admin-web`/`portal-web` 在 `src/test/resources` 补测试配置、为需要全上下文的测试在 `src/test` 补测试启动类；验证：`mvn -q verify` 中三模块测试全绿，`grep -r "SpringBootApplication" sso-server/src/main admin-web/src/main portal-web/src/main` 无命中（starter 除外）
- [x] 2.3 新增 starter 装配冒烟测试：断言核心登录端点、管理端点、门户端点同进程可加载且无重复 Bean；验证：`mvn -pl identity-hub-starter test` 通过

## 3. 默认应用机制删除与系统应用种子

- [x] 3.1 从 `schema.sql` 删除 `is_default` 列及生成列；`data.sql` 删除全部 `is_default` 写入、删除现有演示应用种子全部五条（10001–10005），新增管理端（10001）、用户端（10002）两个 OIDC 系统应用种子（新 `seed_state` 键 `internal-applications-v1`，id 90006），`data.sql` 不写 DELETE 清理语句；同步改造依赖演示种子的测试（`ApplicationSeedTest` 断言种子仅含两系统应用，`MybatisApplicationPluginInstanceRepositoryTest`、`RepositoryApplicationRegistryTest`、`ApplicationPluginIntegrationTest` 改自建夹具行）；验证：全新库初始化后应用实例恰为两系统应用，重复启动不产生重复行，上述测试通过
- [x] 3.2 删除宿主默认应用代码：实体字段、仓储 `findDefault`、设置默认的管理端接口与前端调用、`LoginDataController` 默认应用信息、登录前端无上下文建态分支；同步更新/删除引用这些 API 的测试；验证：`grep -rn "is_default\|findDefault\|setDefault\|defaultApplication" --include="*.java" --include="*.js" --include="*.vue"`（不含存量库文件）无命中，`mvn -q verify` 通过
- [x] 3.3 在应用实例管理服务中对系统应用实例集合（`identity-hub-admin`、`identity-hub-portal` 常量收敛于核心）拒绝停用与删除，并补单元测试；验证：`ApplicationPluginInstanceAdminServiceTest` 覆盖系统实例启停/删除被拒、普通实例不受影响
- [x] 3.4 登录态无授权上下文收紧：`initLoginState` 删除默认应用回退分支，无 `spCode`/无授权上下文明确失败；补登录服务测试断言直接建态被拒；验证：相关登录集成测试通过

## 4. 内部应用登录共享客户端与管理端切换

- [x] 4.1 在 `sso-server` 落地共享登录客户端：按系统应用实例读客户端配置、回环调用 token 端点换码、经 JWKS 验签 `id_token` 并校验 `iss`/`aud`/`exp`/`nonce`、按端读写登录会话缓存；新增错误码 `ADMIN_SESSION_REQUIRED`；验证：`InternalAppLoginClientTest` 覆盖成功换码、state 不匹配、nonce 不匹配、过期、签名失败五种情形
- [x] 4.2 在 `admin-web` 新增管理会话过滤器与 `/api/admin/v1/auth/exchange|me|logout` 端点，替换并删除 `AdminTokenFilter`、删除 `AppProperties.adminToken` 与配置项；更新过滤器测试（原 `AdminTokenFilterTest` 改为会话过滤器测试）；验证：`mvn -pl admin-web test` 通过，`grep -rn "X-Admin-Token\|adminToken" sso-server/src/main admin-web/src/main` 无命中
- [x] 4.3 在 `CsrfFilter` 删除 `/api/admin/**` 豁免并为两端 exchange 端点加豁免；验证：`CsrfFilter` 相关测试覆盖管理写请求未带 CSRF 被拒、exchange 可达
- [x] 4.4 管理端前端切换：删除 `AdminAuthGate` 与令牌读写，`api.js` 改会话 Cookie + CSRF 参数拦截，新增 `#/oidc/callback` 回调页与登录前页面保存/恢复，401 由壳层统一跳登录，顶栏显示操作人；验证：手工冒烟未登录深链进入 -> 经密码认证源登录 -> 恢复原页面，退出后业务页不可见，`npm run build:admin` 成功

## 5. 用户端门户落地

- [x] 5.1 在 `portal-web` 落地门户端点：会话过滤器、`/api/portal/v1/auth/exchange|me|logout`、`/api/portal/v1/applications`（排除系统应用自身、只含已启用实例的名称与插件类型）；验证：`PortalApplicationListTest` 覆盖列表排除系统实例与未登录 401
- [x] 5.2 新增 `frontend/portal` 前端（`vite.portal.config.js`、应用列表页、个人信息占位页、当前用户展示、OIDC 回调页），构建输出指向 `portal-web` 资源；验证：`npm run build` 全量构建成功，中间产物出现在 `portal-web` 资源目录
- [x] 5.3 门户登录冒烟：未登录进入门户 -> 经现有密码认证源登录（不依赖 OIDC/SAML 认证源环境）-> 显示当前用户与应用列表 -> 打开个人信息占位页无可编辑表单；验证：按本条目手工执行并记录结果，列表接口测试同时通过

## 6. 登录页收口、认证源接缝与演示页删除

- [x] 6.1 登录页无 `loginStateId` 时展示"请从应用进入"提示且不调用建态接口；删除演示 SP 路由与组件（`SpHome`/`SpCallback`）及静态 `sp/` 页面，更新根 `static/index.html` 的令牌相关说明；验证：`grep -rn "SpHome\|SpCallback" frontend/src` 无命中，直接打开登录页无认证源列表
- [x] 6.2 抽出登录页认证源过滤纯函数（入参为登录态应用实例 ID，本期恒放行全部已启用第一步认证源），补单元测试断言管理端与用户端登录态均返回全量已启用源；验证：登录服务相关测试通过且行为与改造前一致
- [x] 6.3 更新 `README.md` 与 `docs/` 中令牌、默认应用、演示页、启动命令（改为 starter）的描述；验证：`grep -rn "X-Admin-Token\|IDENTITY_HUB_ADMIN_TOKEN\|设为默认" README.md docs` 无残留（历史归档变更除外）

## 7. 全量验证

- [x] 7.1 全量构建校验：`mvn -q verify` 与前端 `npm run build` 全绿；验证：命令退出码 0 且无 checkstyle 违规
- [x] 7.2 集成冒烟清单：管理端深链登录恢复（密码认证源）、门户登录与列表、两端会话互不影响（一端登出另一端保持）、直接打开登录页被拒、停用系统应用被拒、开发库已重建且 10001/10002 两系统种子存在、演示种子删除后协议集成测试以自建夹具闭环通过；验证：逐项手工执行通过并记录结果

## 8. 登出修复（登录后点击退出无效）

- [x] 8.1 两端登出同时终止 IdP 会话且前端不再自动重新登录：后端撤销本端会话后调用宿主 `LoginService.logout`，前端登出后回到根首页；验证：`AdminAuthControllerLogoutTest` 与 `PortalAuthControllerLogoutTest` 通过
- [x] 8.2 浏览器复验：管理端登录后点击退出应离开管理端回到根首页，再次进入管理端须在登录页重新认证（不再被 IdP 会话静默带回）；验证：内置浏览器实测通过并记录结果
