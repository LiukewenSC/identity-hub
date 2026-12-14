# Design

## Context

见 `proposal.md` 的 Why。当前约束：

- 应用启动由 `spring.sql.init` 执行 `schema.sql` / `data.sql`，并在 `DataInitializer` 中注入 OIDC 密钥；这与“应用不写库”的目标冲突。
- 现有 MySQL 在 `127.0.0.1:3307`，`identity_hub` 与 `kw_idp_simple` 均已存在；`identity_hub` 仍是旧种子 ID 与运行时雪花行混合，不能原地迁移。
- IdP 已提供 MySQL 版 `kw_idp_simple`，其中 `login-plugins-demo`（OIDC）、`identity-hub-sp`（SAML）与对应证书可直接复用。
- 目标机器是 Windows，Git Bash 位于 `C:\Java\Git\bin\bash.exe`；MySQL 客户端位于 `C:\Java\DB\mysql\bin\mysql.exe`，均不在 PATH。
- sample jar 各约 65–67 MB；仓库当前 `*.jar` 被忽略。

## Goals / Non-Goals

**Goals:**

- 数据库初始化只由脚本执行，开发与生产行为一致。
- 基础种子与 sample 种子完全分离，`--include-sample` 显式启用演示环境。
- 种子 ID 按表从 `10001` 顺序分配，基础行先占、sample 行追加。
- shell 脚本为主、`.cmd` 薄包装为次，能在 Git Bash 下测通。
- IdP → Hub → SP 的启动顺序、健康检查与停止可重复执行。

**Non-Goals:**

- 不做旧库原地迁移或 ID 重排；旧库只能 `--reset` 重建。
- 不引入 `config.json` 或运行时配置注入。
- 不实现原生 PowerShell 版初始化脚本（本轮只做 `.cmd` 转发）。
- 不自动构建 sample jar；jar 由各自工程构建后提交。
- 不改变 OIDC/SAML/OAuth2 协议端点的线格式。

## Decisions

### 1. 应用不再执行任何 SQL

删除 starter 的 `spring.sql.init` 配置，测试 yml 同样改为 `never`；删除 `DataInitializer` 的数据库写入与 OIDC 密钥读取。测试仍由 `MySqlTestSchema` 显式执行中央脚本。

替代方案：保留 `spring.sql.init` 作为开发期兜底。放弃原因是它会在生产启动路径执行 DDL/DML，且与“脚本唯一写库者”冲突。

### 2. SQL 文件拆分

```
relation/sql/schema.sql          表结构
relation/sql/data.sql            基础种子
sample/sample-data.sql           Hub sample 种子
sample/idpdemo/init.sql          IdP schema + sample 数据
```

`data.sql` 只保留：根部门、admin（`10001`）、凭据、内置权限系统、`platform-admin` 角色与关系、管理端/用户端应用、管理端准入、password 认证源、基础 `seed_state`。

`sample-data.sql` 追加：user1/kewen、演示部门、凭据与关系、email/sms/oidc/saml 认证源、三个演示应用、演示准入、sample `seed_state`。

替代方案：把 sample 数据写进 `data.sql` 再由脚本删除。放弃原因是删除逻辑复杂且容易误删运行时数据。

### 3. ID 分配

每张表的种子行从 `10001` 开始，按基础行在前、sample 行在后排列。根部门 `id=0` 例外。

| 表 | 基础 | sample |
|---|---|---|
| `ud_user` | admin=10001 | user1=10002, kewen=10003 |
| `ud_user_credential` | admin=10001 | user1=10002, kewen=10003 |
| `ud_dept` | root=0 | 研发=10001, 运维=10002, 财务=10003 |
| `ud_user_dept` | admin→root=10001 | user1→研发=10002, kewen→研发=10003, kewen→运维=10004 |
| `authz_permission_system` | 10001 | — |
| `authz_role` | platform-admin=10001 | — |
| `authz_user_role` | 10001 | — |
| `application_plugin_instance` | admin=10001, portal=10002 | oidc-demo=10003, oauth2-demo=10004, saml-demo=10005 |
| `authentication_plugin_instance` | password=10001 | oidc=10002, email=10003, saml=10004, sms=10005 |
| `application_access_grant` | 管理端角色行=10001 | 6 条用户准入=10002..10007 |
| `seed_state` | 10001..10005 | 10006..10009 |

