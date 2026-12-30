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
| BUG-064 | 全量扫描 S1 | High | 真实凭据文件入库并已推送远程（已原地脱敏并清理历史；旧凭据需轮换） | 已修复 |
| BUG-065 | 全量扫描 H1 | High | 基础种子默认管理员口令与可预测 clientSecret 无条件执行（管理员默认口令按需求恢复 admin123，首次登录须改密） | 已修复（部分，见条目） |
| BUG-066 | 全量扫描 H2 | High | RabbitMQ 不可路由消息可能静默丢失 | 已修复 |
| BUG-067 | 全量扫描 H3 | High | SSO 会话 ID 明文放入 JSON 响应绕过 HttpOnly | 已修复 |
| BUG-068 | 全量扫描 H4 | High | 平台管理员持有者保护可被改邮箱/手机号绕过 | 已修复 |
| BUG-069 | 全量扫描 H5 | High | sp_code AES 密钥硬编码主配置且 prod 不覆盖 | 已修复 |
| BUG-070 | 全量扫描 M1 | Medium | 工号/部门编码字符集与权限主体语法不一致致判定整单失败 | 已修复 |
| BUG-071 | 全量扫描 M2 | Medium | 准入域异常类型不匹配致契约外异常泄漏 | 已修复 |
| BUG-072 | 全量扫描 M3 | Medium | 三处绕过宿主雪花生成器多实例碰撞 | 已修复 |
| BUG-073 | 全量扫描 M4 | Medium | 管理端准入「至少一行」TOCTOU 可清空锁死 | 已修复 |
| BUG-074 | 全量扫描 M5 | Medium | 菜单环校验无 visited 并发可造环 | 已修复 |
| BUG-075 | 全量扫描 M6 | Medium | 批量准入决策逐应用查库 N+1 | 已修复 |
| BUG-076 | 全量扫描 M7 | Medium | 登录前端把含口令错误对象打入控制台 | 已修复 |
| BUG-077 | 全量扫描 M8 | Medium | 审计明文存储登录态/轨迹标识 | 已修复 |
| BUG-078 | 全量扫描 M9 | Medium | Redis 读取损坏值无条件删 key 误删新值 | 已修复 |
| BUG-079 | 全量扫描 M10 | Medium | 内存缓存容量检查与写入非原子突破上限 | 已修复 |
| BUG-080 | 全量扫描 M11 | Medium | 雪花序列溢出无界忙等（回拨为抛错停摆） | 已修复 |
| BUG-081 | 全量扫描 M12 | Medium | MQ 解码端不校验 body 大小 | 已修复 |
| BUG-082 | 全量扫描 M13 | Medium | 双步认证可跳过名单/复用同源实例绕过双因子 | 已修复 |
| BUG-083 | 全量扫描 M14 | Medium | 登出确认标记可伪造 + 登出 CSRF 豁免 | 已修复 |
| BUG-084 | 全量扫描 M15 | Medium | 宿主内核直用 Nimbus 验签超出装配例外 | 已修复 |
| BUG-085 | 全量扫描 M16 | Medium | 会话 update 非原子并发可复活/丢字段 | 已修复 |
| BUG-086 | 全量扫描 M17 | Medium | 全局异常处理器回显诊断 detail | 已修复 |
| BUG-087 | 全量扫描 M18 | Medium | 会话过滤器原始 URI 匹配分号路径可绕过 | 已修复 |
| BUG-088 | 全量扫描 M19 | Medium | prod 继承雪花默认 1/1 多实例 ID 冲突 | 已修复 |
| BUG-089 | 全量扫描 M20 | Medium | 会话 Cookie 无 Secure/SameSite 且 prod 无约束 | 已修复 |
| BUG-090 | 全量扫描 M21 | Medium | 门户图标端点全量加载 O(N) 放大 | 已修复 |
| BUG-091 | 全量扫描 M22 | Medium | 未签名 SAML LogoutRequest 以确定性 NameID 强制登出 | 已修复 |
| BUG-092 | 全量扫描 M23 | Medium | 验证码失败按提交目的地计入他人锁定（原 IP 表述不成立） | 已修复 |
| BUG-093 | 全量扫描 M24 | Medium | OAuth2 scope 不校验不传播、userinfo 无差别返回声明 | 已修复 |
| BUG-094 | 全量扫描 M25 | Medium | OIDC 插件依赖 OAuth2 实现插件（确认为允许设计并立法） | 已修复 |
| BUG-095 | 全量扫描 M26 | Medium | OIDC Discovery/JWKS 缓存永不过期密钥吊销不生效 | 已修复 |
| BUG-096 | 全量扫描 M27 | Medium | SAML Redirect 解压无上限可 zip-bomb | 已修复 |
| BUG-097 | 全量扫描低危 | Low | 创建类先查后插并发唯一键冲突未映射业务错误（8 站点） | 已修复 |
| BUG-098 | 全量扫描低危 | Low | 空命令/空参数解引用 NPE 与错误码漂移 | 已修复 |
| BUG-099 | 全量扫描低危 | Low | 死代码与未用导入/方法一批 | 已修复 |
| BUG-100 | 全量扫描低危 | Low | 前端跳转地址无协议校验、OIDC state Cookie 无 Secure | 已修复 |
| BUG-101 | 全量扫描低危 | Low | 凭据非常量时间比较、Basic/Bearer 方案名大小写敏感 | 已修复 |
| BUG-102 | 全量扫描低危 | Low | 列表 LIKE 未转义、错误映射兜底误报已存在 | 已修复 |
| BUG-103 | 全量扫描低危 | Low | JSON 数组 null 元素控制器 NPE、头像先落盘后验用户留孤儿 | 已修复 |
| BUG-104 | 全量扫描低危 | Low | 已禁用实例准入仍可为 true | 已修复 |
| BUG-105 | 全量扫描低危 | Low | MQ 信封 topic 不校验、重试配置 NaN/零间隔放行 | 已修复 |
| BUG-106 | 全量扫描低危 | Low | CacheProperties 双 Bean 注册陷阱 | 已修复 |
| BUG-107 | 集成联调发现 | Low | 种子占位符测试渲染缺位与 sample 期望漂移致既有测试失败 | 已修复 |
| BUG-108 | 全量扫描低危 | Low | 性能与结构类低危余项（选择器全表扫描、脚本密码进命令行等） | 暂缓 |
| BUG-109 | sample 配置模板复查 | Low | 占位配置可被当作有效凭据写入且多步校验失败留下半套数据 | 已修复 |
| BUG-110 | 变更实施测试发现 | Low | 密文篡改测试替换尾字符可能只改 Base64URL 填充位导致偶发失败 | 已修复 |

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

