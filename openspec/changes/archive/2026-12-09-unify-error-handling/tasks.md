# Tasks

## 1. Core 异常基础

- [x] 1.1 在 `identity-hub-core` 新增 `ErrorDefinition`、`ErrorCategory`、`IdentityHubException`，错误定义只承载 code/message，分类由异常携带；验证：新增 core 单元测试覆盖 code 校验、默认文案、分类状态与 `getPublicMessage()`。
- [x] 1.2 让 `CacheException` 继承 `IdentityHubException` 并新增 `CacheErrors`；验证：`mvn -pl identity-hub-core test` 通过，缓存异常测试仍通过。
- [x] 1.3 更新 `identity-hub-core` ArchUnit 规则，确认 core 仍不依赖 Spring/Jackson/其他模块；验证：`mvn -pl identity-hub-core test` 通过。

## 2. 认证插件契约

- [x] 2.1 在 `authentication-plugin-core` 新增 `AuthenticationException` 与 `AuthenticationPluginErrors`，提供 `failed`/`invalidRequest`/`config`/`channelFailure` 工厂；验证：契约测试断言 code、分类与默认文案。
- [x] 2.2 删除 `PluginErrorCode` 与 `AuthenticationPluginException`，更新 `CredentialAuthenticationPlugin` 等契约默认方法抛 `AuthenticationException`；验证：`mvn -pl authentication-plugin-core test` 通过。
- [x] 2.3 认证插件实现（password/email-code/sms-code/oidc/saml）全部失败分支改为抛 `AuthenticationException`；验证：各插件模块测试通过，且测试断言错误码与分类。

## 3. 通知与用户目录契约

- [x] 3.1 在 `notification-plugin-core` 新增 `NotificationPluginErrors`，让 `NotificationPluginException` 继承 `IdentityHubException` 并删除 `NotificationErrorCode`；验证：通知契约与实现模块测试通过。
- [x] 3.2 为 `notification-plugin-core` 增加 `identity-hub-core` 依赖并更新其架构测试；验证：`mvn -pl notification-plugin-core test` 通过。
- [x] 3.3 在 `user-directory` 新增 `UserErrors`、`DepartmentErrors`、`UserDirectoryErrors`，让 `UserDirectoryException` 继承 `IdentityHubException` 并删除 `Code` 枚举；验证：`mvn -pl user-directory test` 通过。
- [x] 3.4 为 `user-directory` 增加 `identity-hub-core` 依赖并更新架构测试；验证：`mvn -pl user-directory test` 通过。

## 4. Host 错误定义与业务异常

- [x] 4.1 在 `sso-server` 新增 `CommonErrors`、`LoginErrors`、`AuthenticationSourceErrors`、`ApplicationInstanceErrors`、`NotificationSourceErrors`，覆盖现有 `ErrorCode` 值；验证：新增错误定义测试断言 code 唯一、非空。
- [x] 4.2 将 `BusinessException`、`LoginStateException` 迁移到 `IdentityHubException`，新增 `AuthorizationException`；验证：异常构造与分类测试通过。
- [x] 4.3 用新的 `*Errors` 常量替换 `sso-server` 主代码中的 `ErrorCode` 引用，删除 `ErrorCode`；验证：`mvn -pl sso-server -DskipTests compile` 通过。
- [x] 4.4 删除 `UserAdminService` / `DepartmentAdminService` 中的 `map(UserDirectoryException...)`，改为让异常直接冒泡；验证：用户与部门管理测试通过。
- [x] 4.5 删除 `PluginConfigValidationException`，让 `PluginConfigAttributesCodec` 接收目标 `ErrorDefinition` 并直接抛 `BusinessException`；验证：认证源、应用实例、通知源管理测试通过。
- [x] 4.6 让 `NotificationService` 直接抛出 `NotificationPluginException`（保留上下文日志），删除 `resolveErrorCode` 与 `BusinessException` 手工映射；验证：通知服务测试通过。

