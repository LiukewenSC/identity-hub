# Design

## Context

当前认证插件分为内联与跳转两类。内联契约 `InlineAuthenticationPlugin.authenticate(AuthRequest, AuthTraceView)` 只承载一次凭据校验，`AuthRequest` 只有 username/password 字段；宿主通过 `begin_first_auth` 创建轨迹，通过 `validate_password` 校验凭据并回填轨迹，最后由 `finish_first_auth` 消费轨迹并建立会话。

邮箱验证码需要“发送验证码”和“校验验证码”两次交互，且发送阶段不能消费轨迹。前端 `LoginPage.vue` 目前把所有 `INLINE` 认证源硬编码路由到 `/password`，新增内联页面必须先解决这个路由假设。用户目录已经提供 `findByEmail`，邮件发送能力当前不存在。See `proposal.md` for motivation.

## Goals / Non-Goals

**Goals:**

- 用渠道无关的验证码插件契约承载邮箱验证码，后续手机验证码、方糖通知验证码复用宿主端点与前端完成流程。
- 保持密码插件、OIDC 插件、登录状态机、轨迹消费、会话建立与 CSRD 流程不变。
- 邮箱验证码具备一次性、有效期、重发冷却、尝试次数限制和敏感材料保护。
- 在没有控制台的情况下，通过种子实例与本地忽略配置完成真实 SMTP 联调。

**Non-Goals:**

- 不实现短信、方糖通知、WebAuthn 等具体渠道。
- 不实现账号自动创建、邮箱变更或账号管理控制台。
- 不实现 SMTP 密钥加密、外部密钥库或邮件模板管理。
- 不改变第二步认证、改密、应用权限与 OAuth2 授权码流程。
- 不把验证码作为第二因素；本次只作为第一步认证源。

## Decisions

### D1: 新增渠道无关的验证码插件契约，不扩展密码契约

在 `authentication-plugin-core` 新增：

```java
public interface VerificationCodeAuthenticationPlugin extends AuthenticationPlugin {

    @Override
    default AuthType authType() {
        return AuthType.INLINE;
    }

    int sendCode(VerificationCodeRequest request, AuthTraceView trace);

    AuthResult verifyCode(VerificationCodeRequest request, AuthTraceView trace);
}
```

`VerificationCodeRequest` 携带当前实例视图、目标地址 `destination` 和可选验证码 `code`；发送阶段 `code` 为 null。`sendCode` 返回本次重发冷却秒数，供前端倒计时。

该接口 **不继承** `InlineAuthenticationPlugin`。`authenticate(AuthRequest)` 没有验证码字段，强行复用只能把 code 塞进 password，破坏密码端点语义；独立接口让 `validate_password` 继续只接受密码插件，邮箱插件走新端点。

备选方案是新增 `AuthRequest.code` 并复用 `validate_password`。该方案不需要新端点，但端点名称、错误语义和前端表单都会被错误复用，因此不采用。

### D2: 宿主新增两个通用验证码端点

路径与现有内联端点保持同一前缀：

```text
POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/send_verification_code
POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/validate_verification_code
```

发送请求：

```json
{ "traceId": "…", "email": "user@example.com" }
```

发送响应：

```json
{ "resendAfterSeconds": 60 }
```

校验请求：

```json
{ "traceId": "…", "email": "user@example.com", "code": "123456" }
```

校验成功复用现有 `AuthResult` 响应结构；校验失败沿用 `ApiResult.error(errorCode, message)`。

`AuthenticationCompletionService` 增加：

- `requestVerificationCode(...)`：校验实例、插件类型与轨迹归属/状态/有效期，调用插件发送，**不消费轨迹**。
- `completeVerificationCode(...)`：校验轨迹，调用插件校验，成功后 `recordAuthenticated` 回填轨迹，并把 `traceId`/`loginStateId` 写回结果。

发送方法不包事务：SMTP 是外部慢操作，持有 SQLite 写事务会放大锁竞争。插件先写挑战行，再发送邮件；发送失败时删除该行并抛出 `EMAIL_SEND_FAILED`。极端情况下进程在“行已写入、邮件未发出”之间崩溃，会留下一个过期后自动失效的挑战行，用户重新发送即可覆盖。

校验方法使用宿主的 `@Transactional`：插件通过同一 `DataSource` 的 `JdbcClient` 消费验证码，随后宿主回填轨迹；任一步失败一起回滚。

### D3: 邮箱插件作为独立 Maven 模块

新增 `authentication-plugin-email-code`，只依赖 `authentication-plugin-core`、`user-directory`、Spring 装配/JDBC 与 Jakarta Mail。插件标识：

```text
authenticationPluginId = system_plugin_email_code
displayName            = Email Login
authType               = INLINE
supportFirstAuth       = true
supportSecondAuth      = false
```

`buildAuthUrl` 返回：

