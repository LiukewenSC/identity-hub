# Design

## Context

扫描报告与逐项复核结论见 proposal.md。本文只定跨模块选型与有争议的实现路径，
单点小改（M2/M3/M7/M12/M27、M17 四处回显等）的修法在 tasks 中直接列明，不展开。

现状关键事实（已核）：
- 登录双因子规格（`second-factor-authentication`）已要求白名单与排除第一步来源，
  M13 是实现未执法而非规格缺失；SAML 未签名静默终止（M22）则相反，是规格
  明文要求（`saml-application-plugin` 归属判定条），必须改规格。
- 密码过期机制存在（`password_expired_time` + 过期拒绝）但无自助改密端点，
  故 H1 不能靠「种子口令直接过期」收口。
- 内核 `DefaultInternalAppLoginClient` 直用 Nimbus 的成因是类注释所述「不直调
  token 服务 Bean，保证客户端认证与协议校验与外部 SP 一致」——要保留回环换码
  经真实端点的结构，只把验签实现移出内核。

## Goals / Non-Goals

- Goals: 默认凭据与硬编码密钥清零（新初始化口径）；安全语义（持有者、双因子、
  登出确认、错误文案）全部改为服务端事实判定；缓存/MQ/会话一致性缺口收口；
  内核 Nimbus 直用退出并由守卫测试锁死；M25 插件间依赖立法。
- Non-Goals: S1 的 git 历史与三份凭据轮转（需求方自行处理，本变更只登记）；
  OAuth2 scope、验证码失败计数口径、审计存储哈希、性能批量化（后续变更）；
  SAML SP 证书签名校验完整方案（本变更只做未签名强制确认的廉价收敛）；
  已初始化数据库的自动迁移（开发阶段约定删库重建，文档清单替代）。

## Decisions

### D1 H1 种子凭据脚本随机生成

- `relation/sql/data.sql` 中三处凭据值改为占位符：
  管理员密码哈希 `__IH_SEED_ADMIN_PASSWORD_HASH__`、两个 clientSecret
  `__IH_SEED_ADMIN_CLIENT_SECRET__` / `__IH_SEED_PORTAL_CLIENT_SECRET__`。
- `scripts/db-init.sh` 执行基础种子前渲染一份临时 SQL（`sed` 以 `|` 为分隔符
  替换占位符；三值字符集分别为 bcrypt 字母表与 hex，不含 `|`/`&`），再喂给
  现有 `run_sql_file`。直接执行 `data.sql` 原文件（占位符未替换）时脚本显式
  拒绝，避免把占位符当口令写库。
- clientSecret：环境变量 `IDENTITY_HUB_SEED_*_CLIENT_SECRET` 优先，未设时
  `od -An -N24 -tx1 /dev/urandom` 生成 hex（Git Bash 与 Linux 均有 `od`）。
- 管理员口令：环境变量 `IDENTITY_HUB_SEED_ADMIN_PASSWORD_HASH` 优先（已预计算
  bcrypt 时整链跳过明文）；否则生成一次性明文（hex 32 字符），bcrypt 计算按
  顺序尝试 `python3`（bcrypt 模块）→ `htpasswd -bnBC 10`，都不可用则快速失败
  并给出「装其一或预计算哈希传入」的指引。明文仅在生成时打印一次并提示立即改密。
- 兼容性：`seed_state` 守卫保证重复执行不覆盖既有凭据（渲染值在重跑时被守卫
  丢弃，脚本打印提示）；已初始化库不受影响，README 补「已初始化环境须手工
  轮换管理员口令与内部 clientSecret」清单。备选否决：Java 启动期检测默认口令
  并强制改密——无改密端点，成本高于脚本侧生成。

### D2 H2 RabbitMQ 不可路由消息可靠判定

