# sms-code-authentication-plugin Specification

## Purpose

定义短信验证码认证源的可观察行为：按手机号定位本地账号、发送一次性验证码、校验验证码并返回稳定身份，同时隔离发送通道配置、限制发送频率并保护验证码与密钥。

## Requirements

### Requirement: 短信验证码必须作为第一步内联认证源

系统 SHALL 将短信验证码插件注册为支持第一步与第二步认证的 INLINE 插件，认证入口 MUST 返回短信验证码页面地址。插件 MUST NOT 自动创建本地账号。

#### Scenario: 认证源列表展示短信登录

- **WHEN** 短信验证码实例已启用且插件已注册
- **THEN** 第一步认证源列表 MUST 返回该实例，交互类型为 INLINE
- **AND** 前端 MUST 进入短信验证码页面而不是密码页面
- **AND** 完成认证后 MUST 复用既有登录状态机与会话建立流程

#### Scenario: 第二步认证源列表展示短信登录

- **WHEN** 短信验证码实例已启用且插件已注册，当前登录处于等待第二步认证阶段且该实例未被排除
- **THEN** 第二步认证源列表 MUST 返回该实例，交互类型为 INLINE
- **AND** 前端 MUST 进入短信验证码页面而不是密码页面

#### Scenario: 手机号未匹配本地账号

- **WHEN** 用户提交的手机号在用户目录中不存在
- **THEN** 系统 MUST 拒绝完成认证
- **AND** MUST NOT 自动创建账号
- **AND** 发送阶段 MUST 返回统一的成功提示，不暴露手机号是否存在

### Requirement: 验证码发送必须绑定认证轨迹并限制频率

系统 SHALL 在发送验证码前校验认证轨迹存在、未过期、未消费且属于当前插件实例。验证码 MUST 与轨迹绑定、设置有效期，并按配置限制同一轨迹重发、同一手机号重发以及同一手机号和实例的每日发送次数。宿主在发送阶段 MUST NOT 消费轨迹或回填认证身份。

#### Scenario: 发送验证码

- **WHEN** 用户为有效轨迹提交已注册手机号
- **THEN** 插件 MUST 生成一次性验证码并通过当前 `deliveryMode` 对应的发送通道发送：`own` 使用实例 mock 通道，`notification` 使用短信通知当前启用实例
- **AND** 验证码 MUST 只在配置的有效期内可用，且不超过轨迹剩余有效期
- **AND** 宿主 MUST NOT 将轨迹标记为认证成功

#### Scenario: 同一轨迹重发过于频繁

- **WHEN** 同一轨迹在重发冷却期内再次请求验证码
- **THEN** 系统 MUST 拒绝发送并返回可理解的限流错误
- **AND** MUST NOT 使旧验证码重新生效

#### Scenario: 同一手机号重发过于频繁

- **WHEN** 同一手机号在手机号冷却期内通过任意轨迹再次请求验证码
- **THEN** 系统 MUST 拒绝发送并返回可理解的限流错误
- **AND** MUST NOT 调用发送通道

#### Scenario: 单手机号达到每日上限

- **WHEN** 同一手机号在配置的统计周期内达到每日发送上限
- **THEN** 系统 MUST 拒绝发送并返回 `SMS_SEND_LIMIT_EXCEEDED`
- **AND** MUST NOT 调用发送通道

#### Scenario: 实例达到全局每日上限

- **WHEN** 当前实例在配置的统计周期内达到全局发送上限
- **THEN** 系统 MUST 拒绝发送并返回 `SMS_SEND_LIMIT_EXCEEDED`
- **AND** MUST NOT 调用发送通道

#### Scenario: 轨迹已过期或已消费

- **WHEN** 发送请求携带的轨迹不存在、已过期或已消费
- **THEN** 系统 MUST 拒绝发送验证码
- **AND** MUST NOT 调用发送通道

### Requirement: 验证码校验必须一次性且限制尝试次数

系统 SHALL 在宿主完成轨迹校验后由插件校验验证码。验证码 MUST 使用常量时间比较、MUST 在成功后原子消费、MUST 在失败时累计尝试次数，超过上限后 MUST 失效。未认证的校验失败 MUST NOT 计入账号锁定计数（目的地不符与口令错误均不得以任何目的地账号上报锁定）；失败 MUST 改计入按目的地窗口的频控计数，达阈值后窗口内拒绝校验。手机号进入缓存键时 MUST 使用 HMAC 派生材料。

#### Scenario: 验证码正确

- **WHEN** 用户在有效期内提交与当前轨迹匹配的正确验证码
- **THEN** 插件 MUST 返回匹配本地账号的用户 UUID、用户名和显示名
- **AND** 验证码 MUST 被消费，后续重复提交 MUST 失败
- **AND** 宿主 MUST 将轨迹标记为认证成功，并将规范化手机号作为外部主体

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

