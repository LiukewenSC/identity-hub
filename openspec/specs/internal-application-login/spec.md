# internal-application-login Specification

## Purpose

定义管理端与用户端作为内部系统应用经标准 OIDC 授权码流程登录的行为，使两端在登录后定位到具体登录人，并与 IdP 会话相互独立。

## Requirements

### Requirement: 内部系统应用必须经 OIDC 授权码流程登录


管理端与用户端 MUST 各注册为一个启用的 OIDC 应用实例。两端在无端内会话时 MUST 发起标准授权码请求（`response_type=code`、`scope` 包含 `openid`、携带 `nonce` 与 `state`、回调地址为登记值），MUST NOT 以账号口令直连或静态令牌等方式建立端内会话。对应应用实例要求第二步认证且当前登录会话尚未完成第二步时，快速回跳 MUST 在第二步认证完成后发生，完成前 MUST NOT 回跳或建立端内会话。

#### Scenario: 未登录进入管理端

- **WHEN** 用户在没有管理端会话时打开管理端
- **THEN** 系统 MUST 发起管理端应用的 OIDC 授权请求进入登录流程
- **AND** 系统 MUST NOT 显示管理端业务页面或业务数据

#### Scenario: 已有 IdP 会话快速回跳

- **WHEN** 用户已持有有效的 IdP 登录会话并再次进入管理端或用户端
- **THEN** 系统 MUST 直接经授权端点回跳并完成端内会话建立
- **AND** MUST NOT 重新要求选择认证源认证

#### Scenario: 要求第二步时已有会话须先补第二步

- **WHEN** 用户已持有有效的 IdP 登录会话并再次进入已要求第二步认证的管理端或用户端，且该会话尚未完成第二步认证
- **THEN** 系统 MUST 先要求用户完成第二步认证
- **AND** 完成第二步认证前 MUST NOT 经授权端点回跳或建立端内会话
### Requirement: 回调换码必须完成标准校验后才建立会话


两端后端 MUST 以客户端凭据在 token 端点交换授权码，并校验 `id_token` 签名、`iss`、`aud`、有效期与 `nonce`，且 MUST 比对回调 `state` 与发起时保存的值。任一校验失败 MUST 拒绝登录且 MUST NOT 建立端内会话。响应与日志 MUST NOT 包含授权码、令牌或客户端密钥。

#### Scenario: 换码成功建立会话

- **WHEN** 回调携带的授权码与 `state` 有效且换取的 `id_token` 全部校验通过
- **THEN** 系统 MUST 以 `id_token` 的用户身份建立对应端的登录会话
- **AND** 后续端内请求 MUST 能识别该操作人为当前登录用户

#### Scenario: 状态参数不匹配

- **WHEN** 回调返回的 `state` 与发起登录时保存的值不一致
- **THEN** 系统 MUST 拒绝本次回调
- **AND** 系统 MUST NOT 建立端内会话
### Requirement: 登录前页面必须在登录后恢复


系统 MUST 在发起授权前保存用户进入登录流程前的页面地址（登录前页面），登录成功后 MUST 恢复到该地址；无法取得登录前页面时 MUST 进入该端默认首页。保存值 MUST 只在登录完成后消费一次。

#### Scenario: 深链登录后恢复原页面

- **WHEN** 用户打开管理端带查询状态的深链地址且未登录
- **THEN** 登录成功后系统 MUST 回到该深链地址并还原其页面状态

#### Scenario: 无深链时进入默认首页

- **WHEN** 用户从管理端根地址进入并完成登录
- **THEN** 系统 MUST 进入管理端默认落地页
### Requirement: 登录页无授权上下文时不得创建登录态


登录页 MUST 只服务于经应用授权端点进入且携带登录态的登录流程。无授权上下文直接打开登录页 MUST 被拒绝并提示从应用进入，MUST NOT 创建登录态、MUST NOT 回退到默认应用或其他应用。

#### Scenario: 直接打开登录页

- **WHEN** 用户在没有授权上下文时直接打开登录页地址
- **THEN** 系统 MUST 显示不可直接登录的提示
- **AND** 系统 MUST NOT 创建登录态或展示认证源列表
### Requirement: 认证源放行范围本期为全部已启用认证源


登录态所属应用为管理端或用户端时，登录页 MUST 列出全部已启用且支持第一步认证的认证源，MUST NOT 按应用过滤。过滤逻辑 MUST 保留按应用收窄的扩展点，后续绑定落地后未绑定的认证源 MUST 不再出现。

#### Scenario: 两个内部应用的认证源列表相同

