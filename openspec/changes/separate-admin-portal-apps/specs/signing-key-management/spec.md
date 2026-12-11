# Spec Delta

## MODIFIED Requirements

### Requirement: 管理接口必须受保护且不泄露私钥

所有签名密钥管理接口 MUST 受管理端登录会话保护。无有效会话 MUST 被拒绝且 MUST NOT 返回任何密钥数据。响应、异常消息和应用日志 MUST NOT 包含私钥、原始密钥集、口令或可还原私钥的材料。每次密钥操作 MUST 记录结构化审计日志，至少包含动作、插件、`keyId`、结果和原因，MUST NOT 记录私钥。

#### Scenario: 未授权访问被拒绝

- **WHEN** 请求缺少有效的管理端登录会话
- **THEN** 系统 MUST 返回未授权错误
- **AND** MUST NOT 返回任何密钥数据

#### Scenario: 操作响应不含私钥

- **WHEN** 管理员执行查询、轮转、激活、停用、销毁或紧急轮转
- **THEN** 响应 MUST 只包含公钥/证书和元数据
- **AND** MUST NOT 包含私钥材料或原始密钥集

#### Scenario: 失败日志不含密钥材料

- **WHEN** 任意密钥操作失败
- **THEN** 应用日志 MUST NOT 包含私钥、原始密钥集或口令
- **AND** 错误消息 MUST 只包含归一化原因

#### Scenario: 记录密钥操作审计日志

- **WHEN** 密钥操作成功或失败
- **THEN** 系统 MUST 记录动作、插件、`keyId`、结果和原因
- **AND** 审计记录 MUST NOT 包含私钥材料
