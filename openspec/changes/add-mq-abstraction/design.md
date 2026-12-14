# Design

## Context

工程已有统一的缓存先例：SPI 位于 `identity-hub-core`，内存/Redis 实现与装配位于 `identity-hub-cache`，通过 `identity-hub.cache.provider` 显式选择。当前没有任何消息中间件、异步执行器或 outbox；登录、管理操作、通知发送与审计日志全部同步执行。模块边界由 Enforcer 与 ArchUnit 强制，`identity-hub-*-impl` 只允许 `identity-hub-starter` 依赖；`identity-hub-core` 必须保持零框架依赖。

约束：Java 21、Spring Boot 4.1.2、Jackson 3（`tools.jackson`）、MySQL 8、Redis（生产）。当前系统为单租户，缓存 key 中租户固定为 `0`，因此消息主题与队列命名不引入租户段。

## Goals / Non-Goals

**Goals:**

- 用一套 SPI 覆盖「发送一条消息」与「处理一条消息」，业务方不接触确认、重试、死信、线程池。
- 同一模块内提供 RabbitMQ 与 inmemory 两套实现，通过配置切换，测试共用一套契约。
- 以 RabbitMQ 为语义基准：至少一次、持久化、发布确认、有界重试、死信。
- 明确 inmemory 的能力边界：进程内、有界、不防丢失、异常只记日志。
- 保持模块边界与 core 纯度，不引入 `mq-api` 中间模块。

**Non-Goals:**

- 发布订阅/扇出、RPC/Future、顺序保证、恰好一次、延迟/定时消息。
- 参与调用方事务或实现 outbox。
- 插件 scoped 命名空间；v1 不向插件提供隔离视图。
- 生产消费者（异步审计）。本变更只做基建、契约测试与测试监听器。

## Decisions

### D1: SPI 放 `identity-hub-core`，不新增 `identity-hub-mq-api`

`identity-hub-core` 新增 `com.cu.identityhub.core.mq` 包，只放契约与值对象。理由：

- 与缓存先例一致，平台能力 SPI 只有一种组织方式。
- 所有业务模块与插件已经依赖 core，发送方无需新增 pom 依赖。
- 独立 `mq-api` 仍要依赖 core 承载 `IdentityHubException`，拿不到真正独立的制品，只多一条依赖边和一个模块。
- 当前无外部复用、独立发版或「插件编译期不可见」需求。

备选：`identity-hub-mq-api` + `identity-hub-mq-impl`。否决原因如上；若未来出现外部复用、独立版本或插件隔离需求，再按「core 中平台 SPI 超过三个」统一抽 `*-api`，而不是只拆 MQ。

**拆分触发条件**写入本设计，后续变更引用：MQ 被 identity-hub 之外复用；插件必须编译期看不到 MQ；MQ SPI 需要独立发版节奏；平台能力 SPI 出现第三个并形成 `*-api` 模式。

### D2: 实现模块单模块双实现

`host/identity-hub-mq-impl` 同时承载 inmemory 与 RabbitMQ，通过 `identity-hub.mq.provider` 在装配期二选一，和 `CacheConfiguration` 的 `switch` 同构。

备选：`mq-inmemory` 与 `mq-rabbitmq` 两个模块。否决原因：两个模块都只被 starter 依赖，拆开后要多一套 Enforcer、ArchUnit、自动配置与依赖声明；Spring AMQP 只进一个模块的目标用单模块同样能达到。若未来实现数量增长或需要独立发版，再拆。

### D3: 任务队列模型，一主题一队列

v1 只支持竞争消费：每个主题一个持久化队列，同一应用的多个实例订阅同名队列，消息只被其中一个实例处理。不做 fanout、不做每消费者独立队列。

备选：发布订阅（fanout exchange，每个订阅者一份）。否决原因：当前首个场景是异步任务与审计落库，语义是「工作交给一个消费者」；扇出会引入订阅者生命周期、队列自动删除、广播丢失等额外契约。

### D4: SPI 形状

```java
@FunctionalInterface
public interface MessagePublisher {
    PublishReceipt publish(OutboundMessage message);
}

public interface MessageListener<T> {
    String topic();
    Class<T> payloadType();
    void onMessage(InboundMessage<T> message) throws Exception;
}

public record OutboundMessage(String topic, Object payload, MessageContext context) {}
public record InboundMessage<T>(String messageId, String topic, MessageContext context, T payload) {}
public record MessageContext(Instant occurredAt, String actorId, String traceId, Map<String, String> headers) {}
public record PublishReceipt(String messageId, Instant acceptedAt) {}
```

