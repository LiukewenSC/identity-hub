# saml-authentication-plugin Specification

## Purpose

定义系统作为 SAML 2.0 服务提供方（SP）接入外部身份提供方时的可观察行为，包括授权发起、回调校验、协议上下文一次性消费、NameID 本地映射、错误处理与敏感材料保护。

## Requirements

### Requirement: SAML 认证源必须作为独立跳转型插件接入

系统 SHALL 提供独立的 SAML 2.0 认证源插件，实现跳转型认证源契约。新增该插件 MUST 只通过增加模块依赖生效，MUST NOT 要求修改登录状态机、会话建立或结果获取流程，也 MUST NOT 在认证主流程中加入 SAML 协议分支。插件 MUST 使用稳定插件标识注册，并支持同一插件的多个认证源实例。

#### Scenario: 仅新增依赖即出现在认证源列表

- **WHEN** 主模块增加 SAML 插件依赖并存在已启用的 SAML 认证源实例
- **THEN** 该实例 MUST 出现在第一步认证源列表中
- **AND** 其认证交互类型 MUST 为跳转型

#### Scenario: 同一插件多个实例独立工作

- **WHEN** 系统为 SAML 插件配置两个使用不同 IdP 或不同 SP 配置的认证源实例
- **THEN** 两个实例 MUST 能独立发起认证和完成回调
- **AND** 一个实例的配置 MUST NOT 被另一个实例使用

#### Scenario: 主流程不出现 SAML 协议分支

- **WHEN** 检查登录状态机、会话建立与结果获取流程
- **THEN** 这些流程 MUST NOT 包含 SAML 专用分支
- **AND** 新增 SAML 插件 MUST NOT 改变这些流程的接口序列

### Requirement: SAML 私有配置必须来自实例的 authPluginAttributes

插件 MUST 从认证源实例的 `auth_plugin_attributes` JSON 解析全部 SAML 私有配置，包括 IdP EntityID、IdP SSO URL、SP EntityID、ACS URL、IdP 签名证书、NameID 格式和展示名属性名。宿主 MUST NOT 解释这些字段；实例视图 MUST NOT 暴露 `user_field_mapping` 等宿主专用字段。配置缺失或格式非法时 MUST 拒绝该实例的认证，且错误响应 MUST NOT 泄露配置内容。

#### Scenario: 完整配置发起认证

- **WHEN** 实例的 `auth_plugin_attributes` 包含全部必填 SAML 配置且格式合法
- **THEN** 插件 MUST 使用该实例配置构造 AuthnRequest
- **AND** MUST NOT 使用进程级单例配置替代实例配置

#### Scenario: 缺少必填配置

- **WHEN** 实例缺少 IdP EntityID、IdP SSO URL、SP EntityID、ACS URL 或 IdP 签名证书
- **THEN** 系统 MUST 以认证源配置非法拒绝发起认证
- **AND** 错误响应 MUST NOT 包含配置值

#### Scenario: 不同实例不串用配置

- **WHEN** 两个 SAML 实例配置了不同 IdP SSO URL 或不同证书
- **THEN** 各自 AuthnRequest 与回调验签 MUST 使用各自实例配置
- **AND** MUST NOT 串用另一实例的证书或端点

#### Scenario: 认证源列表不泄露私有配置

- **WHEN** 客户端查询第一步认证源列表
- **THEN** 响应 MUST NOT 包含 `auth_plugin_attributes` 或其中的证书、EntityID 等内容

### Requirement: SAML 授权请求必须使用 HTTP-Redirect binding 并绑定认证轨迹

发起认证时，插件 SHALL 构造 SAML AuthnRequest，使用当前实例配置的 SP EntityID、ACS URL、IdP SSO URL 和 NameID 格式，并通过 HTTP-Redirect binding 返回可跳转 URL。URL MUST 包含 `SAMLRequest` 与随机 `RelayState`。插件 MUST 在私有上下文保存 `traceId`、AuthnRequest ID、RelayState 与有效期，并保证一次认证的协议上下文只能成功使用一次。

#### Scenario: 发起认证返回可跳转地址

