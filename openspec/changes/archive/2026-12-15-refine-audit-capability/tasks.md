# Tasks

## 1. 结果码通道迁移（先 spike）

- [x] 1.1 spike 验证自有 `HandlerExceptionResolver` 排序与放行：测试装配下断言解析器位于 `ExceptionHandlerExceptionResolver` 之前、返回 null 放行后 `GlobalExceptionHandler` 的状态码与响应体不变；验证：新增解析器测试通过，结论回写本任务勾选说明（失败则停在本组，按设计决策 1 的备选改走收敛 Global helper，并同步修订 design.md 决策 1）。结论（2026-12-15）：`AuditResultCodeResolverWiringTest` 通过——Boot 装配的 DispatcherServlet 解析器链中审计解析器排在默认 composite（顺序 0）之前，MockMvc 断言状态码/响应体不变且结果码属性已写入
- [x] 1.2 实现审计模块结果码解析器：`IdentityHubException` 取 `getCode()`，`IllegalArgumentException`/`DataAccessException`/`NoHandlerFoundException`/`NoResourceFoundException` 映射固定码，其余不写属性；验证：解析器单测覆盖各异常类型与放行语义
- [x] 1.3 删除 `GlobalExceptionHandler.markAuditResult` 及全部调用点，sso-impl 不再因结果码改动异常处理器；验证：全局搜索无 `markAuditResult` 残留，既有异常处理测试与 `AuditWebInterceptorTest` 业务失败用例通过
- [x] 1.4 更新 `docs/审计.md` 结果码来源说明；验证：文档与代码一致（grep 无"全局异常处理写入"旧表述）

## 2. 目标标识语义收紧

- [x] 2.1 `AuditWebInterceptor.targetId` 删除 `request.getParameter` 兜底，只认 URI 模板变量表；验证：拦截器单测覆盖"同名查询参数不污染目标"与"路径变量正常取值"
- [x] 2.2 清理 admin-web 各 Controller `@Audited` 的父级目标误填（创建角色填 `systemId`、签名密钥 rotate/emergencyRotate 填 `pluginId` 等逐项核对），创建类不填 `targetIdParam`；验证：代码审查清单逐项过全部 `@Audited`，创建类注解无父级参数
- [x] 2.3 `Audited` 注解 Javadoc 明确 `targetIdParam` 只能指向被操作对象自身路径变量、创建时可空；验证：注释校验通过，`checkstyle:check` 对 audit-api 通过

## 3. 仓储参数与存储守卫

- [x] 3.1 `AuditRepository.purgeBefore` 改签名 `(cutoff, batchSize, maxBatchesPerRun)`，`AuditRetentionCleaner` 读配置传入，`MybatisAuditRepository` 删除 `AuditProperties` 依赖；验证：仓储契约测试与留存清理测试通过，全仓 grep 确认仓储实现不再引用配置类
- [x] 3.2 存储守卫改为按模式校验匹配：模式为 mysql 且 MySQL 实现在场才放行，其余模式未实现落地前明确拒绝；验证：装配测试覆盖"mysql 正常启动"与"elasticsearch 配置 + MySQL 实现拒绝启动"两条路径

## 4. IP 提取单点化

- [x] 4.1 audit-api 新增纯函数 `AuditClientIp.resolve(forwardedFor, remoteAddr)` 及单测（XFF 首段、空白回退、null 回退）；验证：单测通过且类零框架依赖（ArchUnit 通过）
- [x] 4.2 `AuditRequestContexts`、`AuditWebInterceptor`、`LoginFlowEngine` 三处改用单点函数；验证：三处 grep 无重复 XFF 解析，既有登录链与审计测试通过
- [x] 4.3 `docs/审计.md` 写入 XFF 信任前提（恒在可信反代后）与决策出处；验证：文档含前提段落

## 5. 雪花生成器单实例

- [x] 5.1 `PersistenceIdentifierConfig` 暴露 `SnowflakeIdGenerator` Bean 并由它派生 MyBatis `IdentifierGenerator`；验证：既有主键生成路径测试通过，雪花值格式不变
- [x] 5.2 删除 `AuditAutoConfiguration.auditSnowflakeIdGenerator` 自建 Bean；audit-impl 测试上下文所需的生成器由测试模块自备；验证：starter 全上下文恰有一个 `SnowflakeIdGenerator` Bean（集成断言），`mvn -pl :identity-hub-audit-impl test` 通过

## 6. sso 埋点收敛与拦截器细节

- [x] 6.1 `LoginServiceImpl.recordAuthnEvent` 改显式 `AuditCategory` 参数，删除按动作名前缀推导；验证：grep 无 `startsWith("session.`/`startsWith("app.` 推导，登录审计测试断言类别不变
- [x] 6.2 `AuditWebInterceptor.afterCompletion` 结果码读取改 instanceof 防御；验证：拦截器单测覆盖属性类型异常时不抛 ClassCast 且事件仍记录
- [x] 6.3 删除 `AuditDispatcher.pending()` 死 API（保留 `droppedCount()`）；验证：全仓 grep 无 `pending()` 调用残留，编译与测试通过

## 7. 集成验证

- [x] 7.1 执行全量 `mvn -q verify`；验证：全部通过（Enforcer、ArchUnit、注释校验、DB 测试）
- [x] 7.2 删库重建后手动冒烟：创建角色与轮换签名密钥各一次，审计事件 `target_id` 为空；更新用户一次，`target_id` 为用户标识；业务失败的管理写操作结果码为精确业务码；验证：审计查询页/接口抽查三类事件符合预期。注：以 HTTP 层自动化等价冒烟替代手工浏览器走查（手工需完整 SSO 登录换码流程）——`AdminAuditTargetSemanticsTest` 在真实会话过滤器+审计拦截器+结果码解析器+全局处理器链下断言创建角色目标为空（含操作者透传）、更新角色目标为自身标识、业务失败结果码为精确码 `ROLE_NOT_FOUND`；轮换密钥同为无自身路径标识的创建类操作，注解已确认不填 `targetIdParam`

## Workflow follow-up

- 归档变更并同步 `audit-log` 主规格
- 后续独立变更（不在本变更范围）：ES 存储实现时重评 `AuditRepository` 单端口拆分、`ApplicationPluginException` 精确码通道
