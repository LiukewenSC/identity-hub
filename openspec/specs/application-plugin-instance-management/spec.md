# application-plugin-instance-management Specification

## Purpose

提供应用插件实例的管理能力：发现已加载插件、按插件声明的 schema 配置实例、查询列表与详情、修改、启用/禁用、设置默认应用和删除，并在受信管理面保护密钥。

## Requirements

### Requirement: 管理面必须暴露已加载应用插件的配置目录

系统 SHALL 返回当前进程已加载的应用插件及其配置 schema。每个插件项 MUST 包含插件标识、展示名称、schema 状态和 schema 内容。schema 缺失或非法时，系统 MUST 保留该插件但标记其配置描述不可用，MUST NOT 让公开授权启动失败。

#### Scenario: 列出 OAuth2 与 OIDC 插件
- **WHEN** 管理员请求应用插件目录
- **THEN** 响应 MUST 包含 `oauth2` 与 `oidc` 插件
- **AND** 两者的 schema 状态 MUST 为可用
- **AND** schema 内容 MUST 包含各自声明的字段

#### Scenario: 插件 schema 缺失
- **WHEN** 某个已加载应用插件没有可读取的 schema
- **THEN** 管理目录 MUST 保留该插件并标记 schema 不可用
- **AND** 公开授权 MUST 继续工作

### Requirement: 应用实例列表必须包含禁用实例且不泄露配置

系统 SHALL 在管理列表中返回全部普通应用实例，包括已禁用的普通应用实例，并按名称和实例标识稳定排序；内部系统应用（管理端、用户端） MUST NOT 出现在管理列表响应中。系统应用授权用的专用列表接口 MUST 只返回内部系统应用实例，列表项结构与管理列表一致。列表项 MUST 包含实例标识、插件标识、实例键、名称、插件展示名称、插件是否可用和启用状态。列表 MUST NOT 返回插件私有配置值、密钥或原始 `application_plugin_attributes`。

#### Scenario: 禁用实例出现在管理列表

- **WHEN** 一个应用实例被禁用后管理员请求列表
- **THEN** 该实例 MUST 仍然出现
- **AND** 其启用状态 MUST 显示为禁用

#### Scenario: 列表不返回配置值

- **WHEN** 管理员请求应用实例列表
- **THEN** 响应 MUST NOT 包含 `configValues`、`secretStates`、`application_plugin_attributes` 或任何密钥值

#### Scenario: 管理列表排除系统应用

- **WHEN** 管理员请求应用实例管理列表或打开应用实例管理页，且系统内存在管理端与用户端应用
- **THEN** 列表响应 MUST NOT 包含管理端与用户端应用，页面 MUST NOT 显示其实例行
- **AND** 页面 MUST NOT 提供对系统应用的编辑、停用或删除入口
- **AND** 普通应用的实例行与操作入口 MUST 保持显示，已禁用的普通应用 MUST 仍出现在列表中

#### Scenario: 系统应用专用列表只返回系统应用

- **WHEN** 管理员请求系统应用专用列表，且系统内存在管理端与用户端应用
- **THEN** 响应 MUST 只包含管理端与用户端系统应用
- **AND** 响应 MUST NOT 包含任何普通应用

### Requirement: 应用实例详情必须返回字段级配置视图

系统 SHALL 在管理详情中按插件 schema 返回字段级配置视图。非密钥字段 MUST 返回其值；密钥字段 MUST 只返回已配置或未配置状态。详情 MUST NOT 返回原始 `application_plugin_attributes`，MUST NOT 返回 schema 未声明的存储字段。

#### Scenario: 密钥只返回配置状态
- **WHEN** 管理员请求一个已配置 `clientSecret` 的应用实例详情
- **THEN** 响应 MUST 在 `secretStates` 中标记该密钥已配置
- **AND** MUST NOT 在 `configValues` 中返回密钥值

#### Scenario: 未声明字段不返回
- **WHEN** 实例的 attributes 中存在 schema 未声明的历史字段
- **THEN** 详情 MUST NOT 返回该字段
- **AND** 该字段 MUST 继续保留在存储中

