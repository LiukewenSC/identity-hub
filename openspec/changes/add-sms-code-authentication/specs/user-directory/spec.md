# Spec Delta

## ADDED Requirements

### Requirement: 非空手机号必须唯一映射本地账号

系统 SHALL 保证用户账号表中非空手机号唯一；一个手机号 MUST 至多对应一个本地账号。手机号为空时 MUST 允许存在多条账号记录。按手机号查询 MUST 返回零个或一个账号，MUST NOT 返回多个。

#### Scenario: 重复手机号写入

- **WHEN** 尝试写入与现有账号相同的非空手机号
- **THEN** 用户目录 MUST 拒绝写入
- **AND** MUST NOT 产生两个可按同一手机号查询到的账号

#### Scenario: 多个账号未填写手机号

- **WHEN** 多个账号的手机号均为空
- **THEN** 用户目录 MUST 允许这些账号同时存在
- **AND** 按手机号查询 MUST 返回空结果

#### Scenario: 短信登录按手机号定位

- **WHEN** 短信验证码插件按规范化手机号查询本地账号
- **THEN** 用户目录 MUST 返回唯一的账号或空结果
- **AND** MUST NOT 自动创建账号
