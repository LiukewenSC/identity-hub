# Tasks

## 1. 依赖、配置与 Pilot

- [x] 1.1 在父 `pom.xml` 增加 `mybatis-plus.version`，在 `sso-server`、`user-directory` 引入 `mybatis-plus-spring-boot4-starter`；验证：`mvn -q -DskipTests -pl sso-server,user-directory -am compile` 通过，`mvn -pl sso-server dependency:tree` 中 `mybatis-spring` 为 4.1.x 且无 Spring 6 残留。
- [x] 1.2 在 `sso-server` 增加 MyBatis-Plus 配置（`map-underscore-to-camel-case`、`mapper-locations`）和 mapper 扫描；在 `UserDirectoryAutoConfiguration` 增加 user-directory mapper 包的 `@MapperScan`，并排在 MyBatis-Plus 自动配置之后；验证：新增最小 Mapper 冒烟测试能在 SQLite 临时库执行查询。
- [x] 1.3 在 `sso-server` 与 `user-directory` 测试中各新增 `MybatisTestSupport`，封装 SQLite `DataSource`、`SqlSessionFactory`、`SqlSessionTemplate`、`DataSourceTransactionManager` 和 schema 初始化；验证：新增 Mapper 冒烟测试使用该基座通过。
- [x] 1.4 迁移 `ApplicationPluginInstanceRepository`：新增实体、Mapper 和 `MybatisApplicationPluginInstanceRepository`，实现现有接口全部方法；更新相关调用方与 `JdbcApplicationRegistryTest`；删除 `JdbcApplicationPluginInstanceRepository`；验证：`mvn -pl sso-server test -Dtest=MybatisApplicationPluginInstanceRepositoryTest,JdbcApplicationRegistryTest` 通过。
- [x] 1.5 将 `JdbcApplicationRegistry` 改名为 `RepositoryApplicationRegistry`，同步构造注入、测试类名和文档引用；验证：`mvn -pl sso-server test -Dtest=RepositoryApplicationRegistryTest` 通过，全仓搜索无 `JdbcApplicationRegistry` 残留。

## 2. sso-server 其余仓储

- [x] 2.1 迁移 `AuthenticationPluginInstanceRepository`：新增实体、Mapper 和 `MybatisAuthenticationPluginInstanceRepository`，覆盖启用过滤、UUID/业务 ID 查询、属性更新、增删改和存在性检查；删除旧实现并更新调用方与测试；验证：`mvn -pl sso-server test -Dtest=MybatisAuthenticationPluginInstanceRepositoryTest` 通过。
- [x] 2.2 迁移 `NotificationPluginInstanceRepository`：新增实体、Mapper 和 `MybatisNotificationPluginInstanceRepository`，覆盖启用过滤、排序、增删改和存在性检查；删除旧实现并更新 `NotificationService`/管理服务测试；验证：`mvn -pl sso-server test -Dtest=MybatisNotificationPluginInstanceRepositoryTest,NotificationServiceTest` 通过。
- [x] 2.3 迁移 `NotificationSettingRepository`：新增键值实体/Mapper 和 `MybatisNotificationSettingRepository`，用自定义 SQL 保留 `ON CONFLICT` upsert 与分类清空语义；删除旧实现并更新测试；验证：`mvn -pl sso-server test -Dtest=MybatisNotificationSettingRepositoryTest` 通过。
- [x] 2.4 更新 `docs/登录流程详解.md`、`docs/登录流程完全指南.md` 中 sso-server 仓储列表、依赖说明和“无 MyBatis”描述；验证：文档中的类名/依赖与代码一致，且不再出现被删除的旧 `Jdbc*Repository` 名称。

## 3. user-directory 纯仓储与自动装配

