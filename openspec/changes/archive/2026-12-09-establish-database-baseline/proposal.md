# Proposal

## Why

当前持久化实现同时存在 UUID 主键、自增 `INTEGER` 主键、SQLite 专有 SQL、分散在模块与插件内的建表逻辑，以及缺失的审计时间字段。数据库即将切换为 MySQL，需要一次性建立统一的库表基线，避免后续业务表继续分叉。

## What Changes

- **统一主键**：所有表使用 `id BIGINT` 主键；运行时业务数据由雪花算法生成，初始化种子使用 `10000-99999` 保留区段，根部门 `id=0` 为唯一例外。
- **移除 UUID 数据库标识**：实例表不再使用 `*_uuid` 主键；认证轨迹、登录态、登录会话中真正引用数据库实例的 UUID 改为实例业务标识。`traceId`、`state`、`code`、`LS_`、`SS_` 等一次性不透明值继续保留 UUID。
- **统一审计时间**：所有表增加 `create_time`、`update_time`，类型 `BIGINT`，存 epoch 毫秒。
- **统一无外键**：所有表不声明数据库外键，引用完整性由业务层与事务保证。
- **唯一键收敛**：业务标识、实例键、部门编码、工号、用户名、非空邮箱、非空手机号等按需建立唯一键；部分唯一语义使用生成列 + 唯一索引实现。
- **数据库切换**：只支持 MySQL 8，移除 SQLite 运行时与测试依赖；测试使用固定 MySQL 实例，每个测试类使用独立 schema。
- **初始化统一**：根目录新增 `relation/sql/schema.sql` 与 `relation/sql/data.sql`，由 Maven 打包到 classpath，`spring.sql.init` 统一执行；删除 user-directory 与插件内的建表/种子逻辑。
- **插件不拥有表**：所有表由中央 `schema.sql` 拥有；插件不得执行 DDL。SAML 签名密钥表先迁入中央 schema，插件保留读写；后续独立变更再迁移到宿主 `plugin_state`。
- **雪花 ID 传输**：请求/返回 DTO 中需要字符串化的 `Long`/`long` ID 字段使用 `@JsonLongString` 注解，由 Jackson 模块统一序列化为字符串并接受字符串/数字反序列化；`total` 等计数改为 `int`。
- **BREAKING**：数据库方言、主键类型、根部门 `parent_id` 语义、ID 的 JSON 类型、DDL/种子归属均发生变化；开发阶段不保留迁移兼容，直接删库重建。
- **安全策略调整**：初始化 SQL 允许包含本地联调敏感信息；`AGENTS.md` 与相关 spec 同步放宽，但响应、异常与日志仍不得泄露敏感信息。

## Capabilities

### New Capabilities

- `database-baseline`: 定义库表主键、审计时间、无外键、唯一键、MySQL 方言、初始化脚本、插件建表禁令以及雪花 ID 传输的统一基线。

### Modified Capabilities

- `user-directory`: 用户表结构与演示种子改由中央 `relation/sql` 维护；user-directory 保留数据访问与业务校验职责，不再负责建表与播种。
- `organization-management`: 根部门改为 `id=0`、`parent_id=NULL`，统一按 `dept_code=ROOT` 查询；顶级部门仍指向根部门 `id=0`。
- `notification-plugin-spi`: 删除通知插件自行建表与持有私有表的要求，改为插件不得执行 DDL；持久状态如未来需要，必须使用宿主提供的存储契约。
- `application-plugin-spi`: 明确应用插件不得自行建表；SAML 持久签名密钥表由宿主中央 schema 拥有，插件仅读写。
- `authentication-plugin-instance`: 调整“本地演示密钥不进入版本库”的要求，允许初始化 SQL 包含本地联调密钥，同时保留响应与日志不泄露约束。
- `email-code-authentication-plugin`: 调整真实 SMTP 密码不得进入版本库的要求，允许初始化 SQL 包含本地联调 SMTP 配置。
- `sms-code-authentication-plugin`: 调整真实通道密钥不得进入版本库的要求，允许初始化 SQL 包含本地联调密钥。

## Impact

- 数据库：`application_plugin_instance`、`authentication_plugin_instance`、`notification_plugin_instance`、`notification_setting`、`seed_state`、`ud_user`、`ud_user_credential`、`ud_dept`、`ud_user_dept`、`saml_idp_signing_key` 全部重建。
- 模块：`sso-server`、`user-directory`、`application-plugin-saml`、所有依赖 SQLite 测试的模块。
- 接口：管理端用户/部门接口的 ID 字段在 JSON 中变为字符串；`UserPage.total` 变为数字 `int`。
- 构建：新增 `relation/sql` 资源打包配置；`sso-server` 引入 MySQL 驱动，移除 SQLite 驱动。
- 测试：所有 SQLite 测试夹具与 `sqlite_master` 查询迁移到固定 MySQL 实例；每个测试类独立 schema。
- 配置：`spring.datasource` 改为 MySQL；测试通过环境变量连接固定 MySQL。
- 文档与规范：`README.md`、数据库说明、`AGENTS.md`、相关 OpenSpec spec 同步更新。
