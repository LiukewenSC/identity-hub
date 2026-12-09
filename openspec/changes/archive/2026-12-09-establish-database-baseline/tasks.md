# Tasks

## 1. 中央 schema 与种子脚本

- [x] 1.1 创建 `relation/sql/schema.sql`，包含 10 张表的 MySQL DDL、自增禁用、`id BIGINT` 主键、`create_time`/`update_time`、索引与唯一键；验证：在空 MySQL schema 执行脚本后 `information_schema.tables` 恰好出现 10 张表
- [x] 1.2 为实例表、用户表、部门表、关系表补充业务唯一键，并用生成列实现默认应用、同插件启用通知源、每用户主部门、唯一根部门的约束；验证：重复默认应用、重复启用通知源、重复主部门、第二个根部门的插入均被 MySQL 拒绝
- [x] 1.3 确认 `schema.sql` 不含 `FOREIGN KEY`、`REFERENCES`、`*_uuid`、`AUTO_INCREMENT`；验证：新增 `DatabaseSchemaConventionTest` 读取脚本并通过
- [x] 1.4 创建 `relation/sql/data.sql`，使用 `10000-99999` 保留区段写应用实例、认证源、用户、凭据、非根部门、用户部门关系种子；验证：除根部门外所有种子 ID 在区段内，关系 ID 能互相引用
- [x] 1.5 在 `data.sql` 写入根部门 `id=0`、`dept_code=ROOT`、`parent_id=NULL`，并补齐 `seed_state` 守卫；验证：重复执行脚本不产生重复行，删除种子实例后重启不复活
- [x] 1.6 为 `seed_state`、`notification_setting` 增加 `id BIGINT`、`create_time`、`update_time`，业务键改唯一索引；验证：表结构检查通过，通知默认设置按 `setting_key` 唯一
- [x] 1.7 去掉所有 `TEXT` 列的默认值，应用和种子显式写入 `{}` 或实际 JSON；验证：在 MySQL 8 执行建表成功，空 JSON 写入测试通过

## 2. 构建、配置与 MySQL 测试基础设施

- [x] 2.1 在 `sso-server/pom.xml` 增加 `${maven.multiModuleProjectDirectory}/relation/sql` 资源目录，父 POM 增加同目录 testResources；验证：`jar tf` 能看到 `relation/sql/schema.sql`，测试能读取 `classpath:relation/sql/schema.sql`
- [x] 2.2 将 `application.yml` 数据源改为 MySQL，移除 SQLite URL 与 `foreign_keys=true`，配置 `spring.sql.init` 指向 `classpath:relation/sql/schema.sql` 和 `data.sql`；验证：连接全新 MySQL schema 启动成功并完成初始化
- [x] 2.3 在 `sso-server` 引入 MySQL JDBC 驱动，移除 `sqlite-jdbc` 运行时依赖；验证：`mvn dependency:tree` 不含 sqlite，启动使用 MySQL 驱动
- [x] 2.4 实现测试用 MySQL 支持：读取 `IDENTITY_HUB_TEST_MYSQL_URL` / `_USER` / `_PASSWORD`，为每个测试类创建并删除独立 `ih_test_<random>` schema，执行中央 `schema.sql` / `data.sql`；验证：一个示例仓储测试在固定 MySQL 上通过
- [x] 2.5 提供本地/CI MySQL 启动说明或 Compose 配置，CI 使用 MySQL service；验证：按文档启动 MySQL 后，测试环境变量可连接并创建测试 schema
- [x] 2.6 将 `MybatisTestSupport` 等测试夹具从 SQLite 改为 MySQL TestSchema；验证：测试上下文能创建 DataSource、注册 Mapper 并完成一次事务回滚

## 3. user-directory 适配