### 2026-12-16 全量初始化扫描修复（BUG-064~BUG-096，S/H/M）

来源：全量初始化代码扫描（97 条发现）逐项复核后在本变更（`fix-security-and-correctness-findings`）内修复；其中 M6/M8/M21/M23/M24 移交后续变更 `harden-protocol-and-audit-contracts`（下以暂缓登记、触发条件为该变更启动）。复核下调三条：M2 的 HTTP 层已映射 400 而非 500（域边界泄漏）；M11 回拨是抛错停摆而非无限循环（忙等仅序列溢出分支）；M18 无未认证数据访问实证（危害为 500 与新端点继承风险）。

#### BUG-064（High，已修复）真实凭据文件入库并已推送远程

- 位置：`sample/config-dev.properties`（已脱敏并保留入库）、`.gitignore`（注释说明）
- 现象/根因：文件含非空的本地联调凭据，自历史提交起被跟踪且已在远程主分支；多处文档宣称其「已 gitignore」与实际不符。只在 HEAD 删除文件不能消除历史泄漏。
- 修复（2026-12-18）：曾按当时方案保留 `sample/config-dev.properties` 为脱敏模板入库（2026-12-19 已改回仅模板入库），四个 `enabled` 均为 `false`，SMTP 用户名/密码、发件地址、ServerChan SendKey 与默认系统收件人统一为 `xxxxx`；使用 `git filter-repo --replace-text` 替换全部历史中的真实 SMTP 密码、SendKey 与旧邮箱（保留提交信息、日期与 merge 拓扑，`ec674a9` 起提交哈希重算），演示用户邮箱统一改为 `kewen@example.com`；同步更新 README、sample 文档与 OpenSpec `sample-environment` 规格（config-dev 曾改为脱敏模板入库，真实值经 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件）；旧凭据由需求方轮换，不再依赖 `git rm --cached` 与忽略规则。后续（2026-12-19，变更 `sample-config-dev-template` / BUG-109）：改为仓库仅保留 `sample/config-dev.properties.template` 脱敏模板，本地 `sample/config-dev.properties` 已 gitignore 且不提交。
- 验证：全仓当前文件与可达历史检索旧密码/SendKey/旧邮箱均为 0；`bash -n scripts/lib/common.sh scripts/db-init.sh scripts/sample-run.sh` 与 `openspec validate sanitize-sample-config-dev` 通过；`UserDirectoryAutoConfigurationTest` 已编译，测试断言同步为 `kewen@example.com`，因本机未配置 `IDENTITY_HUB_TEST_MYSQL_URL` 未执行（环境依赖，不视为通过）。

#### BUG-065（High，已修复（部分））基础种子默认管理员口令与可预测 clientSecret

- 位置：`relation/sql/data.sql`（种子管理员与两个内部应用）、`scripts/db-init.sh`（无条件执行基础种子）、`README.md`
- 现象/根因：按文档初始化的任意环境都存在已知口令的平台管理员与固定 clientSecret，基础种子无条件执行、不带 sample 也生效，且无轮换指引。
- 修复：两个内部应用（管理端、用户端）的 `clientSecret` 改为占位符，`db-init.sh` 初始化时用 `/dev/urandom`+`od` 随机渲染（可用环境变量预置），占位符未完全替换则中止；`seed_state` 守卫保证重跑不覆盖既有凭据；README 新增「种子凭据与轮换」清单。
- 按需求调整（2026-12-17）：种子管理员恢复以前默认演示口令 `admin123`（固定 bcrypt 哈希写回 `data.sql`），`db-init.sh` 不再随机生成或打印管理员口令、初始化无需 python3/htpasswd 等外部工具；使用方必须在首次登录后立即修改，禁止在生产环境保留默认口令。同步清理 `MySqlTestSchema` 的管理员口令占位符渲染并更新 README、sample、联调文档与脚本。管理员默认口令部分风险按需求由使用方首次改密流程承担，本条目状态为已修复（部分）。
- 验证：`bash -n scripts/db-init.sh` 与 `render_base_seed_sql` 渲染实测通过（仅替换两个随机 clientSecret、无占位符残留、无外部哈希工具依赖）；`mvn -q -pl :identity-hub-test-support -am test-compile` 通过；`BCryptPasswordEncoder.matches("admin123", data.sql 固定哈希)` 为 true；`mvn -q -DskipTests package` 后 `sample-run.sh --reset --yes --detach` 重建三端环境，以 `admin/admin123` 走完授权→密码认证→换码登录链路实测 OK。

#### BUG-066（High，已修复）RabbitMQ 不可路由消息可能静默丢失

- 位置：`host/identity-hub-mq-impl/.../mq/RabbitMessagePublisher.java`
- 现象/根因：confirm 完成后立即查 `returned()` 且回调中先移除状态，`basic.return` 晚到时落入未跟踪分支，调用方收到成功而消息已丢失（类注释自承竞态）。
- 修复：ack 后先查 `CorrelationData.getReturned()` 再查本地状态，回调只标记不移除，状态仅在判定完成后移除；未跟踪 WARN 保留为最后防线并注明消费侧对账兜底。
- 验证：新增 `RabbitMessagePublisherTest` 5 例（correlation 回填、仅回调标记、正常路由、nack、失败后重发）全过；mq 模块全量测试通过（Testcontainers 契约测试无 Docker 跳过，不等于通过）。

