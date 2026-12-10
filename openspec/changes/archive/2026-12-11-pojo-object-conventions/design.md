# Design

## Context

见 proposal.md 的 Why。现状要点（探索核实）：全仓主代码 492 个 Java 文件中，dto 包类型 50 个，命名为 `*Request`（约 38）、`*Response`（10）、`*Detail`（5）、`*Summary`（5）、`*View`（15，含库与 SPI）、`*Command`（13）、`*Entity`（15）、`*Row`（5）多族并存；`conventions/持久化对象规范.md` 第 2 节允许 DTO 使用 `*Dto/*Summary/*Detail/*View/*Page` 五种后缀，是漂移的规范根源。

三处典型边界问题决定了改造形态：

- 用户管理是「半收口」：`CreateUserRequest`（宿主）→ 管理服务映射 → `CreateUserCommand`（库）正确，但 Controller 直接返回库类型 `UserDetail/UserPage`，库记录上的 `@JsonLongString` 实际承担线格式职责，库字段增减即改线格式。
- 权限管理未收口：Controller 直接以库 `CreatePermissionSystemCommand` 等作 `@RequestBody`、以库 `*View` 作返回体，宿主无任何 Req/Resp 类型。
- 登录模块两段式与直通并存：`LoginInitResult → InitLoginStateResponse` 是正确范式，但 `FinishAuthResult` 直通返回、`FetchResultResponse/LogoutResponse` 放在 service 包、唯一的 `AuthInfoDto` 是 domain 包中的可变 bean 且为 `ListAuthResponse` 的列表项。

约束：项目未发布、依 `AGENTS.md` 不保留向后兼容（Java 类型可破坏性改名）；HTTP 路径与 JSON 线格式不变；OAuth2/OIDC/SAML 协议端点格式不变（既有 spec 要求）；插件只能依赖各自 core，宿主不得把宿主分层术语下沉进 SPI；已有 `PersistenceBoundaryTest`、`PackageBoundaryTest`、`UserDirectoryArchitectureTest` 等 ArchUnit 规则需同步。

## Goals / Non-Goals

**Goals:**

- ERROR 级分层定版：DTO 伞收敛为 Web 边界 `*Req`/`*Resp` 家族与业务层 BO 伞（Command/Query/Result/Bo），每类对象有唯一后缀家族，VO 不再独立存在。
- 宿主 Web 签名中不再出现库读模型、库 Command 与内部 Result；线格式归宿主 Resp 所有。
- 15 个 Entity 统一到功能级 `entity` 包并与表对齐；`seed_state` 豁免列明。
- 命名与边界由架构测试强制，豁免清单集中可审计。

**Non-Goals:**

- 不改 HTTP 路径、JSON 字段名/类型与 `ApiResult<T>` 结构；不改前端（线格式不变即无感）。
- 不改数据库 schema 与种子脚本；不为 `seed_state` 新建 Entity/Mapper。
- 不把可变 Bo 改为 record，也不改变其部分更新模式；仅补命名与分层。
- 不对插件 SPI 做全量改名、不套用 Req/Resp/Bo 后缀、不改协议标准名（仅词汇族定版、术语隔离与 D4 三处定点修正）。
- 不引入 MapStruct 等新依赖；映射在既有服务边界手工完成，与现有风格一致。

## Decisions

### D1：Resp 采用家族后缀（DetailResp/SummaryResp/PageResp），不强行单一 Resp

形状词（Detail/Summary/Page/Item/CatalogItem）前置、Resp 后缀统一。理由：列表项与详情字段集天然不同，单一 `UserResp` 会迫使列表携带详情字段或靠 null 区分；保留 Detail/Summary 后缀改名成本也最低（`UserDetail` → 宿主侧 `UserDetailResp`），且以 `Resp` 结尾仍可全仓搜索。备选：严格单一 `*Resp`（字段肥大，否决）；保留 `*Detail/*Summary` 原后缀仅靠 dto 包区分（与 Req 不对称、易再次漂移，否决）。

### D2：边界收口由宿主新建 Req/Resp 并在服务层映射，库类型原地保留

