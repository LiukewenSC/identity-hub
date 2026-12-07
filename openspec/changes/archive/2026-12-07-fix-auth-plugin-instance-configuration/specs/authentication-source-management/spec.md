# Spec Delta

## ADDED Requirements

### Requirement: 内置可配置插件必须提供可加载的配置 schema

系统 SHALL 为所有带插件私有配置的内置认证插件提供 `schema.json`，使管理面能够读取字段描述并执行创建、详情和更新校验。管理插件目录 MUST 将 OIDC、密码、SAML 与邮箱验证码插件的 schema 状态标记为可用；schema 缺失或非法时 MUST 保持原有降级行为，不得阻断公开登录。

#### Scenario: 四个内置插件的 schema 均可加载

- **WHEN** 管理员查询已加载插件的配置目录
- **THEN** OIDC、密码、SAML 与邮箱验证码插件的 schema 状态 MUST 均为可用
- **AND** SAML 与邮箱验证码插件 MUST 返回非空的字段描述
- **AND** 密码插件 MUST 返回空字段列表

#### Scenario: 使用插件 schema 创建实例

- **WHEN** 管理员为 SAML 或邮箱验证码插件提交满足 schema 的配置值
- **THEN** 系统 MUST 接受创建请求并持久化配置
- **AND** 系统 MUST NOT 以配置描述不可用拒绝请求

### Requirement: 管理表单必须保留未显式设置的布尔默认值

管理表单 SHALL 区分“用户显式选择 false”和“用户未操作”。当 schema 布尔字段没有声明默认值且用户未操作时，表单 MUST NOT 提交该字段；当 schema 声明了默认值或用户显式切换控件时，表单 MUST 提交对应的布尔值。该规则 MUST NOT 改变后端对已存储布尔值的读取。

#### Scenario: 未操作 STARTTLS 时使用插件默认值

- **WHEN** 管理员创建邮箱验证码实例，并保持 `smtpStarttls` 未操作
- **THEN** 请求 MUST NOT 包含 `smtpStarttls`
- **AND** 插件 MUST 按自身默认规则决定是否启用 STARTTLS

#### Scenario: 用户显式关闭 STARTTLS

- **WHEN** 管理员显式将 `smtpStarttls` 切换为关闭
- **THEN** 请求 MUST 提交 `smtpStarttls=false`
- **AND** 系统 MUST 持久化该显式值

### Requirement: 可选密钥必须支持显式清除

管理面 SHALL 允许管理员显式清除已配置的可选密钥字段，并在更新请求中以 `null` 表达清除意图。清除成功后，详情 MUST 将该密钥标记为未配置。必填密钥 MUST NOT 被清除；清除必填密钥的请求 MUST 被拒绝且保留原值。

#### Scenario: 清除邮箱 SMTP 密码

- **WHEN** 管理员显式清除邮箱验证码实例的 `smtpPassword`
- **THEN** 更新请求 MUST 携带 `smtpPassword: null`
- **AND** 系统 MUST 删除已存储的密码
- **AND** 详情 MUST 将 `smtpPassword` 标记为未配置

#### Scenario: 必填密钥不允许清除

- **WHEN** 管理员尝试清除 OIDC 实例的必填 `clientSecret`
- **THEN** 系统 MUST 拒绝更新
- **AND** 已存储的密钥 MUST 保持不变
