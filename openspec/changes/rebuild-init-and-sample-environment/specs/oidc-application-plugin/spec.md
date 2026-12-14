# Spec Delta

## MODIFIED Requirements

### Requirement: OIDC 应用必须能与真实 SP 完成登录

系统 SHALL 在管理员已创建或由 sample 初始化数据提供与 `login-boot-sample` 配置匹配（客户端标识、凭据与回调地址）的 OIDC 应用实例时，能作为 OIDC Provider 与该 sample 完成真实登录。identity-hub MUST 在 `http://localhost:9001` 提供 discovery 与 OIDC 端点；sample MUST 使用该 issuer 与登记的回调地址完成启动、授权、token、`id_token` 验证、userinfo 与本地用户映射。基础 `data.sql` MUST NOT 提供演示 OIDC 应用；sample 初始化数据 MAY 提供匹配实例，且 MUST 只在显式启用 sample 环境时写入。

#### Scenario: sample 完成 OIDC 登录

- **WHEN** identity-hub 已启动且已登记与 sample 匹配的应用实例，sample 使用 `http://localhost:9001` 作为 issuer 启动并访问 OIDC 登录入口
- **THEN** sample MUST 能拉取 discovery 并跳转到 identity-hub 登录页
- **AND** 使用 `admin / admin123` 完成登录后 MUST 回到 sample 并建立本地会话
- **AND** sample 的 `/api/me` MUST 返回 `admin`

#### Scenario: 已登录用户再次进入 OIDC 应用

- **WHEN** identity-hub 已有有效登录会话，用户再次从 sample 发起 OIDC 登录
- **THEN** 系统 MUST 复用会话并直接签发授权码
- **AND** sample MUST 无需再次输入密码即可完成登录

#### Scenario: 基础种子不含演示 OIDC 应用

- **WHEN** 操作者只执行基础初始化
- **THEN** `application_plugin_instance` MUST NOT 包含与 `login-boot-sample` 匹配的演示 OIDC 应用
- **AND** 管理员 MAY 通过管理端手工创建

#### Scenario: sample 种子提供匹配实例

- **WHEN** 操作者执行 sample 初始化
- **THEN** MUST 写入客户端标识、凭据与回调地址均与 `login-boot-sample` 配置一致的 OIDC 应用实例
- **AND** 应用准入 MUST 允许 sample 演示用户完成登录
