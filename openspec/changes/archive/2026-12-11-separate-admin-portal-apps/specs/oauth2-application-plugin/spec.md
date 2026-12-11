# Spec Delta

## MODIFIED Requirements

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
