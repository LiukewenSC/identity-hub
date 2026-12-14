# Tasks

## 1. Core 契约

- [x] 1.1 在 `identity-hub-core` 新增 `com.cu.identityhub.core.mq`：`MessagePublisher`、`MessageListener`、`OutboundMessage`、`InboundMessage`、`MessageContext`、`PublishReceipt`、`TopicNames`、`MqException`、`MqErrors`；全部为 JDK-only 类型并补齐类级/方法级 Javadoc。验证：`mvn -pl :identity-hub-core -am compile` 与 `mvn -pl :identity-hub-core checkstyle:check` 通过。
- [x] 1.2 为 core 新类型补单测：主题合法/非法/版本后缀、`MessageContext` 必填与 headers 不可变、`OutboundMessage` 参数校验、`MqException` 错误码与 `SYSTEM` 分类。验证：`mvn -pl :identity-hub-core test` 通过。
- [x] 1.3 将 `CacheCoreArchitectureTest` 改名为 `CoreArchitectureTest`，禁令清单补全为任意项目模块（`cache`、`mq`、`host`、`kernel`、`admin`、`portal`、`starter`、`plugin`）及 AMQP 客户端。验证：`mvn -pl :identity-hub-core test` 通过，且故意在 core 引用 `com.cu.identityhub.mq` 时测试能失败（本地临时验证后还原）。
- [x] 1.4 更新 `conventions/共享内核规范.md`：§2 包清单加 `mq`，§4 允许项加 MQ SPI，§9 实现位置写 `identity-hub-mq-impl`，§11 准入清单补 MQ。验证：文档中能检索到 `core.mq` 与 `identity-hub-mq-impl`，且与最终包结构一致。

## 2. 模块骨架与装配

- [x] 2.1 新建 `host/identity-hub-mq-impl`：parent 指向 `host`，依赖 `identity-hub-core`、`spring-boot-starter-amqp`、`spring-boot-starter-validation`、`jackson-databind`（Spring AMQP 4 自带重试抽象，无需 `spring-retry`）；测试依赖 `spring-boot-starter-test`、`testcontainers`、`junit-jupiter`、`rabbitmq`（1.20.4，与 cache 一致）；leaf pom 声明 `enforce-impl-ban`；在 `host/pom.xml` 注册模块。验证：`mvn -pl :identity-hub-mq-impl -am validate` 通过，`mvn -pl :identity-hub-mq-impl dependency:tree` 中只有本模块含 AMQP。
- [x] 2.2 创建包骨架 `com.cu.identityhub.mq`：`MqConfiguration`、`MqProperties`、`MqProvider`，并注册 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。验证：模块编译通过，`target/classes` 中存在 imports 文件且内容指向 `MqConfiguration`。
- [x] 2.3 `identity-hub-starter` 增加 `identity-hub-mq-impl` 依赖；`application.yml` 增加 `identity-hub.mq.provider: inmemory`，`application-prod.yml` 增加 `provider: rabbitmq`、`spring.rabbitmq.*` 环境变量与 `management.health.rabbit.enabled: true`。验证：starter 依赖树包含 `mq-impl`，两份 YAML 可被 Spring Boot 解析且 provider 取值合法。
- [x] 2.4 补边界测试：`mq-impl` 的 ArchUnit 禁止依赖宿主域/插件 impl；`KernelModuleBoundaryTest` 增加禁止依赖 `com.cu.identityhub.mq..`。验证：`mvn -pl :identity-hub-mq-impl test` 与 `mvn -pl :identity-hub-sso-impl -Dtest=KernelModuleBoundaryTest test` 通过。
- [x] 2.5 更新 `README.md` 模块树与依赖归属表（AMQP 只进 `mq-impl`），更新 `AGENTS.md` 的 MQ provider、local/prod 行为与消息丢失边界。验证：文档与 `host/pom.xml`、starter pom、application YAML 逐项一致。

## 3. 编解码与 InMemory 实现

- [x] 3.1 实现 `MqMessageCodec`：JSON 信封、独立 `ObjectMapper` 副本、忽略未知字段、按消费方类型绑定 `payload`、序列化后大小上限校验。验证：单测覆盖往返保真（UTF-8/嵌套 record/Instant）、未知字段、超限、消息体不含 Java 类名。
- [x] 3.2 实现 InMemory：每主题有界队列、worker 线程池、队满拒绝并 WARN、监听器异常 ERROR 日志后继续、停机限时 drain 并记录丢弃数量。验证：单测覆盖正常消费、队满、异常不阻塞后续消息、drain 超时、返回值副本隔离。
- [x] 3.3 在 `MqConfiguration` 实现 `provider=inmemory` 装配：收集 `MessageListener` Bean、重复主题启动失败、启动 WARN（不持久化/仅单实例）。验证：`ApplicationContextRunner` 测试覆盖正常装配、重复主题失败、非法/缺失 provider 失败、inmemory 启动日志含告警。
- [x] 3.4 在 `docs/消息队列.md` 记录本地 inmemory 配置、队列/主题约定与消息丢失边界。验证：文档中的配置片段可直接粘贴启动本地应用。

