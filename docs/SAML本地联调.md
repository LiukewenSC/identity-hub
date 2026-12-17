# SAML 本地联调指南

本文说明如何用 **kw-idp-simple（端口 9010）** 作为 IdP，完成 identity-hub（端口 9001）SAML 2.0 SP 发起登录的完整联调。

## 1. 前置条件

- `kw-idp-simple` 已启动：`http://localhost:9010`。
- identity-hub 已构建并启动：`http://localhost:9001`。
- 本地已安装 MySQL 客户端 `mysql`，或准备一个可执行的 mysql 路径。
- IdP 测试账号：`admin / admin123`；identity-hub 本地种子账号 `admin / admin123` 已存在（默认口令，首次登录后请立即修改）。

## 2. 在 kw-idp-simple 创建 SAML 应用

推荐通过 IdP 的 `/clients` API 创建（需要先登录 IdP）：

```json
{
  "clientName": "Identity Hub SAML",
  "ssoType": "saml",
  "clientId": "identity-hub-sp",
  "sub": "username",
  "protocolConfig": {
    "acsUrl": "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
    "nameidFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
    "attributeMappings": [
      { "samlAttr": "displayName", "userAttr": "displayName" }
    ]
  }
}
```

也可以直接写 IdP 的 MySQL 数据库，但需要先停止 IdP 或处理写锁。应用创建后记下主键 `application.id`。

## 3. 获取 IdP 签名证书

```bash
curl "http://localhost:9010/saml/metadata?id=<applicationId>"
```

从返回的元数据中提取：

```xml
<ds:X509Certificate>...</ds:X509Certificate>
```

证书是 IdP 为该应用生成的签名证书，可以公开传输。

## 4. 配置 identity-hub 的 SAML 认证源实例

`sample-data.sql` 在初始化脚本传入 `--include-sample` 时种入一个启用状态的 `saml` 实例，直接使用本地 `kw-idp-simple` 的 `identity-hub-sp` 应用（sample IdP 的 `init.sql` 中 application id=2）和它的公开签名证书。先执行 `./scripts/db-init.sh --include-sample` 或使用 `./scripts/sample-run.sh`，不需要手工执行 SQL。

日常修改优先使用管理端：

1. 启动 identity-hub 后通过管理端登录（种子账号 `admin / admin123`，首次登录后请立即修改默认口令）。
2. 打开 `/frontend/admin/`，选择 `saml` 实例点击“修改”。
3. 按 SAML schema 修改 IdP EntityID、SSO URL、SP EntityID、ACS URL、签名证书、NameID 格式或展示名属性并保存。

字段说明：

- `spEntityId` 必须与 IdP 应用的 `client_id` 一致。
- `acsUrl` 必须与 IdP 应用的 `protocolConfig.acsUrl` 一致。
- `user_field_mapping` 决定 NameID 映射到本地哪个字段；默认实例为 `username`。
- `idpCertificate` 支持原始 Base64 或 PEM。

只有在需要初始化 SQL 或排查管理端问题时，才参考以下等价 SQL：

```sql
UPDATE authentication_plugin_instance
SET auth_plugin_attributes = '{"idpEntityId":"idp-demo3","idpSsoUrl":"http://localhost:9010/saml/sso","spEntityId":"identity-hub-sp","acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback","idpCertificate":"<证书>","nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified","displayNameAttribute":"displayName"}',
    update_time = UNIX_TIMESTAMP() * 1000
WHERE authentication_plugin_instance_id = 'saml';
```

如果 identity-hub 正在运行，直接执行更新即可；下一次 `list_first_authns` 会读到新配置。

## 5. 构建前端

SAML 的浏览器绑定 Cookie 由前端写入：

```bash
cd frontend
npm install
npm run build
```

产物输出到 `host/identity-hub-sso-impl/src/main/resources/static/frontend/login`。如果使用 Vite 开发服务器，直接访问开发地址即可。

## 6. 执行完整联调

### 方式 A：自动脚本

