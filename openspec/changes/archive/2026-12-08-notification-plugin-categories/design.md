# Design

## Context

参见 `proposal.md - Why`。现有实现的关键约束：

- `notification-plugin-core` 只有一个 `NotificationPlugin` SPI，`send(instance, message)` 的消息模型固定携带收件人。
- `NotificationService` 统一校验 `message.recipient()` 非空，并只解析一个全局默认插件。
- 管理面插件目录、通知源列表和测试发送都围绕“单一默认插件”构建；前端测试弹窗还按 `system_notify_sms` 硬编码收件人提示。
- `notification_plugin_instance` 已有“同一插件最多一个启用实例”的部分唯一索引，本次不改变该约束。
- `notification_setting` 是键值表，新增设置键不需要改表结构。
- 工程尚未发布，可以直接替换 SPI、设置键和管理 API，不保留兼容层。

## Goals / Non-Goals

**Goals:**

- 用两个能力接口表达“用户通知”和“系统通知”，插件按需实现一个或两个。
- 用户通知与系统通知各自拥有独立的全局默认源。
- 系统通知默认源可以保存一个管理员配置的收件人，邮件插件在系统模式下使用它。
- 管理面能展示插件能力、两个默认标记，并按类别执行测试发送。
- 保持插件模块不依赖宿主类型，宿主不解释 SMTP、短信等渠道私有配置。

**Non-Goals:**

- 不实现 ServerChan 或其他新的通知渠道，只准备系统通知能力。
- 不改变“同一插件最多一个启用实例”的约束。
- 不支持同一系统通知事件同时发送到多个渠道。
- 不支持按事件类型配置不同系统收件人。
- 不重命名现有插件标识 `system_notify_email` / `system_notify_sms`。

## Decisions

### 1. 公共元数据接口 + 两个能力接口

```java
public interface NotificationPlugin {
    String notificationPluginId();
    String displayName();
    default String configSchemaLocation() { ... }
    default void initialize(NotificationPluginBootstrap bootstrap) { }
}

public interface UserNotificationPlugin extends NotificationPlugin {
    void send(NotificationPluginInstanceView instance, UserNotificationMessage message);
}

public interface SystemNotificationPlugin extends NotificationPlugin {
    default boolean requiresSystemRecipient() {
        return false;
    }

    void send(NotificationPluginInstanceView instance, SystemNotificationMessage message);
}
```

选择理由：

- 注册表、插件目录、schema 加载和初始化仍然只需要 `NotificationPlugin` 一个 Bean 类型。
- 插件能力由 `instanceof UserNotificationPlugin` / `instanceof SystemNotificationPlugin` 推导，不额外维护 `category()` 字段，避免接口与元数据不一致。
- 一个插件可以同时实现两个接口，满足邮件插件“一个插件、两类通知”的要求。
- 备选方案是单接口加 `category()` 或可空收件人；类型约束弱，调用方和插件都容易传错消息，不采用。

注册校验放在 `DefaultNotificationPluginRegistry.register`：既不实现用户能力也不实现系统能力的插件直接抛出启动期异常，避免目录中出现永远无法发送的插件。

### 2. 消息分型，系统收件人由宿主注入

```java
public record UserNotificationMessage(String recipient, String title, String content) { }

// recipient 为管理员配置的系统通知收件人，不是业务调用方传入
public record SystemNotificationMessage(String recipient, String title, String content) { }
```

- 用户通知的收件人始终来自业务调用方。
- 系统通知的收件人来自系统默认设置；业务调用方的 `SystemNotificationRequest` 不暴露收件人字段，由 `NotificationService` 注入。
- `SystemNotificationPlugin.requiresSystemRecipient()` 用于宿主校验和前端展示。邮件返回 `true`；ServerChan 等固定目的地渠道返回 `false` 并忽略收件人。
- 宿主只校验“需要收件人时非空”，邮箱/手机号格式仍由插件校验。

备选方案是把系统收件人放进邮件实例的 schema 字段。这样会让用户通知和系统通知共用的实例混入模式相关配置，也会让用户通知实例出现无意义字段；因此把收件人放在系统默认设置里。

### 3. 发送入口按类别拆分

```java
NotificationSendResult sendUser(UserNotificationRequest request);
NotificationSendResult sendSystem(SystemNotificationRequest request);

public record UserNotificationRequest(String notificationPluginId, UserNotificationMessage message) { }
public record SystemNotificationRequest(String notificationPluginId, String title, String content) { }
```

解析顺序：

