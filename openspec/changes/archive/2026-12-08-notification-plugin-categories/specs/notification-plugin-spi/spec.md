# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