```powershell
powershell -ExecutionPolicy Bypass -File scripts/saml-live-e2e.ps1 `
  -MySqlExe "mysql" `
  -MySqlPort 3306 `
  -MySqlUser root `
  -MySqlPassword root `
  -IdentityHubDatabase identity_hub
```

如果 `mysql` 不在 PATH，把 `-MySqlExe` 改成实际 `mysql.exe` 路径（`sample/config.properties` 的 `mysql.exe` 就是脚本使用的路径）。如果用独立测试库初始化（例如 `identity_hub_sample_test`），把 `-IdentityHubDatabase` 改成对应库名。脚本会从 IdP metadata 取证书并更新 Hub 的 `saml` 实例，再完成完整登录。

脚本会：

1. 登录 kw-idp-simple。
2. 若不存在则创建 `identity-hub-sp` SAML 应用。
3. 从 `/saml/metadata` 提取证书并更新 identity-hub 实例。
4. 发起 identity-hub SAML 登录。
5. 用 `admin/admin123` 登录 IdP，解析 auto-post 表单。
6. 将 `SAMLResponse` POST 回 identity-hub 回调。
7. 完成 `finish_first_auth` 与 `fetch_result`。
8. 输出 `auth_success`、`username`、`user_id`、`trace_status` 与登录态阶段。

如果已经手工配置好实例，可加 `-SkipSetup` 跳过第 2、3 步。

加 `-FreshIdpSession` 可以模拟无痕浏览器首次访问：脚本使用一个全新的 IdP 会话，先经过登录页，再恢复暂存的 SAML 请求并完成回调。

### 方式 B：浏览器手工验证

1. 打开 `http://localhost:9001/frontend/login/`。
2. 选择 **SAML认证源示例**。
3. 在 IdP 登录页输入 `admin / admin123`。
4. 浏览器自动 POST 回 identity-hub 回调，并跳转到回调完成页。
5. 确认进入 `LOGIN_COMPLETE`，最终回到 SP 或成功页。

## 7. 证书轮换

IdP 重新生成证书后：

1. 重新访问 `/saml/metadata?id=<applicationId>` 获取新证书。
2. 优先在 identity-hub 管理端修改 `saml` 实例的 `idpCertificate` 并保存；也可以运行 `scripts/saml-live-e2e.ps1` 自动同步。
3. 如果希望全新数据库仍带最新证书，同时更新 `sample/sample-data.sql` 与 `sample/idpdemo/init.sql` 中的证书。
4. 重新发起认证。旧证书签名的断言会被拒绝。

## 8. 常见问题

- **回调报 `INVALID_PROTOCOL_STATE`**：`saml_relay_state` Cookie 缺失、与 RelayState 不一致，或协议上下文已过期/已消费。确认前端已重新构建，且同一浏览器完成流程。
- **回调报 `AUTHENTICATION_FAILED`**：可能是签名、Issuer、Audience、Recipient、Destination、InResponseTo 或断言时间窗口校验失败。检查 IdP 应用 ACS、SP EntityID 与实例配置是否一致。
- **认证源列表没有 SAML**：确认 `authentication_plugin_instance` 中 `authentication_plugin_id=system_plugin_saml`、`enabled=1`，且 starter 已装配 SAML 插件依赖。
- **跨站部署 Cookie 不发送**：生产环境 SP 与 IdP 不同站时，前端会使用 `SameSite=None; Secure`；必须使用 HTTPS，并确保浏览器允许第三方 Cookie。
- **IdP 返回登录页而不是 SAMLResponse**：脚本的 IdP 会话无效，重新登录 `admin/admin123`。

## 9. 安全说明

- 插件只信任实例配置中的 IdP 证书，不信任断言内 KeyInfo。
- SAMLResponse 解析禁用 DOCTYPE、外部实体和外部 DTD。
- 认证轨迹由宿主独占核验与回填；插件只消费自己的 scoped cache 协议上下文。
- 日志与错误响应不输出 SAMLResponse、RelayState、NameID 或证书内容。