1. 请求显式携带插件标识时使用该插件；否则读取对应类别的默认插件。
2. 校验插件实现了请求的能力接口，否则返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`。
3. 解析该插件的唯一启用实例；没有启用实例返回 `NOTIFICATION_SOURCE_NOT_ENABLED`。
4. 系统通知读取系统收件人；插件要求收件人但设置为空时返回 `NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED`。
5. 用户通知要求收件人和正文非空；系统通知要求标题和正文非空。
6. 在无事务上下文中调用插件，沿用现有外部 I/O 事务边界。

`NotificationSendResult` 保持“实际使用的插件 + 实例”两个字段，调用方已知请求类别，不需要重复返回。

### 4. 两个默认源，系统默认带收件人

`notification_setting` 使用三个键：

```
default_user_notification_plugin_id
default_system_notification_plugin_id
default_system_notification_recipient
```

- 两个默认源互相独立，每个类别全局唯一。
- 设置用户默认源时只校验插件实现用户能力且有启用实例。
- 设置系统默认源时校验插件实现系统能力、有启用实例，并在 `requiresSystemRecipient()` 为 true 时要求收件人非空。
- 同一插件可以同时成为两个默认源；此时两类发送共用该插件的唯一启用实例。
- 清空系统默认源时同时清除系统收件人，避免留下无消费方的陈旧值。
- 旧键 `default_notification_plugin_id` 不再读取。工程未发布，不做数据迁移；开发库可重建或手工清理。

### 5. 管理 API 与前端

插件目录项增加：

```
supportedCategories: ["USER"] | ["SYSTEM"] | ["USER", "SYSTEM"]
requiresSystemRecipient: boolean
defaultUserPlugin: boolean
defaultSystemPlugin: boolean
```

默认设置 API 采用两个显式端点，避免在请求体里解析类别枚举：

```
PUT /api/admin/v1/notification-settings/default-user-plugin
{ "notificationPluginId": "system_notify_email" }

PUT /api/admin/v1/notification-settings/default-system-plugin
{ "notificationPluginId": "system_notify_email", "recipient": "admin@example.com" }
```

`GET /notification-settings` 返回两个默认插件标识和系统收件人。清空仍通过提交 null 插件标识完成。

前端：

- 插件分组不再使用单一“设为默认”按钮，改为“用户通知默认”和“系统通知默认”两个独立标记/入口；插件不支持的类别隐藏或禁用入口。
- 系统默认入口在 `requiresSystemRecipient` 为 true 时要求填写收件人；设置成功后默认标记展示该收件人。
- 实例行的启用/禁用开关保持不变，不与默认设置合并。
- 测试弹窗按插件能力展示类别选择：单能力插件自动推断，双能力插件必须选择；用户通知收件人必填，系统通知仅在需要时展示收件人字段。
- 删除按 `system_notify_sms` 判断收件人提示的逻辑，全部改为读取目录能力。

### 6. 测试发送

`TestNotificationRequest` 增加可选 `category` 与现有 `recipient/title/content`：

- 插件只支持一种能力时，宿主可推断类别；请求携带不匹配的类别时拒绝。
- 插件同时支持两类时，`category` 必填。
- 用户通知测试要求 `recipient` 非空；系统通知测试仅在 `requiresSystemRecipient()` 为 true 时要求。
- 测试发送不修改实例启用状态、默认源或系统收件人。

### 7. 错误码

新增宿主错误码：

```
NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED
NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED
```

插件契约错误仍只有 `INVALID_CONFIG`、`INVALID_RECIPIENT`、`SEND_FAILED`，继续映射到现有宿主错误码。宿主类别错误与插件契约错误分开，避免把“插件不支持系统通知”误报成“配置非法”。

## Risks / Trade-offs

- **同一插件两类默认共用启用实例**：邮件同时作为两类默认时只有一份 SMTP 配置，无法给系统告警单独配账号。→ 当前接受；未来如需分离，再放宽“每插件一个启用实例”或引入按类别的实例选择。
- **系统收件人是全局单值**：无法按事件类型配置不同收件人。→ 当前范围明确为“一个系统默认 + 一个收件人”；未来可扩展为事件到收件人的映射，不影响本次 SPI。
- **双能力插件的消息处理重复**：邮件插件需要在两个 `send` 方法中分别处理用户/系统消息。→ 两个方法委托给同一个私有发送实现，只有收件人来源不同。
- **系统收件人格式在设置时无法通用校验**：宿主不知道邮件、短信的格式语义。→ 设置时只校验非空，格式由插件在发送/测试发送时校验；管理面提供测试发送入口。
- **插件能力依赖运行时 `instanceof`**：插件实现错误只能在启动或发送时发现。→ 注册时强制至少实现一种能力，发送前再次校验，并用插件契约测试覆盖。
- **旧默认设置键失效**：升级后原默认源不再生效。→ 工程未发布，直接替换；开发环境重建数据库或在管理面重新设置。

## Migration Plan

1. 同时更新 `notification-plugin-core`、邮件/短信插件、`sso-server` 和前端；不保留旧 SPI 或旧设置键。
2. 更新单元测试、管理面测试和架构测试，覆盖双能力、按类别默认、系统收件人和不支持类别错误。
3. 开发库无需迁移；旧 `default_notification_plugin_id` 键不会被读取，可重建数据库或手工清理。
4. 部署时所有模块一起发布，避免新旧插件接口混用。

## Open Questions

- 是否在后续版本把插件标识 `system_notify_email` / `system_notify_sms` 改为更中性的 `notify_email` / `notify_sms`。本次不做，避免扩大改动面。
- 系统通知未来是否需要多目的地广播或按事件配置收件人。本次只支持单一系统默认源和单一收件人。
