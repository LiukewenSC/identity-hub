# Spec Delta

## MODIFIED Requirements

### Requirement: 宿主 impl 只准装配模块依赖

除 `identity-hub-starter` 外，任何模块 MUST NOT 在编译期依赖宿主域 `-impl`、`identity-hub-sso-impl` 或 `identity-hub-mq-impl`。该准入 SHALL 由 Maven Enforcer 的 bannedDependencies 与各模块 ArchUnit 测试双层强制；违规 MUST 使 `mvn verify` 失败。测试作用域依赖 impl 不在此列，但测试依赖 MUST NOT 泄漏为 compile 依赖。

#### Scenario: 消费模块声明 impl 依赖被拦截

- **WHEN** 任一非 starter 模块在 pom 中声明 `identity-hub-*-impl` 的 compile 依赖并构建
- **THEN** 构建 MUST 失败且失败原因指向被禁依赖

#### Scenario: 仅 starter 的依赖树含全部 impl

- **WHEN** 查看 `identity-hub-starter` 与 `identity-hub-admin-web` 的编译依赖树
- **THEN** starter 的依赖树 MUST 包含全部宿主域 impl、平台实现模块与插件实现
- **AND** `identity-hub-admin-web` 的编译依赖树 MUST NOT 包含任何宿主域 impl 或平台实现模块

### Requirement: 依赖方向必须沿契约向下

宿主域 impl MUST 只依赖其他域的 api、`*-plugin-core` 与平台抽象 `identity-hub-core`；宿主内核 impl MUST 只依赖宿主域 api、`*-plugin-core` 与平台抽象 `identity-hub-core`（装配例外见下）；应用端（admin/portal）MUST 只依赖宿主域 api、内核 api、`*-plugin-core` 与平台抽象 `identity-hub-core`；任何模块 MUST NOT 反向依赖应用端或 starter。内核 impl 的装配例外集中列明为三项：对 `application-plugin-oidc` 配置解析器的依赖（内部客户端回环登录）、对 `authentication-plugin-email-code` 与 `authentication-plugin-sms-code` 发送端口的依赖（内核内验证码通知桥接实现）。

#### Scenario: 检查反向依赖

- **WHEN** 构建期检查全部模块的依赖图
- **THEN** MUST NOT 出现宿主域 api 依赖其 impl、应用端依赖内核 impl 或插件依赖宿主域 impl 的边

#### Scenario: 装配例外集中列明

- **WHEN** 检查内核 impl 的编译依赖
- **THEN** 允许出现的插件实现依赖 MUST 只有 `application-plugin-oidc`、`authentication-plugin-email-code` 与 `authentication-plugin-sms-code`，且守卫测试 MUST 显式列明各例外的用途

#### Scenario: 消费方只依赖平台抽象

- **WHEN** 检查任一宿主域 impl、内核 impl 或应用端模块的编译依赖
- **THEN** 其平台类依赖 MUST 只有 `identity-hub-core`
- **AND** MUST NOT 出现 `identity-hub-cache` 或 `identity-hub-mq-impl`

### Requirement: 包名必须与模块对齐且基础域统一

全部 Java 包 SHALL 使用 `com.cu.identityhub` 基础域；包根 SHALL 按模块归属对齐——平台为 `core`/`cache`/`mq`、宿主域为 `host.<域>`、内核为 `kernel`、应用端为 `admin`/`portal`、starter 为 `starter`、插件为 `plugin.<种类>`。同一包 MUST NOT 被多个模块拆分持有；MUST NOT 保留旧 `com.cu.sso` 包。

#### Scenario: 核查包名归属

- **WHEN** 按模块扫描其全部源码包名
- **THEN** 每个模块的类 MUST 位于与该模块对应的 `com.cu.identityhub` 子包内
- **AND** 仓库 MUST NOT 残留 `com.cu.sso` 包名的类型

#### Scenario: 平台实现模块包根对齐

- **WHEN** 检查 `identity-hub-cache` 与 `identity-hub-mq-impl` 的源码包
- **THEN** 二者 MUST 分别为 `com.cu.identityhub.cache` 与 `com.cu.identityhub.mq`
- **AND** MUST NOT 出现同一包被多个模块拆分持有

### Requirement: 平台模块保持零依赖抽象与独立实现分离

`identity-hub-core` SHALL 只承载跨模块共享的中立抽象（缓存、消息、异常、ID、JSON 等）且 MUST NOT 依赖 Spring/MyBatis/AMQP 实现栈；缓存的运行期实现（内存/Redis）SHALL 独立位于 `identity-hub-cache`，消息的运行期实现（内存/RabbitMQ）SHALL 独立位于 `identity-hub-mq-impl`，两者的 Bean 装配 MUST NOT 进入 core。统一响应包装 `ApiResult` 与宿主异常三件套 SHALL 归属 core。

#### Scenario: 检查 core 的依赖纯度

- **WHEN** 检查 `identity-hub-core` 的构建依赖
- **THEN** MUST NOT 包含 Spring Boot、MyBatis、Redis 客户端或 AMQP 客户端依赖
- **AND** MUST NOT 出现缓存或消息的实现类型

#### Scenario: 仅装配缓存模块即可获得 Cache Bean

- **WHEN** 进程依赖 `identity-hub-cache` 并完成自动配置
- **THEN** core 声明的 `Cache` 与 `CacheFactory` MUST 有运行期实现 Bean

#### Scenario: 仅装配消息模块即可获得发送与监听装配

- **WHEN** 进程依赖 `identity-hub-mq-impl` 并配置 `identity-hub.mq.provider`
- **THEN** core 声明的发送与监听契约 MUST 有运行期实现
- **AND** core MUST NOT 出现 AMQP 类型
