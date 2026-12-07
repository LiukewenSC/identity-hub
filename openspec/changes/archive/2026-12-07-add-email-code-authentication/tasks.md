# Tasks

## 1. Core 验证码契约

- [x] 1.1 新增 `VerificationCodeRequest`（实例视图、destination、可选 code），并在 `PluginContractViewTest` 中验证字段不可变与空值行为
- [x] 1.2 新增 `VerificationCodeAuthenticationPlugin` 接口，默认 `authType=INLINE`，在 `DefaultPluginRegistryTest` 中验证可按插件标识注册与查找
- [x] 1.3 扩展 `PluginErrorCode`，加入验证码无效、过期、超限、重发过快、邮件发送失败、邮箱格式非法六个取值，并验证默认错误码映射

## 2. 宿主端点与完成编排

- [x] 2.1 新增 `SendVerificationCodeRequest`、`ValidateVerificationCodeRequest`、`SendVerificationCodeResponse` DTO，并验证请求/响应 JSON 字段与前端约定一致
- [x] 2.2 扩展宿主 `ErrorCode` 六个验证码相关取值，并在 `AuthenticationCompletionServiceTest` 中验证字符串错误码可映射到宿主枚举
- [x] 2.3 在 `AuthenticationCompletionService` 增加 `requestVerificationCode`，验证发送阶段只校验轨迹、不消费轨迹、不写认证结果
- [x] 2.4 在 `AuthenticationCompletionService` 增加 `completeVerificationCode`，验证校验成功回填轨迹、失败不写入身份、事务回滚时挑战状态不残留
- [x] 2.5 在 `AuthenticateController` 增加 `send_verification_code` 与 `validate_verification_code` 端点，验证实例不存在/停用、插件未注册、插件类型不匹配、轨迹失效与重放请求均被拒绝
- [x] 2.6 增加宿主集成测试：发送成功不消费轨迹，校验成功后 `finish_first_auth` 能消费轨迹并推进状态机

## 3. 邮箱验证码插件模块

- [x] 3.1 新建 `authentication-plugin-email-code` 模块并加入根 `pom.xml` 与 `sso-server/pom.xml`，验证 `mvn -q -pl authentication-plugin-email-code -am compile` 通过
- [x] 3.2 实现 `EmailCodePluginConfig`，解析 SMTP 与验证码参数并支持默认值，单测覆盖合法配置、缺字段、非法端口、SSL/STARTTLS 两种组合
- [x] 3.3 实现挑战模型、`JdbcEmailCodeChallengeRepository` 与 `email_code_challenge` 建表，SQLite 测试覆盖覆盖写入、重发重置、过期查询与原子消费
- [x] 3.4 实现 `EmailCodeGenerator` 与哈希工具，单测验证验证码长度/字符集、明文不落库、相同验证码不同盐得到不同哈希
- [x] 3.5 实现 `EmailCodeSender` 与 `SmtpEmailCodeSender`，单测验证 465/SSL 与 587/STARTTLS 属性、超时、发件人解析和发送失败异常映射，不建立真实网络连接
- [x] 3.6 实现 `EmailCodePlugin.sendCode`，单测覆盖未知邮箱统一成功、账号锁定/停用/归档不发送、重发冷却、重发覆盖旧验证码、SMTP 失败清理挑战行
- [x] 3.7 实现 `EmailCodePlugin.verifyCode`，单测覆盖正确验证码一次性消费、错误尝试累计、超限失效、过期、邮箱不匹配与账号状态变化
- [x] 3.8 增加 `EmailCodePluginAutoConfiguration` 与 `initialize(PluginBootstrap)`，验证应用上下文可创建插件、自动建表且插件不引用宿主包

## 4. 前端邮箱验证码页面

- [x] 4.1 在 `frontend/src/api/login.js` 增加发送与校验验证码 API，验证 URL、请求体与 CSRF 参数与后端一致
- [x] 4.2 新增 `frontend/src/views/EmailCodeForm.vue` 与 `/email-code` 路由，验证邮箱步骤、验证码步骤、重发倒计时、错误提示与返回入口
- [x] 4.3 修改 `LoginPage.vue` 使用 `begin_first_auth` 返回的 `locationURL` 进入内联页面，验证密码登录仍进入密码页
- [x] 4.4 在认证源列表补充邮箱图标并执行 `npm run build`，验证构建产物写入 `sso-server/src/main/resources/static/frontend/login`

## 5. 种子实例、配置与文档

- [x] 5.1 在 `data.sql` 增加 `email-code` 种子实例，验证启动后 `list_first_authns` 返回该实例且不泄露 attributes
- [x] 5.2 扩展 `AppProperties` 与 `DataInitializer`，从 `data/email-code-config.json` 注入 SMTP 配置，单测验证仅空配置时合并、已有控制台配置不被覆盖
- [x] 5.3 增加 `.gitignore` 条目与 `data/email-code-config.example.json` 模板，验证真实配置文件不出现在 `git status`
- [x] 5.4 为 `ud_account.email` 增加可空唯一索引，验证 user-directory 测试通过且演示种子无重复邮箱
- [x] 5.5 更新 `README.md` 与 `docs/登录流程完全指南.md`，说明邮箱验证码配置字段、启动步骤与插件扩展方式，验证文档中的命令与字段和实现一致

## 6. 集成验证与真实 SMTP 联调

- [x] 6.1 执行 `mvn test`，验证全部模块测试通过，包括架构测试与宿主集成测试
- [x] 6.2 执行 `mvn -q -DskipTests package`，验证可执行 jar 构建成功
- [x] 6.3 启动服务并用本地假 SMTP/测试配置走通页面发送与校验，验证会话只在 `finish_first_auth` 后建立
- [x] 6.4 阻塞等待用户填写 `data/email-code-config.json` 与测试账号邮箱；真实发送邮件后由用户提供验证码，完成登录并检查 session、trace 消费与 CSRF 行为

## Workflow follow-up

- 实现与真实 SMTP 联调完成后，按项目评审要求归档 change。
