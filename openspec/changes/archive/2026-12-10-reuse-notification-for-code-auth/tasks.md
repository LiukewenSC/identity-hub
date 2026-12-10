# Tasks

> 上一版“三模块 + 宿主 NotificationPortAdapter”的实现已完成。本清单按两模块结构重写：保留已完成的 schema/`deliveryMode`/种子/文档改动，新增 `notification` 运行时抽离、统一桥接和旧模块清理任务。

## 1. 保留的已完成基础

- [x] 1.1 `visibleWhen` schema 解析、codec 条件求值和管理端条件字段已完成；运行 `mvn -pl sso-server test -Dtest=PluginConfigSchemaParserTest,PluginConfigAttributesCodecTest` 验证。
- [x] 1.2 邮件/短信认证插件的 `deliveryMode` 解析、模式路由和 schema 条件字段已完成；运行 `mvn -pl authentication-plugin-email-code,authentication-plugin-sms-code test -Dtest=EmailCodePluginConfigTest,ConfigModeEmailCodeSenderTest,SmsCodePluginConfigTest,ConfigModeSmsCodeSenderTest` 验证。
- [x] 1.3 种子 `deliveryMode=own`、README 和登录流程文档的 notification 模式说明已完成；运行 `mvn -pl sso-server test -Dtest=AuthenticationPluginInstanceSeedTest` 验证。

## 2. `notification` 运行时抽离

- [x] 2.1 新增 `notification` 模块，迁移 `NotificationPluginInstance`、`NotificationPluginInstanceRepository`、MyBatis 实现/entity/mapper 和实例 Mapper 持久化配置；加入根 `pom.xml`；运行 `mvn -pl notification -am test` 验证模块可构建。
- [x] 2.2 在 `notification` 中实现 `NotificationInstanceResolver`，按通知插件 ID 返回 `NotificationPluginInstanceView`；补充启用实例、无实例、禁用实例测试；运行 `mvn -pl notification test -Dtest=NotificationInstanceResolverTest`。
- [x] 2.3 将 `NotificationPluginRegistry` 和 `NotificationPluginBootstrap` 装配迁入 `notification` 自动装配，确保通知插件仍能注入 bootstrap；补充 registry 装配测试；运行 `mvn -pl notification test`。
- [x] 2.4 更新 `sso-server` POM 和 import，删除本地通知实例仓储/注册表装配，拆分实例 Mapper 与设置 Mapper 扫描路径；保留 `NotificationService`、`NotificationSettingRepository` 和管理面；运行 `mvn -pl sso-server -am test -Dtest=NotificationServiceTest,NotificationSourceAdminServiceTest`。
- [x] 2.5 将 `MybatisNotificationPluginInstanceRepositoryTest` 迁移到 `notification`，更新 `NotificationServiceTest`、`NotificationAdminTestFixture` 和仓储测试的 import；运行相关测试。
- [x] 2.6 更新根 `README.md` 模块树，加入 `notification`，移除旧桥接模块；检查文档中的模块引用与路径。

## 3. `authentication-notification-bridge` 统一桥接

- [x] 3.1 新增 `authentication-notification-bridge` 模块和 POM，加入根与 `sso-server` POM；实现 `AuthenticationNotificationBridge` 同时实现 `EmailCodeNotificationSender` 和 `SmsCodeNotificationSender`，内部使用 `NotificationInstanceResolver` + `NotificationPluginRegistry` + `UserNotificationPlugin`；运行 `mvn -pl authentication-notification-bridge -am -DskipTests compile`。
- [x] 3.2 实现邮件/短信消息映射和 `NotificationPluginException` 到认证错误的映射；新增测试覆盖两渠道、无启用实例、插件未加载、收件人非法、发送失败、未预期异常；运行 `mvn -pl authentication-notification-bridge test`。
- [x] 3.3 增加统一桥接自动装配（按通知运行时顺序加载；宿主缺失 resolver/registry 时不注册），验证两个认证插件的 `ObjectProvider` 都能拿到同一个桥接 Bean；运行 auto-configuration 测试。
- [x] 3.4 更新 `sso-server` 集成测试 `EmailCodeNotificationIntegrationTest` 和 `SmsCodeNotificationIntegrationTest`，改用新 `notification` 运行时和统一桥接；覆盖邮件/短信 notification 闭环、无启用实例和插件未加载的 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`；运行对应测试。
- [x] 3.5 更新根 `README.md` 和设计说明中的桥接模块名称、依赖方向与 `NotificationService` 边界；验证文档模块树和链接。

## 4. 删除旧桥接与端口

- [x] 4.1 删除 `notification-bridge-core`、`email-code-notification-bridge`、`sms-code-notification-bridge` 模块及根/`sso-server` POM 条目；运行 `mvn -q -DskipTests compile` 验证依赖图。
- [x] 4.2 删除 `NotificationPort`、`NotificationDispatch`、`NotificationDispatchException`、`NotificationPortAdapter` 及对应测试；用 `rg` 检查无残留引用；运行 `mvn -q -DskipTests compile`。
- [x] 4.3 清理旧模块名在 README、设计说明、测试和配置中的引用；用 `rg "notification-bridge-core|email-code-notification-bridge|sms-code-notification-bridge|NotificationPortAdapter"` 验证无残留。

## 5. 全量验证

- [x] 5.1 使用本地 MySQL 环境变量运行 `mvn -q verify`，验证全量构建、单测和 checkstyle 通过。
- [x] 5.2 使用全新数据库手工验证短信 notification 模式：创建并启用 `system_notify_sms` 实例，切换 `sms-code` 到 notification，从 `data/notification-sms-outbox/` 取码完成登录；停用通知源后确认 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`；切回 own 不填 `provider` 确认 `provider: REQUIRED`，填写后保存成功。
- [x] 5.3 确认邮件 notification 模式由集成测试覆盖，不需要真实 SMTP；检查响应、异常和日志不含 SMTP/provider 密钥、收件人和正文。

## Workflow follow-up

- Archive the change after implementation and review are complete.