- **WHEN** 用户在登录页选择 SAML 认证源并发起认证
- **THEN** 系统 MUST 返回指向当前实例 IdP SSO URL 的可跳转地址
- **AND** 前端 MUST 跳转该地址而非进入内联表单

#### Scenario: AuthnRequest 参数正确

- **WHEN** 解码发起地址中的 `SAMLRequest`
- **THEN** 请求 MUST 包含当前实例的 SP EntityID、ACS URL、目标 IdP SSO URL 与 POST Response binding
- **AND** 请求 ID MUST 与私有上下文保存的请求 ID 一致

#### Scenario: 协议上下文与认证轨迹绑定

- **WHEN** 系统为一次有效 SAML 认证创建协议上下文
- **THEN** 上下文 MUST 保存该次认证的 traceId、请求 ID、RelayState 和过期时间
- **AND** 过期时间 MUST 与宿主认证轨迹有效期对齐

#### Scenario: 上下文过期或已消费

- **WHEN** 回调到达时 RelayState 对应的协议上下文已过期或已被消费
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 回填成功身份或建立会话

### Requirement: SAML 回调必须分两阶段并绑定发起浏览器

回调 MUST 先由插件从 RelayState 定位协议上下文并返回 traceId，宿主校验轨迹后再调用插件求值。解析阶段 MUST 只读，MUST NOT 消费上下文。插件 MUST 校验回调 RelayState 与发起浏览器的 `saml_relay_state` Cookie 一致；不一致时 MUST 拒绝认证，MUST NOT 回填成功身份或建立会话。

#### Scenario: 合法回调先解析轨迹再求值

- **WHEN** 回调携带有效 RelayState，且对应轨迹存在、未过期、未消费并属于当前实例
- **THEN** 插件 MUST 先返回该轨迹标识
- **AND** 宿主核验轨迹后才调用插件完成协议求值
- **AND** 解析阶段 MUST NOT 删除或标记协议上下文

#### Scenario: 回调来自不同浏览器

- **WHEN** 回调 RelayState 与浏览器 `saml_relay_state` Cookie 不一致或 Cookie 缺失
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 回填成功身份、建立会话或消费协议上下文

#### Scenario: 轨迹失效时不得执行协议求值

- **WHEN** 回调解析出的轨迹不存在、已过期、已消费或所属实例与请求路径不一致
- **THEN** 系统 MUST 返回轨迹失效或认证失败
- **AND** MUST NOT 解析、验签或消费该回调的 SAMLResponse

### Requirement: SAMLResponse 必须完成签名与协议断言校验

插件 MUST 对 SAMLResponse 进行 Base64 解码和 XML 解析，并启用防止外部实体与 DOCTYPE 的解析配置。插件 MUST 验证响应状态、签名、Issuer、Audience、Recipient/Destination、InResponseTo 与时间窗口。签名 MUST 使用当前实例配置的 IdP 证书验证，MUST NOT 信任断言内自带的 KeyInfo 或证书。任一项失败 MUST 拒绝认证且 MUST NOT 回填成功身份。

#### Scenario: 合法响应通过校验

- **WHEN** 回调携带状态成功、签名有效且各协议字段匹配当前实例的 SAMLResponse
- **THEN** 系统 MUST 接受该响应并提取 NameID
- **AND** MUST 将对应认证轨迹标记为认证成功

#### Scenario: 签名无效

- **WHEN** SAMLResponse 或 Assertion 的签名无法用当前实例配置的 IdP 证书验证
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 建立登录会话

#### Scenario: Issuer 或 Audience 不匹配

- **WHEN** 响应的 Issuer 不等于当前实例的 IdP EntityID，或 Audience 不包含当前实例的 SP EntityID
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 回填成功身份

#### Scenario: Recipient 或 Destination 不匹配

- **WHEN** SubjectConfirmationData 的 Recipient 或 Response 的 Destination 不等于当前实例的 ACS URL
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 建立登录会话

#### Scenario: InResponseTo 不匹配

- **WHEN** 响应或断言的 InResponseTo 不等于本次发起认证保存的 AuthnRequest ID
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 消费协议上下文

#### Scenario: 断言过期或状态失败