- [x] 3.1 删除 `UserDirectorySchemaInitializer`、`UserDirectorySeeder` 及其自动装配；验证：`user-directory` 源码不再包含 `CREATE TABLE`、`INSERT` 种子或 `sqlite_master`
- [x] 3.2 将 `UdUserEntity`、`UdDeptEntity`、`UdUserCredentialEntity`、`UdUserDeptEntity` 主键改为 `IdType.ASSIGN_ID`，补齐 `createTime` / `updateTime` 毫秒字段；验证：仓储测试创建记录后 ID 非空且时间字段为毫秒
- [x] 3.3 将 `DeptRow.parentId`、`DepartmentNode/Summary/Detail.parentId` 改为 `Long`，根部门按 `dept_code=ROOT` 查询，顶级部门 `parent_id=0`；验证：根部门树、顶级部门创建、移动、归档测试通过
- [x] 3.4 将 `NotificationSettingMapper` 与 `UdUserCredentialMapper` 的 SQLite `ON CONFLICT` 改为 MySQL `ON DUPLICATE KEY UPDATE`；验证：重复写入设置项和凭据只更新目标列
- [x] 3.5 统一 `update_time` 刷新：实体更新使用 MyBatis-Plus 自动填充，`lambdaUpdate` 显式设置 `update_time`；验证：用户、部门、凭据、关系更新后 `update_time` 增大且 `create_time` 不变
- [x] 3.6 把 user-directory 下所有 SQLite 测试迁移到 MySQL TestSchema；验证：`mvn -pl user-directory test` 通过

## 4. 实例主键与 UUID 清理

- [x] 4.1 将应用、认证源、通知源三类实例实体/领域模型/仓储从 `*_uuid` 改为 `id Long`，保留 `*_instance_id` 唯一业务键；验证：实例仓储测试按业务键查询、更新、删除均通过
- [x] 4.2 从 `AuthTrace`、`AuthTraceView`、`AuthInfoDto` 删除实例 UUID 字段，`LoginState` 白名单与已选认证源改用业务实例 ID，`LoginSession.finishAuthIds` 存业务实例 ID；验证：密码、OIDC、SAML、验证码登录与 SSO 复用测试通过
- [x] 4.3 更新 `PluginParamsConverter`、缓存序列化、`PluginContractViewTest` 及所有测试夹具，移除对实例 UUID 的依赖；验证：全仓搜索主代码不再出现 `authenticationPluginInstanceUuid` / `applicationPluginInstanceUuid` / `notificationPluginInstanceUuid`
- [x] 4.4 将 sso-server 的认证、登录、应用、通知仓储测试从 SQLite 迁移到 MySQL TestSchema，并把 `sqlite_master` 查询改为 `information_schema.tables`；验证：相关测试类在 MySQL 上通过
- [x] 4.5 更新 `scripts/saml-live-e2e.ps1` 等直接写库脚本，移除 `*_uuid` 列；验证：脚本插入语句与中央 schema 列一致
- [x] 4.6 保留 `traceId`、`state`、`nonce`、授权码、`LS_`/`SS_` 会话 ID、`ApiResult.requestId` 的 UUID 形式；验证：这些字段的现有测试通过且未误改为雪花

## 5. 雪花 ID 的 JSON 传输

- [x] 5.1 在 `identity-hub-core` 增加 `@JsonLongString` 标记注解，支持字段、record component、getter；验证：模块编译通过，注解无 Jackson 运行时依赖
- [x] 5.2 在 `sso-server` 增加 Jackson 模块，处理带注解的 `long` / `Long` / `List<Long>` / `Long[]`，反序列化同时接受字符串和数字；验证：大 ID 序列化为字符串、字符串和数字都能反序列化
- [x] 5.3 为 `UserSummary.id`、`UserDetail.id`、`DepartmentAssignment.deptId`、`DepartmentNode.id/parentId`、`DepartmentSummary.id/parentId`、`DepartmentDetail.id/parentId` 及创建/更新用户/部门请求的 ID 字段加注解；验证：DTO 覆盖测试扫描 `id`/`*Id` 字段，漏标即失败
- [x] 5.4 将 `UserPage.total` 改为 `int`，确认其余计数保持 `int`；验证：用户分页响应中 `total` 为数字，前端分页逻辑正常
- [x] 5.5 更新管理端前端：ID 字段按字符串处理，移除 ID 选择器上的 `.number`，根部门判断改为字符串或 `parentId == null`；验证：`npm run build` 通过，用户/部门 CRUD 手测正常
- [x] 5.6 增加协议回归测试，确认 OIDC/OAuth2 的 `expires_in` 和 JWT 数字 claim 仍为数字；验证：OIDC/OAuth2 端点测试通过
- [x] 5.7 将管理端控制器与序列化测试迁移到 MySQL TestSchema；验证：用户、部门、通知、应用管理接口测试通过