库（user-directory、permission-system）的 `UserDetail`、`FunctionView`、`*Command` 保持名称与包不变，作为业务读模型/写入意图退回库内；宿主在既有 AdminService / LoginService 边界把 Req 转 Command、把库读模型与 Result 转 Resp。理由：线格式归宿主所有，与「请求返回用 DTO」意图一致；避免库模块为迁就宿主线格式而保留序列化注解职责。备选：库类型原地改名当 Resp（改名遍布所有模块且泄漏依旧，否决）；Controller 内映射（污染 Controller，与现有服务层映射风格冲突，否决）。

权限模块是收口重点：需新建 `CreatePermissionSystemReq` 等请求 Resp 对应类型与 `PermissionSystemResp`、`RoleResp`、`FunctionResp`、`GrantResp`、`MenuResp`、`MenuTreeResp`、`PermissionPreviewResp` 等响应类型，`MenuNode`（树）映射为 `MenuTreeResp`，`PermissionPreview` 映射为 `PermissionPreviewResp`。

### D3：业务层用 BO 伞四分（Command/Query/Result/Bo），形状名与语义名豁免

BO 作为伞概念仅在文档层使用，落到类名时写意图用 `*Command`、读条件用 `*Query`（含把内部 `UserListCriteria` 改名为 `*Query`）、步骤输出用 `*Result`、仓储聚合输出用 `*Bo`。库读模型保留 Detail/Summary/View/Page 形状名；`Message`、`Config`、`State`、`Session`、`Challenge` 及值对象裸名豁免不加 Bo。理由：`PermissionSubjectBo`、`AuthenticatedPrincipalBo` 可读性差且与值对象语义冲突；Command/Query/Result 已在库中广泛成立，推翻成本高收益低。备选：全强制 `*Bo`（否决，噪音）；业务层全裸名靠包表意（与既有 Command/Query 规范冲突，否决）。

*Bo 候选（实施期以「Repository 接口返回/接收的可变 bean 且与某 Entity 字段镜像」为准逐个确认，初始清单）：`AuthenticationPluginInstance`、`ApplicationPluginInstance`。改名后仍留在原 domain 包、保持可变 bean 与部分更新流程不变。登录 `LoginState/LoginSession/LoginSteps` 等为缓存态状态对象，按语义名豁免，不建 Entity 亦不改 Bo。

### D4：SPI 保留语义族并定点修正方向与形态异常

SPI 有六种方向，不能用单一后缀硬套：宿主→插件调用输入、插件→宿主返回、宿主给插件的只读视图（InstanceView/SessionView）、插件反调宿主的查询回调（如 `ExternalIdentityResolver` 返回 `AuthenticatedPrincipal`）、插件从实例 attributes 解析的私有 `*Config`、浏览器到插件协议端点的标准 HTTP（格式归协议标准）。词汇族定版：调用输入 `*Request`、只读投影 `*View`、消息 `*Message`、配置 `*Config`、结果 `*Result`、值对象裸名（如 `AuthenticatedPrincipal`、`KeyValue`）。三处定点修正：①`VerificationCodeRequest` 被 `sendCode`（`code` 恒空）与 `verifyCode` 共用，拆为 `SendVerificationCodeRequest`/`VerifyVerificationCodeRequest`（后者紧凑构造器强制 code 非空，生产路径已在默认方法以契约异常提前校验，流程不变）；②`ApplicationAuthorizeRequest` 实为 `parseAuthorizationRequest` 的插件→宿主解析输出却名 Request，正名为 `ParsedAuthorizationRequest`，并让 `ApplicationSessionView` 组合携带它（消除 redirectUri/httpMethod/parameters 两份同构字段）；③`AuthResult` 摊平复制 `AuthenticatedPrincipal` 四字段且带 setter 供 `AuthenticationCompletionService` 回填 traceId/loginStateId，改为组合 `AuthenticatedPrincipal` + `externalSubject` 的不可变结果，保留现有 `success(...)` 便利工厂（密码/邮箱/短信实现可不动，OIDC/SAML 的 `setExternalSubject` 改为工厂传参），trace 信息本由宿主上下文持有、不经插件结果回填：去掉回填后 `AuthenticationCompletionService` 返回宿主内部 Outcome（`AuthResult`、traceId、loginStateId，取自其已加载的 trace），两个 Controller 调用点从 Outcome 解包，HTTP 响应与回调重定向参数不变。形态统一：SPI 模型（请求/视图/结果/`CrossSiteRedirectDirective`/`KeyValue`）统一为 record，`CrossSiteRedirectDirective` 的 JSON 字段名不变；配置解析型类（`*Config.fromJson(...)`，带默认值与校验的 final class）保持类形态豁免；`sendCode` 的 int 冷却秒数、`buildAuthUrl` 的 String URL 等基本类型返回保持不变，不强行包 `*Result`；`resolveApplication`/`parseAuthorizationRequest` 的 `Map<String,String>` 为宿主不解释的协议参数透传材料，明文豁免。协议名（`OidcTokenResponse`、`SamlAuthnRequest` 等）豁免。架构规则禁止 SPI 出现 `*Req/*Resp/*Bo/*Entity` 后缀类型及对宿主 dto/entity 包的引用。备选：A 仅统一形态不改名（方向倒挂与一型两用保留，否决）；C 输入全改 `*Command`、输出全改 `*Result` 与业务层 BO 伞对齐（`resolveTraceId` 为只读查询非 Command、`CrossSiteRedirectDirective` 为领域指令、通知 `*Message` 改 Command 纠纷多且波及全部插件与三份 SPI spec，否决）；D SPI 套 Req/Resp（把跨界等同上线格式，SPI 为进程内不可变对象而非序列化物，否决）。