### Requirement: 修改应用实例必须保持实例身份和实例键不可变

系统 SHALL 允许修改实例名称和插件配置值。实例标识、插件标识和实例键在创建后 MUST NOT 被修改；启用状态和默认标记 MUST 通过独立操作修改。

#### Scenario: 修改名称和插件配置
- **WHEN** 管理员提交新的名称和符合 schema 的插件配置
- **THEN** 系统 MUST 更新实例并返回新的字段级详情

#### Scenario: 尝试修改实例身份或实例键
- **WHEN** 修改请求携带与当前值不同的实例标识、插件标识或实例键
- **THEN** 系统 MUST 拒绝修改
- **AND** MUST NOT 改变已存储的实例

### Requirement: 内部系统应用禁止编辑与绑定变更

内部系统应用实例（管理端、用户端）的修改请求 MUST 被拒绝，拒绝时 MUST NOT 改变已存储的实例；对其权限系统绑定的变更请求同样 MUST 被拒绝且 MUST NOT 改变现有绑定。普通应用的修改与绑定变更行为 MUST NOT 受本要求影响。

#### Scenario: 编辑系统应用被拒绝

- **WHEN** 管理员提交修改管理端或用户端系统应用的名称或插件配置
- **THEN** 系统 MUST 以 `SYSTEM_APPLICATION_PROTECTED` 拒绝修改
- **AND** 系统应用已存储的名称与配置 MUST 保持不变

#### Scenario: 变更系统应用绑定被拒绝

- **WHEN** 管理员提交变更管理端或用户端系统应用的权限系统绑定
- **THEN** 系统 MUST 以 `SYSTEM_APPLICATION_PROTECTED` 拒绝变更
- **AND** 系统应用现有绑定 MUST 保持不变

### Requirement: 密钥更新必须支持保留、替换和显式清除

系统 SHALL 将密钥字段视为只写字段。更新时，密钥字段缺失或为空字符串 MUST 保留原值；非空字符串 MUST 替换原值；显式 `null` MUST 清除原值。必填密钥被清除时，系统 MUST 拒绝更新并保留原值。

#### Scenario: 空字符串保留密钥
- **WHEN** 更新请求的密钥字段缺失或为空字符串
- **THEN** 系统 MUST 保留已存储的密钥

#### Scenario: 新值替换密钥
- **WHEN** 更新请求的密钥字段为非空字符串
- **THEN** 系统 MUST 用新值替换原密钥
- **AND** 详情 MUST 只返回已配置状态

#### Scenario: 显式清除可选密钥
- **WHEN** 更新请求把可选密钥设置为 `null`
- **THEN** 系统 MUST 清除该密钥
- **AND** 详情 MUST 将该密钥标记为未配置

#### Scenario: 拒绝清除必填密钥
- **WHEN** 更新请求把必填密钥设置为 `null`
- **THEN** 系统 MUST 拒绝更新
- **AND** MUST 保留原密钥

### Requirement: 修改必须按插件 schema 重新校验配置

系统 SHALL 在每次更新时按插件 schema 重新校验非密钥配置值，并按提交值整体替换非密钥字段。缺少必填字段、类型错误或包含 schema 未声明的字段时，系统 MUST 拒绝更新且 MUST NOT 改变已存储的配置。

#### Scenario: 合法更新替换非密钥字段
- **WHEN** 管理员提交完整的非密钥配置值
- **THEN** 系统 MUST 用提交值替换已存储的非密钥字段
- **AND** 未提交的可选非密钥字段 MUST 被移除

#### Scenario: 非法更新不改变存储
- **WHEN** 更新请求缺少必填字段、类型错误或包含未知字段
- **THEN** 系统 MUST 拒绝更新
- **AND** 已存储的配置 MUST 保持不变

### Requirement: 启用和禁用必须立即影响公开授权面

系统 SHALL 在禁用应用实例后立即将其从公开应用解析中移除，并拒绝以该实例发起授权或完成回调。重新启用后，实例 MUST 立即恢复可解析。

