# Tasks

## 1. 契约模块与构建骨架

- [x] 1.1 新建 `notification-plugin-core` 模块，落地 `NotificationPlugin`、`NotificationPluginRegistry`、`DefaultNotificationPluginRegistry`、`NotificationMessage`、`NotificationPluginInstanceView`、`NotificationPluginException`、`NotificationErrorCode`、`NotificationPluginBootstrap`；验证：模块编译通过，契约测试覆盖注册表按插件标识查找。
- [x] 1.2 在根 `pom.xml` 增加三个新模块，在 `sso-server/pom.xml` 增加对 core、email、sms 的依赖；验证：`mvn -q -DskipTests compile` 成功。
- [x] 1.3 为 `notification-plugin-core` 增加架构测试，禁止引用 `sso-server` 类型；验证：`mvn -pl notification-plugin-core test` 通过。
- [x] 1.4 在 README 补充通知插件族、模块列表和“新增一个通知渠道”的 SPI 扩展说明；验证：README 中的模块名与根 `pom.xml` 一致，示例接口与 core 源码签名一致。

## 2. 宿主持久化与运行时解析

- [x] 2.1 在 `sso-server/src/main/resources/db/schema.sql` 增加 `notification_plugin_instance`、`notification_setting` 和启用唯一索引；验证：仓储集成测试在临时 SQLite 库执行建表脚本并查询 `sqlite_master`，确认两张表和索引存在。
- [x] 2.2 新增通知源实体、`NotificationPluginInstanceRepository` 与 JDBC 实现；验证：仓储测试覆盖插入、更新、删除、`findAllIncludingDisabled` 和 `findEnabledByPluginId`。
- [x] 2.3 验证单启用不变量：同一插件直接插入第二个 `enabled=1` 实例必须被数据库拒绝，服务层必须映射为 `NOTIFICATION_SOURCE_ALREADY_ENABLED`；验证：仓储测试和服务测试各覆盖一次。
- [x] 2.4 新增默认插件设置仓储与读写；验证：测试覆盖设置、读取、切换和清空默认插件。
- [x] 2.5 实现 `NotificationService`：显式插件、默认插件、未知插件、无启用实例、默认未配置的错误映射；验证：单测覆盖四条解析路径和未预期异常归一。
- [x] 2.6 保证通知发送不在宿主数据库事务内执行外部 I/O；验证：使用伪插件断言发送调用时没有活动事务，或 `Propagation.NOT_SUPPORTED` 测试通过。
- [x] 2.7 在宿主 `ErrorCode` 增加通知错误码并映射插件错误；验证：错误码测试覆盖 `INVALID_NOTIFICATION_RECIPIENT`、`NOTIFICATION_SEND_FAILED`、`NOTIFICATION_SOURCE_ALREADY_ENABLED`。

## 3. 邮件插件

- [x] 3.1 实现 `EmailNotificationConfig` 与 `META-INF/notification-plugin/system_notify_email/schema.json`，字段覆盖 SMTP 连接、认证、超时和发件人；验证：schema 解析测试通过，secret 密码字段没有默认值。
- [x] 3.2 实现 SMTP 发送器，支持 SSL、STARTTLS、超时、UTF-8、发件人名称和单收件人；验证：单测用 fake `JavaMailSender` 覆盖 465/587、主题/正文和超时属性。
- [x] 3.3 实现邮箱格式校验与失败映射；验证：非法邮箱不触发发送并返回 `INVALID_NOTIFICATION_RECIPIENT`；SMTP 失败返回 `NOTIFICATION_SEND_FAILED`，错误与日志不含主机、密码或收件人。
- [x] 3.4 增加自动装配与架构测试，确认插件可被宿主发现且不引用宿主类型；验证：`mvn -pl notification-plugin-email test` 通过，Spring 上下文能获取 `NotificationPlugin` Bean。
- [x] 3.5 在 README 补充邮件插件字段和“测试发送需要真实 SMTP”的说明；验证：文档字段与 schema 一致。

## 4. 短信插件