```text
/frontend/login/#/email-code?traceId=…&authenticationPluginInstanceId=…
```

模块内组件：

- `EmailCodePlugin`：实现验证码契约，负责配置解析、账号查询、挑战读写与邮件发送编排。
- `EmailCodePluginConfig`：解析实例 `auth_plugin_attributes`，提供 SMTP 与验证码参数。
- `EmailCodeChallengeRepository`：私有表 `email_code_challenge` 的 JDBC 实现，复用宿主数据源。
- `EmailCodeGenerator`：`SecureRandom` 生成数字验证码。
- `EmailCodeSender`：发送接口；`SmtpEmailCodeSender` 使用 Jakarta Mail 实现。
- `EmailCodePluginAutoConfiguration`：注册 Bean，并在 `initialize(PluginBootstrap)` 中建表、读取轨迹有效期。

`EmailCodeSender` 抽象使单测可以注入假发送器，不需要真实 SMTP；未来手机/方糖渠道也可以按同样方式隔离发送实现。

### D4: 验证码状态与安全参数

私有表：

```text
email_code_challenge
  trace_id      TEXT PRIMARY KEY
  email         TEXT NOT NULL
  code_salt     TEXT NOT NULL
  code_hash     TEXT NOT NULL
  attempts      INTEGER NOT NULL DEFAULT 0
  created_at    INTEGER NOT NULL
  expires_at    INTEGER NOT NULL
  last_sent_at  INTEGER NOT NULL
  consumed_at   INTEGER
  FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
```

默认参数：

| 参数 | 默认值 | 说明 |
|---|---|---|
| `codeLength` | 6 | 数字验证码长度 |
| `codeTtlSeconds` | 300 | 验证码有效期 |
| `resendIntervalSeconds` | 60 | 同一轨迹重发冷却 |
| `maxAttempts` | 5 | 错误尝试上限 |

发送流程：

1. 校验邮箱格式，拒绝 CR/LF。
2. 通过 `UserDirectory.findByEmail` 查询账号；不存在或状态不可用时返回统一成功提示，不写挑战行、不发邮件。
3. 检查同一轨迹的重发冷却；未通过返回 `VERIFICATION_CODE_RESEND_TOO_SOON`。
4. 生成验证码和随机盐，保存 `SHA-256(salt || code)`，重发时覆盖旧行并重置尝试次数。
5. 通过当前实例 SMTP 配置发送；失败删除挑战行并返回 `EMAIL_SEND_FAILED`。

校验流程：

1. 校验邮箱与验证码格式。
2. 查询挑战行；不存在、已消费、邮箱不匹配均按验证码错误处理。
3. 过期返回 `VERIFICATION_CODE_EXPIRED`；尝试次数达到上限返回 `VERIFICATION_CODE_ATTEMPTS_EXCEEDED`。
4. 使用常量时间比较哈希；错误时原子累加尝试次数，达到上限则使挑战失效。
5. 校验本地账号状态；不可用时返回对应账号状态错误，不消费验证码。
6. 原子消费挑战行（`consumed_at IS NULL AND expires_at > now`），返回本地账号身份；重复提交必须失败。

验证码只存哈希，不存明文；日志只记录实例标识与轨迹标识，不记录邮箱、验证码、邮件正文或 SMTP 密码。

### D5: SMTP 配置按实例隔离并由本地文件注入

实例 `auth_plugin_attributes` 结构：

```json
{
  "smtpHost": "smtp.example.com",
  "smtpPort": 587,
  "smtpSsl": false,
  "smtpStarttls": true,
  "smtpUsername": "noreply@example.com",
  "smtpPassword": "app-password",
  "fromAddress": "noreply@example.com",
  "fromName": "Identity Hub",
  "subject": "Identity Hub login code",
  "codeLength": 6,
  "codeTtlSeconds": 300,
  "resendIntervalSeconds": 60,
  "maxAttempts": 5
}
```

同时支持 `465 + SSL` 与 `587 + STARTTLS`。SMTP 连接/读取超时默认 5 秒。发件人地址与 SMTP 用户名允许不同，但都必须是合法邮箱地址。

`data.sql` 只种一个 `email-code` 实例，attributes 初始为 `{}`；`DataInitializer` 在启动后读取 `data/email-code-config.json`，仅当实例 attributes 为空或 `smtpHost` 为空时合并，避免覆盖后续控制台写入的配置。真实密码不进入版本库；`.gitignore` 增加该文件。仓库提供 `data/email-code-config.example.json` 作为模板。

### D6: 前端按插件入口地址路由

`LoginPage.vue` 不再根据 `INLINE` 硬编码 `/password`，而是使用 `begin_first_auth` 返回的 `locationURL` 导航。密码插件已经返回 `/password` 地址，行为保持不变；邮箱插件返回 `/email-code` 地址。这样新增内联插件不需要再改登录页。