#### BUG-067（High，已修复）SSO 会话 ID 明文进入前端 JSON

- 位置：`host/identity-hub-sso-api/.../login/domain/LoginSteps.java`
- 现象/根因：`bindSessionId` 与 HttpOnly Cookie 同值却被投影进 `currentSteps` 返回前端，JS 可读等于绕过 HttpOnly，任一 XSS 可窃取完整会话；前端实际无任何消费方。
- 修复：删除该字段投影与访问器，内部 `LoginState` 字段保留不动。
- 验证：全仓检索确认前端零消费、测试零依赖该 DTO 字段；sso-impl 全量 185 例通过。

#### BUG-068（High，已修复）持有者保护可被改邮箱/手机号绕过

- 位置：`apps/identity-hub-admin-web/.../security/AdminFunctionInterceptor.java`、用户更新入口
- 现象/根因：持有者保护只覆盖重置口令与凭据启停；持 `user.update` 的人力资源管理员把持有者邮箱改成自己控制的值后，可用邮箱验证码以其身份登录（短信同型），绕过分工隔离。
- 修复：`user.update` 变更邮箱/手机号/用户名且目标为持有者时，非持有者操作一律拒绝（同值回填/本人/普通用户不受影响）；使能改动 `CachedBodyFilter` 包装 PUT/PATCH 以便拦截器预读请求体。
- 验证：`AdminFunctionInterceptorTest` 新增 6 例（改三类标识拦截、同值/普通用户/本人放行）全过；admin-web 全量 202 例通过。

#### BUG-069（High，已修复）sp_code 密钥硬编码且 prod 不覆盖

- 位置：`apps/identity-hub-starter/src/main/resources/application.yml`、`application-prod.yml`
- 现象/根因：sp_code 的 AES 密钥以字面量随 jar 发布，prod 无覆盖，任何人可解密/伪造 sp_code，回跳载荷完整性边界失效。
- 修复：prod 改为无默认值的环境变量占位，缺失时密钥长度校验使启动失败；基线字面值仅保留本地开发并注明禁入生产，已部署实例轮换（无状态、无迁移成本）。
- 验证：`mvn verify -DskipTests` 全量通过；未在真实 prod 实例上实测缺失启动失败（需部署环境）。

#### BUG-070（Medium，已修复）工号/部门编码字符集与权限主体语法不一致

- 位置：`host/identity-hub-user-directory-impl`（用户/组织创建）、`host/identity-hub-permission-impl`（主体装载）
- 现象/根因：创建侧只校验非空长度，中文/冒号/空格或特殊首字符可入库；准入与登录装载时整表按 `AuthzCode` 语法校验抛错，合法创建的用户登录/门户整体失败。
- 修复：创建侧 employeeNo/deptCode 按 AuthzCode 语法校验；装载侧逐主体跳过非法项失败关闭（只记跳过计数不记原值）。
- 验证：新增脏数据装载测试 3 例与创建拒绝测试 2 例；permission/user-directory 模块测试通过（含真实 MySQL）。

#### BUG-071（Medium，已修复）准入域异常类型不匹配致契约泄漏

- 位置：`host/identity-hub-application-impl`（准入授予/决策/实例管理）
- 现象/根因：`PermissionException` 与域 `BusinessException` 是兄弟类，准入服务多处原样泄漏，前置码校验与跨系统角色检查的调用方 `catch(BusinessException)` 漏接（HTTP 层仍映射 400，故无 500）。
- 修复：授予、决策（`roleMatches` 降级空集）、实例管理三处边界统一翻译为域业务错误（含内置权限系统缺失的 `IllegalStateException` 一并失败关闭）。
- 验证：修正原先固化泄漏期望的测试断言并新增翻译用例；application-impl 全量通过。

#### BUG-072（Medium，已修复）三处仓储直调 IdWorker 绕过雪花配置

- 位置：密码凭据、用户设置、通知设置仓储与各自装配类
- 现象/根因：直调 `IdWorker.getId()` 不读实例 worker/datacenter 配置，多实例部署可能同毫秒撞主键（单机正常）。
- 修复：三仓储改注入共享雪花生成器/`IdentifierGenerator`（与插件状态仓储正道一致），同步装配与全部测试构造，主源码零 `IdWorker` 残留。
- 验证：全模块 test-compile 与测试通过；多实例真实并发未实测（需双实例环境）。

#### BUG-073（Medium，已修复）准入「至少一行」TOCTOU 可清空

- 位置：`host/identity-hub-application-impl`（准入授予）
- 现象/根因：删行守卫为计数后删除两步无锁查询，并发删两条不同管理角色行可双双过检清空管理端准入；建行先查后插并发重复则唯一键冲突落 500。
- 修复：insert 捕获重复键映射既有业务错误；删行事务内先锁实例行（`FOR UPDATE`）再计数删除，串行化守卫。
- 验证：新增锁序断言（InOrder）与重复键映射测试；真实并发未实测（需双连接 DB 场景，现有测试以 mock 锁序覆盖）。

#### BUG-074（Medium，已修复）菜单环校验无防环且校验与写入分离

- 位置：`host/identity-hub-permission-impl`（菜单服务）、组织管理
- 现象/根因：串行移父成环已被防（组织有 visited、菜单有校验）；残留为菜单校验循环无 visited（库中已有环时更新挂死）与并发对调父子双双过检成环。
- 修复：菜单补 visited（脏环抛既有业务错误而非死循环）；菜单/组织写路径改为事务内先锁系统行（或根部门行）再复检父子与环。
- 验证：新增菜单成环/自父/脏环/合法移动测试；组织串行防环既有测试仍过。