替代方案：保留 `10001/20001/30001` 分段。放弃原因是与“每表从 10001 开始”的目标不符，且 sample 行难以顺序阅读。

### 4. 脚本形态

```
scripts/
  db-init.sh          # 建库 + 基础/可选 sample SQL
  sample-run.sh       # db-init --include-sample + IdP -> Hub -> SP
  sample-stop.sh      # 按 PID 停止
  lib/common.sh       # 日志、路径、MySQL、健康检查、PID
  db-init.cmd         # 定位 Git Bash 后转发
  sample-run.cmd
  sample-stop.cmd
sample/config.properties      # 提交模板：数据库、客户端、端口、jar、邮箱、通知
sample/config-dev.properties  # 本地覆盖（gitignored）：真实 SMTP/ServerChan/测试库
```

- `db-init.sh` 支持 `--include-sample`、`--reset`、`--yes`、`--db-host/--db-port/--db-user/--db-password/--db-name`、`--mysql-exe`。
- 脚本级可调项集中在 `sample/config.properties`：DB 地址/账号/库名、MySQL 客户端、JDK、三端端口、jar 路径、健康检查超时、可选邮箱 SMTP 与通知源；`sample/config-dev.properties` 在其后加载并覆盖，用于真实密钥；命令行参数只作临时覆盖。
- `db-init.sh --include-sample` 按 `sample.notification.*` 写入/启用邮件、短信、ServerChan 通知实例（种子 ID `10001-10003`）与 `notification_setting`；默认全部不写入，配置不完整时直接失败。
- 默认 `db.host=127.0.0.1`、`db.port=3307`、`db.user=root`、`db.password=root`；仓库内应用默认仍保留 3306，避免影响其他任务。
- 使用临时 `--defaults-extra-file` 传账号密码；SQL 文件通过 `mysql --default-character-set=utf8mb4 <db> < <file>` 执行，避免 Windows 原生参数解析吞掉 JSON 引号。
- Git Bash 下用 `cygpath -w` 转换脚本、jar、SQL 的路径；Linux/macOS 下跳过 `cygpath`。
- `db-init.sh` 检测 `ud_user` 中是否存在旧主键（如 `30001`）；存在且无 `--reset` 时拒绝执行。
- `--reset` 先 `DROP DATABASE IF EXISTS`，再按 `utf8mb4/utf8mb4_bin` 建库；交互确认，`--yes` 跳过。
- `sample-run.sh` 启动前检查 IdP/Hub/SP 端口占用（避免健康检查误判旧进程），启动后用 `curl` 轮询：IdP `http://localhost:9010/`、Hub `http://localhost:9001/api/open/v2.0/public/portal/user/index`、SP `http://localhost:8081/login.html`；PID 与日志落 `sample/run/`、`sample/logs/`。
- `.cmd` 从 `where git` 推导 `..\..\bin\bash.exe`，找不到时提示设置 `GIT_BASH`；不硬编码安装路径。

替代方案：纯 cmd 实现。放弃原因是后台进程、PID、健康检查和 Ctrl+C 清理在 cmd 下不可靠；纯 PowerShell 作为后续增强。

### 5. IdP sample 数据

从 `kw_idp_simple`（3307）只取：

- `admin/admin123`
- `login-plugins-demo`（OIDC，供 Hub 的 OIDC 认证源）
- `identity-hub-sp`（SAML，供 Hub 的 SAML 认证源）
- 该 SAML 应用的 `cert_key_pair` 行（含私钥，仅本地演示）
- 不取 `cu-framework-local`、`client_50d...`、`e2e-subject-check`、`sp-demo-app`、`application_history`
- 不取 `oidc_signing_keys`，由 IdP 首次启动自行生成

