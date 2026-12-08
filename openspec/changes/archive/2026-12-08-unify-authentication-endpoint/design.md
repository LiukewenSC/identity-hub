# Design

## Context

改造前 `AuthenticateController` 有两个最终提交端点：

- `validate_password`：只接受 `InlineAuthenticationPlugin`，构造 `AuthRequest`，调用 `completeInline`。
- `validate_verification_code`：只接受 `VerificationCodeAuthenticationPlugin`，构造 `VerificationCodeRequest`，调用 `completeVerificationCode`。

两者都在宿主侧完成轨迹核验、插件调用、成功回填和响应封装，差异只在凭据形状和插件类型。验证码的发送阶段有独立副作用与限流，必须保留独立端点。

见 `proposal.md` 了解动机，见 `specs/authentication-plugin-spi/spec.md` 了解行为契约。

## Goals / Non-Goals

**Goals:**

- 提供一个统一的最终凭据提交端点，客户端不再按端点名称区分密码与验证码。
- 宿主按插件类型分发，避免客户端声明类型驱动认证路径。
- 引入统一的 `CredentialAuthenticationPlugin` SPI；现有 `InlineAuthenticationPlugin` 与 `VerificationCodeAuthenticationPlugin` 通过默认方法适配，业务实现不需要重写。
- 删除旧 `validate_password` / `validate_verification_code` 端点及对应旧 DTO、完成方法与测试；开发阶段不保留兼容别名。
- 前端密码与验证码表单改用统一端点，发送验证码、`finish_first_auth`、`fetch_result`、CSRD 不变。

**Non-Goals:**

- 不合并发送验证码端点。
- 不引入 TOTP、Passkey、WebAuthn 等新凭据类型。
- 不把 `AuthRequest` 扩展为通用 credential map；改用独立的 `AuthCredentialRequest`。
- 不保留旧端点兼容别名。
- 不改数据库、登录状态机、轨迹消费或会话建立。

## Decisions

### D1: 引入统一凭据认证 SPI，差异下沉到插件

新增 `CredentialAuthenticationPlugin`，定义 `authenticate(AuthCredentialRequest, AuthTraceView)`。`InlineAuthenticationPlugin` 与 `VerificationCodeAuthenticationPlugin` 继承它，并用默认方法把通用凭据转换为现有 `AuthRequest` / `VerificationCodeRequest`，再调用原业务方法。现有 Password/Email/SMS 插件不需要改业务代码。

宿主认证端点只判断插件是否实现 `CredentialAuthenticationPlugin`，然后调用 `completeCredential`；不再出现 password/verification_code 分支。

理由：新增凭据型插件（TOTP、Passkey、推送确认）只需要实现统一 `authenticate`，不需要修改 controller、service 或前端 API。差异化留在插件内。

备选方案：保留原来的 `instanceof` 分发。实现简单，但每新增一种凭据类型都要改宿主和测试，不满足插件化目标。

### D2: 请求体使用嵌套的带类型 credential

```json
{
  "traceId": "trace-1",
  "credential": {
    "type": "password",
    "values": {
      "username": "admin",
      "password": "admin123"
    }
  }
}
```

```json
{
  "traceId": "trace-1",
  "credential": {
    "type": "verification_code",
    "values": {
      "destination": "13900000003",
      "code": "123456"
    }
  }
}
```

- `traceId` 放在顶层；当前主线的 `AuthRequest` 已不携带 `clientId`，统一端点也不再引入该字段。
- `credential` 由 `type` 和 `values` 组成；宿主只透传，字段含义与必填校验由插件解释。
- 新增 `AuthenticateRequest` 与 `Credential` DTO；`Credential` 只含 `type` 与 `Map<String, String> values`，宿主不写死 username/password/destination/code 等协议字段。
- 不采用 Jackson 多态子类型：凭据形状由插件解释，宿主不需要为每种凭据建立子类型。

备选方案：把所有字段平铺到请求体。实现更短，但宿主必须知道每种凭据的字段名，无法满足“新增插件不改宿主”的目标，不采用。

### D3: 宿主只做统一调用，插件负责凭据语义

控制器只做一次通用判断：

```text
plugin instanceof CredentialAuthenticationPlugin
  -> completionService.completeCredential(plugin, auth, traceId, credential)
其他
  -> PLUGIN_TYPE_MISMATCH
```

插件默认实现负责把通用凭据转换为原有请求：

```text
InlineAuthenticationPlugin
  -> requireType(password)
  -> requiredValue(username/password)
  -> new AuthRequest(...) -> authenticate(AuthRequest, trace)

VerificationCodeAuthenticationPlugin
  -> requireType(verification_code)
  -> requiredValue(destination/code)
  -> new VerificationCodeRequest(...) -> verifyCode(...)
```

