# Spec Delta

## MODIFIED Requirements

### Requirement: OIDC 应用必须能与真实 SP 完成登录

系统 SHALL 在管理员已创建与 `login-boot-sample` 配置匹配（客户端标识、凭据与回调地址）的 OIDC 应用实例时，能作为 OIDC Provider 与该 sample 完成真实登录。identity-hub MUST 在 `http://localhost:9001` 提供 discovery 与 OIDC 端点；sample MUST 使用该 issuer 与登记的回调地址完成启动、授权、token、`id_token` 验证、userinfo 与本地用户映射。本系统不再以种子提供 sample 应用实例，演示应用种子已删除。

#### Scenario: sample 完成 OIDC 登录

- **WHEN** identity-hub 已启动且已登记与 sample 匹配的应用实例，sample 使用 `http://localhost:9001` 作为 issuer 启动并访问 OIDC 登录入口
- **THEN** sample MUST 能拉取 discovery 并跳转到 identity-hub 登录页
- **AND** 使用 `admin / admin123` 完成登录后 MUST 回到 sample 并建立本地会话
- **AND** sample 的 `/api/me` MUST 返回 `admin`

#### Scenario: 已登录用户再次进入 OIDC 应用

- **WHEN** identity-hub 已有有效登录会话，用户再次从 sample 发起 OIDC 登录
- **THEN** 系统 MUST 复用会话并直接签发授权码
- **AND** sample MUST 无需再次输入密码即可完成登录
