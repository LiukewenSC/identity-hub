# oauth2-application-plugin Specification

## Purpose

定义 OAuth2 应用作为独立应用插件时的授权码回跳、token 交换、userinfo 与兼容端点行为，使现有静态 SP 闭环在抽离后保持不变。

## Requirements

### Requirement: OAuth2 应用必须通过授权码回跳

系统 SHALL 让 OAuth2 应用通过通用授权入口发起授权，并在登录完成后生成携带一次性授权码与 `state` 的 GET 回跳。授权入口 MUST 校验 `response_type=code`、`client_id` 与已登记的回调地址；已有有效登录会话时 MUST 直接完成回跳，不要求用户重新认证。

#### Scenario: 未登录用户发起 OAuth2 授权

- **WHEN** 未登录用户访问 OAuth2 应用的授权入口并携带有效参数
- **THEN** 系统 MUST 创建登录态并把浏览器送到登录页
- **AND** 登录完成后 MUST 以 GET 方式回到登记的回调地址并携带授权码与 `state`

#### Scenario: 回调地址未登记

- **WHEN** 授权请求的 `redirect_uri` 不在该应用的登记列表中
- **THEN** 系统 MUST 拒绝该授权请求
- **AND** MUST NOT 创建登录态或签发授权码

#### Scenario: 已有会话快速回跳

- **WHEN** 已登录用户再次访问 OAuth2 应用授权入口
- **THEN** 系统 MUST 复用已有登录会话
- **AND** MUST 直接生成授权码并回跳到 SP 回调地址

### Requirement: OAuth2 授权码必须一次性且绑定客户端与回跳地址

系统 SHALL 为每次登录完成签发一次性的 OAuth2 授权码，并设置短有效期。兑换时必须校验授权码存在、未过期、未被使用，且 `client_id` 与 `redirect_uri` 与签发时一致。授权码 MUST 绑定签发时的 `scope`，兑换签发的 access token MUST 记录该已授予 scope。授权码 MUST 在首次成功兑换后被消费，后续重放 MUST 失败。

#### Scenario: 合法兑换授权码

- **WHEN** SP 使用有效授权码、匹配的客户端凭据与回跳地址请求 token
- **THEN** 系统 MUST 消费该授权码并返回 access token
- **AND** 同一授权码再次使用时 MUST 返回 `invalid_grant`

#### Scenario: 跨客户端兑换授权码

- **WHEN** 一个客户端尝试兑换签发给另一个客户端的授权码
- **THEN** 系统 MUST 拒绝兑换
- **AND** MUST NOT 返回 access token

#### Scenario: 回跳地址不匹配

- **WHEN** token 请求携带的 `redirect_uri` 与授权码签发时不一致
- **THEN** 系统 MUST 拒绝兑换
- **AND** MUST NOT 返回 access token

#### Scenario: 无效 scope 不得签发授权码

- **WHEN** 授权请求的 `scope` 包含应用允许清单之外的取值
- **THEN** 系统 MUST 返回 `invalid_scope` 并拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

### Requirement: Token 端点必须支持标准客户端认证与授权码模式

系统 SHALL 提供 OAuth2 token 端点，仅支持 `grant_type=authorization_code`。客户端凭据 MUST 支持请求参数与 HTTP Basic 两种形式；客户端 ID 或密钥缺失、错误时 MUST 返回 `invalid_client`。授权码无效、过期或已使用时 MUST 返回 `invalid_grant`；不支持的授权类型 MUST 返回 `unsupported_grant_type`。错误响应 MUST 使用 `error` 与 `error_description` 字段。

#### Scenario: 使用 HTTP Basic 认证兑换 token

- **WHEN** SP 通过 HTTP Basic 携带客户端凭据提交授权码
- **THEN** 系统 MUST 完成客户端认证并返回 token
- **AND** MUST NOT 要求客户端在表单中重复提交凭据

#### Scenario: 客户端密钥错误

- **WHEN** token 请求使用错误的 `client_secret`
- **THEN** 系统 MUST 返回 `invalid_client`
- **AND** MUST NOT 消费该授权码

#### Scenario: 不支持的授权类型

- **WHEN** token 请求使用 `authorization_code` 之外的 `grant_type`
- **THEN** 系统 MUST 返回 `unsupported_grant_type`
- **AND** MUST NOT 返回 token

### Requirement: Token 响应必须包含标准 OAuth2 字段

系统 SHALL 在成功兑换时返回 `access_token`、`token_type=Bearer` 与 `expires_in`，且 MUST 回带授权码绑定的已授予 `scope`。access token 的有效期 MUST 来自宿主交付的应用插件参数，并 MUST 在过期后拒绝 userinfo 查询。

#### Scenario: 成功兑换返回 token

- **WHEN** 授权码兑换成功
- **THEN** 响应 MUST 包含 `access_token`、`token_type` 与 `expires_in`
- **AND** access token MUST 记录签发给它的客户端与用户

#### Scenario: 过期 access token

- **WHEN** SP 使用已过期的 access token 查询 userinfo
- **THEN** 系统 MUST 返回 `invalid_token`
- **AND** MUST NOT 返回用户声明