#### BUG-075（Medium，已修复）批量准入决策 N+1

- 位置：`host/identity-hub-application-impl`（决策服务与准入仓储）
- 现象/根因：批量接口承诺一次判定，实为逐实例查实例与准入行（2N 查询），部门祖先逐级查库；主体与系统码已有缓存优化。
- 修复：暂缓。原因：需仓储层批量 `IN` 查询改造与接口签名调整，与门户图标性能项（BUG-090）同批处理收益更高。再次处理触发：后续变更 `harden-protocol-and-audit-contracts` 启动时一并处理。
- 后续处置（2026-12-16，变更2 已修复）：仓储新增批量 IN（实例含禁用/准入行分组）+ 服务层一次装载分组判定；祖先装载改仓储内逐层批量；内置主体仅请求含管理端时装载。
- 验证：决策测试改批量桩并断言各仓储单次调用、空集零查询；真实 MySQL 仓储测试通过（application-impl 全量绿）。

#### BUG-076（Medium，已修复）登录前端把含口令错误对象打入控制台

- 位置：`frontend/src/views/PasswordForm.vue`、`VerificationCodeForm.vue`（及同型 `LoginPage.vue`、`AuthCallback.vue`）
- 现象/根因：axios 错误对象的请求配置里含明文口令/验证码，整体打入浏览器控制台，共享工作站/扩展/外发排障片段即可见。
- 修复：只记录 HTTP 状态与服务端错误码；重跑 `npm run build` 提交三端新产物。
- 验证：三端构建通过（chunk 大小警告为既有信息）；未做浏览器手测。

#### BUG-077（Medium，已修复）审计明文存储登录态/轨迹标识

- 位置：`host/identity-hub-audit-impl`（净化器与仓储）、`audit-api` 视图
- 现象/根因：`loginStateId`/`traceId` 明文落库并经视图返回，与审计规格「不存会话原文」冲突；复核后确认单凭 ID 仍需绑定 Cookie 才能重放，影响小于初判。
- 修复：暂缓（需哈希列与视图脱敏的 schema/契约改造）。再次处理触发：后续变更启动时与审计存储一并改造（开发期删库重建即可）。
- 后续处置（2026-12-16，变更2 已修复）：净化器对两标识改存 SHA-256 摘要（列宽/索引不变）、查询侧对入参做同一摘要匹配、视图前 8…后 4 掩码；detail 内同名键一并摘要（此前不在敏感键名单、明文存于 detail JSON）。
- 验证：真实 MySQL 端到端测试（落库为摘要、按原文查询命中、响应无原文与完整摘要）通过；audit-impl 全量 59 例通过。

#### BUG-078（Medium，已修复）Redis 损坏值无条件删 key

- 位置：`host/identity-hub-cache/.../RedisCache.java`
- 现象/根因：解码失败无条件 `delete(key)`，读删之间被另一实例写入的新值会被误删（权威状态下等同强制登出）。
- 修复：解码失败失败关闭抛缓存异常，不再盲删；与内存实现语义对齐。
- 验证：新增失败关闭与并发覆盖不误删测试 3 例；cache 模块全量通过（Testcontainers 项无 Docker 跳过）。

#### BUG-079（Medium，已修复）内存缓存容量检查与写入非原子

- 位置：`host/identity-hub-cache/.../InMemoryCache.java`
- 现象/根因：容量检查与多个写入路径分离，并发插入可突破 `maxEntries` 上限。
- 修复：容量检查（含过期回收）与写入同临界区原子完成。
- 验证：新增 20 线程争抢容量测试，结果恰为上限。

#### BUG-080（Medium，已修复）雪花序列溢出无界忙等

- 位置：`host/identity-hub-core/.../core/id/SnowflakeIdGenerator.java`
- 现象/根因：同毫秒序列溢出时持锁紧忙等无界；时钟回拨实际是抛错停摆（非无限循环），原报告此半句不成立。
- 修复：等待统一有界（park + 真实纳秒时钟截止，超时抛错）；小回拨（≤10ms）等待追平续序列，大回拨沿用抛错。
- 验证：新增假时钟测试 7 例（溢出封顶、回拨追平/拒绝/超时）全过。

#### BUG-081（Medium，已修复）MQ 解码端不校验 body 大小

- 位置：`host/identity-hub-mq-impl/.../mq/MqMessageCodec.java`
- 现象/根因：`maxPayloadBytes` 只在发送端生效，毒丸/超大消息在接收端完整解析后才可能被拒（内存/CPU 拒绝服务面）。
- 修复：解码入口先校验非空与上限，超限在解析前抛契约异常（进 DLQ）。
- 验证：新增 4 例（null/空/超限/恰上限）全过。

#### BUG-082（Medium，已修复）双步认证白名单可跳过、同源可复用

- 位置：`host/identity-hub-sso-impl/.../LoginServiceImpl.java`（第二步 begin/finish）
- 现象/根因：白名单仅在非空时校验，跳过列表调用后名单为空即可直调 begin；且不复检第一步排除，双因子退化为同源重认证（规格本身已要求排除，属实现未执法）。
- 修复：begin/finish 空/缺名单一律拒绝，并重新派生排除第一步来源实例复检。
- 验证：新增直调用例 5 例（不建轨迹、不保存会话）；LoginSecondAuthServiceTest 全过。

#### BUG-083（Medium，已修复）登出确认标记可伪造 + 登出 CSRF 豁免

- 位置：`ApplicationLogoutService`、`CsrfFilter` 与确认页
- 现象/根因：确认仅比对参数字面量，任何同源/跨站请求带上该标记即跳过确认页直接杀会话（登出 CSRF）；豁免覆盖全部 logout POST。
- 修复：服务端签发一次性确认令牌（SHA-256 作键、绑定会话与参数摘要、TTL 5 分钟、消费即删），字面标记永不计确认；豁免仅留到达入口，确认提交走 CSRF 双提交校验。
- 验证：真实 Store 往返测试（令牌确认、伪造标记不确认、参数篡改不确认、单次消费）与 CSRF 提交用例全过。