#### Scenario: 禁用后发起授权
- **WHEN** 应用实例被禁用后客户端使用其实例键发起授权
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 创建登录态或签发协议凭据

#### Scenario: 重新启用后恢复授权
- **WHEN** 应用实例被重新启用
- **THEN** 客户端 MUST 能再次使用其实例键发起授权

### Requirement: 删除应用实例必须是永久删除

系统 SHALL 在删除应用实例时永久移除实例记录。删除后，实例 MUST 不出现在管理列表或公开解析中，MUST NOT 再被用于发起授权或完成回调。删除种子实例后，后续启动 MUST NOT 因种子脚本重新插入该实例。内部系统应用实例（管理端、用户端）MUST NOT 被删除，删除请求 MUST 被拒绝。删除普通应用时其全部准入行 MUST 在同一操作内一并删除（表无外键，由应用域服务联动清理）。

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

#### Scenario: 删除应用时准入行一并删除

- **WHEN** 管理员删除一个存在准入行的普通应用
- **THEN** 该应用实例与全部准入行 MUST 在同一操作内一并移除
- **AND** 后续启动 MUST NOT 恢复已删准入行

### Requirement: 管理面必须按插件 schema 渲染配置表单

系统 SHALL 在管理页按插件 schema 渲染插件配置字段，并将宿主字段与插件字段分区展示。schema 为空的插件 MUST 只展示宿主字段。遇到不支持的字段类型时，管理页 MUST 显示明确的不可用提示，MUST NOT 静默丢弃该字段。

#### Scenario: OAuth2 表单渲染 schema 字段
- **WHEN** 管理员创建或修改 OAuth2 应用实例
- **THEN** 表单 MUST 展示 `clientSecret`、`redirectUris` 和 `scopes` 字段
- **AND** 实例键与名称 MUST 在宿主字段区展示

#### Scenario: 不支持的字段类型
- **WHEN** 插件 schema 包含管理页不支持的字段类型
- **THEN** 管理页 MUST 显示明确的不可用提示
- **AND** MUST NOT 静默省略该字段

### Requirement: 管理能力不得改变公开授权契约

系统 SHALL 保持现有公开授权接口的行为不变：公开解析仍只返回已启用且插件可用的实例，授权入口和回调仍按实例校验启用状态和插件标识。管理能力的新增 MUST NOT 让公开响应包含配置值、密钥或禁用实例。

#### Scenario: 管理列表与公开解析分离
- **WHEN** 管理列表返回禁用实例
- **THEN** 公开授权解析 MUST NOT 返回该实例
- **AND** 公开响应 MUST NOT 包含配置值或密钥

#### Scenario: 管理操作后公开授权仍可用
- **WHEN** 管理员完成一次创建、修改或启停操作
- **THEN** 已启用实例的公开授权闭环 MUST 保持可用

### Requirement: 内置可配置应用插件必须提供可加载的配置 schema

系统 SHALL 为所有带插件私有配置的内置应用插件提供 `schema.json`，使管理面能够读取字段描述并执行创建、详情和更新校验。管理插件目录 MUST 将 OAuth2 与 OIDC 插件标记为 schema 可用；schema 缺失或非法时 MUST 保持降级行为，不得阻断公开授权。

#### Scenario: 内置应用插件 schema 可用
- **WHEN** 管理员请求应用插件目录
- **THEN** OAuth2 与 OIDC 的 schema 状态 MUST 为可用
- **AND** schema MUST 与插件当前的配置字段一致

#### Scenario: schema 缺失时降级
- **WHEN** 某个应用插件没有可用的 schema
- **THEN** 管理面 MUST 将该插件的配置描述标记为不可用
- **AND** 公开授权与登录 MUST 保持可用

### Requirement: 管理表单必须保留未显式设置的布尔默认值

管理表单 SHALL 区分“用户显式选择 false”和“用户未操作”。当 schema 布尔字段没有声明默认值且用户未操作时，表单 MUST NOT 提交该字段；当 schema 声明了默认值或用户显式切换控件时，表单 MUST 提交对应的布尔值。该规则 MUST NOT 改变后端对已存储布尔值的读取。

