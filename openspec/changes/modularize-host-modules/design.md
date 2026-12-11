# Design

## Context

现状证据（见 proposal）：sso-server 119 个文件含 login/authentication/application/notification 四个域的 Repository 与编排；admin-web 对 sso-server 的 import 中 Repository 仅占少数，大头是 `error`（12）、`internalclient`（9）、`web.ApiResult`（8）；user-directory 与 permission-system 已是“公共 API 根包 + `internal` 实现 + AutoConfiguration 自注册”的单模块范式；各插件的 SPI/core 与实现分离且有 ArchUnit 守卫，但 password/email-code/sms-code 直连 user-directory，桥接模块依赖 notification runtime。工程未发布（见 AGENTS.md），允许直接改名换包、不留兼容层。

## Goals / Non-Goals

**Goals:**

- 五域与内核一律 api/impl（或平台）物理分离，编译期依赖只指向 api/`*-plugin-core`/core，impl 仅 starter 依赖
- 模块、包名、目录三者对齐：`identity-hub-` 前缀、家族分组目录、`com.cu.identityhub.*` 包根
- 业务规则下沉域 Service，admin/portal 变薄；HTTP 行为与数据模型零变化
- 认证插件只依赖自身 `*-plugin-core` 与 core，可整组搬出；依赖准入由 Enforcer + ArchUnit 双层强制

**Non-Goals:**

- 不改变任何 HTTP 路径、JSON 字段、错误码、数据库 schema/种子与登录状态机语义
- 不改变 OAuth2/OIDC/SAML 协议语义与插件 SPI 的协议模型（仅认证插件新增宿主回调）
- 不引入 JPMS、不拆分微服务、不做多进程部署拆分；本变更全部为同一 Maven 反应堆内重构
- 不实际搬出插件仓库，仅保证其依赖图可搬出

## Decisions

### 决策 1：模块清单与依赖图

| 家族 | 模块 | 编译期依赖（仅） |
|---|---|---|
| 平台 | `identity-hub-core`（零依赖抽象）、`identity-hub-cache`、`identity-hub-test-support` | core 无；cache→core；其余按需 |
| 宿主域 ×5 | `identity-hub-{application,authentication,notification,user-directory,permission}-api/-impl` | api→core（按需）；impl→本域 api、其他域 api、`*-plugin-core`、cache |
| 内核 | `identity-hub-sso-api` / `identity-hub-sso-impl` | api→core、login DTO 所需的 plugin-core 模型；impl→五域 api、plugin-cores、cache、application-plugin-oidc（例外） |
| 应用端 | `identity-hub-admin-web`、`identity-hub-portal-web` | 五域 api（按域）、sso-api、plugin-cores、core |
| 装配 | `identity-hub-starter` | 全部 impl、插件实现、admin/portal（唯一例外模块） |
| 插件 | `authentication/application/notification-plugin-*`（core + 实现） | 自身 `*-plugin-core` + core |

备选（已否）：按域单模块 + `internal` 包（user-directory 现状）——编译期挡不住外部 import，admin 测试已实际穿透 permission 的 internal。

### 决策 2：包名体系

基础域统一 `com.cu.identityhub`（已否决保留 `com.cu.sso` 与更短缩写）。包根：core→`core.*`（含新子包 `core.web.ApiResult`、异常三件套进入现有 `core.exception`）、cache→`cache.*`、五域→`host.{application,authentication,notification,userdirectory,permission}.*`、内核→`kernel.*`（保留 login/authentication/web/internalclient/config 子包）、admin→`admin.*`、portal→`portal.*`、starter→`starter.*`、插件→`plugin.{authentication,application,notification}.*`（authentication 下再分 `core/password/emailcode/smscode/oidc/saml`）。

api/impl 同包根拆分：api 类型位于域根包及 `service/domain/error` 等契约子包；impl 类型一律收进 `<域>.internal.*`（`internal.service`、`internal.repository`、`internal.entity`、`internal.mapper` 等），与 user-directory 既有范式一致。备选（已否）：api/impl 各自独立包根——徒增 import 噪音且与既有范例不一致。

### 决策 3：各域 api 接口清单

按现有调用点反推（admin 管理面、login 编排、portal 列表），规则从 admin service 下沉）：

