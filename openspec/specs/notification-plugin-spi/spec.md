# notification-plugin-spi Specification

## Purpose

定义通知插件与宿主之间的构建边界、SPI 契约、插件发现、配置 schema、运行时源解析和失败映射，使通知渠道可以在不依赖宿主内部类型的前提下独立开发与装配。

## Requirements

### Requirement: 通知插件必须能在不依赖主模块的前提下构建

系统 SHALL 将通知插件契约置于独立共享模块。插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件模块 MAY 使用通用框架库与协议自身所需的库。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一通知插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含通知契约模块、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的通知插件 MUST 无需修改源码即可重新编译通过

### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的中立类型向插件传递通知源实例与待发送消息。实例视图 MUST 只包含实例业务标识、插件标识、名称和插件私有配置；用户通知消息与系统通知消息 MUST 只包含收件人、标题和正文。插件 MUST NOT 获得宿主实体、仓储或管理面类型。

#### Scenario: 插件收到的实例视图不含宿主字段

- **WHEN** 宿主把通知源实例交给插件
- **THEN** 视图 MUST NOT 包含启用状态、默认标记、审计字段或宿主专用字段
- **AND** 插件私有配置 MUST 以不透明字符串或插件自行解释的结构交付

#### Scenario: 插件收到的消息由调用方提供

- **WHEN** 业务调用方提交用户通知
- **THEN** 插件 MUST 收到调用方提供的收件人、标题和正文
- **AND** 宿主 MUST NOT 在 v1 中渲染模板或从用户目录解析收件人

#### Scenario: 系统通知消息由宿主配置收件人

- **WHEN** 宿主调用系统通知插件
- **THEN** 插件 MUST 收到系统通知默认设置中的收件人、标题和正文
- **AND** 业务调用方 MUST NOT 提供该收件人

### Requirement: 通知插件必须声明支持的通知类别

系统 SHALL 允许一个通知插件实现用户通知能力、系统通知能力或两者，并通过插件实现的能力接口集合声明支持的通知类别。宿主 MUST 根据插件实现的能力接口判断其可参与的通知类别。注册通知插件时，宿主 MUST 拒绝既未实现用户通知能力也未实现系统通知能力的插件。

#### Scenario: 插件只支持用户通知

- **WHEN** 插件只实现用户通知能力
- **THEN** 管理面目录 MUST 将其标记为仅支持用户通知
- **AND** 将其设置为系统通知默认插件 MUST 被拒绝

#### Scenario: 插件只支持系统通知

- **WHEN** 插件只实现系统通知能力
- **THEN** 管理面目录 MUST 将其标记为仅支持系统通知
- **AND** 将其设置为用户通知默认插件 MUST 被拒绝

#### Scenario: 插件同时支持两类通知

- **WHEN** 插件同时实现用户通知能力和系统通知能力
- **THEN** 管理面目录 MUST 将其标记为同时支持两类通知
- **AND** 它 MAY 同时成为用户通知默认插件和系统通知默认插件

#### Scenario: 插件未实现任何能力

- **WHEN** 一个通知插件既未实现用户通知能力也未实现系统通知能力
- **THEN** 宿主 MUST 在该插件注册时拒绝注册
- **AND** 该插件 MUST NOT 出现在管理面可用发送插件目录中

### Requirement: 通知插件必须无需主模块改动即可被发现和注册

系统 SHALL 在装配期自动发现所有实现通知插件契约的 Spring Bean，并按插件标识索引。仅新增一个插件依赖 MUST 足以让该插件的通知能力出现在管理面插件目录中。

#### Scenario: 仅新增依赖即生效

- **WHEN** 主模块新增一个通知插件依赖而未修改任何主模块源码与配置文件
- **THEN** 该插件 MUST 出现在管理面插件目录中
- **AND** 其展示名称与插件标识 MUST 可被管理面读取

#### Scenario: 插件未被装配

- **WHEN** 通知源实例引用的插件标识在当前进程中没有对应插件
- **THEN** 管理面 MUST 将该实例标记为插件不可用
- **AND** 对该插件标识的发送 MUST 被拒绝且 MUST NOT 回退到其他插件

### Requirement: 可配置插件必须能声明配置 schema

系统 SHALL 允许通知插件在插件 JAR 内提供 `META-INF/notification-plugin/{pluginId}/schema.json`，并声明该资源位置。未提供 schema 的插件 MUST 仍可作为通知插件加载；其配置描述状态 MUST 被标记为不可用，且不得影响其他插件。

#### Scenario: 插件提供合法 schema

- **WHEN** 已加载插件声明了一个存在的 schema 资源
- **THEN** 宿主 MUST 能读取并解析该 schema
- **AND** 管理面 MUST 能获得该插件的字段描述

#### Scenario: 插件未提供 schema

- **WHEN** 已加载插件未声明 schema 位置或资源不存在
- **THEN** 宿主 MUST 将该插件的配置描述标记为缺失
- **AND** 该插件 MUST 仍可参与通知发送

### Requirement: 配置 schema 必须使用宿主可校验的字段描述格式

