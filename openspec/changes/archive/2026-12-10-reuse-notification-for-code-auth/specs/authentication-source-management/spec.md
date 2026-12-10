# Spec Delta

## MODIFIED Requirements

### Requirement: 创建认证源必须校验宿主字段和插件 schema

系统 SHALL 在创建认证源时校验实例业务标识、插件标识、名称、安全等级、展示排序、启用状态、本地用户映射字段和插件配置值。实例业务标识 MUST 唯一且符合 URL 安全格式；实例 UUID MUST 由服务端生成。插件标识 MUST 对应当前已加载插件。插件配置值 MUST 按该插件的 schema 校验；未知字段、类型错误和缺少可见必填字段 MUST 被拒绝。带 `visibleWhen` 的字段仅在条件成立时参与必填校验和持久化；条件不成立时即使请求携带该字段，系统 MUST NOT 持久化。

#### Scenario: 合法创建

- **WHEN** 管理员提交已加载插件、唯一实例标识和满足 schema 的配置值
- **THEN** 系统 MUST 持久化实例并返回其标识
- **AND** 实例 MUST 按提交的启用状态出现在公开登录面（若启用）

#### Scenario: 插件未加载

- **WHEN** 创建请求引用的插件标识当前没有对应插件
- **THEN** 系统 MUST 拒绝创建
- **AND** 系统 MUST NOT 持久化实例

#### Scenario: schema 校验失败

- **WHEN** 配置值缺少可见必填字段、类型错误或包含 schema 未声明的字段
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段和错误类型，MUST NOT 回显字段值

#### Scenario: 实例标识冲突

- **WHEN** 创建请求使用的实例业务标识已存在
- **THEN** 系统 MUST 拒绝创建并返回冲突错误

#### Scenario: notification 模式创建不要求通道字段

- **WHEN** 创建邮箱或短信认证源，`deliveryMode=notification`，且未提供 SMTP 或 provider 字段
- **THEN** 系统 MUST 接受创建
- **AND** 实例 attributes MUST NOT 持久化这些不可见字段

#### Scenario: own 模式缺少通道字段被拒绝

- **WHEN** 创建 `deliveryMode=own` 的邮箱或短信认证源，且缺少 SMTP 或 provider 必填字段
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段和错误类型

#### Scenario: 创建时忽略不可见字段

- **WHEN** 创建请求在 `deliveryMode=notification` 时仍携带 SMTP 或 provider 字段
- **THEN** 系统 MUST NOT 持久化这些字段
- **AND** 响应 MUST NOT 回显这些字段值

### Requirement: 认证源详情必须返回字段级配置视图

系统 SHALL 在管理详情中按插件 schema 返回字段级配置视图。非密钥字段 MUST 返回其值；密钥字段 MUST 只返回已配置或未配置状态。详情 MUST NOT 返回原始 `auth_plugin_attributes`，MUST NOT 返回 schema 未声明的存储字段。条件不成立的字段 MUST NOT 返回，其密钥状态 MUST NOT 返回。

#### Scenario: 详情包含密钥

- **WHEN** 管理员查询一个已配置 OIDC 客户端密钥的实例详情
- **THEN** 响应 MUST 返回非密钥字段值
- **AND** 密钥字段 MUST 只返回 `configured` 状态
- **AND** 响应 MUST NOT 包含密钥值或原始 attributes

#### Scenario: 存储中存在 schema 未声明的字段

- **WHEN** 实例存储的 attributes 包含 schema 未声明的 key
- **THEN** 详情 MUST NOT 返回该 key
- **AND** 后续更新 MUST 保留该 key，避免插件升级时丢失数据

#### Scenario: 详情隐藏不可见字段

- **WHEN** 实例的 `deliveryMode=notification`，且存储中仍残留 SMTP 或 provider 字段
- **THEN** 详情 MUST NOT 返回这些字段
- **AND** `smtpPassword` 等密钥状态 MUST NOT 返回

#### Scenario: 切换模式后详情不返回旧通道字段

- **WHEN** 实例从 `deliveryMode=own` 切换为 `notification` 并保存成功
- **THEN** 后续详情 MUST NOT 返回旧 SMTP 或 provider 字段
- **AND** 原密钥字段 MUST 显示为未配置或不出现在 secretStates 中

### Requirement: 修改必须按插件 schema 重新校验配置

