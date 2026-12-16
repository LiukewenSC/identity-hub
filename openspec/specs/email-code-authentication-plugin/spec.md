# email-code-authentication-plugin Specification

## Purpose

定义邮箱验证码认证源的可观察行为：通过邮箱定位本地账号、发送一次性验证码、校验验证码并返回稳定身份，同时保证验证码与 SMTP 配置不泄露。

## Requirements

### Requirement: 邮箱验证码必须作为第一步内联认证源

系统 SHALL 将邮箱验证码插件注册为支持第一步与第二步认证的 INLINE 插件，认证入口返回邮箱验证码页面地址。插件 MUST NOT 自动创建本地账号。

#### Scenario: 认证源列表展示邮箱登录

- **WHEN** 邮箱验证码实例已启用且插件已注册
- **THEN** 第一步认证源列表 MUST 返回该实例，交互类型为 INLINE
- **AND** 前端 MUST 进入邮箱验证码页面而不是密码页面

#### Scenario: 第二步认证源列表展示邮箱登录

- **WHEN** 邮箱验证码实例已启用且插件已注册，当前登录处于等待第二步认证阶段且该实例未被排除
- **THEN** 第二步认证源列表 MUST 返回该实例，交互类型为 INLINE
- **AND** 前端 MUST 进入邮箱验证码页面而不是密码页面

#### Scenario: 邮箱未匹配本地账号

- **WHEN** 用户提交的邮箱在用户目录中不存在
- **THEN** 系统 MUST 拒绝完成认证
- **AND** MUST NOT 自动创建账号
- **AND** 发送阶段 MUST 返回统一的成功提示，不暴露邮箱是否存在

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

### Requirement: 验证码校验必须一次性且限制尝试次数

系统 SHALL 在宿主完成轨迹校验后由插件校验验证码。验证码 MUST 使用常量时间比较、MUST 在成功后原子消费、MUST 在失败时累计尝试次数，超过上限后 MUST 失效。未认证的校验失败 MUST NOT 计入账号锁定计数（目的地不符与口令错误均不得以任何目的地账号上报锁定）；失败 MUST 改计入按目的地窗口的频控计数，达阈值后窗口内拒绝校验。目的地进入缓存键时 MUST 使用 HMAC 派生材料。

#### Scenario: 验证码正确

- **WHEN** 用户在有效期内提交与当前轨迹匹配的正确验证码
- **THEN** 插件 MUST 返回匹配本地账号的用户 UUID、用户名和显示名
- **AND** 验证码 MUST 被消费，后续重复提交 MUST 失败
- **AND** 宿主 MUST 将轨迹标记为认证成功

#### Scenario: 验证码错误

- **WHEN** 用户提交的验证码与当前轨迹不匹配
- **THEN** 插件 MUST 拒绝认证并返回验证码错误
- **AND** 本次尝试 MUST 计入尝试次数
- **AND** MUST NOT 回填认证成功身份

#### Scenario: 尝试次数超限

- **WHEN** 同一验证码的失败尝试达到配置上限
- **THEN** 插件 MUST 使该验证码失效并拒绝后续校验
- **AND** 用户 MUST 需要重新发送验证码

#### Scenario: 验证码过期

- **WHEN** 用户提交的验证码已超过有效期
- **THEN** 插件 MUST 拒绝认证
- **AND** MUST NOT 消费该验证码对应的认证轨迹

#### Scenario: 目的地不符的失败不污染他人锁定

- **WHEN** 提交的目的地与发码时固化的目的地不一致而校验失败
- **THEN** 系统 MUST NOT 把失败计入提交目的地所指账号的锁定计数
- **AND** 本次失败 MUST 计入本次轨迹的尝试次数

#### Scenario: 目的地失败窗口达阈值后拒绝校验

- **WHEN** 某目的地的验证码失败次数在窗口内达到限制阈值
- **THEN** 插件 MUST 在窗口到期前拒绝该目的地的后续校验尝试
- **AND** 拒绝文案 MUST 与普通验证码错误一致（不泄露限流状态）
- **AND** 窗口内新的合法发送仍受既有发送频控约束

### Requirement: 邮箱验证码登录必须校验本地账号状态

系统 SHALL 在发送和校验阶段检查本地账号状态。账号被锁定、未启用或已归档时，插件 MUST 拒绝认证并返回对应错误码，MUST NOT 发送验证码或建立登录会话。

#### Scenario: 账号被锁定

- **WHEN** 邮箱匹配的本地账号处于锁定状态
- **THEN** 系统 MUST 返回 USER_IS_LOCKED
- **AND** MUST NOT 继续校验验证码或建立会话

#### Scenario: 账号未启用或已归档

