# Proposal

## Why

全量初始化代码扫描（1734 文件、97 条发现）经逐项复核：严重 1 条、高危 5 条
全部成立，中危 27 条无完全证伪、6 条影响被高估需下调定级。问题集中在三类：
默认凭据与硬编码密钥可被任意获得者利用（H1/H5）、持有者保护与双因子/登出
确认等安全语义可通过直调 API 或改资料绕过（H3/H4/M13/M14）、以及缓存/MQ/
会话的一致性与原子性缺口（H2/M9/M16）。工程尚未发布、无兼容包袱，现在修复
成本最低；协议行为类问题（OAuth2 scope、验证码失败计数、审计存储）另开
后续变更，本变更只处理安全收紧与正确性、并发类问题。

已核查下调的 6 条（机理成立、影响收窄，修复方案不变、定级下调）：
M23 按 IP 上报的表述不成立（SPI 无 IP 字段），相邻的按提交目的地计锁定
问题移交后续变更；M2 的 HTTP 层已映射 400 而非 500；M11 回拨是抛错停摆
而非无限循环（忙等仅在序列溢出分支）；M18 无未认证数据访问实证；
M8 单凭 ID 不足以重放（移交后续变更）；M5 串行成环已被防，仅并发与
菜单校验循环残留。

决策记录（已与需求方确认）：S1 凭据文件入库——需求方自行轮转密钥，本变更
只登记暂缓条目不改代码；H1 走初始化脚本随机生成；M15 验签下沉 OIDC 插件；
M25 允许 OIDC 应用插件依赖 OAuth2 应用插件（逻辑共享、立法而非重构）。

## What Changes

- **BREAKING** 基础种子凭据：`scripts/db-init.sh` 初始化时随机生成种子管理员口令（bcrypt）与两个内部应用 clientSecret，以占位符替换写入 `relation/sql/data.sql` 的渲染副本，明文口令只输出一次；种子中不再有固定口令。已有初始化库不受影响，文档补轮换清单。
- **BREAKING** `LoginSteps` 删除 `bindSessionId` 字段投影（前端零消费），`currentSteps` 不再向浏览器暴露真实会话凭据。
- **BREAKING** 登出确认标记：参数字面量 `__logout_confirmed=true` 不再被接受，改为服务端签发、绑定会话、一次性消费的确认令牌；CSRF 豁免收窄。
- **BREAKING** 业务异常响应 `message` 只返回公共消息，`detail`（含 ID 与内部诊断）仅落日志，修正 `GlobalExceptionHandler` 四处回显并更新固化回显的测试。
- H4：平台管理员持有者保护扩展到 `user.update` 的邮箱/手机号/用户名修改，堵住「改持有者邮箱→验证码以其身份登录」的接管路径。
- M13：第二步 begin/finish 拒绝空/缺白名单，并复检排除第一步来源实例，直调 API 不得跳过名单或复用同源实例。
- H5：prod 配置中 `sp-code-secret` 改为无默认值的环境变量占位（缺失启动失败），已声明的本地基线值仅供本地开发。
- H2：RabbitMQ 发布在 confirm 后于有界窗口内可靠判定 `basic.return`（CorrelationData 返回消息或 latch 等待），判定前不移除状态，未路由消息不得报成功。
- 缓存/会话原子性：Redis 损坏值不再无条件删 key（失败关闭或比对删）；内存缓存容量检查与写入原子化；会话 `update/touch` 改走缓存 CAS（`replace`）+ 有界重试；雪花序列溢出等待有界（park/yield 后抛错）。
- MQ 解码入口校验 body 非空且不超过 `maxPayloadBytes`。
- M1/M2/M4：工号/部门编码创建侧字符集与权限主体语法对齐、装载侧逐主体跳过非法项失败关闭；应用准入域统一翻译 `PermissionException` 为域异常；准入建行捕获唯一键冲突映射业务错误、删行守卫串行化（锁后计数）。
- M3：三处仓储直调 `IdWorker.getId()` 改为注入共享雪花生成器，与多实例 worker/datacenter 配置一致。
- M5（残留部分）：菜单环校验补 visited 防环、校验移入事务并在锁内复检。
- M19/M20：prod 对雪花 worker/datacenter 未显式配置启动失败；三处会话 Cookie 统一 `Secure`/`SameSite`，prod 未启用 Secure 时启动失败。
- M18：会话过滤器按 servletPath + 段级剥离分号参数匹配，拒绝 `%3b` 等异常编码，补分号路径回归测试（定级：防 500 与未来端点继承风险）。
- M22（廉价收敛）：未签名 SAML LogoutRequest 一律先确认，删除确定性 NameID 静默终止路径；完整签名校验（SP 证书）不在本变更。
- M27：SAML Redirect 解压读取设上限（超限按无效请求拒绝）。
- M7：登录前端禁止把含口令/验证码的错误对象整体打入控制台，只记 status 与服务端 code；修改后重跑 `npm run build` 并提交产物。
- M15：内部客户端的 discovery + id_token 验签从内核 `DefaultInternalAppLoginClient` 下沉到 OIDC 插件类，内核只保留配置解析器依赖与验签 Bean 调用；`com.nimbusds` 仅存在于 OIDC 插件，ArchUnit 增补内核禁令，sso-impl pom 去除对传递依赖的暧昧使用并加注释列明例外。
- M25：模块结构规格立法——允许 `application-plugin-oidc` 编译依赖 `application-plugin-oauth2`（impl，协议逻辑共享），禁止反向；ArchUnit 与 pom 注释同步固化。后续变更的非目标见下。
- 低危 64 条中与本变更模块重叠的顺手项随批并入（唯一键映射、空值守卫、死代码、口令日志同型点等），逐条登记后关闭；与协议行为相关的低危项移交后续变更。
- S1：仅在 `docs/Bug修复跟踪.md` 登记暂缓条目（需求方自行轮转三个凭据），本变更不改该文件、不动 git 历史。