系统 SHALL 在每次更新时按插件 schema 重新校验非密钥配置值，并按提交值整体替换非密钥字段。缺少可见必填字段、类型错误或包含 schema 未声明的字段时，系统 MUST 拒绝更新且 MUST NOT 改变已存储的配置。字段可见性 MUST 按更新后的控制字段值重新求值；从可见变为不可见的字段（包括 secret）MUST 从存储中移除；从不可见变为可见的必填字段 MUST 按新值校验。

#### Scenario: 更新包含非法字段

- **WHEN** 更新请求包含 schema 未声明的字段或错误类型的值
- **THEN** 系统 MUST 拒绝更新
- **AND** 已存储的配置 MUST 保持不变

#### Scenario: 缺少必填字段

- **WHEN** 更新请求缺少一个可见的必填非密钥字段
- **THEN** 系统 MUST 拒绝更新
- **AND** 已存储的配置 MUST 保持不变

#### Scenario: 切换到 notification 模式清理通道字段

- **WHEN** 管理员把 `deliveryMode` 从 `own` 切换为 `notification`
- **THEN** 系统 MUST 从实例 attributes 移除 SMTP 或 provider 字段
- **AND** 密钥字段 MUST 一并移除，不得保留旧密钥
- **AND** 验证码参数、短信 `phoneRegion`、`messageTemplate` 等仍可见字段 MUST 保持不变

#### Scenario: 切换到 own 模式要求通道字段

- **WHEN** 管理员把 `deliveryMode` 从 `notification` 切换为 `own`，且未提供可见必填的 SMTP 或 provider 字段
- **THEN** 系统 MUST 拒绝更新
- **AND** 已存储的配置 MUST 保持不变

#### Scenario: 从 own 切换到 notification 后仍保留策略配置

- **WHEN** 邮箱或短信实例从 `own` 切换到 `notification`
- **THEN** 验证码长度、有效期、重发冷却、尝试次数与消息模板等仍可见字段 MUST 保留
- **AND** 仅不可见的通道字段及其密钥 MUST 被移除

### Requirement: 管理面必须按插件 schema 渲染配置表单

系统 SHALL 在管理页按插件 schema 渲染插件配置字段，并将宿主字段与插件字段分区展示。schema 为空的插件 MUST 只展示宿主字段。遇到不支持的字段类型时，管理页 MUST 显示明确的不可用提示，MUST NOT 静默丢弃该字段。带 `visibleWhen` 的字段 MUST 按当前控制字段值显示或隐藏；隐藏字段 MUST 不提交。

#### Scenario: 渲染 OIDC 字段

- **WHEN** 管理员选择 OIDC 插件创建认证源
- **THEN** 管理页 MUST 按 schema 展示 issuer、clientId、clientSecret、redirectUri 和 scopes 字段
- **AND** 密钥字段 MUST 以只写控件展示

#### Scenario: 空 schema

- **WHEN** 管理员选择没有插件配置字段的密码插件
- **THEN** 管理页 MUST 只展示宿主字段
- **AND** 创建请求 MUST 不需要插件配置值

#### Scenario: 不支持的字段类型

- **WHEN** schema 包含管理页不支持的字段类型
- **THEN** 管理页 MUST 显示明确的不可用提示
- **AND** MUST NOT 静默提交或丢弃该字段

#### Scenario: 邮件 notification 模式隐藏 SMTP 字段

- **WHEN** 管理员把邮箱认证源的 `deliveryMode` 设置为 `notification`
- **THEN** 管理页 MUST 隐藏 SMTP 主机、端口、SSL、STARTTLS、用户名、密码、超时、发件人与发件人名称字段
- **AND** 页面 MUST 继续显示 `deliveryMode`、主题与验证码参数

#### Scenario: 短信 notification 模式隐藏 provider

- **WHEN** 管理员把短信认证源的 `deliveryMode` 设置为 `notification`
- **THEN** 管理页 MUST 隐藏 `provider`
- **AND** 页面 MUST 继续显示 `phoneRegion`、`messageTemplate`、验证码参数与发送限额

#### Scenario: 切换模式立即刷新字段

- **WHEN** 管理员在表单中切换 `deliveryMode`
- **THEN** 管理页 MUST 立即显示或隐藏对应条件字段
- **AND** 保存请求 MUST NOT 包含已隐藏字段
