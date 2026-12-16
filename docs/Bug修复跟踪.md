# Bug 修复跟踪

本文档登记非需求变动类缺陷的发现、修复方案与解决状态，用于跟踪项目 Bug 的处理情况。

## 记账规则

- 每次修复 Bug（代码扫描发现、联调/测试发现、线上问题等，不含需求变动）时，必须在同一变更中向本文档追加条目；暂缓未修的也在发现时登记，后续修复时更新原条目状态，不重复建条。
- 需求/行为变更走 OpenSpec（`openspec/changes/`），不在此记账；若一次变更同时含需求与 Bug 修复，只登记 Bug 部分。
- 编号为 `BUG-NNN`，按登记顺序顺延，不复用、不跳号（跳号须注明原因）。
- 每条包含：发现日期、级别（High/Medium/Low）、位置、现象与根因、修复方案（暂缓时写原因与再次处理触发条件）、验证方式、状态。
- 状态取值：`已修复`、`暂缓`、`待确认`。修复完成但未随代码提交验证的，验证一栏须如实注明（例如 MySQL 契约测试未在本机跑）。
- 不得记录密钥、令牌、口令、验证码等敏感信息；位置只写代码路径与行号区间（行号会漂移，以路径为准）。
- 规则来源：`AGENTS.md`「变更与文档指针」节。

## 汇总

| 编号 | 来源 | 级别 | 问题 | 状态 |
|---|---|---|---|---|
| BUG-001 | 审计扫描 H1 | High | 净化器 Iterable 分支无限递归且先全量序列化再查大小 | 已修复 |
| BUG-002 | 审计扫描 H2 | High | 已登录会话快速授权路径无任何审计记录 | 已修复 |
| BUG-003 | 审计扫描 M1 | Medium | 敏感键过滤漏检（verifyCode/otp/captcha/apiKey 等） | 已修复 |
| BUG-004 | 审计扫描 M2 | Medium | 邮箱/手机掩码不覆盖 Number 等非字符串值 | 已修复 |
| BUG-005 | 审计扫描 M3 | Medium | 记录入口只吞 RuntimeException，Error 穿透业务方 | 已修复 |
| BUG-006 | 审计扫描 M4 | Medium | 分页参数静默纠正，非法页码不被明确拒绝 | 已修复 |
| BUG-007 | 审计扫描 M5 | Medium | X-Forwarded-For 空段/unknown 占位符原样透传 | 已修复（部分，见条目） |
| BUG-008 | 审计扫描 M6 | Medium | 登录流事件从不填认证源实例 | 已修复 |
| BUG-009 | 审计扫描 M7 | Medium | 跳转回调失败事件 traceId 恒为空 | 已修复 |
| BUG-010 | 审计扫描 M8 | Medium | 第一步账号拒绝事件归属错误（恒空或误记复用会话用户） | 已修复 |
| BUG-011 | 审计扫描 M9 | Medium | 禁用/不存在认证源的尝试无审计 | 已修复 |
| BUG-012 | 审计扫描 M10 | Medium | 发码端点配置类异常绕过审计成 500 | 已修复 |
| BUG-013 | 审计扫描 M11 | Medium | 审计构造在 recorder 防护之外，可反转已成功业务 | 已修复 |
| BUG-014 | 审计扫描 M12 | Medium | 参数绑定失败落兜底 500 而非 400 | 已修复 |
| BUG-015 | 审计扫描 M13 | Medium | 审计表过滤列无索引，全表扫描 | 已修复 |
| BUG-016 | 审计扫描 M14 | Medium | 新增准入行以父级实例 ID 冒充目标标识 | 已修复 |
| BUG-017 | 审计扫描 M15 | Medium | 成功事件带魔术字符串结果码 | 已修复 |
| BUG-018 | 审计扫描 L1 | Low | 调度器关停竞态，间隙入队事件成孤儿且不计数 | 已修复 |
| BUG-019 | 审计扫描 L2 | Low | 调度器发布失败不计数、Error 使循环停摆 | 已修复 |
| BUG-020 | 审计扫描 L3 | Low | 审计配置无上限，极端值延后到运行时爆发 | 已修复 |
| BUG-021 | 审计扫描 L4 | Low | 仓储守卫报错不列合法取值 | 已修复 |
| BUG-022 | 审计扫描 L5 | Low | 查询集合含 null 元素生成空 IN 子句 | 已修复 |
| BUG-023 | 审计扫描 L6 | Low | 多值过滤无数量上限可膨胀 SQL | 暂缓 |
| BUG-024 | 审计扫描 L7 | Low | 消费端不复净化，直投/重放载荷原样落库 | 暂缓 |
| BUG-025 | 审计扫描 L8 | Low | 前端审计页请求竞态，慢响应覆盖新页 | 暂缓 |
| BUG-026 | 审计扫描 L9 | Low | 详情抽屉错误被页级提示遮住，显示误导文案 | 暂缓 |
| BUG-027 | 审计扫描 L10 | Low | 前后端时间边界语义不一致、`from>=to` 静默空页 | 暂缓 |
| BUG-028 | 审计扫描 L11 | Low | 留存清理多实例同 cron 齐删 | 暂缓 |
| BUG-029 | 审计扫描 L12 | Low | 一行未知枚举值毒化含该行的整页查询 | 暂缓 |
| BUG-030 | 审计扫描 L13 | Low | 无会话登出记 SUCCESS，可无界刷审计 | 暂缓 |
| BUG-031 | 审计扫描 L14 | Low | 撤销第一步事件无 IP/User-Agent/路径 | 已修复 |
| BUG-032 | 审计扫描 L15 | Low | DLQ 监控间隔亚毫秒被截断为 0 周期忙循环 | 已修复 |
| BUG-033 | 审计扫描 L16 | Low | DLQ 深度未知当 0，误报恢复掩盖积压 | 已修复 |
| BUG-034 | 审计扫描 L17 | Low | DLQ 调度遇非 Runtime 异常静默停摆 | 已修复 |
| BUG-035 | 审计扫描 L18 | Low | `clientIp(null)` 直接 NPE | 已修复 |
| BUG-036 | 审计扫描 L19 | Low | 强制改密事件虚设，目录语义与实现不符 | 暂缓 |
| BUG-037 | 审计扫描 L20 | Low | Pre-MVC 过滤器拒绝（401/403）无审计事件 | 暂缓 |
| BUG-038 | 审计扫描 L21 | Low | 管理登出本地回退吊销会话无审计 | 暂缓 |
<| BUG-039 | RBAC 扫描 H1 | High | 菜单授权全量替换静默丢失未表示授权与半选 read | 已修复 |
| BUG-040 | RBAC 扫描 H2 | High | 非平台管理员可重置 platform-admin 持有者口令接管平台 | 已修复 |
| BUG-041 | RBAC 扫描 M1 | Medium | 系统应用实例详情读绕过分工、非密钥配置可直读 | 已修复 |
| BUG-042 | RBAC 扫描 M2 | Medium | 未绑定功能菜单对零授权用户可见、与空集承诺不符 | 已修复 |
| BUG-043 | RBAC 扫描 M3 | Medium | 路由守卫对深链初始导航不生效 | 已修复 |
| BUG-044 | RBAC 扫描 L1 | Low | 内置写判定重复三路装载主体（经完整预览判定） | 已修复 |
| BUG-045 | RBAC 扫描 L2 | Low | 内置系统解析失败吞异常原因、DB 故障误报 403 无线索 | 已修复 |
| BUG-046 | RBAC 扫描 L3 | Low | 选择器选项逻辑双份重复且 systemId 未校验、菜单映射双写 | 已修复 |
| BUG-047 | RBAC 扫描 L4 | Low | handler 方法 Javadoc 缺 param/return 与成文规范不符 | 暂缓 |
| BUG-048 | RBAC 扫描 L5 | Low | 侧栏只认两级结构、与路由守卫扁平口径不一致 | 已修复 |
| BUG-049 | RBAC 扫描 L6 | Low | RBAC 验收脚本只打印不断言、种子不可重跑、清空无恢复兜底 | 已修复 |
| BUG-059 | 测试发现（portal-application-launch 联调） | Low | SAML 应用 live-e2e 脚本仍调用已删除的 validate_password 端点 | 已修复 |
| BUG-060 | 文件存储合并复查 | Low | 头像/图标上传按钮未按操作显隐，弱授权用户可见可点但必 403 | 已修复 |
| BUG-061 | 三线合并复查 | Low | 应用授权页应用标识与插件名展示字段无数据来源，恒为空白 | 已修复 |
| BUG-062 | 初始化联调发现 | Low | MySQL 客户端搬家后初始化脚本仍按旧路径找客户端且报错文案误导 | 已修复 |
| BUG-063 | 登录页图标联调发现 | Low | 登录页认证源未展示插件默认图且 SAML/短信回退占位同图标 | 已修复 |

