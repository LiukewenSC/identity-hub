# Design

## Context

见 `proposal.md`。当前邮件验证码和短信验证码插件各自持有发送通道配置与发送实现，通知插件则独立维护同一类通道配置。认证源实例由宿主解析，通知启用实例也存在宿主仓储中，认证插件无法直接访问。

设计约束：

- 认证插件只依赖 `authentication-plugin-core`、`user-directory` 与共享基础模块，不得依赖通知运行时、通知插件契约或实现。
- 通知插件只依赖 `notification-plugin-core`，不感知认证流程、验证码挑战或用户目录。
- `NotificationService` 是 `sso-server` 内部的通知编排，不抽离；它继续负责默认插件、系统收件人和测试发送。
- 通知源实例解析、通知插件注册表和 bootstrap 属于可共享的通知运行时核心。
- 现有 schema 只支持字段级静态校验，没有条件显示/条件必填能力。
- 现有种子实例没有 `deliveryMode`，必须继续按 `own` 工作；数据库表结构不变。

## Goals / Non-Goals

**Goals:**

- 用两个新模块完成认证插件复用通知渠道：`notification`（通知运行时核心）和 `authentication-notification-bridge`（统一桥接）。
- 统一桥接不绑定具体通知插件实现，按渠道插件 ID 通过注册表找到 `UserNotificationPlugin`。
- 邮件和短信认证插件共用同一个桥接模块，不分别维护两套桥接装配。
- `NotificationService` 继续留在 `sso-server`，只使用 `notification` 提供的实例仓储和注册表。
- 通过 `deliveryMode` 让同一认证插件同时支持独立通道配置和通知复用。
- 通过通用 `visibleWhen` 让 schema 能表达条件字段，并保证不可见字段不参与校验、不持久化、不泄露。

**Non-Goals:**

- 不实现通知源被禁用/删除时的管理面依赖警告；本次只在运行时 fail-closed。
- 不实现通知模板、HTML 邮件、附件、重试、发送记录或真实短信 provider。
- 不把短信 `phoneRegion` 或 `messageTemplate` 迁到通知侧。
- 不改变公开登录接口、认证轨迹状态机、会话建立流程。
- 不修改数据库表结构，不把 `deliveryMode` 提升为宿主列。
- 不把种子实例切换到 notification 模式。
- 不移除认证插件的 `own` 模式。
- 不把 `NotificationService`、通知设置仓储或管理面抽离出 `sso-server`。

## Decisions

### D1: 两个新模块：通知运行时 + 统一桥接

```text
notification
  com.cu.sso.notification.runtime
  - NotificationPluginInstance
  - NotificationPluginInstanceRepository / MyBatis 实现
  - NotificationInstanceResolver（按插件 ID 返回启用实例视图）
  - NotificationPluginRegistry 装配
  - NotificationPluginBootstrap 装配
  - 实例 Mapper 的 @MapperScan

authentication-notification-bridge
  com.cu.sso.plugin.notification.bridge
  - AuthenticationNotificationBridge
      实现 EmailCodeNotificationSender
      实现 SmsCodeNotificationSender
  - 统一解析、分发、错误映射
```

`notification` 不包含 `NotificationService`、`NotificationSettingRepository`、`NotificationSourceAdminService`、管理面 DTO 或 `NotificationSourceErrors`，也不依赖 `sso-server`。

`authentication-notification-bridge` 不包含渠道私有配置解析；它只负责把认证侧的消息模型映射成 `UserNotificationMessage`，解析启用实例，并调用通知插件。

备选方案：

- 保留 `notification-bridge-core` + 两个渠道桥接：模块数量多，邮件/短信重复装配和错误映射。
- 只抽实例仓储，桥接依赖具体 `notification-plugin-email` / `sms`：桥接绑定具体实现，不能统一复用。
- 把 `NotificationService` 一起抽走：会引入 `BusinessException` / `CommonErrors` 的跨模块循环，且它不是认证桥接需要的运行时。

### D2: 统一桥接通过注册表调用 `UserNotificationPlugin`

`authentication-notification-bridge` 依赖：

