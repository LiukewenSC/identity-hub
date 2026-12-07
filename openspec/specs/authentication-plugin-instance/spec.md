# authentication-plugin-instance Specification

## Purpose

定义认证插件与租户认证源实例的边界，使同一插件可以配置多个相互隔离的认证源实例，并由实例承载协议私有配置、安全等级和本地用户映射。

## Requirements

### Requirement: 认证插件必须通过稳定插件标识注册

系统 SHALL 使用插件提供的 `authenticationPluginId` 作为认证插件类型标识，并据此查找插件实现。认证插件定义 MUST NOT 依赖独立的插件数据库表。

#### Scenario: 已注册插件可按标识查找

- **WHEN** 认证源实例的 `authenticationPluginId` 对应一个已注册插件
- **THEN** 系统 MUST 能够找到该插件并读取其交互类型和认证能力

#### Scenario: 未注册插件必须拒绝认证

- **WHEN** 认证源实例的 `authenticationPluginId` 没有对应插件
- **THEN** 系统 MUST 拒绝发起认证，且 MUST NOT 回退到其他插件

### Requirement: 认证源必须是认证插件下的实例

系统 SHALL 将 `AuthenticationPluginInstance` 视为某个租户下的认证源实例。实例 MUST 包含 `authenticationPluginId`、实例名称、安全等级、启用状态、展示排序、`auth_plugin_attributes` 和 `user_field_mapping`。认证交互类型 MUST 来自插件，MUST NOT 作为实例独立配置。

#### Scenario: 同一插件配置多个实例

- **WHEN** 系统为同一 OIDC 插件创建两个认证源实例，并分别配置不同 issuer 和客户端凭据
- **THEN** 两个实例 MUST 能够独立发起认证和完成回调
- **AND** 一个实例的配置 MUST NOT 被另一个实例使用

#### Scenario: 认证源列表返回实例信息

- **WHEN** 客户端查询可用认证源列表
- **THEN** 每项 MUST 返回 `authenticationPluginId`、实例名称、实例安全等级和插件交互类型
- **AND** MUST NOT 返回已废弃的实例标识字段

### Requirement: 插件私有配置必须与实例绑定

系统 SHALL 将插件私有配置保存在认证源实例的 `auth_plugin_attributes` 中，并由对应插件解释。宿主 MUST NOT 以协议私有语义解释 attributes；MAY 依据插件声明的通用 schema 做结构和类型校验。宿主 MUST NOT 在公开认证面或应用日志中返回 attributes；受信管理面 MAY 返回 schema 派生的字段级视图，但 MUST NOT 返回原始 attributes，密钥字段 MUST 只返回配置状态。

#### Scenario: 列表不泄露插件配置

- **WHEN** 客户端查询包含 OIDC 客户端密钥的公开认证源列表
- **THEN** 响应 MUST NOT 包含 `auth_plugin_attributes` 或其中的客户端密钥

#### Scenario: 本地演示密钥不进入版本库

- **WHEN** 本地演示 OIDC 实例由种子数据初始化
- **THEN** 版本库中的 `data.sql` MUST NOT 包含真实客户端密钥
- **AND** 系统 MUST 从环境变量或本地忽略文件读取演示密钥，再写入该实例的 `auth_plugin_attributes`

#### Scenario: 插件配置无效

- **WHEN** 认证源实例的 attributes 缺少对应插件要求的配置或格式非法
- **THEN** 系统 MUST 拒绝该实例的认证请求
- **AND** 错误响应 MUST NOT 泄露 attributes 内容

#### Scenario: 管理详情不泄露密钥

- **WHEN** 管理员查询包含 OIDC 客户端密钥的认证源详情
- **THEN** 响应 MUST 只返回 schema 声明的非密钥字段值
- **AND** 密钥字段 MUST 只返回已配置或未配置状态
- **AND** 响应 MUST NOT 包含原始 `auth_plugin_attributes`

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
