# authentication-source-management Specification

## Purpose

提供认证源实例的管理能力：发现已加载插件、按插件声明的 schema 配置实例、查询列表与详情、修改、启用/禁用和删除，并在受信管理面保护密钥。

## Requirements

### Requirement: 管理面必须暴露已加载插件的配置目录

系统 SHALL 返回当前进程已加载的认证插件及其配置 schema。每个插件项 MUST 包含插件标识、展示名称、交互类型、是否支持第一步认证、是否支持第二步认证、schema 状态和 schema 内容。schema 缺失或非法时，系统 MUST 保留该插件但标记其配置描述不可用，MUST NOT 让公开登录启动失败。

#### Scenario: 已加载插件带 schema

- **WHEN** 管理员查询插件目录且 OIDC 插件已加载并带有合法 schema
- **THEN** 响应 MUST 包含 OIDC 插件及其字段描述

#### Scenario: 目录项声明第二步支持能力

- **WHEN** 管理员查询插件目录且短信验证码插件已加载
- **THEN** 响应 MUST 包含该插件的支持第二步认证标识且值为支持
- **AND** 不支持第二步认证的插件该标识 MUST 为不支持

#### Scenario: schema 缺失或非法

- **WHEN** 某已加载插件的 schema 缺失或不符合格式
- **THEN** 响应 MUST 将该插件的 schema 状态标记为不可用
- **AND** 其他插件和公开登录接口 MUST 不受影响

### Requirement: 认证源列表必须包含禁用实例且不泄露配置

系统 SHALL 在管理列表中返回全部认证源实例，包括已禁用实例，并按展示排序和名称稳定排序。列表项 MUST 包含实例标识、插件标识、名称、插件交互类型、启用状态、安全等级、展示排序和本地用户映射字段。列表 MUST NOT 返回插件私有配置值、密钥或原始 `auth_plugin_attributes`。

#### Scenario: 禁用实例仍出现在管理列表

- **WHEN** 管理员查询认证源列表且存在已禁用实例
- **THEN** 该实例 MUST 出现在列表中并标记为禁用
- **AND** 它 MUST NOT 出现在公开登录认证源列表

#### Scenario: 列表不泄露配置

- **WHEN** 管理员查询包含 OIDC 客户端密钥的认证源列表
- **THEN** 响应 MUST NOT 包含任何配置值、密钥或原始 `auth_plugin_attributes`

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

### Requirement: 修改认证源必须保持实例身份不可变

系统 SHALL 允许修改实例名称、安全等级、展示排序、本地用户映射字段和插件配置值。实例业务标识和插件标识在创建后 MUST NOT 被修改；切换插件类型 MUST 通过新建实例完成。启用状态 MUST 通过独立的启用/禁用操作修改。

#### Scenario: 修改展示字段

- **WHEN** 管理员修改实例名称、安全等级或展示排序
- **THEN** 系统 MUST 持久化新值
- **AND** 实例业务标识和插件标识 MUST 保持不变

#### Scenario: 尝试修改实例标识或插件标识

- **WHEN** 更新请求试图改变实例业务标识或插件标识
- **THEN** 系统 MUST 拒绝该请求

### Requirement: 密钥更新必须支持保留、替换和显式清除

系统 SHALL 将密钥字段视为只写字段。更新时，密钥字段缺失或为空字符串 MUST 保留原值；非空字符串 MUST 替换原值；显式 `null` MUST 清除原值。必填密钥被清除时，系统 MUST 拒绝更新。

#### Scenario: 留空保留密钥

- **WHEN** 更新请求未提供 OIDC 客户端密钥或提供空字符串
- **THEN** 系统 MUST 保留已存储的密钥

#### Scenario: 替换密钥

- **WHEN** 更新请求提供新的非空密钥值
- **THEN** 系统 MUST 用新值替换旧值
- **AND** 响应 MUST NOT 回显新值

#### Scenario: 清除必填密钥

- **WHEN** 更新请求对必填密钥显式提交 `null`
- **THEN** 系统 MUST 拒绝更新
- **AND** 系统 MUST 保留原密钥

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

### Requirement: 启用和禁用必须立即影响公开认证面

系统 SHALL 在禁用认证源后立即将其从公开认证源列表中移除，并拒绝以该实例发起认证或完成回调。重新启用后，实例 MUST 按展示排序重新出现在公开列表中。

#### Scenario: 禁用认证源

- **WHEN** 管理员禁用一个启用的认证源
- **THEN** 后续公开认证源列表 MUST 不包含该实例
- **AND** 使用该实例发起认证或完成回调 MUST 被拒绝

#### Scenario: 重新启用认证源

- **WHEN** 管理员重新启用一个已禁用的认证源
- **THEN** 该实例 MUST 按排序重新出现在公开认证源列表中

### Requirement: 删除认证源必须是永久删除

系统 SHALL 在删除认证源时永久移除实例记录。删除后，实例 MUST 不出现在管理列表或公开列表中，MUST NOT 再被用于发起认证或完成回调。删除种子实例后，后续启动 MUST NOT 因种子脚本重新插入该实例。