## 详情

### 2026-12-15 审计功能代码扫描批次（BUG-001～BUG-038）

来源：`ocr_delegate` 代码扫描（基线为审计提交父提交 `684494c`），High 与关键 Medium 已逐项原文复核；以下已修复项均于 2026-12-15 在本地验证（定向测试全过，MySQL 契约类需固定 MySQL 实例未跑），暂缓项为当时评估影响面过大未动。

#### BUG-001（H1，High，已修复）净化器递归与大小上限可被绕过

- 位置：`host/identity-hub-audit-impl/.../internal/sanitize/AuditSanitizer.java`
- 现象/根因：`Iterable` 分支递归只增深度不查上限，且先把净化结果全量序列化再查 8KB；深度嵌套或自引用列表可在请求线程上无限递归耗尽栈/内存，宽幅详情的序列化与字节检查同样滞后于构造。
- 修复：遍历期引入全容器共享的节点/字节预算（`TraversalBudget`，节点 ≤200、估算字节 ≤8KB，任一超限即停止下潜并返回截断标记）；深度检查覆盖 Map/Iterable/数组全部入口；保留序列化后大小检查作兜底。
- 验证：`AuditSanitizerTest` 新增自引用列表终止性测试、用例全过。

#### BUG-002（H2，High，已修复）快速授权路径无审计

- 位置：`host/identity-hub-sso-impl/.../kernel/application/service/ApplicationAuthorizationService.java`
- 现象/根因：已有 SSO 会话的快速路径在 `requireAccess` 拒绝与放行签发全程不写审计（对照的 `LoginServiceImpl.fetchResult` 路径有记录），最常见的复用准入/拒绝不落审计，违反 `openspec/specs/audit-log/spec.md` 应用准入拒绝场景。
- 修复：服务注入 `AuditRecorder`，拒绝时先记 `app.access.denied`（DENIED + `APP_ACCESS_DENIED` 结果码）再抛异常，放行时在 CAS 成功后记 `app.authorization.issued`；记录辅助整体兜底，审计故障不改变授权结果。
- 验证：`ApplicationAuthorizeControllerTest` 新增拒绝/放行两条审计断言，全过。

#### BUG-003（M1，Medium，已修复）敏感键过滤漏检

- 位置：`AuditSanitizer.java`
- 现象/根因：仅靠片段 `verificationcode/smscode/emailcode` 与精确键 `code` 匹配，`verifyCode`、`otpCode`、`captcha`、`apiKey`、`privateKey`、`authCode`、`pass.word`（标点打断片段）均不命中，验证码/密钥材料可原样入 `detailJson`。
- 修复：归一化剥离全部非字母数字字符；片段补充 `verification/verifycode/otp/totp/captcha/passcode/apikey/privatekey/secretkey/authcode`；精确键补充 `pin/otp/captcha`。
- 验证：`AuditSanitizerTest` 新增扩展敏感键用例，全过。

#### BUG-004（M2，Medium，已修复）PII 掩码只覆盖字符串分支

- 位置：`AuditSanitizer.java`
- 现象/根因：`{"phone":13812345678}` 等 Number 值原样返回，其他标量走 `String.valueOf` 分支也不掩码。
- 修复：掩码判定统一到 `maskIfNeeded`，Number 且键为 phone/mobile 时按数字串掩码，其余标量同走掩码口径。
- 验证：`AuditSanitizerTest` 新增数字手机号掩码断言（`138****5678`），全过。

#### BUG-005（M3，Medium，已修复）记录入口 Error 穿透

- 位置：`host/identity-hub-audit-impl/.../internal/DefaultAuditRecorder.java`
- 现象/根因：只捕获 `RuntimeException`，净化产生的 `StackOverflowError` 等 `Error` 穿透到业务调用方，违反 `AuditRecorder`“不抛”契约（与 BUG-001 联动）。
- 修复：改捕获 `Throwable` 只记日志（动作名 + 异常类型，不记详情内容）。
- 验证：`DefaultAuditRecorderTest` 新增 sanitizer 抛 `StackOverflowError` 时 `record` 不抛的用例，全过。

#### BUG-006（M4，Medium，已修复）分页静默纠正

- 位置：`host/identity-hub-audit-api/.../AuditQuery.java`、`host/identity-hub-audit-impl/.../internal/query/DefaultAuditQueryService.java`
- 现象/根因：紧凑构造器把 `page<=0→1`、`size<=0→20`，`?page=0` 返回 200 首页而非明确拒绝，并使查询服务的非法分页校验失效，违反 spec 深分页场景“明确拒绝、不静默回退”。
- 修复：构造器只规范化集合（并过滤 null 元素，见 BUG-022），分页原样保留；新增错误码 `INVALID_PAGE`，查询服务对 `page<1` 显式抛验证失败。
- 验证：`DefaultAuditQueryServiceTest` 新增 `page=0/size=0` 拒绝断言，全过。

#### BUG-007（M5，Medium，已修复（部分））转发头空段/占位符透传

