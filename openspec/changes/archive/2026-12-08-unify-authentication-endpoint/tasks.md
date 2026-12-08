# Tasks

## 1. 宿主统一端点

- [x] 1.1 新增 `AuthenticateRequest` 与 `Credential` DTO，`Credential` 只含 `type` 与 `Map<String, String> values`；核心模块新增 `AuthCredential` / `AuthCredentialRequest`；运行 `mvn -pl sso-server -am -DskipTests compile` 验证 DTO 可编译。
- [x] 1.2 在 `PluginErrorCode` 与宿主 `ErrorCode` 增加 `INVALID_CREDENTIAL`；插件默认方法抛契约异常，控制器测试断言映射为 400。
- [x] 1.3 在 `AuthenticateController` 新增 `POST /{authenticationPluginInstanceId}/authenticate`，只判断 `CredentialAuthenticationPlugin` 并调用 `completeCredential`；不在 controller 中按 password/verification_code 分支，非凭据型插件返回 `PLUGIN_TYPE_MISMATCH`。
- [x] 1.4 新增核心默认方法测试与统一端点控制器测试，覆盖：密码/验证码凭据转换、类型不匹配、缺少 credential、缺少必填字段、插件类型不支持；运行对应测试。
- [x] 1.5 删除 `validate_password` 与 `validate_verification_code`、`ValidatePasswordRequest` / `ValidateVerificationCodeRequest`、`completeInline` / `completeVerificationCode` 及对应兼容测试；确认统一端点保留。

## 2. 前端迁移

- [x] 2.1 在 `frontend/src/api/login.js` 增加 `authenticate`，提交 `{ traceId, credential }` 到统一端点；保留 `sendVerificationCode` 不变，删除前端不再使用的旧提交函数。
- [x] 2.2 更新 `PasswordForm.vue` 与 `VerificationCodeForm.vue` 使用 `authenticate`，分别构造 `password` 与 `verification_code` credential，字段放在 `values` 中；运行 `npm run build` 验证两个表单均编译进静态产物。

## 3. 文档

- [x] 3.1 更新根 README 和插件 README，记录统一端点、`type + values` credential 形状、插件侧校验、旧端点 deprecated 兼容说明，以及与 `send_verification_code` / `finish_first_auth` 的职责边界；按文档走查请求字段与实际代码一致。

## 4. 集成验证

- [x] 4.1 在仓库根目录运行 `mvn test`，确认全部模块测试通过。
- [x] 4.2 启动服务，用统一端点完成一次密码登录：init → begin password → authenticate(password, values) → finish_first_auth → fetch_result；确认轨迹回填与会话建立。
- [x] 4.3 用统一端点完成一次短信验证码登录：send_verification_code → 从 outbox 取码 → authenticate(verification_code, values) → finish_first_auth；确认短信路径与旧端点行为一致。
- [x] 4.4 验证旧端点已删除：`validate_password` 与 `validate_verification_code` 不再可用，统一端点仍可完成认证。
- [x] 4.5 运行 `openspec validate unify-authentication-endpoint --type change --strict`，确认规划产物与任务状态有效。

## 5. 凭据认证插件化收敛

- [x] 5.1 新增 `CredentialAuthenticationPlugin`、`AuthCredential`、`AuthCredentialRequest` 与 `PluginErrorCode.INVALID_CREDENTIAL`；让 `InlineAuthenticationPlugin` / `VerificationCodeAuthenticationPlugin` 通过默认方法适配现有密码/验证码实现，并新增核心契约测试。
- [x] 5.2 新增 `AuthenticationCompletionService.completeCredential` 统一完成编排；统一端点只调用该方法和 `CredentialAuthenticationPlugin`，删除 controller 中的 password/verification_code 分支；更新控制器与 service 测试。
- [x] 5.3 全量运行 `mvn test`、`npm run build` 与统一端点 E2E（密码/短信），确认新增凭据型插件不需要修改宿主认证流程。
- [x] 5.4 删除旧端点、旧 DTO、旧完成方法、兼容测试与 README/docs 旧引用；重新运行全量测试、前端构建和统一端点 E2E，确认旧路径不可用。