非目标（后续变更 `harden-protocol-and-audit-contracts`）：M24 OAuth2 scope 校验/传播与 userinfo 按 scope 过滤、M23 验证码失败计数的账号绑定口径、M8 审计 ID 哈希存储、M6/M21 批量查询与图标性能、SAML SP 证书签名校验的完整方案。

## Capabilities

### New Capabilities

- 无。本变更不引入新能力，全部是既有能力要求收紧或实现对齐。

### Modified Capabilities

- `module-structure`: 内核对 Nimbus 的直用退出规格（例外#1 收窄为配置解析器 + OIDC 插件内验签 Bean，`com.nimbusds` 仅允许存在于 OIDC 插件）；新增插件间允许边 `application-plugin-oidc → application-plugin-oauth2`，反向禁止。
- `application-plugin-spi`: 登出处置视图的「已确认」事实只能由服务端签发、绑定会话、一次性消费的确认令牌产生，客户端提交的字面标记不构成确认。
- `api-error-handling`: 业务/授权/用户目录/权限异常的响应 `message` 必须为公共消息，`detail` 只能进日志、不得进入响应。
- `admin-console`: 平台管理员持有者保护覆盖 `user.update` 对邮箱/手机号/用户名的修改（非持有者不得改持有者的登录标识）。
- `cache-abstraction`: 读取到无法解码的值时不得无条件删除该 key（失败关闭或精确比对删除），缓存仍是权威状态存储。
- `saml-application-plugin`: 未签名 LogoutRequest 不得经确定性 NameID 兜底静默终止会话，必须先确认；NameID 兜底只在请求已验签时适用。

## Impact

- Affected code: `scripts/db-init.sh`、`relation/sql/data.sql`（占位符化）；`host/identity-hub-sso-api`（LoginSteps）、`host/identity-hub-sso-impl`（LoginServiceImpl、ApplicationLogoutService、CacheLoginSessionStore、GlobalExceptionHandler、DefaultInternalAppLoginClient、SessionCookieManager、CsrfFilter）；`host/identity-hub-cache`（RedisCache、InMemoryCache）；`host/identity-hub-core`（SnowflakeIdGenerator）；`host/identity-hub-mq-impl`（RabbitMessagePublisher、MqMessageCodec）；`host/identity-hub-user-directory-impl` 与权限/应用域 impl（M1/M2/M3/M4/M5）；`apps/identity-hub-admin-web`、`apps/identity-hub-portal-web`（过滤器、Cookie、持有者保护）；`apps/identity-hub-starter` 配置（H5/M19/M20）；`plugins/application-plugin-oidc`（验签下沉）、`plugins/application-plugin-saml`（M22/M27）；`frontend/`（M7 及同型日志点）。
- APIs: `currentSteps` JSON 删除 `bindSessionId`；错误响应 `message` 内容变更（回归 `GlobalExceptionHandlerTest` 与客户端预期）；登出确认参数契约变更；`LoginSessionStore` 接口改为 CAS 语义（内部契约，同步全部调用方与测试夹具）。
- Dependencies: 内核不再以传递方式获得 Nimbus（OIDC 插件验签类内部使用）；无新增外部依赖、无 SNAPSHOT；`db-init.sh` 生成随机值仅用脚本现有工具集（`od`/`openssl` 择一，明细见 design）。
- Data: 种子 SQL 结构不变（仅凭据值占位符化），全新初始化即新口径；已初始化库不受影响，轮换靠文档清单与管理员改密动作，不写迁移（开发阶段约定：删库重建）。
