# Identity Hub · 统一身份认证中枢

**插件化的统一身份认证平台：一次登录，安全进入全部应用。**

Identity Hub 面向企业多应用环境，把账号、认证、授权、应用接入与审计收进一个统一中枢：用户在任何一个系统登录后，通过单点登录进入被授权的全部应用；管理员在同一套 5A 管理面里治理账号、认证源、应用授权与审计。认证方式与应用协议全部插件化——接入一种新认证方式或一种新应用协议，只是增加一个插件模块，不改动宿主登录主流程。

| 技术栈 | 版本 |
|---|---|
| 后端 | Java 21 · Spring Boot 4.1.2 · Maven 多模块 · MyBatis-Plus |
| 前端 | Vue 3 · Vite · Element Plus（登录 / 管理 / 门户三端） |
| 数据库 | MySQL 8（唯一支持） |
| 生产基础设施 | Redis · RabbitMQ · S3 兼容对象存储（可选，单机开发零依赖） |

![统一登录页：管理端进入时列出全部已启用的认证源](docs/images/login.png)

> 登录页没有授权上下文时不可直接打开——必须从某个应用的授权入口进入（见"应用驱动登录"）。

## 界面概览

管理端按 5A 分组（账号 / 认证 / 授权 / 应用 / 审计 / 设置），侧栏、路由守卫与接口判定共用同一套权限逻辑，不同角色看到的菜单和可调用接口严格按授权范围收敛：

| 管理端 · 组织与人员 | 管理端 · 认证源 |
|---|---|
| ![管理端组织与人员工作台](docs/images/admin-org-users.png) | ![管理端认证源列表](docs/images/authentication-sources.png) |
| 管理端 · 应用实例 | 用户门户 · 我的应用 |
| ![管理端应用实例列表](docs/images/applications.png) | ![用户门户应用列表](docs/images/portal.png) |

登录审计记录每次登录成功/失败、会话复用、应用准入拒绝与授权放行，可按时间、类别、动作、结果、操作者、目标、应用、认证源、IP 与结果码结构化查询：

![管理端登录审计](docs/images/audit-logins.png)

## 核心特点

### 1. 双向插件化：既是 IdP，也是联邦客户端

插件分三族，全部遵循同一套模块边界——插件只依赖各自的 `*-plugin-core`、共享内核 `identity-hub-core` 与白名单平台基础契约 api（当前为经 plugin-core 暴露的 `identity-hub-cache-api` 与密码插件依赖的 `identity-hub-crypto-api`），不引用宿主业务类型与实现，宿主业务能力经回调接口使用：

```text
外部应用 (SP) ──OAuth2/OIDC/SAML──▶ Identity Hub ──OIDC/SAML 联邦──▶ 外部 IdP
                                  （登录状态机编排）        │
本地密码 / 邮箱 / 短信验证码 ───────┘                  企业微信、钉钉等
                                  │
                        通知插件: 邮件 / 短信 / ServerChan
```

- **应用插件**（Hub 作为身份提供方）：OAuth2、OIDC（Discovery / JWKS / `id_token` / userinfo 全套标准端点）、SAML 2.0 IdP（metadata、签名断言、单点登出）。
- **认证插件**（Hub 作为登录方）：密码、邮箱验证码、短信验证码（本地认证），OIDC、SAML（跳转外部 IdP 联邦登录）。
- **通知插件**：邮件（SMTP）、短信、ServerChan，为验证码发送等出站场景提供可替换通道。

新增一种认证方式 = 新增一个插件 jar 并在 starter 登记一条依赖，宿主登录状态机、会话建立与协议回调零改动。插件配置由插件随包声明的 schema 驱动，管理端据此自动渲染表单；密钥字段只写不回显、不得设默认值。

### 2. 应用驱动登录：管理端和门户本身就是应用

这是 Identity Hub 与常见"前台另做一套登录页"方案的关键区别——**管理端与用户门户没有专属后门，它们就是 Identity Hub 自己发行的两个 OIDC 应用实例**，与外部应用走同一条授权码流程、同一套登录状态机、同一套会话与登出语义：

- 无端内会话时自动发起标准授权请求（`response_type=code` + `state`/`nonce`），已有 SSO 会话时快速回跳，登录后恢复进入前的深链页面；
- 两端实例受保护，不可停用、不可删除，入口永远可用；
- 能进入管理端，必须在内置权限系统中持有准入角色（可按应用维护准入行）；任意已认证用户可进入门户；
- 两端会话相互独立，任一端登出经标准 RP-initiated 流程终止 IdP 会话且不影响另一端；
- 登录页无授权上下文直接打开会被拒绝，不创建登录态、不回退到默认应用。

