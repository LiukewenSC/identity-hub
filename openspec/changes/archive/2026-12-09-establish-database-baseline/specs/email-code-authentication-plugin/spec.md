# Spec Delta

## REMOVED Requirements

### Requirement: SMTP 配置必须按认证源实例隔离且不得泄露

**Reason**: 初始化策略调整，允许本地联调 SMTP 密码进入初始化 SQL；原要求禁止真实 SMTP 密码进入版本库。

**Migration**: 初始化 SQL 或管理面维护本地联调 SMTP 密码；响应、异常与应用日志继续禁止泄露。

## ADDED Requirements

### Requirement: SMTP 配置必须按认证源实例隔离且允许初始化密钥

系统 SHALL 从当前认证源实例的私有配置读取 SMTP 主机、端口、加密方式、账号、密码、发件人与验证码参数。实例配置 MUST NOT 出现在认证源列表、响应体或应用日志中。初始化 SQL MAY 包含本地联调 SMTP 密码，但响应、异常与应用日志 MUST NOT 泄露该密码。

#### Scenario: 不同实例使用各自 SMTP 配置

- **WHEN** 两个邮箱验证码实例配置不同的 SMTP 主机或账号
- **THEN** 每个实例 MUST 使用自己的配置发送验证码
- **AND** MUST NOT 串用另一实例的账号或密码

#### Scenario: 配置缺失或非法

- **WHEN** 实例缺少 SMTP 必填配置或配置格式非法
- **THEN** 系统 MUST 拒绝发起或完成邮箱验证码认证
- **AND** 错误响应 MUST NOT 包含 SMTP 账号、密码或主机细节

#### Scenario: 本地联调密钥允许进入初始化 SQL

- **WHEN** 本地种子实例需要 SMTP 配置
- **THEN** 初始化 SQL MAY 包含本地联调 SMTP 密码
- **AND** 响应、异常与应用日志 MUST NOT 泄露该密码