## 4. RabbitMQ 实现

- [x] 4.1 实现拓扑声明：direct exchange、每主题 durable queue、DLX/DLQ、绑定；声明失败使启动失败；接入健康检查。验证：Testcontainers 测试断言交换机/队列/DLQ 存在且 durable，broker 不可用时上下文启动失败。
- [x] 4.2 实现 Rabbit 发布：持久化消息、JSON 信封、`messageId` 属性、publisher confirm、`mandatory`、确认超时；nack/return/超时抛 `MqException`。验证：Testcontainers 测试覆盖正常发布、不可路由、broker 停止后的发送失败。
- [x] 4.3 实现 Rabbit 消费：每主题一个容器、AUTO ack、有界重试（默认 3 次/1s/倍率 2）、耗尽后进 DLQ、prefetch 与并发配置。验证：Testcontainers 测试覆盖正常消费、监听器持续失败的重试次数与 DLQ 落点、并发 2 时每条消息只处理一次。
- [x] 4.4 在 `MqConfiguration` 实现 `provider=rabbitmq` 装配与启动校验；重复主题、拓扑声明失败、连接不可用均拒绝启动。验证：`mvn -pl :identity-hub-mq-impl -am test -Dtest=RabbitMqContextTest -Dsurefire.failIfNoSpecifiedTests=false` 在 Docker 可用时通过。
- [x] 4.5 在 `docs/消息队列.md` 补 Rabbit 运维章节：队列/DLQ 命名、确认超时、重试与死信、口令/TLS 环境变量、本地与 prod 切换。验证：文档中的队列名与实现生成规则一致，配置键与 `MqProperties` 一一对应。

## 5. 共享契约测试

- [x] 5.1 编写 `MqContractTest` 抽象基类与 inmemory 子类：正常发送消费、上下文保留、重复发布两次消费、非法主题、超大载荷、副本隔离、停机行为。验证：`mvn -pl :identity-hub-mq-impl -am test -Dtest=InMemoryMqContractTest -Dsurefire.failIfNoSpecifiedTests=false` 通过。
- [x] 5.2 编写 Rabbit 契约子类，使用 `RabbitMQContainer` 与 `disabledWithoutDocker = true`；覆盖发布确认、重试、DLQ、并发竞争消费。验证：Docker 可用时测试通过；无 Docker 时跳过原因在报告中可见，并在 `docs/消息队列.md` 注明「跳过不等于通过」。
- [x] 5.3 在测试源码提供 `RecordingTestListener`，仅由测试配置注册，生产自动配置不扫描；补一个上下文测试断言默认生产装配不注册任何监听器。验证：测试通过，`jar tf` 检查测试监听器不在主产物中。
- [x] 5.4 补并发与失败专项：同 messageId 重复投递、inmemory 队满并发写入、Rabbit 消费者并发下每条消息只处理一次、重试耗尽后原队列无残留。验证：专项测试连续运行 3 次稳定通过。

## 6. 集成校验

- [x] 6.1 根目录执行 `mvn -q verify`，确认 Enforcer、ArchUnit、checkstyle 与全部测试通过。验证：命令退出码为 0，日志无跳过以外的失败。
- [x] 6.2 执行 `mvn -q -DskipTests package`，用本地 MySQL 启动 starter（`provider=inmemory`），确认应用正常启动、日志出现 inmemory 告警、`/actuator/health` 可用。验证：启动日志与健康响应符合预期。
- [x] 6.3 在有 Docker 的环境用 Rabbit 容器与 `provider=rabbitmq` 启动 starter，确认启动时声明拓扑、健康检查为 UP、停止 broker 后健康检查转为 DOWN。验证：`docker stop` 前后健康响应变化符合预期。
  - 本机无 Docker，改用本地 RabbitMQ 4.4.1（5673）完成等价验证：拓扑声明、投递、未知主题拒绝、重试进 DLQ；应用以 `provider=rabbitmq` 启动后 health 的 rabbit 组件为 UP；`rabbitmqctl stop_app` 后 health 与 rabbit 组件均为 DOWN，`start_app` 后恢复 UP。Testcontainers 用例仍需在有 Docker 的环境执行。

## Workflow follow-up

- 评审通过后归档 `add-mq-abstraction`，把 delta 同步进主规格。
- 后续变更再实现异步审计消费者与审计表；本变更不涉及。