`sample/idpdemo/init.sql` 包含 IdP 的 MySQL 建表与上述数据，脚本执行；IdP 的 `sample`/`prod` 配置设置 `spring.sql.init.mode=never`。IdP jar 用当前 MySQL 版源码重新构建。

替代方案：运行时调 IdP API 创建应用并回写 Hub 证书。放弃原因是初始化需要网络与启动顺序耦合，静态 SQL 更适合开箱即用。

### 6. Hub 与 SP sample 对齐

Hub sample 应用：

- `identity-hub-oidc-demo`：回调 `http://localhost:8080/login/oauth2/code/identity-hub-oidc`
- `identity-hub-oauth2-demo`：回调 `http://localhost:8080/login/oauth2/code/identity-hub-oauth2`
- `identity-hub-saml-demo`：key `identity-hub-saml-sp`，ACS `http://localhost:8080/login/saml2/sso/identity-hub-saml`
- 每个应用给 `USER:E0001`、`USER:E0002` 各一行准入

Hub sample 认证源：

- `oidc`：issuer `http://localhost:9010`，client `login-plugins-demo`
- `saml`：IdP entity `idp-demo3`，SP entity `identity-hub-sp`，证书与 IdP init.sql 一致

SP `sample/spdemo/application.yml` 只保留三条 Hub registration，H2 内存库，无 `init.sql`。

### 7. 测试与验证

- `MySqlTestSchema` 增加 `createWithSampleData()`，基础测试仍只执行 `schema.sql` + `data.sql`。
- 种子测试拆分：基础只断言 password 源与两个系统应用；sample 单独断言四个认证源与三个应用。
- 测试固定 ID 使用独立区间（如 `99001+`），避免与 sample 种子冲突。
- 本地用 `identity_hub_sample_test` 先测脚本，不直接对 `identity_hub` 执行 `--reset`。
- 验证顺序：`bash -n` → 基础初始化 → sample 初始化 → 重复执行幂等 → 启动/停止 → password/email/sms/OIDC/OAuth2/SAML 闭环 → `mvn verify`。

## Risks / Trade-offs

- **137 MB jar 入库** → 单文件低于 GitHub 100 MB，但仓库显著变大；用 `SHA256SUMS` 与 README 记录来源，后续可改为 Gitee 构建。
- **sample 私钥入库** → 仅本地演示密钥，README 明确禁止生产使用；不把生产凭据写入 sample SQL。
- **SAML 证书过期** → init.sql 记录证书有效期，文档给出用 IdP metadata 同步的步骤；过期后重新生成并更新 Hub sample SQL。
- **Windows 路径/编码** → 统一 `cygpath -w`、`--default-character-set=utf8mb4`、临时 defaults 文件；脚本在 Git Bash 下测试。
- **进程误杀** → PID 文件只记录本次启动的进程；停止前校验命令行包含目标 jar，避免误杀其他 Java。
- **空库启动失败** → 应用不再自动建表，空库启动会失败；README 与错误信息明确提示先执行 `db-init`。
- **旧库误重置** → 默认不 `--reset`；`--reset` 交互确认，`--yes` 仅用于 CI/显式场景。

## Migration Plan

1. 在 `identity_hub_sample_test` 上执行新脚本，验证基础与 sample 数据。
2. 停止现有 identity-hub，备份/确认 `identity_hub` 可丢弃后执行 `db-init.sh --reset`。
3. 启动 IdP → Hub → SP，完成协议闭环。
4. 回滚策略：保留旧库备份；恢复旧 jar 与旧 SQL 后重启。由于不做兼容，回滚只适用于未切换前的窗口。

## Open Questions

无。IdP jar 重新构建与 sample 证书同步属于执行步骤，不改变设计。