- 位置：`host/identity-hub-audit-api/.../AuditClientIp.java`
- 现象/根因：`split(",")[0].trim()` 不校验，`", 1.2.3.4"` 返回空串、`unknown`/任意伪造字符串直通。可信代理前提已在类注释与 `docs/审计.md` 明示，故定性为“前提无强制 + 空段缺陷”。
- 修复：逐段取首个非空且非 `unknown`（忽略大小写）的段，全不命中回退远端地址。IP 格式校验与可信代理名单强制未做，直连暴露场景仍须靠部署约束，残留风险见类注释。
- 验证：`AuditClientIpTest` 新增空段/`unknown` 用例，全过。

#### BUG-008（M6，Medium，已修复）登录流事件不填认证源

- 位置：`host/identity-hub-sso-impl/.../kernel/login/service/LoginServiceImpl.java`
- 现象/根因：`recordAuthnEvent` 从不设置 `authnSourceInstanceId`，第一/第二步、登录完成、会话复用、撤销、账号拒绝等事件按认证源过滤（spec 要求）查不到。
- 修复：按动作推导来源——第二步取 step2、其余取 step1，登录完成/改数事件取最后一步来源，失败且登录态未写入时回查轨迹，会话复用取绑定会话首步来源，撤销事件使用清空前留住的 step1 来源；准入类事件刻意不填，避免误归因。
- 验证：`LoginSecondAuthServiceTest` 撤销用例新增来源与 IP 断言，全过。

#### BUG-009（M7，Medium，已修复）跳转回调失败事件 traceId 恒空

- 位置：`host/identity-hub-sso-impl/.../kernel/authentication/api/RedirectCallbackController.java`
- 现象/根因：三个失败 catch 均传 `traceId=null`；completion 层已解析轨迹标识但不随异常带出（成功路径正确）。实例不存在时来源亦为空。
- 修复：失败时借契约保证只读的 `resolveTraceId` 再解析一次补齐 traceId（失败即空并记日志）；`auth` 未加载时来源回落路径上的认证源实例标识。
- 验证：既有 `RedirectCallbackControllerTest` 全过（该测试 mock 的 `resolveTraceId` 桩在失败回填时二次调用返回同一值）。

#### BUG-010（M8，Medium，已修复）账号拒绝事件归属错误

- 位置：`LoginServiceImpl.java`（`finishFirstAuth` 捕获处、`recordAccountRejected`）
- 现象/根因：第一步账号拒绝在 `setUserId` 之前抛错，catch 用 `state.getUserId()`：全新登录恒空，step-up 时误记复用会话的另一个人。
- 修复：归属改取轨迹身份（`userIdFromTrace`），`recordAccountRejected` 增加 userId/traceId 参数，第一步失败事件同步用轨迹身份。
- 验证：定向测试全过；轨迹回查失败时安全回落空归属，不改变原异常。

#### BUG-011（M9，Medium，已修复）认证源装载失败无审计

- 位置：`host/identity-hub-sso-impl/.../kernel/authentication/api/AuthenticateController.java`
- 现象/根因：`loadEnabledInstance/loadPlugin`/类型不符发生在 try 之外直接抛错，对禁用/不存在认证源的尝试不留痕。
- 修复：装载与类型校验纳入 try；失敗事件来源回落路径实例标识，实例未加载成功也不丢来源。
- 验证：既有凭据/验证码端点测试全过。

#### BUG-012（M10，Medium，已修复）发码端点异常口径不一致

- 位置：`AuthenticateController.java`（`sendVerificationCode`）
- 现象/根因：只捕获 `IdentityHubException`，配置解析/存储类 `RuntimeException` 绕过记录成 500 无事件；凭据端点有兜底，口径不一致。
- 修复：补 `RuntimeException` 兜底（结果码 `INTERNAL_ERROR`）后原样抛出，与凭据端点同口径。
- 验证：既有端点测试全过。

#### BUG-013（M11，Medium，已修复）审计构造可反转已成功业务

- 位置：`LoginServiceImpl.java`、`AuthenticateController.java`、`RedirectCallbackController.java`、门户 `PortalController.java`、快速路径（BUG-002 同批）
- 现象/根因：命令构造（`apply`+`build`）在 recorder 防护之外；成功记录位于失败映射 try 内时，构造异常可把已 CAS 成功的登录反转成 FAILURE 并改写原异常，违反 spec「审计通道故障不得改变业务结果」。
- 修复：每个记录辅助方法整体 `try/catch (Throwable)` 只记日志。
- 验证：定向测试全过。

#### BUG-014（M12，Medium，已修复）参数绑定失败落 500

- 位置：`host/identity-hub-sso-impl/.../kernel/web/error/GlobalExceptionHandler.java`
- 现象/根因：`category=FOO`、日期格式、`page=abc`、`/events/abc` 的参数绑定失败无类型不匹配处理 → 兜底 500 `INTERNAL_ERROR` + 堆栈日志，而非 400。
- 修复：新增 `MethodArgumentTypeMismatchException` 处理（当前 Spring 7 包名 `org.springframework.web.method.annotation`）返回 400 `BAD_REQUEST`。
- 验证：`GlobalExceptionHandlerTest` 新增用例（400 + `BAD_REQUEST`），全过。

#### BUG-015（M13，Medium，已修复）审计表缺过滤索引

- 位置：`relation/sql/schema.sql`（`audit_event` 表）
- 现象/根因：仅 6 个索引，`action/outcome/application_instance_id/authn_source_instance_id/ip/result_code` 无索引，留存期内全表扫描（含 count 查询）。
- 修复：补 6 个复合索引（各过滤列 + `occurred_at`）。项目无自动迁移、改表删库重建，已有库需重建或手工加索引。
- 验证：SQL 仅追加索引无表结构变更；MySQL 契约测试未在本机跑（见批次说明）。

#### BUG-016（M14，Medium，已修复）创建类端点目标语义错误

- 位置：`apps/identity-hub-admin-web/.../application/ApplicationAccessAdminController.java`
- 现象/根因：新增准入行以父级 `instanceId` 作 `APPLICATION_ACCESS` 目标，违反 spec「目标 MUST 标识被操作对象本身、不得以父级容器冒充」，且为同批清理中唯一漏改的创建类端点。
- 修复：`@Audited` 改为显式 `targetIdParam=""`（创建时无自身标识，与其余创建端点口径一致）。
- 验证：`AdminAuditTargetSemanticsTest` 全过。

#### BUG-017（M15，Medium，已修复）成功事件魔术结果码

- 位置：`host/identity-hub-authentication-impl/.../internal/service/AuthenticationFailureRecorderAdapter.java`
- 现象/根因：`session.auto_locked` 成功事件带无任何错误定义来源的结果码 `ACCOUNT_AUTO_LOCKED`，违反 spec「成功路径不产生结果码」。
- 修复：删除该 `resultCode` 赋值。
- 验证：全仓 grep 无其他引用；定向测试全过。

#### BUG-018（L1，Low，已修复）调度器关停竞态

- 位置：`host/identity-hub-audit-impl/.../internal/dispatch/AuditDispatcher.java`
- 现象/根因：`closed` 检查与 `offer` 非原子，关停间隙入队事件被孤儿化且不计数。
- 修复：关停置位与入队共用互斥锁；停机后滞留队列数计入丢弃计数。
- 验证：`DefaultAuditRecorderTest` 全过。

