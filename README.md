# identity-hub

统一身份认证中枢：服务端驱动的登录状态机、一次性认证轨迹、可插拔的认证源插件与应用协议插件。

## 模块结构

```text
identity-hub (聚合父工程, packaging=pom)
├── host/                              宿主家族
│   ├── identity-hub-core              平台契约：缓存/消息/异常/ID/JSON 抽象，零依赖
│   ├── identity-hub-cache             缓存运行期实现（内存/Redis）与装配
│   ├── identity-hub-mq-impl           消息运行期实现（内存/RabbitMQ）与装配
│   ├── identity-hub-test-support      测试支持（MySQL schema/MyBatis 测试上下文）
│   ├── identity-hub-{application,authentication,notification,user-directory,permission,audit,file}-api/-impl
│   │                                  七个宿主域的接口契约与实现（impl 只由 starter 引用）
│   └── identity-hub-sso-api/-impl     SSO 内核契约（登录服务等）与实现（登录编排、web 基础设施）
├── apps/                              应用端
│   ├── identity-hub-admin-web         管理端 Web（管理接口与登录会话保护）
│   ├── identity-hub-portal-web        用户端 Web（门户应用列表、应用启动跳转与登录会话保护）
│   └── identity-hub-starter           唯一可运行入口，唯一允许依赖全部 impl 的装配模块
└── plugins/                           插件家族（可整组搬出，只依赖各自 *-plugin-core 与 core）
    ├── authentication-plugin-{core,oidc,password,saml,email-code,sms-code}
    ├── application-plugin-{core,oauth2,oidc,saml}
    └── notification-plugin-{core,email,sms,serverchan}
```

依赖方向单向：应用端与内核只依赖各域 `-api`、`*-plugin-core` 与平台抽象 `identity-hub-core`；域 impl 只依赖其他域的 api；插件只依赖自身 `*-plugin-core` 与 `identity-hub-core`，认证插件经 plugin-core 的宿主回调（`LocalAccountLookup`、`PasswordVerifier`、`ExternalIdentityResolver`）使用本地账号与口令校验，不直连用户目录。消息契约在 `core.mq`，内存与 RabbitMQ 实现只在 `identity-hub-mq-impl`，业务模块只注入契约。

`frontend/` 是独立的 Vue 3 + Vite 工程，构建产物放在 `host/identity-hub-sso-impl/src/main/resources/static/`。

## 依赖归属

| 依赖 | 所在模块 | 原因 |
|---|---|---|
| `spring-boot-starter-web/jdbc/validation` | `identity-hub-sso-impl` | 主流程与 Web 层 |
| `mysql-connector-j` | `identity-hub-sso-impl`（插件模块仅 test 作用域） | MySQL 驱动 |
| `spring-security-crypto` | `identity-hub-user-directory-impl` | Spring Security `PasswordEncoder`（委托编码器，默认 bcrypt）由用户目录统一持有 |
| `nimbus-jose-jwt` | `authentication-plugin-oidc` | 只有 OIDC 插件解析 JWT |
| `opensaml-saml-api`、`opensaml-saml-impl` | `authentication-plugin-saml` | 只有 SAML 插件解析/校验 SAML XML 与签名 |
| `bcprov-jdk18on` | `authentication-plugin-saml` | OpenSAML 的 EC 曲线注册需要 BouncyCastle 运行时支持 |
| `spring-boot-autoconfigure`、`spring-jdbc`、`spring-web` | `authentication-plugin-oidc` | 装配、访问宿主数据源、协议 HTTP |
| `spring-boot-autoconfigure`、`spring-jdbc`、`spring-web` | `authentication-plugin-saml` | 装配、访问宿主数据源、Redirect binding URL |
| `spring-boot-autoconfigure` | `authentication-plugin-password` | 仅装配 |
| `spring-boot-starter-mail` | `authentication-plugin-email-code`、`notification-plugin-email` | 标准 SMTP 邮件发送 |
| `mybatis-plus-spring-boot4-starter` | `identity-hub-sso-impl`、各域 impl | 各域实例与设置持久化 |
| `spring-boot-autoconfigure` | `notification-plugin-sms` | 通知运行时与桥接装配 |
| `spring-boot-starter-amqp` | `identity-hub-mq-impl` | RabbitMQ 发送/消费与有界重试；其他模块只依赖 core 的消息契约 |
| `spring-boot-maven-plugin` | 只在 `identity-hub-starter` | 只有主模块需要可执行 jar |
| `software.amazon.awssdk:s3` | `identity-hub-file-impl` | S3 兼容对象存储客户端；其他模块只依赖文件契约（`identity-hub-file-api`） |

