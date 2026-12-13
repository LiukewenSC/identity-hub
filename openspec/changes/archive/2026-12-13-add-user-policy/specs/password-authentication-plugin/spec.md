# Spec Delta

## REMOVED Requirements

### Requirement: 密码过期和失败锁定本期不得拦截

**Reason**: 本变更落实账号策略第一步，密码过期与失败锁定由"只建模不拦截"转为真实执法，旧要求与新行为直接冲突。
**Migration**: 密码正确但已过期返回 `PASSWORD_EXPIRED`；账号处于临时锁定期按 `USER_IS_LOCKED` 拒绝；两字段的计算与写入规则见新增 `user-policy` 能力与 `user-management` 修订。

## ADDED Requirements

### Requirement: 密码插件必须拒绝临时锁定期的密码认证

密码插件 SHALL 在比对密码之前检查账号的临时锁定状态（锁定截止时间晚于当前时间）。处于临时锁定期的账号 MUST 返回 `USER_IS_LOCKED` 且 MUST NOT 继续比对密码；截止时间已到期或为空时 MUST NOT 因该状态拒绝认证。

#### Scenario: 临时锁定期内拒绝

- **WHEN** 用户存在且账号临时锁定截止时间晚于当前时间、提交密码正确
- **THEN** 插件 MUST 返回 `USER_IS_LOCKED`
- **AND** MUST NOT 继续比对密码

#### Scenario: 临时锁定到期后恢复

- **WHEN** 用户账号锁定截止时间不晚于当前时间且密码正确
- **THEN** 插件 MUST 返回认证成功
- **AND** MUST NOT 因历史锁定截止时间返回 `USER_IS_LOCKED`

### Requirement: 密码插件必须对过期密码返回过期错误

密码插件 SHALL 在口令校验通过后判断密码是否已过期：过期时间不为空且早于当前时间时 MUST 返回 `PASSWORD_EXPIRED` 认证失败，MUST NOT 建立登录会话；未过期或过期时间为空时 MUST 按校验结果正常返回。口令本身不匹配时 MUST 返回 `USER_ERROR_PASSWORD`，MUST NOT 泄露过期状态。

#### Scenario: 密码正确但已过期

- **WHEN** 用户提交的密码与哈希匹配且过期时间早于当前时间
- **THEN** 插件 MUST 返回 `PASSWORD_EXPIRED`
- **AND** MUST NOT 建立登录会话

#### Scenario: 密码错误且已过期不泄露状态

- **WHEN** 用户提交的密码不匹配且过期时间早于当前时间
- **THEN** 插件 MUST 返回 `USER_ERROR_PASSWORD`
- **AND** MUST NOT 返回 `PASSWORD_EXPIRED`

#### Scenario: 未设过期时间正常成功

- **WHEN** 用户密码正确且过期时间为空
- **THEN** 插件 MUST 返回认证成功
