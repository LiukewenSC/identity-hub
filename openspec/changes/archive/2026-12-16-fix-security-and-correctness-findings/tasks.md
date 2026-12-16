# Tasks

## 1. 种子凭据与部署密钥（H1/H5/M19）

- [x] 1.1 `relation/sql/data.sql` 三处凭据占位符化；`scripts/db-init.sh` 按 design D1 渲染临时 SQL（clientSecret 经 `od` 生成或环境变量注入；管理员口令优先环境变量预计算哈希，否则一次性明文经 python3-bcrypt/htpasswd 生成并只打印一次），占位符未替换时拒绝执行；README 补已初始化环境轮换清单
- [x] 1.2 `application-prod.yml` 的 `sp-code-secret` 改无默认值环境变量占位（缺失即启动失败）；文档明示基线字面值仅限本地、已部署实例须轮换
- [x] 1.3 prod 下雪花 worker/datacenter 未显式配置时启动失败（prod 配置去默认值 + 启动守卫检测未设置，镜像缓存守卫写法）

## 2. 凭据暴露面（H3/M17/M7）

- [x] 2.1 从 `LoginSteps` 删除 `bindSessionId` 投影与字段，同步相关测试与登录流程文档示例
- [x] 2.2 `GlobalExceptionHandler` 四处业务异常改用 `getPublicMessage()`，detail 只进日志；更新固化回显的测试断言
- [x] 2.3 登录前端删除含口令/验证码错误对象的控制台输出（`PasswordForm.vue`、`VerificationCodeForm.vue` 及同型点 `LoginPage.vue`、`AuthCallback.vue`），只记 status 与服务端 code；跑 `npm run build` 并提交三端产物

## 3. 授权与登录语义（H4/M13/M14）

- [x] 3.1 持有者保护扩展：`AdminFunctionInterceptor` 把 `user.update` 的邮箱/手机号/用户名变更纳入平台管理员持有者判定（spec delta: admin-console），补回归测试（同型短信路径一并覆盖）
- [x] 3.2 第二步 begin/finish 拒绝空/缺白名单并复检排除第一步来源实例（LoginSecondAuthServiceTest 增直调用例）
- [x] 3.3 登出确认令牌按 design D3 实现：服务端签发、SHA-256 键、绑定会话与参数摘要、一次性消费；字面标记永不产生已确认事实；CsrfFilter 豁免收窄到到达入口，确认提交走 CSRF 校验（spec delta: application-plugin-spi）

## 4. 缓存、会话与消息可靠性（H2/M9/M10/M11/M16/M12）

- [x] 4.1 `RabbitMessagePublisher` 按 design D2 判定：ack 后先查 `CorrelationData.getReturnedMessage()` 再查 ReturnState，回调不再移除状态、只在判定完成后移除
- [x] 4.2 `RedisCache` 读取损坏值不再无条件删 key（失败关闭或精确比对删除），补并发覆盖不误删测试（契约测试同步）
- [x] 4.3 `InMemoryCache` 容量检查与写入原子化（锁或槽位记账），补并发不突破上限测试
- [x] 4.4 `SnowflakeIdGenerator` 溢出等待有界（park/yield，超阈值抛错），回拨大跳变拒绝、小回拨等待的行为定死并补测试
- [x] 4.5 `LoginSessionStore` 改携带 revision 的 CAS 契约（update/touch 走 `PrefixedCache.replace`），`LoginFlowEngine` 有界重试重放，同步全部实现与测试替身
- [x] 4.6 `MqMessageCodec` 解码入口校验 body 非空且不超 `maxPayloadBytes`，补毒丸消息测试

## 5. 用户、组织与权限域正确性（M1/M2/M3/M4/M5）

- [x] 5.1 employeeNo/deptCode 写侧按 `AuthzCode` 语法校验；`loadSubjects` 逐主体跳过非法项失败关闭并记计数日志（design D7）
- [x] 5.2 应用准入域边界把 `PermissionException` 翻译为该域 `BusinessException`（含 `roleMatches` 降级空集），修正固化泄漏期望的测试
- [x] 5.3 三处直调 `IdWorker.getId()` 的仓储（密码凭据、用户设置、通知设置）改为注入共享雪花生成器，同步装配与测试构造
- [x] 5.4 准入建行捕获 `DuplicateKeyException` 映射 ALREADY_EXISTS；删行「至少一行」守卫串行化（事务内锁后计数或条件删除），补并发测试
- [x] 5.5 菜单环校验补 visited 防环；组织/菜单父子校验移入事务并在锁内复检，补菜单成环与并发对调测试

## 6. Web 端过滤与 Cookie（M18/M20）

- [x] 6.1 两端会话过滤器按 servletPath + 段级剥离分号参数匹配并拒绝 `%3b/%2f/..` 异常编码，补分号路径 MockMvc 回归测试
- [x] 6.2 三处会话 Cookie 统一 Secure/SameSite 配置出口（含清理路径）；prod 未启用 Secure 时启动失败；以 SAML/OIDC 本地联调验证跨站到达不受 Lax 影响（design D6）

## 7. SAML 收敛（M22/M27）

- [x] 7.1 未签名 LogoutRequest 一律先确认，删除确定性 NameID 静默终止路径（spec delta: saml-application-plugin；SP 证书完整验签不在本变更）
- [x] 7.2 Redirect 解压读取设上限（超限按无效请求拒绝），覆盖 AuthnRequest 与 LogoutRequest 两条调用路径

## 8. 模块边界（M15/M25）

- [x] 8.1 验签下沉：discovery+id_token 验签类迁入 `application-plugin-oidc`（design D4），内核删 Nimbus import 只调验签 Bean；`KernelModuleBoundaryTest` 增补 `com.nimbusds` 禁令；sso-impl pom 移除未使用的 BouncyCastle 编译依赖并加注释列明例外；模块结构规格 delta 已备（见 specs）
- [x] 8.2 M25 立法落地：ArchUnit 固化 `application-plugin-oidc → application-plugin-oauth2` 唯一允许边及反向禁令；oidc 插件 pom 注释列明依赖与共享逻辑范围（模块结构规格 delta 已备）

## 9. 低危顺手清扫（有界）

- [x] 9.1 唯一键映射补齐剩余创建路径（角色/功能/菜单/权限系统/应用实例/授权/通知实例等先查后插点），统一映射为既有「已存在」业务错误，并发重复提交不再 500
- [x] 9.2 空值守卫批次：文件服务、通知实例、审计查询等已报告 NPE/错误码漂移点逐项定死并补边界测试
- [x] 9.3 死代码批次：按报告清单删除确认无调用方的类/方法/常量与错别字注释（含三 schema 目录 `all()`、插件侧三处死代码）
- [x] 9.4 其余低危项按「同文件同类」边界顺手修复（如错误映射兜底误报、LIKE 未转义、Basic/Bearer 方案名大小写、配置空白修剪）；超出边界的登记即止、移交后续变更，不强行并入

## 10. 登记与验证

- [x] 10.1 `docs/Bug修复跟踪.md` 登记：S1 一条暂缓条目（注明需求方自行轮转、触发条件为轮转完成）、其余发现自 BUG-063 起逐条登记（位置/现象根因/修复方案/验证方式/状态，禁止写入任何密钥值）
- [x] 10.2 `openspec validate` 通过；`mvn -q verify` 含测试全绿（先备测试 MySQL，无 Docker 跳过项在交付说明中明示）；前端三端构建通过；SAML/OIDC 本地联调各跑一遍
