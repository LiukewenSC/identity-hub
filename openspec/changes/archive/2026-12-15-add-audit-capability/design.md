# Design

## Context

见 `proposal.md` 的 Why。当前约束：

- `auth_trace`、`login_state`、`login_session` 都是缓存中的短期状态，回调完成后轨迹即删除，不能作为审计存储。
- 管理端写操作只有零散 slf4j 日志；`SigningKeyAdminService` 已记录结构化密钥操作日志，但没有统一落库与查询。
- `core.mq` + `identity-hub-mq-impl` 已落地：RabbitMQ 持久化、发布确认、至少一次、有界重试与死信；inmemory 仅用于本地。发布是同步等待 confirm（默认 5s），且生产端要求本实例已注册主题。
- 宿主域目前为 application、authentication、notification、user-directory、permission 五个，均 api/impl 分离；starter 是唯一装配入口。
- `relation/sql/schema.sql` 统一建表，无外键，主键雪花，毫秒 `create_time`/`update_time`；测试使用独立 MySQL schema。
- admin-web 只做 HTTP 映射；管理端会话由 `AdminSessionFilter` 校验，当前所有管理员都经 `ROLE:identity-hub:platform-admin` 准入，没有独立只读审计角色。
- 工程没有 AOP 依赖、没有全局调度、没有指标栈；只有 actuator health。
- admin 菜单已预留“登录审计”“操作日志”两个 planned 页面。

## Goals / Non-Goals

**Goals:**

- 登录、会话、应用准入与管理操作可持久化追溯，按事件链和时间检索。
- 审计写入不改变原业务流程的返回值、异常、事务与登录状态，也不阻塞请求线程。
- 审计域与业务域解耦：只依赖 `identity-hub-core`，不调用任何其他域服务。
- 存储层单实现可切换，查询模型按 ES 能力设计，后续加 ES 不改调用方、前端和查询契约。
- 开发者只需构造语义命令，不需要知道 MQ、主题、净化、重试或存储。

**Non-Goals:**

- 操作日志的变更前后 diff、审计导出、审计页面内的会话踢出。
- 失败登录的账号维度（留到扩展认证失败回调的独立变更）。
- ES/SLS 实现、运行时双写、历史数据迁移工具。
- 死信重放 CLI、审计实时分析、自由文本全文检索、跨存储联合查询。
- 插件直接发布审计事件；v1 只在宿主边界发事件。

## Decisions

### 1. 新增第六宿主域 audit-api / audit-impl

`audit-api`（`com.cu.identityhub.host.audit`）只放 `AuditRecorder`、`AuditQueryService`、`AuditEventCommand`、`AuditQuery`、`AuditPage`、枚举与 `AuditErrors`；零 Spring/MyBatis 依赖。`audit-impl` 放 recorder、handoff、MQ 监听器、管理操作 Web 拦截器、`AuditRepository` 与 MySQL 实现、自动配置，依赖 `identity-hub-core` 与本模块 api。

备选：放进 `identity-hub-sso-impl`（会把审计绑死在登录内核，admin 与未来其他域无法复用）；放进 `admin-web`（查询和写入分离，内核登录事件无法写入）；放进 `plugin-core`（插件契约承担宿主审计语义，违反插件边界）。均否决。

### 2. `AuditRecorder` 为唯一写入契约，命令不可变、入口不抛

```text
AuditEventCommand(
  category, action, outcome,
  actorType, actorId, actorName,
  targetType, targetId, targetName,
  applicationInstanceId, authnSourceInstanceId,
  loginStateId, traceId, ip, userAgent, requestPath,
  resultCode, detail
)
```

- `record()` 在请求线程完成校验、快照、净化、雪花 `eventId` 生成与入队，然后立即返回。
- 必填字段缺失、详情过大或净化失败时记 WARN 并丢弃，**不向调用方抛异常**；审计永远不能改变业务错误语义。
- 调用方只填语义字段；`occurredAt`、事件 ID、默认 actor/ip/ua 的补全由 recorder 或调用方适配器完成。HTTP 请求上下文只在请求线程读取，入队前转成不可变值。
- 事件载荷与 `AuditEventCommand` 分离：载荷是 audit-impl 内部类型，调用方和查询 API 都不感知。

### 3. 本地 handoff + 单调度线程发布

```text
record() -> sanitize -> eventId -> offer(handoffQueue)
                                   |
                         audit-dispatcher (single daemon)
                                   |
                    MessagePublisher.publish("audit.event.v1")
```