- 凭据类型或必填字段不匹配时，由插件抛 `AuthenticationPluginException(INVALID_CREDENTIAL)`；宿主统一映射为 400，不参与渠道语义。
- 新增凭据类型时，宿主 controller/service 不需要新增分支；实现新的 `CredentialAuthenticationPlugin` 即可。
- `send_verification_code` 仍是验证码渠道的独立发送端点，不属于统一最终提交路径。

### D4: 直接删除旧端点与旧完成路径

删除 `validate_password` 与 `validate_verification_code` 端点，同时删除：

- `ValidatePasswordRequest` / `ValidateVerificationCodeRequest` DTO；
- `AuthenticationCompletionService.completeInline` / `completeVerificationCode`；
- 旧端点兼容测试与旧文档引用。

理由：项目处于开发阶段，没有外部兼容包袱。保留两套端点会让“新增凭据插件”仍然存在第二条宿主分支路径，与插件化目标冲突。统一端点已经由前端使用，直接删除可以彻底消除旧路径。

### D5: `INVALID_CREDENTIAL` 由插件表达，宿主统一映射

在 `PluginErrorCode` 与宿主 `ErrorCode` 同时增加：

```text
INVALID_CREDENTIAL
```

插件默认方法负责凭据结构校验（类型不匹配、缺少 credential、缺少必填字段），以 `AuthenticationPluginException` 抛出；宿主 `GlobalExceptionHandler` 按 wire code 统一映射为 400。插件自身的密码错误、验证码错误、限流等错误码保持不变。

### D6: 前端统一提交函数

`frontend/src/api/login.js` 新增：

```js
export function authenticate({ traceId, credential, authenticationPluginInstanceId }) {
  return http.post(
    withCsrf(`/api/bff/v2.0/public/authenticate/${authenticationPluginInstanceId}/authenticate`),
    { traceId, credential }
  )
}
```

- `PasswordForm.vue` 提交 `{ type: 'password', username, password }`。
- `VerificationCodeForm.vue` 提交 `{ type: 'verification_code', destination, code }`。
- `sendVerificationCode` 保持不变。
- 旧的 `validatePassword` / `validateVerificationCode` 前端函数可以删除；后端旧端点仍保留给外部客户端。

### D7: 测试策略

- 核心契约测试覆盖：
  - `InlineAuthenticationPlugin` 将 password credential 转换为 `AuthRequest`；
  - `VerificationCodeAuthenticationPlugin` 将 verification_code credential 转换为 `VerificationCodeRequest`；
  - 类型不匹配、缺少必填字段时抛 `INVALID_CREDENTIAL`，不调用原业务方法。
- 控制器测试覆盖：
  - 密码凭据 + 内联插件成功；
  - 验证码凭据 + 验证码插件成功；
  - 插件抛 `INVALID_CREDENTIAL` 时映射为 400；
  - 非凭据型插件 -> `PLUGIN_TYPE_MISMATCH`；
  - 旧端点继续工作，且旧密码端点拒绝验证码插件。
- 前端构建验证统一 API 被两个表单引用，且发送 `values` 结构。
- E2E 分别用密码、邮箱、短信走统一端点完成登录。

## Risks / Trade-offs

- [联合 DTO 让请求校验分散在控制器] → 在控制器集中校验 type 和必填字段，测试覆盖所有分支；后续凭据类型增多时再抽 `CredentialValidator`。
- [客户端仍可能声明错误 type] → 宿主按插件类型分发，type 只做匹配校验，不驱动路径。
- [旧端点与新端点语义漂移] → 旧端点复用同一个内部方法，只保留类型约束；测试同时覆盖新旧端点。
- [统一端点变成“万能端点”] → 当前只支持两种 credential；新增 TOTP/Passkey 时要求先扩展 credential 类型和校验，不允许把任意字段塞进 credential。
- [前端删除旧 API 函数后外部脚本仍调用旧端点] → 旧端点保留，外部脚本仍可用；只是仓库内前端不再使用。

## Migration Plan

1. 后端新增 `INVALID_CREDENTIAL`、DTO、统一端点与 `completeCredential`。
2. 删除旧端点、旧 DTO、旧完成方法与兼容测试。
3. 前端切换到统一 `authenticate`，重新构建静态产物。
4. 跑控制器测试、全量 `mvn test`、`npm run build`。
5. E2E 验证密码与短信路径。
6. 回滚：恢复到本次变更前的提交；旧端点已删除，不再提供兼容回退。

## Open Questions

无。旧端点删除已在本次变更内完成；开发阶段不保留兼容窗口。
