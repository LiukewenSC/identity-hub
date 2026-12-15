# Tasks

## 1. 基线与模块脚手架

- [x] 1.1 基于含 `core.mq` 与 `identity-hub-mq-impl` 的 master 创建实现分支，确认 MQ 模块可构建；验证：`mvn -q -pl :identity-hub-mq-impl -am validate` 通过。
- [x] 1.2 新建 `host/identity-hub-audit-api` 与 `host/identity-hub-audit-impl`，配置 parent、包根 `com.cu.identityhub.host.audit`，在 `host/pom.xml` 与 `apps/identity-hub-starter/pom.xml` 登记；验证：`mvn -q -pl :identity-hub-audit-api,:identity-hub-audit-impl -am compile` 通过，源码目录与包声明一致。
- [x] 1.3 为 audit-impl 增加 `META-INF/spring/...AutoConfiguration.imports`、`@MapperScan` 与配置绑定；验证：自动配置测试能加载 Bean。
- [x] 1.4 在 audit-impl 落地 Enforcer 规则与 ArchUnit 边界测试（api 无 Spring/MyBatis、impl 不依赖其他域 impl、只由 starter 装配）；验证：`mvn -q -pl :identity-hub-audit-impl -am verify` 与 `mvn -q validate` 通过。
- [x] 1.5 在 audit-api 定义 `AuditRecorder`、`AuditQueryService`、`AuditEventCommand`、`AuditQuery`、`AuditPage`、类别/结果/操作者枚举与 `AuditErrors`；验证：api 模块测试通过且依赖树无 Spring/MyBatis。

## 2. 写入链路

- [x] 2.1 实现审计净化器：key 黑名单、单值长度、整体 8KB 上限、UA 截断、路径去 query；验证：单测覆盖密码/令牌/密钥/验证码键被丢弃、超长详情被拒绝或截断。
- [x] 2.2 实现事件 ID 生成与命令校验：复用 `identity-hub.persistence.*` 的 worker/datacenter 配置创建雪花生成器；验证：单测覆盖必填字段缺失丢弃、重复 ID 不生成、时钟回拨失败语义。
- [x] 2.3 实现 handoff 队列与单调度线程：有界队列、非阻塞 offer、丢弃告警/计数、停机排空与超时记录；验证：单测覆盖队满不阻塞、publisher 异常不影响调用方、drain 处理剩余消息。
- [x] 2.4 实现 `AuditRecorder`，把命令转为内部载荷并通过 `MessagePublisher` 发布 `audit.event.v1`，显式构造 `MessageContext`；验证：单测断言 topic、occurredAt/actorId/traceId、载荷字段，所有发布异常被吞掉。
- [x] 2.5 编写 `docs/审计.md` 的接入章节：命令字段、必填项、净化规则、永不抛契约；验证：文档示例与 `AuditEventCommand` 签名一致。

## 3. 存储与消费

- [x] 3.1 在 `relation/sql/schema.sql` 增加 `audit_event` 表与索引（occurred_at、category+occurred_at、actor_id+occurred_at、target_type+target_id+occurred_at、login_state_id、trace_id）；验证：MySQL 测试 schema 初始化通过，无外键，列类型符合数据库基线。
- [x] 3.2 定义 `AuditRepository` 仓储端口并实现 MySQL 版本：幂等 save、findPage、findById、purgeBefore；验证：MySQL 集成测试覆盖插入与查询。
- [x] 3.3 编写 `AuditRepositoryContractTest`，覆盖事件 ID 幂等、全部结构化过滤、分页与总数、occurredAt/id 排序、留存清理；验证：MySQL 实现全部通过，测试类不依赖 MySQL 专有类型以便 ES 复用。
- [x] 3.4 实现 `AuditEventListener implements MessageListener<AuditEventPayload>`：重复主键按成功返回，存储瞬时故障抛出异常；验证：监听器单测覆盖重复投递与故障抛出。
- [x] 3.5 实现存储选择守卫：`mysql|elasticsearch|sls` 单实现、缺失/非法/未装配启动失败；验证：自动配置测试覆盖合法 mysql 启动与非法值拒绝启动。

## 4. 查询与管理 API

- [x] 4.1 实现 `AuditQueryService`：时间范围、类别、动作、结果、操作者、目标、应用实例、认证源、登录态、traceId、IP、结果码过滤，固定排序与深分页上限；验证：服务测试覆盖组合过滤、total、超限拒绝。
- [x] 4.2 在 admin-web 新增 `admin/audit` Controller 与 `*Req`/`*Resp` record，映射查询服务并返回字符串雪花 ID；验证：MockMvc/集成测试覆盖列表、详情、参数错误与统一错误响应。
- [x] 4.3 在 `docs/审计.md` 记录查询路径、过滤字段、分页与深分页限制；验证：文档字段与 `AuditQuery`/Req 一致。

## 5. 认证、会话与准入埋点

