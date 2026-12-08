# Tasks

## 1. 通知契约与注册表

- [x] 1.1 在 `notification-plugin-core` 新增 `NotificationCategory` 枚举、`UserNotificationPlugin` 与 `SystemNotificationPlugin` 能力接口，保留 `NotificationPlugin` 作为公共元数据接口；运行 `mvn -pl notification-plugin-core test` 验证编译与既有测试通过。
- [x] 1.2 用 `UserNotificationMessage` 和 `SystemNotificationMessage` 替换原 `NotificationMessage`，明确系统消息收件人由宿主注入；更新核心模块引用并验证 `mvn -pl notification-plugin-core test` 通过。
- [x] 1.3 更新 `DefaultNotificationPluginRegistry.register`，拒绝既未实现用户能力也未实现系统能力的插件；补齐注册校验与能力推导单元测试，验证 `DefaultNotificationPluginRegistryTest` 通过。
- [x] 1.4 更新核心模块架构测试，确认能力接口和消息类型仍不依赖宿主类型；运行 `mvn -pl notification-plugin-core verify` 验证注释校验和架构测试通过。

## 2. 发送编排与全局设置

- [x] 2.1 将 `NotificationSettingRepository` 改为用户默认插件、系统默认插件、系统收件人三个键，并更新 JDBC 实现与建表注释；运行 `mvn -pl sso-server test -Dtest=JdbcNotificationSettingRepositoryTest` 验证读写和清空行为。
- [x] 2.2 在宿主 `ErrorCode` 新增 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED` 与 `NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED`；验证错误码相关测试通过。
- [x] 2.3 将 `NotificationService` 拆为 `sendUser` 与 `sendSystem` 两条路径，按类别解析默认插件、校验插件能力、注入系统收件人，并保持发送过程在无事务上下文中执行；运行 `mvn -pl sso-server test -Dtest=NotificationServiceTest` 验证。
- [x] 2.4 扩充 `NotificationServiceTest`，覆盖用户/系统默认源、双能力插件共用实例、不支持类别、系统收件人缺失、显式插件解析和事务边界；验证该测试全部通过。

## 3. 邮件与短信插件

- [x] 3.1 让邮件插件同时实现 `UserNotificationPlugin` 和 `SystemNotificationPlugin`，`requiresSystemRecipient()` 返回 true，两类发送委托给同一私有实现；运行 `mvn -pl notification-plugin-email test` 验证。
- [x] 3.2 为邮件插件补充系统通知测试，覆盖使用配置收件人发送、收件人缺失、收件人格式非法和 SMTP 失败映射；验证 `EmailNotificationPluginTest` 通过。
- [x] 3.3 让短信插件只实现 `UserNotificationPlugin`，确认其不参与系统默认选择；运行 `mvn -pl notification-plugin-sms test` 验证插件测试和架构测试通过。
- [x] 3.4 更新两个插件模块的自动配置测试与架构测试，确认插件仍只依赖 `notification-plugin-core`；运行 `mvn -pl notification-plugin-email,notification-plugin-sms verify` 验证。

## 4. 管理 API 与文档

- [x] 4.1 更新管理 DTO：插件目录增加支持类别、系统收件人需求和两个默认标记；设置视图返回两个默认插件与系统收件人；新增用户/系统默认请求记录；测试请求增加可选类别；验证 DTO 相关测试编译通过。
- [x] 4.2 更新 `NotificationSourceAdminService`：目录按插件能力输出，两个默认源独立设置和清空，系统默认校验收件人，测试发送按类别构造消息；运行 `NotificationSourceAdminServiceTest` 验证。
- [x] 4.3 更新 `NotificationSourceAdminController` 的默认设置与测试发送端点，替换原单默认 API；运行 `NotificationSourceAdminControllerTest` 验证请求/响应契约。
- [x] 4.4 更新管理测试夹具和种子数据，移除旧默认键与单默认 DTO 用法；运行 `mvn -pl sso-server test` 验证管理面相关测试全部通过。
- [x] 4.5 更新 `README.md` 通知章节，记录用户/系统两类能力、两个默认源、系统收件人和新错误码；对照已实现端点人工复核文档示例。

## 5. 管理前端

- [x] 5.1 更新 `frontend/admin/src/api.js`，接入用户默认、系统默认和按类别测试发送的新接口与字段；运行 `npm run build:admin` 验证构建通过。
- [x] 5.2 更新 `NotificationSourceView.vue`，在插件分组展示两个独立默认标记和设置/取消入口，插件不支持某类别时隐藏入口；运行 `npm run build:admin` 验证。
- [x] 5.3 在系统默认入口按 `requiresSystemRecipient` 展示收件人输入并回显当前值；验证构建通过并人工检查邮件与短信分组展示差异。
- [x] 5.4 改造测试发送弹窗，按插件能力推断或选择用户/系统类别，移除按 `system_notify_sms` 硬编码收件人的逻辑；运行 `npm run build` 验证登录端与管理端构建均通过。

## 6. 集成验证

- [x] 6.1 检索并清理旧契约残留：确认代码中不再引用 `NotificationMessage`、`default_notification_plugin_id` 和单默认 API；使用 `rg` 检查结果为空或仅剩迁移说明。
- [x] 6.2 运行 `mvn -q verify`，确认全量构建、单元测试和注释校验通过。
- [x] 6.3 在管理面完成集成冒烟：邮件同时设为用户与系统默认，分别执行用户通知和系统通知测试发送，验证系统收件人生效；将短信设为系统默认应返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`。
- [x] 6.4 验证默认源清空与禁用实例场景：清空系统默认后系统收件人一并清空，默认插件无启用实例时发送返回 `NOTIFICATION_SOURCE_NOT_ENABLED`。

## Workflow follow-up

- 按项目评审要求完成评审后归档该变更。
- 归档后确认主 specs 中的通知能力描述与实现一致。