- **WHEN** 用户分别经管理端与用户端授权进入登录页
- **THEN** 两次展示的认证源列表 MUST 均为全部已启用认证源
- **AND** 列表顺序 MUST 与认证源展示排序一致
### Requirement: 端内会话独立于 IdP 会话且登出终止 IdP 会话


管理端会话与用户端会话 MUST 相互独立，分别以不同的会话凭据持有。任一端登出 MUST 撤销本端会话并清除其 Cookie，并 MUST 经标准 RP-initiated 登出流程终止 IdP 登录会话并清除其 Cookie：登出请求 MUST 携带该端在换码后仅暂存于服务端的 `id_token` 作为 hint、MUST 使用已登记的登出回跳地址（根路径），浏览器整页经 OP 登出端点后回落根路径；hint 不可用时 MUST 仍经 OP 确认流程完成终止。任一端登出 MUST NOT 自动重新发起 OIDC 登录，另一端会话不受影响。

#### Scenario: 管理端登出不影响用户端

- **WHEN** 用户在管理端执行登出
- **THEN** 管理端页面 MUST 不再可访问
- **AND** IdP 会话 MUST 已终止，再次进入管理端 MUST 重新认证
- **AND** 用户端会话 MUST 保持有效

#### Scenario: 登出经 OP 标准流程回落根路径且不自动登录

- **WHEN** 用户在任一端执行登出且该端服务端会话持有换码得到的 `id_token`
- **THEN** 浏览器 MUST 整页经 OP 登出端点终止 IdP 会话
- **AND** 最终 MUST 落地根路径且 MUST NOT 自动重新发起 OIDC 登录

#### Scenario: 无 hint 的存量会话登出经确认完成

- **WHEN** 用户登出时该端服务端会话没有暂存的 `id_token`（如功能上线前建立的会话）
- **THEN** 系统 MUST 仍能经 OP 确认流程终止 IdP 登录会话
- **AND** MUST NOT 因 hint 缺失保留 IdP 会话
### Requirement: 内部系统应用实例不得被停用或删除


管理端与用户端的系统应用实例 MUST NOT 被停用或删除，管理面 MUST 对其停用与删除操作拒绝执行，以保证两端登录入口始终可用。普通应用实例的启停与删除行为不受影响。

#### Scenario: 停用系统应用被拒绝

- **WHEN** 管理员试图停用管理端系统应用实例
- **THEN** 系统 MUST 拒绝该操作
- **AND** 该实例 MUST 保持启用且可继续发起登录

#### Scenario: 删除系统应用被拒绝

- **WHEN** 管理员试图删除用户端系统应用实例
- **THEN** 系统 MUST 拒绝该操作
- **AND** 重启后该实例 MUST 仍然存在
### Requirement: 管理端准入必须持有内置系统管理员角色

管理端应用（`identity-hub-admin`）的授权签发 MUST 在签发凭据之前判定当前用户是否持有内置权限系统（按 `builtin=1` 解析）中管理端准入角色集合内的任一角色：该集合由管理端应用的 `ROLE` 型准入行定义，种子默认包含系统管理员（`platform-admin`）、人力资源管理员（`hr-admin`）、审计管理员（`audit-admin`）、插件管理员（`plugin-admin`）与权限系统管理员（`permission-admin`）五个内置角色。用户 MUST 存在、已启用、未锁定、未归档且在内置系统持有集合内角色。未持有集合内任一角色的用户 MUST 被拒绝，MUST NOT 签发管理端授权码，MUST NOT 因其能进入用户端或任何普通应用而放行。用户端应用（`identity-hub-portal`）MUST NOT 应用该判定，仍只要求已完成登录。判定通过的后续行为（回跳、换码、端内会话建立）MUST 保持不变。

#### Scenario: 系统管理员可进入管理端

- **WHEN** 持有内置系统管理员角色的用户经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端

#### Scenario: 准入角色集合内的其他角色可进入管理端

- **WHEN** 用户持有集合内非 platform-admin 的角色（且该行仍在集合内）并经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端

#### Scenario: 分工角色持有者可进入管理端

- **WHEN** 用户在初始化后被分配 `hr-admin` 角色并经管理端授权端点完成登录
- **THEN** 系统 MUST 签发授权码并允许其进入管理端
- **AND** 其可见菜单与可调用接口 MUST 仅为该角色授权范围

#### Scenario: 普通已认证用户进入管理端被拒

- **WHEN** 未持有集合内任一角色的已认证用户经管理端授权端点尝试进入管理端
- **THEN** 系统 MUST 拒绝签发并返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 建立管理端会话

#### Scenario: 普通用户仍可进入用户端

- **WHEN** 同一普通已认证用户经用户端授权端点进入用户端
- **THEN** 系统 MUST 允许其进入门户
- **AND** MUST NOT 因缺少管理员角色拒绝
