# Spec Delta

## MODIFIED Requirements

### Requirement: 依赖方向必须沿契约向下

宿主域 impl MUST 只依赖其他域的 api、`*-plugin-core` 与平台模块；宿主内核 impl MUST 只依赖宿主域 api、`*-plugin-core` 与平台模块（装配例外见下）；应用端（admin/portal）MUST 只依赖宿主域 api、内核 api、`*-plugin-core` 与平台模块；任何模块 MUST NOT 反向依赖应用端或 starter。内核 impl 的装配例外集中列明为三项：对 `application-plugin-oidc` 配置解析器的依赖（内部客户端回环登录）、对 `authentication-plugin-email-code` 与 `authentication-plugin-sms-code` 发送端口的依赖（内核内验证码通知桥接实现）。

#### Scenario: 检查反向依赖

- **WHEN** 构建期检查全部模块的依赖图
- **THEN** MUST NOT 出现宿主域 api 依赖其 impl、应用端依赖内核 impl 或插件依赖宿主域 impl 的边

#### Scenario: 装配例外集中列明

- **WHEN** 检查内核 impl 的编译依赖
- **THEN** 允许出现的插件实现依赖 MUST 只有 `application-plugin-oidc`、`authentication-plugin-email-code` 与 `authentication-plugin-sms-code`，且守卫测试 MUST 显式列明各例外的用途
