# Spec Delta

## REMOVED Requirements

### Requirement: 插件私有配置必须与实例绑定

**Reason**: 初始化策略调整，允许本地联调密钥进入初始化 SQL；原场景要求 `data.sql` 不得包含真实客户端密钥。

**Migration**: 使用管理面或初始化 SQL 维护本地联调密钥；响应、异常与应用日志继续禁止泄露。

## ADDED Requirements

### Requirement: 插件私有配置必须与实例绑定并允许初始化密钥

系统 SHALL 将插件私有配置保存在认证源实例的 `auth_plugin_attributes` 中，并由对应插件解释。宿主 MUST NOT 以协议私有语义解释 attributes；MAY 依据插件声明的通用 schema 做结构和类型校验。宿主 MUST NOT 在公开认证面或应用日志中返回 attributes；受信管理面 MAY 返回 schema 派生的字段级视图，但 MUST NOT 返回原始 attributes，密钥字段 MUST 只返回配置状态。

#### Scenario: 列表不泄露插件配置

- **WHEN** 客户端查询包含 OIDC 客户端密钥的公开认证源列表
- **THEN** 响应 MUST NOT 包含 `auth_plugin_attributes` 或其中的客户端密钥

#### Scenario: 本地演示密钥允许进入初始化 SQL

- **WHEN** 本地演示 OIDC 实例由种子数据初始化
- **THEN** 初始化 SQL MAY 包含本地联调客户端密钥
- **AND** 响应、异常与应用日志 MUST NOT 泄露该密钥

#### Scenario: 插件配置无效

- **WHEN** 认证源实例的 attributes 缺少对应插件要求的配置或格式非法
- **THEN** 系统 MUST 拒绝该实例的认证请求
- **AND** 错误响应 MUST NOT 泄露 attributes 内容

#### Scenario: 管理详情不泄露密钥

- **WHEN** 管理员查询包含 OIDC 客户端密钥的认证源详情
- **THEN** 响应 MUST 只返回 schema 声明的非密钥字段值
- **AND** 密钥字段 MUST 只返回已配置或未配置状态
- **AND** 响应 MUST NOT 包含原始 `auth_plugin_attributes`
