# Spec Delta

## MODIFIED Requirements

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
