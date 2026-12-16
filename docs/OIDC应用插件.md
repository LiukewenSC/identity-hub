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
  "redirectUris": ["http://localhost:8081/login/oauth2/code/identity-hub-oidc"],
  "scopes": ["openid", "profile", "email"],
  "signInUrl": "http://localhost:8081/oauth2/authorization/identity-hub-oidc"
}
```

宿主只把 `application_plugin_instance_key` 当作不透明标识做等值查找；OIDC 插件负责把它当作 `client_id`，并校验 `redirect_uri`、`openid` scope、`nonce` 与客户端密钥。

`signInUrl` 是可选的 SP 登录入口登记值，只用于用户门户启动跳转：门户磁贴点击后由门户启动端点整页跳转到该地址，由 SP 自己发起授权（state/nonce/PKCE 归 SP），再经本插件授权入口完成登录。OAuth2 应用的 `signInUrl` 语义相同。留空或填写非法值时门户不提供跳转该应用的入口，但不影响 SP 发起的授权、token 与 userinfo 流程。门户不会代拟 OIDC/OAuth2 授权请求。

## 联调 login-boot-sample

1. 启动 identity-hub（示例端口 9001，先启动，sample 启动期会拉 discovery）：

   ```bash
   java -jar identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar
   ```

2. 确认 discovery 可访问：

   ```bash
   curl http://localhost:9001/.well-known/openid-configuration
   ```

3. 启动 `C:\Users\kewen\Projects\kewen-framework\sample\login-boot-sample`。其 `demo-oidc` 的 `issuer-uri` 应配置为 `http://localhost:9001`，回调地址应登记为：

   ```text
   http://localhost:8081/login/oauth2/code/demo-oidc
   ```

4. 打开 `http://localhost:8081/login.html`，点击 OIDC 登录入口，使用 identity-hub 种子管理员 `admin`（口令为 `db-init.sh` 初始化时打印的一次性口令）完成登录。sample 会用 discovery 拉取端点、用 JWKS 验签 `id_token`、校验 `nonce`，再通过 userinfo 把 `preferred_username=admin` 映射到本地示例用户。
5. 验证 sample 当前用户：

   ```bash
   curl http://localhost:8081/api/me --cookie cookie.txt
   ```

   返回 `username=admin` 即闭环成功。已登录用户再次从 sample 发起 OIDC 登录时，identity-hub 会复用登录会话并直接签发授权码，不再要求输入密码。

## 签名密钥与轮转

`id_token` 使用 RS256 签名。插件维护一个全局 OIDC 签名密钥集，通过宿主 `ApplicationPluginStateService` 写入中央 `plugin_state` 表：`plugin_id='oidc'`、`state_scope='global'`、`state_key='oidc-id-token-signing'`。密钥集支持 `NEXT`、`ACTIVE`、`RETIRED`、`DISABLED` 和 `DESTROYED` 状态；同一时间只有 `ACTIVE` 密钥签发 `id_token`，`ACTIVE + NEXT + RETIRED` 公钥同时发布到 JWKS。`kid` 使用 RFC 7638 thumbprint；重启和多实例复用同一密钥集。插件不直接访问数据库。

轮转步骤（管理端“设置 → 密钥管理”）：

1. 点击“轮转”生成 `NEXT` 密钥，公钥立即出现在 JWKS；此时新 `id_token` 仍由原 `ACTIVE` 密钥签发。
2. 确认 OIDC 客户端能刷新 JWKS 后，点击“激活”；新 `id_token` 使用新 `kid`，原 `ACTIVE` 转为 `RETIRED`。
3. 旧 `id_token` 在有效期内仍可用 JWKS 中的 `RETIRED` 公钥验签。
4. 宽限期结束后点击“停用”，旧公钥从 JWKS 移除；需要彻底删除私钥时再点击“销毁”。

紧急轮转：在密钥管理页选择“紧急轮转”并填写原因。系统优先使用已有 `NEXT`，否则生成新密钥，立即激活并停用旧 `ACTIVE`，旧公钥立即从 JWKS 移除。已签发的 `id_token` 在到期前仍可能被已缓存 JWKS 的客户端接受；管理端不会声称追溯撤销。

当前仍是单 `ACTIVE` 签名密钥、多把公钥同时发布用于验签。生产环境建议把私钥放入受控 keystore/HSM；当前 `plugin_state` 持久化方案用于本地与演示环境。回滚前必须备份 `plugin_state` 中的 OIDC 密钥行，旧代码不认识新的 key set 格式。旧单密钥 `plugin_state` 格式不再兼容；本地开发库需删除对应行或重建数据库。


## 说明与限制

- 当前不实现 refresh token、RP-Initiated Logout、动态客户端注册与强制 PKCE。
- 授权码、`nonce`、access token 保存在应用插件 scoped cache；授权码用 `getAndDelete` 一次性消费，不依赖数据库事务。
- 敏感材料（授权码、令牌、`client_secret`、`nonce`、`state`）不得进入应用日志或错误响应。

