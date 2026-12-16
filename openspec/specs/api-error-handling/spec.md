# api-error-handling Specification

## Purpose

定义普通 API 的统一失败契约：失败分类、错误定义归属、ApiResult 响应、HTTP 状态、日志策略、过滤器出口，以及标准协议端点的显式豁免边界。

## Requirements

### Requirement: 普通 API 失败必须返回统一 ApiResult

系统 SHALL 对普通 BFF、Open API 与管理 API 的失败返回 `ApiResult`，包含 `success=false`、稳定业务错误码、宿主控制的提示消息与 `requestId`。失败响应 MUST NOT 返回 `data` 载荷，MUST NOT 依赖 HTTP 200 + `success=false` 表达失败。

#### Scenario: 业务校验失败

- **WHEN** 客户端提交缺少必填字段的普通 API 请求
- **THEN** 系统 MUST 返回非 2xx 状态与 `ApiResult{success:false,code,message,requestId}`
- **AND** `message` MUST 来自宿主错误定义，不得回显请求原文

#### Scenario: 未知异常

- **WHEN** 普通 API 处理过程中抛出未预期异常
- **THEN** 系统 MUST 返回 HTTP 500 与 `INTERNAL_ERROR`
- **AND** 响应 MUST NOT 包含异常堆栈或内部实现细节

### Requirement: 业务与插件层必须抛错而不是返回错误结果

系统 SHALL 要求业务服务、认证插件、通知插件与用户目录在失败时抛出异常。业务层 MUST NOT 返回携带成功标志、错误码或错误消息的结果对象，控制层 MUST NOT 把失败结果再组装为 `ApiResult`。

#### Scenario: 认证插件认证失败

- **WHEN** 认证插件判定密码错误、账号锁定或验证码错误
- **THEN** 插件 MUST 抛出认证失败异常并携带稳定错误码
- **AND** 控制层 MUST NOT 通过判断结果对象的成功标志来生成失败响应

#### Scenario: 用户目录校验失败

- **WHEN** 用户目录判定字段非法或用户不存在
- **THEN** 用户目录 MUST 抛出携带错误定义的异常
- **AND** 管理服务 MUST NOT 维护独立的错误码映射表

### Requirement: 错误定义必须由所属模块维护

系统 SHALL 以模块内错误定义常量表达稳定错误码与提示消息。失败分类 MUST 由异常类型或异常工厂决定，错误定义 MUST NOT 绑定唯一 HTTP 分类。错误码 MUST NOT 通过中央封闭枚举维护；新增错误码 MUST 只需要在所属模块增加错误定义，MUST NOT 要求修改宿主处理器或其他模块的映射。

#### Scenario: 新增认证插件错误码

- **WHEN** 认证插件新增一个插件私有错误码
- **THEN** 该错误码 MUST 可以在认证插件模块内定义并直接抛出
- **AND** 宿主 MUST 能按异常类型携带的失败分类返回对应 HTTP 状态与 `ApiResult`
- **AND** 宿主 MUST NOT 需要新增中央枚举项或映射分支

#### Scenario: 同一错误码用于不同场景

- **WHEN** 同一错误码在管理场景与认证场景分别使用
- **THEN** 管理异常 MUST 返回管理场景的 HTTP 状态
- **AND** 认证异常 MUST 返回认证场景的 HTTP 状态
- **AND** 响应 MUST NOT 因错误定义复用而产生不确定的分类

### Requirement: HTTP 状态必须按失败分类映射

系统 SHALL 按失败分类映射 HTTP 状态：认证失败 401、请求非法与业务失败 400、权限拒绝 403、资源不存在 404、系统与数据库失败 500、服务不可用 503。协议端点 MUST 按各自协议标准返回状态，不受本映射约束。

#### Scenario: 认证失败

- **WHEN** 密码错误、验证码错误或账号被锁定导致认证失败
- **THEN** 系统 MUST 返回 HTTP 401 与 `ApiResult{success:false,code}`
- **AND** `code` MUST 保留具体认证错误码

#### Scenario: 登录态失效

- **WHEN** 登录态不存在、已过期、已结束或浏览器绑定不一致
- **THEN** 系统 MUST 返回 HTTP 401 与登录态错误码