#### Scenario: 未操作的布尔字段不提交
- **WHEN** schema 布尔字段没有默认值且用户未操作
- **THEN** 表单 MUST NOT 提交该字段
- **AND** 后端 MUST 按未提供处理

#### Scenario: 显式选择 false 会提交
- **WHEN** 用户显式把布尔字段切换为 false
- **THEN** 表单 MUST 提交 `false`
- **AND** 后端 MUST 保存该布尔值

### Requirement: 应用实例必须支持权限系统绑定

应用实例 SHALL 支持绑定至多一个权限系统，字段 `systemId` MUST 在创建、更新、列表和详情中可读写。绑定 MUST 引用存在且未禁用的非内置权限系统；未绑定表示该应用没有业务权限。绑定变更 MUST NOT 改变实例标识、插件标识或实例键。是否存在绑定 MUST NOT 决定应用能否被访问：准入与否由应用准入授权决定（见 `application-access-authorization`），未绑定时仅不可选择角色型准入主体。应用存在角色型准入行时，绑定变更（换绑或清除）MUST 被拒绝。

#### Scenario: 创建时绑定权限系统

- **WHEN** 管理员创建应用实例并在请求中携带合法的 `systemId`
- **THEN** 系统 MUST 保存该绑定
- **AND** 详情 MUST 返回该 `systemId`

#### Scenario: 列表和详情返回绑定

- **WHEN** 管理员请求应用实例列表或详情
- **THEN** 响应 MUST 包含 `systemId`
- **AND** 未绑定时 MUST 返回空值而不是省略字段

#### Scenario: 未绑定应用

- **WHEN** 应用实例没有绑定权限系统
- **THEN** 该应用 MUST 被视为没有业务权限
- **AND** 其能否进入 MUST 由其准入行决定：存在命中的用户或部门型准入行时允许进入；不存在任何准入行时 MUST 按零准入失败关闭拒绝

#### Scenario: 拒绝绑定内置权限系统

- **WHEN** 创建或更新请求把 `systemId` 指向内置权限系统
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 改变已有绑定

#### Scenario: 拒绝不存在或禁用的权限系统

- **WHEN** 创建或更新请求把 `systemId` 指向不存在或已禁用的权限系统
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 清除绑定

- **WHEN** 更新请求显式把 `systemId` 设置为空且应用不存在角色型准入行
- **THEN** 系统 MUST 清除绑定
- **AND** 该应用随后 MUST 被视为没有业务权限

#### Scenario: 存在角色型准入行时拒绝清除或换绑

- **WHEN** 更新请求试图清除或更换绑定而应用存在角色型准入行
- **THEN** 系统 MUST 拒绝写入并提示先删除角色型准入行
- **AND** 现有绑定 MUST 保持不变

#### Scenario: 绑定不改变实例身份

- **WHEN** 管理员修改应用实例的 `systemId`
- **THEN** 实例标识、插件标识和实例键 MUST 保持不变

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

### Requirement: 应用实例必须能声明要求第二步认证

系统 SHALL 将"是否要求第二步认证"作为应用实例的宿主字段保存与维护；创建时未提交该字段 MUST 默认不要求第二步认证；修改 MUST 允许更新该字段；详情 MUST 返回该字段的当前值。该字段 MUST NOT 作为插件配置值进入应用插件私有配置。

#### Scenario: 创建未声明时默认不要求

- **WHEN** 管理员创建应用实例且未提交是否要求第二步认证
- **THEN** 系统 MUST 创建该实例且该字段为不要求
- **AND** 详情 MUST 返回不要求状态

#### Scenario: 创建声明要求并可修改

- **WHEN** 管理员创建或修改应用实例要求第二步认证
- **THEN** 系统 MUST 保存该要求且详情 MUST 返回要求状态
- **AND** 后续新建登录态 MUST 按保存值快照第二步要求

#### Scenario: 该字段不进入插件配置值

- **WHEN** 管理员创建或修改应用实例
- **THEN** 该实例的插件私有配置 MUST NOT 包含是否要求第二步认证字段的键值
- **AND** 应用插件 MUST NOT 需要解释该字段