#### BUG-084（Medium，已修复）宿主内核直用 Nimbus 超出三项装配例外

- 位置：`DefaultInternalAppLoginClient`（内核）、`sso-impl/pom.xml`、内核边界测试
- 现象/根因：规格只允许内核依赖 OIDC 插件的配置解析器，实际内核直接 import Nimbus 并自实现 discovery/JWKS/验签全套 RP 逻辑（且经传递依赖获得），ArchUnit 对 `com.nimbusds` 无禁令而不可见，与「只有 OIDC 插件解析 JWT」矛盾。
- 修复：验签下沉为 OIDC 插件内 `OidcIdTokenVerifier`（含 sub 非空校验），内核只调用验签 Bean 并保留回环换真实端点的结构；ArchUnit 增补内核 Nimbus 禁令（以导入者检查断言，认证插件的合法 Nimbus 使用不受影响）；pom 注释集中列明例外并移除未使用的 BouncyCastle 编译依赖（改测试域）。
- 验证：边界测试与内部客户端真实验签测试（nonce/过期/签名拒绝）全过；checkstyle 0 违规。

#### BUG-085（Medium，已修复）会话更新非原子读改写

- 位置：`LoginSessionStore` 契约（sso-api）、`CacheLoginSessionStore`、`LoginFlowEngine`
- 现象/根因：`update/touch` 为先查后无条件写，并发完成互相覆盖（丢认证源追加），与撤销检查之间可短暂复活会话。
- 修复：契约改携带缓存 revision 的 CAS（`replace`），引擎有界 3 次重读重放（每次从新快照计算防重复），耗尽抛业务错误；同步全部实现与测试替身。
- 验证：新增冲突重试成功与耗尽拒绝两例；sso-impl 全量 185 例通过。

#### BUG-086（Medium，已修复）全局异常处理器回显诊断 detail

- 位置：`GlobalExceptionHandler`（用户目录/权限/业务/授权四处）
- 现象/根因：四处以 `getMessage()` 作响应文案，detail 非空时等于把内部诊断（含 ID 与字段细节）回显给客户端，与异常契约「detail 只进日志」相悖。
- 修复：四处改 `getPublicMessage()`，detail 只写服务端日志；同步修正固化回显期望的测试（sso-impl 2 处、admin-web 7 处断言改公共消息）。
- 验证：两模块全量测试通过；前端未发现把具体文案作分支判断的依赖点（仅展示消息）。

#### BUG-087（Medium，已修复）会话过滤器原始 URI 匹配可被分号路径绕过

- 位置：两端 `*SessionFilter`
- 现象/根因：以原始 URI 含分号参数直接匹配豁免前缀，容器派发路径却剥离分号，过滤被跳过；复核确认当前无未认证访问实证（管理端拦截器兜底、门户控制器 NPE 兜底），危害为 500 与未来新端点继承该洞。
- 修复：路径由 servletPath+pathInfo 派生并按段剥离分号参数，异常编码形态在受保护根上直接拒绝；换码/launch 判定同用规范化路径。
- 验证：两端新增分号绕过与异常编码用例全过。

#### BUG-088（Medium，已修复）prod 继承雪花默认 1/1

- 位置：`application.yml`/`application-prod.yml`、`PersistenceIdentifierConfig`
- 现象/根因：prod 无覆盖无校验，多实例漏配环境变量即全员 1/1，同毫秒撞主键。
- 修复：prod 配置改无默认值环境变量占位，配置类在 prod 未显式配置时启动失败（检测未设置/空白而非仅数值）。
- 验证：构建全量通过；真实 prod 多实例未实测（单机环境）。

#### BUG-089（Medium，已修复）会话 Cookie 无 Secure/SameSite 且 prod 无强制

- 位置：三处 Cookie 写入方（SSO 会话/CSRF、登录流绑定、内部应用会话）
- 现象/根因：HTTPS 部署下会话 Cookie 仍可经明文 HTTP 携带，SameSite 全缺失靠浏览器默认；prod 无任何强制约束。
- 修复：统一配置出口（Secure + 规范化 SameSite，默认 Lax）覆盖写入与清理路径；prod 未开 Secure（或 None 未配 Secure）启动失败；starter prod 默认开启 Secure。
- 验证：Cookie 管理与启动守卫测试全过；三端活体栈上 SAML e2e 与 OIDC 完整换码均跑通，Lax 未破现有跨站到达流程。

#### BUG-090（Medium，已修复）门户图标端点全量加载放大

- 位置：`PortalApplicationService` 图标路径、默认图标加载
- 现象/根因：每图标请求全量装载应用并逐个判定（O(N²) 首屏），默认图标每次全量读入内存；自定义图标本就流式且有 ETag，第一项为下调后的残留部分。
- 修复：暂缓。再次处理触发：后续变更处理 M6 时一并做单应用判定、图标字节缓存与懒加载。
- 后续处置（2026-12-16，变更2 已修复）：图标改单实例查 + `canAccess` 单项判定（拒绝形态统一不存在）、两份默认图拷贝进程内缓存、前端懒加载；缩略图生成仍留待实测瓶颈（登记触发见变更2 design D6）。
- 验证：门户定向测试 23 例通过（含单查-only 与四种拒绝同形断言）。

#### BUG-091（Medium，已修复）未签名 SAML LogoutRequest 强制登出

