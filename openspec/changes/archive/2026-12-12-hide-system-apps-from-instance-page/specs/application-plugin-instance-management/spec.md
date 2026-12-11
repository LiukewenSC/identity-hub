# Spec Delta

## MODIFIED Requirements

### Requirement: 应用实例列表必须包含禁用实例且不泄露配置

系统 SHALL 在管理列表中返回全部普通应用实例，包括已禁用的普通应用实例，并按名称和实例标识稳定排序；内部系统应用（管理端、用户端） MUST NOT 出现在管理列表响应中。系统应用授权用的专用列表接口 MUST 只返回内部系统应用实例，列表项结构与管理列表一致。列表项 MUST 包含实例标识、插件标识、实例键、名称、插件展示名称、插件是否可用和启用状态。列表 MUST NOT 返回插件私有配置值、密钥或原始 `application_plugin_attributes`。

#### Scenario: 禁用实例出现在管理列表

- **WHEN** 一个应用实例被禁用后管理员请求列表
- **THEN** 该实例 MUST 仍然出现
- **AND** 其启用状态 MUST 显示为禁用

#### Scenario: 列表不返回配置值

- **WHEN** 管理员请求应用实例列表
- **THEN** 响应 MUST NOT 包含 `configValues`、`secretStates`、`application_plugin_attributes` 或任何密钥值

#### Scenario: 管理列表排除系统应用

- **WHEN** 管理员请求应用实例管理列表或打开应用实例管理页，且系统内存在管理端与用户端应用
- **THEN** 列表响应 MUST NOT 包含管理端与用户端应用，页面 MUST NOT 显示其实例行
- **AND** 页面 MUST NOT 提供对系统应用的编辑、停用或删除入口
- **AND** 普通应用的实例行与操作入口 MUST 保持显示，已禁用的普通应用 MUST 仍出现在列表中

#### Scenario: 系统应用专用列表只返回系统应用

- **WHEN** 管理员请求系统应用专用列表，且系统内存在管理端与用户端应用
- **THEN** 响应 MUST 只包含管理端与用户端系统应用
- **AND** 响应 MUST NOT 包含任何普通应用

## ADDED Requirements

### Requirement: 内部系统应用禁止编辑与绑定变更

内部系统应用实例（管理端、用户端）的修改请求 MUST 被拒绝，拒绝时 MUST NOT 改变已存储的实例；对其权限系统绑定的变更请求同样 MUST 被拒绝且 MUST NOT 改变现有绑定。普通应用的修改与绑定变更行为 MUST NOT 受本要求影响。

#### Scenario: 编辑系统应用被拒绝

- **WHEN** 管理员提交修改管理端或用户端系统应用的名称或插件配置
- **THEN** 系统 MUST 以 `SYSTEM_APPLICATION_PROTECTED` 拒绝修改
- **AND** 系统应用已存储的名称与配置 MUST 保持不变

#### Scenario: 变更系统应用绑定被拒绝

- **WHEN** 管理员提交变更管理端或用户端系统应用的权限系统绑定
- **THEN** 系统 MUST 以 `SYSTEM_APPLICATION_PROTECTED` 拒绝变更
- **AND** 系统应用现有绑定 MUST 保持不变
