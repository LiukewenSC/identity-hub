# Tasks

## 1. 前置验证与依赖锁定

- [x] 1.1 核实 `co.elastic.clients:elasticsearch-java` 在 Boot 4.1.2 父 pom 下的托管版本与传递依赖，并用 Testcontainers ES 8 冒烟验证官方客户端建连、建索引、写入、搜索可用；验证：`mvn -pl :identity-hub-audit-impl dependency:tree` 输出符合预期且冒烟用例通过，结论回填 design.md 风险项（托管版本不兼容时在 audit-impl pom 显式固定经验证版本）
- [x] 1.2 在固定 MySQL 8 实例上验证 ngram FULLTEXT 的 `MATCH ... AGAINST` 模式选型：用中文短语、英文代码片段、无命中词三类样本的 `detail_json` 对比 natural language 与 boolean 模式；验证：样本结果记录在 design.md 决策 5 中，选定模式能使全部三类样本符合“包含关键词”预期

## 2. 查询契约扩展（detailKeyword）

- [x] 2.1 为 `AuditQuery` 新增 `detailKeyword` 字段、Builder 方法与空白规范化，并为 `AuditErrors` 新增详情关键词非法错误码；验证：`AuditQuery` 构造测试覆盖空值、空白、正常值三种输入
- [x] 2.2 在 `DefaultAuditQueryService` 增加详情关键词共享校验（去空白后至少 2 个 Unicode 码点、上限 128 字符，超限抛新错误码）；验证：`DefaultAuditQueryServiceTest` 新增过短、过长、空白放行用例全过
- [x] 2.3 管理端审计列表接口增加 `detailKeyword` 参数映射并保持只做 HTTP 映射不复制校验；验证：admin-web 审计 Controller 测试覆盖参数透传与非法关键词返回新错误码

## 3. MySQL FULLTEXT 平替

- [x] 3.1 为 `relation/sql/schema.sql` 的 `audit_event` 增加 `detail_json` 的 ngram FULLTEXT 索引；验证：用中央脚本重建测试库后 `SHOW INDEX` 能见该 FULLTEXT 索引且 `MySqlTestSchema` 初始化通过
- [x] 3.2 在 `MybatisAuditRepository.findPage` 增加 `detailKeyword` 非空时的 MATCH 参数绑定分支（模式按 1.2 结论）；验证：`MybatisAuditRepositoryContractTest` 通过且代码中无字符串拼接关键词
- [x] 3.3 在抽象契约测试 `AuditRepositoryContractTest` 增加关键词用例：命中、多条件叠加、无命中返回空集各一例；验证：MySQL 子类运行新增用例全过（用例同时作为 ES 子类的回归基线）

## 4. ES 配置、守卫与启动确保索引

- [x] 4.1 为 `AuditProperties` 增加嵌套 `Elasticsearch` 配置段（uris、username/password、apiKey、超时、索引名默认 `identity-hub-audit-v1`、分片/副本数）与仅 ES 模式生效的跨字段校验（uris 非空、凭据成对、apiKey 优先）；验证：`AuditProperties` 相关校验测试覆盖 mysql 模式缺 ES 配置可启动、elasticsearch 模式缺 uris 拒绝启动
- [x] 4.2 新增 ES 条件装配配置类：手动构建官方客户端 Bean 并在创建仓储前确保索引（不存在按内置 mapping 与分片/副本/`max_result_window` 创建，已存在保留数据），连接或创建失败抛异常拒绝启动；验证：自动配置测试覆盖 ES 模式正常启动、ES 不可达拒绝启动、重复启动不清空既有数据
- [x] 4.3 将 `AuditRepositoryGuard` 改为按模式匹配实现类（MYSQL/ELASTICSEARCH/SLS 三路，SLS 无实现必然拒绝），错误信息列出合法取值且不再含 “only MYSQL is implemented”；验证：`AuditRepositoryGuardTest` 与 `AuditAutoConfigurationTest` 更新后全过，含“elasticsearch 配置 + MySQL 实现拒绝启动”与反向用例

## 5. Elasticsearch 仓储实现

- [x] 5.1 实现 `ElasticsearchAuditRepository.save`：`_id`=事件 ID、create 语义写入、409 冲突按成功处理、受检异常统一包装为运行时异常且日志不含载荷/凭据；验证：契约测试 `saveIsIdempotentByEventId` 在 ES 子类通过
- [x] 5.2 实现 `findPage/findById`：bool 查询翻译全部结构化过滤与 detailKeyword 的 match、`track_total_hits` 精确总数、occurredAt/eventId 倒序排序、按 ID 实时 GET；验证：契约测试结构化过滤、排序分页、详情与缺失返回用例在 ES 子类全过
- [x] 5.3 实现 `purgeBefore`：按 cutoff 的 `delete_by_query` 分批循环（批大小、`maxBatches` 钳制、冲突 proceed），返回实际删除数；验证：契约测试 `purgesOnlyEventsBeforeCutoff` 在 ES 子类通过
- [x] 5.4 新增 Testcontainers ES 8 契约测试子类（Docker 缺失时按现有约定跳过并声明），含搜索近实时所需的显式刷新钩子；验证：具备 Docker 的环境运行该子类全过，无 Docker 环境跳过原因明确可见
- [x] 5.5 扩展 `AuditArchitectureTest`：ES 客户端类型只允许在审计 impl 的持久化/配置包内引用，api 包保持框架自由；验证：ArchUnit 测试全过且故意越界引用会被拦截（以规则定义为准）

## 6. 前端与文档/配置示例

- [x] 6.1 管理端审计页（登录审计与操作日志共用组件）增加详情关键词搜索输入与清空，参数随列表请求传 `detailKeyword`；验证：`npm run build` 成功且构建产物已写入admin 静态目录并核对参数名一致
- [x] 6.2 更新 `docs/审计.md`（仓储模式、ES mapping 与 keyword 语义、清理、启动建索引、深分页窗口与近实时说明、回滚步骤）与 README 依赖归属表新增 elasticsearch-java 登记；验证：文档与 design.md 决策逐条对应、无“v1 只实现 mysql”残留表述
- [x] 6.3 在 starter 的 `application-prod.yml` 增加 `identity-hub.audit.elasticsearch.*` 的 `IDENTITY_HUB_AUDIT_ELASTICSEARCH_*` 环境变量占位（默认模式仍为 mysql，本地 `application.yml` 不变）；验证：以 prod profile 与 ES 配置启动上下文测试通过、缺 ES 配置的 mysql 模式不受影响

## 7. 集成验证

- [x] 7.1 运行审计模块与 admin-web、starter 的定向测试及受影响模块全量测试；验证：`mvn -pl :identity-hub-audit-impl,:identity-hub-admin-web -am test` 与 starter 上下文测试全过（MySQL 契约需固定实例、ES 契约需 Docker，缺失环境逐项声明未覆盖而非默认通过）
- [x] 7.2 全量构建校验；验证：仓库根目录 `mvn -q verify` 通过（含 Enforcer、ArchUnit、Checkstyle），且 `git status` 中前端产物变更仅来自 6.1 的构建

## Workflow follow-up

- 实现完成后更新 `docs/审计.md` 中与本变更相关的状态（如 ES 模式可用、SLS 仍未实现），并为可能新增的缺陷按 `docs/Bug修复跟踪.md` 规则登记（本变更为需求变更，不登记为 Bug）。
- 全部任务完成后按项目 OpenSpec 流程归档本变更（delta 同步回 `openspec/specs/audit-log/spec.md`）。
