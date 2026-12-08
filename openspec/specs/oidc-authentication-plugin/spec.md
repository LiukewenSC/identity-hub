# oidc-authentication-plugin Specification

## Purpose

定义系统作为 OIDC 客户端接入外部身份提供方时的可观察行为，包括授权发起、回调校验、认证轨迹回填、错误处理，以及供未来 SAML 复用的跳转型认证扩展契约。

## Requirements

### Requirement: 跳转型认证源必须通过统一扩展点接入

系统 SHALL 支持 `REDIRECT` 类型的认证源，认证主流程 MUST NOT 包含 OIDC 或 SAML 的协议分支。新增跳转型认证方式时，MUST NOT 要求修改登录状态机、会话建立或结果获取流程。通用回调入口 MUST 按 `authenticationPluginInstanceId` 加载认证源实例并分发给对应跳转插件，MUST 支持 GET 与 POST 回调，且 MUST 将所选实例配置交给插件。回调 MUST 分两阶段执行：先由插件从回调材料解析认证轨迹标识，宿主完成轨迹校验后再将轨迹视图交给插件求值协议。

#### Scenario: 选择 OIDC 认证源后跳转外部授权地址

- **WHEN** 用户在登录页选择 OIDC 认证源并调用发起认证接口
- **THEN** 系统 MUST 返回可跳转的外部授权地址，前端 MUST 跳转该地址而非进入密码表单

#### Scenario: 未来注册 SAML 认证源不改变主流程接口

- **WHEN** 系统注册一个返回 SAML 授权地址的 `REDIRECT` 认证源
- **THEN** 登录页、发起认证、完成认证、建立会话和获取结果的接口序列 MUST 与 OIDC 登录保持一致

#### Scenario: 同一插件多个实例的回调被正确分发

- **WHEN** 两个 OIDC 实例分别收到各自 IdP 的回调
- **THEN** 系统 MUST 根据回调路径中的 `authenticationPluginInstanceId` 加载对应实例
- **AND** MUST 使用该实例的插件配置完成回调校验

#### Scenario: 回调轨迹校验先于协议求值

- **WHEN** OIDC 回调解析出的轨迹不存在、已过期、已消费或所属实例与请求路径不一致
- **THEN** 系统 MUST 拒绝该回调并返回轨迹失效或认证失败
- **AND** MUST NOT 使用该回调的授权码向 IdP 交换令牌

### Requirement: OIDC 授权请求必须使用授权码与完整 PKCE 保护

系统 SHALL 使用 Authorization Code 模式对接 OIDC，MUST 携带 PKCE `S256`、随机 `state` 和随机 `nonce`，MUST 使用当前认证源实例配置的精确回调 URI，并 MUST 请求该实例配置的 scope。未配置 scope 时，默认 scope MUST 为 `openid profile email`。授权端点 MUST 从当前实例 issuer 的标准 Discovery 文档获取。

#### Scenario: 发起 OIDC 授权

- **WHEN** 系统为一次有效 OIDC 认证生成授权 URL
- **THEN** URL MUST 包含 `response_type=code`、当前实例的 `client_id`、当前实例的精确 `redirect_uri`、当前实例的 `scope`、`state`、`nonce`、`code_challenge` 和 `code_challenge_method=S256`
- **AND** PKCE challenge MUST 与服务端保存的 code_verifier 对应

#### Scenario: 不同实例使用不同授权配置

- **WHEN** 两个 OIDC 实例使用不同 issuer 或客户端配置
- **THEN** 各自授权 URL MUST 使用各自 Discovery 文档中的授权端点和各自实例的客户端参数
- **AND** MUST NOT 串用另一实例的配置

#### Scenario: 回调地址未登记

- **WHEN** OIDC 授权请求使用的回调 URI 未在 IdP 客户端登记
- **THEN** 系统 MUST 将会话视为未建立，并向用户显示可理解的认证失败信息

### Requirement: OIDC 协议上下文必须绑定认证轨迹并通过缓存一次性使用

