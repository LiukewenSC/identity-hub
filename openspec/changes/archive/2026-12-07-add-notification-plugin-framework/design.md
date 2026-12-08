# Design

## Context

系统已有两套插件族：`authentication-plugin-core` 管理认证源插件，`application-plugin-core` 管理应用协议插件。宿主 `sso-server` 负责实例表、schema 驱动的配置校验、管理 API 和公开流程编排。邮箱/短信验证码的发送能力目前仍在认证插件内部，分别由 `SmtpEmailCodeSender` 和 `MockSmsCodeSender` 承担。

通知服务是第三套插件族，定位与认证源插件一致，但约束不同：渠道由插件表示，实例是渠道下的一份配置，同一插件最多一个启用实例。数据库为 SQLite，支持部分唯一索引；现有 `application_plugin_instance` 已经使用 `is_default` + 部分唯一索引表达全局默认，可作为持久化参考。

动机见 `proposal.md`，行为契约见 `specs/`；本文只记录技术决策和实现边界。

## Goals / Non-Goals

**Goals:**

- 建立通知插件契约、注册表、宿主解析和错误映射，使新增渠道只需新增插件模块。
- 用 `notification-plugin-email` 和 `notification-plugin-sms` 验证两类渠道：真实 SMTP 与本地 mock。
- 以“创建即禁用、列表内启用/禁用、同插件最多一个启用实例”作为唯一管理语义。
- 默认通知源以插件为单位全局唯一，未指定插件时使用默认插件的启用实例。
- 复用现有 schema 解析、密钥 keep/replace/clear 和管理端动态表单。

**Non-Goals:**

- 不迁移邮箱/短信验证码认证源，认证源迁移另开变更。
- 不做模板管理、发送记录、异步重试、站内信、真实短信 provider、ServerChan 或公开发送 API。
- 不做多租户隔离；当前默认插件和单启用实例都是全局的。
- 不让通知插件感知登录状态、认证轨迹或用户目录。

## Decisions

### D1: 渠道 = 插件，provider = 实例配置

通知插件标识直接表示渠道：`system_notify_email`、`system_notify_sms`，未来 `system_notify_serverchan`。短信的 `provider`（v1 只有 `mock`）放在实例 attributes 中，而不是拆成 `system_notify_sms_aliyun` 等独立插件。

理由：需求中的“短信只能开启 MOCK、阿里或腾讯之一”只有在三者是同一插件的实例配置时，才能由“同插件最多一个启用实例”直接保证。若 provider 是独立插件，就需要额外的渠道级唯一约束和额外的“渠道”概念。

代价：未来阿里/腾讯的差异化字段会混在同一 SMS schema 中。现有 schema 不支持条件显示，短期只做 mock 不影响；真正接入真实 provider 时再决定给 schema 加 `visibleWhen`，还是拆 provider 插件。

### D2: 创建即禁用，启用/禁用只在列表

创建接口不接收启用参数，服务端一律写入 `enabled=0`，数据库列也使用 `DEFAULT 0`。启用和禁用只通过列表行的开关调用独立端点。

启用判定只有一处：

```text
PATCH /notification-sources/{id}/enabled { enabled: true }
  -> 同插件已有其他启用实例？
       是 -> NOTIFICATION_SOURCE_ALREADY_ENABLED
       否 -> enabled=1
```

启用已启用实例、禁用已禁用实例都幂等成功。服务层先查再判定，数据库部分唯一索引作为并发兜底；捕获约束异常后映射为同一个业务错误。

理由：创建路径没有冲突分支，判定点唯一，列表上能直接看到同组状态。备选方案是自动让位，但用户明确要求拒绝，不采用。

代价：切换配置需要“停用旧配置 -> 启用新配置”两步。测试发送允许对禁用实例执行，因此可以先验证新配置再停旧配置，降低空窗风险。

### D3: 默认是插件级全局设置