关键点：

- 监听器由实现层回调，业务不轮询、不接触 ack/nack。确认与重投完全下沉。
- `MessageContext` 显式携带 `occurredAt`、`actorId`、`traceId`、`headers`；不读取 ThreadLocal、请求作用域或安全上下文。异步线程没有任何隐式状态。
- 监听器以 Bean 声明，装配期收集；同一主题重复声明直接启动失败。容器并发通过配置表达，不通过注册多个监听器表达。
- 不提供 `MqFactory.scoped(...)`。插件 v1 不接入 MQ；接入时再补命名空间约束。
- `MqException` 沿用缓存的异常形状：`MQ_UNAVAILABLE` + `ErrorCategory.SYSTEM`，对外文案 `Service temporarily unavailable`。非法主题按项目惯例抛 `IllegalArgumentException`；队满、序列化失败、确认超时抛 `MqException`。

备选：注解式 `@MqListener(topic=...)`。否决原因：注解需要 Spring 或自定义扫描器，SPI 不再是纯 Java；接口 + Bean 更易测试。

### D5: messageId 使用 UUID，不复用雪花

消息 ID 是投递与幂等的关联符，不进入数据库主键，也不要求时序。`SnowflakeIdGenerator` 的 Bean 由 `identity-hub-sso-impl` 定义；mq-impl 若自建同 worker/datacenter 的生成器，会与持久化生成器在同一毫秒产生重复 ID。UUID 无协调成本，Rabbit 的 `messageId` 属性与 JSON 信封都能承载。

若未来需要可排序的消息 ID，应让 mq-impl 注入宿主的共享 `SnowflakeIdGenerator` Bean，而不是新建实例。

### D6: 线上格式为 JSON 信封，消费方声明类型

Rabbit 消息体是完整信封：

```json
{
  "messageId": "8f14e45f...",
  "topic": "audit.login.v1",
  "occurredAt": "2026-12-14T09:30:00Z",
  "actorId": "10001",
  "traceId": "...",
  "headers": {"source": "admin"},
  "payload": { "userId": "10001", "result": "SUCCESS" }
}
```

- `MessageProperties.messageId` 同步设置，便于 broker 侧排查；`contentType` 为 `application/json`。
- 不写 `__TypeId__`，不信任消息中的 Java 类名；消费方通过 `payloadType()` 声明类型，实现从信封的 `payload` 节点绑定。
- MQ 使用独立的 `ObjectMapper` 副本（复制应用主 mapper），只对 MQ 关闭未知字段失败；不修改全局 Jackson 配置。
- 序列化后统一校验大小上限（默认 256 KiB），超限拒绝发送。
- inmemory 同样走序列化/反序列化，保证返回值隔离，并让序列化错误在开发期暴露。

备选：元数据放 AMQP properties/headers，消息体只放 payload。否决原因：头类型映射与长度限制更复杂，inmemory 与 Rabbit 需要两套元数据路径，契约测试难以完全对齐；JSON 信封让两种实现共用同一编解码。

### D7: RabbitMQ 拓扑与发送确认

命名规则（`topicPrefix` 默认 `ih.mq`）：

```
exchange:  ih.mq.exchange        (direct, durable)
queue:     ih.mq.<topic>.q       (durable)
dlx:       ih.mq.dlx             (direct, durable)
dlq:       ih.mq.<topic>.dlq     (durable)
routing:   <topic>               exchange -> queue
dead key:  <topic>.dead          dlx -> dlq
```

- `RabbitTemplate` 开启 `publisher-confirm-type: correlated`、`publisher-returns: true`、`mandatory=true`；发送时携带 `CorrelationData` 并等待确认，超时（默认 5s）、nack 或 return 都抛 `MqException`。
- 发送前校验本实例已注册该主题（`RabbitTopicRegistry`），未注册直接抛 `MqException`。原因：实测 broker 的 `basic.return` 可能晚于 publisher confirm 回调，单靠返回回调无法在发送线程稳定判定不可路由；注册表覆盖主题未声明这一常见错误，运行期队列被删除仍由返回回调记录 WARN。
- 消息 `deliveryMode=PERSISTENT`；队列、交换机、DLQ 均 durable。
- 启动时声明全部拓扑；声明失败使启动失败，不允许「先跑起来，稍后再建队列」。
- 队列与交换机名称是运维契约，修改前缀等同于迁移，需在发布说明中标注。