- 有界 `ArrayBlockingQueue`（默认 4096），`offer` 非阻塞；满或已关闭时丢弃并计数/告警。
- 单调度线程逐条发布；`MqException` 或运行时异常只记 topic/eventId/原因，不重试、不抛出。MQ 的确认与重试语义从 broker 接收后开始。
- 停机时停止接收，在 `drain-timeout` 内排空，最后记录未发送数量。
- 备选：请求线程直接 `publish`（broker 异常时最多等 5s confirm，违背“不阻塞”）；`@Async`（仍需自建线程池与有界队列，等价但更隐式）；Redis 队列（在 MQ 已存在时重复建设）。均否决。

### 4. 单主题 `audit.event.v1`，一个监听器

- 类别、动作、结果都在载荷内；不按类别拆主题。每个主题一个队列/监听器/DLQ，拆主题只会增加消费器、重试与监控配置，类别本就是查询维度。
- 监听器 `AuditEventListener implements MessageListener<AuditEventPayload>`，由 mq-impl 在启动时注册；这是仓库第一个生产消费者，打通 inmemory/Rabbit 两条路径。
- 载荷不兼容变更时开 `audit.event.v2`，旧队列自然排空；不在 v1 做双版本消费。

### 5. 幂等键用发布前的雪花 `eventId`

- `eventId` 在 `record()` 生成，随载荷进入 MQ，MySQL 作主键、ES 作 `_id`。
- MQ 重投、手工重放、确认丢失后的重复消费都以同一 `eventId` 命中唯一键；消费者捕获重复键后按成功返回，避免把幂等重投打进 DLQ。
- 不用 MQ 内部 `messageId` 作为业务幂等键：它在 publish 返回后才可见，无法回写已序列化载荷，且重放会生成新值。
- MySQL 写入使用幂等插入（重复键视为成功）；ES 后续用 `index` 到同一 `_id`。

### 6. 存储层单实现，查询契约按 ES 能力设计

- `identity-hub.audit.repository = mysql | elasticsearch | sls`，同一时刻只装配一个 `AuditRepository` Bean；缺失、非法或实现不存在时启动失败，不静默回退。v1 只实现 `mysql`。
- `AuditRepository` 是 audit-impl 内部仓储端口：`save(record)`、`findPage(AuditQuery)`、`findById(eventId)`、`purgeBefore(cutoff)`。不暴露 MyBatis/ES 类型。
- 查询只做结构化过滤：时间范围、category、action、outcome、actorType/actorId、targetType/targetId、applicationInstanceId、authnSourceInstanceId、loginStateId、traceId、ip、resultCode。v1 不做自由文本 keyword，避免 MySQL `LIKE` 与 ES 分词语义不一致。
- 排序固定 `occurredAt desc, id desc`；分页返回 total，页大小上限 100，深分页上限 1 万条，超出明确拒绝。
- 字段扁平：`occurredAt` 为 epoch 毫秒 `long`，类别/动作/结果/ID/IP 为 keyword 语义，`detailJson` 为不透明字符串且不索引。这样 ES mapping 稳定、不动态爆炸；MySQL 也不使用 JSON 函数。
- 备选：MySQL 专有 JSON 查询、全文索引（ES 迁移时要重写查询）；运行时双写（用户已明确只用一个存储）；SLS 主存（无唯一键，至少一次会产生重复行）。均否决。

### 7. 留存与敏感信息

- 默认 180 天，`identity-hub.audit.retention.days` 可配；每日由 audit-impl 的清理任务调用 `AuditRepository.purgeBefore(cutoff)`。
- MySQL 用 `DELETE ... ORDER BY occurred_at LIMIT batch` 循环，索引 `occurred_at`；ES 后续用 ILM 或 delete-by-query；SLS 用 logstore TTL。留存由存储实现负责，调度器不感知。
- 不做 MySQL 分区（分区键需进入唯一键，破坏 `id BIGINT` 单主键基线）；不建归档表（append-only 语义下双表会产生权威歧义）。
- IP 存原文用于取证；UA 截断 512；`request_path` 去掉 query；不存 header/cookie/body。`detail` 在入队前按 key 黑名单、单值长度、整体 8KB 上限净化；通知类目的地掩码。
- 审计表不提供 update/delete API；`update_time` 恒等于 `create_time`。清理任务是唯一删除方。
- 当前所有管理端访问者都是 `platform-admin`，v1 返回原始 IP/UA；将来引入只读 auditor 角色时再做读时掩码。

### 8. 管理端接入：接口为主，注解只为管理写操作