#### BUG-019（L2，Low，已修复）发布失败不计数、Error 停摆

- 位置：`AuditDispatcher.java`
- 现象/根因：发布失败不进 `droppedCount()`；非 `RuntimeException` 穿透使单线程调度循环永久终止且无日志。
- 修复：发布捕获改 `Throwable`，失败递增丢弃计数并告警，循环继续。

#### BUG-020（L3，Low，已修复）审计配置无上限

- 位置：`host/identity-hub-audit-impl/.../internal/config/AuditProperties.java`
- 现象/根因：`queueCapacity/drainTimeout/retention` 只有下限，极值迟至运行时伤害（预分配巨数组、零超时、巨型删除 LIMIT）。
- 修复：整数项加 `@Max`（队列 10 万、留存天数 3650、批量 1 万、批数 1000），排空时限加 `@AssertTrue`（须为正且 ≤60s）。

#### BUG-021（L4，Low，已修复）守卫报错不列合法值

- 位置：`host/identity-hub-audit-impl/.../internal/repository/AuditRepositoryGuard.java`
- 现象/根因：非法/未实现 provider 时错误信息不指出合法取值，违反 spec「错误信息 MUST 指出合法取值」。
- 修复：错误信息拼接枚举合法值列表并注明当前仅 MYSQL 实现。
- 验证：`AuditRepositoryGuardTest` 新增合法值断言，全过。

#### BUG-022（L5，Low，已修复）null 元素空 IN

- 位置：`host/identity-hub-audit-api/.../AuditQuery.java`
- 现象/根因：集合含 `{null}` 时仓储层生成空 `IN ()` 致查询失败。
- 修复：紧凑构造器复制集合时过滤 null 元素。

#### BUG-023（L6，Low，暂缓）多值过滤无数量上限

- 位置：`apps/identity-hub-admin-web/.../audit/AuditEventAdminController.java`、`DefaultAuditQueryService.java`
- 现象/根因：数千个重复 `action=` 参数可膨胀 SQL。
- 暂缓原因：上限阈值与对应错误码/契约需先定口径（与 BUG-006 同批分页契约相关），避免随手定值后返工。再次处理触发：审计查询接口做契约收紧时一并加上限与测试。

#### BUG-024（L7，Low，暂缓）消费端不复净化

- 位置：`host/identity-hub-audit-impl/.../internal/consume/AuditEventListener.java`、`model/AuditEventPayload.java`、`repository/MybatisAuditRepository.java`
- 现象/根因：绕过 `AuditRecorder` 的直投/重放载荷未经净化原样落库并回显，超长字段可毒化进死信。
- 暂缓原因：消费端复净化改变载荷处理契约，需评估主题版本与重放兼容，属消息契约变更。再次处理触发：审计主题做版本演进或出现直投先例时。

#### BUG-025（L8，Low，暂缓）前端请求竞态

- 位置：`frontend/admin/src/views/AuditEventsPage.vue`
- 现象/根因：无请求序号/Abort，慢响应覆盖新页；深分页被拒后页码已前进、内容仍旧页。
- 暂缓原因：前端改动需 `npm run build` 并提交产物、并在浏览器验证，作为独立前端变更处理。再次处理触发：下次改审计前端页面时一并处理。

#### BUG-026（L9，Low，暂缓）详情抽屉吞错误

- 位置：`frontend/admin/src/views/AuditEventsPage.vue`
- 现象/根因：详情失败只设页面级 alert（被抽屉遮住），抽屉展示误导性「未加载到详情」。
- 暂缓原因：同 BUG-025，随前端批次处理。

#### BUG-027（L10，Low，暂缓）时间边界语义不一致

- 位置：`AuditEventsPage.vue`、`AuditQuery.java`、`MybatisAuditRepository.java`
- 现象/根因：前端结束秒与后端独占上界不一致，边界秒事件漏查；`from>=to` 不校验静默空页。
- 暂缓原因：边界语义涉及前后端契约（前端传闭区间秒、后端独占上界）与校验错误码，需前后端一并定口径。再次处理触发：审计查询契约收紧批次（同 BUG-023）。

#### BUG-028（L11，Low，暂缓）留存清理多实例齐删

- 位置：`apps/identity-hub-starter/src/main/resources/application-prod.yml`、`host/identity-hub-audit-impl/.../internal/retention/AuditRetentionCleaner.java`
- 现象/根因：多实例同一 cron 无锁齐删，实际删除量为配置上限 ×N。
- 暂缓原因：需要分布式锁或选主机制，属基础设施变更而非单点修复。再次处理触发：多实例生产部署前。

#### BUG-029（L12，Low，暂缓）未知枚举值毒化整页

- 位置：`MybatisAuditRepository.java`、`DefaultAuditQueryService.java`
- 现象/根因：一行坏数据（手工改库/枚举改名存量）使含该行的整页查询失败。
- 暂缓原因：跳行、占位还是整页报错涉及数据可见性语义，需定策略并考虑存量枚举治理。再次处理触发：审计存储出现枚举演进或脏数据先例时。

#### BUG-030（L13，Low，暂缓）无会话登出刷审计

- 位置：`LoginServiceImpl.java`（登出记录）、门户 `PortalController.java`
- 现象/根因：匿名反复调用登出可无界刷审计事件、挤占 handoff 队列（队列丢弃按 FULL 策略，不影响其他事件的已入队部分，但计数与噪声上升）。
- 暂缓原因：是否保留匿名登出事件、是否限流属语义/策略决策。再次处理触发：登出审计口径复审时。

#### BUG-031（L14，Low，已修复）撤销事件无客户端上下文

- 位置：`LoginServiceImpl.java`（`undoStep1Authn`）、审计上下文辅助
- 现象/根因：记录时传 `request=null`，为链上唯一无 IP/User-Agent/路径的事件。
- 修复：`LoginService.undoStep1Authn` 接口增加 `HttpServletRequest` 参数，控制器透传，撤销事件补齐客户端上下文（细节见 BUG-008 的来源留存）。
- 验证：`LoginSecondAuthServiceTest` 撤销用例新增 IP 与来源断言，全过。

#### BUG-032（L15，Low，已修复）DLQ 间隔亚毫秒忙循环

- 位置：`host/identity-hub-mq-impl/.../mq/MqDlqMonitor.java`、`MqProperties.java`
- 现象/根因：500µs 被 `toMillis()` 截断为 0，形成 0 周期调度锤管理面。
- 修复：启动校验拒绝小于 1ms 的配置；调度改用纳秒间隔避免截断。

#### BUG-033（L16，Low，已修复）DLQ 深度未知当 0

- 位置：`MqDlqMonitor.java`
- 现象/根因：队列属性为 null 或计数非 Number 时按 0 处理，误报「recovered」掩盖真实积压并污染上次深度基线。
- 修复：不可解析深度记为未知（-1），只告警该主题深度未知，不更新基线、不报恢复；字符串数字尝试解析。

