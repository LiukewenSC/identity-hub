# notification-source-management Specification

## Purpose

提供通知源实例的管理能力：发现已加载通知插件、按插件 schema 配置实例、创建后默认禁用、在列表中启用或禁用、设置全局默认插件、测试发送，并在受信管理面保护密钥。

## Requirements

### Requirement: 管理接口必须受静态令牌保护

系统 SHALL 要求所有通知管理接口携带配置的 `X-Admin-Token`。令牌 MUST 从服务端配置或环境变量读取，MUST NOT 出现在前端构建产物、响应体或日志中。未配置令牌时，通知管理接口 MUST 返回 503 且不得影响公开登录接口。

#### Scenario: 携带有效令牌

- **WHEN** 请求携带与服务端配置一致的 `X-Admin-Token`
- **THEN** 系统 MUST 允许请求进入通知管理接口

#### Scenario: 令牌缺失或错误

- **WHEN** 请求未携带令牌或令牌不匹配
- **THEN** 系统 MUST 返回 401 并拒绝请求
- **AND** 响应 MUST NOT 提示令牌的部分内容

#### Scenario: 管理接口未配置令牌

- **WHEN** 服务端未配置管理令牌
- **THEN** 所有通知管理接口 MUST 返回 503
- **AND** 公开登录接口 MUST 保持可用

### Requirement: 管理面必须暴露已加载通知插件目录

系统 SHALL 返回当前进程已加载的通知插件及其配置 schema。每个插件项 MUST 包含插件标识、展示名称、支持的类别、是否需要系统通知收件人、schema 状态、schema 内容、当前启用实例标识和名称，以及是否为用户通知默认插件、是否为系统通知默认插件。schema 缺失或非法时，系统 MUST 保留该插件但标记其配置描述不可用。

#### Scenario: 已加载插件带 schema

- **WHEN** 管理员查询通知插件目录且邮件插件已加载并带合法 schema
- **THEN** 响应 MUST 包含邮件插件及其字段描述
- **AND** 响应 MUST 包含该插件当前启用实例的信息

#### Scenario: 插件目录展示通知类别

- **WHEN** 管理员查询通知插件目录
- **THEN** 每个插件项 MUST 声明其支持用户通知、系统通知或两者
- **AND** 需要系统收件人的插件 MUST 声明该需求

#### Scenario: 插件目录展示两个默认标记

- **WHEN** 一个插件同时是用户通知默认源和系统通知默认源
- **THEN** 响应 MUST 分别标记该插件的用户默认状态和系统默认状态

#### Scenario: schema 缺失或非法

- **WHEN** 某已加载通知插件的 schema 缺失或不符合格式
- **THEN** 响应 MUST 将该插件的 schema 状态标记为不可用
- **AND** 其他插件和通知发送流程 MUST 不受影响

### Requirement: 通知源列表必须包含禁用实例且不泄露配置

系统 SHALL 在管理列表中返回全部通知源实例，包括已禁用实例，并按插件标识、名称稳定排序。列表项 MUST 包含实例标识、插件标识、名称、插件展示名称、插件是否可用和启用状态。列表 MUST NOT 返回插件私有配置值、密钥或原始 attributes。

#### Scenario: 禁用实例仍出现在管理列表

- **WHEN** 管理员查询通知源列表且存在已禁用实例
- **THEN** 该实例 MUST 出现在列表中并标记为禁用
- **AND** 它 MUST NOT 被发送流程选中

#### Scenario: 列表不泄露配置

- **WHEN** 管理员查询包含 SMTP 密码或短信密钥的通知源列表
- **THEN** 响应 MUST NOT 包含任何配置值、密钥或原始 attributes

### Requirement: 创建通知源必须校验宿主字段和插件 schema，并始终以禁用状态落库

系统 SHALL 在创建通知源时校验实例业务标识、插件标识、名称和插件配置值。实例业务标识 MUST 唯一且符合 URL 安全格式；实例 UUID MUST 由服务端生成；插件标识 MUST 对应当前已加载插件；插件配置值 MUST 按该插件 schema 校验。创建接口 MUST NOT 提供启用参数，系统 MUST 始终以禁用状态持久化新实例。

#### Scenario: 合法创建

- **WHEN** 管理员提交已加载插件、唯一实例标识和满足 schema 的配置值
- **THEN** 系统 MUST 持久化实例并返回其标识
- **AND** 新实例 MUST 处于禁用状态

#### Scenario: 请求试图在创建时启用

- **WHEN** 创建请求携带启用意图或启用参数
- **THEN** 系统 MUST 仍以禁用状态持久化实例
- **AND** MUST NOT 因启用状态与同插件其他实例冲突而拒绝创建

