# Proposal

## Why

系统已支持邮箱验证码登录，但缺少以手机号为用户标识的短信验证码登录。`VerificationCodeAuthenticationPlugin` 契约在设计邮箱验证码时已经明确为“邮箱、短信、通知”共用，本次是把该契约落到第二个渠道，避免再次改动登录状态机、轨迹消费与会话建立流程。

当前没有可用的短信提供商，但这不应阻塞认证源本身：短信发送是插件内部的最后一个可替换环节。先把认证流程、页面、管理配置与测试用本地 mock 通道跑通，之后接入真实提供商时只需替换发送实现并补充配置字段。

## What Changes

- 新增 Maven 模块 `authentication-plugin-sms-code`，插件标识 `system_plugin_sms_code`，注册为支持第一步认证的 `INLINE` 验证码插件；不声明第二步认证，不自动创建本地账号。
- 按手机号通过 `UserDirectory.findByPhone` 定位本地账号；手机号在进入插件前完成规范化，用户目录为非空手机号增加唯一约束。
- 复用宿主既有的 `send_verification_code` / `validate_verification_code` 端点；插件管理 `sms_code_challenge` 私有表，保存验证码哈希、有效期、重发时间与失败次数，校验成功后一次性消费。
- 新增 `SmsCodeSender` 抽象与 `MockSmsCodeSender`：mock 通道把验证码写入 `data/sms-outbox/` 下的一次性本地文件，不写日志、不进响应；真实提供商适配器（textbee/webhook/阿里云/腾讯云）留到后续变更。
- 增加短信发送保护：同一 trace 重发冷却、同一手机号重发冷却、单手机号每日上限、实例全局每日上限，避免免费额度或付费额度被刷。
- 新增插件管理 schema：`provider` 选择、验证码参数、发送消息模板与只写密钥字段；mock 通道仅用于本地开发，真实通道配置在后续接入时扩展。
- 前端把邮箱验证码表单泛化为按渠道配置的验证码表单，新增 `/sms-code` 路由，邮箱与短信共用完成认证流程。
- **BREAKING**：验证码发送/校验请求体的目标字段由 `email` 改为渠道中立的 `destination`；仓库内邮箱表单、前端 API 与相关测试同步更新。
- 新增 `sms-code` 种子实例（`provider=mock`），使用独立 seed key，确保已有数据库也能获得该实例且删除后不会复活。
- 在 `authentication-plugin-core` 与宿主错误码中增加短信渠道失败语义：`INVALID_PHONE_NUMBER`、`SMS_SEND_FAILED`、`SMS_SEND_LIMIT_EXCEEDED`。
- 增加插件单测、仓储测试、发送器测试、宿主端点集成测试、种子测试与前端构建验证；更新 README 与本地联调说明。

## Capabilities

### New Capabilities

- `sms-code-authentication-plugin`: 短信验证码认证源的可观察行为，包括手机号定位本地账号、发送与校验验证码、mock 通道、通道配置隔离、限流、账号状态校验与敏感材料保护。

### Modified Capabilities

- `authentication-plugin-spi`: 验证码插件的渠道失败语义扩展，新增短信发送失败、手机号非法与发送限额耗尽的稳定错误码，并保持宿主统一映射。
- `user-directory`: 增加“非空手机号必须唯一映射本地账号”的约束，保证短信验证码按手机号定位用户时不存在歧义。

## Impact

- `authentication-plugin-core`：扩展 `PluginErrorCode`，不改变验证码插件接口签名。
- `user-directory`：为 `ud_account.phone` 增加部分唯一索引；现有查询接口不变。
- `authentication-plugin-sms-code`（新增）：插件实现、mock 发送器、私有表、自动装配、schema 与测试。
- `sso-server`：验证码请求 DTO 字段泛化、控制器取值调整、错误码映射、`sms-code` 种子、模块依赖与集成测试。
- `frontend`：验证码表单泛化、`/sms-code` 路由、邮箱与短信 API 字段同步；需重新构建静态产物。
- 配置与文档：`data/sms-outbox/` 加入忽略规则；README 增加 mock 通道与后续真实通道接入说明。
- 不影响：登录状态机、轨迹归属校验与消费、会话建立、CSRD 流程、密码/OIDC/SAML 插件。
