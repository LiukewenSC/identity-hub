# Design

## Context

参见 `proposal.md`。当前持久化层同时存在三类主键：实例表使用 UUID 文本主键，user-directory 四张表使用自增 `INTEGER`，SAML 签名密钥表使用固定 `id=1`。建表与种子分散在 `sso-server` 的 `db/schema.sql`、`user-directory` 的初始化器、`application-plugin-saml` 的 `SamlIdpKeyService` 和宿主 `DataInitializer` 四处。测试大量直接使用 SQLite 文件与 `sqlite_master`。

本设计把这些差异收敛为一份 MySQL 8 基线，并为后续插件持久化重构留出边界。

## Goals / Non-Goals

**Goals:**

- 所有表统一 `id BIGINT` 主键、`create_time`/`update_time` 毫秒审计时间、无数据库外键。
- 运行时主键使用雪花算法，初始化种子使用保留区段，根部门 `id=0` 为唯一例外。
- 移除数据库层的 UUID 主键与 UUID 关联，保留一次性不透明令牌的 UUID。
- 初始化脚本统一放在根目录 `relation/sql`，由 Maven 打包并由 `spring.sql.init` 执行。
- 插件不再创建或拥有表；SAML 签名密钥表先迁入中央 schema。
- 运行时、测试与本地开发只使用 MySQL 8，测试使用固定 MySQL 实例与独立 schema。
- 雪花 ID 在 JSON 边界通过注解转换为字符串，不影响协议数字字段。

**Non-Goals:**

- 不实现数据库迁移工具（Flyway/Liquibase）；开发阶段直接删库重建。
- 不在本变更中把 SAML 签名密钥迁移到宿主 `plugin_state` SPI；后续独立变更处理。
- 不对敏感信息做数据库加密；初始化 SQL 允许本地联调凭据，但响应/日志仍禁止泄露。
- 不重写前端页面，只调整 ID 字段的字符串处理。

## Decisions

### D1: 主键与 ID 生成

- 所有表使用 `id BIGINT NOT NULL` 主键，不使用 `AUTO_INCREMENT`。
- 运行时业务记录由 MyBatis-Plus `IdType.ASSIGN_ID` 生成雪花 `Long`；Java 实体与领域模型保持 `Long`。
- 初始化种子使用 `10000-99999` 保留区段；根部门 `id=0` 唯一例外。
- 建议区段：`0` 根部门，`10000-19999` 应用实例，`20000-29999` 认证源实例，`30000-39999` 用户，`40000-49999` 凭据，`50000-59999` 非根部门，`60000-69999` 用户部门关系，`70000-79999` 通知源，`90000-99999` `seed_state` 等元数据。
- 多实例部署通过环境变量配置 `worker-id` / `datacenter-id`，避免雪花冲突。
- 备选方案：种子改由 Java 用 `IdWorker.getId()` 插入；会破坏“初始化数据统一在 SQL”的目标，不采用。种子在 SQL 中硬编码雪花值；可读性差，不采用。

### D2: 雪花 ID 的 JSON 传输

- 在 `identity-hub-core` 定义 `@JsonLongString` 标记注解，目标为字段、record component、getter。
- `sso-server` 注册 Jackson 模块，只处理带注解的字段：
  - 标量 `long` / `Long` 序列化为字符串；
  - `List<Long>` / `Long[]` 逐元素序列化为字符串；
  - 反序列化同时接受字符串和数字。
- 不采用“全局所有 `Long` 转字符串”，因为会破坏 OIDC/OAuth2 的 `expires_in`、JWT 数字 claim 等协议数字。
- `UserPage.total` 改为 `int`；其他计数保持 `int`。
- 前端把 `id`、`parentId`、`primaryDeptId`、`partTimeDeptIds` 当字符串处理，移除 ID 选择器上的 `.number`。
- 增加 DTO 覆盖测试：字段名为 `id` 或 `*Id`、类型为 `long`/`Long`/`List<Long>` 的请求/返回字段必须标注 `@JsonLongString`。

### D3: 表结构基线

- MySQL 8.0.30+（CI 可使用 8.4 LTS），InnoDB，`utf8mb4`，`utf8mb4_bin`。
- 所有表包含：
  - `id BIGINT NOT NULL PRIMARY KEY`
  - `create_time BIGINT NOT NULL`
  - `update_time BIGINT NOT NULL`
- 不声明 `FOREIGN KEY` / `REFERENCES`；引用完整性由业务层和事务保证。
- 业务自然键建立唯一索引；部分唯一语义使用生成列 + 唯一索引：
  - `application_plugin_instance.default_marker`：仅 `is_default=1` 时为 1。
  - `notification_plugin_instance.enabled_marker`：仅 `enabled=1` 时取插件 ID。
  - `ud_user_dept.primary_user_id`：仅 `is_primary=1` 时取用户 ID。
  - `ud_dept.root_marker`：仅 `parent_id IS NULL` 时为 1。