## 5. GlobalExceptionHandler 与过滤器

- [x] 5.1 重写 `GlobalExceptionHandler`，按异常类型分流并用 `ErrorCategory` 设置 HTTP 状态；保留现有 `ApplicationPluginException` 处理方法不变；验证：新增 handler 测试覆盖 401/400/403/404/500/503 与文案策略。
- [x] 5.2 新增 `FilterExceptionBridge`，通过 `HandlerExceptionResolver` 解析过滤器异常；`AdminTokenFilter` / `CsrfFilter` 改为抛异常；验证：过滤器测试断言 `ApiResult` 字段与 `requestId`。
- [x] 5.3 删除 `AuthenticationCompletionService.resolveErrorCode` / `toBusinessException` 与 `NotificationService.resolveErrorCode` 的残留引用；验证：`mvn -pl sso-server -DskipTests compile` 通过。

## 6. AuthResult 与认证链路

- [x] 6.1 `AuthResult` 删除失败字段与 `failure(...)`，只保留成功身份字段；新增 `AuthenticateResponse` DTO 并删除不再需要的序列化 mixin；验证：认证结果序列化测试只包含身份字段。
- [x] 6.2 `AuthenticationCompletionService` 删除 `isSuccess()` 分支；`AuthenticateController` 删除 `toResponse`，认证失败由 GEH 返回 401；验证：统一认证端点测试覆盖成功 200 与失败 401。
- [x] 6.3 `RedirectCallbackController` 删除 `result.isSuccess()` 分支，改为 catch `AuthenticationException` 并用 `e.getCode()` 保持原 302 参数格式；验证：回调控制器测试通过且 Location 断言不变。
- [x] 6.4 更新其他使用 `AuthResult.failure` 的测试、Fake 插件与集成测试；验证：`mvn -pl sso-server test` 通过。

## 7. 前端错误处理

- [x] 7.1 删除 `PasswordForm.vue` / `VerificationCodeForm.vue` 中依赖 HTTP 200 + `success === false` 的判断，统一走 axios `catch` 并使用 `response.data.message`；验证：前端构建通过。
- [x] 7.2 确认认证成功路径只读取身份字段，不依赖被删除的 `success`/错误字段；验证：`npm run build` 通过并手工检查两个表单请求分支。

## 8. 协议端点冻结回归

- [x] 8.1 保持 `OAuth2EndpointException`、OAuth2/OIDC token/userinfo、discovery/JWKS、SAML metadata/response 控制器与服务不变；验证：协议端点测试类全部通过且断言未修改。
- [x] 8.2 保持 `ApplicationPluginException` / `ApplicationPluginErrorCode` 与现有 GEH 处理不变；验证：application plugin 契约测试与协议错误测试通过。
- [x] 8.3 运行 `RedirectCallbackControllerTest` 与 OAuth2/OIDC 集成测试，确认标准协议返回与 302 格式未变化；验证：相关测试全绿。

## 9. 规范、文档与全量校验

- [x] 9.1 更新 `conventions/共享内核规范.md`：新增 `exception` 包说明、允许 `notification-plugin-core` 依赖 core、明确 `ErrorDefinition` 归属；验证：文档内容与代码一致。
- [x] 9.2 更新 `docs/登录流程完全指南.md` 与 `docs/登录流程详解.md` 的错误响应、401 状态与 `AuthResult` 成功化说明；验证：文档中的示例与实现一致。
- [x] 9.3 更新前端/管理端错误处理说明（如有）并检查无残留 `success === false` 描述；验证：全局搜索确认。
- [x] 9.4 运行 `openspec validate "unify-error-handling" --strict`；验证：无错误与警告。
- [x] 9.5 运行 `mvn -q verify` 与前端 `npm run build`；验证：全部通过。

## Workflow follow-up

- 归档 change 前确认协议端点冻结测试仍全绿。
- 协议边界（token/userinfo 异常翻译与 authorize 浏览器错误跳转）单独开 change，不在本次处理。