- [x] 5.1 sso-impl 增加 audit-api 依赖；在 `LoginServiceImpl` 带请求上下文的方法记录登录完成、SSO 复用、登出、undo、改密触发/完成与失败事件；验证：服务测试用 recording recorder 断言类别、动作、结果、loginStateId/traceId/IP。
- [x] 5.2 在 `AuthenticateController` 与 `RedirectCallbackController` 的认证完成边界记录第一/第二步成功与失败事件，保证失败带 IP/UA；验证：控制器测试覆盖成功与异常路径。
- [x] 5.3 在 `finishFirstAuth`/`finishSecondAuth` 的账号状态拒绝、`DefaultLoginFailureService` 达阈值自动锁定、管理员解锁处记录 SESSION 事件；验证：对应测试断言拒绝原因、目标用户与自动锁定动作。
- [x] 5.4 在 `LoginServiceImpl.fetchResult` 记录 `app.access.denied` 与 `app.authorization.issued`；验证：服务测试断言准入拒绝与放行的应用实例、用户、结果码。
- [x] 5.5 更新 `docs/审计.md` 事件目录（AUTHN/SESSION/APP_ACCESS 动作、必填字段、失败事件无 userId 的说明）；验证：新增测试扫描动作常量与文档目录一致，或代码审查清单逐项核对。

## 6. 管理操作拦截器与埋点

- [x] 6.1 audit-impl 实现 `@Audited` 的 MVC `HandlerInterceptor`：`preHandle` 从管理端会话取 actor、从请求取 IP/UA/路径与目标标识并固化快照，`afterCompletion` 按全局异常结果码/响应状态/逃逸异常记 SUCCESS/FAILURE；验证：拦截器单测覆盖成功、业务失败、逃逸异常、异步二次分派不重复、无会话时 actorType=SYSTEM。
- [x] 6.2 为用户、部门、认证源、通知源、应用实例、权限系统/角色/授权/菜单/功能资源的关键写操作加 `@Audited`；验证：admin-web 测试断言每个写操作产生对应动作的审计调用。
- [x] 6.3 在 `SigningKeyAdminService` 保留现有结构化日志并新增 ADMIN_OP 事件（动作、pluginId、keyId、结果、原因），不得包含私钥或原始密钥集；验证：现有密钥测试增加审计断言与敏感字段缺失断言。
- [x] 6.4 更新 `docs/审计.md` 的管理操作事件清单；验证：清单与注解和代码中的 action 常量逐项一致。

## 7. 留存、死信与配置

- [x] 7.1 实现留存清理任务：按 `identity-hub.audit.retention.*` 每日调用 `purgeBefore`，MySQL 分批删除并记录删除数量；验证：MySQL 集成测试造过期/未过期数据，断言只删除过期行。
- [x] 7.2 在 mq-impl 增加 `MqDlqMonitor`：rabbitmq provider 下按主题查询 DLQ 深度，深度大于 0 记 WARN、恢复记 INFO，使用独立调度线程且不引入 actuator；验证：mock `RabbitAdmin` 的单测覆盖告警与恢复，inmemory 不装配。
- [x] 7.3 增加 `identity-hub.audit.*` 配置与启动校验，更新 `application.yml`/`application-prod.yml` 注释；验证：非法 repository/容量/留存配置启动失败，合法配置启动成功。
- [x] 7.4 在 `docs/审计.md` 编写运维手册：死信管理台移回主队列、毒消息处理、留存调整；验证：按文档步骤可在本地 RabbitMQ 完成一次死信移回冒烟（无 Docker 时记录跳过原因）。

## 8. 前端审计页面

- [x] 8.1 将 admin 路由与菜单中的 `audit-logins`、`audit-operations` 改为 ready，移除 planned 描述；验证：`npm run build` 成功且菜单不再显示“规划中”。
- [x] 8.2 实现登录审计页：时间/用户/应用/认证源/结果/IP 过滤、分页、详情按 `loginStateId` 展示事件链；验证：构建成功并手动核对筛选、分页与详情数据来自查询 API。
- [x] 8.3 实现操作日志页：时间/操作人/动作/目标/结果过滤、分页、详情展示目标快照与净化后的 detail；验证：构建成功并手动核对筛选、分页与详情。
- [x] 8.4 重新生成 login/admin/portal 三端构建产物到各自 `src/main/resources/static/frontend/*`；验证：`npm run build` 后 `git status` 只包含预期产物文件。

## 9. 集成验证

- [x] 9.1 执行全量 `mvn -q verify`，覆盖 Enforcer、ArchUnit、注释校验、MySQL 测试与缓存/MQ 契约测试；验证：全部通过。
- [x] 9.2 编写 inmemory MQ 端到端测试：登录与管理操作产生事件 → 监听器 → `audit_event` → 查询 API 返回；验证：测试在 MySQL 测试 schema 上通过。
- [ ] 9.3 启动 starter，手动走查登录审计与操作日志页面：筛选、分页、详情、空状态与 401 行为；验证：页面可用且数据与操作一致。
- [x] 9.4 定向检查日志、响应与表数据不包含密码、验证码、token、私钥或密钥材料；验证：相关测试断言 + 对新增日志/响应字段做代码审查。

## Workflow follow-up

- 归档 change 并同步 `audit-log`、`module-structure`、`admin-console` 规格。
- 确认全量构建与前端产物已提交，`mvn -q verify` 与 `npm run build` 均通过。
- 后续独立变更：ES 存储实现与历史回填、失败登录账号维度、死信重放 CLI。