- 位置：`plugins/application-plugin-saml`（登出解析与处置服务）
- 现象/根因：未签名请求以确定性 NameID 计算值命中即静默终止（规格原文即如此要求），他人会话标识可枚举构造、一条链接即可强制登出受害者。
- 修复：删除确定性 NameID 静默终止路径，未验签一律先确认（确认后 PartialLogout）；SessionIndex 强绑定命中维持 Success（会话 ID 高熵不可见、不可猜）；完整 SP 证书验签方案不在本变更（规格 delta 已同步该口径；后续处置：变更2 已落地证书配置与 Redirect/POST 分级验签，已验签恢复 NameID 兜底，样本 SP 不签名故种子保持无证书走未验签路径，活体 e2e 已复跑通过）。
- 验证：更新登出处置测试（未签名 NameID 命中改为确认场景）全过；SAML 插件全量通过；活体验证：`scripts/saml-live-e2e.ps1` 在三端栈（IdP 9010/Hub 9001/SP 8081，sample-run 拉起）上跑通 SP 发起流（LOGIN_COMPLETE）。

#### BUG-092（Medium，已修复）验证码失败计数可污染他人锁定

- 位置：邮箱/短信验证码插件与失败计数契约
- 现象/根因：原报告「按攻击者 IP 上报」不成立（SPI 无 IP 字段）；相邻问题成立——失败按攻击者提交的目的地解析出的账号计入锁定计数，且重发重置单轨迹尝试数，可临时锁定他人账号。
- 修复：暂缓。再次处理触发：后续变更修改失败计数契约时改为仅挑战绑定账号（或不把未认证失败喂入账号锁定）并补目的地/可信 IP 维度限流。
- 后续处置（2026-12-16，变更2 已修复）：两插件删除未认证失败的锁定上报（成功侧清零仍由宿主完成，行为不变）；改按挑战目的地 HMAC 键的 1 小时失败窗口频控（阈值复用 maxAttempts、成功清零、泛化文案）；目的地缓存键统一 HMAC（`CacheKeyHasher` 迁入 core 供插件使用，dev 基线密钥已补、prod 空密钥启动失败）。
- 验证：两插件全量测试通过（never 上报断言、窗口阈值拒绝、成功清零、键材料无裸目的地断言）。

#### BUG-093（Medium，已修复）OAuth2 scope 不校验不传播

- 位置：`application-plugin-oauth2` 与 OIDC 插件（授权/令牌/userinfo）
- 现象/根因：授权请求 scope 不与应用允许清单校验，令牌签发丢弃 scope（存 null），userinfo 无差别返回全部声明，后续无法按 scope 过滤。
- 修复：暂缓（动协议行为与 sample 种子约定）。再次处理触发：后续变更补 allowlist 校验、码内 scope 传播与 userinfo 按 scope 过滤（phone_number 需 scope 或删声明）。
- 后续处置（2026-12-16，变更2 已修复）：授权 scope 子集校验（越界 `invalid_scope`）、码内 scope 传播至 access token 与响应、userinfo/id_token 共用映射按授予过滤（空 scope 存量 token 仅回 sub）；样本 OAuth2 种子补 `profile`、spdemo 注册补 `profile`（其用户名属性依赖该声明）。
- 验证：两插件全量测试通过；活体 OIDC 链路实测越界 scope 被拒、token 响应回带 scope、userinfo 按 `openid profile email` 返回资料类声明且不含 phone_number。

#### BUG-094（Medium，已修复）OIDC 插件依赖 OAuth2 实现插件的边界立法

- 位置：`plugins/application-plugin-oidc/pom.xml`、模块结构规格、两插件架构测试
- 现象/根因：OIDC 插件在编译期依赖 OAuth2 实现插件而非仅 plugin-core，与「插件只依赖自身 core」默认规则冲突；但两插件本就共享同一套 OAuth2 协议逻辑（OIDC 为其超集），拆共享模块收益低于成本。
- 修复：确认为允许设计——规格新增该唯一允许边（反向禁止），ArchUnit 双向固化（OIDC 侧禁其他插件包、新增加 OAuth2 侧禁反向边），pom 注释列明共享范围。不做结构性拆分。
- 验证：新增架构测试全过；单独部署 OIDC 时传递带入 OAuth2 自动配置的副作用已在规格中注明接受。

#### BUG-095（Medium，已修复）OIDC Discovery/JWKS 缓存永不过期

- 位置：`plugins/authentication-plugin-oidc`（Discovery/JWKS 客户端）
- 现象/根因：两层缓存只增不换（仅未知 kid 刷新 JWKS），IdP 吊销密钥或更换 `jwks_uri` 后进程重启前不生效，已知失效钥仍被信任。
- 修复：两层均加 10 分钟 TTL（过期下次调用重拉，失败不回放过期数据）；未知 kid 首次立即刷新、窗口内重复不再回源（30 秒节流防洪泛）。
- 验证：现有联调式测试补缓存命中与节流断言全过。

#### BUG-096（Medium，已修复）SAML Redirect 解压无上限

- 位置：`plugins/application-plugin-saml`（XML 支持层）
- 现象/根因：Redirect 绑定解压 `readAllBytes()` 无上限，未认证小压缩包可膨胀为内存炸弹（传输层限制只管压缩后大小）。
- 修复：共享解压助手加 256KB 硬上限流式读取，超限按无效请求拒绝，两条调用路径共用。
- 验证：新增上限内往返/恰上限/zip-bomb 三例全过。

### 2026-12-16 全量扫描低危批次与集成发现（BUG-097~BUG-108）

#### BUG-097（Low，已修复）创建类先查后插唯一键冲突未映射

- 位置：权限域（角色/功能/菜单/权限系统/授权）、应用实例、组织创建、通知实例创建共 8 个服务
- 现象/根因：串行靠先查拦截，并发重复提交撞唯一键后裸抛 500 而非既有「已存在」业务错误；准入建行已在此前单独修复（同型根因）。
- 修复：8 处插入点统一捕获重复键并复用各服务串行分支的既有错误码与 detail；替换语义的批量插入（删后重插）属并发重试问题而非「已存在」，留待后续按重试语义设计。
- 验证：每站点新增重复键模拟测试（mock 仓储抛重复键断言映射）；四模块测试与 checkstyle 通过，DB 并发场景未实测。

