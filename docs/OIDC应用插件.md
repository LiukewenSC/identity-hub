# OIDC 应用插件

`application-plugin-oidc` 让 identity-hub 作为标准 OIDC Provider 被外部 SP 接入。它在 `application-plugin-oauth2` 的授权码与 token 支持之上，增加 OIDC discovery、JWKS、`id_token`、`nonce` 透传与 userinfo。

## 模块与端点

| 能力 | 路径 | 说明 |
| --- | --- | --- |
| Discovery | `GET /.well-known/openid-configuration` | 发布 issuer、授权/token/JWKS/userinfo 端点 |
| 授权入口 | `GET/POST /application/oidc/authorize` | 主模块通用应用授权入口，由插件解析 OIDC 参数 |
| Token | `POST /application/oidc/token` | `authorization_code`，支持 `client_secret_basic` / `client_secret_post` |
| Userinfo | `GET /application/oidc/userinfo` | Bearer access token，返回 `sub`、`preferred_username`、`name`、`email`、`phone_number` |
| JWKS | `GET /application/oidc/jwks` | 只发布 RS256 签名公钥 |

Discovery 的 `issuer` 从当前请求 base URL 派生，例如 `http://localhost:9001`。`id_token` 使用 RS256，包含 `iss`、`sub`、`aud`、`exp`、`iat`、`nonce`，并可选带 `preferred_username`。

## 应用配置

OIDC 应用登记在 `application_plugin_instance` 表：

```text
application_plugin_instance_id  = identity-hub-oidc-demo
application_plugin_id           = oidc
application_plugin_instance_key = identity-hub-oidc-demo
application_plugin_attributes =
{
  "clientSecret": "identity-hub-oidc-secret",
  "redirectUris": ["http://localhost:8080/login/oauth2/code/identity-hub-oidc"],
  "scopes": ["openid", "profile", "email"]
}
```

宿主只把 `application_plugin_instance_key` 当作不透明标识做等值查找；OIDC 插件负责把它当作 `client_id`，并校验 `redirect_uri`、`openid` scope、`nonce` 与客户端密钥。

## 联调 login-boot-sample

1. 启动 identity-hub（示例端口 9001，先启动，sample 启动期会拉 discovery）：

   ```bash
   java -jar sso-server/target/sso-server-0.0.1-SNAPSHOT.jar
   ```

2. 确认 discovery 可访问：

   ```bash
   curl http://localhost:9001/.well-known/openid-configuration
   ```

3. 启动 `C:\Users\kewen\Projects\kewen-framework\sample\login-boot-sample`。其 `demo-oidc` 的 `issuer-uri` 应配置为 `http://localhost:9001`，回调地址应登记为：

   ```text
   http://localhost:8080/login/oauth2/code/demo-oidc
   ```

4. 打开 `http://localhost:8080/login.html`，点击 OIDC 登录入口，使用 identity-hub 的 `admin / admin123` 完成登录。sample 会用 discovery 拉取端点、用 JWKS 验签 `id_token`、校验 `nonce`，再通过 userinfo 把 `preferred_username=admin` 映射到本地示例用户。
5. 验证 sample 当前用户：

   ```bash
   curl http://localhost:8080/api/me --cookie cookie.txt
   ```

   返回 `username=admin` 即闭环成功。已登录用户再次从 sample 发起 OIDC 登录时，identity-hub 会复用登录会话并直接签发授权码，不再要求输入密码。

## 签名密钥与轮换

`id_token` 使用 RS256 签名。插件首次启动生成 RSA 2048 密钥，通过宿主状态存储写入中央 `plugin_state` 表：`plugin_id='oidc'`、`state_scope='global'`、`state_key='oidc-id-token-signing'`。`kid` 使用 RFC 7638 JWK thumbprint；重启和多实例复用同一密钥与 JWKS。插件不直接访问数据库。

轮换步骤：

1. 停止 identity-hub。
2. 删除 `plugin_state` 中的 OIDC 签名密钥行：

   ```sql
   DELETE FROM plugin_state
   WHERE plugin_id = 'oidc'
     AND state_scope = 'global'
     AND state_key = 'oidc-id-token-signing';
   ```

3. 启动 identity-hub，确认 JWKS 中的 `kid` 与公钥已变化。
4. 让 OIDC 客户端重新拉取 JWKS。

当前是单密钥硬切换；多密钥 JWKS 重叠轮换属于后续增强。生产环境建议把私钥放入受控 keystore/HSM；当前 `plugin_state` 持久化方案用于本地与演示环境。

## 说明与限制

- 当前不实现 refresh token、RP-Initiated Logout、动态客户端注册与强制 PKCE。
- 授权码、`nonce`、access token 保存在应用插件 scoped cache；授权码用 `getAndDelete` 一次性消费，不依赖数据库事务。
- 敏感材料（授权码、令牌、`client_secret`、`nonce`、`state`）不得进入应用日志或错误响应。