#### BUG-034（L17，Low，已修复）DLQ 调度静默停摆

- 位置：`MqDlqMonitor.java`
- 现象/根因：非 `RuntimeException` 抛出后 `scheduleWithFixedDelay` 永久取消该周期任务且无日志。
- 修复：单主题检查与整轮检查均捕获 `Throwable` 只记日志，保证后续周期继续。
- 验证：`MqDlqMonitorTest` 全过。

#### BUG-035（L18，Low，已修复）工具方法 NPE

- 位置：`host/identity-hub-sso-impl/.../kernel/audit/AuditRequestContexts.java`
- 现象/根因：公开 `clientIp(null)` 直接 NPE（当前无外部调用者，属潜在缺陷）。
- 修复：入参为 null 返回 null。

#### BUG-036（L19，Low，暂缓）强制改密事件虚设

- 位置：`LoginFlowEngine.java`（`needChangePassword` 恒 false）、`LoginServiceImpl.java`、`PortalController.java`
- 现象/根因：`password_change.required` 永不触发，`completed` 实际为门户自助改密，与 `docs/审计.md` 事件目录语义不符。
- 暂缓原因：根源在登录流改密需求本身未落地（产品/流程问题），审计层单删事件名牵涉文档目录与后续实现预期。再次处理触发：强制改密需求立项或事件目录修订时。

#### BUG-037（L20，Low，暂缓）Pre-MVC 拒绝无事件

- 位置：`apps/identity-hub-admin-web/.../web/AdminSessionFilter.java`、`CsrfFilter.java`、`AuditWebInterceptor.java`
- 现象/根因：拦截器 `preHandle` 未执行的 401/403 写端点尝试不可见，结果码写入请求属性成孤儿。
- 暂缓原因：需要在过滤器层补审计，涉及过滤器链结构与会话属性清理时机，属结构性改动。再次处理触发：管理端安全审计增强时。

#### BUG-038（L21，Low，暂缓）登出回退路径无事件

- 位置：`apps/identity-hub-admin-web/.../AdminAuthController.java`（本地回退分支）
- 现象/根因：`redirectUri` 为空的本地回退直接吊销内部 admin 会话，无任何审计记录。
- 暂缓原因：须确认该回退路径的事件语义（动作名/归属）并补记录点，与 BUG-037 同属管理端未覆盖路径，宜一并设计。再次处理触发：同 BUG-037。

### 2026-12-15 管理端 RBAC 代码扫描批次（BUG-039～BUG-049）

- 发现日期：2026-12-15；来源：对 `87aea7e` 管理端 RBAC 接入提交做 diff 与调用链评审；修复随变更 `fix-admin-rbac-review-findings`（含 OpenSpec 规格同步），前端产物已重建。

#### BUG-039（H1，High，已修复）菜单授权全量替换丢失未表示授权

- 位置：`frontend/admin/src/views/PermissionSystemDetailPage.vue`（保存路径）、`host/identity-hub-permission-impl/.../DefaultGrantService.java`（`replaceRoleGrants` 整表替换）、`relation/sql/data.sql`
- 现象/根因：保存只从菜单树勾选反推授权，而 `department.read`、`authz-role.read`、`authz-function.read`、`authz-grant.read`、`authz-menu.read` 五项无任何菜单/BUTTON 节点承载，整表替换后被静默删除；父菜单半选（取消一个按钮）时其 `read` 也不进全选集合，于是对话框无法表达只读角色。
- 修复：保存集合合并全选与半选节点，并保留快照授权中未被任何节点表示的操作（`*` 先按目录展开后只留未表示部分）；`BuiltinSeedGuardTest` 新增种子操作覆盖断言（五项进显式豁免名单），防新增功能再次出现不可表示操作。
- 验证：`BuiltinSeedGuardTest` 通过且负例验证（临时移出一项豁免能精确报出缺口）；前端构建通过。未做真实浏览器对话框往返实测（以构建与代码路径核对为准）。

#### BUG-040（H2，High，已修复）非平台管理员可重置平台持有者口令

- 位置：`apps/identity-hub-admin-web/.../user/UserAdminController.java`（`reset-password`/`credential-enable`）、`UserAdminService.java`、`AdminFunctionInterceptor.java`
- 现象/根因：种子授 hr-admin 对 `user` 的 `*`，域层重置密码无平台持有者守卫（归档/锁定/禁用有最后持有者守卫但形状不适用口令重置），hr-admin 可重置平台管理员口令后以其身份登录，绕过内置写保护的分工隔离。
- 修复：拦截器新增目标-操作者守卫——目标为 `platform-admin` 有效持有者时，重置密码与凭据启停仅限持有者本人操作；种子授权矩阵不变，HR 为普通用户重置口令不受影响。
- 验证：`AdminFunctionInterceptorTest` 新增四例（非持有者重置/开关持有者凭据拒绝且业务未调用、非持有者重置普通用户放行、持有者互重置放行）全过。

#### BUG-041（M1，Medium，已修复）系统应用实例详情读绕分工

- 位置：`apps/identity-hub-admin-web/.../application/ApplicationPluginInstanceAdminController.java`（详情）、`AdminFunctionInterceptor.java`（`resolveFunction`）
- 现象/根因：按实例切换 `system-application-access` 只覆盖准入控制器，实例详情仍按 `application-instance.read` 判定，plugin-admin 可直读系统应用（identity-hub-admin/portal）的非密钥配置，与系统应用列表独占划分不一致；写路径已有域层系统应用保护。
- 修复：实例控制器读路径在目标为系统应用时改判 `system-application-access.read`；写路径保持声明功能以保留域层 `SYSTEM_PROTECTED` 错误语义。
- 验证：`AdminFunctionInterceptorTest` 新增三例（系统详情拒绝且服务未调用、普通实例放行、系统实例更新仍按声明功能判定）全过。

#### BUG-042（M2，Medium，已修复）未绑定菜单对零授权用户可见

- 位置：`host/identity-hub-permission-impl/.../DefaultPermissionEvaluationService.java`（`filterNode`，脏空放行）、`relation/sql/data.sql`（登录策略/系统设置无绑定规划菜单）
- 现象/根因：无功能绑定的 MENU 在过滤中直接放行成节点，零功能授权用户可获得这两个规划页面，与规格"无授权返回空集"承诺冲突（`admin-console` 旧场景甚至特意祝福了仅含规划页分组的呈现）。
- 修复：过滤对无功能绑定 MENU/BUTTON/EXTERNAL 失败关闭，仅 DIRECTORY 在存在可见后代时呈现；规格同步改写（含 `admin-console` 场景）。规划页种子行保留，待功能落地时绑定后重新可见。
- 验证：`DefaultPermissionEvaluationServiceTest` 新增三例（未绑定三类节点隐藏、仅含未绑定子节点的目录消失、零授权空树）及旧用例同步更新，全过。

#### BUG-043（M3，Medium，已修复）路由守卫对深链初始导航不生效