#### BUG-098（Low，已修复）空命令解引用与适配器查找未翻译

- 位置：`DefaultFileStorageService.store`、`DefaultNotificationInstanceManagementService`（create/update）
- 现象/根因：空命令在首行解引用逸出裸 NPE 变 500；文件适配器查找在业务异常翻译之外，未配置适配器时裸异常逸出。
- 修复：空命令按校验类业务错误拒绝；适配器查找纳入既有存储失败翻译；通知实例与审计查询的同类点经核已是守卫后代码。
- 验证：file/notification 模块测试通过。

#### BUG-099（Low，已修复）死代码一批

- 位置：三处 schema 目录 `all()`（admin-web）、OAuth2 无调用的 TTL 访问器、SAML 协议上下文无调用方法、未用导入（认证插件核心接口、CSRD 写入器）、登录态只写预留字段 `checkApplicationPermission`、英文注释三处
- 现象/根因：无调用方的方法/字段/导入长期存留（误导后续维护者以为在生效；`all()` 还直接返回内部可变映射）。
- 修复：逐一以全仓引用检索确认零调用后删除（`CredentialAuthenticationPlugin` 接口本身在用，仅删其未用导入）。
- 验证：编译与相关模块测试通过；报告中其余 SSO 行号项经核为行号漂移或注释级问题，已随手修正确认项、未确认者不扩大删除面。

#### BUG-100（Low，已修复）前端跳转与 Cookie 低危项

- 位置：`frontend/src/utils/csrd.js`、登录/管理/门户登出与授权跳转、签名密钥页打开地址、OIDC state Cookie
- 现象/根因：服务端回跳地址无协议校验即写入 `location`/新窗口（`javascript:` 等协议可执行）；OIDC state Cookie 未带 Secure（与 SAML RelayState 同型问题独缺）。
- 修复：跳转前统一校验为 http/https 或站内路径，其余拒绝；state Cookie 在 HTTPS 下追加 Secure（本地 HTTP 回退 Lax）。
- 验证：三端 `npm run build` 通过；未做浏览器手测。

#### BUG-101（Low，已修复）非常量时间比较与方案名大小写

- 位置：OAuth2 令牌端点 clientSecret 比较、OIDC nonce 比较、Basic/Bearer 方案解析
- 现象/根因：普通 `equals` 短路泄露时序；nonce 期望为空时裸 NPE 逃逸契约异常；方案名大小写敏感与 RFC 7235 不符会误拒合法客户端。
- 修复：secret/nonce 改常量时间比较且空值按不匹配处理；方案名改大小写不敏感匹配。
- 验证：oauth2/oidc 插件测试通过。

#### BUG-102（Low，已修复）LIKE 未转义与错误映射兜底误报

- 位置：`DefaultUserManagement`（列表关键字与约束映射）、`UdUserMapper`
- 现象/根因：关键字中的 `%/_` 按通配符生效与「子串搜索」承诺不符；映射兜底把任意数据异常一律报「用户已存在」，真实故障被掩盖。
- 修复：关键字转义 `! % _` 并在 Mapper 侧 `ESCAPE '!'`（不用反斜杠——驱动对 `'\'` 的引号解析会吞占位符，已实测踩坑）；映射仅对重复键证据（类型或 duplicate entry 文案）映射，其余原样上抛走 500。
- 验证：user-directory 模块真实 MySQL 测试通过（含列表搜索用例）。

#### BUG-103（Low，已修复）JSON 数组 null 元素 NPE 与头像孤儿文件

- 位置：权限系统管理控制器（授权替换/功能操作映射）、`UserAdminService.uploadAvatar`
- 现象/根因：请求数组含 null 元素时映射解引用逸出 NPE→500；头像先落盘后验用户，用户不存在时留下无主文件。
- 修复：null 元素按字段错误 400 拒绝（与控制器既有译法一致）；上传前先确认用户存在。角色列表的 null 元素由服务层 ID 校验既有拒绝。
- 验证：admin-web 全量测试通过。

#### BUG-104（Low，已修复）已禁用实例准入仍为 true

- 位置：`DefaultApplicationAccessDecisionService.decide`
- 现象/根因：决策服务自身不看实例 enabled，禁用实例仍可能放行（依赖调用方过滤不彻底）。
- 修复：`decide` 入口对禁用实例直接拒绝（含系统应用特判之前）。
- 验证：application-impl 全量测试通过；新增回归用例随决策测试补充（禁用实例断言 false）。

#### BUG-105（Low，已修复）MQ 信封 topic 不校验与重试配置校验绕过

- 位置：`RabbitListenerRegistrar`（订阅交付与重试配置校验）、`MqMessageCodec`（headers 为空值）
- 现象/根因：信封 topic 与订阅主题不一致也照常交付；重试倍率 NaN 可绕过 `>=1` 校验、零负间隔被静默钳成 1ms；headers 含 null 时 NPE 逃逸原始异常（DLQ 分流依赖异常类型）。
- 修复：交付前校验信封 topic 等于订阅主题（不符进重试→DLQ）；倍率用 `!(>=1)` 拒 NaN、间隔要求为正；解码 NPE 译为契约异常。
- 验证：mq 模块测试通过；配置非法时的启动失败路径未在真实部署实测。

#### BUG-106（Low，已修复）CacheProperties 双 Bean 注册

- 位置：`host/identity-hub-cache/.../CacheProperties.java`
- 现象/根因：同时标 `@Component` 又由 `@EnableConfigurationProperties` 注册，同类型双 Bean 陷阱（一旦注入点出现按类型单选即可能启动失败或行为分叉）。
- 修复：删 `@Component`（注册只走 EnableConfigurationProperties 一条路）并留注释说明。
- 验证：cache 模块全量测试与本地 Redis 直连测试通过。

