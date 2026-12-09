# Tasks

## 1. 模块与构建装配

- [x] 1.1 创建 `notification-plugin-serverchan` 模块与 `pom.xml`（依赖 `notification-plugin-core`、`spring-boot-autoconfigure`、`jackson-databind` 及测试依赖），并将模块加入根 `pom.xml`；运行 `mvn -q -pl notification-plugin-serverchan -am compile` 验证编译通过。
- [x] 1.2 在 `sso-server/pom.xml` 添加 ServerChan 插件依赖，验证 `mvn -q -pl sso-server -am compile` 通过，且 `mvn -q -pl sso-server dependency:tree -Dincludes=com.cu:notification-plugin-serverchan` 能看到该模块。

## 2. 配置解析与 schema

- [x] 2.1 实现 `ServerChanConfig`：解析 `sendKey`、`tags`、`timeoutMillis`，校验 `^scx-[0-9]+-[A-Za-z0-9]{24}$`、提取 uid、推导专属入口；单测覆盖合法配置、非法 Key、超时越界和默认值。
- [x] 2.2 新增 `META-INF/notification-plugin/system_notify_serverchan/schema.json`；`ServerChanSchemaTest` 验证 `pluginId`、`sendKey` 必填且为 secret、无默认值、字段类型与超时范围。

## 3. HTTP 发送

- [x] 3.1 定义 `ServerChanSender` 与 `HttpServerChanSender`，构建 Bearer 请求头和 `title`/`desp`/`tags` 请求体；用本地 `HttpServer` 测试请求路径、鉴权头、JSON 内容和 2xx 成功。
- [x] 3.2 实现状态码与超时映射：单测验证 `401`/`403` 映射 `INVALID_CONFIG`，其他非 2xx、`429`、网络异常和超时映射 `SEND_FAILED`，异常消息不含 SendKey 和正文，且失败请求只发起一次（不重试）。

## 4. 插件与自动装配

- [x] 4.1 实现 `ServerChanNotificationPlugin`（插件标识、展示名、仅系统通知、`requiresSystemRecipient=false`、忽略收件人）；单测覆盖元数据、正常发送和配置非法时不调用发送器。
- [x] 4.2 新增自动装配类与 `AutoConfiguration.imports`；`ApplicationContextRunner` 测试验证能创建插件 Bean 并暴露正确的插件标识。
- [x] 4.3 新增 ArchUnit 测试，验证插件不依赖 `com.cu.sso.server..` 或其他插件族；确认 schema 资源随模块打包。

## 5. 集成验证

- [x] 5.1 运行 `mvn -q -pl notification-plugin-serverchan checkstyle:check`，确认类级 Javadoc、`@author kewen`、`@since 2026-12-09` 和 public 方法注释齐全。
- [x] 5.2 运行 `mvn -q verify`，确认全量构建、注释校验和所有模块测试通过，且 `sso-server` 既有通知测试不受影响。

## Workflow follow-up

- 评审通过后归档本变更并同步 `notification-plugin-serverchan` 主 spec。
