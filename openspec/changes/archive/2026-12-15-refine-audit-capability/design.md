# Design

## Context

见 `proposal.md` 的 Why，以及归档变更 `2026-12-15-add-audit-capability` 的 design.md（决策 1-13 仍有效，本文件只记录复审后的增量与推翻点）。现状约束：

- `AuditWebInterceptor` 已是 `HandlerMethod` 拦截器（非 AOP），`preHandle` 固化操作者/请求快照、`afterCompletion` 记结果；操作者由 `AdminSessionFilter` 经请求属性传入中立的 `AuditActor`，失败码由 `GlobalExceptionHandler` 的 11 个处理器逐个调用 `markAuditResult` 回写。
- audit-api 架构测试明禁 Spring/MyBatis/Servlet 依赖、audit-impl 明禁依赖 kernel/admin 包，模块边界决定了任何"拦截器直接读管理端会话类型"的方案都不可行。
- 目标标识在 `preHandle` 阶段解析：此时方法参数尚未绑定，只能读 URI 模板变量表。

## Goals / Non-Goals

**Goals:**

- 失败结果码的产生点收敛到审计模块一处，新增异常处理器不再需要审计知识。
- `target_id` 只表达被操作对象本身，查询语义可信。
- 仓储、守卫、IP 提取、雪花生成器四处重复定义收敛。
- 不改变 HTTP 路径、JSON 线格式、事件动作名与 MQ 契约。

**Non-Goals:**

- 不拆分 `AuditRepository` 接口：该端口对 ES 实现仍是四种能力一并实现，单端口的简单性在第二实现落地前仍占优；到 ES 变更时再按消费者拆分评估。
- 不引入 AOP、审计 SPI 解析器、读时掩码或 `postHandle` 读取响应体补创建目标：均已评估，收益不抵复杂度（见决策 4）。
- 不迁移已写入的创建类事件目标标识：开发阶段删库重建。

## Decisions

### 1. 结果码写入方改到审计模块：自有 `HandlerExceptionResolver`

- 新增高优先级（`@Order(HIGHEST_PRECEDENCE)`）`HandlerExceptionResolver` Bean：只提取稳定码写入请求属性后返回 `null` 放行解析器链，最终仍由 `GlobalExceptionHandler` 产出响应。
- 码提取统一：`IdentityHubException` 子类（业务、授权、认证/通知插件、用户目录、权限异常均在内）取 `getCode()`；`IllegalArgumentException` 取 `BAD_REQUEST`，`DataAccessException` 取 `INTERNAL_ERROR`，`NoHandlerFoundException/NoResourceFoundException` 取 `NOT_FOUND`，其余不写（`afterCompletion` 按响应状态兜底）。
- 删除 `GlobalExceptionHandler.markAuditResult` 及全部 11 处调用；sso-impl 不再因审计结果码知识而改动异常处理代码（仍依赖 audit-api 仅因 `AuditRecorder`）。
- 备选 `ResponseBodyAdvice` 读 `ApiResult.code`：对 `@RestControllerAdvice` 异常返回值是否生效未经验证，且要面对流式返回，确定性不如解析器链，否决为主方案。
- 备选仅收敛 Global 的 helper：改动最小，但内核仍认识审计语义，新增处理器仍可能绕过统一 helper，否决。
- 已知降级：`ApplicationPluginException`（RuntimeException、码在 `getWireCode()`）不走统一提取，失败事件码为兜底码。audit-impl 若为它加插件包依赖违反"只依赖 core 与本模块 api"的既定边界，不值得。

### 2. 操作者通道保留请求属性，不引入更多抽象

- `ACTOR`：`HandlerMethod` 参数里没有操作者（过滤器在 MVC 分派前执行、Controller 不声明会话参数），`preHandle` 时参数未绑定；放 audit-api 的 resolver SPI 签名若带 `HttpServletRequest` 破坏其框架纯度，让 audit-impl 读管理端会话常量则破坏模块独立性。请求属性 + 中立 `AuditActor` 是该边界下的标准解法，与既有 `SESSION_ATTRIBUTE`/`@RequestAttribute` 先例一致。键保持 audit-api 的中立字符串常量，读取端的 instanceof 与默认 SYSTEM 已内聚在拦截器，不做"类型安全访问器"——那需要 api 层感知请求类型，得不偿失。
- `PENDING` 快照：拦截器私有状态，保留。异步二次分派去重靠它，移动到 ThreadLocal/请求上下文只会更脆弱。

### 3. `targetIdParam` 语义收紧到"对象自身"

- 注解 Javadoc 与设计口径明确：`targetIdParam` 只能命名被操作对象自身的路径变量（如更新/删除的 `{id}`、`{keyId}`）；创建类端点不填，`target_id` 为空。
- 清理现存父级误填：`createRole`（填 `systemId`）、签名密钥 `rotate`/`emergencyRotate`（填 `pluginId`）等，逐项改为不填或改填对象自身标识（旋转产生的新密钥标识在注解阶段不可得，填空）。
- 拦截器删 `request.getParameter` 兜底：现在任意同名查询参数可污染目标。只认 URI 模板变量表。`HandlerMethod.getMethodParameters()` 在该阶段只能校验声明、取不到绑定值，不引入。
- 备选 `postHandle` 读响应体新 id：`@RestController` 返回值不在 ModelAndView 中，需 ResponseBodyAdvice 介入，为补一个可为空字段不值得平台化。