`notification_setting` 保存 `default_notification_plugin_id`。设置默认要求插件已加载且至少有一个启用实例；切换同插件的启用实例不改变默认插件。默认插件失去启用实例后，设置保留，运行时返回 `NOTIFICATION_SOURCE_NOT_ENABLED`，管理面显示警告。清空默认后，未指定插件的发送返回 `NOTIFICATION_DEFAULT_NOT_CONFIGURED`。

理由：需求 5 的“选取一种”和需求 6 的“传入插件 ID”都把默认指向插件/渠道。若默认放在实例上，切换同插件配置时默认实例会被停用，产生悬空标记；插件级默认没有这个问题。

备选方案是像应用实例一样使用 `is_default` 实例标记。不采用，因为它把“默认渠道”和“渠道内当前配置”混在一起。

### D4: SPI 与宿主解析

契约模块提供：

```java
public interface NotificationPlugin {
    String notificationPluginId();
    String displayName();
    String configSchemaLocation();
    void send(NotificationPluginInstanceView instance, NotificationMessage message);
    default void initialize(NotificationPluginBootstrap bootstrap) {}
}

public record NotificationMessage(String recipient, String title, String content) {}
```

插件实例视图只携带实例业务标识、插件标识、名称和 attributes，不携带启用状态、默认标记或宿主字段。插件通过契约错误表达收件人非法、配置非法和发送失败；未预期异常由宿主归一为发送失败。

宿主解析顺序：

```text
pluginId 为空？
  是 -> notification_setting.default_notification_plugin_id
         缺失 -> NOTIFICATION_DEFAULT_NOT_CONFIGURED
  否 -> 使用传入 pluginId

registry.find(pluginId)
  缺失 -> NOTIFICATION_PLUGIN_NOT_FOUND

repository.findEnabledByPluginId(pluginId)
  缺失 -> NOTIFICATION_SOURCE_NOT_ENABLED

plugin.send(instanceView, message)
```

宿主只做通用结构校验（请求非空、收件人/正文非空），邮箱格式、手机号格式、provider 配置等渠道语义全部由插件解释。v1 不渲染模板、不解析用户目录，收件人和正文由调用方提供。

### D5: 持久化与仓储

```sql
CREATE TABLE IF NOT EXISTS notification_plugin_instance (
  notification_plugin_instance_uuid TEXT PRIMARY KEY,
  notification_plugin_instance_id TEXT NOT NULL UNIQUE,
  notification_plugin_id TEXT NOT NULL,
  name TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 0,
  notification_plugin_attributes TEXT NOT NULL DEFAULT '{}'
);

CREATE UNIQUE INDEX IF NOT EXISTS ux_notification_plugin_instance_enabled
  ON notification_plugin_instance(notification_plugin_id)
  WHERE enabled = 1;

CREATE TABLE IF NOT EXISTS notification_setting (
  setting_key TEXT PRIMARY KEY,
  setting_value TEXT
);
```

仓储提供 `findAllIncludingDisabled`、`findByInstanceIdIncludingDisabled`、`findEnabledByPluginId`、`existsByInstanceId`、`insert`、`update`、`updateEnabled`、`deleteByInstanceId`。默认插件通过 `notification_setting` 的 upsert 读写。

发送时每次查询启用实例，不做进程内缓存，保证管理面切换立即生效；SQLite 本地查询成本可接受。启用操作在事务内先判定再更新，依赖部分唯一索引兜底并发。

### D6: 邮件插件

邮件插件复用邮箱验证码插件的 SMTP 配置形态，但去掉验证码参数和默认主题，字段为：`smtpHost`、`smtpPort`、`smtpSsl`、`smtpStarttls`、`smtpUsername`、`smtpPassword`、`smtpTimeoutMillis`、`fromAddress`、`fromName`。用户名与密码必须同时配置或同时留空；密码为 secret 字段。

发送使用 Spring `JavaMailSenderImpl`，按实例配置创建发送器，支持 465 + SSL、587 + STARTTLS，主题取消息标题，正文取消息正文，UTF-8 纯文本，单收件人。