新增 `EmailCodeForm.vue` 与 `/email-code` 路由：

- 第一步输入邮箱，调用 `send_verification_code`，成功后进入第二步并启动重发倒计时。
- 第二步输入验证码，调用 `validate_verification_code`；成功后复用 `finish_first_auth` → `fetch_result` → CSRD 流程。
- 使用 `sessionStorage` 中的 traceId 校验当前标签页流程，拒绝串用其他流程的轨迹。
- 失败时显示错误并允许重发或返回认证源列表。

前端构建产物继续输出到 `sso-server/src/main/resources/static/frontend/login`。

### D7: 错误码与账号状态语义

宿主 `ErrorCode` 与插件 `PluginErrorCode` 增加：

```text
VERIFICATION_CODE_INVALID
VERIFICATION_CODE_EXPIRED
VERIFICATION_CODE_ATTEMPTS_EXCEEDED
VERIFICATION_CODE_RESEND_TOO_SOON
EMAIL_SEND_FAILED
INVALID_EMAIL_ADDRESS
```

账号被锁定、未启用或归档时分别返回 `USER_IS_LOCKED`、`USER_IS_NOT_ENABLED`、`USER_IS_ARCHIVED`，与密码插件保持一致。发送阶段对未知邮箱返回统一成功提示，避免账号枚举；校验阶段的错误码用于前端提示，生产化时可进一步统一为通用失败。

`ud_account.email` 目前没有唯一约束，重复邮箱会让 `findByEmail` 的 `optional()` 抛错。设计上增加一个可空的唯一索引 `idx_ud_account_email`，保证邮箱登录的确定性；演示库没有重复邮箱。若已有重复数据，启动失败并提示先清理，不做自动迁移。

### D8: 种子实例与联调账号

`data.sql` 增加：

```text
authentication_plugin_instance_id = email-code
authentication_plugin_id          = system_plugin_email_code
name                              = Email Code Login
enabled                           = 1
display_order                     = 3
auth_plugin_attributes            = '{}'
user_field_mapping                = email
```

联调前用一次性本地 SQL 把测试账号（建议 `user1`）的 email 改为用户提供的真实邮箱。该操作只作用于本地演示库，不写入产品代码，也不要求控制台。

### D9: 测试策略

- 插件单测使用假 `EmailCodeSender`，覆盖发送、重发冷却、过期、错误尝试、超限、重复消费、账号状态与配置非法。
- JDBC 仓储测试使用 SQLite 临时库，覆盖建表、覆盖写入、原子消费与尝试次数累加。
- 宿主集成测试覆盖两个新端点的实例/插件类型校验、发送不消费轨迹、校验成功回填轨迹、重放拒绝与错误码映射。
- 架构测试确保邮箱插件不引用宿主类型，响应与日志不包含 SMTP 密码或验证码。
- 前端执行 `npm run build`，手工回归密码登录仍通过 `locationURL` 进入密码页。
- 真实 SMTP 联调单独执行：启动服务、发送验证码、用户提供邮件中的验证码、完成登录并检查会话与 CSRF。

## Risks / Trade-offs

- [6 位验证码熵较低] → 用尝试次数上限、重发冷却与一次性消费约束在线暴力尝试；生产环境再加按邮箱/IP 的分布式限流。
- [SMTP 密码以 JSON 明文存入 SQLite] → 与现有 OIDC client secret 同级风险；本地文件不提交版本库，生产化时再引入加密或密钥引用。
- [发送阶段非事务] → 避免 SMTP 慢调用长期持有 SQLite 写锁；发送失败删除挑战行，崩溃窗口留下的行会过期并由重发覆盖。
- [未知邮箱返回统一成功提示] → 防止账号枚举，但用户输错邮箱时不会立即看到“未注册”；页面提示“如果该邮箱已注册，验证码将发送”。
- [前端改为按 `locationURL` 路由] → 需要回归密码登录；密码插件入口地址不变，风险可控。
- [新增邮箱唯一索引] → 已有重复邮箱的数据库会启动失败；演示库无重复，生产迁移前需先清理。
- [校验阶段错误码较细] → 可能暴露“该邮箱存在挑战行”；当前面向演示与联调，生产化可统一为通用失败。

## Migration Plan

1. 新增模块与依赖，编译全部模块。
2. 启动时由插件 `initialize` 自动创建 `email_code_challenge`，不需要修改宿主 `schema.sql`。
3. `data.sql` 的 `INSERT OR IGNORE` 在下次启动时补充 `email-code` 种子实例；已有库无需删除。
4. 添加 `.gitignore` 与本地配置模板；联调前填写真实 SMTP 配置。
5. 回滚时移除 `sso-server` 对邮箱插件的依赖并停用/删除种子实例；插件表可保留，不影响密码与 OIDC 登录。