### 4. 仓储三项收敛

- `purgeBefore(Instant cutoff, int batchSize, int maxBatchesPerRun)`：批次参数由 `AuditRetentionCleaner` 读配置传入；`MybatisAuditRepository` 删 `AuditProperties` 依赖，只剩 Mapper。仓储不再认识配置对象。
- 守卫按模式匹配：守卫不再只判"存在任意实现"。落地方式二选一，实现任务内定：守卫校验已装配实现的来源与模式一致（MySQL 实现存在且模式为 mysql 才通过，其余模式在对应实现落地前一律失败）。`ELASTICSEARCH/SLS` 枚举保留（设计预留），但未实现模式的拒绝须由守卫显式给出，而不是靠条件装配缺失顺带失败。
- `AuditRepository` 单端口保留（见 Non-Goals 的理由），`save` 参数仍为内部载荷 `AuditEventPayload`。

### 5. IP 提取单点化，信任前提显式化

- 在 audit-api 新增纯函数 `AuditClientIp.resolve(String forwardedFor, String remoteAddr)`（无框架依赖，仅字符串运算）：XFF 非空取首段trim 结果，否则 remoteAddr。
- `AuditRequestContexts`、`AuditWebInterceptor`、`LoginFlowEngine` 三处收敛到该函数（sso-impl 已依赖 audit-api，无新增依赖边）。
- 信任前提：当前实现无条件信任 XFF 首段，等价假设"服务恒在可信反向代理之后"。该假设写入 `docs/审计.md` 与本设计；若改为直连公网暴露，须另开变更引入可信代理名单，不在本变更处理。

### 6. 雪花生成器单实例

- `PersistenceIdentifierConfig` 改为暴露 `SnowflakeIdGenerator` Bean，由该 Bean 派生 MyBatis `IdentifierGenerator`。
- `AuditAutoConfiguration.auditSnowflakeIdGenerator` 删除 `@ConditionalOnMissingBean` 自建逻辑（starter 内必有共享 Bean）；audit-impl 独立测试上下文若需造数，由测试模块自备生成器 Bean，不在生产装配里留 fallback 双定义。
- 风险时序：共享 Bean 未就绪时 `auditRecorder` 装配失败即启动失败，属预期 fail-closed；任务验证 starter 全上下文恰有一个 `SnowflakeIdGenerator` Bean。

### 7. sso 埋点助手收敛

- `LoginServiceImpl.recordAuthnEvent` 删除按 `action.startsWith("session."/"app.")` 推导类别，改为显式 `AuditCategory` 参数（状态拒绝、准入两处调用同步）。
- 账号状态拒绝码白名单（三码 `equals` 链）集中到单个判定方法并保留在 `LoginServiceImpl` 埋点边界（不下沉域服务：这是审计分类知识而非账号业务规则）。
- 其余四处私有 record 助手（Authenticate/RedirectCallback/Portal/LoginServiceImpl）保留各自边界，仅统一走第 5 点的 IP 单点；不强行抽公共类，因为四处构造的字段集与事件语义不同，抽公共助手会变成万能参数包。

### 8. 拦截器细节防御

- `afterCompletion` 读结果码改 instanceof 防御（现状裸强转 String）；拦截器构造命令失败与 `DefaultAuditRecorder` 的吞异常保留双层（拦截器层防 builder 校验异常逃逸到 MVC）。
- 删除 `AuditDispatcher.pending()` 死 API（无调用方）；`droppedCount()` 保留（测试用且为将来指标预留）。
- 拦截器注册范围维持全路径：限 `/api/admin/**` 会让 audit-impl 耦合管理端路径约定，而 `instanceof HandlerMethod` + 注解查找的成本可忽略，不做。

## Risks / Trade-offs

- [自有 Resolver 的排序假设错误] → 实现任务第 1 步先 spike 验证：自定义解析器在 Boot 注册顺序中位于 `ExceptionHandlerExceptionResolver` 之前且链式放行后 Global 响应不变（用 MockMvc 断言状态码/响应体/审计码三者）。spike 不通过则停在方案 C（收敛 Global helper 为单一出口），不动其余任务。
- [结果码来源变化波及非 admin 请求] → 解析器对 login/portal 请求同样写属性，无人读取，无害；属性只在请求作用域内。
- [创建类事件 target_id 变空，存量查询口径变化] → 开发阶段删库重建；规格已同步（创建场景 MAY 为空），文档注明。
- [守卫按模式匹配误拒合法装配] → 以"mysql+MySQL 实现"正常启动与"elasticsearch+MySQL Bean"拒绝两条装配测试为门禁。

## Migration Plan

1. 按 tasks 的顺序逐项落地：解析器 spike → 结果码通道 → target 语义清理 → 仓储参数与守卫 → IP 单点 → 雪花单实例 → 埋点收敛 → 全量校验。
2. 无表结构、无配置项、无线格式变更；开发库直接删库重建后验证创建类事件样例。
3. 回滚：逐项独立提交时可按提交回滚；结果码通道一回退到现状（Global 回写）不影响响应语义。

## Open Questions

- 无阻塞性问题。XFF 信任前提按决策 5 的假设先行并落文档；部署拓扑变更时再评估。
