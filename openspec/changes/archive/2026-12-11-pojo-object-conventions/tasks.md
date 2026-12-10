# Tasks

## 1. 第一期：规范文档定版

- [x] 1.1 重写 `conventions/持久化对象规范.md`：定版 PO=`*Entity` 功能级 `entity` 包、DAO=`*Mapper`、HTTP `*Req`/`*Resp` 家族、业务 BO 伞（Command/Query/Result/Bo）、形状/语义名豁免、SPI 词汇族与协议豁免、`seed_state` 豁免及 Resp 敏感字段规则，并同步更新 `AGENTS.md` 对象分层摘要；验证：文档中无 `*Dto/*Summary/*Detail/*View/*Page` 作为 DTO 通用后缀的旧表述，`grep` 本次定版后缀族均有定义
- [x] 1.2 在 `openspec/specs/pojo-object-conventions/` 归档前先保留本变更 spec 为唯一依据，核对 `database-baseline`（seed_state 初始化用途）与 `api-error-handling`（协议端点不变）无需求变更；验证：`openspec validate pojo-object-conventions` 通过且 proposal 的 Modified Capabilities 为空与两 spec 现行需求不冲突

## 2. 第一期：宿主 Req 收口与登录 Resp record 化

- [x] 2.1 将 `sso-server` admin 各功能 dto 的 `*Request` 全部改名为 `*Req`（含 `Credential` 等无后缀嵌套/请求类），同步 Controller、Service 与测试引用；验证：`mvn -pl sso-server test` 通过且 admin 包中无宿主 `*Request` 类型残留（`grep *Request.java` 于 admin dto 为空）
- [x] 2.2 将 login/authentication api 的 `*Response` 可变 bean 改为 `*Resp` record 并保持组件名与 `@JsonLongString` 不变，`AuthInfoDto` 改为 dto 包的 `AuthInfoResp` record，service 包 `FetchResultResponse/LogoutResponse` 迁入 dto 包改 `*Resp`，`FinishAuthResult` 改为经 Resp 映射返回，`SystemNotificationRequest/UserNotificationRequest` 改为 `*Command` 业务命名；验证：登录与认证相关测试通过、关键接口 JSON 快照与改造前一致（列表、详情、开始/完成认证、登出）
- [x] 2.3 为 2.1–2.2 的接口保留字段级断言（雪花 ID 字符串、时间戳数字、未知字段与空值入参行为）；验证：`mvn -pl sso-server test -Dtest=*Architecture*,*Login*,*Authenticate*`（以实际测试类名为准）通过且敏感字段（密码/哈希/验证码）不出现在 Resp JSON 的断言覆盖创建用户与插件配置详情接口

## 3. 第一期：库类型退出 HTTP 签名（Resp 家族收口）

- [x] 3.1 在 `admin/user` 与 `admin/department` 新建宿主 Resp/Req 家族（`UserDetailResp`、`UserSummaryResp`、`UserPageResp` 及部门对应类型），映射置于既有 AdminService 边界，Controller 不再返回 `user-directory` 的 `UserDetail/UserPage`；验证：`sso-server` 编译与用户/部门管理测试通过，Controller 签名 grep 无库读模型类型且 JSON 字段与改造前一致
- [x] 3.2 在 `admin/permission` 新建全部 Req 与 Resp 家族（PermissionSystem/Role/Function/Grant/Menu/MenuTree/PermissionPreview 的 Req 与对应 Resp），Controller 接收 `*Req`、服务层转库 `*Command` 并把库 `*View/MenuNode/PermissionPreview` 映射为 Resp；验证：权限管理接口测试通过，Controller 签名无 `*View/*Command`，菜单树与预览接口 JSON 结构不变
- [x] 3.3 核对 application/authentication/notification 管理面的 Detail/Summary/View 旧返回是否已在 2.x 归入 Resp 家族，未归入者补齐 `*DetailResp/*SummaryResp` 映射（含密钥仅返回状态断言）；验证：`mvn -pl sso-server test` 通过且 admin dto 包全仓类名均以 Req/Resp 结尾

## 4. 第一期：Entity 拍平与持久化边界同步

- [x] 4.1 将 5 个 Entity 从 `repository.mybatis.entity` 上提到功能级 `entity` 包（`server.application.entity`、`server.authentication.entity`、`server.notification.entity`、`notification.runtime.entity`），同步 Mapper 引用、装配类与测试；验证：`mvn -q verify` 中持久化相关测试通过且旧包路径 grep 清零
- [x] 4.2 更新 `PersistenceBoundaryTest`、`PackageBoundaryTest`、`UserDirectoryArchitectureTest` 及 notification runtime 架构测试的放行条件为 D5 口径（同功能 mapper/仓储实现/装配可引用功能级 entity 包，新规同时禁止 `*Dto` 后缀与 Controller 签名中的库类型/Command 泄漏，豁免清单集中声明协议名与 seed_state）；验证：故意新增一处违规引用时架构测试失败，删除后 `mvn -q verify` 全绿

