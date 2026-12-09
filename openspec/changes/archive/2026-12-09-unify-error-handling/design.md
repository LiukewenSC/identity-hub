# Design

## Context

See `proposal.md` for motivation. Key constraints:

- `identity-hub-core` is a framework-free shared kernel; it may carry通用异常 but must not depend on Spring or host business types.
- Authentication/application plugin contracts must not reference `sso-server` types.
- `notification-plugin-core` currently has no `identity-hub-core` dependency; the shared-kernel convention must be updated.
- OAuth2/OIDC/SAML protocol endpoints must keep their existing success and error responses; this change only unifies普通 API errors.
- The project is pre-release; breaking changes do not require compatibility layers.

## Goals / Non-Goals

**Goals:**

- One host-side error path: business/plugin code throws, `GlobalExceptionHandler` returns `ApiResult`.
- Open error-code set owned by each module; no central per-error enum.
- Class-based failure classification with deterministic HTTP status and logging.
- Authentication failures stop using `AuthResult.failure` and HTTP 200.
- Filters produce the same `ApiResult` shape as controllers.

**Non-Goals:**

- Changing OAuth2/OIDC/SAML standard responses or `OAuth2EndpointException`.
- Migrating `ApplicationPluginErrorCode` / `ApplicationPluginException`; reserved for the protocol-boundary change.
- Changing login state machine semantics, cache CAS semantics, or protocol credential formats.
- Adding `errorType` to `ApiResult`; the existing fields remain.

## Decisions

### D1: ErrorDefinition carries code + message; ErrorCategory lives on the exception

`identity-hub-core` gets:

```java
public record ErrorDefinition(String code, String message) {
    public ErrorDefinition {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code is required");
        }
    }
}

public enum ErrorCategory {
    AUTHENTICATION(401, "Authentication failed"),
    AUTHORIZATION(403, "Access denied"),
    VALIDATION(400, "Invalid request"),
    BUSINESS(400, "Request failed"),
    USAGE(400, "Invalid request"),
    NOT_FOUND(404, "Resource not found"),
    UNAVAILABLE(503, "Service unavailable"),
    DATABASE(500, "Internal server error"),
    SYSTEM(500, "Internal server error");
    // status(), defaultMessage(), serverFault()
}

public abstract class IdentityHubException extends RuntimeException {
    private final ErrorDefinition definition;
    private final ErrorCategory category;
    private final String detail;
    // getCode() / getCategory() / getPublicMessage() / getDetail()
}
```

`getPublicMessage()` returns the definition message when present, otherwise `category.defaultMessage()`. `getMessage()` may include diagnostic detail for logs; the handler uses `getPublicMessage()` for responses.

Rationale: the same code can be used in different contexts (e.g. `USER_NOT_FOUND` in admin vs authentication). Binding a category to the definition would make the definition non-reusable. The exception type/factory owns the semantic category; the definition owns stable code and safe default text.

Alternative rejected: enum per error code (central churn, cross-module mapping); category inside `ErrorDefinition` (same code needs different statuses).

### D2: Scenario exception ownership

| Module | Exception | Default category |
|---|---|---|
| `identity-hub-core` | `CacheException` | `SYSTEM` 500 |
| `authentication-plugin-core` | `AuthenticationException` | `AUTHENTICATION` 401; factories for `USAGE` 400 / `SYSTEM` 500 |
| `notification-plugin-core` | `NotificationPluginException` | `BUSINESS` 400; `sendFailed` -> `SYSTEM` 500 |
| `user-directory` | `UserDirectoryException` | `BUSINESS` 400 |
| `sso-server` | `BusinessException` | `BUSINESS` 400; optional category for 403/404/503 |
| `sso-server` | `LoginStateException` | extends `AuthenticationException`, 401 |
| `sso-server` | `AuthorizationException` | `AUTHORIZATION` 403 |
| `application-plugin-core` | `ApplicationPluginException` | unchanged in this change |