- **WHEN** 邮箱匹配的本地账号未启用或已归档
- **THEN** 系统 MUST 返回 USER_IS_NOT_ENABLED 或 USER_IS_ARCHIVED
- **AND** MUST NOT 建立登录会话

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

### Requirement: 验证码页面必须完成两步交互并复用既有登录完成流程

系统 SHALL 提供邮箱验证码页面：第一步认证时先提交邮箱并请求验证码，再提交验证码；第二步认证时 MUST NOT 要求提交邮箱，直接请求发送至绑定邮箱后提交验证码。校验成功后 MUST 通过对应步骤的完成认证接口消费轨迹、推进状态机并获取结果；发送或校验阶段 MUST NOT 直接建立登录会话。

#### Scenario: 邮箱验证码登录闭环

- **WHEN** 用户在邮箱验证码页面完成发送与校验，且宿主轨迹校验通过
- **THEN** 前端 MUST 调用完成认证接口并获取登录结果
- **AND** 登录会话 MUST 只在完成认证接口消费成功轨迹后建立

#### Scenario: 第二步页面不要求输入邮箱

- **WHEN** 用户在第二步认证阶段进入邮箱验证码页面
- **THEN** 页面 MUST NOT 展示或要求填写邮箱输入
- **AND** 用户 MUST 只需请求发送验证码并提交收到的验证码

#### Scenario: 验证码校验成功但尚未完成登录

- **WHEN** 验证码校验接口返回成功
- **THEN** 响应 MUST NOT 下发登录会话 Cookie
- **AND** MUST NOT 直接创建登录会话

### Requirement: 验证码与 SMTP 敏感材料不得泄露

系统 MUST NOT 在响应体、错误信息或应用日志中输出验证码明文、验证码哈希、SMTP 密码或完整邮件内容。验证码在持久化时 MUST 只保存哈希或等价的不可逆摘要。

#### Scenario: 认证失败日志检查

- **WHEN** 邮箱验证码认证因任意原因失败
- **THEN** 应用日志 MUST NOT 包含验证码明文、SMTP 密码或完整邮件正文
- **AND** 响应体 MUST NOT 泄露插件私有配置

#### Scenario: 列表接口检查

- **WHEN** 客户端查询认证源列表
- **THEN** 响应 MUST NOT 包含 SMTP 配置或验证码挑战状态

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

### Requirement: 第二步发送必须直发预期账号绑定的邮箱

系统 SHALL 在第二步发送阶段按轨迹的预期用户数字 ID 查询本地账号，使用该账号绑定的邮箱作为发送目标，并继续遵守既有轨迹绑定与发送限流要求。第二步 MUST 忽略客户端传入的目标地址；预期账号未绑定邮箱时 MUST 显式拒绝发送，MUST NOT 返回假象成功提示。

#### Scenario: 向绑定邮箱直发验证码

- **WHEN** 第二步轨迹请求发送验证码且预期账号已绑定邮箱
- **THEN** 插件 MUST 向该绑定邮箱发送一次性验证码
- **AND** 系统 MUST NOT 要求用户输入或确认邮箱
- **AND** 系统 MUST NOT 向客户端传入的其他地址发送验证码

#### Scenario: 未绑定邮箱显式失败

- **WHEN** 第二步轨迹请求发送验证码但预期账号未绑定邮箱
- **THEN** 系统 MUST 拒绝发送并返回 `DESTINATION_NOT_BOUND`
- **AND** 系统 MUST NOT 调用任何发送通道
- **AND** 系统 MUST NOT 返回统一成功提示

#### Scenario: 第二步发送时账号状态不可用

- **WHEN** 第二步轨迹预期账号处于锁定、未启用或已归档状态
- **THEN** 系统 MUST 返回对应账号状态错误码
- **AND** 系统 MUST NOT 发送验证码

### Requirement: 第二步校验必须绑定预期身份

系统 SHALL 在第二步校验阶段以发送时绑定的邮箱为准校验验证码，并要求解出的本地账号数字 ID 与轨迹预期用户数字 ID 一致；既有的一次性消费与尝试次数限制继续适用。身份不一致时 MUST 拒绝且 MUST NOT 回填成功身份。

#### Scenario: 验证码正确且身份一致

- **WHEN** 用户在第二步提交有效期内与当前轨迹匹配的正确验证码
- **THEN** 插件 MUST 返回预期账号的身份
- **AND** 验证码 MUST 被消费，后续重复提交 MUST 失败

#### Scenario: 解出身份与预期不一致

- **WHEN** 第二步校验解出的本地账号与预期用户数字 ID 不一致
- **THEN** 系统 MUST 拒绝认证
- **AND** 宿主 MUST NOT 回填认证成功身份或建立登录会话