#### Scenario: 插件未加载

- **WHEN** 创建请求引用的插件标识当前没有对应插件
- **THEN** 系统 MUST 拒绝创建
- **AND** 系统 MUST NOT 持久化实例

#### Scenario: schema 校验失败

- **WHEN** 配置值缺少必填字段、类型错误或包含 schema 未声明的字段
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段和错误类型，MUST NOT 回显字段值

#### Scenario: 实例标识冲突

- **WHEN** 创建请求使用的实例业务标识已存在
- **THEN** 系统 MUST 拒绝创建并返回冲突错误

### Requirement: 通知源详情必须返回字段级配置视图

系统 SHALL 在管理详情中按插件 schema 返回字段级配置视图。非密钥字段 MUST 返回其值；密钥字段 MUST 只返回已配置或未配置状态。详情 MUST NOT 返回原始 attributes，MUST NOT 返回 schema 未声明的存储字段。

#### Scenario: 详情包含密钥

- **WHEN** 管理员查询一个已配置 SMTP 密码的实例详情
- **THEN** 响应 MUST 返回非密钥字段值
- **AND** 密钥字段 MUST 只返回已配置状态
- **AND** 响应 MUST NOT 包含密钥值或原始 attributes

#### Scenario: 存储中存在 schema 未声明的字段

- **WHEN** 实例存储的 attributes 包含 schema 未声明的 key
- **THEN** 详情 MUST NOT 返回该 key
- **AND** 后续更新 MUST 保留该 key，避免插件升级时丢失数据

### Requirement: 修改通知源必须保持实例身份不可变

系统 SHALL 允许修改实例名称和插件配置值。实例业务标识和插件标识在创建后 MUST NOT 被修改；切换插件类型 MUST 通过新建实例完成。启用状态 MUST 通过独立的启用或禁用操作修改，MUST NOT 由编辑接口修改。

#### Scenario: 修改展示字段和配置

- **WHEN** 管理员修改实例名称或满足 schema 的配置值
- **THEN** 系统 MUST 持久化新值
- **AND** 实例业务标识和插件标识 MUST 保持不变
- **AND** 实例启用状态 MUST 保持不变

#### Scenario: 尝试修改实例标识或插件标识

- **WHEN** 更新请求试图改变实例业务标识或插件标识
- **THEN** 系统 MUST 拒绝该请求

### Requirement: 密钥更新必须支持保留、替换和显式清除

系统 SHALL 将密钥字段视为只写字段。更新时，密钥字段缺失或为空字符串 MUST 保留原值；非空字符串 MUST 替换原值；显式 `null` MUST 清除原值。必填密钥被清除时，系统 MUST 拒绝更新并保留原值。

#### Scenario: 留空保留密钥

- **WHEN** 更新请求未提供 SMTP 密码或提供空字符串
- **THEN** 系统 MUST 保留已存储的密码

#### Scenario: 替换密钥

- **WHEN** 更新请求提供新的非空密钥值
- **THEN** 系统 MUST 用新值替换旧值
- **AND** 响应 MUST NOT 回显新值

#### Scenario: 清除必填密钥

- **WHEN** 更新请求对必填密钥显式提交 `null`
- **THEN** 系统 MUST 拒绝更新
- **AND** 系统 MUST 保留原密钥

### Requirement: 启用通知源时同一插件最多一个启用实例

系统 SHALL 保证同一通知插件最多一个启用实例。启用一个实例时，若同插件已有其他启用实例，系统 MUST 拒绝并返回 `NOTIFICATION_SOURCE_ALREADY_ENABLED`，MUST NOT 自动停用或替换现有实例。启用已启用实例、禁用已禁用实例 MUST 幂等成功。该不变量 MUST 在并发启用请求下仍然成立。

#### Scenario: 启用第一个实例

- **WHEN** 某插件当前没有启用实例，管理员启用其中一个实例
- **THEN** 系统 MUST 将其实例标记为启用
- **AND** 该实例 MUST 成为该插件发送时使用的唯一实例

#### Scenario: 启用第二个实例

- **WHEN** 某插件已有一个启用实例，管理员尝试启用同插件的另一个实例
- **THEN** 系统 MUST 拒绝请求并返回 `NOTIFICATION_SOURCE_ALREADY_ENABLED`
- **AND** 原有启用实例 MUST 保持启用

#### Scenario: 重复启用或重复禁用

- **WHEN** 管理员启用一个已启用实例或禁用一个已禁用实例
- **THEN** 系统 MUST 幂等成功
- **AND** 同插件其他实例状态 MUST 不变