不抽共享 SMTP 模块：当前是第二处使用，仓库已有“两处先复制、第三处再抽”的先例（`add-sms-code-authentication/design.md` D1）。认证源迁移落地时再删除重复实现。

v1 邮件插件只做 SMTP，不增加 `provider=smtp|mock` 分支。本地端到端由短信 mock 覆盖；邮件发送用单测里的 fake `JavaMailSender` 验证，管理端测试发送需要真实 SMTP。

### D7: 短信插件

短信实例配置包含 `provider`（必填 select，v1 只有 `mock`）和 `phoneRegion`（v1 只有 `CN`）。插件内部用可替换的发送策略隔离 provider：

```text
SmsNotificationPlugin
        |
        v
SmsProviderSender
   +-- MockSmsProviderSender   -> data/notification-sms-outbox/
   +-- (later) AliyunSmsProviderSender
   +-- (later) TencentSmsProviderSender
```

`MockSmsProviderSender` 每次发送写一个独立文件，包含收件人、正文和发送时间，不发起真实网络请求。手机号规范化与校验从认证短信插件复制：去空格/连字符/括号、去 `+86`/`86` 前缀、要求 11 位且匹配 `^1[3-9]\d{9}$`。

短信通知插件不生成验证码、不创建挑战、不做重发冷却和每日限额；这些仍属于认证源插件。未来真实 provider 只新增发送策略和 provider 配置字段，不改变通知插件 SPI 或宿主 API。

### D8: 管理 API 与管理端

```text
GET    /api/admin/v1/notification-plugins
GET    /api/admin/v1/notification-sources
POST   /api/admin/v1/notification-sources
GET    /api/admin/v1/notification-sources/{instanceId}
PUT    /api/admin/v1/notification-sources/{instanceId}
PATCH  /api/admin/v1/notification-sources/{instanceId}/enabled
DELETE /api/admin/v1/notification-sources/{instanceId}
PUT    /api/admin/v1/notification-settings/default-plugin
POST   /api/admin/v1/notification-sources/{instanceId}/test
```

`notification-plugins` 返回插件标识、展示名称、schema 状态/内容、当前启用实例、是否默认插件。`notification-sources` 返回全部实例摘要，不返回配置值。详情返回 schema 声明的非密钥值和密钥 `secretStates`。

管理端新增“通知源管理”页，按插件分组：分组头展示插件名、默认标记和“设为默认”；实例行展示名称、实例标识、启用开关、编辑、测试、删除；新建配置入口在分组内。某插件已有启用实例时，其他行的开关置灰并提示先停用当前配置。默认插件没有启用实例时，分组头显示不可用警告。

测试发送按实例 ID 执行，允许禁用实例，不改变启用状态或默认设置。这样切换配置的流程是：新建（禁用）-> 测试 -> 停用旧配置 -> 启用新配置。

### D9: 错误码、密钥与日志

宿主新增错误码：

- `NOTIFICATION_PLUGIN_NOT_FOUND`
- `NOTIFICATION_SOURCE_NOT_FOUND`
- `NOTIFICATION_SOURCE_ALREADY_EXISTS`
- `INVALID_NOTIFICATION_SOURCE_ID`
- `INVALID_NOTIFICATION_SOURCE_CONFIG`
- `NOTIFICATION_SOURCE_ALREADY_ENABLED`
- `NOTIFICATION_SOURCE_NOT_ENABLED`
- `NOTIFICATION_DEFAULT_NOT_CONFIGURED`
- `NOTIFICATION_SEND_FAILED`
- `INVALID_NOTIFICATION_RECIPIENT`

插件契约错误码只保留 `INVALID_CONFIG`、`INVALID_RECIPIENT`、`SEND_FAILED`，由宿主映射为上述错误码。管理面仍复用 `PluginConfigAttributesCodec` 的密钥 keep/replace/clear 语义。