- 位置：`frontend/admin/src/router/index.js`（守卫在未加载时放行）、`AdminApp.vue`（`router.isReady` 后才加载权限且不重导航）
- 现象/根因：初始导航完成时权限未加载，守卫放行一切；外壳随后直接呈现深链页面，不可达页面驻留（后端接口仍 403）。
- 修复：权限视图写入（含加载失败置空）后 `router.replace(route.fullPath)` 重跑守卫再打开外壳。
- 验证：前端构建通过，代码路径核对（审计角色深链落首个可见菜单、零授权落空状态页）；未做真实浏览器深链实测。

#### BUG-044（L1，Low，已修复）内置写判定重复装载主体

- 位置：`AdminFunctionInterceptor.java`（`isPlatformAdmin` 经完整预览判定）、`PermissionEvaluationService.java`
- 现象/根因：判持有者走 `previewByUserId`，其内部三路各装载一次主体，叠加前置 `hasOperation` 后单请求装载四次；且接口只有按工号装载，无法按会话主键直读。
- 修复：接口新增 `listSubjectsByUserId`（语义镜像 `previewByUserId`，不可用用户空集失败关闭），拦截器判持有者（及 BUG-040 守卫）统一用它（会话无 userId 时回落按工号）。
- 验证：`DefaultPermissionEvaluationServiceTest` 新增三例（一致性/不可用空集/系统停用空集）、拦截器测试全过。

#### BUG-045（L2，Low，已修复）内置系统解析失败吞异常原因

- 位置：`AdminFunctionInterceptor.java`（`builtinOrForbidden`）
- 现象/根因：捕获全部异常只抛无因果 403，DB 故障表现为全体权限不足且无法定位。
- 修复：失败关闭不变，捕获后只记录异常类名的 warn（不记可能含请求明细的异常消息）。
- 验证：`AdminFunctionInterceptorTest` 全过，全量 `mvn verify`（含 Checkstyle）通过。

#### BUG-046（L3，Low，已修复）选择器重复实现与 systemId 未校验

- 位置：`ApplicationAccessSelectionController.java`、`PermissionSelectionController.java`、`AdminAuthController.java` 与 `PermissionSystemAdminController.java` 的 `toMenuTreeResp`
- 现象/根因：用户/部门选项与关键字过滤、菜单树响应映射各有两份逐字重复；`PermissionSelectionController` 路径 `systemId` 未使用未校验，任意拼错值都返回全局选项。
- 修复：选项投影单点到共用 `SelectionOptionsAdminService`（两控制器只保留端点与标注）；菜单映射单点到 `MenuTreeResp.from(MenuNode)`；`systemId` 做存在性校验后再返回。
- 验证：`SelectionOptionsApiTest` 更新构造并新增系统不存在拒绝用例全过；`toMenuTreeResp` 与重复 `contains` 均只剩一处。

#### BUG-047（L4，Low，暂缓）handler Javadoc 与成文规范口径不一致

- 位置：`apps/identity-hub-admin-web` 各控制器 handler 方法（新增的选择器端点在列）
- 现象/根因：新 handler 用单行 Javadoc 实现，缺 `@param/@return`，与注释规范"public/跨层 API 须写全三件套"（且明示 checkstyle 仅为下限）不符；但 checkstyle 显式放行缺失标签，且存量控制器全为单行风格，单改新增四处会另类化。
- 暂缓原因：需全量补齐 handler Javadoc 或修订规范与 checkstyle 对齐，属独立的规范收敛工作，不宜混入本次安全修复。再次处理触发：注释规范修订或 handler Javadoc 专项清扫时。

#### BUG-048（L5，Low，已修复）侧栏只认两级结构与守卫不一致

- 位置：`frontend/admin/src/components/layout/AdminSidebar.vue`（只渲染 DIRECTORY→MENU）、`frontend/admin/src/permissions.js`（守卫扁平展开）
- 现象/根因：顶层 MENU 与嵌套 DIRECTORY 的后代页面在守卫放行却在侧栏消失（菜单服务对层级无约束，经管理界面即可建出该结构）。
- 修复：侧栏改按顶层祖先分组扁平化（嵌套后代归入顶层目录、顶层 MENU 自成条目），高亮同步，两端口径一致。
- 验证：前端构建通过，代码路径核对；未做浏览器建菜单实测。

#### BUG-049（L6，Low，已修复）验收脚本无断言与种子不可重跑

- 位置：`relation/script/verify_roles.py`、`verify_replace_grants.py`、`seed_test_users.sql`
- 现象/根因：`verify_roles.py` 宽捕获只截断打印、全程只打印不断言且恒零退出码，验收靠肉眼；`verify_replace_grants.py` 先清空审计角色授权再恢复，中断即留下无授权角色且硬编码 ID 无警示；`seed_test_users.sql` 裸 INSERT 重跑即失败。
- 修复：期望权限矩阵断言（状态码/操作数/分组）+ 失败清单 + 非零退出，解析失败与网络不可达计为失败项；清空脚本恢复进 finally 且文件头注明仅限全新种子库；种子三表改 `INSERT IGNORE`。
- 验证：两脚本 `py_compile` 通过，期望逻辑用合成矩阵探针验证（正确零失败、错误报项），不可达环境干净以非零码退出；种子在真实 MySQL 临时库连跑两次成功且行数不变（临时库已清理）。全量登录矩阵未对运行中实例实跑。

### 2026-12-15 文件存储变更全量构建发现（BUG-050）

#### BUG-050（Low，已修复）审计自动配置测试断言未随 BUG-021 文案同步

- 位置：`host/identity-hub-audit-impl/src/test/java/com/cu/identityhub/host/audit/AuditAutoConfigurationTest.java`
- 现象/根因：BUG-021 修复把 `AuditRepositoryGuard` 的拒绝文案扩展为包含合法取值列表（`...; legal values: MYSQL, ELASTICSEARCH, SLS; only MYSQL is implemented`），但 `rejectsUnimplementedProviderAtStartup` 仍用 `hasRootCauseMessage` 精确匹配旧全串，导致 `mvn verify` 在干净代码上假红、掩盖真实回归。
- 修复：断言改为 `hasRootCauseMessageContaining` 匹配稳定前缀；运行时行为（拒绝未实现 provider 并在文案中列出合法值）不变。
- 验证：`AuditAutoConfigurationTest` 全过；随后全量 `mvn verify` 通过（见文件存储变更记录）。

### 2026-12-15 文件存储代码扫描批次（BUG-051～BUG-058）

来源：`ocr_delegate` 文件存储能力代码扫描（M1–M4、L1–L5）；已逐项核对原文后按「M1–M4 全修 + L2–L4 + L5 finally 清理」范围修复。明确未做并暂缓的扫描项：`ImageFileResponses` 双份抽取（无合规共享落点）、`file_blob` 代理主键对齐 design（需 MySQL 契约验证）、通用孤儿清扫任务（design 已立项为后续变更）、bizType 字面量下沉（模块边界决策）、非法 `provider` 值改 String 守卫、前端图片校验三处重复（后端为权威裁决）。

#### BUG-051（M1，Medium，已修复）门户任意用户头像端点

