# Proposal

## Why

系统目前只支持密码与 OIDC 两种认证源，缺少“邮箱验证码”这种无密码登录方式。现有内联插件契约只有一次 `authenticate(username, password)`，无法表达“先发送验证码、再校验验证码”的两段式认证；如果直接把验证码塞进密码字段，会破坏契约语义并让前端继续绑定密码表单。

本变更同时为后续手机验证码、方糖通知验证码等渠道建立通用的验证码插件契约，避免每新增一种渠道就再次修改宿主登录流程。

## What Changes

- 在 `authentication-plugin-core` 新增渠道无关的 `VerificationCodeAuthenticationPlugin` 契约与 `VerificationCodeRequest`，不修改既有密码插件契约。
- 在宿主新增两个通用端点：
  - `POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/send_verification_code`
  - `POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/validate_verification_code`
- 宿主在发送阶段只校验认证轨迹、不消费；在校验阶段核验轨迹后调用插件，成功后回填轨迹。
- 新增 Maven 模块 `authentication-plugin-email-code`，实现标准 SMTP 邮件发送、6 位验证码、有效期、重发冷却、尝试次数限制与一次性消费。
- 新增前端邮箱验证码页面，并让登录页按插件返回的 `locationURL` 进入内联表单，移除对 `/password` 的硬编码路由。
- 在没有控制台的情况下，通过 `data.sql` 种子实例与本地忽略配置 `data/email-code-config.json` 注入 SMTP 配置，便于本地联调；后续控制台可直接写同一份 `auth_plugin_attributes`。
- 增加插件单测、宿主端点集成测试与前端构建验证；真实 SMTP 发送留到本地联调阶段执行。

## Capabilities

### New Capabilities

- `email-code-authentication-plugin`: 邮箱验证码认证源的可观察行为，包括邮箱定位本地账号、发送验证码、校验验证码、错误处理、账号状态校验、SMTP 配置与敏感材料保护。

### Modified Capabilities

- `authentication-plugin-spi`: 增加验证码型插件的两阶段契约、宿主端点分发语义，以及验证码私有状态的归属与一次性消费要求。

## Impact

- `authentication-plugin-core`：新增 `VerificationCodeAuthenticationPlugin`、`VerificationCodeRequest`，扩展 `PluginErrorCode`。
- `sso-server`：新增验证码发送/校验端点与完成编排、错误码、种子实例、本地配置注入；调整前端 `LoginPage` 路由。
- 新增模块 `authentication-plugin-email-code`：插件实现、SMTP 发送器、私有表、自动装配与测试。
- `frontend`：新增 `EmailCodeForm.vue` 与 `/email-code` 路由，重新构建静态产物。
- 依赖：新增 Jakarta Mail / Spring mail 支持；根 `pom.xml` 与 `sso-server/pom.xml` 增加模块与依赖。
- 配置：新增 `data/email-code-config.json`（本地忽略）与 `.gitignore` 条目；不把真实 SMTP 密码提交到版本库。
