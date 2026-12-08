# Design

## Context

见 `proposal.md` - Why。当前约束：

- 运行时为 Java 21、Spring Boot 4.1.2、Spring Framework 7、SQLite；关系库访问由 `JdbcClient` 直接写在仓储和部分 service 实现中。
- 登录态、认证轨迹、登录会话、授权码、OIDC/SAML 上下文已在统一缓存，不在本次范围；本次只处理关系库业务数据。
- `sso-server` 有 4 个 `Jdbc*Repository`；`user-directory` 有 5 个含 SQL 的类和 2 个无 SQL 的 `Jdbc*` 类；SAML 插件有 1 个插件私有 `JdbcClient` 服务。
- `AGENTS.md` 要求开发阶段不保留双写、过渡迁移或废弃接口；`conventions/代码注释规范.md` 禁止注释掉的死代码。
- 现有 Repository 接口、Service 接口和 OpenSpec 行为契约保持不变；本变更在 `.openspec.yaml` 设置 `skip_specs: true`。

## Goals / Non-Goals

**Goals:**

- 用 MyBatis-Plus Mapper 替换关系库 CRUD 和查询 SQL，减少手写 `RowMapper` 与参数绑定。
- 保持 Service 的业务校验、事务边界、返回结构和异常语义不变。
- 保持数据库 schema、REST 契约、JSON 载荷和登录流程不变。
- 删除被替换的 `Jdbc*` 实现，不保留注释死代码或双实现。

**Non-Goals:**

- 不引入 MyBatis-Plus 的 `IService`/`ServiceImpl`，不新增通用 Service 层。
- 不迁移 `UserDirectorySchemaInitializer`、`UserDirectorySeeder`、`SamlIdpKeyService` 的 DDL/种子/插件私有密钥访问。
- 不修改表结构、不引入 Flyway/Liquibase、不迁移历史数据。
- 不把统一缓存中的登录状态重新落库。

## Decisions

### D1: Mapper + `Mybatis*Repository`，Service 不直接依赖 Mapper

保持 `Controller -> Service -> Repository 接口 -> Mybatis*Repository -> Mapper -> SQLite` 的分层。`Mybatis*Repository` 负责实体与领域模型转换、目标列更新和排序语义；Mapper 只负责 SQL。

**替代方案：**

- Service 直接注入 Mapper：少一层，但 MyBatis 类型会泄漏到 Service，现有 Service 单元测试需要 Mapper 桩，且未来替换持久化技术会扩散改动。否决。
- 使用 `IService`/`ServiceImpl`：与用户约束冲突，且本项目不需要通用 CRUD Service。否决。

### D2: 保留现有 Service 实现，只把 SQL 下沉到 Mapper

`JdbcUserManagement`、`JdbcOrganizationManagement`、`JdbcPasswordCredentialManager` 中的参数校验、部门树规则、事务编排和错误码映射保留，类名去掉 `Jdbc`，内部 `JdbcClient` 调用改为 Mapper 调用。这样“service 层不写”落为“不新增 Service 层”，而不是删除已有业务逻辑。

**替代方案：**

- 只迁移纯 Repository，管理类继续用 JDBC：迁移不完整，长期保留两套写法。否决。
- 拆出全新 Service + Repository：工作量最大，且没有行为收益。否决。

### D3: 删除旧 `Jdbc*` 实现，不注释保留

每迁完一个类就删除旧实现。被注释的类仍会被 `import`、测试夹具和 Bean 装配引用，且项目规范明确禁止注释死代码；回滚依赖 Git 提交，不依赖主分支里的死代码。

`JdbcUserDirectory` 和 `JdbcApplicationRegistry` 不包含 SQL，不删除能力，分别改名为 `DefaultUserDirectory` 和 `RepositoryApplicationRegistry`，避免名称继续误导。

**替代方案：**

- 整类注释掉：编译引用、测试和 Bean 装配都会断，且违反规范。否决。
- 保留 `@Deprecated` 双实现：会出现同接口多 Bean，且属于双写/过渡方案。否决。

### D4: 实体与领域模型分离

Mapper 使用可变的 `*Entity`（或 `*DO`），放在各自模块的 mapper/entity 包；领域模型、record 和对外 DTO 不变。`UdUser`、`PasswordCredential` 是 record，访问器不是 JavaBean 命名，直接给 MyBatis-Plus 的 `BaseMapper` 使用容易出元数据映射问题；独立实体也避免把 MyBatis-Plus 注解泄漏到公共类型。

**替代方案：**

- 直接在现有模型上加 `@TableName`/`@TableId`：类少，但 record 不适合，且公共模型会依赖持久化框架。否决。

### D5: 简单 CRUD 用 `BaseMapper`，复杂 SQL 保留自定义 Mapper