系统 SHALL 要求 schema 包含 `schemaVersion`、`pluginId` 和 `fields`。`pluginId` MUST 与插件标识一致；`schemaVersion` MUST 为宿主支持的版本；每个字段 MUST 声明唯一的 `key`、`label` 和受支持的 `type`。schema MUST NOT 为 `secret` 字段提供默认值。

#### Scenario: schema 字段格式合法

- **WHEN** 宿主读取包含唯一 key、合法 type 和匹配 pluginId 的 schema
- **THEN** 宿主 MUST 接受该 schema 并缓存字段描述

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 与插件标识不一致
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: secret 字段带默认值

- **WHEN** schema 为 `secret: true` 的字段声明默认值
- **THEN** 宿主 MUST 拒绝该 schema

### Requirement: schema 驱动的校验不得解释渠道语义

系统 SHALL 仅依据 schema 声明的字段类型、必填、格式和选项执行通用校验。宿主 MUST NOT 在管理面写死 SMTP、短信或其他渠道私有字段名；渠道配置的最终解释 MUST 由插件在发送时完成。

#### Scenario: 通用校验

- **WHEN** 管理面校验一个 URL 或数字字段
- **THEN** 宿主 MUST 按 schema 声明的类型执行校验
- **AND** MUST NOT 需要知道该字段属于邮件还是短信渠道

#### Scenario: 渠道语义仍由插件解释

- **WHEN** 管理面保存一份满足 schema 的邮件配置
- **THEN** 宿主 MUST 只做通用校验
- **AND** SMTP 主机、加密方式和发件人语义 MUST 由邮件插件在发送时解释

### Requirement: 明确指定插件时必须解析该插件的唯一启用实例

系统 SHALL 在发送请求携带通知插件标识时，查找该插件当前启用的唯一通知源实例，并校验该插件实现所请求的通知类别。插件标识未注册时 MUST 返回 `NOTIFICATION_PLUGIN_NOT_FOUND`；插件已注册但未实现所请求类别时 MUST 返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`；插件已注册但没有启用实例时 MUST 返回 `NOTIFICATION_SOURCE_NOT_ENABLED`。

#### Scenario: 指定插件且有启用实例

- **WHEN** 调用方传入已注册插件标识，请求的类别由该插件实现，且该插件存在一个启用实例
- **THEN** 宿主 MUST 把该实例视图和对应类别消息交给插件发送
- **AND** MUST NOT 使用其他插件或其他实例

#### Scenario: 指定插件但不支持该类别

- **WHEN** 调用方传入已注册插件标识，但该插件未实现所请求的通知类别
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`
- **AND** MUST NOT 调用插件发送

#### Scenario: 指定插件但没有启用实例

- **WHEN** 调用方传入已注册插件标识，但该插件没有任何启用实例
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_SOURCE_NOT_ENABLED`
- **AND** MUST NOT 回退到默认插件

#### Scenario: 指定插件未注册

- **WHEN** 调用方传入当前进程未注册的插件标识
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_PLUGIN_NOT_FOUND`

### Requirement: 未指定插件时必须使用全局默认通知源

系统 SHALL 在发送请求未携带通知插件标识时，按通知类别读取对应的全局默认通知插件设置，并解析该插件的唯一启用实例。用户通知 MUST 使用用户通知默认插件；系统通知 MUST 使用系统通知默认插件和系统通知收件人。对应类别的默认插件未设置时 MUST 返回 `NOTIFICATION_DEFAULT_NOT_CONFIGURED`；默认插件没有启用实例时 MUST 返回 `NOTIFICATION_SOURCE_NOT_ENABLED`；默认系统插件要求收件人但系统收件人未配置时 MUST 返回 `NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED`。

#### Scenario: 存在默认插件且有启用实例

- **WHEN** 调用方未传入插件标识并请求用户通知，且用户通知默认插件存在一个启用实例
- **THEN** 宿主 MUST 使用该默认插件的启用实例发送
- **AND** MUST NOT 要求调用方知道实例标识

#### Scenario: 存在系统默认插件且有启用实例和收件人

- **WHEN** 调用方未传入插件标识并请求系统通知，系统默认插件已设置、存在启用实例且收件人已配置
- **THEN** 宿主 MUST 使用该默认插件的启用实例和配置收件人发送

#### Scenario: 未设置默认插件

- **WHEN** 调用方未传入插件标识，且所请求类别的默认插件设置为空
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_DEFAULT_NOT_CONFIGURED`

#### Scenario: 默认插件没有启用实例

- **WHEN** 调用方未传入插件标识，对应类别的默认插件已设置但没有任何启用实例
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_SOURCE_NOT_ENABLED`
- **AND** MUST NOT 自动选择其他插件

#### Scenario: 系统默认收件人缺失