#### Scenario: 删除普通实例

- **WHEN** 管理员删除一个认证源
- **THEN** 系统 MUST 永久移除该记录
- **AND** 后续查询 MUST 不再返回该实例

#### Scenario: 删除种子实例后重启

- **WHEN** 管理员删除由种子数据创建的认证源，随后服务重启
- **THEN** 种子脚本 MUST NOT 重新插入该实例

#### Scenario: 删除后的进行中回调

- **WHEN** 认证源被删除后，仍有回调携带该实例标识
- **THEN** 系统 MUST 拒绝该回调并返回可理解的认证失败
- **AND** MUST NOT 建立登录会话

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

### Requirement: 管理能力不得改变公开登录契约

系统 SHALL 保持现有公开登录接口的行为不变：公开认证源列表仍只返回已启用且插件可用的实例，认证入口和回调仍按实例校验启用状态和插件标识。管理能力的新增 MUST NOT 让公开响应包含配置值、密钥或禁用实例。

#### Scenario: 公开登录流程回归

- **WHEN** 使用已启用实例完成密码或 OIDC 登录
- **THEN** 登录流程 MUST 与变更前一致
- **AND** 公开响应 MUST NOT 包含配置值或密钥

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

### Requirement: 本地用户映射字段必须来自稳定身份白名单

认证源管理 SHALL 只接受 `employeeNo`、`username`、`email` 和 `phone` 作为本地用户映射字段。旧的 `uuid` 和 `id` MUST 被拒绝。未提供映射字段时 MUST 使用 `username` 作为默认值。映射字段 MUST 作为受控枚举处理，MUST NOT 作为 SQL 字段名直接拼接执行。

#### Scenario: 使用工号映射

- **WHEN** 管理员创建或修改认证源时选择 `employeeNo`
- **THEN** 系统 MUST 保存该映射字段
- **AND** 认证时 MUST 使用工号查询本地用户

#### Scenario: 使用旧 uuid 或 id 映射

- **WHEN** 创建或修改认证源时提交 `uuid` 或 `id`
- **THEN** 系统 MUST 拒绝该请求
- **AND** 错误 MUST 只标识映射字段非法，MUST NOT 回显提交值

#### Scenario: 默认映射字段

- **WHEN** 创建认证源时没有提供本地用户映射字段
- **THEN** 系统 MUST 使用 `username` 作为默认映射

#### Scenario: 映射字段不可注入

- **WHEN** 系统根据映射字段构造本地用户查询
- **THEN** 字段 MUST 从受控枚举映射到固定查询条件
- **AND** MUST NOT 把请求中的映射值作为 SQL 字段名或 SQL 片段执行

### Requirement: 管理接口必须受登录会话保护

系统 SHALL 要求所有 `/api/admin/**` 请求携带有效的管理端登录会话。无会话或会话失效 MUST 返回 401 并拒绝请求，响应 MUST NOT 返回任何管理数据。公开登录与应用授权接口 MUST NOT 受管理会话要求影响。管理接口 MUST NOT 再接受静态令牌作为准入凭据。

#### Scenario: 已登录访问

- **WHEN** 请求携带有效的管理端登录会话
- **THEN** 系统 MUST 允许请求进入管理接口

#### Scenario: 会话缺失或失效

- **WHEN** 请求未携带管理端会话或会话已失效
- **THEN** 系统 MUST 返回 401 并拒绝请求
- **AND** 响应 MUST NOT 包含管理数据

#### Scenario: 公开接口不受影响

- **WHEN** 请求未携带管理端会话
- **THEN** 公开登录接口与应用授权接口 MUST 保持可用

### Requirement: 认证源实例图标必须作为宿主字段维护

系统 SHALL 将认证源图标引用 `iconFileId` 作为认证源实例的宿主字段保存，它与 `userFieldMapping` 同级，MUST NOT 进入插件私有配置 `auth_plugin_attributes`。`iconFileId` 为可空字段，创建时未提交 MUST 默认为空；专门的设置与清除操作 MUST 允许更新或显式清空。非空图标引用 MUST 指向存在且就绪、业务类型为认证源图标类的文件，校验不通过 MUST 拒绝且 MUST NOT 改变已有图标引用。管理详情 MUST 返回该图标引用（雪花 ID 按字符串表示）；管理列表与公开列表 MUST NOT 返回图片字节、图标引用或文件存储地址。

#### Scenario: 管理员为认证源设置图标

- **WHEN** 管理员上传位图图片并为认证源设置图标
- **THEN** 系统 MUST 校验文件就绪与业务类型后保存图标引用
- **AND** 管理详情 MUST 返回该图标引用

#### Scenario: 无效图标引用被拒绝且不改变既有值

- **WHEN** 提交的图标文件不存在、已删除或业务类型不是认证源图标类
- **THEN** 系统 MUST 拒绝本次设置
- **AND** 已有实例的图标引用 MUST 保持不变

#### Scenario: 清空图标引用

