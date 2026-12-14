# mq-abstraction Specification

## Purpose

定义宿主统一的消息发送与消费契约：业务模块只表达「发送一条消息」与「处理一条消息」，确认、重试和失败落点由实现层承担；同时明确 RabbitMQ 的至少一次语义与 inmemory 的开发态边界，使异步审计与异步任务不阻塞主流程。

## Requirements

### Requirement: 统一发送与监听契约

系统 SHALL 提供一个发送入口与一个监听契约；监听器由实现层回调，业务代码 MUST NOT 轮询或接触确认机制。每条消息 SHALL 携带稳定的 messageId、主题、发生时间、操作者标识、追踪标识与自定义头；这些上下文 MUST 由发送方显式传入并随消息传递，监听器 MUST NOT 依赖线程上下文。

#### Scenario: 上下文跨异步边界保留

- **WHEN** 发送方在请求线程发布一条带 actorId 与 traceId 的消息
- **THEN** 任意消费线程上的监听器 MUST 收到相同的 actorId、traceId 与 occurredAt
- **AND** 监听器 MUST NOT 需要读取 ThreadLocal 或请求作用域

#### Scenario: 同一主题只能注册一个监听器

- **WHEN** 应用启动时同一主题被两个监听器声明
- **THEN** 启动 MUST 失败并指出重复的主题
- **AND** MUST NOT 静默选择其中一个

#### Scenario: 业务只表达成功或失败

- **WHEN** 监听器正常返回或抛出异常
- **THEN** 确认、重投与失败落点 MUST 由实现层处理
- **AND** 契约 MUST NOT 向业务暴露 ack、nack 或投递标签

### Requirement: 实现必须显式选择且不得静默回退

系统 SHALL 通过 `identity-hub.mq.provider` 选择 `inmemory` 或 `rabbitmq`。配置缺失或取值非法时 MUST 拒绝启动；运行期 MUST NOT 回退到另一种实现。`inmemory` 仅用于开发、测试或单实例部署，启动时 MUST 明确告警消息可能丢失且不可跨实例消费。

#### Scenario: 非法配置启动失败

- **WHEN** provider 缺失或不是 `inmemory`、`rabbitmq`
- **THEN** 应用 MUST 拒绝启动
- **AND** 错误信息 MUST 指出合法取值

#### Scenario: 本地内存实现无需外部依赖

- **WHEN** provider 为 `inmemory`
- **THEN** 应用 MUST 在不连接 RabbitMQ 的情况下启动
- **AND** 启动日志 MUST 告警消息不持久化且仅限单实例

#### Scenario: 运行期不降级

- **WHEN** `rabbitmq` 实现连接中断
- **THEN** 发送 MUST 失败并抛出统一异常
- **AND** MUST NOT 切换到进程内队列继续发送

### Requirement: RabbitMQ 实现必须提供至少一次投递

RabbitMQ 实现 SHALL 使用持久化队列与持久化消息，并在发送时等待 broker 确认。发送成功 MUST 返回包含 messageId 的回执；broker 不可用、确认超时或消息不可路由时 MUST 抛出统一异常。监听器正常返回后消息 MUST 被确认；监听器抛出异常时 MUST 进行有界重试，超过上限后 MUST 进入死信队列，MUST NOT 无限重投。系统 MUST NOT 承诺顺序与去重；重复投递 MUST 被视为正常现象。

#### Scenario: 正常发送与消费

- **WHEN** 发送方发布一条消息且 broker 可用
- **THEN** 发送 MUST 返回包含 messageId 的回执
- **AND** 同一主题的监听器 MUST 在重试上限内收到该消息一次

#### Scenario: 发送失败明确抛出

- **WHEN** broker 不可用、确认超时或消息无法路由到队列
- **THEN** 发送 MUST 抛出统一异常
- **AND** MUST NOT 返回成功回执

#### Scenario: 毒消息进入死信队列

- **WHEN** 监听器对同一条消息持续抛出异常并达到重试上限
- **THEN** 该消息 MUST 被转入该主题的死信队列
- **AND** 消费者 MUST NOT 无限重投同一条消息

#### Scenario: 重复投递按正常现象处理

- **WHEN** 同一条消息因确认丢失或重试被再次投递
- **THEN** 监听器 MAY 再次收到相同 messageId
- **AND** 消费方 MUST 自行保证幂等

#### Scenario: 多实例竞争消费

- **WHEN** 多个应用实例订阅同一主题
- **THEN** 每个实例 MUST 竞争同一个队列
- **AND** 正常路径下同一条消息 MUST 只被一个实例处理

### Requirement: RabbitMQ 拓扑必须在启动时声明且连接状态可见

RabbitMQ 实现 SHALL 在启动时为每个已注册主题声明持久化队列、绑定与死信队列，队列名称由系统按主题生成，业务 MUST NOT 自定义队列名。拓扑声明失败 MUST 使启动失败，MUST NOT 在拓扑缺失时开始消费。broker 连接不可用时，健康检查 MUST 报告不健康。

#### Scenario: 启动时声明拓扑

- **WHEN** 应用以 `rabbitmq` 实现启动并注册了主题
- **THEN** 系统 MUST 在开始消费前声明对应队列、绑定与死信队列
- **AND** 队列与消息 MUST 为持久化

#### Scenario: 拓扑声明失败拒绝启动

- **WHEN** broker 不可达或队列声明被拒绝
- **THEN** 应用 MUST 启动失败
- **AND** MUST NOT 以未声明拓扑的状态继续运行

#### Scenario: 连接断开健康检查失败

- **WHEN** 运行期 broker 连接不可用
- **THEN** 健康检查 MUST 报告不健康
- **AND** 编排系统 MUST 能据此停止向该实例转发流量