- **application**：`ApplicationInstanceManagementService`（创建/更新/启停/设权限系统/删除，承载唯一性、不可变、系统应用保护规则）、`ApplicationInstanceQueryService`（按标识/插件+键解析启用实例、门户列表、含禁用管理查询）。`ApplicationRegistry`（plugin-core SPI）的 Repository 实现与 `ApplicationPluginStateService` 实现随 impl；`SystemApplicationIds` 进 api。schema 校验仍由 admin 在调用管理服务前完成，管理服务接收已校验的 attributes。
- **authentication**：`AuthenticationSourceManagementService`、`AuthenticationSourceQueryService`（启用列表按 display_order、管理查询）。轨迹存储、完成编排与两个 Controller 留在 kernel（见决策 5）。
- **notification**：`NotificationInstanceManagementService`、`NotificationSettingService`（默认源/收件人规则）、`NotificationService`（sendUser/sendSystem/测试发送，接口自 sso 现具体类抽出）、`NotificationInstanceResolver`（自 runtime 迁入 api）。三处旧代码（runtime 模块、sso 设置仓储、sso 发送服务）在此合一。插件注册表 Bean（`DefaultNotificationPluginRegistry`，类在 plugin-core）由本域 impl 的 AutoConfiguration 注册。
- **user-directory / permission**：现有 api 接口原样拆出（`UserDirectory`、`UserManagement`、`Organization*`、`PasswordCredentialManager` 等；permission 六 Service 接口）。`PasswordCredentialStore` 收进 impl 内部，不再作为插件可见类型。
- **kernel-api**：`LoginService` 及 login DTO/领域类型（admin/portal 现已在用）、`LoginSessionStore` 接口（自具体类抽出；撤销会话等管理动作经此）、`InternalAppLoginClient` 接口及会话值对象（`ExchangeResult`、`InternalAppSession`、`InternalAppEnd`、Cookie 持有者）。`GlobalExceptionHandler`、`WebMvcConfig`、过滤器链、CSRF 与会话 Cookie 管理留在 kernel-impl（前者 import 全部域异常本是装配层行为）。
- **平台**：`BusinessException`/`CommonErrors`/`AuthorizationException` 与 `ApiResult` 下沉 core；cache 助手类（`PrefixedCache`、`CacheKeyFactory`、`CacheKeyHasher`、InMemory/Redis 实现与配置）进入 `identity-hub-cache` 并注册 `Cache`/`CacheFactory` Bean。

跨域规则依赖示例：application 管理规则需要校验权限系统可绑定，经 `identity-hub-permission-api` 的既有服务完成（impl→他域 api，合法边）。

### 决策 4：插件解耦回调形态

在 `authentication-plugin-core` 的 host 包新增两个回调（沿 `ExternalIdentityResolver` 既有范式，adapter 在 authentication-impl）：

- 本地账号查找回调：按用户名/邮箱/手机号查询，返回 plugin-core 模型（复用 `AuthenticatedPrincipal` + 账号状态字段或等价只读视图），不含密码材料；
- 口令校验回调：入参用户数字 ID + 口令，返回布尔结果；adapter 调 user-directory 的密码凭据接口与编码器，插件不再见哈希。

password 插件 AutoConfiguration 改为注入两个回调 Bean；email-code/sms-code 改为注入账号查找回调。adapter Bean 由 authentication-impl 的 AutoConfiguration 注册，插件 AutoConfiguration 以 `@AutoConfigureAfter` 相衔接。桥接（验证码发送端口实现）解散进 sso-impl：其类迁入 `kernel` 包，AutoConfiguration 改为内核装配，发送端口接口保留在 email/sms 插件模块内（内核 impl→这两个插件模块同为装配例外，与 OIDC 解析器一并列明）。

备选（已否）：把 `OidcApplicationConfigParser` 模式推广为通用 SPI——内部客户端是既定 OIDC 机密客户端，不为单个消费者新造 SPI。

### 决策 5：sso-server 剩余代码的归属

- 留 kernel-impl：login 全部（`LoginServiceImpl`、`LoginFlowEngine`、状态机与三 Store、SpCode、login Controller 与 `LoginWebMvcConfig`）、`ApplicationAuthorizationService` 与应用授权入口（它依赖 LoginService/LoginStateStore/servlet，是编排而非域逻辑）、`internalclient` 实现、web 基础设施、`AppProperties` 配置、注册表装配配置（`PluginRegistryConfig`、`ApplicationPluginRegistryConfig`，因其汇集各插件 Bean 并注入 `CacheFactory`/`DataSource` 构建 Bootstrap）、`DataInitializer`、认证轨迹/完成编排与认证 Controller（`kernel.authentication.*`）。
- 进 authentication-impl：认证源实例的 Repository/Entity/Mapper、`LocalUserResolver`（`ExternalIdentityResolver` adapter）、上述两个新回调 adapter。
- 进 application-impl：应用实例与 PluginState 的持久化、`RepositoryApplicationRegistry`、插件状态服务实现。
- 进 notification-impl：通知实例持久化、设置持久化、`NotificationService` 实现、resolver 实现。

### 决策 6：装配机制