日志只记录插件标识、实例标识和错误码，不记录收件人、正文、SMTP 主机、用户名、密码、短信 provider 密钥或提供方原始响应。通知发送涉及外部 I/O，`NotificationService` 不应持有宿主数据库事务；实现时用 `Propagation.NOT_SUPPORTED` 或先读取配置再在事务外发送，避免 SMTP/短信超时拖长上层事务。

### D10: 未来认证源迁移缝

本变更不迁移认证源。未来迁移时，认证插件不要直接依赖 `notification-plugin-core`，否则会破坏“认证插件只依赖 authentication-plugin-core”的边界。更合适的做法是在 `authentication-plugin-core` 增加一个极小的宿主端口（例如 `NotificationPort`），由宿主实现并注入，内部委托 `NotificationService`：

```text
EmailCodePlugin / SmsCodePlugin
        |
        | 只委托发送
        v
authentication-plugin-core 的 NotificationPort
        |
        v
NotificationService -> system_notify_email / system_notify_sms
```

认证插件继续负责验证码生成、挑战状态、限流和身份定位，通知服务只负责传输。迁移提案还需要决定认证源实例如何选择通知渠道（显式插件 ID，还是复用默认渠道），以及如何下线认证源 schema 中的 SMTP/短信 provider 字段。

## Risks / Trade-offs

- [邮件 SMTP 代码与邮箱验证码插件重复] -> 接受短期重复；认证源迁移时删除重复实现，单测分别覆盖。
- [拒绝启用导致切换配置需要两步] -> 测试发送允许禁用实例，先验证再停旧配置；管理端明确提示。
- [默认插件可能悬空] -> 保留默认意图，运行时返回明确错误，管理面显示警告，不静默回退。
- [未来短信 provider 字段差异化] -> v1 只有 mock；接入真实 provider 时再决定 schema 条件显示或拆分 provider 插件。
- [全局单默认 + 每插件单启用不适合多租户] -> 当前不做多租户；未来租户管理落地时再引入 tenant 维度和租户级默认。
- [没有发送记录和异步重试] -> v1 同步返回发送结果；审计、重试和 outbox 留给后续变更。
- [schema 不可用时无法新建或编辑配置] -> 与认证源降级行为一致，已有实例仍可尝试发送；插件配置解析失败时返回配置错误。
- [种子 mock 短信源可能被误认为真实通道] -> schema、管理端文案和 README 标注 `mock` 仅用于本地开发；不播种任何真实 SMTP 或短信密钥。

## Migration Plan

1. 新增 `notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms` 模块，并加入根 `pom.xml` 与 `sso-server/pom.xml`。
2. 在 `sso-server/src/main/resources/db/schema.sql` 增加两张表；`CREATE TABLE IF NOT EXISTS` 对已有 SQLite 数据库无破坏。
3. 增加宿主仓储、`NotificationService`、管理 API 和错误码；全部为新增端点，不修改既有接口。
4. 增加管理端通知源页面并执行 `npm run build:admin` 重新生成静态产物。
5. 可选：在 `data.sql` 播种一个 mock 短信通知源；不播种真实 SMTP 凭据。
6. 验证：`mvn -q verify`；启动后管理端可见两个插件；创建实例默认禁用；启用第一个成功、启用第二个被拒绝；测试发送写 outbox；设置默认插件后未指定插件的服务调用使用默认实例。
7. 回滚：移除新模块依赖、管理端页面和新增表；既有认证源、应用插件和登录流程不受影响。

## Open Questions

- 是否在 `data.sql` 播种一个 mock 短信通知源并设为默认。只影响本地演示体验，不影响契约和实现结构。
- 未来接入阿里/腾讯时，provider 差异化字段采用 schema 条件显示还是拆分 provider 插件。当前 v1 只有 mock，可以延后。
- 未来认证源迁移时，认证源实例选择通知渠道的方式（显式插件 ID 或默认渠道）由独立提案决定。