## 构建与运行

```bash
mvn -q -DskipTests package     # 构建全部模块，产出 apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar
mvn test                       # 全部模块测试（需先配置测试 MySQL，见下）
```

在**仓库根目录**运行。数据库只支持 MySQL 8；应用启动不再执行任何 SQL，首次启动前必须先运行初始化脚本：

```bash
export IDENTITY_HUB_DB_URL='jdbc:mysql://localhost:3306/identity_hub?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false'
export IDENTITY_HUB_DB_USERNAME=root
export IDENTITY_HUB_DB_PASSWORD=root

./scripts/db-init.sh                    # 基础种子
./scripts/db-init.sh --include-sample   # 追加演示数据与 IdP sample
java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar
```

#### 种子凭据与轮换

基础种子不再有固定口令：`db-init.sh` 初始化时随机生成种子管理员 `admin` 的口令与两个内部应用（管理端、用户端）的 `clientSecret`，以占位符替换渲染后写入；管理员口令明文只在初始化时打印一次，请立即登录并改密。需要固定值时可用环境变量预置：`IDENTITY_HUB_SEED_ADMIN_PASSWORD_HASH`（bcrypt 哈希体或完整 `{bcrypt}...` 存储形态）、`IDENTITY_HUB_SEED_ADMIN_CLIENT_SECRET`、`IDENTITY_HUB_SEED_PORTAL_CLIENT_SECRET`。`seed_state` 守卫保证重复执行不覆盖已有凭据。

已初始化数据库的轮换清单（脚本渲染不回溯存量库）：①登录管理端重置 `admin` 口令；②在应用插件实例管理中轮换管理端/用户端内部应用的 `clientSecret` 并同步部署侧配置；③轮换部署级 `IDENTITY_HUB_SP_CODE_SECRET`（32 字节）并重启（无状态、无在途工单问题）；④prod 环境必须显式提供上列环境变量，缺失时启动失败。

`relation/sql/schema.sql` 与 `relation/sql/data.sql` 是基础结构与基础种子，`sample/sample-data.sql` 只在 `--include-sample` 时执行。初始化脚本的数据库、MySQL 客户端、端口、jar 路径、邮箱与通知配置统一在 `sample/config.properties` 修改；真实 SMTP/ServerChan 密钥放 `sample/config-dev.properties`（已 gitignore），命令行参数只作临时覆盖。基础种子的主键每表各自从 `10001` 开始，sample 种子的主键每表各自从 `100001` 开始，两段互不复用，根部门 `id=0` 例外；运行时主键使用雪花 `BIGINT`，不得使用 `10000-99999` 保留区段。旧库（例如 `admin id=30001`）不做原地迁移，使用 `--reset` 重建。`apps/identity-hub-starter/pom.xml` 已把 surefire 与 `spring-boot-maven-plugin` 的 `workingDirectory` 固定为仓库根，所以 `mvn test`、`mvn -pl :identity-hub-starter spring-boot:run` 同样有效。

完整 sample 环境（IdP + Hub + SP）见 `sample/README.md`：

```bash
./scripts/sample-run.sh --reset --yes
```

测试连接固定 MySQL 实例，每个测试类自动创建独立 schema：

```bash
export IDENTITY_HUB_TEST_MYSQL_URL='jdbc:mysql://localhost:3306'
export IDENTITY_HUB_TEST_MYSQL_USER=root
export IDENTITY_HUB_TEST_MYSQL_PASSWORD=root
mvn test
```

启动后访问 `http://localhost:9001/` 即为无需认证的首页，可从首页进入：

- 用户门户：`/frontend/portal/`
- 管理后台：`/frontend/admin/`
- 统一登录页：`/frontend/login/`（必须从应用授权进入，不可直接打开登录）

消息队列默认使用进程内实现：`identity-hub.mq.provider=inmemory`，消息不持久化、进程退出即丢、仅限单实例；生产使用 `rabbitmq`，至少一次投递、有界重试后进入死信队列。发送不参与调用方事务，审计类调用方必须自行捕获发送失败。主题规范、队列命名与运维说明见 `docs/消息队列.md`。