### Requirement: Userinfo 必须返回用户声明

系统 SHALL 提供 userinfo 端点，使用 Bearer access token 查询 token 对应用户并返回 OIDC 风格声明。声明 MUST 按该 token 的已授予 scope 过滤：`sub` 恒返回；`profile` 授予 `preferred_username`、`name`、`employee_no`、`dept_code`、`dept_codes`；`email` 授予 `email`；`phone` 授予 `phone_number`。未授予对应 scope 的声明 MUST NOT 返回。缺失、无效或过期 token MUST 返回 401 与 `invalid_token`。

#### Scenario: 合法 access token 查询 userinfo

- **WHEN** SP 使用有效 Bearer token 请求 userinfo 且 token 授予了 `profile email phone`
- **THEN** 系统 MUST 返回该用户的 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`
- **AND** `sub` MUST 等于工号 `employee_no`

#### Scenario: 未授予 scope 的声明不返回

- **WHEN** token 仅授予 `openid` 并请求 userinfo
- **THEN** 响应 MUST 只包含 `sub`
- **AND** MUST NOT 包含 `email`、`phone_number` 或部门类声明

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和一个或多个兼职部门且 token 授予了 `profile`
- **THEN** `dept_code` MUST 等于主部门编码
- **AND** `dept_codes` MUST 包含主部门和兼职部门的完整编码集合

#### Scenario: 声明不包含内部 ID

- **WHEN** 系统生成 OAuth2 userinfo 响应
- **THEN** 响应 MUST NOT 包含数字用户 ID 或数字部门 ID
- **AND** MUST NOT 因内部 ID 变化改变对外用户标识

#### Scenario: 缺失 Bearer token

- **WHEN** userinfo 请求没有 `Authorization: Bearer` 头
- **THEN** 系统 MUST 返回 401 与 `invalid_token`
- **AND** MUST NOT 返回任何用户声明

### Requirement: 现有 OAuth2 端点必须保持兼容

系统 SHALL 保留 `/oauth/authorize`、`/oauth/token` 与 `/oidc/userinfo` 作为 OAuth2 插件的兼容端点，使外部静态 SP、脚本与文档无需同步改写即可完成登录闭环。本系统内置的静态演示页与演示应用种子已删除，兼容端点 MUST 使用与通用入口相同的应用解析、授权码与 token 校验逻辑。

#### Scenario: 静态 SP 完成现有闭环

- **WHEN** 外部静态 SP 通过 `/oauth/authorize` 发起登录
- **THEN** 登录完成后 MUST 回到该 SP 登记的回调地址并携带授权码与 `state`
- **AND** SP 通过 `/oauth/token` 与 `/oidc/userinfo` MUST 能取得用户声明

#### Scenario: 兼容端点与通用入口不串用配置

- **WHEN** 同一应用分别通过 `/oauth/authorize` 与 `/application/oauth2/authorize` 发起登录
- **THEN** 两个入口 MUST 解析到同一个应用实例
- **AND** MUST 使用相同的客户端与回调配置

### Requirement: OAuth2 敏感材料不得泄露

系统 MUST NOT 在响应体、错误信息或应用日志中输出授权码、access token、`client_secret` 或 `state`。错误描述 MUST 只包含归一化原因，不得回显请求中的凭据或授权码。

#### Scenario: 授权失败日志检查

- **WHEN** OAuth2 授权或 token 兑换因任意原因失败
- **THEN** 应用日志 MUST NOT 包含本次授权码、access token、`client_secret` 或 `state`

### Requirement: OAuth2 实例配置必须支持登记门户启动目标

每个 OAuth2 应用实例 MAY 在插件私有配置中登记可选的 SP 登录入口地址 `signInUrl`，并 MUST 在管理面以该字段展示与编辑。登记值 MUST 为绝对 http/https 地址；门户启动只能跳转到登记值原值，MUST NOT 由门户或宿主代拟 OAuth2 授权参数。

#### Scenario: 已登记合法登录入口可门户启动

- **WHEN** OAuth2 实例登记了合法的 `signInUrl` 且用户从门户点击该应用
- **THEN** 系统 MUST 把浏览器整页跳转到登记的 `signInUrl`
- **AND** SP 随后发起的授权请求 MUST 由 SP 生成自己的事务参数

#### Scenario: 未登记登录入口时门户不可启动但不影响既有流程

- **WHEN** OAuth2 实例未登记 `signInUrl`
- **THEN** 门户 MUST NOT 为该应用提供可用跳转
- **AND** SP 发起的授权、token 兑换与 userinfo 流程 MUST 保持可用

#### Scenario: 非法登录入口不影响既有流程且不回显配置

- **WHEN** OAuth2 实例的 `signInUrl` 为空值以外的非法值（如相对地址、非 http/https 协议或无法解析）
- **THEN** 门户 MUST NOT 跳转到该值
- **AND** SP 发起的既有流程 MUST 保持可用
- **AND** 错误响应与日志 MUST NOT 回显 `signInUrl` 或其他配置原文
