# identity-hub

统一身份认证中枢（Java 21、Spring Boot 4.1.2、Maven 多模块，无 mvnw）：可插拔认证源、可插拔应用协议、登录流程编排、SSO 会话与授权码下发。唯一可运行入口是 `apps/identity-hub-starter`（`IdentityHubStarterApp`），仓库内无 CI，校验全部本地跑。

## 构建与校验（仓库根目录执行）

- 全量构建（含 Enforcer、ArchUnit、注释校验）：`mvn -q verify`
- 打包运行：`mvn -q -DskipTests package` 后 `java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar`（端口 9001）
- 单模块测试：`mvn -pl :<artifactId> -am test -Dtest=<类名> -Dsurefire.failIfNoSpecifiedTests=false`（加 `-am` 构建上游依赖，后者避免上游模块无匹配测试时失败）
- 单模块注释校验：`mvn -pl :<artifactId> checkstyle:check`；只查依赖禁令：`mvn -pl :<artifactId> validate`
- 前端（`frontend/`，Vue 3 + Vite，无 lint/typecheck 脚本）：`npm run build` 一次构建登录/管理/门户三端；`npm run dev`/`dev:admin`/`dev:portal` 分别为 5173/5174/5175，均代理到后端 9001。starter 已把 surefire 与 spring-boot 插件的 `workingDirectory` 固定为仓库根，`data/*` 相对路径依赖这一点。

## 运行与测试前置

- 数据库只支持 MySQL 8：`IDENTITY_HUB_DB_URL/USERNAME/PASSWORD`（默认 `localhost:3306/identity_hub`、`root/root`）。应用启动不执行 SQL；数据库只由 `scripts/db-init.sh` 执行 `relation/sql/{schema,data,sample-data}.sql` 写入，无自动迁移，改表直接删库重建。
- sample 环境：`scripts/db-init.sh --include-sample`、`scripts/sample-run.sh`、`sample/idpdemo/`、`sample/spdemo/`；默认端口 IdP 9010、Hub 9001、SP 8081，启动顺序 IdP → Hub → SP。公共配置在 `sample/config.properties`；仓库仅提供 `sample/config-dev.properties.template` 脱敏模板（默认全部 `enabled=false`、敏感项为 `xxxxx`、默认通知设置留空），本地真实配置写入已 gitignore 的 `sample/config-dev.properties`（缺失时脚本仍正常初始化并跳过可选邮箱/通知源数据）或通过 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件，均不得提交；sample jar 入库，`sample/run/`、`sample/logs/` 忽略。
- DB 测试需固定 MySQL 实例的 `IDENTITY_HUB_TEST_MYSQL_URL`（只到服务器、不含 schema）/`_USER`/`_PASSWORD`，账号须能 CREATE/DROP 数据库；`MySqlTestSchema` 会为每个测试类建随机 `ih_test_*` 库并执行中央脚本。未配会直接报错，不要指望 H2/嵌入式替代。
- Redis 契约测试用 Testcontainers，无 Docker 自动跳过（`disabledWithoutDocker`），本地跳过不等于通过。
- 默认缓存为进程内 memory，仅单机本地开发；登录态、认证轨迹、会话等权威状态存缓存而非 DB 表，进程重启即丢失需重新登录。生产走 `prod` profile 用 Redis（`IDENTITY_HUB_CACHE_REDIS_*`、`IDENTITY_HUB_CACHE_KEY_HMAC_SECRET`），Redis 故障 fail-closed、不自动降级到内存。
- 默认消息实现为进程内 inmemory，仅单机本地开发；消息不持久化、进程退出即丢，监听器异常只记日志不重试。生产走 `prod` profile 用 RabbitMQ（`IDENTITY_HUB_MQ_RABBITMQ_*`），至少一次投递、发布确认、有界重试后进死信。发送不参与调用方事务、不保证顺序；审计类调用方必须自行捕获发送失败，不能因异步通道故障阻断主流程。Testcontainers 的 Rabbit 契约测试无 Docker 自动跳过，本地跳过不等于通过。
- 多实例部署必须给每实例设不同的 `IDENTITY_HUB_SNOWFLAKE_WORKER_ID`/`_DATACENTER_ID`；雪花 ID 在 JSON 中以字符串传输（`@JsonLongString`），前端按字符串处理。

## 前端构建产物