### Requirement: 短信验证码登录必须校验本地账号状态

系统 SHALL 在发送和校验阶段检查本地账号状态。账号被锁定、未启用或已归档时，插件 MUST 拒绝认证并返回对应错误码，MUST NOT 发送验证码或建立登录会话。

#### Scenario: 账号被锁定

- **WHEN** 手机号匹配的本地账号处于锁定状态
- **THEN** 系统 MUST 返回 `USER_IS_LOCKED`
- **AND** MUST NOT 继续校验验证码或建立会话

#### Scenario: 账号未启用或已归档

- **WHEN** 手机号匹配的本地账号未启用或已归档
- **THEN** 系统 MUST 返回 `USER_IS_NOT_ENABLED` 或 `USER_IS_ARCHIVED`
- **AND** MUST NOT 发送验证码或建立登录会话

### Requirement: 手机号必须规范化并唯一匹配本地账号

系统 SHALL 在查询本地账号前将手机号规范化为用户目录存储的格式，并按配置的手机号规则校验。规范化后未命中本地账号时 MUST 拒绝完成认证，MUST NOT 自动创建账号。

#### Scenario: 带格式手机号命中本地账号

- **WHEN** 用户提交带空格、连字符或 `+86` 前缀的手机号，且规范化后与本地账号手机号一致
- **THEN** 系统 MUST 命中该本地账号
- **AND** 外部主体 MUST 使用规范化后的手机号

#### Scenario: 手机号格式非法

- **WHEN** 用户提交的手机号不符合当前实例配置的手机号规则
- **THEN** 系统 MUST 拒绝发送或校验验证码
- **AND** 对外错误码 MUST 为 `INVALID_PHONE_NUMBER`

#### Scenario: 手机号未注册

- **WHEN** 用户提交格式合法但未注册的手机号
- **THEN** 发送阶段 MUST 返回统一成功提示
- **AND** 校验阶段 MUST 拒绝认证且 MUST NOT 建立会话

### Requirement: mock 发送通道必须只在本地记录验证码且不得泄露

当 `deliveryMode` 为 `own` 时，系统 SHALL 提供仅由实例配置显式选择的 mock 发送通道，将验证码明文写入本地忽略目录中的一次性文件。验证码明文、验证码哈希与发送通道密钥 MUST NOT 出现在响应体、错误信息、应用日志或版本库；持久化状态 MUST 只保存哈希或等价的不可逆摘要。

#### Scenario: mock 通道发送验证码

- **WHEN** 实例的 `deliveryMode=own` 且发送通道为 mock，发送校验通过
- **THEN** 插件 MUST 将手机号、验证码明文、有效期与轨迹标识写入本地忽略目录
- **AND** 响应体 MUST 只返回重发冷却时间
- **AND** 应用日志 MUST NOT 包含验证码明文

#### Scenario: mock 写入失败

- **WHEN** `deliveryMode=own` 且 mock 通道无法写入本地文件
- **THEN** 插件 MUST 删除刚创建的验证码挑战状态
- **AND** 系统 MUST 返回 `SMS_SEND_FAILED`
- **AND** MUST NOT 留下无法到达的验证码状态

#### Scenario: 列表与详情检查

- **WHEN** 客户端查询认证源列表或实例详情
- **THEN** 响应 MUST NOT 包含验证码明文、验证码哈希、发送通道密钥或消息模板中的验证码

#### Scenario: notification 模式不写入认证源 mock outbox

- **WHEN** 实例的 `deliveryMode=notification` 且发送校验通过
- **THEN** 认证插件 MUST NOT 写入 `data/sms-outbox/`
- **AND** 验证码投递 MUST 由短信通知渠道处理
- **AND** 响应体与应用日志 MUST NOT 包含验证码明文

### Requirement: 短信通道配置必须按实例隔离且不得泄露

当 `deliveryMode` 为 `own` 时，系统 SHALL 从当前认证源实例的私有配置读取发送通道、验证码参数、消息模板与通道密钥。实例配置 MUST NOT 出现在认证源列表、响应体或应用日志中；密钥字段 MUST 只写不回显。初始化 SQL MAY 包含本地联调密钥，但响应、异常与应用日志 MUST NOT 泄露该密钥。

#### Scenario: 不同实例使用各自配置

- **WHEN** 两个短信验证码实例的 `deliveryMode` 均为 `own`，且配置不同的发送通道或消息模板
- **THEN** 每个实例 MUST 使用自己的配置发送验证码
- **AND** MUST NOT 串用另一实例的密钥或通道

#### Scenario: 配置缺失或非法