### D8: RabbitMQ 消费、重试与死信

- `SimpleRabbitListenerContainerFactory`：`AcknowledgeMode.AUTO`，`defaultRequeueRejected=false`，`prefetch` 默认 20，并发默认 1、上限默认 4。
- 每个主题一个容器，监听器正常返回后由容器确认；抛出异常时由 `RetryInterceptor` 做无状态重试（默认 3 次、初始 1s、倍率 2），耗尽后由 recoverer 投递到该主题的 DLQ。
- 不使用 RabbitMQ 延迟插件；退避在消费线程内完成，简单可预测。重试期间进程崩溃，原消息会重新投递，符合至少一次。
- 不承诺顺序：并发、重试、DLQ 都会改变顺序；需要顺序的场景不在 v1 范围。
- 消费者幂等是调用方义务；审计类消费者应以 `messageId` 建唯一约束。

备选：`defaultRequeueRejected=true` 无限重投。否决原因：毒消息会占满消费者并阻塞队列；必须有上限与死信落点。

### D9: InMemory 实现

- 每主题一个 `LinkedBlockingQueue`，容量默认 1000；`offer` 失败抛 `MqException` 并记 WARN，不淘汰、不阻塞。
- 固定 worker 线程池（默认 2），从各主题队列取消息；不保证顺序。
- 监听器异常只记 ERROR（topic、messageId、异常摘要），继续下一条，不重试。
- 停机时停止接收，尽力在 `drain-timeout`（默认 5s）内处理剩余消息，超时记录丢弃数量。
- 进程内、单实例语义：多实例部署时各实例队列互不可见，进程退出即丢消息。启动日志必须明确告警。

### D10: 配置与生产约束

```yaml
identity-hub:
  mq:
    provider: inmemory            # 必填，无默认；inmemory | rabbitmq
    topic-prefix: ih.mq
    max-payload-bytes: 262144
    publish-confirm-timeout: 5s
    inmemory:
      capacity: 1000
      worker-threads: 2
      drain-timeout: 5s
    rabbitmq:
      retry:
        max-attempts: 3
        initial-interval: 1s
        multiplier: 2
      prefetch: 20
      concurrency: 1
      max-concurrency: 4
spring:
  rabbitmq:                       # 连接沿用 Spring Boot 标准配置
    host: ${...}
    port: ${...}
    username: ${...}
    password: ${...}
```

`provider` 缺失或非法启动失败，运行期不回退。本地 `application.yml` 用 `inmemory`，`application-prod.yml` 用 `rabbitmq`。

**生产允许 inmemory，但启动 WARN**。这与缓存「prod 禁 memory」刻意不同：缓存存的是认证状态，多实例分裂会导致越权；inmemory 丢的是事件，风险类别是「消息可能丢失」，且用户明确要求服务简单单实例部署。显式配置 provider 保证这是有意识的选择，而不是默认值。

### D11: 失败语义与调用方责任

- 发送失败抛 `MqException`；不自动重试、不回滚业务数据、不参与 `@Transactional`。
- 业务提交与发送的先后由调用方保证；需要强一致时另做 outbox，不在本变更。
- 审计类调用方应捕获 `MqException` 并记日志，不能因为异步通道故障阻断登录或管理操作；是否吞掉由调用方决定。
- 异常与日志只允许出现主题、messageId、尝试次数与失败原因，不得出现消息体、凭据、令牌或个人信息。

### D12: 模块落位与装配

```
host/
  identity-hub-core/                 + core.mq（9 个 JDK-only 类型）
  identity-hub-mq-impl/              新模块
    com.cu.identityhub.mq
      MqConfiguration                provider 开关 + 监听器注册
      MqProperties                   identity-hub.mq.*
      MqProvider                     INMEMORY | RABBITMQ
      MqMessageCodec                 JSON 信封编解码 + 大小校验
      InMemory*                      有界队列、worker、drain
      Rabbit*                        模板、拓扑声明、容器、重试、DLQ
    META-INF/spring/...AutoConfiguration.imports
apps/identity-hub-starter/           增加 identity-hub-mq-impl 依赖
```

