# Spec Delta

## MODIFIED Requirements

### Requirement: 插件必须获得所选实例配置

系统 SHALL 在构造认证入口和处理跳转回调时，以契约模块定义的实例视图向插件提供所选认证源实例的配置。插件 MUST 使用该实例配置完成协议交互，MUST NOT 使用进程级单例协议配置替代。实例视图 MUST NOT 包含 `user_field_mapping`、启用状态和展示排序等宿主专用字段，本地账号映射字段的选择 MUST 保留在宿主侧。

#### Scenario: 不同实例使用各自客户端配置

- **WHEN** 用户选择第二个 OIDC 实例并发起认证
- **THEN** 授权请求 MUST 使用第二个实例的 `clientId`、`redirectUri` 和 scope
- **AND** MUST NOT 使用第一个实例的客户端配置

#### Scenario: 实例视图不暴露宿主专用字段

- **WHEN** 插件读取宿主交付的实例配置
- **THEN** 该视图 MUST 提供实例标识与插件私有配置
- **AND** MUST NOT 提供 `user_field_mapping` 内容
- **AND** 插件 MUST 能通过宿主回调能力完成协议主体到本地账号的解析

#### Scenario: 映射字段配置错误由宿主拒绝

- **WHEN** 认证源实例的 `user_field_mapping` 不在宿主白名单内且插件请求解析本地账号
- **THEN** 宿主 MUST 以认证源配置非法拒绝本次认证
- **AND** 错误响应 MUST NOT 泄露实例配置内容