- 登录内核、账号策略、应用准入等链路使用显式 `record()`：这些事件需要精确字段（traceId、认证源、结果码、登录态），且发生在状态机内部，注解拿不到。
- 管理端写操作使用 `@Audited(action=..., targetType=...)`：注解在 audit-api，由 audit-impl 的 `AuditWebInterceptor` 在 MVC `preHandle` 阶段绑定 `HandlerMethod`，从 `AdminSessionFilter` 的请求属性读取 actor，并在请求线程上把 actor、IP/UA、路径与目标标识固化为不可变快照；`afterCompletion` 在请求完成后记 `SUCCESS`/`FAILURE`。
- 失败结果码由 `GlobalExceptionHandler` 写入请求属性（成功路径不写）；拦截器读不到时按响应状态或逃逸异常兜底。`afterCompletion` 在 Controller/Service 事务提交或回滚之后执行，不需要事务同步器。
- MVC 异步分派复用首次 `preHandle` 保存的快照；`afterCompletion` 只消费一次，避免 `Callable`/`DeferredResult` 二次分派重复记录。
- 不引入 AOP；`@Audited` 只标注 Controller 方法，Service 层或有精确字段需求的动作仍用显式 `record()`。
- 注解不尝试自动 diff：它拿不到变更前状态，也容易把密钥/密码带进审计。diff 已明确不做。

### 9. 事件目录与埋点边界

| 类别 | v1 事件 | 埋点位置 |
|---|---|---|
| `AUTHN` | `authn.first_factor.succeeded/failed`、`authn.second_factor.succeeded/failed`、`authn.code.sent`、`authn.step1.undone`、`authn.password_change.required/completed`、`authn.login.completed`、`authn.session.reused`、`authn.logout` | `LoginServiceImpl`（带请求上下文的方法）、`AuthenticateController`/`RedirectCallbackController`（认证完成边界）、`LoginStateController`、`LoginFlowEngine` |
| `SESSION` | `session.account.rejected`（禁用/锁定/归档/临时锁定）、`session.auto_locked`、`session.unlocked` | `LoginServiceImpl.finishFirstAuth/finishSecondAuth`、`DefaultLoginFailureService`、admin 解锁 |
| `APP_ACCESS` | `app.access.denied`、`app.authorization.issued` | `LoginServiceImpl.fetchResult` |
| `ADMIN_OP` | 用户/部门/认证源/通知源/应用实例/权限授权/签名密钥的关键写操作 | admin-web 各写 Controller/Service、`SigningKeyAdminService` |

- `AuthenticationCompletionService` 没有请求上下文，只负责返回结果或抛出异常；认证完成成功/失败事件由调用它的 Controller 在边界记录，以保证失败事件能带上客户端 IP 与 User-Agent。
- 审计失败事件 v1 不带本地 userId；账号维度留给扩展 `AuthenticationFailureRecorder`（携带 traceId、认证源、userId）的独立变更。
- 只记录结果与关键状态变化，不记录每次 `auth_trace` 创建等中间态，避免噪音淹没信号。
- 查询类 GET、健康检查、协议回调的中间解析步骤不审计。

### 10. MySQL 表与索引

`audit_event`：

| 列 | 类型 | 说明 |
|---|---|---|
| `id` | BIGINT PK | 发布前雪花生成的事件 ID，幂等键 |
| `occurred_at` | BIGINT | 事件发生时间，epoch 毫秒 |
| `category` / `action` / `outcome` | VARCHAR | 语义三要素 |
| `actor_type` / `actor_id` / `actor_name` | VARCHAR | 操作者快照 |
| `target_type` / `target_id` / `target_name` | VARCHAR | 目标快照 |
| `application_instance_id` / `authn_source_instance_id` | VARCHAR | 关联业务标识 |
| `login_state_id` / `trace_id` | VARCHAR | 登录链关联 |
| `ip` / `user_agent` / `request_path` | VARCHAR | 请求上下文，UA 截断 |
| `result_code` | VARCHAR | 稳定错误码 |
| `detail_json` | TEXT | 净化后的不透明 JSON，不索引 |
| `create_time` / `update_time` | BIGINT | 毫秒，恒等 |

索引：`(occurred_at)`、`(category, occurred_at)`、`(actor_id, occurred_at)`、`(target_type, target_id, occurred_at)`、`(login_state_id)`、`(trace_id)`。无外键。ES 映射按同名字段建立 keyword/long/text(index=false)，无需改查询模型。

### 11. 死信监控与重放

