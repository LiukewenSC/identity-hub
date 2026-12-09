# Spec Delta

## MODIFIED Requirements

### Requirement: 短信通道配置必须按实例隔离且不得泄露

系统 SHALL 从当前认证源实例的私有配置读取发送通道、验证码参数、消息模板与通道密钥。实例配置 MUST NOT 出现在认证源列表、响应体或应用日志中；密钥字段 MUST 只写不回显。初始化 SQL MAY 包含本地联调密钥，但响应、异常与应用日志 MUST NOT 泄露该密钥。

#### Scenario: 不同实例使用各自配置

- **WHEN** 两个短信验证码实例配置不同的发送通道或消息模板
- **THEN** 每个实例 MUST 使用自己的配置发送验证码
- **AND** MUST NOT 串用另一实例的密钥或通道

#### Scenario: 配置缺失或非法

- **WHEN** 实例缺少发送通道必填配置或配置格式非法
- **THEN** 系统 MUST 拒绝发起或完成短信验证码认证
- **AND** 错误响应 MUST NOT 包含通道密钥、完整手机号或提供商原始错误

#### Scenario: 管理端读取密钥状态

- **WHEN** 实例配置包含只写密钥字段
- **THEN** 管理详情 MUST 只返回该密钥的已配置状态
- **AND** MUST NOT 返回密钥明文

#### Scenario: 本地联调密钥允许进入初始化 SQL

- **WHEN** 本地种子实例需要短信通道配置
- **THEN** 初始化 SQL MAY 包含本地联调通道密钥
- **AND** 响应、异常与应用日志 MUST NOT 泄露该密钥
