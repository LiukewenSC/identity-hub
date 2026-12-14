# Proposal

## Why

身份认证系统目前没有持久化审计：认证轨迹 `auth_trace` 是缓存中的一次性状态，回调完成后即删除，无法回答"谁在什么时间、从哪个 IP、用什么认证源登录成功或失败"；管理端的用户、认证源、应用实例、权限与签名密钥操作也只有零散的 slf4j 日志，无法按操作人、目标或结果检索。

MQ 基础设施已经落地（`core.mq` + `identity-hub-mq-impl`），其规格明确把异步审计作为目标场景，并提供了至少一次投递、发布确认、有界重试和死信队列。现在可以在不阻塞登录与管理操作的前提下补齐审计能力，同时避免把审计日志的持久化绑定到任何一个业务域。

## What Changes

- 新增第六个宿主域 `identity-hub-audit-api` / `identity-hub-audit-impl`，提供 `AuditRecorder`（写入，永不抛、永不阻塞）与 `AuditQueryService`（查询）契约；审计域不调用任何其他业务域服务。
- 审计事件通过 `core.mq` 的单主题 `audit.event.v1` 异步传递；`AuditRecorder` 先在本地有界队列做 handoff，再由单调度线程发布，避免 broker 故障拖慢请求线程。
- 消费端逐条落库，使用发布前生成的雪花 `eventId` 作为主键/文档 ID 实现幂等；存储失败抛出异常走 MQ 重试，超过上限进入死信队列，重复主键按成功处理。
- 新增 `AuditRepository` 中立仓储契约，同一时刻只装配一个实现；v1 只实现 MySQL，ES 作为后续独立变更，SLS 保留为候选。查询模型、排序、分页与字段类型按 ES 能力设计，不引入 MySQL 专有语义。
- 记录四类边界事件：认证（第一/第二步成功失败、验证码发送、undo、改密、登录完成、SSO 复用、登出）、会话与账号（禁用/锁定/归档拒绝、自动锁定、管理员解锁）、应用准入（拒绝与放行）、管理操作（用户/部门/认证源/通知源/应用实例/权限授权/签名密钥的关键写操作）。
- 管理端新增审计查询接口，并将现有"登录审计"与"操作日志"两个规划中页面转为正式页面；查询只做结构化过滤，不做自由文本检索。
- 审计记录默认保留 180 天，每日批量清理；IP 存原文用于安全取证，User-Agent 截断，详情在写入前统一净化并限制大小；不提供更新/删除 API。
- mq-impl 增加死信队列深度日志监控；死信重放 v1 使用 RabbitMQ 管理台手工移回的运维手册，不提供重放工具。
- 同步 `module-structure` 规格（第六宿主域与装配准入）和 `admin-console` 规格（两个审计页面不再是占位页）。

明确不做：操作日志的变更前后 diff、审计导出、失败登录的账号维度、ES/SLS 实现、死信重放 CLI、审计页面内的会话踢出。

## Capabilities

### New Capabilities

- `audit-log`: 审计事件的语义、记录契约、异步投递与幂等消费、单存储实现契约、结构化查询、留存与敏感信息边界。

### Modified Capabilities

- `module-structure`: 宿主域由五个扩展为六个，新增 `audit` 的 api/impl 分离、依赖方向、装配准入与包名归属。
- `admin-console`: "登录审计"与"操作日志"由规划中占位页转为正式页面，并保持既有导航与统一交互约束。

## Impact

- 新增模块：`host/identity-hub-audit-api`、`host/identity-hub-audit-impl`；`host/pom.xml` 与 `apps/identity-hub-starter/pom.xml` 登记。
- 新增持久化：`relation/sql/schema.sql` 增加 `audit_event` 表及索引；无外键，主键雪花，毫秒审计时间。
- 修改点：内核登录编排与认证完成、账号策略与失败锁定、应用准入与签发、管理端各写操作接入 `AuditRecorder`；admin-web 新增审计查询 Controller/`*Req`/`*Resp`；`audit-impl` 新增 `MessageListener`（MQ 第一个生产消费者）。
- 前端：`frontend/admin` 两个审计页面及其构建产物；`npm run build` 重新生成入库静态文件。
- 配置：`identity-hub.audit.repository=mysql`、`identity-hub.audit.dispatch.*`、`identity-hub.audit.retention.*`；生产沿用 `identity-hub.mq.provider=rabbitmq`。
- 测试：新增 `AuditRepository` 共享契约测试（MySQL，ES 变更时复用）、recorder/管理操作拦截器/查询单测、inmemory MQ 端到端测试；沿用现有 MySQL 测试前置与 `mvn verify`。
