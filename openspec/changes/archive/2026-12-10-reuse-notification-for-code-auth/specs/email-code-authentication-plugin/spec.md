# Spec Delta

## MODIFIED Requirements

### Requirement: 验证码发送必须绑定认证轨迹并限制频率

系统 SHALL 在发送验证码前校验认证轨迹存在、未过期、未消费且属于当前插件实例。验证码 MUST 与轨迹绑定、设置有效期、按配置限制重发间隔。宿主在发送阶段 MUST NOT 消费轨迹或回填认证身份。

#### Scenario: 发送验证码

- **WHEN** 用户为有效轨迹提交已注册邮箱
- **THEN** 插件 MUST 生成一次性验证码并通过当前 `deliveryMode` 对应的发送通道发送：`own` 使用实例 SMTP 配置，`notification` 使用邮件通知当前启用实例
- **AND** 验证码 MUST 只在配置的有效期内可用
- **AND** 宿主 MUST NOT 将轨迹标记为认证成功

#### Scenario: 重发过于频繁

- **WHEN** 同一轨迹在重发冷却期内再次请求验证码
- **THEN** 系统 MUST 拒绝发送并返回可理解的限流错误
- **AND** MUST NOT 使旧验证码重新生效

#### Scenario: 轨迹已过期或已消费

- **WHEN** 发送请求携带的轨迹不存在、已过期或已消费
- **THEN** 系统 MUST 拒绝发送验证码
- **AND** MUST NOT 调用任何发送通道

### Requirement: SMTP 配置必须按认证源实例隔离且允许初始化密钥

当 `deliveryMode` 为 `own` 时，系统 SHALL 从当前认证源实例的私有配置读取 SMTP 主机、端口、加密方式、账号、密码、发件人与验证码参数。实例配置 MUST NOT 出现在认证源列表、响应体或应用日志中。初始化 SQL MAY 包含本地联调 SMTP 密码，但响应、异常与应用日志 MUST NOT 泄露该密码。

#### Scenario: 不同实例使用各自 SMTP 配置

- **WHEN** 两个邮箱验证码实例的 `deliveryMode` 均为 `own`，且配置不同的 SMTP 主机或账号
- **THEN** 每个实例 MUST 使用自己的配置发送验证码
- **AND** MUST NOT 串用另一实例的账号或密码

#### Scenario: 配置缺失或非法

- **WHEN** `deliveryMode` 为 `own` 且实例缺少 SMTP 必填配置或配置格式非法
- **THEN** 系统 MUST 拒绝发起或完成邮箱验证码认证
- **AND** 错误响应 MUST NOT 包含 SMTP 账号、密码或主机细节

#### Scenario: 本地联调密钥允许进入初始化 SQL

- **WHEN** 本地种子实例以 `deliveryMode=own` 需要 SMTP 配置
- **THEN** 初始化 SQL MAY 包含本地联调 SMTP 密码
- **AND** 响应、异常与应用日志 MUST NOT 泄露该密码

### Requirement: 邮箱验证码插件必须提供管理面配置 schema

邮箱验证码插件 SHALL 随插件 JAR 提供 `META-INF/authentication-plugin/system_plugin_email_code/schema.json`，声明 `deliveryMode`、SMTP 主机、端口、SSL、STARTTLS、用户名、密码、超时、发件人、主题与验证码参数。`deliveryMode` MUST 为 select，取值为 `own` 或 `notification`，未配置时按 `own` 处理。SMTP 连接、认证、发件人与超时字段 MUST 声明 `visibleWhen`：仅当 `deliveryMode=own` 时可见。`smtpPassword` MUST 作为只写密钥字段，管理详情 MUST 只返回其已配置状态；创建和更新 MUST 按 schema 校验可见字段的必填、类型与取值范围。

#### Scenario: 管理端读取邮箱验证码配置字段

- **WHEN** 管理员选择邮箱验证码插件创建认证源
- **THEN** 管理页 MUST 按 schema 展示 `deliveryMode`、SMTP 与验证码配置字段
- **AND** `deliveryMode` MUST 以选择控件展示 `own` 和 `notification`
- **AND** `smtpPassword` MUST 以只写控件展示
- **AND** 已配置密码的实例详情 MUST 只返回已配置状态

#### Scenario: notification 模式隐藏 SMTP 字段