- **WHEN** 默认系统插件要求收件人，但系统通知收件人设置为空
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED`
- **AND** MUST NOT 调用插件发送

### Requirement: 系统通知必须使用宿主配置的收件人

系统通知插件 SHALL 声明是否需要宿主配置收件人。需要收件人的系统通知插件 MUST 由宿主从系统通知默认设置中读取收件人并随消息传入；固定目的地渠道 MAY 声明不需要收件人并忽略该值。宿主 MUST NOT 要求业务调用方提供系统通知收件人。

#### Scenario: 邮件作为系统通知需要收件人

- **WHEN** 邮件插件被用作系统通知默认插件且系统通知收件人已配置
- **THEN** 宿主 MUST 把配置的收件人随系统通知消息传给邮件插件
- **AND** 邮件插件 MUST 按邮箱格式校验该收件人

#### Scenario: 固定目的地渠道不需要收件人

- **WHEN** ServerChan 等固定目的地系统插件声明不需要收件人
- **THEN** 宿主 MUST NOT 要求系统通知收件人设置
- **AND** 插件 MUST 使用实例配置中的目的地发送

#### Scenario: 系统默认收件人格式非法

- **WHEN** 配置的系统通知收件人不符合渠道要求
- **THEN** 插件 MUST 返回 `INVALID_NOTIFICATION_RECIPIENT`
- **AND** MUST NOT 调用外部发送通道

### Requirement: 通知发送必须按用户与系统类别分派

系统 SHALL 提供独立的用户通知发送路径和系统通知发送路径。调用方 MUST 明确请求的类别，宿主 MUST NOT 根据插件标识推断类别。用户通知路径 MUST 要求调用方提供收件人；系统通知路径 MUST 从系统通知默认设置解析收件人。

#### Scenario: 用户通知缺少收件人

- **WHEN** 调用方通过用户通知路径发送且未提供收件人
- **THEN** 系统 MUST 拒绝发送并返回参数缺失错误
- **AND** MUST NOT 调用插件发送

#### Scenario: 系统通知缺少标题

- **WHEN** 调用方通过系统通知路径发送且未提供标题
- **THEN** 系统 MUST 拒绝发送并返回参数缺失错误
- **AND** MUST NOT 调用插件发送

#### Scenario: 类别与插件能力不匹配

- **WHEN** 调用方通过系统通知路径选择了一个只实现用户通知能力的插件
- **THEN** 系统 MUST 拒绝发送并返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`

### Requirement: 通知插件失败必须以契约错误语义传递并映射到宿主错误码

系统 SHALL 要求通知插件以 `NotificationPluginException` 携带通知契约模块的错误定义与失败分类表达收件人非法、配置非法和发送失败；错误定义 MUST 包含稳定错误码与安全提示消息。宿主 MUST 按异常携带的失败分类返回 HTTP 400 或 500 的统一 `ApiResult`，MUST NOT 维护通知插件错误码枚举或逐码映射表。未预期运行时异常 MUST 归一为通知发送失败。响应体与应用日志 MUST NOT 包含收件人明文、消息正文、插件私有配置、密钥或提供方原始错误。

#### Scenario: 收件人非法

- **WHEN** 插件判定调用方提供的收件人不符合渠道格式
- **THEN** 宿主 MUST 返回 HTTP 400 与 `INVALID_NOTIFICATION_RECIPIENT`
- **AND** MUST NOT 调用外部发送通道

#### Scenario: 配置非法

- **WHEN** 插件判定通知源实例配置缺失或格式非法
- **THEN** 宿主 MUST 返回 HTTP 400 与配置非法错误码
- **AND** 响应 MUST NOT 回显配置内容

#### Scenario: 发送失败

- **WHEN** 插件在调用 SMTP 或短信提供方时失败
- **THEN** 宿主 MUST 返回 HTTP 500 与 `NOTIFICATION_SEND_FAILED`
- **AND** 响应与日志 MUST NOT 包含提供方原始错误、密钥或消息正文

#### Scenario: 插件抛出未预期异常

- **WHEN** 插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 返回 HTTP 500 并将错误归一为 `NOTIFICATION_SEND_FAILED`
- **AND** MUST NOT 让异常堆栈细节进入响应

### Requirement: 通知插件不得创建或拥有数据库表

系统 SHALL 由宿主中央 `schema.sql` 拥有所有数据库表。通知插件 MUST NOT 执行 `CREATE TABLE`、`ALTER TABLE`、`DROP TABLE` 或其他 DDL，MUST NOT 依赖自有私有表。需要持久状态时，插件 MUST 使用宿主提供的存储契约。

#### Scenario: 插件模块检查

- **WHEN** 检查任一通知插件模块的源码和资源
- **THEN** MUST NOT 包含建表、改表或删表语句
- **AND** MUST NOT 在宿主数据源上自行初始化私有表

#### Scenario: 无持久状态的通知插件

- **WHEN** 通知插件不需要持久化任何状态
- **THEN** 插件 MUST 能在不访问数据库的情况下完成注册与发送
- **AND** 宿主 MUST NOT 强制插件建表

#### Scenario: 未来需要持久状态

- **WHEN** 新增一个需要持久状态的通知插件
- **THEN** 该插件 MUST 通过宿主提供的存储契约读写状态
- **AND** MUST NOT 自行创建数据库表
