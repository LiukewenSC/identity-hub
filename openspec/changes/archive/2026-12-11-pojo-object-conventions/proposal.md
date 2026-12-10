# Proposal

## Why

项目现行 `conventions/持久化对象规范.md` 为 DTO 允许多个并行别名（`*Dto`、`*Summary`、`*Detail`、`*View`、`*Page`），导致 Web 边界、业务层与插件 SPI 各自漂移：管理端请求用 `*Request`、返回用 `*Detail/*Summary/*View/*Response` 混杂，权限模块甚至直接以库 `*Command` 作请求体、`*View` 作返回体，用户模块库类型 `UserDetail/UserPage` 直接上网，登录模块 `*Result` 与 `*Response` 边界不一，Entity 包位置存在 `repository.mybatis.entity` 与 `internal.entity` 两套形态。项目尚在开发阶段不保留向后兼容，应趁未发布一次性收口：以 `Req/Resp` 收口 HTTP 边界、以 BO 伞收口业务传递、以功能级 `entity` 包收口持久化对象，并用架构测试强制执行，防止再次漂移。

## What Changes

- **新增对象命名规范能力**：定版 POJO 分层分类——PO=`*Entity`（MyBatis-Plus，功能级 `entity` 包，与表一一对齐）、DAO=`*Mapper` 与内部 `*Row`、DTO 伞分为 HTTP 边界的 `*Req/*Resp` 家族与业务层的 BO 伞（`*Command` 写意图、`*Query` 读条件、`*Result` 步骤结果、`*Bo` 仓储聚合输出）；VO 被 Resp 吸收（Web 层仅 JSON `ApiResult<T>`，无模板渲染）；POJO 仅为统称、不作后缀。
- **BREAKING（Java 类型层）**：宿主 Web 边界收口——`sso-server` 的 admin/login/authentication/application api 请求统一 `*Req`、返回统一以 `*Resp` 结尾的家族（`*DetailResp`、`*SummaryResp`、`*PageResp`、`*ItemResp`/`*CatalogItemResp`），在宿主侧新建映射，`user-directory` 的 `UserDetail/UserPage`、`permission-system` 的 `*View`、各库 `*Command` 不再直接作为 HTTP 请求/响应类型。旧登录 `*Response` 可变 bean 与唯一 `AuthInfoDto` 改为 record 并归入对应 dto 包，JSON 字段名与路径保持不变。
- **业务层收口**：保留库读模型形状名（Detail/Summary/View/Page）与语义名豁免（`Message`、`Config`、`State` 及 `PasswordCredential`、`PermissionSubject` 等值对象裸名）；少数与 Entity 镜像的仓储聚合 bean 补 `*Bo`（如认证/应用插件实例）；内部 `UserListCriteria` 改 `*Query`；`*Row` 的 class/record 形态与写参数误名逐个定性。本次仅规范命名与分层，不顺带改可变性（Bo 可变 bean 的部分更新模式保留）。
- **SPI 部分收口（语义族保留+定点修正）**：插件 core 及实现不套 Req/Resp/Bo 后缀，词汇族定版——输入 `*Request`、只读投影 `*View`、消息 `*Message`、配置 `*Config`、结果 `*Result`、值对象裸名；在此之上定点修正三处方向/形态异常：`VerificationCodeRequest` 拆为 `SendVerificationCodeRequest`/`VerifyVerificationCodeRequest`、`ApplicationAuthorizeRequest`（插件解析输出却名 Request）正名为 `ParsedAuthorizationRequest` 并由 `ApplicationSessionView` 组合携带、`AuthResult` 改为组合 `AuthenticatedPrincipal` 并移除供宿主回填 trace 的 setter；SPI 模型统一 record（配置解析型类与协议参数 `Map`、协议标准名豁免）；禁止宿主分层术语泄漏进 SPI。
- **Entity 拍平**：5 个 `sso-server`/`notification` runtime 的 Entity 从 `repository.mybatis.entity` 上提到功能级 `entity` 包，与库模块 `internal.entity` 对齐；`seed_state` 表豁免建 Entity（仅 `data.sql` 初始化守卫用途，符合 `database-baseline`「初始化用途」要求，无运行时读写）。
- **强制执行与文档同步**：重写 `conventions/持久化对象规范.md` 并同步 `AGENTS.md` 摘要；新增/扩展 ArchUnit 规则，强制后缀—包位置—跨层引用边界（dto 包类型以 Req/Resp 结尾、Controller 不引用库读模型与 Command、`*.entity` 仅持久化层引用、SPI 无宿主术语）。变更分两期实施：第一期规范文档+Web 收口+Entity 拍平，第二期业务 Bo/Row 清理与 SPI 定点修正、词汇族强制校验，每期以 `mvn -q verify` 为门。清理 docs/OpenSpec 中对旧类型名的引用（仅名称同步，不改需求语义）。

## Capabilities

### New Capabilities

- `pojo-object-conventions`: POJO 对象分层命名与跨层边界规范，覆盖 HTTP Req/Resp 家族、业务 BO 伞（含 Command/Query/Result/Bo 与形状/语义名豁免）、插件 SPI 词汇族、Entity 功能级包位置与命名对齐，并由架构测试强制执行。

### Modified Capabilities

- 无。`database-baseline` 的表与初始化用途、雪花 ID JSON 表示等需求不变（`seed_state` 豁免落在既有「初始化用途」内）；`api-error-handling` 的标准协议端点返回不变要求不变（协议对象豁免与 Resp 收口仅限普通 API）。

## Impact

- **代码**：`sso-server`（admin 各功能 dto 与 Resp 映射、login/authentication api dto 改 record、`AuthInfoDto` 归位、5 个 Entity 上提、领域 `*Bo` 改名）、`user-directory`（内部 Criteria 改 Query、`UserView` 等形状名保留）、`permission-system`（宿主侧新增 Req/Resp 映射，库 `*View/*Command` 退回库内）、`notification` runtime（Entity 上提与内部 Request 定性）、各插件模块（词汇族定版、宿主术语泄漏检查与三处定点修正：验证码请求拆分、AuthorizeRequest 正名、AuthResult 组合化）。
- **接口**：HTTP 路径不变；JSON 字段名、类型与 `ApiResult<T>` 结构不变（record 组件名保持）；OAuth2/OIDC/SAML 协议端点返回格式不变。Java 层类型重命名为破坏性变更，项目未发布、无外部兼容义务（依 `AGENTS.md`）。
- **测试与校验**：更新 `PersistenceBoundaryTest`、`PackageBoundaryTest`、`UserDirectoryArchitectureTest` 及各模块架构测试白名单，新增后缀/位置/泄漏规则；全量 `mvn -q verify`。
- **文档**：`conventions/持久化对象规范.md` 重写、`AGENTS.md` 对象分层摘要同步、`docs/` 与既有 specs 中旧类型名引用清理（需求语义不变）。