- `ud_user.email`、`ud_user.phone` 使用普通唯一索引；MySQL 允许多个 `NULL`。
- 唯一列使用 `VARCHAR`，不使用 `TEXT`；`TEXT` 列不声明默认值，由应用始终写入 `{}`。
- `create_time` / `update_time` 由 MyBatis-Plus `MetaObjectHandler` 填充；当前仓储中 `lambdaUpdate().set(...)` 不会触发自动填充，需统一改为实体更新或在每次更新显式设置 `update_time`。种子与插件内直接 JDBC 写入时显式赋值。
- 索引命名统一 `uk_<table>_<purpose>` / `idx_<table>_<columns>`。

示例：

```sql
CREATE TABLE ud_dept (
  id          BIGINT       NOT NULL,
  dept_code   VARCHAR(64)  NOT NULL,
  name        VARCHAR(128) NOT NULL,
  parent_id   BIGINT       NULL,
  sort_order  INT          NOT NULL DEFAULT 0,
  archived    TINYINT      NOT NULL DEFAULT 0,
  root_marker TINYINT GENERATED ALWAYS AS
    (CASE WHEN parent_id IS NULL THEN 1 ELSE NULL END) STORED,
  create_time BIGINT       NOT NULL,
  update_time BIGINT       NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ud_dept_code (dept_code),
  UNIQUE KEY uk_ud_dept_parent_name (parent_id, name),
  UNIQUE KEY uk_ud_dept_root (root_marker)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
```

### D4: 根部门语义

- 根部门 `id=0`、`parent_id=NULL`、`dept_code=ROOT`；非根顶级部门 `parent_id=0`。
- 仓储提供按 `dept_code=ROOT` 查询根部门的方法；业务代码不再散落 `ROOT_DEPT_ID = 0L`。
- `DeptRow.parentId`、`DepartmentNode/Summary/Detail.parentId` 改为 `Long`；前端允许 `parentId` 为 `null`。
- 根部门仍可用 `id=0` 做前端固定判断，但后端定位根部门以 `dept_code=ROOT` 为准。

### D5: UUID 清理范围

- 数据库：删除 `application_plugin_instance_uuid`、`authentication_plugin_instance_uuid`、`notification_plugin_instance_uuid`，改为 `id BIGINT`；业务标识 `*_instance_id` 保留为唯一键。
- 领域与仓储：删除 `*Uuid` 字段与按 UUID 查询的方法；实例更新/删除继续按业务标识。
- 缓存与契约：
  - `AuthTrace` 删除 `authenticationPluginInstanceUuid`，只保留 `authenticationPluginInstanceId`。
  - `AuthTraceView` 删除 UUID 字段。
  - `LoginState` 的认证源白名单与已选认证源改为业务标识，字段名去掉 `Uuid`。
  - `LoginSession.finishAuthIds` 存业务标识。
  - `AuthInfoDto` 删除 UUID 字段。
- 保留 UUID：`traceId`、`state`、`nonce`、授权码、`LS_`/`SS_` 前缀会话 ID、`ApiResult.requestId`。这些是一次性不透明值，不是数据库标识，雪花可预测性不适合替代。

### D6: 插件表边界（方案 A）

- `saml_idp_signing_key` 迁入中央 `schema.sql`，字段包括 `id BIGINT`、`key_type VARCHAR(64)` 唯一、`private_key TEXT`、`certificate TEXT`、`create_time`、`update_time`。
- `SamlIdpKeyService` 删除 `CREATE TABLE`，按 `key_type='saml-idp-signing-key'` 查询；首次生成时使用雪花 ID。
- 插件仍通过宿主 `DataSource` 读写该表；本变更不引入 `plugin_state` SPI，也不移除插件引导上下文的数据源。
- 通知插件不再被允许拥有私有表；现有通知插件没有持久状态，无需迁移。
- 后续独立变更可用宿主 `plugin_state` 替换 SAML 表并移除插件 DataSource 依赖。

### D7: 初始化脚本与启动钩子

- 根目录新增 `relation/sql/schema.sql`、`relation/sql/data.sql`，作为唯一初始化脚本。
- Maven：
  - `sso-server` 的 `<resources>` 增加 `${maven.multiModuleProjectDirectory}/relation/sql`，`targetPath` 为 `relation/sql`。
  - 父 POM 的 `<testResources>` 增加同一目录，供各模块测试读取 `classpath:relation/sql/...`。
- `application.yml` 使用 `spring.sql.init`：
  - `mode: always`
  - `encoding: UTF-8`
  - `schema-locations: classpath:relation/sql/schema.sql`
  - `data-locations: classpath:relation/sql/data.sql`