- 位置：`apps/identity-hub-portal-web/.../portal/user/PortalAvatarController.java`、`PortalAvatarService.java`
- 现象/根因：`GET /users/{userId}/avatar` 只要通过门户会话过滤器即可读取任意用户头像，服务注释把「能进入会话」等同资格；前端从未使用该路径（只用 `/users/me/avatar`），是无授权的死端点。
- 修复：删除该端点，服务层收敛为 `currentAvatarMetadata(session)` 只解析会话本人，删除按他人 ID 的解析入口。
- 验证：`PortalAvatarControllerTest` 全过（含新增 `otherUserAvatarEndpointDoesNotExist` 断言已登录访问他人路径返回 404，取流用例改走 `/users/me/avatar`）。

#### BUG-052（M2，Medium，已修复）取流两段式重复解析

- 位置：门户 `PortalApplicationService`、`PortalAvatarService`，管理端 `ApplicationPluginInstanceAdminService`、`UserAdminService` 及各自 Controller
- 现象/根因：端点先查元数据定响应头、写出时再二次解析取流：门户图标端点每次请求两次执行 `listEnabled + evaluateAll` 全量准入判定；头部 ETag 与响应体来自两次结果，两次之间更换文件可致头体不一致。
- 修复：服务层取流方法改为接收已解析的 `fileId`（元数据的 id），端点首查后透传，准入/归属判定只执行一次。
- 验证：`PortalApplicationListTest` 新增 `evaluateAll` 仅调用一次的断言，`PortalAvatarControllerTest`、`AdminFileControllerTest` 全过。

#### BUG-053（M3，Medium，已修复）策略校验与逐字段回退矛盾

- 位置：`host/identity-hub-file-impl/.../config/FileProperties.java`、`storage/FilePolicyResolver.java`
- 现象/根因：`Policy.maxSizeBytes` 的 `@Min(1)` 使只配置 `allowed-content-types` 的策略在绑定校验时直接启动失败，与 resolver「配置与内置逐字段合并、缺失字段回退内置默认」的设计矛盾。
- 修复：去掉该 `@Min`（`<=0` 按未配置由 resolver 回退处理），保留 `Database` 硬上限的 `@Min`（有非零默认值）。
- 验证：新增 `FilePolicyResolverTest` 3 用例全过（只配类型回退默认上限、只配上限回退默认类型、部分配置 Bean Validation 无违规）；`FileStorageGuardTest` 全过。

#### BUG-054（M4，Medium，已修复）门户顶栏头像不刷新

- 位置：`frontend/portal/src/App.vue`、`frontend/portal/src/views/ProfilePage.vue`
- 现象/根因：顶栏头像只在会话检查时赋值，个人信息页更换头像后只刷新本页 `me`，无通知顶栏，顶栏显示旧头像直至整页刷新/重新登录。
- 修复：更换成功后派发 `portal-avatar-changed` 事件（带新头像文件 ID），`App.vue` 监听并更新头像引用（URL 按文件 ID 换版，浏览器自然取新图）。
- 验证：`npm run build:portal` 成功，生成产物包含新事件名；无前端自动化测试，靠手工联调确认。

#### BUG-055（L2，Low，已修复）死字段 declaredSizeBytes

- 位置：`host/identity-hub-file-api/.../file/StoreFileCommand.java` 及三处调用方
- 现象/根因：声明大小字段全仓无读取方（三处调用仍传 `file.getSize()`），实际裁决从未使用。
- 修复：删除该字段及全部传参（契约测试构造同步更新）。
- 验证：全仓 grep 无 `declaredSizeBytes` 残留；file-impl Local 契约测试全过。

#### BUG-056（L3，Low，已修复）孤儿文件回收不完整

- 位置：`host/identity-hub-application-impl/.../DefaultApplicationInstanceManagementService.java`、`apps/identity-hub-admin-web/.../ApplicationPluginInstanceAdminService.java`
- 现象/根因：删除应用实例时未删除其图标文件（替换/清除路径有提交后回收），就绪元数据永久残留为孤儿；管理员对系统应用上传图标先落盘、后被域服务拒绝，同样产生孤儿。
- 修复：`delete` 在删行后按既有 `deleteIconFileAfterCommit` 时序回收图标；`uploadIcon` 在落盘前前置系统应用拦截（域守卫保留作纵深防御）。
- 验证：`DefaultApplicationInstanceManagementServiceTest` 新增 `deleteRecyclesIconFile`、`AdminFileControllerTest` 新增系统应用落盘前拒绝（且 `store` 从未调用）用例，均全过。

#### BUG-057（L4，Low，已修复）删除契约注释与 S3 异常包装

- 位置：`host/identity-hub-file-api/.../file/FileStorageService.java`、`host/identity-hub-file-impl/.../storage/S3BlobStorage.java`
- 现象/根因：接口注释称删除物理失败抛 `BusinessException`，实现是只告警吞掉（与 design 一致，应改注释）；S3 类注释宣称包装为不含细节的异常，三处却保留 SDK 异常为 cause（消息可含桶名/对象键）。
- 修复：注释改为「物理回收失败只告警、不抛出」；三处 S3 包装去掉 cause。
- 验证：`S3BlobStorageTest` 3 用例全过；当前调用方本就只记录异常类型、无实际泄漏面。

#### BUG-058（L5，Low，已修复）local 临时文件清理

- 位置：`host/identity-hub-file-impl/.../storage/LocalBlobStorage.java`
- 现象/根因：`put` 拷贝/移动失败时 `.tmp-<id>` 临时文件无清理，残留堆积。
- 修复：拷贝与移动纳入 try，finally 中 `deleteIfExists` 清理（移动成功后为空操作；清理失败只吞掉不掩盖主流程错误）。
- 验证：`LocalFileStorageContractTest` 8 用例全过。

备注：本机未配置 `IDENTITY_HUB_TEST_MYSQL_URL` 与 Docker，Database 契约与 S3（MinIO）契约测试未在本机运行，不计为通过；其余定向测试在已合并 master 的 `feat/file-storage` 分支上全过（file-impl 22、portal-web 10、admin-web、application-impl 定向用例），涉及模块 checkstyle 校验通过。
### 2026-12-15 门户应用启动变更联调发现（BUG-059）

#### BUG-059（Low，已修复）SAML live-e2e 脚本调用已删除端点

- 位置：`scripts/saml-application-live-e2e.ps1`（Complete-IdentityHubLogin）
- 现象/根因：2026-12-08 统一认证端点改造删除了 `POST /api/bff/v2.0/public/authenticate/password/validate_password`（现行入口为 `.../authenticate/{instanceId}/authenticate` + 统一 credential 结构并需 CSRF 参数），但该脚本未同步，实跑在密码校验步返回 404，SAML 应用联调脚本整体不可用。
- 修复：改为调用现行统一凭据端点，body 提交 `{traceId, credential:{type:"password", values:{username,password}}}`，并在调用前读取 CSRF Cookie 拼 `__csrf_token` 参数。
- 验证：对临时 Hub(9101)+sample SP(8081) 实跑 `saml-application-live-e2e.ps1`，SP 发起与 IdP 发起两条流程均通过、`/api/me` 返回 admin。

