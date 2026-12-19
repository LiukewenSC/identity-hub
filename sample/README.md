# identity-hub sample 环境

可选的本地演示环境，用于验证两类能力：

- **identity-hub 作为 SP**：使用 OIDC / SAML 认证源对接 [kw-idp-simple](https://gitee.com/LiuKewenSc/kw-idp-simple)（IdP 演示账号 `admin / admin123`）。
- **identity-hub 作为 IdP**：使用 OIDC / OAuth2 / SAML 应用实例对接 [kewen-framework](https://gitee.com/LiuKewenSc/kewen-framework) 仓库下的 `sample/login-boot-sample`。

两个示例应用来自独立开源项目：`kw-idp-simple`（上游 IdP 示例）与 `kewen-framework` 的 `sample/login-boot-sample`（下游 SP 示例）；本目录的 `idpdemo/`、`spdemo/` 提供已打包 jar 与精简配置，无需另行下载源码编译。

启动顺序固定为 **IdP → Hub → SP**。SP 的 OIDC discovery 和 SAML metadata 在启动期拉取，所以 Hub 必须先就绪。

## 目录

```
sample/
  config.properties               提交的公共配置：数据库/客户端/端口/jar/可选邮箱与通知（默认关闭）
  config-dev.properties.template  可选本地覆盖模板（复制为 config-dev.properties，已 gitignore，默认全禁用）
  sample-data.sql                 Hub 演示种子（--include-sample 执行）
  idpdemo/
    kw-idp-simple-1.0.0.jar       MySQL 版 IdP
    application.yml               外部配置：3306 + sample profile + 禁用启动 SQL
    init.sql                      IdP schema + admin + 两个应用 + SAML 证书
  spdemo/
    login-boot-sample-0.2.1.jar   Spring Security SP
    application.yml               只保留指向 Hub 的三个 registration
  SHA256SUMS                      jar 校验和
```

Hub 自身的 jar 默认取 `apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar`。

## 端口与账号

| 组件 | 地址 | 账号 |
|---|---|---|
| IdP | http://localhost:9010/ | `admin / admin123` |
| Hub 管理端 | http://localhost:9001/frontend/admin/ | `admin / admin123`（首次登录后请立即改密） |
| Hub 用户门户 | http://localhost:9001/frontend/portal/ | `admin / admin123`（同上）、`user1 / password1`、`kewen / kewen123` |
| SP | http://localhost:8081/ | 从登录页选择 Hub 入口 |

Hub 种子管理员 `admin` 的默认口令为 `admin123`，首次登录后必须立即修改；两个内部应用的 `clientSecret` 由 `db-init.sh` 初始化时随机生成。IdP 的 `admin / admin123` 是 kw-idp-simple 的固定演示账号。

SP 默认使用 `8081`，避免与本机常见的 `8080` 服务冲突。如要改端口，需要同时改 `sample/spdemo/application.yml` 与 `sample/sample-data.sql` 中的回调地址。

## 快速开始（Git Bash 为主）

先按需修改 `sample/config.properties`（数据库、MySQL 客户端、端口、jar 路径等公共配置都在这里；可选的邮箱/通知源配置改为复制模板到已 gitignore 的本地覆盖文件，不创建也能直接初始化）：

```properties
db.host=127.0.0.1
db.port=3306
db.user=root
db.password=root
db.name=identity_hub
db.idp-name=kw_idp_simple
mysql.exe=C:/Java/DB/mysql/bin/mysql.exe
sp.port=8081
```

```bash
# 可选：先用独立库试，不碰已有 identity_hub
./scripts/db-init.sh --include-sample --reset --yes \
  --db-name identity_hub_sample_test \
  --idp-db-name kw_idp_simple_test

# 启动 IdP -> Hub -> SP（前台，Ctrl+C 停止）
./scripts/sample-run.sh --reset --yes

# 或启动后立即返回（后台运行，用 sample-stop.sh 停止）
./scripts/sample-run.sh --reset --yes --detach
```

`sample-run.sh` 会先执行 `db-init.sh --include-sample`，再启动三个进程。前台模式下 Ctrl+C 会停止本次启动的进程；`--detach` 模式下使用 `sample-stop.sh`。

只初始化数据库、不启动应用：

```bash
./scripts/db-init.sh --include-sample --reset --yes
```

只初始化基础种子（不写演示数据）：

```bash
./scripts/db-init.sh --reset --yes
```

只启动 identity-hub（不启 IdP/SP）：`sample-run.sh` 固定为 sample 三端入口、没有无-sample 模式。先执行基础初始化，再手工启动 Hub jar（数据库连接未改 `sample/config.properties` 时与 starter `application.yml` 默认一致）：

```bash
./scripts/db-init.sh
java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar
```

## 配置

脚本先读取 `sample/config.properties`，再读取可选的本地覆盖文件 `sample/config-dev.properties`（已 gitignore，模板为 `sample/config-dev.properties.template`）或 `IDENTITY_HUB_CONFIG_DEV` 指向的仓库外文件（存在时替代本地文件）；命令行参数只用于临时覆盖。本地覆盖文件缺失时脚本仍正常初始化成功，只跳过由它控制的邮箱验证码 SMTP、通知源实例与默认设置，不报错。

按需启用本地覆盖配置（模板默认全部 `enabled=false`、敏感项为占位值 `xxxxx`、`default-*` 留空；原样复制不会写入任何数据）：

```bash
cp sample/config-dev.properties.template sample/config-dev.properties
```

启用任意配置时把对应 `enabled` 改为 `true` 并替换/填满必填项；`enabled=true` 但字段缺失、格式非法或仍为占位值 `xxxxx` 时 `db-init.sh` 会失败并指出配置键，且不会写入半套数据。真实 SMTP 密码、ServerChan SendKey 等敏感值不得提交到版本库。

| 配置项 | 说明 |
|---|---|
| `db.host` / `db.port` | MySQL 地址，默认 `127.0.0.1:3306` |
| `db.user` / `db.password` | MySQL 账号，默认 `root/root` |
| `db.name` / `db.idp-name` | Hub 与 IdP 数据库名 |
| `mysql.exe` | `mysql` 客户端路径；不在 PATH 时必填 |
| `java.bin` | JDK 21 的 `java` 路径 |
| `idp.port` / `hub.port` / `sp.port` | 三端端口；改动后需同步 sample SQL/yml 中的回调地址 |
| `hub.jar` / `idp.jar` / `sp.jar` | jar 路径，支持相对仓库根或绝对路径 |
| `health.timeout` | 启动健康检查超时（秒） |
| `sample.email.enabled` | 是否启用邮箱验证码；默认 `false` |
| `sample.email.smtp-host` / `smtp-port` / `smtp-ssl` / `smtp-starttls` | SMTP 连接参数 |
| `sample.email.smtp-username` / `smtp-password` | SMTP 账号；密码属于敏感信息 |
| `sample.email.from-address` / `from-name` / `subject` | 发件人与主题 |
| `sample.notification.email.*` | 通知邮件源：实例 id/名称、SMTP、发件人 |
| `sample.notification.sms.*` | 通知短信源：实例 id/名称、provider（mock）、phone-region（CN） |
| `sample.notification.serverchan.*` | 通知 ServerChan：实例 id/名称、send-key、tags、timeout |
| `sample.notification.default-*` | 默认用户/系统通知源与系统通知收件人 |

## 邮箱验证码（可选）

`email-code` 认证源默认关闭，登录页不会出现 `QQ邮箱认证源示例`。需要时：

1. 从模板复制本地覆盖文件：`cp sample/config-dev.properties.template sample/config-dev.properties`（已 gitignore；也可用 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件）；
2. 在本地配置中填 `sample.email.smtp-*` 与 `sample.email.from-address`（替换 `xxxxx` 占位值），并把 `sample.email.enabled` 改为 `true`；
3. 重新执行 `./scripts/db-init.sh --include-sample`（不需要 `--reset`，脚本会更新 `email-code` 实例并启用）。

SMTP 密码是敏感信息，提交前确认不要把它带入版本库。未启用或本地覆盖文件缺失时 `QQ邮箱认证源示例` 不出现；启用但 SMTP 配置不完整、格式非法或仍为占位值时，`db-init.sh` 会直接报错且不写入半套数据。

## 通知源（可选）

`Email`、`SMS`、`ServerChan` 通知源与默认通知设置默认都不写入；`scripts/db-init.sh --include-sample` 按本地覆盖文件（`sample/config-dev.properties`，或 `IDENTITY_HUB_CONFIG_DEV` 指定的仓库外文件）中的 `sample.notification.*` 决定是否写入/启用；本地覆盖文件缺失时全部跳过，初始化仍成功：

- `email` 写入 `qq-notify`（名称/实例 id 可在模板基础上改），配置 SMTP、发件人；
- `sms` 目前只支持 `mock` / `CN`，不需要外部凭据；
- `serverchan` 写入 `serverchan`，配置 SendKey、tags、timeout；
- `default-user-plugin`、`default-system-plugin`、`default-system-recipient` 仅非空时写入 `notification_setting`；
- 复用通知源的邮箱认证源 `email-code-notification` 始终由 `sample-data.sql` 种入并启用，需要存在启用的邮件通知源（`system_notify_email`）；未配置时发送会返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`。

模板在 `sample/config-dev.properties.template`（`qq-notify`、`serverchan`、`sms` 等示例结构，敏感项为 `xxxxx`、默认全部 `enabled=false`、`default-*` 留空），不含真实凭据；原样复制时不会写入任何通知实例或设置。启用时替换占位值、补全必填字段并把对应 `enabled` 改为 `true`，本地真实值勿提交；修改后重新执行：

```bash
./scripts/db-init.sh --include-sample
```

若 `enabled=true` 但必填字段缺失、格式非法或仍为占位值 `xxxxx`，脚本会失败并指出配置键，且不写入半套数据。刷新管理端 `设置 → 通知源`（`/frontend/admin/#/settings/notifications`）即可看到已配置的实例。

## Windows cmd（次选）

```cmd
scripts\db-init.cmd --include-sample --reset --yes
scripts\sample-run.cmd --reset --yes
scripts\sample-stop.cmd
```

`.cmd` 只负责定位 Git Bash 并转发参数；实际逻辑仍在 `.sh` 中。Git Bash 不在默认位置时设置 `GIT_BASH`。

## 停止

```bash
./scripts/sample-stop.sh
```

脚本只按 `sample/run/*.pid` 停止本次启动的进程，并校验命令行包含目标 jar，不做端口扫描。日志在 `sample/logs/`。

## 数据库

- 默认 `127.0.0.1:3306`，`root/root`。
- 基础种子：根部门、`admin`（`10001`）、内置权限系统、管理端/用户端应用、管理端准入、`password` 认证源。
- sample 种子：`user1`、`kewen`、三个部门、OIDC/短信/SAML 认证源（默认启用）、禁用状态的邮箱认证源（独立 SMTP）、默认启用的邮箱认证源（复用通知源）、三个演示应用与准入。
- IdP 库 `kw_idp_simple` 由 `sample/idpdemo/init.sql` 初始化：只有 `admin`、`login-plugins-demo`、`identity-hub-sp` 与一张固定证书；不包含历史测试应用。
- 旧库（`admin id=30001`）不会原地迁移；没有 `--reset` 时脚本直接拒绝。

`--reset` 会删除 `identity_hub` 与 `kw_idp_simple`。建议先用 `--db-name identity_hub_sample_test --idp-db-name kw_idp_simple_test` 验证。

初始化完成后修改端口、回调、证书或种子密码等**已写入的种子值**时，只改 `sample/sample-data.sql` 或 `relation/sql/data.sql` 再重跑初始化不会生效（`seed_state` 守卫会跳过已执行过的种子组）；须二选一：`--reset` 删库重建，或在管理端直接修改对应的应用/认证源实例。例外：邮箱与通知源的配置每次执行 `--include-sample` 都会按配置重新应用到对应实例。

## 验证矩阵

1. **Hub 作为 SP / OIDC**：Hub 登录页选择 `OIDC认证源示例` → IdP 登录 → 回到 Hub。
2. **Hub 作为 SP / SAML**：Hub 登录页选择 `SAML认证源示例` → IdP 登录 → 回到 Hub。
3. **Hub 作为 IdP / OIDC**：SP 首页选择 `Identity Hub（OIDC 测试）` → Hub 登录 → SP `/api/me` 返回 `admin`。
4. **Hub 作为 IdP / OAuth2**：SP 首页选择 `Identity Hub（OAuth2 测试）` → Hub 登录 → SP 会话建立。
5. **Hub 作为 IdP / SAML**：SP 首页选择 `Identity Hub（SAML 测试）` → Hub 登录 → SP 通过签名/Audience/Destination/InResponseTo 校验。
6. **短信**：`短信认证源示例（本地MOCK）` 默认启用，mock 验证码写入 `data/sms-outbox/`。
7. **邮箱**：`QQ邮箱认证源示例` 默认禁用；按上文复制 `sample/config-dev.properties.template` 为本地 `sample/config-dev.properties`，填真实 SMTP 并把 `sample.email.enabled` 设为 `true` 后重新执行 `./scripts/db-init.sh --include-sample`，登录页才会出现。

## jar 来源与构建

| jar | 源工程 | 版本/提交 | 构建 |
|---|---|---|---|
| `kw-idp-simple-1.0.0.jar` | `C:\Users\kewen\Projects\kw-idp-simple` | `0f81dc8`（MySQL 支持） | `mvn -q -DskipTests package` |
| `login-boot-sample-0.2.1.jar` | `C:\Users\kewen\Projects\kewen-framework\sample\login-boot-sample` | `07151fe` | `mvn -q -DskipTests package` |

校验：

```bash
cd sample
sha256sum -c SHA256SUMS
```

## 安全说明

- 本目录中的账号、OIDC 客户端密钥、SAML 私钥与证书**仅用于本地演示**，不得用于生产。
- 仓库仅提供 `sample/config-dev.properties.template` 脱敏模板（默认全部 `enabled=false`、敏感项为 `xxxxx`、`default-*` 留空）；本地 `sample/config-dev.properties` 已 gitignore，不得提交真实 SMTP 密码、ServerChan SendKey 等凭据，也可通过 `IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件。
- `sample/idpdemo/init.sql` 包含演示用 SAML 私钥；生产 IdP 必须使用自己的初始化与密钥管理流程。
- 应用启动不再执行任何建表或种子 SQL；数据库只由 `scripts/db-init.sh` 写入。
