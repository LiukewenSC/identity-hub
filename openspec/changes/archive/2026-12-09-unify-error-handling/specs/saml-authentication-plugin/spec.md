# Spec Delta

## MODIFIED Requirements

### Requirement: SAML 失败必须映射为宿主错误语义

SAML 插件失败 MUST 使用认证契约定义的 `AuthenticationException` 携带模块内错误定义与失败分类表达；错误定义 MUST 包含稳定错误码与安全提示消息。协议状态无效 MUST 映射为请求非法（400），认证源配置非法 MUST 映射为系统失败（500），认证未通过 MUST 映射为认证失败（401）。插件抛出的未预期运行时异常 MUST 被宿主归一为系统失败。宿主 MUST NOT 因 SAML 失败回退到其他认证源。

#### Scenario: 协议状态无效映射为 INVALID_PROTOCOL_STATE

- **WHEN** RelayState 缺失、Cookie 不匹配或协议上下文无效
- **THEN** 插件 MUST 以协议状态无效错误定义抛出认证异常
- **AND** 宿主 MUST 返回 HTTP 400 与 `INVALID_PROTOCOL_STATE`

#### Scenario: 配置非法映射为配置错误

- **WHEN** SAML 实例配置缺失或 JSON 格式非法
- **THEN** 插件 MUST 以认证源配置非法错误定义抛出认证异常
- **AND** 宿主 MUST 返回 HTTP 500 与配置非法错误码
- **AND** 响应 MUST NOT 回显配置内容

#### Scenario: 未预期异常归一为认证失败

- **WHEN** 插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 返回 HTTP 500 与系统失败错误码
- **AND** MUST NOT 回填成功身份或建立会话

#### Scenario: 不得回退到其他插件

- **WHEN** SAML 认证失败或协议校验失败
- **THEN** 宿主 MUST NOT 回退到其他认证源
- **AND** MUST NOT 使用其他插件的结果回填认证轨迹