系统 SHALL 将 `state`、`nonce` 和 code_verifier 与对应认证轨迹绑定，MUST 设置有效期，MUST 保证同一 state 只能成功完成一次回调，且 MUST 将 state 绑定到发起认证的浏览器。协议上下文 MUST 由 OIDC 插件的 scoped cache 管理，宿主 MUST NOT 解释其内容。回调的轨迹解析阶段 MUST 只读取上下文，MUST NOT 消费。成功回调删除上下文 MUST 为 best effort；重放保护 MUST 以宿主认证轨迹状态为准，MUST NOT 依赖上下文删除与轨迹回填处于同一数据库事务。

#### Scenario: 发起认证时写入缓存上下文

- **WHEN** OIDC 插件为一次认证生成 state、nonce 与 code_verifier
- **THEN** 上下文 MUST 写入该插件的 scoped cache
- **AND** MUST 设置与认证轨迹对齐的绝对过期时间
- **AND** MUST NOT 在宿主数据源上创建私有上下文表

#### Scenario: 首次回调成功消费协议上下文

- **WHEN** OIDC 回调通过全部校验并完成认证轨迹 CAS
- **THEN** 系统 MUST 删除或标记该 state 对应的协议上下文
- **AND** 后续重放 MUST 被认证轨迹状态或上下文不存在拒绝

#### Scenario: 上下文删除失败不破坏重放保护

- **WHEN** 认证轨迹 CAS 已成功，但协议上下文删除因缓存故障失败
- **THEN** 后续重放 MUST 仍被已认证的轨迹状态拒绝
- **AND** 残留上下文 MUST 在 TTL 到期后清理

#### Scenario: 回调来自不同浏览器

- **WHEN** OIDC 回调携带的 state 与发起认证的浏览器绑定值不一致
- **THEN** 系统 MUST 拒绝认证，MUST NOT 回填成功身份，MUST NOT 建立会话

#### Scenario: 协议上下文过期

- **WHEN** 回调到达时 state 对应的认证轨迹或协议上下文已过期
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立登录会话

#### Scenario: 解析阶段保留上下文

- **WHEN** 插件在轨迹解析阶段成功用 state 定位到协议上下文
- **THEN** 该上下文 MUST 仍可被后续协议求值阶段读取
- **AND** 解析阶段 MUST NOT 删除或标记该上下文

#### Scenario: 宿主提交失败时上下文不要求回滚

- **WHEN** 协议上下文已被读取或删除，而宿主随后的轨迹 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚恢复上下文
- **AND** 本次认证 MUST 按 fail-closed 结束
- **AND** 残留上下文 MUST 由 TTL 清理，用户 MUST 能重新发起认证

### Requirement: OIDC 回调必须验证授权响应与 ID Token

系统 MUST 验证回调 state、授权码交换结果、ID Token 签名、issuer、audience、过期时间与 nonce。授权码交换 MUST 在宿主完成认证轨迹校验之后进行。校验 MUST 使用当前认证源实例的 issuer 和 `clientId`。ID Token 的 JWKS 公钥 MUST 来自当前实例 issuer 的可信 Discovery 文档所指向的 `jwks_uri`，MUST NOT 硬编码单个密钥。Discovery 与 JWKS 缓存 MUST 按 issuer 和 `jwks_uri` 隔离，MUST NOT 导致不同 IdP 配置串用。

#### Scenario: 合法 OIDC 回调

- **WHEN** 回调携带有效 code 和 state，令牌交换成功，且 ID Token 通过全部校验
- **THEN** 系统 MUST 将对应认证轨迹标记为认证成功，并保存 `sub`、用户名、显示名等身份信息

#### Scenario: 不同实例的 ID Token audience 校验

- **WHEN** 某 OIDC 实例收到为其 `clientId` 签发的 ID Token
- **THEN** 系统 MUST 使用该实例的 `clientId` 校验 audience
- **AND** MUST NOT 使用另一实例的 `clientId`

#### Scenario: state 不匹配