每个应用在登录时携带自己的规则，规则在登录态创建时快照，中途改配置不影响进行中的登录：

- **按应用的第二步认证**：应用可要求第二步（双因子）。已有仅完成第一步的 SSO 会话访问该应用时，不重做第一步、直接补第二步；第二步必须与第一步身份一致，无可用第二步方式时失败关闭、绝不跳过。
- **按应用的准入授权**：签发任何协议凭据之前按准入行判定当前用户能否进入该应用。准入主体支持五种表达：`USER:<工号>`、`DEPT:<部门编码>`、`RELATIONDEPT:<部门编码>`（含下级）、`ROLE:<权限系统>:<角色>`、`DEPT_ROLE:<部门>:<系统>:<角色>`。没有任何准入行命中的用户一律拒绝（失败关闭），**连系统管理员也不豁免**外部应用准入。

### 3. 完整的 5A 能力

管理端以 5A 为导航骨架，能力与页面一一对应，不是占位：

| 维度 | 能力 | 说明 |
|---|---|---|
| **账号 Account** | 组织与人员、账号策略、数据字典 | 部门树 + 人员工作台；主部门唯一、兼职多部门；密码强度/有效期、登录失败锁定，禁用/锁定/归档即时踢下线；数据字典按用户/部门/角色定义扩展字段，支持文本/数字/单选列表/布尔、默认值、可选落库加密与展示加密（展示脱敏） |
| **认证 Authentication** | 登录状态机、5 种认证插件、第二步认证 | 服务端驱动的登录编排，可选认证源、OTP 类验证码、外部 IdP 联邦；策略按应用生效 |
| **授权 Authorization** | 多权限系统 RBAC、应用准入、动态菜单 | 权限系统 / 角色 / 功能 / 菜单全维度带系统隔离，应用可绑定任一权限系统；内置系统受保护不可被外部应用绑定 |
| **应用 Application** | 三种应用协议接入、门户单点启动 | OAuth2 / OIDC / SAML 三类应用实例，门户只展示准入命中的应用，启动端点二次复核准入且跳转目标只来自服务端登记 |
| **审计 Audit** | 登录审计、操作日志 | 登录、会话、应用准入、管理操作四类事件持久化留存（默认 180 天），结构化过滤查询；审计通道故障不改变业务执行结果 |

设置分组下还提供通知源管理与签名密钥管理：OIDC `id_token` 与 SAML 断言的签名密钥统一为全局作用域，密钥集在 `NEXT → ACTIVE → RETIRED` 间轮转，管理面只发布公钥/证书，永不接触私钥。

### 4. 为企业级登录安全而设计

登录的复杂度来自真实场景：跨应用 SSO、不同应用不同安全强度、凭据重放、插件不可信边界。Identity Hub 的核心机制（详见 `docs/登录流程完全指南.md` 与 `docs/登录流程核心设计决策说明.md`）：

- **服务端驱动状态机**：下一步做什么永远由后端决定，前端只按返回的阶段渲染。增减认证步骤、按应用加第二步，改后端一处即可。
- **三种凭据生命周期分离**：认证轨迹（一次性交互凭据）、登录态（一次登录流程）、登录会话（跨应用 SSO）各自独立过期、独立信任级别，不混用一个 sessionId 贯穿全程。
- **一次性消费防重放**：认证轨迹与授权码均原子一次性消费；跳转型认证中宿主先校验轨迹归属、再允许插件向外部 IdP 换取令牌，失效轨迹不会触发任何外部调用。
- **插件信任边界收口**：认证轨迹的核验与回填由宿主独占，插件拿不到宿主实体、写不了宿主表、伪造不了登录态；插件失败统一抛契约异常。
- **密钥与凭据纪律**：授权码、令牌、验证码、SMTP 密码等绝不进入响应、异常消息、日志或缓存键明文（作键前哈希、PII 用 HMAC）；实例密钥只写不回显。

### 5. 单机开箱，生产可横向扩展

