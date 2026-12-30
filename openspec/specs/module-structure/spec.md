# module-structure Specification

## Purpose

定义主工程模块的家族划分、命名与目录组织，以及 api/impl 物理分离、依赖方向、装配准入与包名对齐等结构性契约，使模块边界可由构建工具强制而非仅靠约定。

## Requirements

### Requirement: 模块按家族划分并统一命名

系统 SHALL 将模块划分为平台、宿主域、宿主内核、应用端与插件五类并按家族组织目录；宿主类模块 artifactId SHALL 统一使用 `identity-hub-` 前缀，插件模块 SHALL 保持 `<种类>-plugin-*` 命名。工程处于开发期，模块与 artifact 重命名 MUST NOT 保留旧名别名或过渡模块。

#### Scenario: 按清单核查模块家族与命名

- **WHEN** 按根聚合 pom 的模块清单逐项核查
- **THEN** 每个模块 MUST 可归入平台、宿主域、宿主内核、应用端或插件之一
- **AND** 宿主类模块 artifactId MUST 以 `identity-hub-` 开头，插件模块 MUST 以 `authentication-plugin-`、`application-plugin-` 或 `notification-plugin-` 开头

#### Scenario: 插件可按家族整组搬出

- **WHEN** 将插件家族目录移出本仓库作为独立反应堆构建
- **THEN** 插件模块 MUST 只依赖自身家族的 `*-plugin-core` 与平台模块
- **AND** MUST NOT 需要宿主域、内核或应用端模块参与构建

### Requirement: 宿主域必须以 api/impl 双模块物理分离

application、authentication、notification、user-directory、permission、dictionary、audit、file、crypto 九个宿主域 SHALL 各拆为 `-api` 与 `-impl` 两个模块。api 模块 SHALL 只承载 Service 接口、`Command`/`Query`/`Bo`/`Errors` 等中立契约；impl 模块 SHALL 承载服务实现、运行期装配，以及需要持久化时的 Repository 实现、Entity 与 Mapper。api 模块 MUST NOT 依赖 Spring/MyBatis 等实现栈。

#### Scenario: 检查 api 模块的依赖纯度

- **WHEN** 检查任一宿主域 api 模块的构建依赖与源码
- **THEN** 其依赖 MUST NOT 包含 Spring 持久化/事务实现、MyBatis 或数据库驱动
- **AND** 源码 MUST NOT 出现 `*Entity`、`*Mapper` 或 MyBatis Repository 实现类型

#### Scenario: 持久化类型只在 impl 内

- **WHEN** 检查九个宿主域 impl 模块之外的源码
- **THEN** MUST NOT 出现任一域的 `*Entity` 或 `*Mapper` 类型引用

#### Scenario: 数据字典域按契约被业务域依赖

- **WHEN** 检查 user-directory、permission 与 dictionary 域的依赖
- **THEN** user-directory 与 permission 的 impl MUST 只依赖 `identity-hub-dictionary-api`，MUST NOT 依赖其 impl
- **AND** dictionary impl MUST NOT 依赖 user-directory 或 permission 的 impl
- **AND** dictionary 域 MUST 具备 api 契约模块、impl 实现模块与自注册装配

#### Scenario: 统一加密域按契约被业务域依赖

- **WHEN** 检查 dictionary、sso 内核、starter 与 crypto 域的依赖与装配
- **THEN** dictionary impl 与 sso impl MUST 只依赖 `identity-hub-crypto-api`，MUST NOT 依赖 `identity-hub-crypto-impl`
- **AND** crypto impl MUST NOT 依赖任何业务域 impl 或插件实现
- **AND** crypto 域 MUST 具备 api 契约模块、impl 实现模块、自注册装配与 ArchUnit 边界测试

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

宿主域 impl MUST 只依赖其他域的 api、`*-plugin-core` 与平台抽象 `identity-hub-core`；宿主内核 impl MUST 只依赖宿主域 api、`*-plugin-core` 与平台抽象 `identity-hub-core`（装配例外见下）；应用端（admin/portal）MUST 只依赖宿主域 api、内核 api、`*-plugin-core` 与平台抽象 `identity-hub-core`；任何模块 MUST NOT 反向依赖应用端或 starter。内核 impl 的装配例外集中列明为三项：对 `application-plugin-oidc` 配置解析器与内部客户端验签 Bean 的依赖（内部客户端回环登录，验签实现位于 OIDC 插件内）、对 `authentication-plugin-email-code` 与 `authentication-plugin-sms-code` 发送端口的依赖（内核内验证码通知桥接实现）。Nimbus 的使用范围与插件间允许依赖边按本需求下方场景执行。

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

#### Scenario: Nimbus 只存在于 OIDC 插件

- **WHEN** 检查宿主内核与宿主域主源码对 `com.nimbusds` 的引用
- **THEN** 引用 MUST 只出现在 OIDC 插件模块（`application-plugin-oidc` 与 `authentication-plugin-oidc`）内
- **AND** 宿主内核与宿主域模块 MUST NOT 引用 Nimbus 类型，守卫测试 MUST 以禁令形式断言此约束

#### Scenario: 插件间允许边单向且唯一

- **WHEN** 检查插件族模块之间的编译依赖图
- **THEN** 允许出现的插件间边 MUST 只有 `application-plugin-oidc` 指向 `application-plugin-oauth2` 一条
- **AND** 守卫测试 MUST 显式列明该边及其用途（OIDC 共享 OAuth2 协议逻辑）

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

### Requirement: 模块必须自注册装配

每个需要向宿主提供 Bean 的模块 SHALL 通过 `META-INF/spring/...AutoConfiguration.imports` 自注册自动配置（含本模块的 MapperScan）；api 模块 MUST NOT 声明运行期 Bean。starter MUST NOT 依靠基础包组件扫描发现宿主 Bean。缺少自注册的模块在装配时 MUST 明确失败（Bean 缺失）而非静默跳过。

#### Scenario: starter 仅装配不扫描

- **WHEN** 检查 starter 入口类
- **THEN** 其装配 MUST 只来自各模块的 AutoConfiguration.imports
- **AND** MUST NOT 存在指向宿主根包的组件扫描配置

#### Scenario: 依赖某域 api 即可获得其服务 Bean

- **WHEN** 进程依赖链包含某宿主域 impl 与 starter
- **THEN** 该域 api 声明的 Service MUST 在装配期以 impl 实现注册为 Bean

### Requirement: 业务规则由域服务承载且外部行为不变

各宿主域的业务规则（实例的存在性、唯一性、不可变、系统应用保护、启停与设置项，审计事件的记录与查询等）SHALL 由域 api 的 Service 承载并由 impl 实现；admin/portal SHALL 只保留 HTTP 映射与插件 schema 校验。收口 MUST 保持 HTTP 路径、JSON 字段、错误码与登录流程语义不变。

#### Scenario: 管理面行为收口前后一致

- **WHEN** 对同一应用实例执行创建、重复创建、停用系统应用等管理操作
- **THEN** 返回的状态码、错误码与响应字段 MUST 与收口前一致

#### Scenario: 规则拒绝在域边界发生

- **WHEN** 管理端提交违反唯一性或系统保护规则的请求
- **THEN** 拒绝 MUST 由域 Service 给出稳定错误语义
- **AND** admin 层 MUST NOT 复制一份等价的 Repository 直查校验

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