### D5：Entity 拍平到功能级 entity 包

`sso-server` 的 `application`（2）、`authentication`（1）、`notification`（1）与 `notification` runtime（1）共 5 个 Entity，从 `repository.mybatis.entity` 上提到功能级 `entity` 包；库模块 `internal.entity` 保持。Mapper 仍留在 `repository/mybatis/mapper` 或模块既有 mapper 包，持久化装配类的 MapperScan 包不变。`seed_state` 豁免：无运行时读写，仅 `data.sql` 守卫，符合 `database-baseline`「初始化用途」场景，为它建 Entity+Mapper 是死代码。备选：保留双形态（规范上不统一，否决）；全库统一深嵌套 `repository.mybatis.entity`（需移动 10 个库 Entity 且结构更深，否决）。

ArchUnit 边界规则随之改写：放行条件从「*.repository.mybatis 包」改为「同功能内的 mapper 包、repository 实现类与持久化装配类可引用同功能 entity 包」，其余包禁止引用。

### D6：收口后的 Req/Resp 一律 record，线格式靠组件名保持

证据：现有 admin dto 已全部是 record 并被 `@RequestBody` 成功反序列化（含 `@JsonLongString` 组件），Spring/Jackson 链路支持 record。登录侧旧可变 bean（`BeginAuthResponse` 等、`AuthInfoDto`）改为 record 时逐字段保持组件名与注解，保证 JSON 输出逐字节一致（字段顺序以 record 声明顺序为准，需用契约测试核对）。备选：保留可变 bean（与 admin 侧形态分裂，否决）；本变更引入校验注解体系收口（超出范围，否决）。

### D7：强制方式为 ArchUnit 命名规则 + 接口签名扫描，豁免集中列明

在现有架构测试类中扩展：dto 包类名以 Req/Resp 结尾（形状中缀允许白名单）；`*Dto` 后缀全仓禁用；Controller 方法签名不得出现 `*Command`、库 `*View/*Detail`、`*Result`；`*.entity` 引用范围按 D5；SPI 包无宿主后缀。协议对象与 seed_state 豁免以常量列表集中声明。理由：复用既有 ArchUnit 基础设施，不新增扫描工具；备选：checkstyle 自定义（表达不了依赖方向，否决）。

### D8：Row 保留内部投影定位，形态按所在包定版