- **WHEN** 管理员将 `deliveryMode` 设置为 `notification`
- **THEN** 管理页 MUST 隐藏 SMTP 主机、端口、SSL、STARTTLS、用户名、密码、超时、发件人与发件人名称字段
- **AND** 保存请求 MUST NOT 包含这些字段
- **AND** 这些字段 MUST NOT 参与必填校验

#### Scenario: notification 模式下缺少 SMTP 字段仍可保存

- **WHEN** 管理员以 `deliveryMode=notification` 创建邮箱验证码实例且不提供任何 SMTP 字段
- **THEN** 系统 MUST 接受创建
- **AND** 实例 attributes MUST NOT 持久化 SMTP 字段

#### Scenario: 切换回 own 模式要求 SMTP 必填字段

- **WHEN** 管理员把 `deliveryMode` 从 `notification` 切换为 `own` 且未提供 SMTP 主机、端口或发件人
- **THEN** 系统 MUST 拒绝保存
- **AND** 已存储配置 MUST 保持不变

#### Scenario: 仅通过管理端完成 SMTP 配置

- **WHEN** 管理员以 `deliveryMode=own` 填写 SMTP 主机、端口、发件人与验证码参数并保存
- **THEN** 系统 MUST 将配置持久化到该实例的私有配置
- **AND** 邮箱验证码发送 MUST 使用该实例配置
- **AND** 系统 MUST NOT 要求本地 `data/email-code-config.json` 才能发送

#### Scenario: 管理端更新保留已配置密码

- **WHEN** 管理员以 `deliveryMode=own` 修改 SMTP 主机或验证码参数但未输入新密码
- **THEN** 系统 MUST 保留原 SMTP 密码
- **AND** 详情 MUST 继续显示密码已配置

#### Scenario: 默认实例通过实例 attributes 提供 SMTP 配置

- **WHEN** 使用全新数据库启动服务并查看 `email-code` 实例，且该实例的 `deliveryMode=own`
- **THEN** 该实例的 `auth_plugin_attributes` MUST 包含 SMTP 主机、端口、加密方式、账号、密码、发件人与验证码参数
- **AND** 系统 MUST NOT 依赖 `data/email-code-config.json` 等实例外文件才能发送验证码

#### Scenario: 缺少邮件必填配置

- **WHEN** 管理员以 `deliveryMode=own` 创建邮箱验证码实例时缺少 SMTP 主机、端口或发件人
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段与错误类型

## ADDED Requirements

### Requirement: 邮件认证源必须支持通知投递模式

邮箱验证码认证源 SHALL 支持 `deliveryMode=notification`：通过宿主提供的通知投递能力，使用 `system_notify_email` 插件当前启用的唯一实例发送验证码，MUST NOT 使用用户通知默认插件，MUST NOT 由认证源指定通知实例。认证插件 MUST NOT 直接依赖通知插件契约或读取通知实例配置；通知源未加载或没有启用实例时 MUST 返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`，MUST NOT 尝试 SMTP。

#### Scenario: notification 模式使用邮件通知启用实例

- **WHEN** 邮箱验证码实例的 `deliveryMode=notification`，且 `system_notify_email` 存在一个启用实例
- **THEN** 插件 MUST 通过宿主通知端口向该启用实例发送验证码
- **AND** MUST NOT 读取或使用认证源中的 SMTP 字段
- **AND** MUST NOT 使用用户通知默认插件或其他通知插件

#### Scenario: 没有启用邮件通知实例

- **WHEN** `deliveryMode=notification` 且 `system_notify_email` 没有任何启用实例
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 调用 SMTP
- **AND** MUST NOT 保留刚写入的验证码挑战

#### Scenario: 邮件通知插件未加载

- **WHEN** `deliveryMode=notification` 且当前进程没有 `system_notify_email` 插件
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 回退到 SMTP 或其他通知插件

#### Scenario: 通知发送失败

- **WHEN** 通知插件在发送验证码邮件时返回发送失败
- **THEN** 系统 MUST 返回 `EMAIL_SEND_FAILED`
- **AND** MUST NOT 在响应、异常或日志中泄露 SMTP 配置、收件人或邮件正文
- **AND** MUST 删除刚写入的验证码挑战

#### Scenario: 切换到 notification 模式清理 SMTP 配置

- **WHEN** 管理员把邮箱验证码实例从 `deliveryMode=own` 切换为 `notification`
- **THEN** 系统 MUST 从实例 attributes 移除 SMTP 连接、认证、发件人与超时字段，包括 `smtpPassword`
- **AND** 详情 MUST NOT 返回这些字段或密码已配置状态
