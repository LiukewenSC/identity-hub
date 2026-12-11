# identity-hub

统一身份认证中枢（Java 21、Spring Boot 4.1、Maven 多模块）：可插拔认证源、可插拔应用协议、登录流程编排、SSO 会话与授权码下发。

## 构建与校验

- 全量构建（含注释校验）：`mvn -q verify`
- 单模块测试：`mvn -pl <module> test -Dtest=<类名>`（`<module>` 可用路径如 `host/identity-hub-sso-impl` 或 artifact 选择器如 `:identity-hub-sso-impl`）
- 单模块注释校验：`mvn -pl <module> checkstyle:check`

## 工程约束

- **兼容性**：工程处于开发阶段、尚未发布，所有变更不保留向后兼容，直接修改现有实现与契约：不保留废弃接口、旧配置别名、过渡迁移或双写方案；重构须同步更新全部调用方与测试。
- **模块边界**：三类插件只依赖各自的 `*-plugin-core` 与 `identity-hub-core`，不得引用任何宿主类型；宿主域分 `-api`/`-impl` 双模块，消费方只依赖 api，`*-impl` 仅 `identity-hub-starter` 可依赖（Enforcer + ArchUnit 强制）；宿主只做通用结构校验与流程编排，不解释 OIDC / SAML 等协议语义。插件经 plugin-core 宿主回调（账号查找、口令校验、外部主体解析）使用宿主能力，不直连宿主域模块。业务规则归域服务承载，admin/portal 只做 HTTP 映射与插件 schema 校验，内核只做登录编排与装配、不承载域规则。
- **模块结构与准入**：模块按 `host/`（平台、宿主域 api/impl、内核 api/impl）、`apps/`（admin/portal/starter）、`plugins/`（三族插件）家族分组；宿主 artifact 统一 `identity-hub-` 前缀，包根统一 `com.cu.identityhub.*` 且源码目录必须与包声明一致。新增模块须在 leaf pom 本地声明 Enforcer 执行（聚合/根 pom 的执行继承在本机 Maven 不触发，starter 豁免）、自带 ArchUnit 边界测试、并经 `AutoConfiguration.imports` 自注册装配；impl 与插件实现只能经 starter 装配。完整契约见 `openspec/specs/module-structure/spec.md`，准入清单见 `conventions/共享内核规范.md` 第 11 节。
- **注释**：所有类型（类、接口、枚举、record）必须有类级 Javadoc，带 `@author kewen`、`@since yyyy-MM-dd`；public / protected 方法必须有 Javadoc，用 `@param`、`@return`、`@throws` 说明业务语义。所有属性必须有Javadoc。完整规则见 `conventions/代码注释规范.md`。
- **对象分层与命名**：PO=`*Entity`（域 impl 的 `internal.entity` 包、与表对齐）、DAO=`*Mapper`；HTTP 边界用宿主 `*Req`/`*Resp` 家族 record（库读模型、`*Command`、内部 `*Result` 不得直接作 HTTP 签名）；业务传递用 BO 伞（`*Command` 写、`*Query` 读条件、`*Result` 内部步骤、`*Bo` 仓储聚合），值对象与状态/消息/配置语义名豁免；插件 SPI 用 Request/View/Message/Config/Result 语词汇族并禁止宿主术语泄漏。Repository 接口只返回业务对象/读模型，Service、Controller、插件不得引用 Entity 或 Mapper；超过 2 个查询参数必须封装为 `*Query`，禁止用 `Map` 传递查询条件。完整规则见 `conventions/持久化对象规范.md`。
- **核心链路**：认证编排、状态机迁移、轨迹核验、令牌与凭证、协议回调、加解密、权限判定等，必须在关键判断处用中文行内注释解释「为什么」。测试类需有类级注释，测试方法由方法名自解释。
- **安全**：授权码、令牌、密钥、验证码、SMTP 密码等敏感信息不得出现在响应、异常消息或日志中。初始化 SQL（`relation/sql/data.sql`）允许包含本地联调凭据，但生产前必须轮换，且不得复制到其他代码、文档或配置。
- **数据库基线**：所有表结构统一由 `relation/sql/schema.sql` 与 `data.sql` 维护；运行时主键使用雪花 `BIGINT`，初始化种子使用 `10000-99999` 保留区段，根部门 `id=0` 为例外；所有表含毫秒 `create_time`/`update_time`，禁止数据库外键和插件建表。完整规则见 `openspec/specs/database-baseline/spec.md`。

## 变更流程

- 行为变更通过 OpenSpec 管理：已发布契约在 `openspec/specs/`，进行中的变更在 `openspec/changes/`。