`*Row` 仅允许出现在持久化层内部：mapper 包的联表投影保持 class（MyBatis 结果映射需要可写属性），repository 包的写入参数（`UserCreateRow`、`DepartmentUpdateRow`）保持 record。二者均不得出现在 Repository 接口签名。实施期逐个确认 repository 包 Row 是否实为写参数并按此定性，不改名以外的语义。

## Risks / Trade-offs

- [Resp 映射字段漂移：新增一层手工映射易漏字段或改名] → 每端点保留既有契约/接口测试并新增 JSON 快照对比关键接口（用户详情、权限列表、登录列表），组件名与改名前严格对照。
- [record 反序列化边缘差异：旧 bean 的无参构造+setter 容忍未知字段，record 行为不同] → 收口接口回归测试覆盖空值、未知字段与字符串雪花 ID 入参；如出现差异，仅在对应 Req 上加 Jackson 注解，不回退形态。
- [改名波及面大引发合并冲突与遗漏引用] → 按模块分批改名、每批以 `mvn -pl <module> test` 验证，全仓以旧类名 grep 清零为完成标准（docs/specs 引用同步更新）。
- [ArchUnit 规则误报存量合法类型] → 豁免清单集中声明并逐项注明依据（协议名、状态语义名、seed_state），禁止在单个测试中散落白名单。
- [SPI 词汇族定版后新增类型仍可能漂移] → D7 规则覆盖 SPI 包后缀检查，新增 SPI 类型必须落入定版词汇族。
- [D4 定点修正波及三份 SPI 现行 spec 与全部插件实现] → 按 authentication/application/notification 分模块改名并同步对应 spec 的类型名引用（需求语义不变时仅改名）；`AuthResult` 组合化需回归 `AuthenticationCompletionService` 轨迹回填路径，trace 改由宿主上下文直接使用。

## Migration Plan

第一期（规范+Web 收口+Entity 拍平）：

1. 重写 `conventions/持久化对象规范.md`（含豁免清单）并同步 `AGENTS.md` 对象分层摘要。
2. `sso-server` Web 收口：admin 各功能 `*Request` → `*Req`；新建 permission/user 的 Resp 家族映射；login/authentication `*Response` → `*Resp` 改 record、`AuthInfoDto` → `AuthInfoResp` 归位 dto 包、服务层 `FetchResultResponse/LogoutResponse` 迁入 dto 包改 Resp；`SystemNotificationRequest/UserNotificationRequest`（内部服务）改 `*Command` 并归入业务命名。
3. Entity 上提 5 个并更新持久化装配与 ArchUnit 白名单；`mvn -q verify` 全绿为第一期门槛。

第二期（业务 Bo/Row 与 SPI 强制）：

4. 业务定版：`UserListCriteria` → `*Query`；仓储聚合 bean 补 `*Bo`（保持可变性）；`*Row` 逐个定性确认。
5. SPI 定点修正（D4）：验证码 Request 拆分、`ParsedAuthorizationRequest` 正名并由 `ApplicationSessionView` 组合携带、`AuthResult` 组合 `AuthenticatedPrincipal` 且移除宿主回填 setter、SPI 模型统一 record（配置解析型类豁免）；同步三份 SPI spec 的类型名引用与架构测试。
6. SPI 词汇族检查规则上线，清理任何宿主术语泄漏；补充架构测试豁免清单常量。
7. 全仓旧名 grep 清零（`*Dto` 后缀、宿主 `*Request/*Response`、库类型进 Controller 签名、旧 `ApplicationAuthorizeRequest`/`VerificationCodeRequest`），同步 docs 与 specs 名称引用；`mvn -q verify` 全绿归档。

回滚：无 schema 与线格式变更，任一期可按提交粒度回退 Java 类型与包移动；Entity 上提仅为包移动，回退即移回原包，无数据影响。

## Open Questions

- `PluginCatalogItem` 等 CatalogItem 归入家族的 `*CatalogItemResp`、列表项 `AuthInfoDto` → `AuthInfoResp`，命名已在 D1 定版，实施时如发现新的 Item 形态按同规则处理即可，无需再决策。
- 前端是否与本仓同版本发布：线格式不变，预期无感；若发现前端按 Java 类名做缓存键等耦合，再单独评估（不改变本设计）。
