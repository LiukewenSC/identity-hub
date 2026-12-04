# Tasks

## 1. 基线与准备

- [x] 1.1 确认基线：运行 git status --porcelain 与 mvn -q compile；验证：编译通过，且除 openspec/changes/add-code-documentation/ 下的规划文件外无意外改动
- [x] 1.2 建立 @since 映射：对每个文件运行 git log --diff-filter=A --follow --format=%ad --date=short -- 文件路径 取最早日期；验证：抽查 LoginState、LoginFlowEngine、SecuritySSOFilter 三个文件，日期与 git log 输出一致
- [x] 1.3 记录注释前基线：git ls-files src/main/java | xargs wc -l；验证：输出为 90 个文件、约 5058 行，用于交付时对比新增行数

## 2. exception 与启动类（4 个文件）

- [x] 2.1 为 BusinessException、ErrorCode、LoginStateException 补类级注释、字段注释与构造方法注释，ErrorCode 每个错误码常量逐个注释；验证：每个常量有注释，mvn -q compile 通过
- [x] 2.2 为 LoginDemoApplication 补类级注释（main 属样板不写方法注释）；验证：类级注释含 @author kewen 与 @since，mvn -q compile 通过

## 3. model：枚举与通用结构（8 个文件）

- [x] 3.1 为 AuthType、TraceStatus、LoginStage 补类级与枚举常量注释；LoginStage 必须写明 next() 依赖 ordinal 顺序推进、LOGIN_COMPLETE 触发会话建立、FINISHED 表示一次性消费完成；验证：每个枚举常量有注释，mvn -q compile 通过
- [x] 3.2 为 KeyValue、ApiResult、LoginSteps、CrossSiteRedirectDirective、SpCodePayload 补类级、字段与方法注释（访问器跳过）；验证：字段全覆盖，mvn -q compile 通过

## 4. model：实体（8 个文件）

- [x] 4.1 为 LoginState、LoginSession、AuthTrace 补注释：ID 前缀 LS_ 与 SS_、时间字段单位与 TTL 来源、spCodePayload 的 JSON 序列化语义、checkApplicationPermission 只写不读、require2Fa 不经 LoginSteps 暴露等按查证结果写；验证：LoginState 的 18 个字段逐个有注释，mvn -q compile 通过
- [x] 4.2 为 EnterpriseAuth、OAuthApplication、OAuthCode、UdAccount、AuthInfoDto 补类级与字段注释；验证：字段全覆盖，mvn -q compile 通过

## 5. repository（14 个文件）

- [x] 5.1 为 7 个仓储接口补类级与方法注释，说明聚合根、方法语义与 Optional 返回含义；验证：每个接口方法有注释，mvn -q compile 通过
- [x] 5.2 为 7 个 Jdbc 实现补类级注释、SQL 与列映射说明及私有映射方法注释；验证：mvn -q compile 通过

## 6. plugin（10 个文件）

- [x] 6.1 为插件 SPI 与数据对象补注释：AuthRequest、AuthResult、AuthenticationPlugin、InlineAuthenticationPlugin、PasswordValidateResult、PasswordValidationService、PluginRegistry；验证：接口方法语义全覆盖，mvn -q compile 通过
- [x] 6.2 为默认实现补注释：DefaultPluginRegistry、MockOidcPlugin、PasswordPlugin，说明注册发现与 traceId 消费方式；验证：mvn -q compile 通过

## 7. application（4 个文件）

- [x] 7.1 为 ApplicationPlugin、ApplicationPluginRegistry、DefaultApplicationPluginRegistry、OAuth2ApplicationPlugin 补注释，重点说明 CSRD 生成契约与授权码回跳参数；验证：字段与方法全覆盖，mvn -q compile 通过

## 8. service 接口与结果对象（6 个文件）

- [x] 8.1 为 LoginService、OAuthService 两个接口补类级与方法注释，说明各方法对应的登录阶段与前置条件；验证：每个方法有注释，mvn -q compile 通过
- [x] 8.2 为 BeginAuthResult、ListAuthResult、LoginInitResult、DefaultPasswordValidationService 补注释；验证：字段与方法全覆盖，mvn -q compile 通过

## 9. service/impl 核心（5 个文件）

- [x] 9.1 为 LoginFlowEngine 补类级、字段与私有方法中文注释，现有英文注释保留不译，补充中文 Javadoc 说明状态机语义；验证：mvn -q compile 通过
- [x] 9.2 为 LoginServiceImpl 补注释，覆盖 initLoginState、beginAuth、validatePassword、finishAuth、fetchResult、undoStep1Authn、logout 的流程语义与阶段前置条件；验证：所有 public 方法有注释，mvn -q compile 通过
- [x] 9.3 为 OAuthServiceImpl 与 SpCodeCipher 补注释，说明令牌交换流程与 sp_code 加解密格式；验证：mvn -q compile 通过
- [x] 9.4 为 SessionCookieManager 补注释，说明会话 cookie 的读写、清理与 TTL 来源；验证：mvn -q compile 通过

## 10. filter、resolver 与 config（9 个文件）

- [x] 10.1 为 CachedBodyFilter、CachedBodyRequestWrapper、CsrfFilter、SecuritySSOFilter 补注释，说明请求体缓存、CSRF 校验范围、SSO authorize 入口与过滤器注册顺序（以 WebMvcConfig 为准）；验证：mvn -q compile 通过
- [x] 10.2 为 LoginStateParam、LoginStateResolver 补注释，说明参数解析、登录态加载与过期校验语义；验证：mvn -q compile 通过
- [x] 10.3 为 AppProperties、DataInitializer、WebMvcConfig 补注释，说明配置前缀、各 TTL 字段与初始化逻辑；验证：字段全覆盖，mvn -q compile 通过

## 11. controller 与 DTO（22 个文件）

- [x] 11.1 为 controller/dto 下 14 个 DTO 补类级与字段注释，说明请求与响应契约字段含义，访问器跳过；验证：14 个文件字段全覆盖，mvn -q compile 通过
- [x] 11.2 为 AuthenticateController、LoginAuthController、LoginDataController、LoginResultController、LoginStateController、OAuthController、PortalController、GlobalExceptionHandler 补注释，端点方法写明路径、阶段前置条件与副作用，异常处理器写明错误码到响应的映射；验证：所有 public 端点方法有注释，mvn -q compile 通过

## 12. 交付验证与跳过清单

- [x] 12.1 汇总跳过清单：逐条列出未写业务语义的声明、查证路径与结论（含文件与证据；checkApplicationPermission 与 require2Fa 已查实，应写事实性注释而非跳过）；验证：清单每条附文件路径与 grep 证据
- [x] 12.2 执行最终编译与增量校验：mvn -q compile；git diff -U0 过滤出以 + 开头且去空白后不以 //、/*、*、*/ 开头的行必须为空；验证：两条命令输出符合预期
- [x] 12.3 抽查 10 个文件的类级注释：核对 @author kewen 与 @since 日期同 git log 一致；验证：10 个全部一致
- [x] 12.4 运行 openspec validate add-code-documentation --strict；验证：校验通过