文件存储通过 `identity-hub.file.provider` 显式选择后端：`database`（MySQL `file_blob` 表，只适合小文件，单文件硬上限默认 10 MiB）、`local`（操作系统目录 `identity-hub.file.local.base-path`，默认 `data/files`，仅单实例开发，生产 profile 拒绝启动）、`s3`（S3 兼容对象存储，MinIO/OSS/AWS 同一套代码，桶须预置为私有；端点/区域/桶分别为 `identity-hub.file.s3.endpoint`/`region`/`bucket`，访问密钥经环境变量 `IDENTITY_HUB_FILE_S3_ACCESS_KEY`、`IDENTITY_HUB_FILE_S3_SECRET_KEY` 注入）。配置缺失或非法时拒绝启动，后端故障不静默回退；切换后端只影响新文件，旧文件按元数据行记录的后端读取。文件服务本身不暴露 HTTP 端点：上传接收与内容返回由业务端点鉴权后调用后端服务，业务类型策略（大小上限与允许内容类型）在 `identity-hub.file.policies.<bizType>` 声明，未配置的业务类型拒绝写入。

### 用户目录与旧库处理

`ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept` 的表结构、基础种子与 sample 种子统一由 `relation/sql` 维护，`identity-hub-user-directory-impl` 只负责数据访问与业务校验。开发阶段表结构变化时直接删除并重建 MySQL 数据库，不提供自动迁移。

基础种子只包含 `admin`（`id=10001`，工号 `E0001`）；`--include-sample` 追加 `user1`（`id=100001`，`E0002`）与 `kewen`（`id=100002`，`E0003`）及演示部门。OIDC `sub`、SAML NameID 和认证源映射均使用工号，不再使用 UUID。

### 管理端导航与组织/人员工作台

管理端入口 `/frontend/admin/`，使用 hash 路由和 5A 侧栏：

- 账号管理 → 组织与人员：`#/accounts/org-users`
- 认证管理 → 认证源：`#/authentication/sources`
- 应用管理 → 应用实例：`#/applications/instances`
- 设置 → 通知源：`#/settings/notifications`
- 账号管理 → 账号策略：`#/accounts/policy`（密码强度/有效期与登录失败锁定；会话段后续提供）
- 授权管理、审计管理、登录策略、系统设置为“规划中”占位页。

组织与人员工作台：

- 左侧组织树选择部门，右侧人员列表默认包含下级；可切换“仅主部门”。
- 新建用户自动预选当前部门为主部门；新建子部门自动预选当前部门为父部门。
- 选中部门、含下级、关键字、状态、分页和仅主部门写入 URL，刷新或分享可还原。
- 部门树显示主部门人数；`userCount` 等口径见下。

管理接口同样由管理登录会话保护（先登录管理端，未登录返回 401 并跳转登录）：

- `GET/POST /api/admin/v1/users`
- `GET/PUT /api/admin/v1/users/{id}`
- `PATCH /api/admin/v1/users/{id}/enabled`
- `PATCH /api/admin/v1/users/{id}/locked`
- `PATCH /api/admin/v1/users/{id}/archived`
- `PUT /api/admin/v1/users/{id}/password`
- `GET /api/admin/v1/departments/tree`
- `GET/POST /api/admin/v1/departments`
- `GET/PUT/DELETE /api/admin/v1/departments/{id}`

`GET /api/admin/v1/users` 支持 `primaryOnly=true`，只匹配主部门关系；默认匹配主部门和兼职部门。部门树、扁平列表和详情返回三类人数：

- `userCount`：全部用户部门关联数（含兼职和归档用户），用于归档保护。
- `primaryUserCount`：直接归属该部门且未归档的主部门用户数。
- `subtreePrimaryUserCount`：该部门及全部未归档后代的主部门用户数，同一用户只计一次。

用户必须有且只有一个主部门，可关联多个兼职部门；禁用、锁定或归档会立即删除该用户的登录会话。部门删除语义为归档，存在子部门或关联用户时拒绝。

## 认证源管理

管理面入口：`/frontend/admin/#/authentication/sources`。管理接口统一挂在 `/api/admin/v1/**`，由管理登录会话保护：打开管理端未登录时自动跳转统一登录页，使用种子账号 `admin`（口令为初始化时随机生成并打印的一次性值，见上文「种子凭据与轮换」）经密码认证源登录后回到进入前页面。

管理接口：

- `GET /api/admin/v1/authentication-plugins`
- `GET /api/admin/v1/authentication-sources`
- `POST /api/admin/v1/authentication-sources`
- `GET /api/admin/v1/authentication-sources/{instanceId}`
- `PUT /api/admin/v1/authentication-sources/{instanceId}`
- `PATCH /api/admin/v1/authentication-sources/{instanceId}/enabled`
- `DELETE /api/admin/v1/authentication-sources/{instanceId}`
- `POST|DELETE|GET /api/admin/v1/authentication-sources/{instanceId}/icon`（上传/清除/取流认证源图片）

