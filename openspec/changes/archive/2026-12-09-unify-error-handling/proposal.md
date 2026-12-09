# Proposal

## Why

当前异常与错误码机制存在多条并行通道：认证插件返回 `AuthResult.failure` 由控制器再组装 `ApiResult`，宿主与各插件 core 各自维护错误码枚举并手工映射，过滤器直接手写 JSON。结果是失败语义、对外 code、对外文案散落在多层，新增一个错误码需要同步修改多个枚举、映射和测试，且认证失败仍以 HTTP 200 + `success=false` 返回。

## What Changes

- 在 `identity-hub-core` 引入统一异常基础：`IdentityHubException`、`ErrorDefinition`（code + message + category）与 `ErrorCategory`（HTTP 状态 + 日志级别）。
- 按场景建立异常类型：`AuthenticationException`、`ApplicationPluginException`（本次保留现状）、`NotificationPluginException`、`UserDirectoryException`、`BusinessException`、`LoginStateException`、`AuthorizationException`、`CacheException`。
- **BREAKING** 删除错误码枚举：`ErrorCode`、`PluginErrorCode`、`NotificationErrorCode`、`UserDirectoryException.Code`、`PluginConfigValidationException`。错误定义改为由所属模块维护的 `*Errors` 常量。
- **BREAKING** `AuthResult` 只承载成功身份，删除 `success`、`errorCode`、`errorMessage`、`pluginErrorCode` 与 `failure(...)`；认证失败统一抛 `AuthenticationException`。
- `AuthenticateController` 删除 `toResponse`，认证失败改由 `GlobalExceptionHandler` 返回 `ApiResult`；认证失败 HTTP 状态由 200 改为 401，请求/配置/系统失败分别为 400/500。
- 重写 `GlobalExceptionHandler`：按异常类型分流，按 `ErrorCategory` 决定 HTTP 状态与日志级别，按 `ErrorDefinition` 返回 code/message；保留现有 `ApplicationPluginException` 处理以冻结协议边界。
- 增加过滤器异常桥：`AdminTokenFilter`、`CsrfFilter` 不再手写 JSON，通过 `HandlerExceptionResolver` 复用统一 `ApiResult` 结构。
- 前端删除 `success === false` 的 200 响应判断，统一走 axios 错误路径；成功认证响应只读取身份字段。
- 明确协议端点行为冻结：OAuth2/OIDC token、userinfo、discovery、JWKS、`/application/*/authorize`、SAML metadata/response 及 `OAuth2EndpointException` 的返回格式与状态码不变；`RedirectCallbackController` 的 302 Location 格式不变。

## Capabilities

### New Capabilities

- `api-error-handling`: 普通 API 的异常分类、错误定义、HTTP 状态、日志策略、过滤器统一响应，以及协议端点的显式豁免边界。

### Modified Capabilities

- `authentication-plugin-spi`: 认证插件失败改为抛 `AuthenticationException` + `ErrorDefinition`，`AuthResult` 只承载成功身份，删除插件错误码枚举与宿主映射要求。
- `notification-plugin-spi`: 通知插件失败改为 `NotificationPluginException` + `ErrorDefinition`，删除 `NotificationErrorCode` 与手工映射要求，宿主按错误分类返回统一 `ApiResult`。
- `saml-authentication-plugin`: 失败契约从 `AuthenticationPluginException` + 插件错误码改为 `AuthenticationException` + `ErrorDefinition`，对外错误语义保持不变。
- `runtime-baseline`: 认证失败响应从 HTTP 200 + `success=false` 改为标准 HTTP 401 + `ApiResult`，认证成功 `data` 只包含身份字段；协议端点返回契约保持不变。

## Impact

- 模块：`identity-hub-core`、`authentication-plugin-core`、所有认证插件、`notification-plugin-core`、`user-directory`、`sso-server`。
- API：普通 BFF/Open API/管理 API 的错误 HTTP 状态与认证失败响应形状变化；OAuth2/OIDC/SAML 标准端点返回不变。
- 前端：登录页与验证码页错误处理改为 catch 路径；管理端 `errorMessage` 继续读取 `response.data.message`。
- 测试：删除错误码映射测试，新增异常分类、HTTP 状态、过滤器统一响应和协议端点冻结回归测试。
- 规范：更新 `conventions/共享内核规范.md`，允许 `identity-hub-core` 承载通用异常，并说明 `ErrorDefinition` 的归属。