- `mq-impl` 的 leaf pom 声明 `enforce-impl-ban`，与 cache 相同。
- 新增 ArchUnit：`mq` 包不得依赖宿主域/插件 impl；kernel 与各域 impl 不得依赖 `com.cu.identityhub.mq..`。
- `CacheCoreArchitectureTest` 改名为 `CoreArchitectureTest`，禁令清单补全为禁止依赖任意项目模块与 AMQP 客户端。
- core 的 pom 零改动；`spring-boot-starter-amqp` 只出现在 `mq-impl`。

### D13: 契约测试

- `mq-impl` 的测试源码提供 `MqContractTest` 抽象基类，inmemory 与 Rabbit 各自继承。
- 共享用例：正常发送消费、载荷保真（UTF-8/嵌套 record/Instant）、上下文保留、重复发布产生两次消费、非法主题、超大载荷、序列化副本隔离、停机行为。
- 实现专属用例：inmemory 队满拒绝、监听器异常只记录不重试、drain 超时；Rabbit 发布失败、重试次数、死信落点、DLQ 可读、消费者并发下每条消息只处理一次。
- Rabbit 使用 `RabbitMQContainer`（Testcontainers 1.20.4，与 cache 一致）；`disabledWithoutDocker = true`。本地跳过必须在测试报告中可见，不能当作通过。
- 测试监听器只存在于测试源码，由测试配置显式注册；生产自动配置不扫描测试类。

### D14: 暂不做 Future/RPC

`publish` 返回 `PublishReceipt`（messageId + acceptedAt），不返回 `Future`。请求-回复需要 reply queue、correlation 映射、超时、孤儿回包清理，并把监听器变成有返回值，等于第二套契约；与「异步后与主流程无关」的定位冲突。若未来确需等待结果，优先用「业务状态表/缓存 + 关联 ID 轮询」；MQ RPC 另开变更。

## Risks / Trade-offs

- **发布确认增加延迟**：publish 最长等待 5s。缓解：超时可配；请求链路中的调用方必须捕获异常并降级为日志，不能阻断主流程。
- **至少一次意味着重复**：消费者必须幂等。缓解：审计表以 messageId 建唯一约束；文档明确重复是正常现象。
- **inmemory 丢消息**：进程崩溃、重启、队满、停机超时都会丢。缓解：启动 WARN、文档标注、生产推荐 Rabbit；单实例简单部署明确接受该风险。
- **无事务导致幽灵消息**：提交前发送、事务回滚后消息仍会投递。缓解：约定「先提交、后发送」；需要强一致时用 outbox，后续变更实现。
- **RabbitMQ 成为第三个外部依赖**：部署、健康检查、口令轮换、TLS 都要纳入。缓解：本地默认 inmemory；prod 通过 `spring.rabbitmq.*` 环境变量配置；健康检查接入现有 `management.health`。
- **DLQ 需要运维**：死信不会自动重放。缓解：v1 只要求可读与告警；重放工具列入后续。
- **Testcontainers 本地跳过**：无 Docker 时 Rabbit 契约未验证。缓解：CI/本地有 Docker 时必须跑；测试报告显式标记跳过。
- **core 概念面增长**：MQ SPI 进入 core。缓解：只允许契约与值对象；出现拓扑、配置、编解码、scoped 等实现性内容即触发拆分评估。
- **队列命名是运维契约**：改前缀或主题等于迁移。缓解：命名规则写入文档；发布说明标注。

## Migration Plan

1. 新增模块与 core SPI，本地默认 `inmemory`，现有行为不变。
2. 生产配置切换到 `rabbitmq`，首次启动声明队列、交换机与 DLQ；无历史消息需要迁移。
3. 回滚：将 `identity-hub.mq.provider` 切回 `inmemory` 或回退部署；Rabbit 中未消费消息保留，恢复后可继续消费。切换窗口内新消息会丢失，需在发布说明中注明。
4. 本变更不新增数据库表、不修改现有表；审计消费者与审计表留给后续变更。

## Open Questions

- 每主题的重试次数、并发与 prefetch 覆盖：v1 用全局默认，出现差异化需求再加。
- DLQ 重放工具与告警阈值：v1 只保证死信可读，运维流程后续补。
- 插件接入 MQ 的命名空间隔离：等第一个插件场景出现再设计，避免现在引入无人使用的 scoped 契约。
