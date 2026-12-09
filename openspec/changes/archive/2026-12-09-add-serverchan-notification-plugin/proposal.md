# Proposal

## Why

当前系统通知只有邮件和短信（mock）两个渠道，缺少面向运维人员的移动端实时提醒能力。Server酱 Max（SCMax）提供一次 HTTP 请求即可推送到手机的固定目的地通道，适合接入为新的系统通知插件，补齐「管理员不在电脑前也能收到系统通知」的场景。

## What Changes

- 新增通知插件模块 `notification-plugin-serverchan`，实现 `SystemNotificationPlugin`，插件标识 `system_notify_serverchan`，展示名称 `ServerChan`。
- 插件声明 `requiresSystemRecipient() = false`：目的地由实例配置中的 SendKey 固定，宿主不要求系统通知收件人。
- 新增实例配置 schema：`sendKey`（必填、密钥字段、`scx-<uid>-<24位base62>` 格式）、`tags`（可选标签列表）、`timeoutMillis`（超时时间）。
- 插件从 SendKey 提取 `<uid>`，推导专属入口 `https://<uid>.max.ft07.com/v1/send`，以 Bearer 头调用 SCMax 新版推送接口。
- 将系统通知标题映射为 `title`、正文映射为 `desp`、实例标签映射为 `tags`；忽略系统通知收件人。
- 发送失败按契约映射：SendKey 格式非法返回 `INVALID_CONFIG` 且不发请求；远端 401/403 返回 `INVALID_CONFIG`；其余 HTTP 错误、限流与网络异常返回 `SEND_FAILED`。v1 不自动重试。
- 在根 `pom.xml` 与 `sso-server/pom.xml` 注册新模块依赖；插件通过 Spring Boot 自动装配被发现，宿主代码、数据库与通知 SPI 不变。

## Capabilities

### New Capabilities

- `notification-plugin-serverchan`: 定义 ServerChan Max 系统通知插件的注册形态、实例配置字段、SendKey 校验与域名推导、消息映射、HTTP 调用、错误映射与安全边界。

### Modified Capabilities

无。现有 `notification-plugin-spi` 已定义固定目的地系统通知渠道（含 ServerChan 场景），本次不改变宿主契约。

## Impact

- 新增 Maven 模块 `notification-plugin-serverchan`，依赖 `notification-plugin-core`、`spring-boot-autoconfigure`、`jackson-databind`，不引入官方 SDK 或 Web 框架。
- 修改根 `pom.xml`、`sso-server/pom.xml`。
- 不修改 `notification-plugin-core`、`NotificationService`、管理接口、数据库表结构、前端或其他通知插件。
- 运行期新增对外 HTTPS 调用：`https://<uid>.max.ft07.com/v1/send`；SendKey 作为实例密钥字段保存，不回显、不写日志、不进入前端产物。
