# Tasks

## 1. 契约与用户目录

- [x] 1.1 在 `authentication-plugin-core` 的 `PluginErrorCode` 增加 `INVALID_PHONE_NUMBER`、`SMS_SEND_FAILED`、`SMS_SEND_LIMIT_EXCEEDED`，并更新 `PluginErrorCodeTest`；运行 `mvn -pl authentication-plugin-core test` 验证默认 wire code 与枚举完整性。
- [x] 1.2 在宿主 `ErrorCode` 增加同名错误码与可读消息，确认 `AuthenticationCompletionService.resolveErrorCode` 能按 wire code 命中；补充/更新映射测试并运行 `mvn -pl sso-server -Dtest=AuthenticationCompletionServiceTest,GlobalExceptionHandlerTest test`。
- [x] 1.3 在 `UserDirectorySchemaInitializer` 增加 `idx_ud_account_phone` 部分唯一索引；更新 `JdbcUdAccountRepositoryTest` 或新增测试，验证重复非空手机号被拒绝、多个空手机号可共存；运行 `mvn -pl user-directory test`。
- [x] 1.4 在 README 的迁移说明中补充重复手机号预检查 SQL；在本地 `data/login-demo.db` 上执行并确认返回 0 行，避免建索引时启动失败。

## 2. 短信插件模块

- [x] 2.1 创建 `authentication-plugin-sms-code` Maven 模块（父工程、`authentication-plugin-core`、`user-directory`、`spring-jdbc`、Jackson、测试依赖），在根 `pom.xml` 增加模块、在 `sso-server/pom.xml` 增加依赖，并创建 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`；运行 `mvn -q -DskipTests package` 验证模块可编译装配。
- [x] 2.2 新增 `SmsCodeGenerator` 与 `SmsCodeHasher`，支持指定长度数字码、随机盐、SHA-256 哈希与常量时间比较；新增测试覆盖长度、前导零、错误码不匹配；运行 `mvn -pl authentication-plugin-sms-code -Dtest=SmsCodeGeneratorAndHasherTest test`。
- [x] 2.3 新增 `SmsCodeChallenge`、`SmsCodeChallengeRepository`、`JdbcSmsCodeChallengeRepository` 与 `sms_code_challenge` 建表/索引；新增 SQLite 测试覆盖保存、替换、查询、尝试次数累加、达到上限失效、原子消费与删除；运行对应仓储测试。
- [x] 2.4 新增 `SmsCodePluginConfig`，解析 `provider`、`phoneRegion`、验证码长度、TTL、重发冷却、单手机号/实例每日上限、尝试次数与 `messageTemplate`，并校验模板必须包含 `{code}`；新增测试覆盖默认值、非法值、缺失 provider、模板缺变量；运行 `SmsCodePluginConfigTest`。
- [x] 2.5 新增 `PhoneNumberNormalizer`，实现中国大陆 11 位规范化（去空格/连字符/括号、去 `+86`/`86` 前缀）与 `^1[3-9]\d{9}$` 校验；新增测试覆盖常见输入与非法输入；运行 `PhoneNumberNormalizerTest`。
- [x] 2.6 新增 `SmsCodeSender`、`SmsCodeMessage` 与 `MockSmsCodeSender`，把手机号、验证码、有效期、traceId 写入 `data/sms-outbox/` 一次性文件，写入失败抛 `SMS_SEND_FAILED`；新增测试验证文件内容、目录创建、失败路径与日志不含验证码；运行 `MockSmsCodeSenderTest`。
- [x] 2.7 实现 `SmsCodePlugin` 的 `sendCode` / `verifyCode`：轨迹绑定、手机号查询、账号状态、trace/手机号冷却、每日限额、哈希校验、尝试次数、原子消费与发送失败清理；新增测试对齐 `EmailCodePluginTest` 的全部场景；运行 `SmsCodePluginTest`。
- [x] 2.8 新增 `SmsCodePluginAutoConfiguration`，通过 `PluginBootstrap` 注入 `DataSource` 并初始化仓储；新增自动装配测试与 ArchUnit 测试，验证插件不依赖 `com.cu.sso.server..`；运行 `SmsCodePluginAutoConfigurationTest` 与 `SmsCodePluginArchitectureTest`。
- [x] 2.9 新增 `META-INF/authentication-plugin/system_plugin_sms_code/schema.json`，声明 provider/phoneRegion/验证码参数/限额/消息模板；在宿主 `PluginConfigSchemaParserTest` 增加加载断言，验证 pluginId、provider 选项、默认值与取值范围；运行该测试。
- [x] 2.10 在 README 增加“短信验证码插件”章节，记录 mock outbox 位置、配置字段、限额默认值与后续真实 Sender 接入点；按文档实际启动一次并核对字段与路径。

## 3. 宿主与前端接入

- [x] 3.1 将 `SendVerificationCodeRequest` / `ValidateVerificationCodeRequest` 的目标字段从 `email` 改为 `destination`，同步 `AuthenticateController` 取值；更新 `AuthenticateControllerVerificationCodeTest` 与相关 fixture，运行该测试验证发送/校验端点。
- [x] 3.2 在 `data.sql` 新增独立 seed key `auth-instances-sms-v1` 的 `sms-code` 实例（`provider=mock`、`display_order=5`、`user_field_mapping=phone`）；更新 `AuthenticationPluginInstanceSeedTest`，验证全新库与已有库都能得到实例且删除后不复活。
- [x] 3.3 把 `EmailCodeForm.vue` 泛化为 `VerificationCodeForm.vue`，按路由 props 提供 email/sms 文案与输入类型，新增 `/sms-code` 路由；将 `login.js` 的发送/校验参数改为 `destination`；运行 `npm run build` 验证静态产物生成。
- [x] 3.4 在 `.gitignore` 增加 `data/sms-outbox/`，并在 README 记录 mock 文件读取步骤与联调后清理要求；用 `git check-ignore data/sms-outbox/example.txt` 验证忽略生效。
- [x] 3.5 更新 README 的验证码端点字段说明（`destination` 取代 `email`）和短信登录闭环步骤；按文档走查字段名与实际请求一致。

## 4. 集成验证

- [x] 4.1 在仓库根目录运行 `mvn test`，确认全部模块测试通过。
- [x] 4.2 使用全新数据库启动服务，登录页选择 SMS Code Login，提交 `13900000003`，从 `data/sms-outbox/` 读取验证码并完成 `finish_first_auth` / `fetch_result`；确认会话只在轨迹消费后建立。
- [x] 4.3 回归邮箱验证码登录：确认 `destination` 字段变更后邮箱表单仍能发送、校验并完成登录；确认前端静态产物无旧 `email` 字段请求。
- [x] 4.4 在管理端创建/编辑短信实例，验证 schema 字段、provider=mock、非法配置拒绝与详情不返回敏感配置；确认列表接口不返回验证码或通道配置。
- [x] 4.5 检查一次完整短信登录的响应与应用日志，确认不含验证码明文、验证码哈希、完整手机号或通道密钥；确认数据库只保存哈希。
- [x] 4.6 通过测试或临时配置验证限流：同一 trace 冷却、同一手机号冷却、单手机号每日上限、实例全局每日上限分别返回预期错误码且不调用发送通道；确认未知手机号发送阶段返回统一成功、校验阶段拒绝。