- **WHEN** 管理员显式清空认证源的图标引用
- **THEN** 系统 MUST 保存空引用
- **AND** 后续管理详情 MUST 返回空图标引用

#### Scenario: 列表不携带图片信息

- **WHEN** 管理员查询认证源管理列表或客户端查询公开认证源列表
- **THEN** 响应 MUST NOT 包含图片字节、图标引用、文件存储地址或存储键
- **AND** 列表项的其他展示字段 MUST 照常返回

### Requirement: 认证源图片必须经独立取流端点按解析链返回

系统 SHALL 提供按认证源实例业务标识取流的图片端点：管理面端点 MUST 受管理登录会话保护，公开登录面端点 MUST 仅对已启用且插件可用的实例返回图片。端点 MUST 按“实例自定义图优先、所属插件默认图兜底”解析，两者皆无时 MUST 返回不存在。列表接口 MUST NOT 返回图片字节且其成功 MUST NOT 依赖图片端点可用；图片加载失败 MUST NOT 阻断列表展示与认证选择流程。

#### Scenario: 自定义图优先于插件默认图

- **WHEN** 认证源实例已设置自定义图标且其插件也提供默认图，客户端请求任一取流端点
- **THEN** 系统 MUST 返回自定义图片字节
- **AND** MUST NOT 返回插件默认图字节

#### Scenario: 无自定义图时回退插件默认图

- **WHEN** 认证源实例未设置自定义图标且其插件提供合法默认图，客户端请求取流端点
- **THEN** 系统 MUST 返回该插件的默认图片字节

#### Scenario: 两者皆无时返回不存在且登录页回退占位

- **WHEN** 认证源实例未设置自定义图标且其插件无默认图，登录页请求公开取流端点
- **THEN** 系统 MUST 返回不存在
- **AND** 登录页 MUST 以既有占位图标展示该认证源，选择与发起认证流程 MUST 继续可用

#### Scenario: 公开取图拒绝禁用实例

- **WHEN** 客户端经公开登录面请求一个已禁用认证源实例的图标
- **THEN** 系统 MUST 返回不存在且 MUST NOT 返回任何图片字节
- **AND** 公开认证源列表 MUST NOT 包含该实例

#### Scenario: 图片失败不阻断列表与选择流程

- **WHEN** 图片取流端点返回错误或不可用
- **THEN** 认证源列表接口 MUST 仍能成功返回全部应显示的实例
- **AND** 用户 MUST 仍能选择该认证源发起认证

#### Scenario: 管理面取流受登录会话保护

- **WHEN** 无有效管理会话的请求访问管理面认证源图片取流端点
- **THEN** 系统 MUST 拒绝请求且 MUST NOT 返回任何图片字节

### Requirement: 登录页认证源图片成功渲染时必须以中性底呈现

登录页 SHALL 在认证源图片加载成功时以透明中性底展示图片，MUST NOT 以与所属插件主色同色系的瓦片底色掩盖透明图片的边缘；图片内容 MUST 完整可见。

#### Scenario: 插件默认图正常展示

- **WHEN** 已启用认证源实例未设置自定义图标、所属插件提供合法默认图且公开取流端点返回图片
- **THEN** 登录页 MUST 展示该默认图渲染结果
- **AND** 图标瓦片 MUST NOT 呈现插件主色渐变底

#### Scenario: 自定义图正常展示

- **WHEN** 认证源实例已设置自定义图标且公开取流端点返回自定义图片
- **THEN** 登录页 MUST 展示自定义图且瓦片 MUST 使用透明中性底

#### Scenario: 同插件实例共用默认图以名称区分

- **WHEN** 两个已启用实例所属插件相同且均未设置自定义图标
- **THEN** 登录页 MUST 为两者展示同一插件默认图
- **AND** 列表 MUST 以实例名称区分两者

### Requirement: 登录页认证源无图占位必须按所属插件区分

登录页 SHALL 在图片不可用时按认证源所属插件标识 `authenticationPluginId` 选择占位图标与瓦片样式，MUST NOT 依赖公开列表的 `authType` 取值（仅 `INLINE`/`REDIRECT`）选择占位；内置 SAML 与短信验证码插件 MUST 使用彼此可区分的占位。

#### Scenario: SAML 无图占位可区分

- **WHEN** SAML 认证源实例的公开取流返回不存在或失败
- **THEN** 登录页 MUST 以 SAML 专属占位图标展示该实例
- **AND** 该占位 MUST NOT 与短信验证码实例的占位相同

#### Scenario: 短信验证码无图占位可区分

- **WHEN** 短信验证码认证源实例的公开取流返回不存在或失败
- **THEN** 登录页 MUST 以短信专属占位图标展示该实例
- **AND** 用户 MUST 能从占位在列表中直接区分短信验证码与 SAML 实例

#### Scenario: 未知插件通用占位不阻断流程

- **WHEN** 某插件未提供默认图且其实例未设置自定义图标
- **THEN** 登录页 MUST 以通用占位展示该实例
- **AND** 用户 MUST 仍能选择该实例发起认证
