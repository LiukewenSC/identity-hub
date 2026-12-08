# Spec Delta

## ADDED Requirements

### Requirement: 验证码插件的短信渠道失败必须映射为稳定错误码

系统 SHALL 为短信验证码渠道提供稳定的对外错误语义：手机号格式非法、短信发送失败、发送限额耗尽 MUST 分别映射为 `INVALID_PHONE_NUMBER`、`SMS_SEND_FAILED`、`SMS_SEND_LIMIT_EXCEEDED`。宿主 MUST 按插件给出的对外错误码映射；未识别的错误码 MUST 退化为通用认证失败，MUST NOT 泄露通道配置或验证码。

#### Scenario: 手机号格式非法

- **WHEN** 插件收到不符合实例配置规则的手机号
- **THEN** 对外错误码 MUST 为 `INVALID_PHONE_NUMBER`
- **AND** MUST NOT 调用短信发送通道

#### Scenario: 短信发送失败

- **WHEN** 发送器因网络、认证或提供商错误未能发出短信
- **THEN** 对外错误码 MUST 为 `SMS_SEND_FAILED`
- **AND** 错误响应 MUST NOT 包含密钥、完整手机号或提供商原始错误

#### Scenario: 发送限额耗尽

- **WHEN** 同一手机号或当前实例达到配置的每日发送上限
- **THEN** 对外错误码 MUST 为 `SMS_SEND_LIMIT_EXCEEDED`
- **AND** MUST NOT 调用短信发送通道
