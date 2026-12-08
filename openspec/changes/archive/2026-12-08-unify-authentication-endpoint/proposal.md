# Proposal

## Why

当前内联认证有两个最终提交端点：`validate_password` 与 `validate_verification_code`。它们都做同一件事——校验当前认证轨迹、把凭据交给插件、成功后回填身份——只是凭据形状不同。客户端必须按端点名称区分密码与验证码，宿主控制器也重复了一套分发和响应处理。

验证码渠道的“发送验证码”是独立副作用，应该保留；但“提交最终凭据”可以统一成一个端点。这样后续新增 TOTP、Passkey、推送确认等内联认证方式时，不需要再增加最终提交端点。

## What Changes

- 新增统一端点 `POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/authenticate`，请求体为 `traceId` 和带类型的 `credential`。
- `credential.type` 支持 `password` 与 `verification_code`：
  - `password`：`username`、`password`；
  - `verification_code`：`destination`、`code`。
- 在 `authentication-plugin-core` 新增 `CredentialAuthenticationPlugin`、`AuthCredential` 与 `AuthCredentialRequest`：宿主只负责轨迹核验、调用统一 `authenticate` 和回填身份，凭据类型、字段解释与必填校验全部由插件完成。
- `InlineAuthenticationPlugin` 与 `VerificationCodeAuthenticationPlugin` 通过默认方法适配现有密码/验证码实现，现有插件业务代码不需要重写。
- 凭据类型与插件不匹配、缺少凭据或缺少必填字段时，由插件返回 `INVALID_CREDENTIAL`，不进入插件业务校验；插件不是凭据型插件时，宿主返回 `PLUGIN_TYPE_MISMATCH`。
- `send_verification_code` 保持不变，仍是验证码渠道独立的发送端点。
- **BREAKING**：删除 `validate_password` 与 `validate_verification_code` 端点，以及对应旧 DTO、`completeInline` / `completeVerificationCode` 完成方法和兼容测试；开发阶段不保留兼容别名。
- 前端新增统一的 `authenticate` API；密码表单和验证码表单只改变最终提交调用，发送验证码、冷却、`finish_first_auth`、`fetch_result` 和 CSRD 流程不变。
- 在 `PluginErrorCode` 与宿主 `ErrorCode` 增加 `INVALID_CREDENTIAL`。
- 补充统一端点、插件侧凭据校验、旧端点兼容与前端构建测试；更新 README 的端点说明。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `authentication-plugin-spi`: 内联与验证码型认证的最终凭据提交统一为单一端点，凭据类型由插件类型校验；发送验证码端点保持独立，旧端点作为兼容别名保留。

## Impact

- `authentication-plugin-core`：新增统一凭据认证 SPI、凭据模型与 `INVALID_CREDENTIAL` 错误码；现有插件通过默认方法适配。
- `sso-server`：新增 `AuthenticateRequest` / `Credential` DTO、统一端点、`completeCredential` 编排与 `INVALID_CREDENTIAL` 错误码、控制器测试；删除旧端点、旧 DTO 与旧完成方法。
- `frontend`：`login.js` 增加 `authenticate`；`PasswordForm.vue` 与 `VerificationCodeForm.vue` 改用统一提交并发送 `values`；重新构建静态产物。
- `README`：记录统一端点、credential 形状、插件侧校验与旧端点弃用说明。
- 不改变：登录状态机、轨迹消费、会话建立、认证源配置 schema、数据库结构；现有插件业务实现不需要修改。