#### Scenario: 并发启用

- **WHEN** 两个请求并发启用同一插件的不同实例
- **THEN** 系统 MUST 最多只有一个请求成功
- **AND** 失败请求 MUST 返回可理解的启用冲突错误

### Requirement: 默认通知源必须按插件全局唯一设置

系统 SHALL 分别以插件标识保存用户通知默认源和系统通知默认源，两者 MUST 相互独立，且每个类别 MUST 全局唯一。系统通知默认源 MUST 同时保存系统通知收件人。设置默认源时，该插件 MUST 已加载、实现对应类别的能力且至少有一个启用实例；默认系统插件要求收件人时 MUST 同时提供收件人。切换同插件的启用实例 MUST NOT 改变默认源。默认源 MUST 允许被清空；清空系统通知默认源 MUST 同时清除系统通知收件人。清空后未指定插件的对应类别发送 MUST 返回 `NOTIFICATION_DEFAULT_NOT_CONFIGURED`。

#### Scenario: 设置默认插件

- **WHEN** 管理员将一个支持用户通知且存在启用实例的插件设为用户通知默认
- **THEN** 系统 MUST 持久化该插件标识为用户通知默认
- **AND** 系统通知默认源 MUST 保持不变

#### Scenario: 设置系统通知默认源并配置收件人

- **WHEN** 管理员将一个支持系统通知且存在启用实例的插件设为系统通知默认，并提供该插件要求的收件人
- **THEN** 系统 MUST 持久化该插件标识和收件人为系统通知默认
- **AND** 用户通知默认源 MUST 保持不变

#### Scenario: 设置不支持该类别的插件为默认源

- **WHEN** 管理员将一个未实现对应通知类别的插件设为该类别默认源
- **THEN** 系统 MUST 拒绝请求并返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`
- **AND** 原有默认源设置 MUST 保持不变

#### Scenario: 设置没有启用实例的插件为默认

- **WHEN** 管理员将一个没有启用实例的插件设为默认源
- **THEN** 系统 MUST 拒绝请求
- **AND** 原有默认源设置 MUST 保持不变

#### Scenario: 同一插件同时作为两类默认源

- **WHEN** 管理员将一个同时支持两类通知且存在启用实例的插件分别设为用户默认源和系统默认源
- **THEN** 两个默认源 MUST 都指向该插件
- **AND** 两类发送 MUST 共用该插件的唯一启用实例

#### Scenario: 切换启用实例不影响默认

- **WHEN** 默认插件当前启用实例被停用，管理员启用同插件的另一实例
- **THEN** 默认插件标识 MUST 保持不变
- **AND** 未指定插件的对应类别发送 MUST 使用新启用的实例

#### Scenario: 默认插件失去启用实例

- **WHEN** 默认插件的最后一个启用实例被停用或删除
- **THEN** 默认插件标识 MUST 保留
- **AND** 未指定插件的对应类别发送 MUST 返回 `NOTIFICATION_SOURCE_NOT_ENABLED`
- **AND** 管理列表 MUST 按类别显示默认源不可用警告

#### Scenario: 清空默认源

- **WHEN** 管理员清空某个类别的默认源
- **THEN** 该系统 MUST 清除该类别的默认插件设置
- **AND** 清空系统通知默认源时 MUST 同时清除系统通知收件人

### Requirement: 测试发送必须允许对任意实例执行且不改变启用状态

系统 SHALL 允许管理员按实例标识发起测试发送，而不要求该实例已启用。测试请求 MUST 指定通知类别；插件只支持一种能力时管理员 MAY 省略类别并由宿主推断，插件同时支持两类时 MUST 明确选择。测试发送 MUST 使用该实例的插件配置和所选类别的消息模型，MUST NOT 改变实例启用状态、默认源设置或系统通知收件人。插件未加载、类别不支持、配置非法、收件人非法或发送失败时，系统 MUST 返回与正式发送一致的字段级或统一错误。

#### Scenario: 测试一个禁用实例

- **WHEN** 管理员对一个禁用实例发起用户通知测试发送，且插件配置和收件人有效
- **THEN** 系统 MUST 使用该实例配置发送用户通知
- **AND** 该实例 MUST 保持禁用状态
- **AND** 其他实例、默认源和系统通知收件人 MUST 保持不变

#### Scenario: 测试一个系统通知实例

- **WHEN** 管理员对一个系统通知实例发起测试发送，且插件配置和所需收件人有效
- **THEN** 系统 MUST 使用该实例配置发送系统通知
- **AND** MUST NOT 修改已保存的系统通知默认收件人

#### Scenario: 双能力插件未选择类别

- **WHEN** 管理员对一个同时支持两类通知的实例发起测试发送但未指定类别
- **THEN** 系统 MUST 拒绝请求并返回参数缺失错误

#### Scenario: 测试请求的类别不受支持

- **WHEN** 管理员对只支持用户通知的实例发起系统通知测试发送
- **THEN** 系统 MUST 拒绝并返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`