#### Scenario: 请求参数非法

- **WHEN** 凭据结构非法、缺少必填字段或参数格式错误
- **THEN** 系统 MUST 返回 HTTP 400 与对应业务错误码

### Requirement: 对外文案必须由宿主控制

系统 SHALL 由宿主决定普通 API 的对外提示文案。插件错误定义中的消息 MUST 仅作为安全默认值；认证类错误 MUST 使用泛化文案避免泄露账号是否存在、是否锁定等状态，除非宿主明确允许该状态提示。业务、授权、用户目录与权限类异常的响应 `message` MUST 为该异常的公共消息，其 `detail`（内部诊断文本，可含标识与字段细节）MUST NOT 进入响应内容的任何字段，只能记录于服务端日志。

#### Scenario: 用户不存在与密码错误不可区分

- **WHEN** 用户不存在或密码错误导致认证失败
- **THEN** 对外提示 MUST 一致，不得通过文案区分两种原因
- **AND** 具体错误码 MAY 保留在 `ApiResult.code` 供前端判断或排障

#### Scenario: 插件异常携带敏感材料

- **WHEN** 插件异常消息意外包含配置值、令牌、验证码或收件人
- **THEN** 普通 API 响应 MUST NOT 回显该消息
- **AND** 日志 MUST 只记录归一化错误码与定位信息

#### Scenario: 异常 detail 不进入响应

- **WHEN** 业务或授权异常携带非空 detail（例如含用户标识或内部字段名）
- **THEN** 响应 `message` MUST 等于该异常的公共消息且 MUST NOT 出现 detail 文本的任何片段
- **AND** detail MUST 只出现在服务端日志中

### Requirement: 日志必须按失败分类记录

系统 SHALL 按失败分类记录日志：认证、业务与校验失败记录警告且不打印堆栈；系统、数据库与缓存故障记录错误并保留堆栈。日志 MUST NOT 包含密码、令牌、验证码、密钥、收件人明文或协议材料。

#### Scenario: 预期业务失败

- **WHEN** 业务校验失败返回 400
- **THEN** 日志 MUST 包含失败分类、请求方法与路径、错误码
- **AND** MUST NOT 打印异常堆栈

#### Scenario: 服务端故障

- **WHEN** 系统或数据库异常返回 500
- **THEN** 日志 MUST 保留完整堆栈供排障
- **AND** 响应 MUST NOT 包含堆栈内容

### Requirement: 标准协议端点必须保持既有返回

系统 SHALL 保持 OAuth2、OIDC、SAML 标准端点的成功与错误返回格式不变，包括 `{error,error_description}`、重定向、自动提交表单、XML metadata 与协议状态码。统一异常机制 MUST NOT 改变这些端点的响应结构或状态码。

#### Scenario: OAuth2 token 错误

- **WHEN** token 端点收到无效客户端或无效授权码
- **THEN** 系统 MUST 返回既有 `{error,error_description}` 结构与协议状态码
- **AND** MUST NOT 返回 `ApiResult`

#### Scenario: 跳转型认证回调

- **WHEN** 外部 IdP 回调认证失败
- **THEN** 系统 MUST 保持既有前端回调重定向格式与错误码参数
- **AND** MUST NOT 返回包含堆栈或协议材料的 JSON

### Requirement: 管理会话与 CSRF 过滤器失败必须使用统一响应结构

系统 SHALL 让管理登录会话、CSRF 等过滤器失败使用与控制器一致的 `ApiResult` 结构。过滤器 MUST NOT 手写 JSON 字符串；其失败 MUST 经过与普通 API 相同的异常分类与响应生成路径。

#### Scenario: 管理会话缺失

- **WHEN** 请求 `/api/admin/**` 缺少登录会话或会话已失效
- **THEN** 系统 MUST 返回 HTTP 401 与 `ApiResult{success:false,code:"ADMIN_SESSION_REQUIRED",requestId}`

#### Scenario: CSRF 校验失败

- **WHEN** 非安全方法请求未携带匹配的 CSRF 令牌
- **THEN** 系统 MUST 返回 HTTP 403 与 `ApiResult{success:false,code:"INVALID_CSRF_TOKEN",requestId}`
