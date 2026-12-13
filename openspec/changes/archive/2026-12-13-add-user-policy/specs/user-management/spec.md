# Spec Delta

## REMOVED Requirements

### Requirement: 密码过期和失败锁定字段本期只建模

**Reason**: 本变更将两字段由"只保存只读展示"转为执法字段，旧要求前提不再成立。
**Migration**: 过期时间在每次成功设密时按用户策略计算，锁定截止时间由失败锁定策略写入、管理员可解锁清除；策略数值与计数语义见新增 `user-policy` 能力。

## ADDED Requirements

### Requirement: 密码过期与锁定截止时间必须由策略驱动执法

系统 SHALL 在成功设置或重置密码时按当前用户策略计算 `password_expired_time`（策略关闭过期时置空）；密码认证在口令正确但已过期时 MUST 被拒绝（见密码认证插件规格）。`account_locked_deadline` MUST 由失败锁定策略写入、到期自动失效，管理员 MUST 能通过解锁动作清除。普通用户资料修改接口 MUST NOT 直接写入这两个字段，管理端 MUST 只读展示并提供解锁动作。

#### Scenario: 设密计算过期时间

- **WHEN** 管理员为用户设置或重置密码且过期策略启用（90 天）
- **THEN** 系统 MUST 写入约等于当前时刻加 90 天的 `password_expired_time`
- **AND** 响应 MUST NOT 包含明文密码或密码哈希

#### Scenario: 关闭过期策略时置空

- **WHEN** 过期策略关闭且管理员为用户重置密码
- **THEN** 系统 MUST 将该用户 `password_expired_time` 置空

#### Scenario: 解锁清除截止时间

- **WHEN** 管理员对存在未来锁定截止时间的用户执行解锁
- **THEN** 系统 MUST 清空 `account_locked_deadline`
- **AND** MUST NOT 修改该用户的启用、管理员锁定、归档或凭据状态

#### Scenario: 普通修改不写执法字段

- **WHEN** 管理员通过普通用户修改接口提交用户资料
- **THEN** 系统 MUST NOT 因该请求修改 `password_expired_time` 或 `account_locked_deadline`