### Requirement: InMemory 实现只保证正常路径一次

InMemory 实现 SHALL 使用进程内有界队列，MUST 在队列满时拒绝新消息并记录告警，MUST NOT 静默丢弃或阻塞发送线程。监听器抛出异常时 MUST 记录包含主题与 messageId 的错误日志并继续处理后续消息，MUST NOT 重试。进程退出后未消费消息 MUST 允许丢失；停机时 SHALL 在配置时限内尽力处理剩余消息，超时后记录丢弃数量。

#### Scenario: 队列满拒绝写入

- **WHEN** 进程内队列达到配置上限
- **THEN** 新的发送 MUST 抛出统一异常
- **AND** MUST 记录告警且不得淘汰已有消息

#### Scenario: 监听器失败不阻塞后续消息

- **WHEN** 某个监听器抛出异常
- **THEN** 系统 MUST 记录错误日志并继续处理下一条消息
- **AND** MUST NOT 对同一条消息自动重试

#### Scenario: 停机尽力排空

- **WHEN** 应用在队列仍有消息时停机
- **THEN** 系统 MUST 在配置时限内继续处理剩余消息
- **AND** 超时后 MUST 记录未处理数量并允许丢失

### Requirement: 发布不参与调用方事务

消息发送 MUST NOT 加入调用方数据库事务，MUST NOT 在发送失败后自动重试或回滚业务数据。发送失败时系统 SHALL 抛出统一异常，调用方 MUST 自行决定向上传播、吞掉或补偿；业务提交与发送的先后顺序 MUST 由调用方保证。错误与日志 MUST NOT 包含消息体、凭据或个人信息。

#### Scenario: 事务回滚不撤回已发送消息

- **WHEN** 调用方在事务提交前发送消息，随后事务回滚
- **THEN** 已发送的消息 MUST 仍然可能被消费
- **AND** 系统 MUST NOT 提供撤回或事务回滚能力

#### Scenario: 失败信息不泄露消息内容

- **WHEN** 发送或消费失败
- **THEN** 异常消息与日志 MUST NOT 包含消息体中的凭据、令牌或个人信息
- **AND** MAY 包含主题、messageId 与失败原因

### Requirement: 主题必须稳定且带版本

主题 SHALL 采用小写分段格式并以版本段结尾（如 `audit.login.v1`），段之间使用 `.` 或 `-`，总长度 MUST 有上限。主题结构或载荷不兼容时 MUST 使用新版本主题，旧主题队列 MUST 允许自然排空。非法主题 MUST 在发送或注册监听器时被拒绝，MUST NOT 进入队列。

#### Scenario: 非法主题被拒绝

- **WHEN** 主题为空、含非法字符、段为空或缺少版本段
- **THEN** 发送或监听器注册 MUST 失败并指出非法主题
- **AND** MUST NOT 创建对应队列

#### Scenario: 版本升级隔离旧消息

- **WHEN** 消息结构不兼容并启用新版本主题
- **THEN** 新消费者 MUST 只订阅新主题
- **AND** 旧主题队列 MUST 按各自 TTL 或人工清理排空，无需迁移旧消息

### Requirement: 载荷必须 JSON 序列化并限制大小

消息载荷 MUST 通过 JSON 序列化传输，MUST NOT 使用 Java 原生序列化或信任消息中的 Java 类名。消费方 SHALL 显式声明载荷类型，未知字段 MUST 被忽略以允许生产者先行升级。系统 MUST 在发送前校验序列化后的大小上限，超限 MUST 拒绝发送。内存实现 MUST 使用与 RabbitMQ 相同的序列化路径，保证返回值隔离与序列化错误在开发期暴露。

#### Scenario: 消费方声明类型

- **WHEN** 监听器声明载荷类型并收到消息
- **THEN** 系统 MUST 按该类型反序列化载荷
- **AND** MUST NOT 依据消息头中的类名加载任意类型

#### Scenario: 未知字段向前兼容

- **WHEN** 生产者新增字段而消费者尚未升级
- **THEN** 消费者 MUST 成功反序列化并忽略未知字段

#### Scenario: 超大载荷被拒绝

- **WHEN** 序列化后的消息超过配置上限
- **THEN** 发送 MUST 抛出统一异常
- **AND** MUST NOT 截断或部分发送

#### Scenario: 内存实现同样序列化

- **WHEN** 使用 `inmemory` 发送并消费一条消息
- **THEN** 监听器 MUST 收到独立副本
- **AND** 修改该副本 MUST NOT 影响队列中的原始消息

### Requirement: 两种实现必须通过同一套契约测试

`inmemory` 与 `rabbitmq` MUST 通过同一套共享契约测试，覆盖正常发送消费、载荷保真、上下文传递、重复投递、队列满或发送失败、监听器失败策略与停机行为。RabbitMQ 用例 MUST 使用真实 broker（Testcontainers 或等价隔离环境），MUST NOT 仅使用 mock。无 Docker 导致跳过 MUST 在测试报告中明确标记，MUST NOT 视为通过。

#### Scenario: 两种实现运行同一套用例

- **WHEN** 执行共享契约测试
- **THEN** `inmemory` 与 `rabbitmq` MUST 全部通过正常路径与实现专属失败路径用例

#### Scenario: RabbitMQ 使用真实实例

- **WHEN** 执行 RabbitMQ 契约测试
- **THEN** 测试 MUST 连接隔离的真实 broker
- **AND** MUST NOT 用内存队列或 mock 替代确认、重试与死信行为

#### Scenario: 测试监听器不进入运行时

- **WHEN** 构建并启动应用
- **THEN** 仅用于验证闭环的测试监听器 MUST NOT 被装配或发布
