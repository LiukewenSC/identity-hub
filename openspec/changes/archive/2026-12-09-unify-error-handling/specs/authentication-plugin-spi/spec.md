# Spec Delta

## ADDED Requirements

### Requirement: 认证结果必须只承载成功身份

系统 SHALL 让认证插件返回的认证结果只承载认证成功后的身份字段。认证失败 MUST 以 `AuthenticationException` 表达，认证结果 MUST NOT 携带 `success`、`errorCode`、`errorMessage` 或插件错误分类字段。宿主 MUST NOT 通过判断结果对象的成功标志来决定是否回填认证轨迹或建立登录会话。

#### Scenario: 认证成功

- **WHEN** 插件完成密码、验证码或跳转型回调认证并确定本地账号
- **THEN** 认证结果 MUST 只包含用户名、用户数字 ID、工号、显示名与协议主体等成功字段
- **AND** 宿主 MUST 在认证轨迹 CAS 成功后回填身份

#### Scenario: 认证失败

- **WHEN** 插件判定密码错误、验证码错误、账号状态不可用或协议校验失败
- **THEN** 插件 MUST 抛出 `AuthenticationException`
- **AND** MUST NOT 返回携带 `success=false` 的结果对象

## MODIFIED Requirements

### Requirement: 插件失败必须以契约错误语义传递并映射到宿主错误码

系统 SHALL 要求认证插件以 `AuthenticationException` 携带模块内错误定义与失败分类表达认证失败、协议校验失败与配置非法；错误定义 MUST 包含稳定错误码与安全提示消息。宿主 MUST 按异常携带的失败分类返回 HTTP 401、400 或 500 的统一 `ApiResult`，MUST NOT 维护插件错误码枚举或逐码映射表。插件抛出的未预期运行时异常 MUST 归一为系统失败并中止本次认证。响应体与应用日志 MUST NOT 泄露协议材料、插件私有配置内容或异常堆栈细节。

#### Scenario: 协议校验失败映射为细粒度错误码

- **WHEN** 插件以认证异常抛出协议状态校验失败
- **THEN** 宿主 MUST 返回 HTTP 400 与对应的既有细粒度错误码
- **AND** 响应与日志 MUST NOT 包含授权码、令牌、state、nonce 或客户端密钥

#### Scenario: 凭据或账号状态失败

- **WHEN** 插件判定密码错误、验证码错误、账号锁定或账号未启用
- **THEN** 宿主 MUST 返回 HTTP 401 与对应认证错误码
- **AND** 对外提示 MUST 使用宿主控制的安全文案

#### Scenario: 插件抛出未预期异常

- **WHEN** 插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 返回 HTTP 500 与系统失败错误码
- **AND** MUST NOT 回填成功身份或建立会话
- **AND** MUST NOT 在响应中输出异常堆栈