- mq-impl 增加 `MqDlqMonitor`：rabbitmq provider 下按 `RabbitTopology` 枚举每个主题的 DLQ，定时 `RabbitAdmin.getQueueProperties` 取消息数；大于 0 记 WARN（主题 + 数量），恢复记 INFO。用独立单线程 scheduled executor，不引入 actuator 依赖，不改变 health 状态。
- v1 重放走运维手册：修复根因后，在 RabbitMQ 管理台把 `ih.mq.audit.event.v1.dlq` 的消息移到 `ih.mq.audit.event.v1.q`；消息属性保留，消费按 eventId 幂等。毒消息单独检查、丢弃或导出。
- 通用重放 CLI 单列变更，不放在本变更。

### 12. 配置

```yaml
identity-hub:
  audit:
    repository: mysql            # mysql | elasticsearch | sls；v1 只实现 mysql
    dispatch:
      queue-capacity: 4096
      drain-timeout: 5s
    retention:
      days: 180
      batch-size: 1000
      max-batches-per-run: 100
```

- 生产继续使用 `identity-hub.mq.provider=rabbitmq`；本地默认 inmemory。
- 存储选择守卫与 MQ provider 守卫同风格：缺失/非法/实现缺失启动失败。

### 13. 前端与查询 API

- admin-web 新增 `admin/audit` Controller + `*Req`/`*Resp` record；只做参数校验、`AuditQuery` 映射与响应映射，不写业务规则。
- 登录审计页：时间、用户、应用、认证源、结果、IP 过滤；详情按 `loginStateId` 展示事件链。
- 操作日志页：时间、操作人、动作、目标、结果过滤；详情展示 `detail` 与目标快照。
- 两页复用现有表格/抽屉/空状态/加载状态；雪花 ID 以字符串输出。导出、diff、会话踢出不提供。

## Risks / Trade-offs

- [handoff 队列满时丢弃] → 队列容量可配、丢弃计数与 WARN；撞库洪泛时优先保证登录不被拖慢，同时用告警暴露丢弃。若以后要求零丢失，只能改同步发布或 outbox。
- [生产端与消费端必须同进程] → v1 保持单应用部署；MQ 当前不支持独立审计服务或并行双消费者。拆分前需先扩展 MQ 的生产端拓扑探测/声明能力。
- [发布确认延迟] → handoff 已把 broker 故障从请求线程隔离；代价是 broker 接收前的事件可能丢失，需在文档中明确"确认后不丢"。
- [DLQ 积压后无自动重放] → 日志监控 + 运维手册；重放 CLI 单列。
- [至少一次与不保证顺序] → eventId 幂等；查询按 occurredAt/id 排序，不依赖插入顺序。
- [失败登录无账号维度] → v1 先按认证源/IP/结果码定位；账号维度需扩展插件回调，单列。
- [ES 迁移无双写] → 切换时需一次性回填；查询契约共享契约测试，避免语义漂移。
- [审计表增长] → 180 天批量删除 + 索引；更大规模交给 ES/SLS 生命周期。
- [Web 拦截器与事务顺序] → `afterCompletion` 在 Controller/Service 事务提交或回滚后执行，不依赖 advisor 顺序；显式 record 由调用方放在提交后。
- [插件直接发审计] → v1 由宿主边界发事件；插件不依赖 audit-api，不直接使用审计主题。

## Migration Plan

1. 新增 `audit_event` 表与索引；开发库直接删除重建，不提供迁移脚本。
2. 部署包含 audit-api/-impl、mq-impl 的 starter；启动时声明 `audit.event.v1` 拓扑并注册监听器；本地 inmemory 无需 Rabbit。
3. 配置 `identity-hub.audit.repository=mysql`、留存参数；生产确认 `identity-hub.mq.provider=rabbitmq`。
4. 审计从部署时刻开始积累，不回填历史登录数据；`auth_trace` 仍按原 TTL 清理，不改变其一次性语义。
5. 回滚：移除审计模块与配置即可，业务链路不依赖审计返回值；已写入的审计表可保留或按开发阶段直接删除。
6. ES 后续变更：新增 `AuditRepository` 实现与选择守卫，跑共享契约测试；如需保留历史，先做一次性回填，再切换配置，不做运行时双写。

## Open Questions

- ES 上线时历史 MySQL 数据是否需要回填、回填窗口与校验方式，待 ES 变更设计。
- 是否引入只读 auditor 角色并在读时掩码 IP/UA，待权限模型扩展；不影响 v1 的 `platform-admin` 访问。
- 死信重放 CLI 的权限模型与审计方式，待重放工具变更；v1 只保留运维手册。