密钥字段只写不回显：详情只返回 `secretStates`；更新时密钥缺失或空字符串保留原值，`null` 清除（必填密钥清除返回 400）。

插件配置由 `META-INF/authentication-plugin/{pluginId}/schema.json` 声明，目前支持 `text`、`textarea`、`url`、`number`、`boolean`、`select`、`multiselect`、`string-list`。`secret: true` 的字段不能声明默认值。

插件默认图片由插件 JAR 随包提供：认证插件放 `META-INF/authentication-plugin/{pluginId}/default-icon.png`，应用插件放 `META-INF/application-plugin/{pluginId}/default-icon.png`（位置可由 SPI 的 `defaultIconLocation()` 覆盖）。仅允许 png/jpeg/webp 位图（宿主按魔数嗅探）；未提供或非法时该插件视为无默认图，插件加载与公开流程不受影响。实例自定义图片优先、插件默认图兜底，图片一律经按面隔离的独立取流端点返回（管理面、门户、登录公开面），列表接口不带图片，图片失败只回退占位不阻断列表。内置插件使用按特征绘制的通用图标：不采用官方 Logo——OpenID Logo 受 OIDF 商标政策限制非被许可方使用，OAuth Logo 是 CC BY-SA 入仓带署名义务，SAML 无官方 Logo 且 OASIS 草案图带回链条件。

删除是硬删除；`seed_state` 记录 `auth-instances-v1` 种子是否已执行，删除种子实例后重启不会复活。

### 在 9002 端口测试

```bash
java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar \
  --server.port=9002 \
  --spring.datasource.url="jdbc:mysql://localhost:3306/identity_hub_9002?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL=false" \
  --spring.datasource.username=root \
  --spring.datasource.password=your-password \
  --login-demo.frontend-base-url=http://localhost:9002/frontend/login/
```

前端：

```bash
cd frontend
npm install
npm run build        # 同时构建登录页、管理页与用户门户
npm run dev:admin    # 管理页开发服务器，默认 5174
```

管理端返回的雪花 ID（用户、部门、父部门等）以字符串形式传输，避免 JavaScript 精度丢失；前端表单直接按字符串处理。多实例部署时必须为每个实例设置不同的 `IDENTITY_HUB_SNOWFLAKE_WORKER_ID` 与 `IDENTITY_HUB_SNOWFLAKE_DATACENTER_ID`。

## SAML 认证源

SAML 2.0 认证源插件标识为 `system_plugin_saml`。`sample-data.sql` 在 `--include-sample` 时种入一个已启用的 `saml` 实例，直接对接本地 `kw-idp-simple`（`http://localhost:9010`）的 `identity-hub-sp` 应用；基础种子不包含 SAML 认证源：

```json
{
  "idpEntityId": "idp-demo3",
  "idpSsoUrl": "http://localhost:9010/saml/sso",
  "spEntityId": "identity-hub-sp",
  "acsUrl": "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
  "idpCertificate": "<kw-idp-simple 公开签名证书>",
  "nameIdFormat": "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
  "displayNameAttribute": "displayName"
}
```

- 默认实例：`authentication_plugin_instance_id=saml`、`authentication_plugin_id=system_plugin_saml`、`display_order=4`、`user_field_mapping=username`。
- 管理端 `/frontend/admin/` 会按 SAML schema 展示全部配置字段；新增、修改或轮换证书都优先在管理端完成，不再需要手工改 SQL。
- 必填：`idpEntityId`、`idpSsoUrl`、`spEntityId`、`acsUrl`、`idpCertificate`；证书支持原始 Base64 或 PEM。
- 本地账号映射使用 NameID，字段由实例的 `user_field_mapping` 决定；`displayNameAttribute` 只影响展示名。
- `kw-idp-simple` 为 `identity-hub-sp` 重新生成证书后，在管理端更新 `saml` 实例的 IdP 签名证书，或运行 `scripts/saml-live-e2e.ps1` 重新同步；`sample-data.sql` 中的默认证书也需要按同一流程更新。
- 浏览器绑定 Cookie 为 `saml_relay_state`，前端代码在 `frontend/src/views/LoginPage.vue`，修改后需要重新执行 `npm run build`。
- 本地联调步骤见 `docs/SAML本地联调.md`；自动联调脚本为 `scripts/saml-live-e2e.ps1`。