- **WHEN** 回调 state 与协议上下文不匹配
- **THEN** 系统 MUST 拒绝认证，MUST NOT 回填成功身份，MUST NOT 建立会话

#### Scenario: ID Token 签名无效

- **WHEN** ID Token 无法通过当前 issuer 的 JWKS 公钥验证
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立会话

#### Scenario: ID Token issuer 或 audience 不匹配

- **WHEN** ID Token 的 issuer 不等于当前实例配置的 issuer，或 audience 不包含当前实例的 `clientId`
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立会话

#### Scenario: nonce 不匹配

- **WHEN** ID Token 中的 nonce 与协议上下文保存的 nonce 不一致
- **THEN** 系统 MUST 拒绝认证，MUST NOT 回填成功身份，MUST NOT 建立会话

#### Scenario: IdP 返回授权错误

- **WHEN** 回调携带 `error=access_denied` 等授权错误
- **THEN** 系统 MUST 显示认证失败或取消信息，MUST NOT 将认证轨迹标记为成功

#### Scenario: 重放已成功消费的轨迹

- **WHEN** 攻击者携带有效但未消费的 state 重复触发回调，而该 state 关联的轨迹已被登录流程消费
- **THEN** 系统 MUST 拒绝该回调
- **AND** MUST NOT 改写该轨迹上已有的身份信息
- **AND** MUST NOT 建立登录会话

### Requirement: 登录态必须绑定发起浏览器

系统 SHALL 在创建登录态时将其绑定到发起浏览器，后续所有读取或修改登录态的接口 MUST 拒绝不匹配浏览器持有的 loginStateId。

#### Scenario: 其他浏览器使用登录态

- **WHEN** 请求携带有效但由其他浏览器发起的 loginStateId
- **THEN** 系统 MUST 拒绝该请求，MUST NOT 返回或修改登录态

### Requirement: OIDC 回调不得直接建立登录会话

OIDC 回调端点 SHALL 只完成协议验证与认证轨迹回填。登录会话 MUST 仍由现有完成认证接口在消费成功轨迹并推进状态机后建立。回调完成页 MUST 拒绝与当前浏览器活动流程不一致的 loginStateId 或 traceId。

#### Scenario: OIDC 回调成功但尚未完成登录

- **WHEN** OIDC 回调验证成功并返回前端
- **THEN** 响应 MUST NOT 下发登录会话 Cookie，MUST NOT 创建登录会话

#### Scenario: 回调完成页拒绝其他流程的标识

- **WHEN** 回调完成页收到的 loginStateId 或 traceId 与当前浏览器保存的活动流程不一致
- **THEN** 系统 MUST 拒绝继续完成登录，MUST NOT 调用完成认证接口，MUST NOT 建立会话

#### Scenario: 完成认证后建立会话

- **WHEN** 前端使用回调得到的 traceId 调用现有完成认证接口
- **THEN** 系统 MUST 消费该轨迹、推进状态机并建立登录会话

### Requirement: Mock OIDC 必须完全移除

系统 MUST 移除 Mock OIDC 认证源、免密回调接口、Mock 前端页面与路由，以及 Mock 专属 API。示例 SP 的 OAuth2 授权码、token 与 userinfo 闭环 MUST 保留。

#### Scenario: 旧 Mock 回调不可访问

- **WHEN** 客户端调用旧 Mock OIDC 回调接口
- **THEN** 系统 MUST 返回 404 或等效不可用结果

#### Scenario: 认证源列表不再包含 Mock OIDC

- **WHEN** 客户端查询第一步认证源列表
- **THEN** 返回项 MUST NOT 包含 Mock OIDC

### Requirement: OIDC 敏感材料不得泄露

系统 MUST NOT 在响应体、错误信息或应用日志中输出授权码、ID Token、access token、client_secret、state、nonce 或 code_verifier。

#### Scenario: 认证失败日志检查

- **WHEN** OIDC 认证因任意原因失败
- **THEN** 应用日志 MUST NOT 包含本次授权码、令牌、client_secret、state、nonce 或 code_verifier