- 单机开发：进程内缓存与进程内消息，零额外中间件即可运行完整登录与管理功能；
- 生产（`prod` profile）：Redis 缓存（会话与轨迹等短期权威状态）、RabbitMQ 消息（至少一次投递、发布确认、有界重试后进死信）、S3 兼容文件存储（MinIO / OSS / AWS 同一套代码），Redis 故障失败关闭、不静默降级；
- 多实例部署只需为每实例设置不同的雪花 ID 工作位（`IDENTITY_HUB_SNOWFLAKE_WORKER_ID`/`_DATACENTER_ID`）。

## 功能矩阵

### 认证插件（Hub 如何确认你是谁）

| 插件 | 类型 | 说明 |
|---|---|---|
| 密码（`password`） | 页内 | 用户名 + 口令，口令哈希由用户目录统一持有（bcrypt 委托编码器），失败计数与账号锁定联动 |
| 邮箱验证码（`email-code`） | 页内 | 按邮箱定位本地账号；自有 SMTP 或复用邮件通知源两种投递模式 |
| 短信验证码（`sms-code`） | 页内 | 按手机号定位本地账号；当前 mock 通道，真实通道按渠道插件扩展 |
| OIDC 联邦（`oidc`） | 跳转 | 作为 OIDC 客户端对接外部 IdP，授权码 + PKCE S256 + `state`/`nonce` 全校验 |
| SAML 联邦（`saml`） | 跳转 | 作为 SAML SP 对接外部 IdP，真实签名断言校验，NameID 映射本地工号 |

### 应用插件（应用如何接入 Hub）

| 插件 | 能力 |
|---|---|
| OAuth2 | 授权码模式、一次性授权码、标准 token / userinfo 端点 |
| OIDC | Discovery、JWKS、`id_token`(RS256) 签发、userinfo、RP-initiated 登出；签名密钥全局轮转 |
| SAML 2.0 | IdP metadata、Redirect 收请求 / POST 发断言、IdP 发起登录、单点登出（Redirect + POST 双绑定） |

### 通知插件（出站通道）

| 插件 | 能力 |
|---|---|
| 邮件 `system_notify_email` | 用户通知 + 系统通知，SMTP 纯文本 |
| 短信 `system_notify_sms` | 用户通知（v1 mock 通道） |
| ServerChan `system_notify_serverchan` | 系统通知（固定目的地渠道，被动接收无收件人配置） |

每个通知插件同一时刻至多一个启用实例（可保留多份禁用配置随时切换）；用户通知默认源与系统通知默认源相互独立。

## 快速开始

### 前置条件

- JDK 21、Maven 3.9+（仓库无 mvnw）
- MySQL 8（唯一数据库；应用启动不执行任何 SQL，必须先初始化）
- Node.js（仅在需要重新构建前端时；构建产物已随仓库入库）

### 最快启动：一键拉起三端 sample 环境（推荐）

```bash
# 1. 构建（仓库根目录执行）
mvn -q -DskipTests package

# 2. 重建数据库并依次拉起 IdP(9010) → Hub(9001) → 演示 SP(8081)
./scripts/sample-run.sh --reset --yes
```

`sample-run.sh` 会先执行 `db-init.sh --include-sample`（删除并重建 `identity_hub` 与 `kw_idp_simple`，写入基础种子与演示用户、部门、认证源、三个演示应用），再依次启动外部 IdP 示例、Hub 与演示 SP；前台 Ctrl+C 或 `./scripts/sample-stop.sh` 停止，`--detach` 后台运行。演示账号、部门与对接配置见 `sample/README.md`。

sample 环境的两个示例应用来自独立开源项目：