## 6. SAML 插件表迁移（方案 A）

- [x] 6.1 从 `SamlIdpKeyService` 删除 `CREATE TABLE`，改为按 `key_type='saml-idp-signing-key'` 读写中央 `saml_idp_signing_key`，首次生成使用雪花 ID 和毫秒时间；验证：首次启动生成密钥，重启复用同一证书
- [x] 6.2 将 `SamlTestSupport` 与 SAML 插件测试从 SQLite 迁移到 MySQL TestSchema；验证：`SamlIdpKeyServiceTest`、SAML 应用/认证测试通过
- [x] 6.3 增加插件 DDL 扫描测试，断言 `application-plugin-saml`、认证插件、通知插件源码不含 `CREATE TABLE` / `ALTER TABLE` / `DROP TABLE`；验证：测试通过
- [x] 6.4 更新 SAML 联调文档和 `data.sql` 中的相关说明，明确表由中央 schema 拥有；验证：文档描述与 `schema.sql` 一致

## 7. 文档、规范与安全策略

- [x] 7.1 更新 `AGENTS.md` 安全约束：初始化 SQL 允许本地联调敏感信息，但响应、异常、日志仍不得泄露；验证：规范文本与实现一致
- [x] 7.2 更新 `README.md`：MySQL 连接、环境变量、`relation/sql`、种子 ID 区段、JSON 字符串 ID、开发库删库重建；验证：按文档从空库启动成功
- [x] 7.3 更新登录流程、数据库与插件相关文档，删除 `oidc_auth_context`、`sms_code_challenge`、`email_code_challenge` 等已不存在的表描述；验证：文档中的表清单与 `schema.sql` 一致
- [x] 7.4 检查并更新所有文档中的 SQLite 命令、`sqlite_master`、`data/login-demo.db` 说明；验证：全仓搜索仅历史归档保留 SQLite 描述
- [x] 7.5 校对 `proposal.md`、`design.md` 与 spec delta 的一致性，确认 `user-directory`、`organization-management`、`notification-plugin-spi`、`application-plugin-spi`、`authentication-plugin-instance`、`email-code-authentication-plugin`、`sms-code-authentication-plugin` 的变更均已覆盖；验证：`openspec validate establish-database-baseline --strict` 通过

## 8. 集成验证

- [x] 8.1 在固定 MySQL 实例上执行 `mvn -q verify`，确认全量构建、测试与注释校验通过
- [x] 8.2 用全新 MySQL schema 启动应用，验证建表、种子、管理员登录、密码/OIDC/SAML/邮箱/短信登录、用户与部门 CRUD 可用
- [x] 8.3 检查启动后 schema：10 张表、无外键、无 UUID 主键、每表有 `id`/`create_time`/`update_time`、生成列唯一约束存在
- [x] 8.4 检查插件模块无 DDL、无 SQLite 依赖、无 `*_uuid` 主键引用；验证：全仓搜索与插件 DDL 测试通过
- [x] 8.5 执行前端管理端构建并手测用户/部门 ID 字符串传输、分页、根部门展示；验证：构建成功且无精度丢失

## Workflow follow-up

- 在项目评审通过后归档本变更。
- 归档后确认主 spec 已包含新的 `database-baseline` 能力与各修改后的 requirement。
