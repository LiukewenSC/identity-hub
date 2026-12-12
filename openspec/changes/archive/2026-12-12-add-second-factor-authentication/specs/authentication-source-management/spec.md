# Spec Delta

## MODIFIED Requirements

### Requirement: 管理面必须暴露已加载插件的配置目录

系统 SHALL 返回当前进程已加载的认证插件及其配置 schema。每个插件项 MUST 包含插件标识、展示名称、交互类型、是否支持第一步认证、是否支持第二步认证、schema 状态和 schema 内容。schema 缺失或非法时，系统 MUST 保留该插件但标记其配置描述不可用，MUST NOT 让公开登录启动失败。

#### Scenario: 已加载插件带 schema

- **WHEN** 管理员查询插件目录且 OIDC 插件已加载并带有合法 schema
- **THEN** 响应 MUST 包含 OIDC 插件及其字段描述

#### Scenario: 目录项声明第二步支持能力

- **WHEN** 管理员查询插件目录且短信验证码插件已加载
- **THEN** 响应 MUST 包含该插件的支持第二步认证标识且值为支持
- **AND** 不支持第二步认证的插件该标识 MUST 为不支持

#### Scenario: schema 缺失或非法

- **WHEN** 某已加载插件的 schema 缺失或不符合格式
- **THEN** 响应 MUST 将该插件的 schema 状态标记为不可用
- **AND** 其他插件和公开登录接口 MUST 不受影响