- **WHEN** 断言时间窗口已过期，或 IdP 返回非 Success 状态
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 将认证轨迹标记为成功

#### Scenario: 缺少 NameID

- **WHEN** 断言 Subject 缺少非空 NameID
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 使用其他属性替代 NameID

#### Scenario: 未签名或签名未覆盖被消费的断言

- **WHEN** 响应既没有有效签名，或签名覆盖的元素与实际读取身份的断言不是同一对象
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 读取该断言中的 NameID 或属性

### Requirement: SAML 主体必须按 NameID 映射本地账号

插件 MUST 将断言 Subject 中的 NameID 作为协议主体交给宿主的 `ExternalIdentityResolver`，按实例 `user_field_mapping` 解析本地账号。插件 MUST NOT 使用任何 SAML Attribute 替代 NameID 定位本地账号，MUST NOT 自动建号。展示名 MAY 取自配置的 SAML 属性，取不到时 MUST 回退到本地账号展示名。

#### Scenario: NameID 映射 username 成功

- **WHEN** 实例的 `user_field_mapping` 为 `username`，且 NameID 为 `admin`
- **THEN** 系统 MUST 解析到本地用户名为 `admin` 的账号
- **AND** 返回该账号的 UUID、用户名与展示名

#### Scenario: 展示名取自 SAML 属性

- **WHEN** 断言包含配置的展示名属性且值非空
- **THEN** 认证结果 MUST 使用该属性值作为展示名

#### Scenario: 展示名属性缺失时回退

- **WHEN** 断言不包含配置的展示名属性，或该属性值为空
- **THEN** 认证结果 MUST 回退到本地账号的展示名
- **AND** MUST NOT 因展示名缺失而拒绝认证

#### Scenario: 本地账号不存在时拒绝

- **WHEN** NameID 在实例配置的本地字段中不存在
- **THEN** 系统 MUST 拒绝登录
- **AND** MUST NOT 自动创建账号或建立会话

### Requirement: SAML 协议上下文必须通过 scoped cache 管理并依赖轨迹状态防重放

系统 SHALL 将 SAML 协议上下文存储在插件 scoped cache 中，并设置与认证轨迹对齐的有效期。同一 RelayState 对应的上下文 MUST 只能成功完成一次回调；重放保护 MUST 以宿主认证轨迹 CAS 为准，MUST NOT 依赖上下文删除与轨迹回填处于同一数据库事务。成功回调删除上下文 MUST 为 best effort。

#### Scenario: 发起认证时写入缓存上下文

- **WHEN** SAML 插件为一次认证创建协议上下文
- **THEN** 上下文 MUST 写入该插件的 scoped cache
- **AND** MUST 保存 traceId、AuthnRequest ID、RelayState 与绝对过期时间
- **AND** MUST NOT 在宿主数据源上创建私有上下文表

#### Scenario: 首次回调成功消费上下文

- **WHEN** SAML 回调通过全部校验并完成认证轨迹 CAS
- **THEN** 系统 MUST 删除或标记该 RelayState 对应的上下文
- **AND** 后续使用相同 RelayState 的重放 MUST 被拒绝

#### Scenario: 并发回调只有一个成功

- **WHEN** 两个并发回调使用同一个 RelayState 和有效响应
- **THEN** 最多一个回调 MUST 通过认证轨迹 CAS
- **AND** 另一个 MUST 因轨迹状态或上下文不存在失败

#### Scenario: 宿主提交失败时上下文不要求回滚

- **WHEN** 插件已读取或删除协议上下文，而宿主随后的轨迹 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚恢复上下文
- **AND** 本次认证 MUST 按 fail-closed 结束
- **AND** 残留上下文 MUST 由 TTL 清理，用户 MUST 能重新发起认证

#### Scenario: 上下文删除失败不破坏重放保护

- **WHEN** 认证轨迹 CAS 已成功，但协议上下文删除因缓存故障失败
- **THEN** 后续重放 MUST 仍被已认证的轨迹状态拒绝
- **AND** 残留上下文 MUST 在 TTL 到期后清理

#### Scenario: 过期上下文不可使用

- **WHEN** 回调到达时 RelayState 对应的协议上下文已超过 TTL
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 回填成功身份或建立会话