- 不新增自定义 `DatabaseBootstrap`；现有 `DataInitializer`（OIDC secret）与 `SamlIdpKeyService`（RSA 密钥）保留，它们不是种子 ID 生成器。
- `data.sql` 继续用 `seed_state` 守卫：每组种子插入前检查 `seed_key`，插入后写入标记；删除种子实例后重启不复活。
- `seed_state` 改为 `id BIGINT`、`seed_key` 唯一、`create_time`/`update_time`；种子标记使用保留区段 ID。
- 初始化 SQL 允许包含本地联调凭据；`AGENTS.md` 与相关 spec 同步放宽，但响应、异常、日志仍禁止泄露。
- 备选方案：Flyway/Liquibase；本阶段不引入，开发库直接重建。后续需要平滑演进时再引入。

### D8: MySQL 测试策略 B

- 测试通过环境变量连接固定 MySQL：
  - `IDENTITY_HUB_TEST_MYSQL_URL`（到 MySQL 服务器，不含 schema）
  - `IDENTITY_HUB_TEST_MYSQL_USER`
  - `IDENTITY_HUB_TEST_MYSQL_PASSWORD`
- 每个测试类创建独立 schema `ih_test_<random>`，执行 `schema.sql` / `data.sql`，结束后删除。
- 测试账号需要 `CREATE DATABASE` / `DROP DATABASE` 权限；CI 提供 MySQL service。
- Spring Boot 测试用 `@DynamicPropertySource` 指向独立 schema；纯 JUnit 测试用共享测试支持类创建 DataSource。
- 移除 SQLite 驱动与 `sqlite_master` 查询；改用 `information_schema.tables`。
- 并行测试通过独立 schema 隔离；失败清理采用 best-effort，必要时按 `ih_test_` 前缀清理残留 schema。

### D9: 开发与迁移

- 开发阶段不提供迁移脚本；表结构变化直接删除并重建 MySQL 开发库。
- 应用启动只执行幂等 `CREATE TABLE IF NOT EXISTS`；不负责删除旧结构。
- 发布前如需保留数据，再引入迁移工具；本变更不承诺向后兼容。

## Risks / Trade-offs

- [开发者漏标 `@JsonLongString`] → DTO 覆盖测试扫描 `id`/`*Id` 字段，漏标即失败。
- [全局 Jackson 配置误伤协议数字] → 只处理注解字段；OIDC/OAuth2 `expires_in` 保持数字，并加回归测试。
- [种子 ID 与运行时雪花冲突] → 保留 `10000-99999` 区段，运行时雪花远大于该区段；加冲突检查测试。
- [根部门 `id=0` 与 `parent_id=NULL` 破坏现有树遍历] → DTO/Row 的 `parentId` 改 `Long`；根节点按 `dept_code=ROOT` 查询；补根树、顶级部门、移动、归档测试。
- [MySQL 测试 schema 权限或清理失败] → 文档声明权限要求；CI 使用可建库账号；测试结束 best-effort drop，并保留按前缀清理脚本。
- [初始化 SQL 敏感信息进入 Git 历史] → 仅用于本地联调；生产前轮换；响应/日志继续脱敏。
- [雪花 worker ID 冲突] → 通过环境变量为每个实例分配唯一 worker/datacenter。
- [MySQL `TEXT` 默认值限制] → 去掉 `TEXT DEFAULT`，所有写入显式提供 `{}`。
- [MySQL 部分唯一索引不支持] → 生成列 + 唯一索引；要求 MySQL 8.0.30+，CI 可用 8.4 LTS。
- [现有 `lambdaUpdate` 不触发 `update_time` 填充] → 统一改为实体更新或显式设置 `update_time`，并加审计时间测试。

## Migration Plan

1. 新增 `relation/sql/schema.sql` 与 `data.sql`，把 10 张表的 DDL、索引、唯一键和种子迁入。
2. 调整 Maven 资源与 `spring.sql.init` 配置，删除 user-directory 与插件内的建表/种子逻辑。
3. 改写实体与仓储：主键改 `Long`，增加审计时间，移除 UUID 字段与查询。
4. 增加 `@JsonLongString` 与 Jackson 模块，更新请求/返回 DTO 与前端 ID 处理。
5. 把 `saml_idp_signing_key` 迁入中央 schema，`SamlIdpKeyService` 只保留读写。
6. 移除 SQLite 依赖与测试夹具，改接固定 MySQL + 独立 schema。
7. 更新 `AGENTS.md`、README、数据库文档与对应 spec。
8. 开发环境删除旧数据库并重建；启动后执行冒烟测试与全量 `mvn verify`。

回滚策略：本变更处于开发阶段，回滚代码后删除并重建开发数据库即可；不涉及生产数据迁移。
