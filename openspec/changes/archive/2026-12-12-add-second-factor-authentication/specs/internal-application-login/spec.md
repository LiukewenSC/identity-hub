# Spec Delta

## MODIFIED Requirements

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