- 三端 Vite 配置的 outDir 直接指向各模块的 `src/main/resources/static/frontend/{login,admin,portal}`（login 在 sso-impl，admin/portal 在对应 web 模块），产物是入库文件、`emptyOutDir: true` 会清目录。改前端后必须跑 `npm run build` 提交新产物，不要手改生成文件，也不要另建 dist 部署路径。

## 工程约束

- **兼容性**：工程处于开发阶段、尚未发布，所有变更不保留向后兼容：不留废弃接口、旧配置别名、过渡迁移或双写；重构同步更新全部调用方与测试（HTTP 路径与 JSON 线格式、OAuth2/OIDC/SAML 协议端点格式除外，归协议标准）。
- **模块边界**：三类插件只依赖各自 `*-plugin-core`、`identity-hub-core`，以及白名单中的平台基础契约 api（当前为经 plugin-core 暴露的 `identity-hub-cache-api` 与密码插件直接依赖的 `identity-hub-crypto-api`，只能依赖 api、不得依赖 impl）；整组可搬出，不引用宿主业务域类型与实现，经 plugin-core 宿主回调（账号查找、口令校验、外部主体解析、失败记录）用宿主业务能力，不直连宿主域服务。平台能力与宿主域均分 `-api`/`-impl`，消费方按需依赖 api；`*-impl` 与插件实现仅 `identity-hub-starter` 可依赖（Enforcer 本地在 leaf pom 声明，聚合/根 pom 执行不触发；starter 以 `<skip>` 豁免）。内核对具体插件实现的编译期依赖是装配例外（当前仅 OIDC 应用配置解析、邮箱/短信验证码通知桥接三项），新增例外必须在 sso-impl 的 ArchUnit 测试与 pom 注释中集中列明。业务规则归域服务，admin/portal 只做 HTTP 映射与 schema 校验，宿主不解释 OIDC/SAML 协议语义。
- **模块结构与准入**：家族为 `platform/`（共享内核 core 与 cache/mq/crypto/file 基础能力 api/impl）、`host/`（宿主业务域 api/impl 与内核 api/impl）、`apps/`（admin/portal/starter）、`plugins/`（三族插件），测试基础设施 `test-support/identity-hub-test-support` 独立于产品家族；宿主 artifact 以 `identity-hub-` 开头，包根 `com.cu.identityhub.*` 且目录与包声明一致。新增模块须自带 ArchUnit 边界测试、经 `META-INF/spring/...AutoConfiguration.imports` 自注册、实现只在 starter pom 登记。完整契约见 `openspec/specs/module-structure/spec.md`，准入清单见 `conventions/共享内核规范.md` 第 11 节。
- **共享内核**：`identity-hub-core` 零框架依赖（无 Spring/JDBC/Jackson/Redis/AMQP/BouncyCastle 及任何项目模块），只放无运行期实现的共享原语与纯工具（异常、ID、JSON、统一响应、纯资源/图片工具）；有运行期实现的基础能力契约放 `platform/*-api`，实现放对应 `platform/*-impl`（`identity-hub-cache-impl`、`identity-hub-mq-impl`、`identity-hub-crypto-impl`、`identity-hub-file-impl`）或域 impl。依赖不要上提根 pom 或 core，协议库只落在拥有它的插件（如 Nimbus 仅 OIDC 插件、OpenSAML 仅 SAML 插件；BouncyCastle 仅 SAML 插件与 `identity-hub-crypto-impl` 的 SM4-GCM 提供者），密码编码器由用户目录统一持有，`spring-boot-maven-plugin` 只在 starter（见 README「依赖归属」表）。
- **缓存语义**：缓存是短期权威状态存储而非可丢读缓存；一次性消费用 `getAndDelete`/CAS，禁止 read-then-delete；业务代码不拼 key，走领域 Store + `PrefixedCache`；bearer 凭据（授权码、token、state、session）作键前 SHA-256，PII 用 HMAC，禁止明文凭据、密码、验证码进键、日志或响应。详见 `conventions/共享内核规范.md` §5–§7。
- **消息语义**：契约在 `identity-hub-mq-api`（包 `com.cu.identityhub.mq`），实现只在 `identity-hub-mq-impl`；RabbitMQ 至少一次、发布确认、有界重试后进 DLQ，inmemory 只保证正常路径一次。发送不参与事务、不保证顺序、不做发布订阅/RPC；消息体与个人信息不得进日志，消费方必须幂等。
- **插件红线**：不得建表/DDL（表统一中央 `relation/sql`）、不得读写 `auth_trace`（宿主 `AuthenticationCompletionService` 独占）、不得自建连接池或裸调 `DataSource.getConnection()`（必须经 `JdbcTemplate`/`DataSourceUtils`，否则脱离宿主事务出现上下文已消费但轨迹未认证）、失败抛契约 `AuthenticationException` 而非宿主异常。插件配置由 `META-INF/<种类>-plugin/{pluginId}/schema.json` 声明，`secret: true` 字段不得设默认值，密钥只写不回显。插件私有状态走 scoped cache，持久密钥材料走宿主持久存储、不要进缓存。
- **对象分层与命名**：后缀即层级：PO=`*Entity`（域 impl `internal.entity` 包，与表对齐）、DAO=`*Mapper`；HTTP 用宿主 `*Req`/`*Resp` record 家族，库读模型、`*Command`、内部 `*Result` 不得直接作 HTTP 签名；业务传递用 `*Command`（写）/`*Query`（读条件，超 2 个查询参数必须封装，禁止 `Map` 传查询条件）/`*Result`（内部步骤）/`*Bo`（仓储聚合）；插件 SPI 用 Request/View/Message/Config/Result 语义词汇、禁止宿主术语（Req/Resp/Entity 等）。Repository 只返回业务对象/读模型，Entity/Mapper 不得泄漏到 Service/Controller/插件。完整规则见 `conventions/持久化对象规范.md`，由 ArchUnit 强制（豁免须集中列常量）。
- **数据库基线**：主键雪花 `BIGINT`，初始化数据（基础种子）ID 每表从 `10001` 起、测试环境数据（sample 种子）ID 每表从 `100001` 起顺序分配（根部门 `id=0` 例外），运行时不得使用 `10000-99999` 保留段；含毫秒 `create_time`/`update_time`，禁止数据库外键。详见 `openspec/specs/database-baseline/spec.md`。
- **注释**：中文注释。所有类型须有类级 Javadoc（职责与边界），带 `@author kewen`、`@since yyyy-MM-dd`（首次入仓日期，不随修改更新）；字段须说明业务含义；public/protected 方法须有 Javadoc 说明 `@param`/`@return`/`@throws`（简单 getter/setter、`@Override` 可免，但 `@Bean`、接口与跨层公共 API 不免）。核心链路（登录编排、轨迹、令牌/验证码、协议回调、加解密、权限判定、schema 密钥合并）必须在关键判断处注释解释「为什么」。Checkstyle 只强制 `src/main/java`，失败先补注释、禁止关规则绕过；测试类须有类级 Javadoc、测试方法靠方法名自解释。完整规则见 `conventions/代码注释规范.md`。
- **安全**：授权码、令牌、密钥、验证码、SMTP 密码等不得出现在响应、异常消息、日志或缓存键中。`sample/sample-data.sql` 与 `sample/idpdemo/init.sql` 允许本地联调凭据，生产前必须轮换，且不得复制到其他代码、文档或配置。本地 mock 短信验证码只写 gitignore 的 `data/sms-outbox/`、`data/notification-sms-outbox/`，不得打日志或回响应。

## 变更与文档指针

- 行为变更走 OpenSpec：已发布契约 `openspec/specs/`，进行中变更 `openspec/changes/`；动到模块边界/共享内核先开变更再改代码。
- **Bug 修复记账**：非需求变动的缺陷修复（扫描发现、联调/测试发现、线上问题等）与暂缓未修项，必须在同一变更中登记到 `docs/Bug修复跟踪.md`：分配顺延编号 `BUG-NNN`（不复用），写明发现日期、级别、位置、现象与根因、修复方案（暂缓写原因与再次处理触发）、验证方式与状态（已修复/暂缓/待确认）；后续修复更新原条目状态，不新建重复条目。需求变更只走 OpenSpec、混杂变更只登记 Bug 部分；条目不得记录密钥/令牌/口令等敏感信息。
- 细节不要重复造在本文档里：登录流程看 `docs/登录流程完全指南.md`，协议与插件配置看 `README.md`，消息主题、队列与 DLQ 看 `docs/消息队列.md`，SAML 本地联调看 `docs/SAML本地联调.md` 与 `scripts/saml-live-e2e.ps1`（该脚本要求 identity-hub 与 kw-idp-simple 两端已启动）。