starter 入口移至 `com.cu.identityhub.starter` 且不声明扫描包（默认只扫自身包，无 Bean）；各 impl 通过 `AutoConfiguration.imports` 自注册：域 impl 用显式 `@Bean` 构造（沿 user-directory 范式）并在持久化配置上 `@MapperScan` 本域 internal mapper；kernel-impl、admin、portal 的 AutoConfiguration 以 `@ComponentScan` 限定扫本模块包。apps 的 Controller/Filter 仍为注解组件，由本模块 AutoConfiguration 的限定扫描激活。

### 决策 7：依赖准入强制

maven-enforcer-plugin 以固定执行声明在每个 leaf 模块 pom 中本地执行 bannedDependencies，禁止 `com.cu:identity-hub-*-impl`（含 sso-impl）的 compile/runtime 直接依赖（经实测聚合/根 pom 的执行继承不触发本机 Maven 生命周期，故不用继承写法）；仅 starter 模块在自身 pom 中以同 id 执行 `<skip>true</skip>` 豁免并加注释。各消费模块补 ArchUnit：主源码 MUST NOT 依赖 `*.internal.*`、`..repository..`、`..entity..`、`..mapper..` 及任何 `*-impl` 包的类；现有 `PackageBoundaryTest` 等规则随包名迁移并入对应模块。测试作用域依赖 impl 时，ArchUnit 规则排除测试类，Enforcer 仅查 compile 依赖。

## Risks / Trade-offs

- [全量改名与拆分同变更进行，回归面覆盖全部模块] → 分阶段迁移（见下），每阶段 `mvn verify` 全绿才进入下一阶段；HTTP 线格式与 DB 基线不变的结论由既有 e2e/Controller 测试守卫
- [弃组件扫描后遗漏的 Bean 注册只在启动期暴露] → starter 提供启动冒烟测试（上下文装配 + 关键 Bean 存在断言）；域 impl 沿 user-directory 已验证的自注册范式
- [模块数 24→33，构建与导航成本上升] → 家族分组目录 + 统一前缀命名抵消认知成本；api 模块保持零重依赖，增量编译不受 impl 拖累
- [规则从 admin 下沉域服务可能改变错误优先级/码] → 下沉仅搬运现有判断与错误定义（Errors 类随域进 api），admin 侧保留调用顺序；既有管理面测试原样通过为准绳
- [插件回调改变 password/email/sms 插件的失败语义] → 回调模型中账号状态与既有 `UserView` 字段一一对应；插件单测改为 mock 回调接口后断言不变
- [Enforcer 全局拦截与 starter 例外配置不当会误伤] → 例外只在 starter pom 内显式关闭并加注释；合入前以 admin 故意声明 impl 依赖的人工验证确认拦截生效

## Migration Plan

1. 平台先行：core 包名与 `ApiResult`/异常归位、`identity-hub-cache` 抽出、test-support 改名；全仓消费方（此时仍为旧结构）同步改 import。
2. 骨架与目录：建 `host/`、`apps/`、`plugins/` 分组与聚合 pom，全部模块按新 artifactId/目录归位（内容暂不动、包名暂不动），根 pom 只聚合三组。
3. 宿主域逐个拆分（顺序：user-directory、permission 已有范式优先 → application → authentication → notification 合三为一）：每域建 api/impl，impl 类收 `internal` 并自注册，消费方改注 api Service；本阶段同步全量包名改至 `com.cu.identityhub.host.*`。
4. 内核拆分：sso-server 剩余代码按决策 5 分流至 `identity-hub-sso-api/-impl` 与各域；admin/portal 改依赖一组 api + sso-api，删除对 sso-server 的直接依赖；starter 改为全量装配入口并移除扫描。
5. 插件迁移：三族包名统一至 `plugin.<种类>.*`；认证插件切换宿主回调（决策 4），桥接解散进 sso-impl。
6. 守卫落地：Enforcer 规则与各模块 ArchUnit 新规上线（以故意违规验证拦截有效）；同步 `conventions/` 与 `AGENTS.md` 的模块名/包名表述。
7. 收尾：全量 `mvn verify`、检查各应用端依赖树无 impl、人工冒烟三端登录与管理面主路径。

回滚：工程未发布且无外部消费者，整变更以单分支推进；任一阶段门禁不绿即回退该阶段提交，不做双写或兼容层。

## Open Questions

- 插件注册表装配配置（`PluginRegistryConfig` 等）若在实施中发现其与认证域 impl 的循环装配要求，允许在 kernel-impl 与 authentication/application-impl 之间调整归属，不改变对外依赖图结论。
- `identity-hub-test-support` 在分组目录中的具体落点（`host/` 下）于迁移时定，不影响模块结构契约。
