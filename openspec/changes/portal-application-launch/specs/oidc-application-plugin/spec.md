# Spec Delta

## ADDED Requirements

### Requirement: OIDC 实例配置必须支持登记门户启动目标

每个 OIDC 应用实例 MAY 在插件私有配置中登记可选的 SP 登录入口地址 `signInUrl`，并 MUST 在管理面以该字段展示与编辑。登记值 MUST 为绝对 http/https 地址；门户启动只能跳转到登记值原值，MUST NOT 由门户或宿主代拟 OIDC 授权参数。

#### Scenario: 已登记合法登录入口可门户启动

- **WHEN** OIDC 实例登记了合法的 `signInUrl` 且用户从门户点击该应用
- **THEN** 系统 MUST 把浏览器整页跳转到登记的 `signInUrl`
- **AND** SP 随后发起的授权请求 MUST 携带 SP 自行生成的 `state` 与 `nonce`

#### Scenario: 未登记登录入口时门户不可启动但不影响既有流程

- **WHEN** OIDC 实例未登记 `signInUrl`
- **THEN** 门户 MUST NOT 为该应用提供可用跳转
- **AND** SP 发起的授权、token 兑换与 userinfo 流程 MUST 保持可用

#### Scenario: 非法登录入口不影响既有流程且不回显配置

- **WHEN** OIDC 实例的 `signInUrl` 为空值以外的非法值（如相对地址、非 http/https 协议或无法解析）
- **THEN** 门户 MUST NOT 跳转到该值
- **AND** SP 发起的既有流程 MUST 保持可用
- **AND** 错误响应与日志 MUST NOT 回显 `signInUrl` 或其他配置原文
