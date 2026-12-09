# Spec Delta

## MODIFIED Requirements

### Requirement: 通知插件失败必须以契约错误语义传递并映射到宿主错误码

系统 SHALL 要求通知插件以 `NotificationPluginException` 携带通知契约模块的错误定义与失败分类表达收件人非法、配置非法和发送失败；错误定义 MUST 包含稳定错误码与安全提示消息。宿主 MUST 按异常携带的失败分类返回 HTTP 400 或 500 的统一 `ApiResult`，MUST NOT 维护通知插件错误码枚举或逐码映射表。未预期运行时异常 MUST 归一为通知发送失败。响应体与应用日志 MUST NOT 包含收件人明文、消息正文、插件私有配置、密钥或提供方原始错误。

#### Scenario: 收件人非法

- **WHEN** 插件判定调用方提供的收件人不符合渠道格式
- **THEN** 宿主 MUST 返回 HTTP 400 与 `INVALID_NOTIFICATION_RECIPIENT`
- **AND** MUST NOT 调用外部发送通道

#### Scenario: 配置非法

- **WHEN** 插件判定通知源实例配置缺失或格式非法
- **THEN** 宿主 MUST 返回 HTTP 400 与配置非法错误码
- **AND** 响应 MUST NOT 回显配置内容

#### Scenario: 发送失败

- **WHEN** 插件在调用 SMTP 或短信提供方时失败
- **THEN** 宿主 MUST 返回 HTTP 500 与 `NOTIFICATION_SEND_FAILED`
- **AND** 响应与日志 MUST NOT 包含提供方原始错误、密钥或消息正文

#### Scenario: 插件抛出未预期异常

- **WHEN** 插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 返回 HTTP 500 并将错误归一为 `NOTIFICATION_SEND_FAILED`
- **AND** MUST NOT 让异常堆栈细节进入响应
