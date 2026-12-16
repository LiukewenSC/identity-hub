# Spec Delta

## MODIFIED Requirements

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
