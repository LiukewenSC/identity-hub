# Spec Delta

## MODIFIED Requirements

### Requirement: 密码插件必须自行完成凭据校验

密码认证插件 SHALL 通过用户目录定位用户、通过密码凭据接口按用户数字 ID 读取密码哈希和凭据启用状态，并在插件内部完成密码比对和凭据状态判断。宿主 MUST NOT 提供等价的密码校验服务。

#### Scenario: 密码正确

- **WHEN** 用户存在、账号状态可用、凭据已启用且提交的密码与密码哈希匹配
- **THEN** 插件 MUST 返回认证成功
- **AND** 结果 MUST 包含用户数字 ID、工号、用户名和显示名

#### Scenario: 密码错误

- **WHEN** 用户存在且账号状态可用，但提交的密码与密码哈希不匹配
- **THEN** 插件 MUST 返回认证失败
- **AND** 错误码 MUST 为 `USER_ERROR_PASSWORD`

#### Scenario: 用户不存在

- **WHEN** 提交的用户名在用户目录中不存在
- **THEN** 插件 MUST 返回认证失败
- **AND** 错误码 MUST 为 `USER_NOT_FOUND`

## ADDED Requirements

### Requirement: 密码插件必须遵守凭据启用状态

密码插件 SHALL 在比对密码前检查密码凭据是否存在且已启用。凭据缺失或停用时 MUST 拒绝密码认证，MUST NOT 回退到其他认证方式。

#### Scenario: 凭据已停用

- **WHEN** 用户密码凭据存在但 `credential.enabled` 为 false
- **THEN** 插件 MUST 返回认证失败
- **AND** 错误码 MUST 为 `USER_CREDENTIAL_DISABLED`
- **AND** MUST NOT 继续比对密码

#### Scenario: 凭据缺失

- **WHEN** 用户没有密码凭据记录
- **THEN** 插件 MUST 返回认证失败
- **AND** MUST NOT 建立登录会话

#### Scenario: 外部认证用户使用密码登录

- **WHEN** 用户只有外部认证身份且没有设置密码
- **THEN** 密码认证 MUST 失败
- **AND** 该用户通过邮箱、短信或外部认证源登录 MUST 不受影响

### Requirement: 密码过期和失败锁定本期不得拦截

密码插件本期 MUST NOT 因 `password_expired_time` 或 `account_locked_deadline` 拒绝密码认证，MUST NOT 自动累计失败次数或写入锁定截止时间。这两个字段只作为后续密码策略的数据预留。

#### Scenario: 密码已过期字段存在

- **WHEN** 用户密码正确但 `password_expired_time` 早于当前时间
- **THEN** 密码认证 MUST 仍然成功
- **AND** 系统 MUST NOT 返回强制改密状态

#### Scenario: 锁定截止时间存在

- **WHEN** 用户密码正确但 `account_locked_deadline` 晚于当前时间
- **THEN** 密码认证 MUST 仍然成功
- **AND** 插件 MUST NOT 因该字段返回 `USER_IS_LOCKED`
