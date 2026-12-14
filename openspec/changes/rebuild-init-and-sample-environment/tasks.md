# Tasks

## 1. 重建 SQL 与种子 ID

- [x] 1.1 重写 `relation/sql/data.sql`：只保留根部门、admin（id=10001）、凭据、内置权限系统、platform-admin、系统应用、管理端准入、password 认证源与基础 `seed_state`；验证：`DatabaseSchemaConventionTest` 通过，基础初始化后 `ud_user` 只有 admin、`application_plugin_instance` 只有两个系统应用
- [x] 1.2 新增 `relation/sql/sample-data.sql`：写入 user1/kewen、演示部门、凭据与关系、email/sms/oidc/saml 认证源、三个演示应用、演示准入与 sample `seed_state`，全部按表从 10001 起追加；验证：重复执行两次无重复行，sample 行 ID 与基础行不冲突
- [x] 1.3 更新 `DatabaseSchemaConventionTest`：校验基础与 sample 每表首个种子 ID 为 10001、根部门为 0、运行时区段不重叠，并校验 sample 文件存在；验证：`mvn -pl :identity-hub-sso-impl -am test -Dtest=DatabaseSchemaConventionTest -Dsurefire.failIfNoSpecifiedTests=false` 通过
- [x] 1.4 扩展 `MySqlTestSchema` 的 `createWithSampleData()` 并拆分种子测试：基础测试只断言 password 源与两个系统应用，sample 测试断言四个认证源与三个应用；验证：基础与 sample 种子测试分别通过

## 2. 移除应用启动 SQL

- [x] 2.1 移除 starter 与测试 `application.yml` 的 `spring.sql.init` 配置，改为显式 `mode: never` 或删除；验证：应用连接空库启动时报“数据库未初始化”，不会自行建表
- [x] 2.2 删除 `DataInitializer` 的数据库写入与 OIDC 密钥读取，清理 `AppProperties` 相关字段、`DataInitializerTest` 与 `AppPropertiesTest`；验证：`mvn -pl :identity-hub-sso-impl -am test -Dsurefire.failIfNoSpecifiedTests=false` 通过
- [x] 2.3 适配依赖默认种子的集成测试（OIDC/SAML 认证源、用户目录、组织、权限、应用实例），使用 sample schema 或自建夹具；验证：相关测试类全部通过
- [x] 2.4 更新 README / AGENTS 的启动说明：先执行 `db-init`，再启动应用；验证：文档中的命令按 Git Bash 实际执行成功

## 3. 初始化脚本（shell 优先）

- [x] 3.1 新增 `scripts/lib/common.sh`、`scripts/db-init.sh`：支持 `--include-sample`、`--reset`、`--yes`、DB 参数、`MYSQL_EXE`、`cygpath` 路径转换、临时 defaults 文件与 utf8mb4 `source`；验证：`bash -n` 通过，并在 `identity_hub_sample_test` 上完成基础初始化
- [x] 3.2 在 `db-init.sh` 中加入旧 ID 检测与 `--reset` 重建；验证：旧库无 `--reset` 时拒绝，`--reset --yes` 后表与基础种子齐全
- [x] 3.3 新增 `scripts/sample-run.sh`、`scripts/sample-stop.sh`：按 IdP → Hub → SP 启动、curl 健康检查、PID/日志、Ctrl+C 清理；验证：sample 环境能启动到三个健康检查通过，`sample-stop.sh` 能全部停止
- [x] 3.4 新增 `.cmd` 薄包装与 `sample/config.properties`；验证：`.cmd` 能定位 Git Bash 并转发参数，`config.properties` 覆盖 3307 端口、MySQL 客户端、jar 路径与邮箱配置

## 4. Sample Hub 数据与 SP 配置

- [x] 4.1 在 `sample-data.sql` 中补齐与 SP 对齐的 Hub 应用实例（OIDC/OAuth2/SAML）、认证源（OIDC/SAML）与 `USER:E0001`/`USER:E0002` 准入；验证：初始化后查询到三个应用、两个认证源与六条准入
- [x] 4.2 新增 `sample/spdemo/application.yml`：只保留 `identity-hub-oauth2`、`identity-hub-oidc`、`identity-hub-saml` 三条 registration，H2 内存库；验证：SP 启动时能拉取 Hub discovery 与 SAML metadata
- [x] 4.3 新增 `sample/idpdemo/application.yml`：MySQL 3307、sample/prod profile、`spring.sql.init.mode=never`；验证：IdP 启动不写库且 9010 健康检查通过
- [x] 4.4 支持 `sample/config-dev.properties` 覆盖；`db-init.sh --include-sample` 按配置写入邮件/短信/ServerChan 通知实例与默认通知设置；验证：旧库通知数据写入后 JSON 合法，管理端通知源页显示 QQ邮箱/SMS/ServerChan 已配置

## 5. IdP 初始化 SQL 与产物

- [x] 5.1 从 3307 的 `kw_idp_simple` 提取 `admin`、`login-plugins-demo`、`identity-hub-sp` 与对应证书，生成 `sample/idpdemo/init.sql`（MySQL 建表 + 数据）；验证：在空库执行后只有 1 用户、2 应用、1 证书，且无历史测试应用
- [x] 5.2 用当前 MySQL 版 `kw-idp-simple` 源码重新构建 jar，连同 `login-boot-sample` jar 放入 `sample/idpdemo/`、`sample/spdemo/`，生成 `SHA256SUMS` 与来源 README；验证：`sha256sum -c` 通过，jar 可启动
- [x] 5.3 更新 `.gitignore` 放行 sample jar，忽略 `sample/run/`、`sample/logs/`；验证：`git status` 只显示预期文件

## 6. 集成验证与文档

- [x] 6.1 构建 Hub jar，执行 `sample-run.sh --reset --include-sample`，验证 IdP → Hub → SP 顺序与三个健康检查
- [x] 6.2 验证 password、OIDC、SAML、OAuth2 登录闭环；email 与 sms mock 配置已入 sample 种子（email 真实发送依赖外部 SMTP，未在自动验证中发送）；验证：Hub 作为 SP 的 OIDC/SAML 登录、Hub 作为 IdP 的 SP 登录均成功
- [x] 6.3 运行 `mvn -q verify`；验证：Enforcer、ArchUnit、注释校验、全部测试通过
- [x] 6.4 更新 `sample/README.md`、`README.md`、`AGENTS.md` 与 `docs/SAML本地联调.md` 的端口、账号、启动顺序与重置说明；验证：文档中的命令可照抄执行

## Workflow follow-up

- 归档 change 前确认所有任务完成、`openspec validate` 通过、sample 环境实测通过。
- 归档并同步规格。