| SQL 形态 | 方案 |
|---|---|
| 单表 CRUD、按列查询、排序 | `BaseMapper` + `LambdaQueryWrapper` |
| 局部更新 | `LambdaUpdateWrapper.set(...)` 或自定义 SQL |
| 键值 upsert | 自定义 `ON CONFLICT` SQL |
| 递归 CTE、部门树、用户列表联表 | 自定义 XML |
| 动态过滤、可选 excludeId | XML `<if>`，不使用 `${}` 拼列名 |
| 分页 | 保留 `LIMIT/OFFSET` 自定义 SQL，不引入分页插件 |

关键映射约定：

- 字符串 UUID 主键（应用/认证源/通知源实例）用 `@TableId(type = IdType.INPUT)`；`ud_user`、`ud_dept`、`ud_user_dept` 等整数主键用 `IdType.AUTO`；`notification_setting.setting_key` 用 `IdType.INPUT`。
- `is_default` 字段用 `@TableField("is_default")` 显式映射，其余依赖 `map-underscore-to-camel-case`。
- 时间字段继续使用 `Long` 秒级时间戳，不改成 `LocalDateTime`，避免时区和现有数据格式变化。
- 布尔列继续映射 SQLite `INTEGER` 0/1。
- 复杂 XML 放在 `src/main/resources/mapper/<module>/`，短 SQL 可用注解。

**替代方案：**

- 全部用 Wrapper 表达：递归 CTE、upsert、联表子查询无法表达或可读性差。否决。
- 全部用 XML：简单 CRUD 也要维护 SQL，失去 MyBatis-Plus 的主要收益。否决。

### D6: 禁止 `updateById` 做业务更新

现有仓储方法故意只更新指定列（如名称 + 插件属性、只更新 `enabled`、只更新 `is_default`）。`updateById` 会写回所有非空字段，primitive `boolean` 永远非空，可能误改身份字段、启用状态或默认标记。所有更新使用显式 `LambdaUpdateWrapper.set(...)` 或自定义 SQL，并在测试中验证未指定列不变。

**替代方案：**

- `updateById` + `@TableField(updateStrategy = NEVER)`：对 primitive 布尔和后续新增字段不可靠，容易漏。否决。

### D7: 保留 `JdbcClient` 的四个边界

- `UserDirectorySchemaInitializer`：DDL、索引、根部门初始化。
- `UserDirectorySeeder`：`INSERT OR IGNORE ... SELECT` 形式的幂等种子。
- `SamlIdpKeyService`：SAML 插件私有表、首次生成密钥、跨重启复用。
- `spring-boot-starter-jdbc` / `JdbcClient` Bean：上述场景和测试夹具仍然需要。

MyBatis-Plus 不负责 DDL；种子 SQL 的 `INSERT OR IGNORE ... SELECT` 用 Mapper 没有收益；SAML 插件没有 Spring 容器，`SamlIdpKeyService` 由 `new SamlIdpKeyService(dataSource)` 创建，引入 MyBatis 需要手工构建 `SqlSessionFactory`，为一张表不值得。

**替代方案：**

- 把 DDL/种子迁到 Mapper：收益低，且会破坏 `user-directory` 对自身表的初始化顺序。否决。
- 为 SAML 插件构建独立 MyBatis 工厂：增加插件依赖和测试复杂度。本次不做。

### D8: 依赖与 Mapper 扫描

- 使用 `com.baomidou:mybatis-plus-spring-boot4-starter`，目标版本 3.5.19；该 starter 从 3.5.13 起支持 Spring Boot 4，内部使用 `mybatis-spring 4.1.x`。
- 在父 `pom.xml` 统一版本属性；落地前用 `mvn dependency:tree` 确认 Boot 4.1.2 下没有版本冲突。
- `sso-server` 在应用配置上扫描自身 mapper 包；`user-directory` 在 `UserDirectoryAutoConfiguration` 上加 `@MapperScan`，并排在 MyBatis-Plus 自动配置之后，因为宿主的 `@SpringBootApplication` 扫描不到依赖模块的 mapper 包。
- 不引入 `mybatis-plus-jsqlparser`，除非后续明确使用分页插件；当前分页继续手写 `LIMIT/OFFSET`。

**替代方案：**

- 只依赖 `mybatis-plus-core` + `mybatis-spring`：依赖更轻，但测试和自动装配需要更多手工配置。当前项目优先简单一致，使用 starter。否决。

### D9: 测试基座与覆盖

每个模块增加一个轻量 `MybatisTestSupport`：用 `MybatisSqlSessionFactoryBean`/`SqlSessionFactory` 绑定 SQLite `DataSource`，注册被测 Mapper，用 `SqlSessionTemplate` 和 `DataSourceTransactionManager` 构造 Repository/Service。建表和种子继续用 `JdbcClient`。重点覆盖：