`AuthenticationException` factories:

```java
AuthenticationException.failed(def);           // 401
AuthenticationException.invalidRequest(def);   // 400
AuthenticationException.config(def);           // 500
AuthenticationException.channelFailure(def);   // 500
```

`NotificationPluginException` factories: `invalidConfig`, `invalidRecipient` (400), `sendFailed` (500).

### D3: Error definitions are module-owned constants

Remove `ErrorCode`, `PluginErrorCode`, `NotificationErrorCode`, `UserDirectoryException.Code` and `PluginConfigValidationException`.

Replace with `final class *Errors` constants:

- `sso-server`: `CommonErrors`, `LoginErrors`, `AuthenticationSourceErrors`, `ApplicationInstanceErrors`, `NotificationSourceErrors`.
- `authentication-plugin-core`: `AuthenticationPluginErrors`; plugin implementations may add local `*Errors` classes.
- `notification-plugin-core`: `NotificationPluginErrors`.
- `user-directory`: `UserErrors`, `DepartmentErrors`, `UserDirectoryErrors` (field validation).
- `identity-hub-core`: `CacheErrors`.

Each constant is `public static final ErrorDefinition X = new ErrorDefinition("X", "...")`. Adding an error code is a local change; the handler has no code table.

`ApplicationPluginException` / `ApplicationPluginErrorCode` remain untouched to freeze protocol endpoints.

### D4: GlobalExceptionHandler dispatch

One `@RestControllerAdvice` in `sso-server` with methods for each scenario exception, in addition to a generic `IdentityHubException` fallback. Use `ResponseEntity.status(e.getCategory().status())` so status is dynamic. Response body remains `ApiResult.error(e.getCode(), e.getPublicMessage())`.

Handlers:

| Exception | Status | Log |
|---|---|---|
| `AuthenticationException` | category | INFO/WARN, no stack |
| `NotificationPluginException` | category | WARN / ERROR for `SYSTEM` |
| `UserDirectoryException` | 400 | WARN, no stack |
| `BusinessException` | category | WARN / ERROR for 5xx |
| `LoginStateException` | 401 | WARN, no stack |
| `AuthorizationException` | 403 | WARN, no stack |
| `IdentityHubException` fallback | category | category-based |
| `ApplicationPluginException` | unchanged handler | unchanged |
| `IllegalArgumentException` | 400 | WARN |
| `NoHandlerFoundException` / `NoResourceFoundException` | 404 | WARN |
| `DataAccessException` | 500 | ERROR + stack |
| `Exception` | 500 | ERROR + stack |

Public messages are host-owned. Authentication account-state codes use generic text for `USER_NOT_FOUND` / `USER_ERROR_PASSWORD`; locked/disabled codes may use explicit but non-sensitive text. Plugin messages are never echoed for普通 API errors.

### D5: FilterExceptionBridge

Add a high-priority `OncePerRequestFilter` that injects `HandlerExceptionResolver` (qualifier `handlerExceptionResolver`), wraps the remaining chain, and resolves caught `IdentityHubException` through the advice. `AdminTokenFilter` and `CsrfFilter` throw instead of writing JSON:

- `INVALID_ADMIN_TOKEN` -> `AuthenticationException` 401.
- `ADMIN_API_DISABLED` -> `BusinessException` with `UNAVAILABLE` 503.
- `INVALID_CSRF_TOKEN` -> `AuthorizationException` 403.

Fallback if no resolver handles the exception: write a generic `ApiResult` 500 and log error.

### D6: AuthResult success-only and authentication flow