### Requirement: SAML 敏感材料不得泄露

系统 MUST NOT 在响应体、错误消息或应用日志中输出完整 SAMLResponse、断言 XML、RelayState、NameID、IdP 证书内容或签名密钥材料。认证失败日志 MUST 只包含归一化错误码和定位信息。

#### Scenario: 认证失败日志不包含协议材料

- **WHEN** SAML 认证因任意原因失败
- **THEN** 应用日志 MUST NOT 包含本次 SAMLResponse、断言 XML、RelayState、NameID 或证书内容

#### Scenario: 配置错误响应不包含配置内容

- **WHEN** SAML 实例配置缺失或非法
- **THEN** 错误响应 MUST 只包含归一化错误码与通用说明
- **AND** MUST NOT 原样返回 `auth_plugin_attributes` 内容

#### Scenario: 成功响应不返回断言或证书

- **WHEN** SAML 回调验证成功并返回前端
- **THEN** 响应 MUST NOT 包含断言 XML、SAMLResponse、RelayState 或 IdP 证书

### Requirement: SAML 失败必须映射为宿主错误语义

SAML 插件失败 MUST 使用认证契约定义的 `AuthenticationException` 携带模块内错误定义与失败分类表达；错误定义 MUST 包含稳定错误码与安全提示消息。协议状态无效 MUST 映射为请求非法（400），认证源配置非法 MUST 映射为系统失败（500），认证未通过 MUST 映射为认证失败（401）。插件抛出的未预期运行时异常 MUST 被宿主归一为系统失败。宿主 MUST NOT 因 SAML 失败回退到其他认证源。

#### Scenario: 协议状态无效映射为 INVALID_PROTOCOL_STATE

- **WHEN** RelayState 缺失、Cookie 不匹配或协议上下文无效
- **THEN** 插件 MUST 以协议状态无效错误定义抛出认证异常
- **AND** 宿主 MUST 返回 HTTP 400 与 `INVALID_PROTOCOL_STATE`

#### Scenario: 配置非法映射为配置错误

- **WHEN** SAML 实例配置缺失或 JSON 格式非法
- **THEN** 插件 MUST 以认证源配置非法错误定义抛出认证异常
- **AND** 宿主 MUST 返回 HTTP 500 与配置非法错误码
- **AND** 响应 MUST NOT 回显配置内容

#### Scenario: 未预期异常归一为认证失败

- **WHEN** 插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 返回 HTTP 500 与系统失败错误码
- **AND** MUST NOT 回填成功身份或建立会话

#### Scenario: 不得回退到其他插件

- **WHEN** SAML 认证失败或协议校验失败
- **THEN** 宿主 MUST NOT 回退到其他认证源
- **AND** MUST NOT 使用其他插件的结果回填认证轨迹

### Requirement: kw-idp-simple 联调必须覆盖完整 SP 发起流程

系统 SHALL 支持在 kw-idp-simple 中创建一个 SAML 应用，并在 identity-hub 中配置对应认证源实例，完成从登录页发起、IdP 登录、SAMLResponse 回调、轨迹回填到 finish/fetch 的完整流程。联调 MUST 使用真实签名断言验证，不得以跳过签名校验的方式通过。

#### Scenario: 创建 SAML 应用并配置实例

- **WHEN** 在 kw-idp-simple 中创建 SP EntityID 为 `identity-hub-sp` 的 SAML 应用，并配置 identity-hub 的 SAML 实例
- **THEN** IdP 侧应用配置的 ACS URL MUST 等于 identity-hub 的 SAML 回调地址
- **AND** identity-hub 实例的 `auth_plugin_attributes` MUST 使用该 IdP 应用的 EntityID 与签名证书

#### Scenario: 完整 SP 发起流程成功

- **WHEN** 用户从 identity-hub 登录页选择 SAML 认证源，并在 kw-idp-simple 完成登录
- **THEN** IdP MUST 将签名断言 POST 到 identity-hub 的 SAML 回调地址
- **AND** identity-hub MUST 验证签名与协议字段后回填认证轨迹
- **AND** 前端 MUST 能继续完成 `finish_first_auth` 与 `fetch_result`

