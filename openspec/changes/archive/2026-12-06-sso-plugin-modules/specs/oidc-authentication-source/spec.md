# Spec Delta

## MODIFIED Requirements

### Requirement: 跳转型认证源必须通过统一扩展点接入

系统 SHALL 支持 `REDIRECT` 类型的认证源，认证主流程 MUST NOT 包含 OIDC 或 SAML 的协议分支。新增跳转型认证方式时，MUST NOT 要求修改登录状态机、会话建立或结果获取流程。通用回调入口 MUST 按 `enterpriseAuthId` 加载认证源实例并分发给对应跳转插件，MUST 支持 GET 与 POST 回调，且 MUST 将所选实例配置交给插件。回调 MUST 分两阶段执行：先由插件从回调材料解析认证轨迹标识，宿主完成轨迹校验后再将轨迹视图交给插件求值协议。

#### Scenario: 选择 OIDC 认证源后跳转外部授权地址

- **WHEN** 用户在登录页选择 OIDC 认证源并调用发起认证接口
- **THEN** 系统 MUST 返回可跳转的外部授权地址，前端 MUST 跳转该地址而非进入密码表单

#### Scenario: 未来注册 SAML 认证源不改变主流程接口

- **WHEN** 系统注册一个返回 SAML 授权地址的 `REDIRECT` 认证源
- **THEN** 登录页、发起认证、完成认证、建立会话和获取结果的接口序列 MUST 与 OIDC 登录保持一致

#### Scenario: 同一插件多个实例的回调被正确分发

- **WHEN** 两个 OIDC 实例分别收到各自 IdP 的回调
- **THEN** 系统 MUST 根据回调路径中的 `enterpriseAuthId` 加载对应实例
- **AND** MUST 使用该实例的插件配置完成回调校验

#### Scenario: 回调轨迹校验先于协议求值

- **WHEN** OIDC 回调解析出的轨迹不存在、已过期、已消费或所属实例与请求路径不一致
- **THEN** 系统 MUST 拒绝该回调并返回轨迹失效或认证失败
- **AND** MUST NOT 使用该回调的授权码向 IdP 交换令牌

### Requirement: OIDC 协议上下文必须绑定认证轨迹且一次性使用

系统 SHALL 将 `state`、`nonce` 和 code_verifier 与对应认证轨迹绑定，MUST 设置有效期，MUST 保证同一 state 只能成功完成一次回调，且 MUST 将 state 绑定到发起认证的浏览器。协议上下文 MUST 由 OIDC 插件的私有状态存储管理，宿主 MUST NOT 解释其内容。回调的轨迹解析阶段 MUST 只读取上下文，MUST NOT 消费。

#### Scenario: 首次回调成功消费协议上下文

- **WHEN** OIDC 回调通过全部校验
- **THEN** 系统 MUST 将该 state 对应的协议上下文置为已消费或删除，后续重放 MUST 被拒绝

#### Scenario: 回调来自不同浏览器

- **WHEN** OIDC 回调携带的 state 与发起认证的浏览器绑定值不一致
- **THEN** 系统 MUST 拒绝认证，MUST NOT 回填成功身份，MUST NOT 建立会话

#### Scenario: 协议上下文过期

- **WHEN** 回调到达时 state 对应的认证轨迹或协议上下文已过期
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立登录会话

#### Scenario: 解析阶段保留上下文

- **WHEN** 插件在轨迹解析阶段成功用 state 定位到协议上下文
- **THEN** 该上下文 MUST 仍可被后续协议求值阶段消费
- **AND** 解析阶段 MUST NOT 删除或标记该上下文

#### Scenario: 宿主提交失败时上下文消费一并回滚

- **WHEN** 协议上下文已被消费而宿主随后的轨迹回填失败
- **THEN** 系统 MUST NOT 留下上下文已消费但轨迹未认证成功的结果
- **AND** 本次认证 MUST 可重新发起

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