sample 环境默认不启用邮箱验证码：`sample-data.sql` 只种入禁用状态的 `email-code`，由 `scripts/db-init.sh` 根据 `sample/config.properties` 的 `sample.email.*` 决定是否启用并写入 SMTP。生产环境仍可在管理端 `/frontend/admin/` 编辑 `email-code` 实例：

邮箱验证码发送方式由实例的 `deliveryMode` 决定：

- `own`：按插件 schema 填写 SMTP 主机、端口、加密方式、账号密码、发件人与验证码参数；`smtpPassword` 为只写密钥，留空保持不变，勾选“清除已保存值”可显式清除。
- `notification`：复用系统通知中 `system_notify_email` 当前启用的唯一实例，认证源不再保存 SMTP 配置；没有启用实例时登录发送返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`，不会回退到 SMTP。

`own` 模式的 SMTP 配置与其他认证源一致，统一存放在 `email-code` 实例的 `auth_plugin_attributes`，由管理端或 `sample/config.properties` 维护；不再使用单独的 `data/email-code-config.json` 文件。切换到 `notification` 时不可见的 SMTP 字段会从实例配置中移除，切回 `own` 需要重新填写 SMTP 密码。

## 邮箱验证码插件

sample 实例：`email-code`（插件 `system_plugin_email_code`，INLINE，第一步认证），`deliveryMode=own`，默认禁用；在 `sample/config.properties` 填好 `sample.email.smtp-*` 与 `sample.email.from-address`，把 `sample.email.enabled` 改为 `true`，再执行 `./scripts/db-init.sh --include-sample` 写入并启用。`smtpStarttls` 在未显式设置时由插件按 `!smtpSsl` 决定。

本地邮箱登录联调账号：`kewen / kewen123`，邮箱 `kewen@example.com`。邮箱验证码插件按邮箱定位本地账号，不会自动建号。

登录流程：

1. 登录页选择 QQ邮箱认证源示例，`begin_first_auth` 创建 `PENDING` trace 并返回 `#/email-code` 页面。
2. 用户提交邮箱（请求体字段 `destination`），前端调用 `POST /api/bff/v2.0/public/authenticate/email-code/send_verification_code`；宿主校验 trace 但不消费，插件按邮箱定位本地账号，并按 `deliveryMode` 通过实例 SMTP 或邮件通知渠道发送 6 位验证码。
3. 用户提交验证码，前端调用统一端点 `POST /api/bff/v2.0/public/authenticate/email-code/authenticate`，body 为 `{traceId, credential:{type:"verification_code", destination, code}}`；插件一次性消费验证码并返回身份，宿主回填 trace。
4. 前端继续调用既有 `finish_first_auth` 与 `fetch_result`，会话仍由原状态机建立。

配置字段：

| 字段 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `deliveryMode` | 否 | `own` | `own` 使用实例 SMTP；`notification` 复用 `system_notify_email` 当前启用实例 |
| `smtpHost` | own 模式必填 | - | SMTP 主机；notification 模式隐藏 |
| `smtpPort` | own 模式必填 | `587` | SMTP 端口，465/587/1025 等；notification 模式隐藏 |
| `smtpSsl` | 否 | `false` | 465 常见配置；notification 模式隐藏 |
| `smtpStarttls` | 否 | 未设置时 `!smtpSsl` | 587 常见配置；不能与 `smtpSsl` 同时为 true；notification 模式隐藏 |
| `smtpUsername` / `smtpPassword` | 否 | 空 | 本地无认证 SMTP 可留空；二者必须同时配置；notification 模式隐藏 |
| `fromAddress` | own 模式必填 | - | 发件人邮箱；notification 模式由通知实例提供 |
| `fromName` | 否 | `Identity Hub` | 发件人显示名；notification 模式由通知实例提供 |
| `subject` | 否 | `Identity Hub login code` | 邮件主题，两种模式均使用 |
| `codeLength` | 否 | `6` | 4-10 位数字 |
| `codeTtlSeconds` | 否 | `300` | 验证码有效期 |
| `resendIntervalSeconds` | 否 | `60` | 同一 trace 重发冷却 |
| `maxAttempts` | 否 | `5` | 错误尝试上限 |
| `smtpTimeoutMillis` | 否 | `5000` | SMTP 连接/读取/写入超时；notification 模式隐藏 |

## 短信验证码插件

