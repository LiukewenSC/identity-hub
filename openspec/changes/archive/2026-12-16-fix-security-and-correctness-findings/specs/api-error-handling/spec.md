# Spec Delta

## MODIFIED Requirements

### Requirement: 对外文案必须由宿主控制

系统 SHALL 由宿主决定普通 API 的对外提示文案。插件错误定义中的消息 MUST 仅作为安全默认值；认证类错误 MUST 使用泛化文案避免泄露账号是否存在、是否锁定等状态，除非宿主明确允许该状态提示。业务、授权、用户目录与权限类异常的响应 `message` MUST 为该异常的公共消息，其 `detail`（内部诊断文本，可含标识与字段细节）MUST NOT 进入响应内容的任何字段，只能记录于服务端日志。

#### Scenario: 用户不存在与密码错误不可区分

- **WHEN** 用户不存在或密码错误导致认证失败
- **THEN** 对外提示 MUST 一致，不得通过文案区分两种原因
- **AND** 具体错误码 MAY 保留在 `ApiResult.code` 供前端判断或排障

#### Scenario: 插件异常携带敏感材料

- **WHEN** 插件异常消息意外包含配置值、令牌、验证码或收件人
- **THEN** 普通 API 响应 MUST NOT 回显该消息
- **AND** 日志 MUST 只记录归一化错误码与定位信息

#### Scenario: 异常 detail 不进入响应

- **WHEN** 业务或授权异常携带非空 detail（例如含用户标识或内部字段名）
- **THEN** 响应 `message` MUST 等于该异常的公共消息且 MUST NOT 出现 detail 文本的任何片段
- **AND** detail MUST 只出现在服务端日志中