- `IdType.AUTO` 主键回填；若 SQLite 驱动不支持 generated keys，回退到 `INSERT ... RETURNING id` 或同事务 `SELECT last_insert_rowid()`。
- 目标列更新不误改身份字段、启用状态和默认标记。
- 部分唯一索引冲突仍抛出 `DataAccessException`，`UserManagement.mapConstraint` 的字段映射仍正确。
- 用户创建/更新 + 凭据 + 部门关系的事务回滚。
- 部门递归 CTE、用户列表动态过滤和分页结果与现实现一致。
- 通知设置 upsert 和删除语义。
- `@SpringBootTest` 集成测试能在新 Mapper 扫描下正常启动。

### D10: 类名替换

| 旧类 | 新类 |
|---|---|
| `JdbcApplicationPluginInstanceRepository` | `MybatisApplicationPluginInstanceRepository` |
| `JdbcAuthenticationPluginInstanceRepository` | `MybatisAuthenticationPluginInstanceRepository` |
| `JdbcNotificationPluginInstanceRepository` | `MybatisNotificationPluginInstanceRepository` |
| `JdbcNotificationSettingRepository` | `MybatisNotificationSettingRepository` |
| `JdbcUdUserRepository` | `MybatisUdUserRepository` |
| `JdbcPasswordCredentialStore` | `MybatisPasswordCredentialStore` |
| `JdbcPasswordCredentialManager` | `DefaultPasswordCredentialManager` |
| `JdbcUserManagement` | `DefaultUserManagement` |
| `JdbcOrganizationManagement` | `DefaultOrganizationManagement` |
| `JdbcUserDirectory` | `DefaultUserDirectory` |
| `JdbcApplicationRegistry` | `RepositoryApplicationRegistry` |

## Risks / Trade-offs

| 风险 | 缓解 |
|---|---|
| SQLite `IdType.AUTO` 生成键回填不生效 | 第一步 pilot 验证；失败则用 `INSERT ... RETURNING id` 或同事务 `SELECT last_insert_rowid()`，不改变 Repository 契约 |
| 误用 `updateById` 覆盖未指定列 | 代码评审 + Repository 测试断言未指定列不变；可选 ArchUnit 规则禁止 Repository 调用 `updateById` |
| 复杂 SQL 迁移后行为偏差 | 用户列表、部门树、递归 CTE、upsert 直接移植原 SQL，不用 Wrapper 重写；保留现有集成测试并补充边界用例 |
| MyBatis 异常消息变化导致唯一约束映射失效 | 针对 `employee_no`、`username`、`email`、`phone` 写重复插入测试；必要时改用 SQLite error code 或前置检查 |
| `user-directory` 的 Mapper 未被扫描 | `@MapperScan` + 自动配置排序 + `@SpringBootTest` 上下文测试 |
| MyBatis-Plus 与 Boot 4.1.2 版本冲突 | pilot 阶段 `mvn dependency:tree` + 最小 SQLite 冒烟测试；锁定 Boot 4 线 starter |
| 测试夹具改造成本高 | 每模块只建一个 `MybatisTestSupport`，复用临时 SQLite 文件和 schema 初始化 |
| 文档仍写“无 MyBatis” | 同步更新 `docs/登录流程详解.md`、`docs/登录流程完全指南.md` 的持久化说明 |
| 删除旧类后短期无法对照 | 每个切片独立提交；需要时从 Git 历史查看旧 SQL；不保留注释代码 |

## Migration Plan

1. **Pilot**：加依赖与配置，建 `MybatisTestSupport`，迁移 `ApplicationPluginInstanceRepository`，验证 Boot 4.1.2 + SQLite + 自增/字符串主键 + 事务 + 唯一索引。
2. **sso-server 剩余仓储**：迁移认证源、通知源、通知设置；删除旧 `Jdbc*Repository`；`JdbcApplicationRegistry` 改名 `RepositoryApplicationRegistry`。
3. **user-directory 纯仓储**：迁移 `UdUserRepository`、`PasswordCredentialStore`；`JdbcUserDirectory` 改名 `DefaultUserDirectory`；删除旧实现。
4. **user-directory 服务类**：`UserManagement`、`OrganizationManagement`、`PasswordCredentialManager` 保留业务逻辑，SQL 下沉到 Mapper，类名去掉 `Jdbc`；删除旧实现。
5. **收尾**：确认 schema/seeder/SAML 边界未变，更新文档与测试类名，执行 `mvn -q verify` 和 `openspec validate`。

回滚策略：每个切片独立提交；数据库 schema 和数据不变，回滚只需还原代码提交。项目处于开发阶段，不保留双实现或运行时切换开关。

## Open Questions

无。MyBatis-Plus 具体补丁版本和每个自定义 SQL 用 XML 还是注解属于实现细节，不改变上述分层、任务拆分或行为契约。