插件实现、mock 取码方式与真实通道开发步骤见 `authentication-plugin-sms-code/README.md`。

插件标识 `system_plugin_sms_code`，默认实例 `sms-code`，INLINE 第一步认证。插件按手机号定位本地账号，发送一次性验证码，校验成功后复用既有 `finish_first_auth` / `fetch_result` 流程。

短信发送方式由实例的 `deliveryMode` 决定：

- `own`：当前只实现 mock 发送通道，验证码明文写入 `data/sms-outbox/` 下的一次性文件。
- `notification`：复用系统通知中 `system_notify_sms` 当前启用的唯一实例，验证码写入 `data/notification-sms-outbox/`；认证源不再读取 `provider`，但 `phoneRegion` 与 `messageTemplate` 仍由认证源使用。没有启用实例时返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`。

两个目录都已加入 `.gitignore`，只用于本地联调，不打印到日志、不放进响应、不写入数据库，测试完成后可删除。

本地联调账号：`kewen`，手机号 `13900000003`。登录流程：

1. 登录页选择 短信认证源示例（本地MOCK），`begin_first_auth` 返回 `#/sms-code` 页面。
2. 输入手机号（请求体字段 `destination`），前端调用 `POST /api/bff/v2.0/public/authenticate/sms-code/send_verification_code`；宿主校验 trace 后由插件生成验证码，并按 `deliveryMode` 写入 `data/sms-outbox/` 或交由短信通知渠道写入 `data/notification-sms-outbox/`。
3. 按当前 `deliveryMode` 打开 `data/sms-outbox/` 或 `data/notification-sms-outbox/` 的最新文件读取 `code=...`，提交验证码，前端调用统一端点 `POST /api/bff/v2.0/public/authenticate/sms-code/authenticate`，body 为 `{traceId, credential:{type:"verification_code", destination, code}}`。
4. 校验成功后继续调用 `finish_first_auth` 与 `fetch_result`，会话仍由原状态机建立。

### 统一凭据提交端点

密码与验证码的最终提交统一走：

```text
POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/authenticate
```

密码：

```json
{
  "traceId": "trace-1",
  "credential": {
    "type": "password",
    "values": {
      "username": "admin",
      "password": "<口令>"
    }
  }
}
```

验证码：

```json
{
  "traceId": "trace-1",
  "credential": {
    "type": "verification_code",
    "values": {
      "destination": "13900000003",
      "code": "123456"
    }
  }
}
```

- 宿主通过 `CredentialAuthenticationPlugin` 统一调用插件；插件负责校验 `credential.type` 与 `values` 必填字段，类型或字段不匹配返回 `INVALID_CREDENTIAL`。
- 新增凭据型插件只需实现 `CredentialAuthenticationPlugin`（或复用 `InlineAuthenticationPlugin` / `VerificationCodeAuthenticationPlugin` 的默认适配），不需要修改认证端点或完成编排。
- `send_verification_code` 仍是验证码渠道独立的发送端点，发送阶段不消费轨迹。
- 旧 `validate_password` / `validate_verification_code` 端点已删除；开发阶段不保留兼容别名。
- 统一端点只校验凭据并回填认证轨迹；登录会话仍由 `finish_first_auth` 建立。

手机号支持带空格、连字符、括号与 `+86`/`86` 前缀，服务端统一规范化为 11 位；非空手机号在用户目录中必须唯一。

配置字段：

| 字段 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `provider` | 是 | `mock` | 发送通道；当前仅 `mock`，真实通道后续扩展 |
| `phoneRegion` | 否 | `CN` | 当前仅中国大陆 11 位手机号 |
| `codeLength` | 否 | `6` | 4-10 位数字 |
| `codeTtlSeconds` | 否 | `300` | 验证码有效期 |
| `resendIntervalSeconds` | 否 | `60` | 同一 trace 重发冷却 |
| `phoneResendIntervalSeconds` | 否 | `60` | 同一手机号重发冷却 |
| `maxPerPhonePerDay` | 否 | `5` | 单手机号每日发送上限 |
| `dailySendLimit` | 否 | `50` | 实例全局每日发送上限 |
| `maxAttempts` | 否 | `5` | 错误尝试上限 |
| `messageTemplate` | 否 | 内置英文模板 | 必须包含 `{code}`，可含 `{minutes}` |

每日限额按 UTC 天统计。真实短信提供商后续只需实现 `SmsCodeSender` 并补充 provider 字段与密钥配置，认证流程、前端页面、轨迹消费和会话建立均不需要修改。