#### Scenario: 回调后认证轨迹与本地用户正确

- **WHEN** 使用 kw-idp-simple 的 `admin` 用户完成 SAML 登录
- **THEN** 认证轨迹 MUST 标记为成功
- **AND** 轨迹关联的本地用户 MUST 为 identity-hub 中的 `admin`
- **AND** 登录态最终 MUST 进入 `LOGIN_COMPLETE`

### Requirement: SAML 插件必须提供管理面配置 schema

SAML 插件 SHALL 随插件 JAR 提供 `META-INF/authentication-plugin/system_plugin_saml/schema.json`，声明 IdP EntityID、IdP SSO URL、SP EntityID、ACS URL、IdP 签名证书、NameID 格式与展示名属性。schema 的 `pluginId` MUST 与插件标识一致；IdP 签名证书 MUST 作为非密钥字段返回，使管理员可以查看和轮换证书。

#### Scenario: 管理端读取 SAML 配置字段

- **WHEN** 管理员选择 SAML 插件创建认证源
- **THEN** 管理页 MUST 按 schema 展示全部 SAML 配置字段
- **AND** IdP 签名证书 MUST 使用多行文本控件展示
- **AND** 必填字段 MUST 包含 IdP EntityID、IdP SSO URL、SP EntityID、ACS URL 与 IdP 签名证书

#### Scenario: 使用 schema 创建 SAML 实例

- **WHEN** 管理员提交满足 SAML schema 的配置值
- **THEN** 系统 MUST 创建实例并持久化配置
- **AND** 详情 MUST 返回证书等非密钥字段值
- **AND** 公开认证源列表 MUST NOT 包含这些配置值

#### Scenario: 缺少必填 SAML 配置

- **WHEN** 管理员创建 SAML 实例时缺少 IdP SSO URL 或签名证书
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段与错误类型

### Requirement: 默认 SAML 认证源必须可直接对接本地 kw-idp-simple

系统 SHALL 在 sample 初始化数据中提供一个默认启用的 SAML 认证源实例，预配置本地 `kw-idp-simple`（`http://localhost:9010`）的 `identity-hub-sp` 应用参数。实例 MUST 使用 `idpEntityId=idp-demo3`、`idpSsoUrl=http://localhost:9010/saml/sso`、`spEntityId=identity-hub-sp` 与 identity-hub 的 SAML 回调地址，并 MUST 使用该 IdP 应用当前的签名证书。默认实例 MUST 只在显式启用 sample 环境时出现，且 MUST 出现在第一步公开认证源列表，MUST NOT 暴露证书以外的私有配置。

#### Scenario: 不启用 sample 时没有默认 SAML 实例

- **WHEN** 操作者只执行基础初始化
- **THEN** 公开第一步认证源列表 MUST NOT 包含 `saml` 实例
- **AND** 管理员 MAY 通过管理端手工创建 SAML 认证源

#### Scenario: 新库启动后出现默认 SAML 认证源

- **WHEN** 操作者执行 sample 初始化并启动服务
- **THEN** 公开第一步认证源列表 MUST 包含 `saml` 实例
- **AND** 其交互类型 MUST 为跳转型
- **AND** 其 SP EntityID 与 ACS URL MUST 分别匹配 `identity-hub-sp` 与 identity-hub 的 SAML 回调地址

#### Scenario: 使用默认实例完成 kw-idp-simple 登录

- **WHEN** 用户从登录页选择 SAML 认证源并在 kw-idp-simple 使用本地账号完成登录
- **THEN** identity-hub MUST 使用该实例配置验签并回填认证轨迹
- **AND** 前端 MUST 能继续完成 `finish_first_auth` 与 `fetch_result`
- **AND** 最终本地用户 MUST 为 identity-hub 中与 NameID 匹配的账号

#### Scenario: IdP 证书轮换后的默认实例

- **WHEN** kw-idp-simple 为 `identity-hub-sp` 应用重新生成签名证书
- **THEN** 默认 SAML 实例 MUST 能通过管理端更新为新证书
- **AND** sample 种子中的证书 MUST 能按文档记录的方式同步更新
