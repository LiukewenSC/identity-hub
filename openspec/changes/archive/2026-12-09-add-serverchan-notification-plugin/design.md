# Design

## Context

通知子系统已经具备稳定的插件 SPI：`NotificationPlugin` 声明元数据，能力接口区分用户通知与系统通知，实例配置以不透明 `attributes` JSON 交给插件解释，宿主只做 schema 驱动的通用校验和发送编排。`SystemNotificationPlugin` 与 `notification-plugin-spi` 规范已经明确把 ServerChan 作为「固定目的地、不需要系统收件人」的示例，因此本变更不需要修改宿主契约。

Server酱 Max 侧的事实（来自官方文档）：

- SendKey 格式为 `scx-<uid>-<24位base62>`，严格区分大小写。
- 专属推送入口为 `https://<uid>.max.ft07.com/v1/send`，域名必须与 Key 所属 uid 匹配。
- 推荐 `Authorization: Bearer <SendKey>`，JSON 体包含 `title`（必填，超 100 字截断）、`desp`（Markdown，最大 32 KB）、`short`、`tags`。
- 无 Java 官方 SDK；限流和防火墙错误返回 429，并携带 `Retry-After`。

## Goals / Non-Goals

**Goals:**

- 新增一个与 email / sms 同构的通知插件模块，零宿主代码改动即可出现在管理面。
- 管理员按现有通知源模型配置 SendKey，测试发送、启用/禁用、设为系统默认源的行为与其他渠道一致。
- SendKey 只以密钥字段存在，不回显、不写日志、不进入前端产物。
- 失败语义可预测：配置问题返回 400，传输问题返回 500。

**Non-Goals:**

- 不实现用户通知（收件人不能是 SendKey 这类凭据）。
- 不支持 SCT / SC3 / PushDeer 旧 Key 和兼容接口。
- 不支持 ActionMotion、附件、HTML、批量收件人、模板渲染。
- 不改变 `notification-plugin-core`、`NotificationService`、管理接口和数据库表。
- 不做自动重试、异步队列或投递补偿。

## Decisions

### 1. 只实现系统通知能力，`requiresSystemRecipient = false`

ServerChan 的目的地由实例中的 SendKey 固定，业务调用方没有合理的「收件人」语义；如果让用户通知把 SendKey 当收件人传递，等于把凭据放进业务参数。实现 `SystemNotificationPlugin` 并声明不需要系统收件人，正好复用现有「固定目的地渠道」分支。

替代方案：同时实现 `UserNotificationPlugin`，把收件人解释为 SendKey。否决原因：凭据不应作为收件人流转，且用户目录没有、也不应有该字段。

### 2. 插件从 SendKey 推导推送域名，不额外配置 uid 或 URL

`sendKey` 是唯一必填字段，插件用 `^scx-[0-9]+-[A-Za-z0-9]{24}$` 提取 uid 并拼接 `https://<uid>.max.ft07.com/v1/send`。这样从结构上消除 `host_mismatch`，也避免管理员填错 uid。

替代方案：单独配置 `uid` 或 `apiBaseUrl`。否决原因：多一个可能与 Key 不一致的字段；允许任意 URL 还会把管理面配置变成 SSRF 入口。

### 3. 使用 JDK `HttpClient` 直调，不引入官方 SDK 或 Spring Web

SCMax 没有 Java SDK；官方文档的直调方式足够简单。JDK 21 自带 `HttpClient`，插件模块只需 `notification-plugin-core`、`spring-boot-autoconfigure` 和 `jackson-databind`，与短信插件的最小依赖风格一致。

替代方案：`RestClient` / `WebClient`。否决原因：为一个固定端点引入 Web 框架依赖，收益不足以抵消插件模块的独立性约束。`HttpClient` 本身线程安全，可在自动装配中创建一次复用。

### 4. 发送器抽象与配置解析分离，HTTP 入口可注入

沿用邮件插件的 `Sender` 抽象：

- `ServerChanConfig`：解析并校验 `attributes`，产出不可变配置。
- `ServerChanSender`：发送策略接口，便于插件测试替换。
- `HttpServerChanSender`：用 `HttpClient` 实现请求与状态码映射。
- 端点解析作为构造参数注入，生产使用标准实现，测试可指向本地 `HttpServer`，避免真实网络。

### 5. 消息映射：title -> title，content -> desp，忽略 recipient

`short` 不传，让 App 使用正文预览；标签来自实例配置而非消息，因为系统通知消息没有标签字段。正文原样作为 `desp`，不做 Markdown 转换或模板渲染。标题和正文的长度边界交给 SCMax：标题超长由服务端截断，正文超 32 KB 由服务端拒绝并映射为 `SEND_FAILED`。

### 6. 错误映射与不重试

- 本地 SendKey 格式非法：`INVALID_CONFIG`，不发请求。
- HTTP `401` / `403`：`INVALID_CONFIG`，提示管理员 Key 无效、停用或账号受限。
- 其他非 2xx、`429`、网络异常、超时：`SEND_FAILED`。
- 不自动重试。系统通知重复投递的代价高于漏发；429 只记录状态码和 `Retry-After` 数值。

替代方案：按 `Retry-After` 自动退避重试。否决原因：没有幂等键，重试会产生重复消息；v1 保持简单。

### 7. 安全与日志边界

- `sendKey` 标记 `secret`，schema 不提供默认值；管理面只返回已配置状态。
- 请求只使用 Header 鉴权，Key 不出现在 URL、查询参数或请求体。
- 异常消息只使用契约错误定义；发送失败细节只包含 HTTP 状态码和 `Retry-After` 数值。
- 不记录请求头、响应体、消息正文或收件人。

## Risks / Trade-offs

- **SendKey 明文落库** → 这是宿主现有 `attributes` 存储的既有限制（SMTP 密码同样如此）。本次通过密钥字段、不回显、不写日志收敛暴露面；后续若引入配置加密，所有密钥字段统一受益。
- **严格 Key 正则可能随 SCMax 格式演进而失效** → 正则集中在配置解析器和 schema 两处，保持同一常量语义；格式变化时同步修改并补测试。严格校验换来保存期就能发现错误。
- **32 KB 正文上限可能导致发送失败** → 不静默截断，失败按 `SEND_FAILED` 返回；系统通知正文通常远小于该上限。
- **429 不重试会丢消息** → 系统通知是提醒而非事务消息；管理员可在限流窗口后重新测试或重发。日志保留状态码便于排查。
- **远端 401/403 映射为 400 可能被理解为本地配置格式错误** → 错误码 `INVALID_NOTIFICATION_SOURCE_CONFIG` 对「Key 无效/停用」仍然成立，且比 500 更能指引管理员检查 Key。
- **无 ActionMotion** → 明确列为 Non-Goal；未来若需要，新增可选 `actionUrl` 配置并单独变更 spec。

## Migration Plan

1. 新增模块并加入根 `pom.xml` 与 `sso-server/pom.xml`。
2. 重新构建部署；启动后管理面自动出现 `ServerChan` 插件分组。
3. 管理员创建实例、执行测试发送、按需启用并设为系统通知默认源。
4. 无数据库迁移。回滚时移除 `sso-server` 对该模块的依赖即可；已有实例记录会因插件未加载被标记为插件不可用，不影响其他渠道。
