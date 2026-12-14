# Proposal

## Why

登录、管理操作和通知发送目前全部同步执行，审计只有结构化日志，缺少一条把非关键工作移出主流程的通道。后续的异步审计与异步任务需要先有统一的发送/消费契约，否则每个场景都会各自起线程池、各自处理失败，无法统一测试和运维。

## What Changes

- 在 `identity-hub-core` 新增 `core.mq` 包：一个发送接口、一个监听接口、消息上下文/入站出站消息/发布回执、主题校验、统一异常；不引入任何框架依赖。
- 新增平台模块 `host/identity-hub-mq-impl`，同一模块提供两套实现：`inmemory`（进程内有界队列，面向开发与单实例部署）与 `rabbitmq`（生产，至少一次）。通过 `identity-hub.mq.provider` 显式选择，缺失或非法配置启动失败，不静默回退。
- 语义以 RabbitMQ 为准：持久化队列与消息、publisher confirm、确认与重投由实现承担，不向业务暴露 ack/nack；handler 失败有界重试后进入死信队列。`inmemory` 只保证正常路径处理一次，其余失败记录 ERROR 日志，不做重试与持久化。
- 不参与调用方事务、不保证顺序、不做发布订阅/扇出、不做 RPC。发布失败抛统一异常，由调用方决定是否吞掉。
- 提供共享契约测试套件：`inmemory` 常跑，RabbitMQ 使用 Testcontainers（无 Docker 自动跳过）；测试源码内提供一个仅用于验证发布-消费闭环的监听器，不随包发布。
- 同步更新 `module-structure` 规格、Enforcer/ArchUnit 边界、starter 装配、本地与 prod 配置、README 依赖归属表与共享内核规范。

## Capabilities

### New Capabilities

- `mq-abstraction`: 统一消息发送/消费契约、实现选择、RabbitMQ 至少一次与 inmemory 尽力而为语义、发布确认与失败处理、主题与消息上下文规范、契约测试要求。

### Modified Capabilities

- `module-structure`: 平台家族新增 `identity-hub-mq-impl`，明确其包根、依赖准入与「只有 starter 可依赖实现模块」的禁令覆盖范围。

## Impact

- 代码：`identity-hub-core` 新增 `core.mq`；新增 `host/identity-hub-mq-impl`；`identity-hub-starter` 增加装配依赖；`CacheCoreArchitectureTest` 扩展为覆盖全部项目模块的 core 边界测试。
- 依赖：`spring-boot-starter-amqp` 只进入 `mq-impl`，core 保持零框架依赖；测试依赖仅 `mq-impl` 使用。
- 配置：新增 `identity-hub.mq.*`；本地默认 `inmemory`，prod 默认 `rabbitmq`；Rabbit 连接沿用 `spring.rabbitmq.*` 与环境变量，不新增明文口令。
- 运维：生产新增 RabbitMQ 实例、业务队列与死信队列、连接健康检查；`inmemory` 启动时明确告警「消息可能丢失、仅限单实例」。
- 非目标：异步审计消费者、审计表、登录钩子、发布订阅、RPC/Future、顺序保证、outbox、延迟/定时消息。