### Requirement: 应用实例图标必须作为宿主字段维护

系统 SHALL 将应用图标引用 `iconFileId` 作为应用实例的宿主字段保存，它与既有 `systemId`、`requireSecondAuth` 同级，MUST NOT 进入插件私有配置 `application_plugin_attributes`。`iconFileId` 为可空字段，创建时未提交 MUST 默认为空；修改 MUST 允许更新或显式清空。非空图标引用 MUST 指向存在且就绪、业务类型为应用图标类的文件，校验不通过 MUST 拒绝更新且 MUST NOT 改变已有图标引用。内部系统应用的图标修改 MUST 遵循既有「禁止编辑」要求被拒绝。管理列表 MUST NOT 返回图标引用、图片字节或文件存储地址；管理详情 MUST 返回图标引用（雪花 ID 按字符串表示），MUST NOT 返回插件配置值、密钥或文件存储地址。

#### Scenario: 管理员为应用设置图标

- **WHEN** 管理员上传位图图标并在创建或修改应用实例时提交其文件引用
- **THEN** 系统 MUST 校验文件就绪与业务类型后保存图标引用
- **AND** 管理详情 MUST 返回该图标引用，管理列表 MUST NOT 返回图标引用或图片字节

#### Scenario: 无效图标引用被拒绝且不改变既有值

- **WHEN** 提交的图标文件不存在、已删除或业务类型不是应用图标类
- **THEN** 系统 MUST 拒绝本次创建或修改
- **AND** 已有实例的图标引用 MUST 保持不变

#### Scenario: 清空图标恢复无图标展示

- **WHEN** 管理员显式清空应用实例的图标引用
- **THEN** 系统 MUST 保存空引用
- **AND** 后续管理详情 MUST 返回空图标引用
- **AND** 后续图片取流 MUST 按解析链确定展示：其插件无默认图时恢复无图标展示，有默认图时展示插件默认图

#### Scenario: 内部系统应用图标修改被拒绝

- **WHEN** 修改请求试图设置或清空内部系统应用实例的图标引用
- **THEN** 系统 MUST 拒绝该修改
- **AND** MUST NOT 改变已存储的实例

### Requirement: 应用图片必须经独立取流端点按解析链返回

系统 SHALL 提供按应用实例业务标识取流的图片端点：管理面端点 MUST 受管理登录会话保护，门户面端点 MUST 受门户登录会话保护并完成应用准入判定。端点 MUST 按“实例自定义图优先、所属插件默认图兜底”解析，两者皆无时 MUST 返回不存在。列表接口 MUST NOT 返回图片字节且其成功 MUST NOT 依赖图片端点可用；图片加载失败 MUST NOT 阻断列表展示。

#### Scenario: 自定义图优先于插件默认图

- **WHEN** 应用实例已设置自定义图标且其插件也提供默认图，有权客户端请求任一取流端点
- **THEN** 系统 MUST 返回自定义图片字节
- **AND** MUST NOT 返回插件默认图字节

#### Scenario: 无自定义图时回退插件默认图

- **WHEN** 应用实例未设置自定义图标且其插件提供合法默认图，有权客户端请求任一取流端点
- **THEN** 系统 MUST 返回该插件的默认图片字节

#### Scenario: 两者皆无时返回不存在

- **WHEN** 应用实例未设置自定义图标且其插件无默认图，客户端请求取流端点
- **THEN** 系统 MUST 返回不存在且 MUST NOT 返回任何图片字节

#### Scenario: 门户未准入统一按不存在返回

- **WHEN** 门户用户请求其未被准入的应用实例图标，无论该应用是否配有自定义图或插件默认图
- **THEN** 系统 MUST 返回不存在
- **AND** 响应 MUST NOT 区分未准入与无图两种情形

#### Scenario: 图片故障不阻断列表展示

- **WHEN** 图片取流端点返回错误或不可用
- **THEN** 管理列表与门户应用列表接口 MUST 仍能成功返回应显示的实例
- **AND** 列表页面 MUST 仍能展示实例名称与插件类型