```text
notification
notification-plugin-core
authentication-plugin-core
authentication-plugin-email-code
authentication-plugin-sms-code
spring-boot-autoconfigure
```

它不依赖：

```text
notification-plugin-email
notification-plugin-sms
sso-server
```

桥接内部共用一个分发方法：

```text
resolver.findEnabled(pluginId)
  -> 得到 NotificationPluginInstanceView
registry.findByNotificationPluginId(pluginId)
  -> 得到 NotificationPlugin，校验为 UserNotificationPlugin
userPlugin.send(view, new UserNotificationMessage(recipient, title, content))
```

- 邮件：`pluginId=system_notify_email`，`title=subject`。
- 短信：`pluginId=system_notify_sms`，`title=null`，收件人为归一化手机号。
- 注册表在 `notification` 运行时装配中创建，通知插件实现由 `sso-server` 加载。

依赖方向保持：

```text
authentication-notification-bridge -> auth plugins
authentication-notification-bridge -> notification -> notification-plugin-core
auth plugins -X-> bridge
bridge -X-> sso-server
bridge -X-> notification-plugin-email/sms
```

备选方案：桥接直接注入 `EmailNotificationPlugin` / `SmsNotificationPlugin`。代码更直接，但桥接会绑定具体实现，且两个渠道需要两套具体类型；不采用。

### D3: `NotificationService` 留在 `sso-server`

`NotificationService` 继续负责：

- 默认用户通知插件和默认系统通知插件解析；
- 系统通知收件人；
- 管理面测试发送；
- 无事务发送包装；
- 内部通知错误映射和日志。

它使用 `notification` 模块提供的：

- `NotificationPluginRegistry`
- `NotificationPluginInstanceRepository`
- `NotificationInstanceResolver`（可选，用于统一视图转换）

`NotificationService` 不参与认证桥接；认证桥接直接调用通知插件。这样避免把 `NotificationService` 及其 `BusinessException` / `CommonErrors` 依赖抽到共享模块。

认证桥接的无事务约束：

- 当前 `AuthenticationCompletionService.requestVerificationCode` 明确不包事务，验证码发送路径不会持有数据库连接。
- 桥接类在 Javadoc 中写明“必须从非事务发送路径调用”。
- 如果未来需要防御事务内调用，可在两个 `send` 方法上加 `@Transactional(propagation = NOT_SUPPORTED)`；本次不引入额外事务依赖。

### D4: 一个插件 + `deliveryMode`

邮件和短信认证插件各增加一个 select：

```json
{
  "key": "deliveryMode",
  "label": "发送方式",
  "type": "select",
  "default": "own",
  "options": [
    { "value": "own", "label": "使用独立通道配置" },
    { "value": "notification", "label": "复用系统通知" }
  ]
}
```

- 字段不是必填；缺失时按 `own` 处理，保证现有实例和旧数据继续工作。
- schema 默认 `own`，避免管理员打开旧实例编辑页后被静默切到 notification。
- 插件配置解析先读 `deliveryMode`，再决定是否校验 SMTP/provider 字段。
- 插件内增加 `ConfigModeEmailCodeSender` / `ConfigModeSmsCodeSender` 路由：`own` 走现有发送器，`notification` 走入站桥接端口。

备选方案：拆成 own / notification 两个插件 ID。会形成四个插件目录项，模式切换需要新建认证源并改变实例标识，不利于已有登录入口和轨迹归属。

### D5: `visibleWhen` 是通用 schema 能力

字段声明：

```json
"visibleWhen": { "key": "deliveryMode", "equals": "own" }
```

解析规则：

- 控制字段必须更早声明，避免前向引用和循环。
- `equals` 必须与控制字段的类型或 select 选项匹配。
- 无法求值的 `visibleWhen` 使 schema 非法，按现有 schema 降级路径标记为不可用。

求值规则：

- 创建：以提交值 + schema 默认值求值；不可见字段不参与必填、不写入 attributes。
- 更新：以已存储 attributes + 提交值 + schema 默认值求值；从可见变为不可见的字段从 attributes 中移除，secret 也一并移除；从不可见变为可见的必填字段按新值校验。
- 详情：按已存储值求值；不可见字段不返回，secretStates 也不返回。
- 管理表单：按当前 `deliveryMode` 过滤字段，隐藏字段不提交。切换模式时立即刷新。

