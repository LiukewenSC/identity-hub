# Spec Delta

## MODIFIED Requirements

### Requirement: 应用实例列表必须包含禁用实例且不泄露配置

系统 SHALL 在管理列表中返回全部应用实例，包括已禁用实例，并按名称和实例标识稳定排序。列表项 MUST 包含实例标识、插件标识、实例键、名称、插件展示名称、插件是否可用和启用状态。列表 MUST NOT 返回插件私有配置值、密钥或原始 `application_plugin_attributes`。

#### Scenario: 禁用实例出现在管理列表

- **WHEN** 一个应用实例被禁用后管理员请求列表
- **THEN** 该实例 MUST 仍然出现
- **AND** 其启用状态 MUST 显示为禁用

#### Scenario: 列表不返回配置值

- **WHEN** 管理员请求应用实例列表
- **THEN** 响应 MUST NOT 包含 `configValues`、`secretStates`、`application_plugin_attributes` 或任何密钥值

### Requirement: 删除应用实例必须是永久删除

系统 SHALL 在删除应用实例时永久移除实例记录。删除后，实例 MUST 不出现在管理列表或公开解析中，MUST NOT 再被用于发起授权或完成回调。删除种子实例后，后续启动 MUST NOT 因种子脚本重新插入该实例。内部系统应用实例（管理端、用户端）MUST NOT 被删除，删除请求 MUST 被拒绝。

#### Scenario: 删除后不再可用

- **WHEN** 管理员删除一个应用实例
- **THEN** 管理列表和公开解析 MUST 不再返回该实例
- **AND** 使用其实例键发起授权 MUST 失败

#### Scenario: 删除种子实例后重启

- **WHEN** 管理员删除一个由种子创建的应用实例并重启服务
- **THEN** 该实例 MUST NOT 被种子脚本重新插入
- **AND** 其他种子实例 MUST 保持原状

#### Scenario: 删除内部系统应用被拒绝

- **WHEN** 管理员试图删除用户端系统应用实例
- **THEN** 系统 MUST 拒绝该操作
- **AND** 该实例 MUST 保持存在且启用

## REMOVED Requirements

### Requirement: 管理接口必须受静态令牌保护

**Reason**: 管理端改走标准 OIDC 登录并定位到登录人，静态令牌不再作为管理接口准入凭据。

**Migration**: 删除 `X-Admin-Token` 校验与 `IDENTITY_HUB_ADMIN_TOKEN` 配置；管理接口改由管理端登录会话保护，无有效会话返回 401。

### Requirement: 默认应用必须通过独立操作设置且最多一个

**Reason**: 无授权上下文的直接登录被废弃，不再存在"默认应用"概念；各应用入口均以自身客户端身份发起授权。

**Migration**: 删除设置/清除默认应用的管理操作、管理界面入口与实例的默认标记；已存实例的默认标记随字段移除一并废弃。

### Requirement: 创建应用实例必须校验宿主字段和插件 schema

**Reason**: 创建校验中的默认标记与"创建为默认应用须启用"规则随默认应用机制删除而失效，整条以无默认标记的校验规则重新发布，其余创建校验保持不变。

**Migration**: 创建请求删除默认标记字段；应用实例一律以普通实例创建，启用状态由独立启停操作控制。

## ADDED Requirements

### Requirement: 管理接口必须受登录会话保护

系统 SHALL 要求所有 `/api/admin/**` 请求携带有效的管理端登录会话。无会话或会话失效 MUST 返回 401 并拒绝请求，响应 MUST NOT 返回任何应用实例或插件配置数据。公开授权接口 MUST NOT 受管理会话要求影响。管理接口 MUST NOT 再接受静态令牌作为准入凭据。

#### Scenario: 已登录访问

- **WHEN** 请求携带有效的管理端登录会话
- **THEN** 系统 MUST 允许请求进入管理接口

#### Scenario: 会话缺失或失效

- **WHEN** 请求 `/api/admin/v1/application-plugin-instances` 未携带或携带已失效的管理端会话
- **THEN** 系统 MUST 返回 401
- **AND** MUST NOT 返回任何应用实例或插件配置数据

#### Scenario: 公开接口不受影响

- **WHEN** 请求未携带管理端会话
- **THEN** `/application/{applicationPluginId}/authorize` 等公开接口 MUST NOT 被禁用

### Requirement: 创建应用实例的宿主字段与插件 schema 校验

系统 SHALL 在创建应用实例时校验实例标识、插件标识、实例键、名称、启用状态和插件配置值。实例标识 MUST 全局唯一且符合 URL 安全格式；实例 UUID MUST 由服务端生成。插件标识 MUST 对应当前已加载插件。实例键 MUST 非空白、长度不超过 255，且在同一插件下唯一。插件配置值 MUST 按该插件的 schema 校验；未知字段、类型错误和缺少必填字段 MUST 被拒绝。

#### Scenario: 创建合法 OAuth2 应用实例

- **WHEN** 管理员提交唯一实例标识、实例键、名称和符合 schema 的插件配置
- **THEN** 系统 MUST 创建实例并返回字段级详情
- **AND** 实例键 MUST 作为宿主字段返回，而不是出现在插件配置值中

#### Scenario: 实例标识重复

- **WHEN** 创建请求使用已存在的实例标识
- **THEN** 系统 MUST 拒绝创建
- **AND** MUST NOT 改变已有实例

#### Scenario: 同一插件内实例键重复

- **WHEN** 创建请求使用同一插件下已存在的实例键
- **THEN** 系统 MUST 拒绝创建
- **AND** MUST NOT 写入新实例

#### Scenario: 不同插件复用相同实例键

- **WHEN** 两个不同插件分别使用相同的实例键
- **THEN** 系统 MUST 允许创建
- **AND** 两者 MUST 能按插件标识独立解析

#### Scenario: 插件配置不符合 schema

- **WHEN** 创建请求包含未知配置字段、类型错误或缺少必填字段
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误消息 MUST 只包含字段键和错误类型，不包含提交值
