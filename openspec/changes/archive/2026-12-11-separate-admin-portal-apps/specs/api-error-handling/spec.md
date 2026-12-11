# Spec Delta

## REMOVED Requirements

### Requirement: 过滤器失败必须使用同一响应结构

**Reason**: 管理接口过滤器由静态令牌校验改为登录会话校验，失败场景与错误码随之变化，整条替换以完整描述新的失败契约；过滤器统一 `ApiResult` 的原则不变。

**Migration**: 管理会话过滤器失败返回 401 与错误码 `ADMIN_SESSION_REQUIRED`，仍经既有过滤器异常桥输出统一 `ApiResult{success:false,code,requestId}`。

## ADDED Requirements

### Requirement: 管理会话与 CSRF 过滤器失败必须使用统一响应结构

系统 SHALL 让管理登录会话、CSRF 等过滤器失败使用与控制器一致的 `ApiResult` 结构。过滤器 MUST NOT 手写 JSON 字符串；其失败 MUST 经过与普通 API 相同的异常分类与响应生成路径。

#### Scenario: 管理会话缺失

- **WHEN** 请求 `/api/admin/**` 缺少登录会话或会话已失效
- **THEN** 系统 MUST 返回 HTTP 401 与 `ApiResult{success:false,code:"ADMIN_SESSION_REQUIRED",requestId}`

#### Scenario: CSRF 校验失败

- **WHEN** 非安全方法请求未携带匹配的 CSRF 令牌
- **THEN** 系统 MUST 返回 HTTP 403 与 `ApiResult{success:false,code:"INVALID_CSRF_TOKEN",requestId}`