- **WHEN** `deliveryMode=own` 且实例缺少发送通道必填配置或配置格式非法
- **THEN** 系统 MUST 拒绝发起或完成短信验证码认证
- **AND** 错误响应 MUST NOT 包含通道密钥、完整手机号或提供商原始错误

#### Scenario: 管理端读取密钥状态

- **WHEN** 实例配置包含只写密钥字段
- **THEN** 管理详情 MUST 只返回该密钥的已配置状态
- **AND** MUST NOT 返回密钥明文

#### Scenario: 本地联调密钥允许进入初始化 SQL

- **WHEN** 本地种子实例以 `deliveryMode=own` 需要短信通道配置
- **THEN** 初始化 SQL MAY 包含本地联调通道密钥
- **AND** 响应、异常与应用日志 MUST NOT 泄露该密钥

### Requirement: 验证码页面必须完成两步交互并复用既有登录完成流程

系统 SHALL 提供短信验证码页面：第一步认证时先提交手机号并请求验证码，再提交验证码；第二步认证时 MUST NOT 要求提交手机号，直接请求发送至绑定手机号后提交验证码。校验成功后 MUST 通过对应步骤的完成认证接口消费轨迹、推进状态机并获取结果；发送或校验阶段 MUST NOT 直接建立登录会话。

#### Scenario: 短信验证码登录闭环

- **WHEN** 用户在短信验证码页面完成发送与校验，且宿主轨迹校验通过
- **THEN** 前端 MUST 调用完成认证接口并获取登录结果
- **AND** 登录会话 MUST 只在完成认证接口消费成功轨迹后建立

#### Scenario: 第二步页面不要求输入手机号

- **WHEN** 用户在第二步认证阶段进入短信验证码页面
- **THEN** 页面 MUST NOT 展示或要求填写手机号输入
- **AND** 用户 MUST 只需请求发送验证码并提交收到的验证码

#### Scenario: 验证码校验成功但尚未完成登录

- **WHEN** 验证码校验接口返回成功
- **THEN** 响应 MUST NOT 下发登录会话 Cookie
- **AND** MUST NOT 直接创建登录会话

### Requirement: 短信验证码插件必须提供管理面配置 schema

短信验证码插件 SHALL 随插件 JAR 提供 `META-INF/authentication-plugin/system_plugin_sms_code/schema.json`，声明 `deliveryMode`、发送通道、验证码长度、有效期、重发冷却、手机号与实例每日上限、尝试次数和消息模板。`deliveryMode` MUST 为 select，取值为 `own` 或 `notification`，未配置时按 `own` 处理。`provider` MUST 声明 `visibleWhen`：仅当 `deliveryMode=own` 时可见且必填。`phoneRegion`、`messageTemplate` 与验证码参数 MUST 在两种模式下可见。`provider` MUST 至少支持 `mock`，`mock` MUST 仅作为本地开发通道；`secret` 字段 MUST 为只写且 MUST NOT 声明默认值。创建和更新 MUST 按 schema 校验可见字段的必填、类型与取值范围。

#### Scenario: 管理端读取短信验证码配置字段

- **WHEN** 管理员选择短信验证码插件创建或编辑认证源
- **THEN** 管理页 MUST 按 schema 展示 `deliveryMode`、发送通道、手机号区域、消息模板与验证码配置字段
- **AND** `deliveryMode` MUST 以选择控件展示 `own` 和 `notification`
- **AND** `provider` MUST 以选择控件展示并包含 `mock`
- **AND** 已配置的 `secret` 字段 MUST 只返回已配置状态

#### Scenario: notification 模式隐藏 provider

- **WHEN** 管理员将 `deliveryMode` 设置为 `notification`
- **THEN** 管理页 MUST 隐藏 `provider`
- **AND** 保存请求 MUST NOT 包含 `provider`
- **AND** `provider` MUST NOT 参与必填校验
- **AND** `phoneRegion`、`messageTemplate` 与验证码参数 MUST 继续展示

#### Scenario: 管理端保存非法配置

- **WHEN** 管理员以 `deliveryMode=own` 提交缺少 `provider`、类型错误或超出取值范围的配置
- **THEN** 系统 MUST 拒绝保存
- **AND** 错误 MUST 只标识字段与错误类型，不包含密钥或完整手机号

#### Scenario: mock 通道仅由显式配置启用

- **WHEN** `deliveryMode=own` 且管理员未选择 `mock` 作为发送通道
- **THEN** 系统 MUST NOT 将验证码写入本地 mock 目录
- **AND** 发送 MUST 使用当前实例显式配置的通道

### Requirement: 短信认证源必须支持通知投递模式