### 2026-12-15 文件存储合入后 RBAC 复查（BUG-060）

来源：master 合入文件存储能力（统一文件存储、用户头像、应用图标）后，对照管理端 RBAC 标注与前端门控复查；后端新接口（头像上传/读取、图标上传/清除/读取）均已按 `user`/`application-instance` 的既有 read/update 操作标注，守卫双层测试通过，无后端缺口。

#### BUG-060（Low，已修复）头像/图标按钮未按操作显隐

- 位置：`frontend/admin/src/components/user/UserDrawer.vue`（更换头像）、`frontend/admin/src/components/ApplicationPluginInstanceForm.vue`（上传/清除图标）
- 现象/根因：文件存储合入新增的头像与图标操作按钮只判断了文件存在性，未按当前用户操作显隐；抽屉/表单可经行点击或详情直达打开，弱授权用户能看到并点击这些按钮，提交后才由后端 403，违反管理端"按钮必须按操作显隐"口径（后端判定本身正确，无越权面）。
- 修复：更换头像的上传控件加 `hasOperation('user', 'update')`，上传/清除图标控件加 `hasOperation('application-instance', 'update')`；门户本人头像（`/users/me/avatar`）与应用图标取流（服务层准入判定）属自助面，不套管理端功能码，未动。
- 验证：`npm run build` 三端构建通过、产物已提交；后端守卫（`AdminFunctionAnnotationGuardTest`/`BuiltinSeedGuardTest`）与 `AdminFileControllerTest` 在合并树上全过。未做浏览器实测（按钮显隐经代码路径核对）。

### 2026-12-15 三线合并复查（BUG-061）

#### BUG-061（Low，已修复）应用授权页展示字段无数据来源

- 位置：`frontend/admin/src/views/ApplicationAuthorizationPage.vue`（左侧应用列表次行、右侧详情头）
- 现象/根因：合并时页面数据来源已切换为 RBAC 的选项接口（`ApplicationOptionResp` 仅含 `applicationPluginInstanceId`、`name`、`systemId`），但冲突解决保留了布局版的展示字段 `applicationPluginInstanceKey` 与 `pluginDisplayName`/`applicationPluginId`，这些字段在选项响应中不存在，加载后恒为空白（绑定保存后合并回的详情字段会偶发填充，展示不一致）。仅展示问题，准入与绑定操作均按 `applicationPluginInstanceId` 执行，不受影响。
- 修复：列表次行与详情头改显示 `applicationPluginInstanceId`，删除无数据来源的插件名展示，与 RBAC 原版口径一致；不扩 `ApplicationOptionResp` 投影。
- 验证：`npm run build` 三端构建通过，管理端产物更新为 `index-DQpzBqwJ.js` 且 `index.html` 引用同步；未做浏览器实测（经字段与响应结构对照确认）。

### 2026-12-16 初始化联调发现（BUG-062）

#### BUG-062（Low，已修复）MySQL 客户端搬家后脚本仍按旧路径找客户端

- 位置：`sample/config.properties`（`mysql.exe`）、`scripts/lib/common.sh`（`resolve_mysql`、`require_mysql`）
- 现象/根因：本机 MySQL 客户端由 `C:\Java\DB\mysql\bin` 迁至 `C:\Java\Middleware\mysql\bin` 后，执行 `./scripts/sample-run.sh --reset --yes` 在加载配置后即报 `mysql client not found`。默认配置仍写死旧路径、兜底候选清单没有新位置；且配置为绝对路径时只试该路径并按全路径做 `command -v`，从未尝试 PATH 中的裸 `mysql`，客户端即使进了 PATH 也找不到；报错文案提示设置环境变量 `MYSQL_EXE`，但 `load_config` 会以配置文件覆盖环境变量，实际可调项是配置键 `mysql.exe` 或 `--mysql-exe` 参数，文案误导排查。
- 修复：`mysql.exe` 默认改为 `C:/Java/Middleware/mysql/bin/mysql.exe`；`resolve_mysql` 在配置路径失效时依次尝试 PATH 中的裸 `mysql`、已知位置清单（新增 Middleware 路径与 `Program Files/MySQL/*/bin` 通配兜底）；`require_mysql` 报错时回显当前 `mysql.exe` 值并给出正确改法（配置键、`--mysql-exe` 参数或 PATH）。
- 验证：Git Bash 下 `bash -n` 三脚本（`common.sh`/`db-init.sh`/`sample-run.sh`）语法通过；配置路径、已知位置兜底、PATH 桩三条查找路径均命中并可执行 `--version`；`bash scripts/db-init.sh --include-sample`（不带 `--reset`）在真实 MySQL 8.4 上完整跑通 schema/data/sample 与 IdP 初始化。未实跑 `--reset --yes` 全量删库重建并启动三端（长驻进程，留待调用方在本地终端执行原命令确认）。

### 2026-12-16 登录页认证源图标联调发现（BUG-063）

#### BUG-063（Low，已修复）登录页认证源未展示插件默认图且回退占位不可区分

- 位置：运行产物（starter jar）、`frontend/src/components/AuthenticationPluginInstanceList.vue`、`frontend/src/assets/main.css`
- 现象/根因：登录页六个认证源均显示彩色方块加小 emoji（SAML 与短信共用 🔗），未展示插件默认图。根因双层：其一，运行中的 starter jar 构建于 `plugin-default-icons` 合入之前（jar 构建时间 08:45，合入 09:30），内嵌插件 jar 无 `default-icon.png`、登录前端无取流代码，已逐项核对包内容确认；其二，前端回退映射按 `authType` 判断的 SMS/EMAIL_CODE/WEBAUTHN 分支不可达（公开列表该字段只有 `INLINE`/`REDIRECT`），且透明 PNG 渲染在与插件主色同色系的渐变底上（紫信封对紫底、绿气泡对绿底）。
- 修复：登录列表回退映射改按 `authenticationPluginId`（五个内置插件各有图标与瓦片类，删除死分支）；图片分支加 `has-image` 透明中性底覆盖渐变，新增 `.saml`/`.sms` 回退渐变；`npm run build` 更新登录产物并以 clean 重新打包启动。顺带同步 `MybatisAuthenticationPluginInstanceRepositoryTest` 的期望清单（`email-code-notification` 种子新增时漏更新，非本条根因，仅使全量校验可达）。
- 验证：基线重建后 6 个示例实例取流端点 curl 全 200 且 ETag/字节与仓库 PNG 的 SHA-256 一致；`mvn -q verify` 通过（1285 个测试，0 失败/错误，32 个跳过均为无 Docker 的 Testcontainers 契约测试，本地跳过不等于通过，其余含 DB 与 prod 健康用例实跑）；浏览器登录页截图六图正确，触发加载失败后 SAML（盾牌、红色系）与短信（手机、绿色系）回退占位可区分。
- 状态：已修复（随 OpenSpec 变更 `fix-login-auth-source-icons`）。