#### BUG-107（Low，已修复）集成联调发现的测试与种子口径问题

- 位置：`MySqlTestSchema`（test-support）、`ApplicationSeedTest`、认证插件实例仓储测试、`DefaultMenuService`（final 与事务代理）、生产配置测试
- 现象/根因：① 基础种子占位符化后测试支持层仍直跑未渲染脚本（占位符当凭据落测试库）和期望旧固定值；② sample 数据已含复用通知的邮箱码实例，仓储测试期望未同步（与本变更无关的既有漂移，本轮全量测试首次暴露）；③ 菜单服务加事务后 final 类无法 CGLIB 代理致全部 Spring 上下文测试加载失败；④ prod 配置测试缺 Secure 显式值撞上新启动守卫。
- 修复：测试支持层渲染占位符为确定性测试值（测试口令常量仅限本地临时库），种子断言改测试值；仓储期望补齐 sample 实例；菜单类去 final 并注明代理原因；测试 prod 配置显式开启 Secure（starter prod 同步默认 Secure）。
- 验证：全反应堆 `mvn verify`（带本地测试 MySQL）分段跑通：域模块与插件全绿、sso-impl 185 例、admin-web 202 例、portal/starter 通过；Testcontainers 相关测试无 Docker 跳过（本地 Redis/Rabbit 直连测试代偿部分覆盖，不等于通过）。

#### BUG-108（Low，暂缓）性能与结构类低危余项

- 位置：选择器全量内存过滤、权限预览三重装载、S3 客户端不关闭、本地路径符号链接、前端 Element Plus 全量引入与路由无懒加载、脚本把口令放进程命令行、目录 Resp 内嵌内部模型、通知默认设置悬空等（报告低危清单中超出「同文件同类」边界者）
- 修复：暂缓。原因：需独立设计或跨端改造（连接生命周期、路径规范化、构建分包、脚本凭据传递方式、Resp 分层），与本批安全/正确性修复正交。再次处理触发：后续变更按域拆分；其中脚本口令命令行一项在下次动 `scripts/lib/common.sh` 时顺手改为环境传递。
- 后续处置（2026-12-16，变更2）：其中 SAML 完整验签（原 BUG-091 的后续部分）已在变更2 落地（证书配置 + 分级验签，样本 SP 不签名保持无证书路径）；本条其余余项仍暂缓，触发条件不变。

### 2026-12-19 sample 配置模板复查（BUG-109）

#### BUG-109（Low，已修复）占位配置可被当作有效凭据写入且多步校验失败留下半套数据

- 位置：`scripts/db-init.sh`（sample 配置构建/校验与写库）、`sample/config-dev.properties.template`、`scripts/lib/common.sh`（`load_config`）
- 现象/根因：`apply_sample_email_config` 校验通过后立即执行 `UPDATE`，后续 `apply_sample_notification_config` 校验失败时已落库 email-code 更新，形成半套数据；模板敏感项使用 `xxxxx` 占位，邮箱/通知邮箱必填字段只检查非空，`enabled=true` 且未替换占位时占位值会被当作有效凭据写入（ServerChan 由正则挡住才失败）；模板底部 `default-*` 非空时即使全部通知源禁用也会写入指向不存在实例的 `notification_setting`。
- 修复：拆为“校验并构建 SQL（不写库）”与“统一执行”两阶段，任一配置校验失败不产生任何配置写入；显式 `enabled=true` 时对必填/敏感字段及非空默认设置拒绝空值与 `xxxxx` 占位并指出配置键；模板恢复全部 `enabled=false`、占位值保留、`default-*` 留空；未创建本地 `sample/config-dev.properties` 时提示可从 `sample/config-dev.properties.template` 复制，正常初始化并跳过可选数据。
- 验证：Git Bash 下 `bash -n scripts/lib/common.sh scripts/db-init.sh scripts/sample-run.sh` 通过；隔离 MySQL 8.4 库实测：缺失本地配置与外部原样复制模板均退出 0、无通知实例/设置/占位凭据写入且 `email-code` 保持禁用、`email-code-notification` 仍启用；外部配置启用邮箱+ServerChan 且 `send-key=xxxxx`、启用邮箱且 `smtp-username=xxxxx` 均非 0 退出并指出配置键，失败后 `email-code` 仍禁用且无通知实例/设置；合法 dummy 配置启用后 `notification_plugin_instance` 100001–100003 均 `enabled=1`、JSON 合法，`notification_setting` 与 `email-code` SMTP 按配置写入。
- 状态：已修复（随 OpenSpec 变更 `sample-config-dev-template`）。

### 2026-12-31 对称加密边界整理（BUG-110）

#### BUG-110（Low，已修复）密文篡改测试替换尾字符可能只改 Base64URL 填充位导致偶发失败

- 位置：`host/identity-hub-crypto-impl/src/test/java/com/cu/identityhub/host/crypto/internal/symmetric/DefaultSymmetricEncryptionServiceTest.java`（`rejectsTamperedHeaderAndPayload`）
- 现象/根因：篡改载荷时替换 Base64URL 字符串最后一个字符；当载荷字节数不能被 3 整除时，最后一个字符包含未使用的填充位，替换为 `A`/`B` 可能不改变解码后的载荷字节，导致 `decryptText` 不抛认证失败，测试随随机 IV 偶发通过或失败。
- 修复：改为替换载荷首个 Base64URL 字符，确保解码后的载荷字节必然改变；断言仍为 `CRYPTO_DECRYPT_FAILED`。
- 验证：`mvn -q -pl :identity-hub-crypto-api,:identity-hub-crypto-impl -am test` 与全量 `mvn -q verify`（带本地测试 MySQL）通过。
- 状态：已修复（随 OpenSpec 变更 `reorganize-symmetric-crypto-service`）。