- [x] 4.1 实现 `SmsNotificationConfig`、provider 校验、手机号规范化与 `META-INF/notification-plugin/system_notify_sms/schema.json`（provider 仅 mock）；验证：配置测试覆盖合法号码、`+86` 前缀、非法号段和未支持 provider。
- [x] 4.2 实现 `SmsProviderSender` 与 `MockSmsProviderSender`，写入 `data/notification-sms-outbox/`；验证：测试断言每次发送生成独立文件，文件包含收件人、正文和发送时间。
- [x] 4.3 实现发送失败与收件人非法映射；验证：写入失败返回 `NOTIFICATION_SEND_FAILED`，非法手机号返回 `INVALID_NOTIFICATION_RECIPIENT` 且不写 outbox。
- [x] 4.4 增加自动装配与架构测试；验证：`mvn -pl notification-plugin-sms test` 通过，插件可被发现且不引用宿主类型。
- [x] 4.5 把 `data/notification-sms-outbox/` 加入 `.gitignore`；验证：执行一次 mock 发送后 `git status` 不出现 outbox 文件。
- [x] 4.6 在 README 标注 mock 仅用于本地开发，并说明未来真实 provider 的扩展方式；验证：文档与 schema 的 provider 选项一致。

## 5. 管理 API

- [x] 5.1 新增 `NotificationPluginConfigSchemaCatalog` 并复用 `PluginConfigSchemaParser`；验证：插件目录测试覆盖 schema 可用、缺失和非法三种状态。
- [x] 5.2 实现通知插件目录、通知源列表、创建、详情、修改和删除接口；验证：控制器测试覆盖创建即禁用、实例标识冲突、插件未加载、配置校验失败和身份不可变。
- [x] 5.3 实现启用/禁用接口和单启用判定；验证：测试覆盖首个启用成功、第二个拒绝、重复操作幂等、约束异常映射。
- [x] 5.4 实现默认插件设置接口和悬空警告数据；验证：测试覆盖设置成功、无启用实例拒绝、切换实例保持默认和清空默认。
- [x] 5.5 实现测试发送接口，允许对禁用实例执行；验证：测试覆盖禁用实例发送成功且状态不变、插件未加载、非法收件人和发送失败。
- [x] 5.6 验证新管理接口受 `X-Admin-Token` 保护；验证：无令牌返回 401，未配置令牌返回 503，公开登录接口不受影响。

## 6. 管理端前端

- [x] 6.1 在 `frontend/admin/src/api.js` 增加通知插件、通知源、默认插件和测试发送 API；验证：`npm run build:admin` 成功。
- [x] 6.2 新增“通知源管理”标签页和按插件分组的视图，展示默认徽标、当前启用实例和默认不可用警告；验证：本地启动管理页，两个插件分组和默认状态正确渲染。
- [x] 6.3 实现分组内新建、编辑、测试、删除和行内启用/禁用；验证：手动走通“新建禁用 -> 测试 -> 停用旧配置 -> 启用新配置”，冲突开关置灰并提示先停用。
- [x] 6.4 重新构建管理端静态产物到 `sso-server/src/main/resources/static/frontend/admin`；验证：从宿主访问 `/frontend/admin/` 能看到新页面，旧登录页不受影响。
- [x] 6.5 在 README 补充通知源管理页的使用步骤和默认源说明；验证：文档步骤与实际页面一致。

## 7. 集成验证

- [x] 7.1 执行 `mvn -q verify -Dcheckstyle.skip=true`，确认新模块、宿主和既有认证/应用测试全部通过；通知代码 checkstyle 已通过，既有非通知代码的 Javadoc 违规按用户决定另开清理。
- [x] 7.2 启动服务，使用管理令牌验证插件目录、创建默认禁用、启用第一个成功、启用第二个被拒绝、测试发送写 outbox；验证：接口响应与 outbox 文件符合契约。
- [x] 7.3 通过服务层集成测试设置默认插件后调用未指定 `pluginId` 的发送，验证默认插件解析生效；同时验证未设置默认和默认插件无启用实例的错误码。
- [x] 7.4 检查响应与日志不含 SMTP 密码、短信密钥、收件人明文和消息正文；验证：测试发送失败场景的响应/日志抽查。
- [x] 7.5 回归公开登录与既有认证源/应用管理接口，确认行为未变化；验证：现有端到端脚本或手工 smoke 通过。

## Workflow follow-up

- 按项目评审要求完成变更评审后归档该 change。
- 归档后验证 `openspec/specs/` 中新增的四个 capability 内容完整。