## 新增一个认证源插件模块

1. 新建 Maven 模块，父工程指向 `identity-hub`，依赖只声明 `authentication-plugin-core` 加协议自身所需的库。
2. 实现 `com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin` 的分支接口：内联表单实现 `InlineAuthenticationPlugin`，跳转外部 IdP 实现 `RedirectAuthenticationPlugin`（必须实现 `resolveTraceId` 与 `evaluateCallback` 两个阶段），邮箱/短信/通知等验证码方式实现 `VerificationCodeAuthenticationPlugin`（发送与校验两阶段）。
3. 需要宿主能力时依赖契约而不是主模块：本地账号解析用 `LocalAccountLookup`，口令校验用 `PasswordVerifier`（均由宿主适配器实现），数据源与宿主参数从 `initialize(PluginBootstrap)` 拿。
4. 插件不得建表：所有表结构统一在 `relation/sql/schema.sql` 维护；插件的临时状态走宿主 scoped cache，需要持久状态时使用宿主提供的存储契约。
5. 用 `@AutoConfiguration` 声明 Bean 并在 `@Bean` 方法里调用 `plugin.initialize(bootstrap)`，然后注册到 `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。
6. 在装配模块 `apps/identity-hub-starter/pom.xml` 加一条依赖即可。不改主模块源码、不改 `application.yml`、不扩组件扫描范围。
7. 在 `authentication_plugin_instance` 里插入一条实例记录，`authentication_plugin_id` 填插件的 `authenticationPluginId()`，私有配置放 `auth_plugin_attributes`。

### 插件必须遵守的约束

- 不得依赖主模块 artifact，也不得引用主模块的领域实体、仓储、服务、配置类或异常类型。
- 不得执行 `CREATE TABLE`、`ALTER TABLE`、`DROP TABLE` 等 DDL；表结构由宿主中央 schema 拥有。
- 不得读写 `auth_trace`。认证轨迹的核验与回填由宿主的 `AuthenticationCompletionService` 独占。
- 不得自建数据库连接池，不得裸调 `DataSource.getConnection()`。必须经 `JdbcTemplate` / `DataSourceUtils` 取连接，否则插件的写入会脱离宿主事务，出现"协议上下文已消费但轨迹未认证成功"。
- 失败一律抛契约的 `AuthenticationException`（携带错误码与对外错误码），不要抛宿主异常类型。
- 不得把授权码、令牌、`client_secret`、`state`、`nonce`、`code_verifier`、验证码明文、SMTP 密码写进响应、异常消息或日志。

## 通知插件族

通知服务是全局、插件驱动的出站通知出口：渠道由插件表示，实例是渠道下的一份具体配置，例如 `system_notify_email` 下可以有多份 SMTP 配置，`system_notify_sms` 下可以有多份 provider 配置。宿主保证同一插件最多一个启用实例，但允许保留多份禁用配置用于切换。

通知按收件人来源分为两类：

- 用户通知：收件人由业务调用方提供，插件实现 `UserNotificationPlugin`。
- 系统通知：收件人由管理员在系统通知默认设置中配置，固定目的地渠道可以不需要收件人；插件实现 `SystemNotificationPlugin`。

一个插件可以实现其中一种或两种能力。邮件插件同时支持用户通知和系统通知；短信插件只支持用户通知；未来 ServerChan 等固定目的地渠道只实现系统通知能力。

用户通知和系统通知各有一个全局默认源，两者互相独立，可以指向同一个插件。调用方不传插件 ID 时使用对应类别的默认插件；传入插件 ID 时使用该插件的启用实例。系统通知的收件人来自系统默认设置，业务调用方不提供。v1 只提供管理面测试发送，不提供公开发送 API，也不接管邮箱/短信验证码认证源的发送逻辑。

```text
notification-plugin-core   NotificationPlugin 元数据接口、用户/系统能力接口、注册表、消息与实例视图
notification-plugin-email  system_notify_email，同时支持用户/系统通知，SMTP 纯文本邮件
notification-plugin-sms    system_notify_sms，仅支持用户通知，v1 provider=mock
```

错误语义：插件不支持所请求的类别返回 `NOTIFICATION_PLUGIN_CATEGORY_UNSUPPORTED`；系统默认插件要求收件人但未配置时返回 `NOTIFICATION_SYSTEM_RECIPIENT_NOT_CONFIGURED`。

通知源管理入口：管理后台 `/frontend/admin/` 的“通知源管理”标签页。通知源创建后一律为禁用状态，启用/禁用只在列表行操作；同插件已有启用实例时，启用其他实例会被拒绝。

### 新增一个通知渠道插件模块

1. 新建 Maven 模块，父工程指向 `identity-hub`，依赖只声明 `notification-plugin-core` 加渠道自身所需的库。
2. 实现 `NotificationPlugin` 提供插件标识、展示名称和 schema，再按能力实现 `UserNotificationPlugin`、`SystemNotificationPlugin` 或两者；实例配置由插件自行从 attributes 解析。
3. 系统通知如果需要明确收件人，覆盖 `requiresSystemRecipient()` 返回 true；固定目的地渠道保持默认 false。
4. 在 `META-INF/notification-plugin/<pluginId>/schema.json` 声明配置字段；密码、AccessKey 等密钥字段必须标记 `secret: true` 且不得提供默认值。
5. 用 `@AutoConfiguration` 声明 Bean，并注册到 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。
6. 在装配模块 `apps/identity-hub-starter/pom.xml` 加一条依赖，宿主即可自动发现插件；不改主模块源码和 `application.yml`。
7. 插件只负责传输：不得生成验证码、管理挑战状态或实施登录限流；不得把收件人、正文、密钥或提供方原始错误写进响应、异常消息或日志。

### 邮件通知配置

| 字段 | 必填 | 默认 | 说明 |
|---|---|---|---|
| `smtpHost` | 是 | — | SMTP 主机 |
| `smtpPort` | 是 | `587` | 465 通常配 SSL，587 通常配 STARTTLS |
| `smtpSsl` | 否 | `false` | 使用 SSL |
| `smtpStarttls` | 否 | 未显式配置时取 `smtpSsl` 的反值 | 使用 STARTTLS |
| `smtpUsername` | 否 | 空 | 与密码必须同时配置或同时留空 |
| `smtpPassword` | 否 | — | 只写密钥字段；留空表示保留原密码 |
| `smtpTimeoutMillis` | 否 | `5000` | 连接、读取、写入超时 |
| `fromAddress` | 是 | — | 发件人地址 |
| `fromName` | 否 | `Identity Hub` | 发件人名称 |

邮件通知只发送调用方提供的纯文本正文，不渲染模板、不加附件、不支持批量收件人。测试发送会真实连接 SMTP；本地联调请使用可用账号或本地邮件捕获器。邮件作为系统通知时，收件人由管理面的“系统通知默认”设置提供，不在 SMTP 实例配置中。

### 短信通知配置

v1 只有 `provider=mock` 和 `phoneRegion=CN`。mock 通道把手机号、正文和发送时间写入 `data/notification-sms-outbox/`，不发起真实短信网络请求；该目录已加入 `.gitignore`。短信插件只支持用户通知，不能设为系统通知默认。

未来接入阿里、腾讯或其他真实 provider 时，实现 `SmsProviderSender` 并新增对应 provider 配置字段与发送策略，不需要修改通知插件 SPI、宿主发送 API 或其他通知插件。

### 通知源管理页

1. 启动服务，打开 `/frontend/admin/` 并登录（种子账号 `admin`，口令见初始化时打印的一次性值），进入“通知源管理”。
2. 在插件分组内点击“新建配置”。通知源创建后一律为禁用状态。
3. 行内勾选“启用”切换当前配置；同一插件已有启用配置时，其他行的开关置灰，需要先停用当前配置。
4. “测试”可以对禁用实例执行，不会改变启用状态或默认设置。插件只支持一种通知类别时自动推断；邮件同时支持两类，测试时需要选择“用户通知”或“系统通知”。推荐流程：新建（禁用）→ 测试 → 停用旧配置 → 启用新配置。
5. 插件分组上的“用户通知默认”和“系统通知默认”是相互独立的入口；设置系统默认时，需要收件人的插件会要求填写收件人。默认插件失去启用实例后设置保留，但对应类别的通知会失败，页面会显示警告。

## 相关文档

- `docs/登录流程完全指南.md`：接口清单、状态机、逐步时序与数据模型
- `docs/登录流程核心设计决策说明.md`：每层复杂度解决什么问题，含"接口插件化 → 模块插件化"的边界说明
- `docs/登录流程详解.md`：早期逐层拆解
- `docs/SAML本地联调.md`：kw-idp-simple SAML 应用创建、证书获取、实例配置与端到端联调
- `openspec/specs/`：已发布的能力契约；`openspec/changes/`：进行中的变更