- 判定顺序改为：confirm ack → 先查 `CorrelationData.getReturnedMessage()` →
  再查 `ReturnState`；`onReturned` 只标记状态、不再移除状态，
  `returnStates.remove` 只在判定完成后由 `finally` 执行（现状在回调里先移除，
  是竞态主因）。AMQP 帧在同一连接上按序分发，return 通常先于 ack 到达时
  前两步即可判定；CorrelationData 的 returnedMessage 是 Spring 在 return
  回调时回填的权威来源，优先级最高。
- 否决「ack 后 latch 等有界窗口」：可路由消息永远等不到 return，每次发布
  都要白等窗口期，吞吐代价与收益不成比例。
- 残余风险：极端重排下 return 晚于 ack 且晚于 `finally` 移除时仍会落入
  untracked WARN——保留该日志为最后防线并计入风险清单（见 Risks）。

### D3 M14 登出确认改服务端一次性令牌

- 确认页渲染时（主模块）签发随机令牌（32 字节随机 → base64url），缓存存储：
  key = `PrefixedCache` 命名空间下令牌的 SHA-256，value = {会话标识摘要，
  登出参数摘要}，TTL 5 分钟。提交确认时 `getAndDelete` 一次性消费，校验
  会话与参数两项摘要一致后才以 `confirmed=true` 重调插件解析。
- 客户端提交的字面标记（如 `__logout_confirmed=true`）一律不再产生已确认
  事实；Arrival（RP 发起的 GET/POST）不要求 CSRF 令牌，确认提交（同源表单）
  要求 CSRF 令牌并由 CsrfFilter 校验——豁免范围从「全部 logout POST」
  收窄为「仅到达入口」。
- 被否决的轻量方案：仅加 SameSite Cookie 防登出 CSRF——confirm 标记仍可由
  同站脚本伪造，不能替代令牌绑定。

### D4 M15 验签下沉 OIDC 插件（接口形态）

- 在 `application-plugin-oidc` 新增内部客户端验签类（命名随实现），对外契约：
  输入原始 `id_token`、期望 issuer/audience/nonce、discovery 地址来源
  （issuer 派生），返回已验签声明视图（至少 sub 与原始声明 map），失败抛
  插件契约异常（键名无关，由内核译为既有业务错误）。discovery 拉取、JWKS
  解析、RSASSA 验签、iss/aud/exp/nonce 校验全部随类迁入插件模块，
  `HttpClient` 调用一并移入。
- 内核 `DefaultInternalAppLoginClient` 删除全部 `com.nimbusds.*` import 与
  验签代码，只注入验签 Bean 接口（impl 来自 OIDC 插件，沿用装配例外既有通道）；
  回环换码仍经真实 OIDC 端点 HTTP 调用，类注释承诺不变。
- 守卫：`KernelModuleBoundaryTest` 增补对 `com.nimbusds..` 的禁令（内核包），
  并断言 Nimbus 只允许出现在 `application-plugin-oidc`；同步修订
  `module-structure` 规格例外#1 的表述与 sso-impl pom 注释；顺带移除 pom 中
  主源码未使用的 BouncyCastle 编译依赖（报告子项）。

### D5 M16 会话更新 CAS

- `LoginSessionStore` 契约改为携带版本：`findById` 返回条目（含缓存 revision），
  `update(session, revision): boolean`、`touch(session, revision): boolean`
  走 `PrefixedCache.replace`；`LoginFlowEngine` 调用处有界重试 3 次
  （重读-重放变更-再 CAS），重试耗尽抛既有业务错误而非静默覆盖。
- `touch()` 现无生产调用方，随契约一并改造并补调用方测试替身；
  `revokeAllForUser` 等删除路径不变（删除语义天然原子）。

### D6 Cookie 与 prod 启动守卫（M19/M20）

- 新增 Cookie 属性配置（Secure、SameSite），三处写入方（SSO 会话/CSRF、
  内部应用会话、登录流绑定）统一走同一配置出口，含清理 Cookie 路径。