## 5. 第二期：业务层 Bo/Query/Row 定版

- [x] 5.1 将 `user-directory` 内部 `UserListCriteria` 改名为 `*Query` 并同步仓储实现与测试，确认全仓不再以 Criteria 作为跨方法查询参数命名（内部一次性参数除外需在规范豁免清单列明）；验证：`mvn -pl user-directory test` 通过且 `grep Criteria` 仅剩豁免项
- [x] 5.2 按「Repository 返回/接收且与 Entity 字段镜像的可变 bean」准则枚举并改名 `*Bo`（初始清单含 `AuthenticationPluginInstance`、`ApplicationPluginInstance`），保持可变 bean 与部分更新流程、留在原 domain 包；验证：`mvn -q verify` 通过、所改类型的仓储与管理服务测试覆盖更新流程不变
- [x] 5.3 逐个定性全部 `*Row`：mapper 投影保持 class、repository 写入参数保持 record 并确认均不出现在 Repository 接口签名，形态按包定版写入规范附注；验证：架构测试断言 Repository 接口无 Entity/Row 且 `mvn -pl user-directory test` 通过

## 6. 第二期：SPI 定点修正、词汇族强制与全仓清零

- [x] 6.1 拆分 `VerificationCodeRequest` 为 `SendVerificationCodeRequest`（无验证码字段）与 `VerifyVerificationCodeRequest`（验证码必填），同步 `VerificationCodeAuthenticationPlugin` 默认转换、`AuthenticationCompletionService` 宿主构造、email/sms 插件实现与全部测试，`sendCode` 的 int 冷却返回保持不变，Verify 类型紧凑构造器强制 code 非空（生产路径默认方法已提前校验）；验证：`mvn -pl authentication-plugin-core,authentication-plugin-email-code,authentication-plugin-sms-code,sso-server test` 通过且旧类型名 grep 清零
- [x] 6.2 将 `ApplicationAuthorizeRequest` 正名为 `ParsedAuthorizationRequest`，并让 `ApplicationSessionView` 组合携带该类型（消除 redirectUri/httpMethod/parameters 重复字段），同步 oauth2/oidc/saml 应用插件、登录服务与测试；验证：各 application 插件模块与登录相关测试通过，登录态中协议参数完整性断言不变
- [x] 6.3 将 `AuthResult` 改为组合 `AuthenticatedPrincipal` + externalSubject 的不可变 record，移除 traceId/loginStateId 的回填 setter，完成服务改返回宿主内部 Outcome（`AuthResult`、traceId、loginStateId，取自其已加载的 trace），两个 Controller 调用点从 Outcome 解包且 HTTP 响应/回调参数不变；保留 `success(...)` 便利工厂使密码/邮箱/短信实现不动，仅 OIDC/SAML 改为工厂传 externalSubject；验证：认证完成服务与各插件测试通过，轨迹回填行为（状态推进、过期与归属校验）回归测试不变
- [x] 6.4 将 SPI 模型（请求/视图/结果/`CrossSiteRedirectDirective`/`KeyValue`）统一为 record（getter 改 record 访问器），配置解析型类（`*Config.fromJson` 等）保持 final class 豁免并在规范列明，`CrossSiteRedirectDirective` 序列化字段名不变的契约测试补齐；验证：三份 plugin-core 与插件实现测试通过，跳转指令 JSON 快照与改造前一致
- [x] 6.5 新增 SPI 词汇族检查（输入 *Request/投影 *View/消息 *Message/配置 *Config/结果 *Result/值对象裸名；插件→宿主输出不得以 *Request 命名；协议标准名与 Map 协议参数豁免常量集中声明），禁止 SPI 出现 `*Req/*Resp/*Bo/*Entity` 及引用宿主 dto/entity 包，清理检查发现的泄漏；验证：各插件模块架构测试通过且故意加入 `*Bo` 类型的 SPI 夹具（或等价断言）会被拦截
- [x] 6.6 全仓旧名清零：搜索并处理 `*Dto` 后缀、`sso-server` 宿主 `*Request/*Response`、库读模型/Command 进入 Controller 签名、旧 `repository.mybatis.entity` 包路径、旧 `ApplicationAuthorizeRequest`/`VerificationCodeRequest` 名，以及 docs 与现行 specs 中旧类型名引用（仅名称同步，不改需求语义）；验证：各关键词 grep 仅剩豁免清单项，`openspec validate --all` 通过
- [x] 6.7 全量门禁：执行 `mvn -q verify`（含 checkstyle 与全部架构测试），并抽查用户创建、权限创建、登录列表三条路径的请求/响应 JSON 与改造前一致；验证：构建成功且三条路径 JSON 快照无字段增删或类型变化（雪花 ID 仍为字符串），跳转指令 JSON 不变

## Workflow follow-up

- 实施本变更时按第一期、第二期分提交，任一期回退不影响 schema 与线格式。
- 完成后按项目流程归档本变更并同步新 spec 至主规格目录。
