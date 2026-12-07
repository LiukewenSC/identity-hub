# Spec Delta

## ADDED Requirements

### Requirement: 可配置插件必须能声明配置 schema

系统 SHALL 允许认证插件在插件 JAR 内提供 `META-INF/authentication-plugin/{pluginId}/schema.json`，并声明该资源位置。未提供 schema 的插件 MUST 仍可作为认证插件加载；其配置描述状态 MUST 被标记为不可用，且不得影响公开登录流程。

#### Scenario: 插件提供合法 schema

- **WHEN** 已加载插件声明了一个存在的 schema 资源
- **THEN** 宿主 MUST 能读取并解析该 schema
- **AND** 管理面 MUST 能获得该插件的字段描述

#### Scenario: 插件未提供 schema

- **WHEN** 已加载插件未声明 schema 位置或资源不存在
- **THEN** 宿主 MUST 将该插件的配置描述标记为缺失
- **AND** 该插件 MUST 仍可参与认证

### Requirement: 配置 schema 必须使用宿主可校验的字段描述格式

系统 SHALL 要求 schema 包含 `schemaVersion`、`pluginId` 和 `fields`。`pluginId` MUST 与插件标识一致；`schemaVersion` MUST 为宿主支持的版本；每个字段 MUST 声明唯一的 `key`、`label` 和受支持的 `type`。schema MUST NOT 为 `secret` 字段提供默认值。

#### Scenario: schema 字段格式合法

- **WHEN** 宿主读取包含唯一 key、合法 type 和匹配 pluginId 的 schema
- **THEN** 宿主 MUST 接受该 schema 并缓存字段描述

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 与插件标识不一致
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: secret 字段带默认值

- **WHEN** schema 为 `secret: true` 的字段声明默认值
- **THEN** 宿主 MUST 拒绝该 schema

### Requirement: schema 驱动的校验不得解释协议语义

系统 SHALL 仅依据 schema 声明的字段类型、必填、格式和选项执行通用校验。宿主 MUST NOT 在管理面写死任何协议私有字段名或协议语义；协议配置的最终解释 MUST 仍由插件在认证时完成。

#### Scenario: 通用校验

- **WHEN** 管理面校验一个 URL 字段
- **THEN** 宿主 MUST 按 URL 格式校验
- **AND** MUST NOT 需要知道该字段属于 OIDC 还是 SAML

#### Scenario: 协议语义仍由插件解释

- **WHEN** 管理面保存一个满足 schema 的 OIDC 配置
- **THEN** 宿主 MUST 只做通用校验
- **AND** issuer、scope 等协议语义 MUST 由 OIDC 插件在认证时解释