- **上游 IdP 示例**：[kw-idp-simple](https://gitee.com/LiuKewenSc/kw-idp-simple)，启动在 `http://localhost:9010/`，IdP 演示账号 `admin / admin123`。
- **下游 SP 示例**：[kewen-framework](https://gitee.com/LiuKewenSc/kewen-framework) 仓库下的 `sample/login-boot-sample`，启动在 `http://localhost:8081/`，从登录页选择 Hub 入口发起授权。

| 组件 | 地址 | 演示账号 |
|---|---|---|
| IdP 示例（kw-idp-simple） | `http://localhost:9010/` | `admin / admin123` |
| Hub 管理端 | `http://localhost:9001/frontend/admin/` | `admin / admin123`（首次登录后请立即改密） |
| Hub 用户门户 | `http://localhost:9001/frontend/portal/` | `admin / admin123`（同上）、`user1 / password1`、`kewen / kewen123` |
| 演示 SP（login-boot-sample） | `http://localhost:8081/` | 从登录页选择 Hub 入口 |

### 仅启动 Hub（接入自己的数据库）

```bash
# 1. 构建（仓库根目录执行）
mvn -q -DskipTests package

# 2. 初始化数据库：基础种子（仅管理员 admin）或含演示数据的 sample 种子
./scripts/db-init.sh                    # 基础种子
./scripts/db-init.sh --include-sample   # 追加演示用户、部门、认证源与三个演示应用

# 3. 启动（唯一可运行入口，端口 9001）
java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar
```

数据库连接默认 `localhost:3306/identity_hub`、`root/root`，用环境变量 `IDENTITY_HUB_DB_URL` / `IDENTITY_HUB_DB_USERNAME` / `IDENTITY_HUB_DB_PASSWORD` 覆盖。Windows 下脚本在 Git Bash / WSL 中执行；数据库、端口、jar 路径等公共配置集中在 `sample/config.properties`。仓库仅提供脱敏模板 `sample/config-dev.properties.template`（默认全部 `enabled=false`、敏感项为 `xxxxx`、默认通知设置留空）；本地 `sample/config-dev.properties` 已 gitignore 且不提交，按需执行 `cp sample/config-dev.properties.template sample/config-dev.properties` 后填写并替换占位值。未创建该文件时脚本仍可正常初始化，只跳过可选的邮箱验证码 SMTP、通知源实例与通知设置数据；真实密钥请放在本地文件或通过 `IDENTITY_HUB_CONFIG_DEV` 指向的仓库外文件，不得提交。

### 种子凭据与轮换

基础种子管理员 `admin` 的默认口令为 `admin123`（首次登录后必须立即修改，禁止在生产环境保留默认口令）；两个内部应用（管理端、用户端）的 `clientSecret` 仍由 `db-init.sh` 初始化时随机生成并以占位符渲染写入，可用环境变量 `IDENTITY_HUB_SEED_ADMIN_CLIENT_SECRET`、`IDENTITY_HUB_SEED_PORTAL_CLIENT_SECRET` 预置。`seed_state` 守卫保证重复执行不覆盖已有凭据。

已初始化数据库的轮换清单（脚本渲染不回溯存量库）：①首次登录管理端立即修改 `admin` 的默认口令 `admin123`（修改后按 bcrypt 保存）；②在应用插件实例管理中轮换管理端/用户端内部应用的 `clientSecret` 并同步部署侧配置；③轮换部署级对称加密密钥（`identity-hub.crypto.symmetric.keys.*`，如 `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_SP_CODE_V1`、`IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_DICTIONARY_V1`，Base64 编码且长度按所声明算法要求，当前 `AES_256_GCM` 为 32 字节）并重启，可保留旧 keyId 版本材料用于解密历史密文；④prod 环境必须显式提供上列环境变量，缺失时启动失败，且不得保留默认管理员口令。

### 访问入口

启动后访问 `http://localhost:9001/`：

| 入口 | 地址 | 说明 |
|---|---|---|
| 首页 | `/` | 无需认证 |
| 用户门户 | `/frontend/portal/` | 登录后仅展示准入命中的应用（含演示应用） |
| 管理后台 | `/frontend/admin/` | 需持有管理端准入角色；种子管理员 `admin / admin123`（首次登录后请立即改密，见上文） |
| 统一登录页 | `/frontend/login/` | **不可直接打开**，必须从应用授权进入 |

sample 三端环境的演示账号见上方表格与 `sample/README.md`（三端 sample 环境按上方「最快启动」一条命令拉起）。

### 前端开发

```bash
cd frontend
npm install
npm run build        # 同时构建登录 / 管理 / 门户三端（产物直接写入后端静态目录，随仓库提交）
npm run dev:admin    # 管理端开发服务器 :5174，代理后端 :9001
```

## 部署与配置

单机开发默认进程内缓存与进程内消息（重启丢登录态，仅限本地）；生产模式启用 `prod` profile：

```bash
java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

| 配置项 | 环境变量 / 方式 | 说明 |
|---|---|---|
| 数据库 | `IDENTITY_HUB_DB_URL/_USERNAME/_PASSWORD` | MySQL 8，无自动迁移，改表删库重建 |
| 缓存（生产） | `IDENTITY_HUB_CACHE_REDIS_HOST/_PORT/_PASSWORD/_SSL`、`IDENTITY_HUB_CACHE_KEY_HMAC_SECRET` | Redis，故障失败关闭 |
| 消息（生产） | `IDENTITY_HUB_MQ_RABBITMQ_HOST/_PORT/_USERNAME/_PASSWORD/_SSL` | RabbitMQ，至少一次 + 死信 |
| 文件存储 | `identity-hub.file.provider` = database / local / s3 | 生产推荐 s3：`IDENTITY_HUB_FILE_S3_ENDPOINT/_REGION/_BUCKET/_ACCESS_KEY/_SECRET_KEY` |
| 雪花 ID（多实例必填） | `IDENTITY_HUB_SNOWFLAKE_WORKER_ID/_DATACENTER_ID` | 每实例必须不同 |
| Issuer 基地址 | `IDENTITY_HUB_ISSUER_BASE_URL` | 经反向代理部署时须改为对外地址 |
| 对称加密密钥（数据字典） | `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_DICTIONARY_V1` | 逻辑密钥 `identity-hub.crypto.symmetric.keys.dictionary`（`required: false`）的 Base64 编码 32 字节 AES-256 密钥，用于存储加密字典值与默认值落库（`storageEncrypted=true`，读取时解密），密文为 `ihc1.` 统一信封；可用 `openssl rand -base64 32` 生成；未使用存储加密定义时不依赖密钥，但缺失/非法或解密失败按失败关闭处理，不回退明文；展示加密（`displayEncrypted` + `maskConfig`）只影响普通读取的展示形态，定义管理查询的默认值仍为可读明文 |
| 对称加密密钥（sp_code） | `IDENTITY_HUB_CRYPTO_SYMMETRIC_KEY_SP_CODE_V1` | 逻辑密钥 `identity-hub.crypto.symmetric.keys.sp-code`（`required: true`）的 Base64 编码 32 字节 AES-256 密钥，用于 `sp_code` 载荷加密；可用 `openssl rand -base64 32` 生成；缺失/非法启动失败；密文为 `ihc1.` 统一信封，旧 `login-demo.sp-code-secret` 与旧密文不再兼容 |

统一加密服务同时内置可选算法 `AES_128_GCM`（JDK 原生，16 字节密钥）、`SM4_GCM`（国密，BouncyCastle 轻量 API，16 字节密钥）与 `CHACHA20_POLY1305`（JDK 原生，32 字节密钥），仅通过新逻辑密钥的 `algorithm` 选用；现有 `dictionary` / `sp-code` 仍保持 `AES_256_GCM` 与 32 字节密钥材料。密钥生成按算法长度选择 `openssl rand -base64 32` 或 `openssl rand -base64 16`，详见 `docs/统一加密服务.md`。

统一加密服务还提供独立的非对称文本加解密契约 `AsymmetricEncryptionService`（`iha1` 信封），并配套只读 active 公钥导出契约 `AsymmetricPublicKeyService`；内置 `RSA_OAEP_SHA256`（JDK 原生 JCA，RSA ≥ 2048 位，明文上限 190 字节@2048）与 `SM2`（国密，BouncyCastle 轻量 API，曲线 `sm2p256v1`，C1C3C2）两种纯公钥块加解密算法，配置前缀为 `identity-hub.crypto.asymmetric.keys.<keyName>`，每个版本配置相互匹配的 PKCS#8 DER Base64 私钥与 X.509 SPKI DER Base64 公钥。账号密码登录使用逻辑密钥 `login-credential`（SM2）：浏览器通过公开端点 `GET /api/open/v2.0/public/login/credential-key` 获取公钥后加密提交，生产环境须由环境变量注入密钥材料，本地开发/示例可执行 `source <(scripts/generate-login-credential-key.sh)` 生成临时密钥。

统一加密服务同时提供独立的混合文本加解密契约 `HybridEncryptionService`（`ihh1` 信封）：复用上述非对称密钥对封装一次性数据密钥 DEK，再使用对称 AEAD 加密任意长度正文，不新增密钥类型；加密正文算法可通过可选前缀 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm` 选择（缺省 `AES_256_GCM`，可选已注册的 `AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305`），解密按信封自描述的 `contentAlgorithm` 选择 provider；混合配置不含任何密钥材料。

统一加密服务还提供独立的非对称文本签名/验签契约 `SignatureService`（`ihs1` 签名信封，`signText` 返回签名信封、`verifyText` 失败抛归一化异常），内置 `RSA_PSS_SHA256`（JDK 原生 JCA，RSASSA-PSS，SHA-256/MGF1-SHA-256，固定 32 字节 salt，RSA ≥ 2048 位）与 `SM2_SM3`（BouncyCastle 轻量 API，`sm2p256v1`，SM3，ASN.1 DER `(r,s)`，默认用户 ID `1234567812345678`）；配置前缀 `identity-hub.crypto.signature.keys.<keyName>`，每版本 `public-key` 必填、`private-key` 仅签名需要，支持纯验签公钥配置、多版本轮转与 `required` 启动校验。签名密钥与加解密密钥、OIDC/SAML 插件签名密钥均独立，不得复用。当前仓库不预置任何非对称、混合或签名逻辑密钥与默认私钥；KEM/PQC 与外部标准工具互通格式不在能力内，详见 `docs/统一加密服务.md`。

细节（缓存/消息/文件语义、业务类型策略、密钥注入约定）见 `docs/开发与运维参考.md`、`docs/消息队列.md`、`application-prod.yml`。

## 架构与模块结构

```text
identity-hub （聚合父工程）
├── platform/    共享内核 identity-hub-core（零框架、无运行期实现的原语与纯工具）
│                + cache/mq/crypto/file 四组基础能力 api/impl 成对模块
│                （crypto：对称/非对称/签名/混合信封与密钥环、AES-GCM/SM4-GCM/ChaCha20-Poly1305、RSA-OAEP-SHA256/SM2、RSA-PSS-SHA256/SM2-SM3 与混合 DEK 封装）
├── host/        七个宿主业务域(api/impl)：application/authentication/notification/user-directory/dictionary/permission/audit
│                + SSO 内核(api/impl)：登录编排、统一授权入口、会话与轨迹
├── apps/        admin-web（管理端）· portal-web（用户门户）· starter（唯一装配入口）
├── plugins/     authentication-* · application-* · notification-*（三族插件 + 各自 core）
└── test-support/identity-hub-test-support  测试基础设施（MySQL schema/MyBatis 测试上下文）
```

- 平台能力与宿主域都分 `-api`/`-impl`：消费方按需依赖 api；impl 与插件实现仅由 starter 引用。
- 插件可整组搬出：只依赖自身 `*-plugin-core`、`identity-hub-core` 与白名单平台基础契约 api（当前为经 plugin-core 暴露的 `identity-hub-cache-api` 与密码插件依赖的 `identity-hub-crypto-api`，不得依赖 impl），经宿主回调使用账号查找、口令校验、外部主体解析与失败记录，不直连宿主业务域模块、不建表、不读写认证轨迹。
- 宿主不解释协议语义：OIDC/SAML 的解析、验签、断言生成全部发生在拥有该协议的插件内（如 Nimbus 只在 OIDC 插件、OpenSAML 只在 SAML 插件），宿主只按插件标识与实例键分发。
- 唯一通用授权入口 `GET/POST /application/{applicationPluginId}/authorize`：插件解析目标应用与授权参数、宿主创建登录态；登录完成调用插件生成回跳指令（统一 CSRD 结构，前端无条件消费）。

新增模块的完整准入契约（ArchUnit 边界测试、自注册、命名与分层规则）见 `openspec/specs/module-structure/spec.md` 与 `conventions/共享内核规范.md`。

## 安全设计要点

- 密钥字段（SMTP 密码、client_secret、ServerChan SendKey 等）一律只写不回显；`secret: true` 字段禁止声明默认值。
- 数据字典拆分存储加密与展示加密：`storageEncrypted` 只保护默认值与字典值的数据库存储列；`displayEncrypted` 仅允许 `USER` 的 `TEXT`/`NUMBER` 定义开启并配置 `maskConfig`（`PHONE`/`EMAIL`/`NAME`/`ID_CARD`/`CUSTOM`），普通读取在解密与默认值兜底后返回脱敏值（管理员与本人一致），修改时提交当前脱敏值按未修改保留原值、新增不启用回写保护；脱敏配置或规则不可用时失败关闭；管理端定义列表的默认值仍明文展示，动态字段 placeholder 不显示展示加密定义的明文默认值。
- 统一加密服务使用对称 `ihc1.<algorithm>.<keyName>.<keyId>.<payload>`、非对称 `iha1.<algorithm>.<keyName>.<keyId>.<payload>`、混合 `ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<payload>` 与签名 `ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>` 自描述信封（对称内置 AES-256-GCM 默认、AES-128-GCM、SM4-GCM、ChaCha20-Poly1305；非对称内置 RSA-OAEP-SHA256 与 SM2；签名内置 RSA-PSS-SHA256 与 SM2-SM3），密钥按用途隔离并支持多版本轮转；密钥材料只经配置或环境变量注入，开发占位密钥不得用于生产，不提交默认私钥，错误与日志不输出密钥、明文、密文、待签原文或完整签名值；签名能力只做自有系统原始文本签验，不含浏览器持私钥签名、HTTP/MQ 防重放或外部协议互通适配。
- 授权码、令牌、`state`、`nonce`、验证码等 bearer 凭据作缓存键前统一 SHA-256；含个人信息的数据用 HMAC。
- 应用准入与第二步认证均失败关闭：无准入行、无可用第二步方式、Redis 不可用（生产）——宁可拒绝登录，不放行。
- 审计事件不落任何口令/令牌/验证码原文；审计队列满时丢弃并告警，原始 IP、结果码、稳定错误码齐备可回溯。
- OIDC/SAML 插件签名密钥轮转在管理端受权限保护完成；管理响应只出公钥与证书指纹，私钥任何接口都不返回。统一加密服务的 `SignatureService` 签名密钥独立配置（`identity-hub.crypto.signature.keys.<keyName>`），支持纯验签公钥与配置加重启轮转，不复用上述插件签名密钥，也不向量接口暴露私钥。

## 项目状态与已知局限

当前版本 `0.0.1-SNAPSHOT`，处于开发阶段、尚未正式发布：不保留向后兼容（无废弃接口别名与过渡迁移），表结构变更通过删库重建。提前说明的边界：

- 短信验证码与短信通知的真实服务商通道未实装（均为 mock 通道），接口与配置已预留扩展点；
- 登录页认证源列表目前展示全部已启用认证源，按应用收窄绑定是预留扩展点、尚未落地（按应用准入与第二步强度已实装）；
- 无 Docker Compose 一键部署与 CI，校验全部本地执行（`mvn -q verify`，测试需固定 MySQL 实例）；
- `saml`/`oidc` 作为应用协议端的单点登出已支持协议级登出通知；跨 SP 登出参与者登记（遍历通知全部到访应用）仍在规划中。

## 文档导航

| 文档 | 内容 |
|---|---|
| `docs/登录流程完全指南.md` | 登录状态机、接口清单、时序与数据模型（最权威） |
| `docs/登录流程核心设计决策说明.md` | 每层复杂度的由来：状态机、三 ID、轨迹一次性消费、接口插件化→模块插件化 |
| `docs/开发与运维参考.md` | 依赖归属、插件配置字段、管理接口、缓存/消息/文件语义 |
| `docs/权限配置指南.md` / `docs/内置权限关联总表.md` | 权限系统、内置角色分工与授权矩阵 |
| `docs/审计.md` / `docs/密钥管理.md` | 审计模型与留存、签名密钥轮转操作 |
| `docs/统一加密服务.md` / `platform/identity-hub-crypto-impl/README.md` | 统一加密能力、密钥配置/使用/轮转，以及代码实现流程、调用关系与流程图 |
| `docs/OIDC应用插件.md` / `docs/SAML应用插件.md` / `docs/SAML本地联调.md` | 协议端点清单与联调步骤 |
| `docs/消息队列.md` / `docs/cache.md` | 消息主题与 DLQ、缓存契约 |
| `openspec/specs/` | 42 项已发布能力契约；`openspec/changes/` 进行中变更 |
| `sample/README.md` | 三端演示环境（IdP 示例 + Hub + SP 示例）启动与账号 |

## 许可证

本项目以 [Apache License 2.0](LICENSE) 开源：可自由使用、复制、修改与分发（含商业使用），分发时须保留许可证与版权声明、标注对源文件的修改；软件按现状提供，不附任何明示或默示担保。所含第三方依赖的许可证以各自官方发布为准。

## 本地校验

```bash
mvn -q verify        # 全量构建：Enforcer + ArchUnit + 中文注释 Checkstyle + 测试（需 MySQL 测试实例环境变量）
```

欢迎围绕插件 SPI、协议插件与管理端体验提交反馈与 PR；扩展插件前请先阅读 `docs/开发与运维参考.md` 第 6、7 节的插件红线与注册方式。
