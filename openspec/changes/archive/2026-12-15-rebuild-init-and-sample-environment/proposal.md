# Proposal

## Why

当前数据库初始化由应用启动时的 `spring.sql.init` 执行，核心 `data.sql` 同时承载必需种子与演示数据，生产环境存在“应用启动即写库”的风险，也无法在干净的生产环境与开箱即用的演示环境之间切换。种子主键当前按 `10001/20001/30001/...` 分段，不利于把系统行与演示行按顺序维护。

同时，验证认证源与应用接入需要手工搭建 `kw-idp-simple` 和 `login-boot-sample`，与仓库已经准备好的 MySQL 版 IdP 数据脱节。需要一个显式、可重复、默认安全的初始化入口，以及可选的 sample 环境。

## What Changes

- **BREAKING** 应用启动不再执行任何 SQL/DDL/DML：移除 `spring.sql.init` 配置与 `DataInitializer` 的 OIDC 密钥注入；数据库只由外部初始化脚本写入。
- **BREAKING** 重建种子主键：每张表的种子行从 `10001` 开始顺序分配，根部门 `id=0` 例外；现有数据库不做兼容，使用 `--reset` 删库重建。
- 拆分 SQL：`relation/sql/data.sql` 只保留必需种子；新增 `sample/sample-data.sql` 承载演示用户、部门、认证源、应用实例与准入。
- 新增初始化/运行脚本：`scripts/db-init.sh`、`scripts/sample-run.sh`、`scripts/sample-stop.sh` 为主，`.cmd` 薄包装为次；支持 `--include-sample`、`--reset`、`--yes`、`--init-only`。
- 新增 sample 环境：`sample/idpdemo/`（IdP jar、`application.yml`、MySQL `init.sql`）与 `sample/spdemo/`（SP jar、`application.yml`）；启动顺序固定 IdP → Hub → SP。
- 提交 sample jar 与校验和；sample 数据只通过 `--include-sample` 写入，不进入生产启动路径。
- 同步更新 `database-baseline`、`user-directory`、`saml-authentication-plugin`、`oidc-application-plugin`、`saml-application-plugin`、`application-plugin-instance` 规格，以及种子测试、README、AGENTS 与本地联调文档。

## Capabilities

### New Capabilities

- `sample-environment`: 可选的 IdP/SP 演示环境、初始化 SQL、启动/停止脚本、启动顺序、健康检查与 jar/配置打包契约。

### Modified Capabilities

- `database-baseline`: 初始化执行者由应用改为外部脚本；种子主键改为每表从 `10001` 顺序分配；必需种子与演示种子分离；管理员种子 ID 调整为 `10001`。
- `user-directory`: `data.sql` 只写根部门与管理员；演示用户、部门、凭据与关系移入 sample 种子。
- `saml-authentication-plugin`: 默认 SAML 认证源从基础种子移入 sample 种子，仅在 `--include-sample` 时出现。
- `oidc-application-plugin`: 允许 sample 种子提供与 `login-boot-sample` 匹配的 OIDC 应用实例，仅在 sample 环境启用时生效。
- `saml-application-plugin`: 允许 sample 种子提供与 `login-boot-sample` 匹配的 SAML 应用实例，仅在 sample 环境启用时生效。
- `application-plugin-instance`: 演示应用种子改为可选的 sample 种子；系统应用种子仍由基础种子提供。

## Impact

- `apps/identity-hub-starter/src/main/resources/application.yml`、测试 `application.yml`：移除 `spring.sql.init`。
- `host/identity-hub-sso-impl`：删除 `DataInitializer` 的数据库写入与 OIDC 密钥读取；清理 `AppProperties` 相关字段与测试。
- `relation/sql/`：重写 `data.sql`；`schema.sql` 结构不变。`sample/sample-data.sql` 承载演示种子。
- 种子测试、集成测试、`MySqlTestSchema`：支持 sample 数据加载并适配新 ID。
- `scripts/`、`sample/`、`.gitignore`、`README.md`、`AGENTS.md`、`docs/SAML本地联调.md`。
- 数据库现有数据不兼容；必须 `--reset` 重建。应用不再“启动即建库”，部署流程先执行 `db-init`。