- `AuthResult` keeps identity fields (`username`, `userId`, `employeeNo`, `displayName`, `externalSubject`, `traceId`, `loginStateId`) and removes `success`, `pluginErrorCode`, `errorCode`, `errorMessage` and all `failure(...)` factories.
- All 17 plugin failure branches throw `AuthenticationException` with `AuthenticationPluginErrors` definitions.
- `AuthenticationCompletionService` removes `isSuccess()` checks and `toBusinessException` / `resolveErrorCode`.
- `AuthenticateController` removes `toResponse`; returns `ApiResult.ok(new AuthenticateResponse(...))`.
- `RedirectCallbackController` removes the `result.isSuccess()` branch; catches `AuthenticationException` and redirects with `e.getCode()`. The 302 Location format is unchanged.
- Delete `PluginContractSerializationConfig` if the dedicated `AuthenticateResponse` DTO is used.

### D7: UserDirectoryException simplification

Remove the `Code` enum. `UserDirectoryException` carries an `ErrorDefinition`, an optional field name and diagnostic detail. `INVALID_FIELD` becomes `INVALID_USER_FIELD` / `INVALID_DEPARTMENT_FIELD` at the throw site. `UserAdminService` and `DepartmentAdminService` delete their `map(...)` methods and let the exception reach the handler. The handler builds `field: message` for admin responses.

### D8: PluginConfigValidationException removal

`PluginConfigAttributesCodec` receives the target `ErrorDefinition` from the calling admin service and throws `BusinessException` directly with field detail. This removes the intermediate exception and the three catch/re-wrap blocks in admin services.

### D9: Protocol boundary freeze

No changes to:

- `OAuth2EndpointException` and OAuth2/OIDC token/userinfo controllers.
- `OAuth2TokenEndpointService`, `OidcTokenService`, `OAuth2UserInfoService`.
- `/application/*/authorize`, `/oauth/authorize`, OIDC discovery/JWKS, SAML metadata/response.
- `ApplicationPluginException`, `ApplicationPluginErrorCode`, and the existing `GlobalExceptionHandler` handler for `ApplicationPluginException`.

Protocol endpoint tests must keep their existing assertions. `RedirectCallbackController` may change internally (AuthResult success-only) but its 302 Location format and error query parameter must remain identical.

## Risks / Trade-offs

- [Large mechanical diff] -> implement module by module with compile-driven fixes; core first, then host, then plugins, then frontend.
- [Protocol behavior accidentally changed] -> add freeze tests before refactoring; keep `ApplicationPluginException` handler untouched; run protocol test classes after each phase.
- [String code typos] -> module `*Errors` constants and tests asserting code/category; `ErrorDefinition` validates non-blank code.
- [Account enumeration via messages] -> generic auth messages for user-not-found/password-error; do not echo plugin messages.
- [HTTP status change breaks frontend] -> remove `success === false` checks; use axios catch and `response.data.message`.
- [Same code used in different contexts] -> category lives on the exception, not the definition.
- [Notification-plugin-core gains a core dependency] -> update `conventions/共享内核规范.md` and the notification architecture test.

## Migration Plan

1. Add `ErrorDefinition`, `ErrorCategory`, `IdentityHubException` and tests in `identity-hub-core`.
2. Convert `CacheException`; add `*Errors` constants module by module.
3. Convert `AuthenticationException`, `AuthResult`, auth plugins, completion service and controllers.
4. Convert `NotificationPluginException`, `NotificationService`, notification admin services.
5. Convert `UserDirectoryException`, user/department admin services.
6. Replace `ErrorCode` with `*Errors`; convert `BusinessException`, `LoginStateException`, add `AuthorizationException`.
7. Rewrite `GlobalExceptionHandler`; add `FilterExceptionBridge`; update filter tests.
8. Update frontend error handling; build frontend.
9. Update specs/docs/conventions and run `mvn -q verify`.

No data migration is required. Rollback is a branch revert; protocol endpoints are untouched.

## Open Questions

- `/application/*/authorize` browser error rendering is deferred to the protocol-boundary change.
- Whether to add a `RATE_LIMIT(429)` category for SMS limits is deferred; current design keeps those as 400/500 per existing code classification.