选择“不可见即移除”而不是“保留但隐藏”，原因是 `smtpPassword` 这类密钥不应在切到 notification 后继续留在认证实例中。

### D6: 错误映射

桥接直接把 `NotificationPluginException` 映射为认证错误：

| 通知域情况 | 认证域结果 |
|---|---|
| 通知插件未加载 | NOTIFICATION_CHANNEL_NOT_CONFIGURED |
| 没有启用实例 | NOTIFICATION_CHANNEL_NOT_CONFIGURED |
| 通知实例配置非法 | NOTIFICATION_CHANNEL_NOT_CONFIGURED |
| 收件人非法 | INVALID_EMAIL_ADDRESS / INVALID_PHONE_NUMBER |
| 发送失败 / SERVICE 类错误 | EMAIL_SEND_FAILED / SMS_SEND_FAILED |
| 未预期运行时异常 | EMAIL_SEND_FAILED / SMS_SEND_FAILED |

响应、异常和日志不得包含 SMTP 主机、账号、密码、provider 密钥、完整手机号、收件人或正文。桥接只记录插件标识、实例标识和错误码。

桥接模块缺失时，认证插件的路由直接抛 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`。

### D7: 短信配置边界

- `provider` 是发送通道配置，notification 模式下隐藏且不读取；own 模式保持现状。
- `phoneRegion` 留在认证源，因为它在查询本地账号之前用于手机号归一化；通知实例的 `phoneRegion` 只负责通知侧归一化。
- `messageTemplate` 留在认证源，桥接只把渲染后的正文传给通知。
- `maxPerPhonePerDay`、`dailySendLimit`、重发冷却、尝试次数继续由认证插件负责。
- notification 模式不写 `data/sms-outbox/`；本地验证码从通知侧 mock outbox 读取。

v1 两端 `phoneRegion` 都只支持 `CN`，归一化是幂等的。未来支持多区域时，需要额外决定“认证源区域与通知实例区域不一致”的规则；本次不引入该复杂度。

### D8: 模块与包布局

新增：

```text
notification
  artifactId: notification
  package: com.cu.sso.notification.runtime
  依赖：notification-plugin-core、MyBatis、Spring JDBC、spring-boot-autoconfigure
  内容：实例 domain/repository/mapper、NotificationInstanceResolver、
        NotificationPluginRegistry、NotificationPluginBootstrap、实例 Mapper 扫描

authentication-notification-bridge
  artifactId: authentication-notification-bridge
  package: com.cu.sso.plugin.notification.bridge
  依赖：notification、notification-plugin-core、authentication-plugin-core、
        authentication-plugin-email-code、authentication-plugin-sms-code、
        spring-boot-autoconfigure
  内容：AuthenticationNotificationBridge（实现两个入站端口）、auto-configuration
```

保留/修改：

```text
authentication-plugin-email-code
  EmailCodeNotificationSender
  ConfigModeEmailCodeSender
  EmailCodeMessage

authentication-plugin-sms-code
  SmsCodeNotificationSender
  ConfigModeSmsCodeSender
  SmsCodeMessage

sso-server
  NotificationService
  NotificationSettingRepository
  NotificationSourceAdminService / Controller / DTO
  NotificationSourceErrors
  admin.notification
  使用 notification 的实例仓储和注册表；删除 NotificationPortAdapter