#### Scenario: 测试插件未加载的实例

- **WHEN** 管理员对一个插件未加载的实例发起测试发送
- **THEN** 系统 MUST 拒绝并返回 `NOTIFICATION_PLUGIN_NOT_FOUND`

#### Scenario: 测试发送失败

- **WHEN** 测试发送过程中插件判定收件人非法或发送通道失败
- **THEN** 系统 MUST 返回对应的统一错误码
- **AND** 响应与日志 MUST NOT 包含密钥、消息正文或提供方原始错误

### Requirement: 删除通知源必须是永久删除

系统 SHALL 在删除通知源时永久移除实例记录。删除后，实例 MUST 不出现在管理列表中，MUST NOT 再被发送流程使用。删除默认插件的最后一个启用实例后，默认插件标识 MUST 保留并进入不可用警告状态。

#### Scenario: 删除普通实例

- **WHEN** 管理员删除一个通知源实例
- **THEN** 系统 MUST 永久移除该记录
- **AND** 后续查询 MUST 不再返回该实例

#### Scenario: 删除默认插件的最后一个启用实例

- **WHEN** 管理员删除默认插件当前唯一的启用实例
- **THEN** 默认插件标识 MUST 保留
- **AND** 未指定插件的发送 MUST 返回 `NOTIFICATION_SOURCE_NOT_ENABLED`

### Requirement: 管理端必须按插件分组并在列表内提供启用禁用

管理端 SHALL 按通知插件分组展示通知源实例。每个实例行 MUST 提供启用或禁用开关、编辑、测试发送和删除操作；启用或禁用 MUST NOT 放在编辑表单中。同一插件已有启用实例时，其他实例的启用开关 MUST 置灰并提示先停用当前配置。插件分组 MUST 分别展示“用户通知默认”和“系统通知默认”标记，并提供独立的设置或取消入口；插件不支持某类别时该类别入口 MUST 隐藏或禁用。系统通知默认标记 MUST 展示当前收件人。默认源没有启用实例时，管理端 MUST 按类别显示不可用警告。

#### Scenario: 按插件分组展示

- **WHEN** 管理员打开通知源管理页
- **THEN** 页面 MUST 按插件分组展示该插件的全部实例
- **AND** 每个插件分组 MUST 提供新建配置入口

#### Scenario: 两个默认标记独立展示

- **WHEN** 某插件同时是用户通知默认源和系统通知默认源
- **THEN** 页面 MUST 在该插件分组同时显示两个默认标记
- **AND** 两个标记 MUST 可以分别取消

#### Scenario: 插件不支持某类别时入口禁用

- **WHEN** 某插件只支持用户通知
- **THEN** 页面 MUST NOT 提供将其设为系统通知默认的可用入口

#### Scenario: 设置系统默认时要求收件人

- **WHEN** 管理员将一个需要收件人的插件设为系统通知默认
- **THEN** 页面 MUST 要求填写系统通知收件人
- **AND** 未填写时 MUST NOT 提交设置

#### Scenario: 列表内启用冲突提示

- **WHEN** 某插件已有一个启用实例
- **THEN** 同组其他实例的启用开关 MUST 置灰
- **AND** 页面 MUST 提示先停用当前配置

#### Scenario: 默认插件不可用警告

- **WHEN** 某个类别的默认源插件没有任何启用实例
- **THEN** 页面 MUST 在对应插件分组显示该类别的默认源不可用警告
- **AND** 未指定插件的对应类别通知发送 MUST 按契约失败

### Requirement: 管理能力不得改变现有认证源和应用插件行为

系统 SHALL 将通知管理接口与现有认证源、应用插件和公开登录接口隔离。新增通知能力 MUST NOT 改变公开登录响应、认证源列表、应用实例列表或既有管理接口的行为。

#### Scenario: 公开登录回归

- **WHEN** 使用已启用认证源完成登录
- **THEN** 登录流程 MUST 与变更前一致
- **AND** 公开响应 MUST NOT 包含通知配置或密钥

#### Scenario: 既有管理接口回归

- **WHEN** 管理员调用认证源或应用实例管理接口
- **THEN** 其请求和响应契约 MUST 与变更前一致