短信验证码认证源 SHALL 支持 `deliveryMode=notification`：通过宿主提供的通知投递能力，使用 `system_notify_sms` 插件当前启用的唯一实例发送验证码，MUST NOT 使用用户通知默认插件，MUST NOT 由认证源指定通知实例。认证源 MUST 继续使用自身的 `phoneRegion` 归一化手机号并定位本地账号；`provider` MUST NOT 在 notification 模式下读取。通知源未加载或没有启用实例时 MUST 返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`，MUST NOT 调用短信发送通道。

#### Scenario: notification 模式使用短信通知启用实例

- **WHEN** 短信验证码实例的 `deliveryMode=notification`，且 `system_notify_sms` 存在一个启用实例
- **THEN** 插件 MUST 通过宿主通知端口向该启用实例发送验证码
- **AND** MUST NOT 读取或使用认证源中的 `provider`
- **AND** MUST NOT 使用用户通知默认插件或其他通知插件

#### Scenario: 手机号仍按认证源配置归一化

- **WHEN** `deliveryMode=notification` 且 `phoneRegion=CN`，用户提交带空格、连字符或 `+86` 前缀的手机号
- **THEN** 认证插件 MUST 先按 `phoneRegion` 归一化并定位本地账号
- **AND** MUST 把归一化后的手机号作为通知收件人
- **AND** MUST NOT 读取认证源中的 `provider`

#### Scenario: 没有启用短信通知实例

- **WHEN** `deliveryMode=notification` 且 `system_notify_sms` 没有任何启用实例
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 调用短信发送通道
- **AND** MUST NOT 保留刚写入的验证码挑战

#### Scenario: 短信通知插件未加载

- **WHEN** `deliveryMode=notification` 且当前进程没有 `system_notify_sms` 插件
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 回退到认证源 mock 通道或其他通知插件

#### Scenario: 通知发送失败

- **WHEN** 通知插件在发送验证码短信时返回发送失败
- **THEN** 系统 MUST 返回 `SMS_SEND_FAILED`
- **AND** MUST NOT 在响应、异常或日志中泄露 provider 配置、完整手机号或短信正文
- **AND** MUST 删除刚写入的验证码挑战

#### Scenario: 切换到 notification 模式清理 provider

- **WHEN** 管理员把短信验证码实例从 `deliveryMode=own` 切换为 `notification`
- **THEN** 系统 MUST 从实例 attributes 移除 `provider`
- **AND** 详情 MUST NOT 返回 `provider`
- **AND** `phoneRegion`、`messageTemplate` 与验证码参数 MUST 保持不变

### Requirement: 第二步发送必须直发预期账号绑定的手机号

系统 SHALL 在第二步发送阶段按轨迹的预期用户数字 ID 查询本地账号，使用该账号绑定的手机号作为发送目标，并继续遵守既有轨迹绑定与发送限流要求。第二步 MUST 忽略客户端传入的目标地址；预期账号未绑定手机号时 MUST 显式拒绝发送，MUST NOT 返回假象成功提示。

#### Scenario: 向绑定手机号直发验证码

- **WHEN** 第二步轨迹请求发送验证码且预期账号已绑定手机号
- **THEN** 插件 MUST 向该绑定手机号发送一次性验证码
- **AND** 系统 MUST NOT 要求用户输入或确认手机号
- **AND** 系统 MUST NOT 向客户端传入的其他地址发送验证码

#### Scenario: 未绑定手机号显式失败

- **WHEN** 第二步轨迹请求发送验证码但预期账号未绑定手机号
- **THEN** 系统 MUST 拒绝发送并返回 `DESTINATION_NOT_BOUND`
- **AND** 系统 MUST NOT 调用发送通道
- **AND** 系统 MUST NOT 返回统一成功提示

#### Scenario: 第二步发送时账号状态不可用

- **WHEN** 第二步轨迹预期账号处于锁定、未启用或已归档状态
- **THEN** 系统 MUST 返回对应账号状态错误码
- **AND** 系统 MUST NOT 发送验证码

### Requirement: 第二步校验必须绑定预期身份

系统 SHALL 在第二步校验阶段以发送时绑定的手机号为准校验验证码，并要求解出的本地账号数字 ID 与轨迹预期用户数字 ID 一致；既有的一次性消费与尝试次数限制继续适用。身份不一致时 MUST 拒绝且 MUST NOT 回填成功身份。

#### Scenario: 验证码正确且身份一致

- **WHEN** 用户在第二步提交有效期内与当前轨迹匹配的正确验证码
- **THEN** 插件 MUST 返回预期账号的身份
- **AND** 验证码 MUST 被消费，后续重复提交 MUST 失败

#### Scenario: 解出身份与预期不一致

- **WHEN** 第二步校验解出的本地账号与预期用户数字 ID 不一致
- **THEN** 系统 MUST 拒绝认证
- **AND** 宿主 MUST NOT 回填认证成功身份或建立登录会话