```

删除：

```text
notification-bridge-core
email-code-notification-bridge
sms-code-notification-bridge
NotificationPort / NotificationDispatch / NotificationDispatchException
NotificationPortAdapter
```

`authentication-plugin-core` 仅新增 `NOTIFICATION_CHANNEL_NOT_CONFIGURED` 错误定义；`notification-plugin-*` 不新增跨族依赖。

### D9: 种子与兼容

- `data.sql` 的邮件和短信种子显式增加 `"deliveryMode":"own"`，让新库的种子语义清晰。
- 代码对缺失 `deliveryMode` 的实例继续按 `own` 处理，已有开发库无需迁移。
- 不新增数据库列或表；`deliveryMode` 存在 `auth_plugin_attributes`。
- 通知插件不需要任何修改。
- 回滚时可以恢复旧的 `NotificationPort` 方案或直接把实例切回 own；数据库无需回滚。

## Risks / Trade-offs

- [统一桥接依赖两个认证插件模块] -> 这是“一个模块同时实现两个入站端口”的代价；认证插件仍不依赖桥接，方向不变。
- [桥接绕过 `NotificationService` 的无事务包装] -> 当前认证发送路径已明确无事务；在桥接 Javadoc 中写明约束，必要时再加 `NOT_SUPPORTED`。
- [桥接绕过 `NotificationService` 的统一日志] -> 桥接补一条安全日志，只记录插件 ID、实例 ID 和错误码。
- [notification 模块必须包含注册表] -> 不移动注册表，桥接就只能依赖具体通知插件或 `sso-server`；两模块方案要求注册表随运行时核心抽离。
- [通知启用实例是渠道级全局配置，切换或停用会影响所有 notification 模式认证源] -> 运行时 fail-closed 并返回明确配置错误；管理面依赖警告作为后续增强。
- [切换回 own 模式需要重新填写 SMTP 密码/provider 凭据] -> 这是不可见字段清理的预期代价；管理端文案提示“切换后需重新配置通道”。
- [短信认证源与通知实例各有一个 `phoneRegion`] -> v1 仅 CN，归一化幂等；多区域时再定一致性规则。
- [桥接模块缺失时 notification 模式不可用] -> 明确返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`；own 模式不受影响。
- [种子继续 own 模式，默认演示不覆盖 notification 模式] -> 用单元/集成测试和管理端手工切换验证；后续可单独调整种子。
- [`visibleWhen` 是 schema 契约新增字段，旧宿主会拒绝新 schema] -> 工程尚未发布，按项目约定不保留兼容；宿主与插件同版本发布。
- [没有管理面依赖警告，管理员可能直接停用正在被登录使用的通知实例] -> 本次接受；运行时错误足够明确，后续可加通知源引用检查。

## Migration Plan

1. 新增 `notification` 模块：迁移实例 domain/repository/MyBatis/mapper 和持久化配置，新增 `NotificationInstanceResolver`，迁移 `NotificationPluginRegistry`、`NotificationPluginBootstrap` 装配；加入根 `pom.xml`。
2. 更新 `sso-server`：删除本地通知实例仓储/注册表装配，保留 `NotificationService`、设置仓储、管理面；改为注入 `notification` 模块的仓储/注册表/resolver；拆分实例 Mapper 与设置 Mapper 的扫描路径。
3. 新增 `authentication-notification-bridge` 模块：实现两个入站端口，使用 `NotificationInstanceResolver` + `NotificationPluginRegistry` + `UserNotificationPlugin`，补齐错误映射和自动装配。
4. 删除 `notification-bridge-core`、`email-code-notification-bridge`、`sms-code-notification-bridge` 和 `NotificationPortAdapter`；更新根 `pom.xml` 与 `sso-server/pom.xml`。
5. 保留并更新既有 `deliveryMode`、`visibleWhen`、schema、种子和文档改动。
6. 更新测试：`notification` 的仓储/resolver/registry 测试，统一桥接的邮件/短信分发与错误映射测试，`sso-server` 集成测试改为使用新运行时和统一桥接；删除旧端口/桥接测试。
7. 运行 `mvn -q verify`；手工验证短信 notification 模式登录、停用通知源后的 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`、切回 own 的 `provider: REQUIRED`。

回滚：恢复旧桥接模块或把已切换实例改回 own 并补齐通道配置；数据库无需回滚。

## Open Questions

- 通知源停用/删除时是否要在管理面阻止或提示“仍被认证源使用”，留待后续变更。
- 短信未来支持多区域时，认证源 `phoneRegion` 与通知实例 `phoneRegion` 的一致性规则，留待真实多区域需求出现时决定。