- 默认 SameSite=Lax；Secure 默认关（本地 HTTP 开发不破），但 prod profile
  下 Secure 未开启或雪花 worker/datacenter 未显式配置时启动失败，
  实现镜像现有 `CacheConfiguration` 的 prod 守卫写法。
- M20 的 SameSite 对跨站 POST 到达类端点（SAML/OIDC 回调）的影响：到达请求
  不依赖会话 Cookie 携带状态（协议参数自包含），确认提交是同源请求，
  故 Lax 不破现有流程；上线前以 SAML/OIDC 本地联调各跑一遍验证。

### D7 M1 编码字符集统一

- 写侧收口：`DefaultUserManagement` / `DefaultOrganizationManagement` 对
  employeeNo/deptCode 按 `AuthzCode` 语法（ASCII `[A-Za-z0-9._-]`、首尾字母
  数字、长度沿用现上限）校验，非法值在创建/更新即拒绝。
- 读侧失败关闭：`loadSubjects` 逐主体跳过语法非法项并记录计数日志（不记
  原值里的个人信息），禁止一项脏数据使整表判定抛错。存量种子数据均为
  合规值（`E0001`/`ROOT`），无需数据订正；开发库重建时口径自动对齐。

### D8 M22 未签名 SAML 登出强制确认（廉价收敛）

- `SamlLogoutService`：LogoutRequest 未验签时一律返回先确认结论；
  删除「无 SessionIndex 时以确定性 NameID 命中即静默终止」路径。
- 规格同步：`saml-application-plugin` 归属判定条改为「NameID 兜底仅在请求
  已验签时适用；未验签不得静默终止」。完整验签（SP 证书配置 + Redirect/
  POST 签名校验）进后续变更，非本变更目标。

## Risks / Trade-offs

- [H2 残余帧重排] return 晚于判定与状态移除时消息仍可能报成功 → 保留 untracked WARN 并在其语句注明「发布方应以消费侧对账兜底」；接受残余概率，换取无窗口期等待的吞吐。
- [H1 脚本生成依赖] 无 python bcrypt/htpasswd 的环境初始化中断 → 环境变量预计算哈希为一等公民路径，错误信息给出两条可执行指引；`od` 缺失时回退 `openssl rand`。
- [M17 文案变更] 客户端若依赖 `field: REQUIRED` 式 detail 文本做分支 → 全仓检索前端对 message 的依赖点并同步；字段级校验如需保留，走后续结构化错误设计（本变更只保证 detail 不外泄）。
- [M20 SameSite] 某些跨站嵌入式登出/回调场景可能丢会话 → 以本地联调验证为上线门槛，必要时对特定端点单独放宽并在设计评审记录。
- [M15 下沉] 验签类迁入插件后内核回环登录多一层间接调用，排障链路变长 → 插件类抛契约异常携带归一化原因码，内核日志记录原因码（不记令牌）。
- [批量低危顺手项] 每模块顺带项可能扩大单个 PR 的评审面 → tasks 按模块分节、每节独立验证，顺手项超出「同文件同类」边界的单独立项登记即止，不强行并入。

## Migration Plan

- 数据：无迁移脚本。开发库删库重建走新种子口径；已部署实例按 README 轮换清单手工处理（管理员改密、两个 clientSecret 轮换、sp_code 密钥轮换），sp_code 无状态故轮换无在途数据问题。
- 前端：M7 修改后执行 `npm run build` 提交三端新产物（仓库既有约定），后端与前端同提交交付。
- 验证门槛：`mvn verify`（需先备好测试 MySQL，全量含测试）通过；前端构建通过；SAML/OIDC 本地联调（`scripts/saml-live-e2e.ps1` 前置两端已起）各跑一遍；未跑的 Testcontainers 项在 PR 说明中明示「本地跳过不等于通过」。
- 回滚：代码按批拆分提交，可逐批回退；回滚 H1 后新建库将恢复固定口令口径，回滚时须在发布说明中显式标注。