- [x] 3.1 迁移 `UdUserRepository`：新增 `UdUserEntity`、`UdUserMapper` 和 `MybatisUdUserRepository`，覆盖按 id、工号、用户名、邮箱、手机号查询；更新 `JdbcUserDirectory` 构造并删除 `JdbcUdUserRepository`；验证：`mvn -pl user-directory test -Dtest=MybatisUdUserRepositoryTest` 通过。
- [x] 3.2 迁移 `PasswordCredentialStore`：新增 `UdUserCredentialEntity`、Mapper 和 `MybatisPasswordCredentialStore`，只返回密码插件校验所需字段；删除旧实现并更新测试；验证：`mvn -pl user-directory test -Dtest=MybatisPasswordCredentialStoreTest` 通过。
- [x] 3.3 验证 SQLite 自增主键回填：用 `UdUserMapper.insert` 插入用户并断言 `id` 已回填；若 `IdType.AUTO` 在 SQLite 驱动下不可用，改用 `INSERT ... RETURNING id` 或同事务 `SELECT last_insert_rowid()`；验证：新增 Mapper 测试在临时 SQLite 库通过。
- [x] 3.4 将 `JdbcUserDirectory` 改名为 `DefaultUserDirectory`，更新 `UserDirectoryAutoConfiguration` 和 `UserDirectoryAutoConfigurationTest`；验证：`mvn -pl user-directory test -Dtest=UserDirectoryAutoConfigurationTest` 通过，上下文能创建目录/凭据/管理 Bean 并完成种子。

## 4. user-directory 管理类

- [x] 4.1 将 `JdbcPasswordCredentialManager` 改名为 `DefaultPasswordCredentialManager`，保留密码编码与用户存在性校验，SQL 下沉到 `UdUserCredentialMapper`（密码/启用状态 upsert、用户计数）；删除旧类并更新测试；验证：`mvn -pl user-directory test -Dtest=DefaultPasswordCredentialManagerTest` 通过，覆盖 upsert、非法 userId、空密码校验。
- [x] 4.2 将 `JdbcUserManagement` 改名为 `DefaultUserManagement`，保留参数校验、事务和返回结构；新增 Mapper 方法覆盖用户列表动态过滤/分页、详情、创建、更新、状态切换、部门关系、唯一冲突检查和递归部门；删除旧类并更新测试；验证：`mvn -pl user-directory test -Dtest=DefaultUserManagementTest` 通过，覆盖分页/过滤、事务回滚、唯一约束映射。
- [x] 4.3 将 `JdbcOrganizationManagement` 改名为 `DefaultOrganizationManagement`，保留单根树、成环校验、归档保护和事务；新增 Mapper 方法覆盖树/列表/详情/创建/更新/归档/同级名称唯一/计数；删除旧类并更新测试；验证：`mvn -pl user-directory test -Dtest=DefaultOrganizationManagementTest` 通过，覆盖移动成环、归档保护、用户数统计。
- [x] 4.4 更新 `UserDirectoryAutoConfiguration` 的 Bean 装配以使用新仓储和服务类，确保 `PasswordCredentialManager`、`UserManagement`、`OrganizationManagement` 注入正确；更新 `UserDirectoryAutoConfigurationTest`；验证：`mvn -pl user-directory test -Dtest=UserDirectoryAutoConfigurationTest` 通过，上下文无重复 Bean。
- [x] 4.5 更新 `docs/登录流程详解.md`、`docs/登录流程完全指南.md` 中 user-directory 的仓储/服务列表和持久化说明；验证：文档中的类名与代码一致，且不再出现被删除的旧 `Jdbc*` 名称。

## 5. 集成收尾

- [x] 5.1 全仓检查不再存在被替换的 `Jdbc*` 实现（允许保留 `UserDirectorySchemaInitializer`、`UserDirectorySeeder`、`SamlIdpKeyService` 的 `JdbcClient` 用法）；验证：代码搜索 `class Jdbc` 只命中允许清单。
- [x] 5.2 运行 `mvn -q verify`；验证：所有模块编译、测试和 Checkstyle 通过。
- [x] 5.3 运行 `openspec validate migrate-persistence-to-mybatis-plus --type change --strict`；验证：校验无错误。
- [x] 5.4 运行 sso-server 登录与管理集成测试（至少 `LoginFinishTransactionTest`、`ApplicationPluginIntegrationTest`、`UserAdminTransactionTest`）；验证：事务边界和登录闭环无回归。

## Workflow follow-up

- 项目评审通过后归档本 change：`openspec archive migrate-persistence-to-mybatis-plus`。
- 归档后运行 `openspec validate --all --strict` 验证归档结果。
