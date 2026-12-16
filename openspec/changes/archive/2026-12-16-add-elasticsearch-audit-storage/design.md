# Design

## Context

审计域已是 api/impl 双模块：`identity-hub-audit-api` 提供中立契约（`AuditQuery`、`AuditEventView`、`AuditQueryService`），`identity-hub-audit-impl` 内 `AuditRepository` 只有 `save/findPage/findById/purgeBefore` 四个方法，当前唯一实现为 `MybatisAuditRepository`，装配在 `AuditPersistenceConfiguration` 中以 `@ConditionalOnProperty(repository=mysql)` 注册，`AuditRepositoryGuard` 硬编码校验“模式为 mysql 且实现为 MybatisAuditRepository”。写入链路为 `AuditRecorder -> MQ audit.event.v1 -> AuditEventListener -> AuditRepository.save`，消费失败抛异常走 MQ 有界重试与死信；查询由 `DefaultAuditQueryService` 统一校验分页边界后委托仓储。目标集群为 ES 8 自建，客户端版本由 Boot 4.1.2 父 pom 管理，需在实现时以依赖树核实其与 ES 8 的兼容性。

## Goals / Non-Goals

**Goals:**

- 在不改变 `AuditRepository` 契约与管理端接口结构（仅新增可选参数）的前提下交付与 MySQL 平替的 ES 实现。
- `detailKeyword` 在 MySQL 与 ES 两模式行为一致（支持、最小长度校验、与其他过滤条件叠加）。
- 沿用现有条件装配 + 守卫模式：同一模块多实现、按模式匹配、失败明确拒绝启动、不静默回退。

**Non-Goals:**

- 不做双写、不做模式间数据迁移、不做 ES 主从复制。
- 不做 Data Stream/ILM 生命周期管理，留存仍由应用定时任务负责。
- 不对 `detailJson` 做动态展开、按字段检索或高亮返回；不做中文 IK 分词器接入。
- 不改 `AuditRecorder`、handoff 队列、MQ 主题与 `audit.event.v1` 载荷。

## Decisions

### 1. ES 实现留在同一 audit-impl 模块、条件装配与 MySQL 对置

新增 `ElasticsearchAuditRepository` 与独立的条件装配配置类（`repository=elasticsearch` 时生效），与现有 `AuditPersistenceConfiguration` 对置；`AuditAutoConfiguration` 增加导入与排序说明，ES 客户端由本模块手动创建 Bean，不依赖自动装配顺序。模块边界与先例一致（cache 的 memory/redis、mq-impl 的 inmemory/rabbitmq、file-impl 的三后端均在同一 impl 模块内）。

备选：新建 `identity-hub-audit-elasticsearch-impl` 独立模块——否决。会把守卫与自动配置拆到两处、增加 starter 装配登记面，与既有先例不一致；ES 客户端随 audit-impl 进入所有部署的类路径但只在 ES 模式建连，MySQL 模式无连接尝试。

### 2. 客户端用官方 Java Client 手动装配，不引入 Spring Data ES

依赖 `co.elastic.clients:elasticsearch-java`，在 ES 条件配置中手动构建 `RestClient` 传输层与 `ElasticsearchClient` Bean。不引入 `spring-boot-starter-data-elasticsearch`，避免其自动装配在 MySQL 模式下被触发与在全进程内注册无关 Bean。

所有 ES 调用异常（包括官方客户端的受检 `IOException`）在仓储实现内统一包装为 `RuntimeException` 后抛出：写入路径由此走既有 MQ 重试/死信语义，查询路径由 `DefaultAuditQueryService` 既有兜底转成统一查询失败错误。包装与日志只记录异常类型与失败阶段，禁止记录请求 URL 中的凭据、文档内容与完整响应体。

### 3. 单索引、文档 ID 即事件 ID、写入用 create 语义保证幂等

索引名默认 `identity-hub-audit-v1`（可配）。文档 `_id` 为事件 ID 字符串，写入用 create 操作（`op_type=create`）：已存在返回的 409 冲突视为成功并正常返回，与 MySQL 实现吞 `DuplicateKeyException` 的语义对齐，保证 MQ 至少一次投递与死信重放不产生重复。

文档字段与 `AuditEventPayload`/`AuditEventView` 一一对应（camelCase）。mapping 约定：

- `eventId` 为 `long`，`occurredAt` 为 epoch 毫秒日期类型，两者均可排序（ES 文档 `_id` 不可排序，排序必须落在文档字段上）。
- 过滤字段（`category`、`action`、`outcome`、`actorType`、`actorId`、`targetType`、`targetId`、`applicationInstanceId`、`authnSourceInstanceId`、`loginStateId`、`traceId`、`ip`、`resultCode`）为 `keyword`，保证精确匹配、不被分词拆碎。
- `detailJson` 本身即全文检索字段：类型为 `text`（standard 分词器），原文同时保存在 `_source` 中供详情还原，不另建重复字段、不展开动态键值，避免 mapping 字段爆炸。
- 不参与任何过滤的字段（`actorName`、`targetName`、`userAgent`、`requestPath`）关闭索引只存不搜（`index=false`），节省索引体积。

备选：把详情展开为动态对象按字段搜索——否决。详情键随调用方变化，长期累积会顶到字段数上限，且超出本期“只搜详情内容”的范围。

### 4. 查询翻译与分页边界对齐既有契约

`findPage` 把 `AuditQuery` 翻译为一个 bool 查询：时间范围转 range（下界含、上界不含，与 MySQL 的 `ge/lt` 一致），集合过滤转 terms，标量过滤转 term（空/空白值不过滤，与 MySQL 的 `hasText` 判断一致），`detailKeyword` 非空时追加对 `detailJson` 字段的 match 查询。排序为 `occurredAt` 倒序、`eventId` 倒序（与 MySQL 的 `orderByDesc(occurredAt, id)` 一致）。分页用 `from=offset`、`size`，并开启精确总数统计（`track_total_hits`）。

深分页边界处理：查询服务允许的最大请求是 `offset<10000` 且 `size<=100`，即 `from+size` 最大可达 10099。应用自建索引时把 `max_result_window` 设为 10000+100，避免 ES 默认窗口与服务层契约冲突；运维预建的索引若保留默认窗口，边界页会落入既有查询失败兜底（明确报错而非静默错误结果），此限制写入运维文档说明。

`findById` 用按 ID 的实时 GET：ES 按文档 ID 读取是实时的，不受搜索近实时刷新影响，与契约测试“刚写入即可读详情”的断言兼容。列表搜索则受默认 1 秒刷新间隔影响：生产写入不强制 `refresh=wait_for`（逐条消费时会把吞吐压到刷新周期粒度），改为在契约测试的 ES 子类中提供显式刷新钩子供断言前调用；管理端查询慢 1 秒级对审计场景可接受，此取舍写入文档。

### 5. MySQL 详情关键词用 ngram FULLTEXT，与 ES 语义分工明确

`relation/sql/schema.sql` 为 `audit_event` 增加 `FULLTEXT KEY` 于 `detail_json`、`WITH PARSER ngram`。MySQL 实现在 `detailKeyword` 非空时向 `LambdaQueryWrapper` 追加 `MATCH(detail_json) AGAINST(... IN BOOLEAN MODE)` 参数绑定条件（参数绑定防注入，不拼字符串）。**模式选型已实证（2026-12-16，本机 MySQL 8）**：NATURAL LANGUAGE 模式按 bigram 的 OR 命中计算相关性，查询 `expired` 会因片段命中所有文档共有的 JSON 键名而全量误报（契约样本 3/3 命中）；BOOLEAN 模式短语查询（关键词加引号、内部引号/反斜杠转义）要求片段连续出现，英文 token、中文短语、含引号片段与无命中词四类样本均符合“包含子串”预期，故锁定 BOOLEAN 短语模式，契约测试已固化这四类用例。

两模式的已知语义差异一期接受并写进 spec 与文档：ES 按 standard 分词器对英文单词分词、中文按字/词元效果有限；MySQL ngram 默认 token 长度 2，单字关键词在 MySQL 侧本就无法命中——因此统一在查询服务层做最小长度校验（见决策 6），把这种差异前移到明确的校验错误上，而不是静默空结果。

### 6. detailKeyword 校验落在共享查询服务，两模式行为一致

`AuditQuery` 新增 `detailKeyword` 可选字段与 Builder 方法，普通 record 规范化（去首尾空白，空转空）。`DefaultAuditQueryService` 在分页校验同级增加详情校验：非空且字符数（按 Unicode 码点计）少于 2 时抛新的稳定错误码（在 `audit-api` 的 `AuditErrors` 中集中新增，与现有分页错误码同风格）；同时设上限（如 128 字符，超出同样拒绝），防止超长关键词放大查询成本。校验通过后原样下传仓储，MySQL 与 ES 实现各自按决策 4/5 翻译。管理端 Controller 只做参数映射，不复制校验逻辑。

HTTP 参数名与查询字段同名 `detailKeyword`，加入管理端列表接口参数表；前端在筛选区增加搜索输入框并随列表请求一并传参，清空即不传。

### 7. 留存清理在 ES 用 delete_by_query 分批，契约不拆分

`purgeBefore(cutoff, batchSize, maxBatches)` 在 ES 实现中循环执行 `delete_by_query`：范围为 `occurredAt < cutoff`，每轮限制最大删除文档数与批大小对齐，冲突策略用 proceed（并发写入下容忍版本冲突继续删），每轮把删除数累加，删除数小于批大小时停止；总轮数不超过 `maxBatches`，返回实际删除总数。`AuditRetentionCleaner`、cron 与留存配置两模式完全一致，契约测试 `purgesOnlyEventsBeforeCutoff` 两实现共用、不需要为 ES 拆分豁免。

备选：Data Stream + ILM——否决（一期）。会使 `purgeBefore` 在 ES 模式变成空操作，破坏仓储契约直觉与多实例下清理任务的既有模型，且需要应用管理 ILM 策略；作为后续独立变更评估。

### 8. 启动时确保索引，失败即拒绝启动

ES 条件配置的仓储 Bean 创建过程内先确保索引：先判存，不存在则按内置 mapping 与配置的分片数/副本数/`max_result_window` 创建，已存在则不动（不改 mapping、不清空数据）。连接不可达、创建失败或配置非法时抛 `IllegalStateException` 拒绝启动，与守卫“不静默回退”的风格一致；启动失败不留半成品 Bean。注意应用启动不执行 ES 之外的自动建表逻辑，索引属于 ES 模式的运行期前置条件，与 MySQL 表由初始化脚本预建的既有约定并存，因为 ES 模式下无中央 SQL 入口可放此事。

### 9. 配置形状：嵌套 Elasticsearch 段，模式相关校验只在 ES 模式生效

`AuditProperties` 增加嵌套 `Elasticsearch` 段（`uris` 列表、用户名、密码、API Key、二选一且 API Key 优先、连接与读取超时、索引名默认 `identity-hub-audit-v1`、主分片数默认 1、副本数默认 1），数值字段保留与现有 `Dispatch`/`Retention` 段一致的 `@Min/@Max` 界限。跨字段校验放在 `AuditProperties` 上：仅当 `repository=elasticsearch` 时要求 `uris` 非空且凭据成对完整；MySQL 模式下 ES 段全部缺失也不影响启动。凭据只经配置/环境变量注入，配置类与日志中不输出其值。

`AuditRepositoryGuard` 改为按模式匹配实现类（switch：MYSQL→Mybatis 实现、ELASTICSEARCH→ES 实现、SLS→无实现必然失败），错误信息列出合法取值且不再含“only MYSQL is implemented”。

ArchUnit 约束同步：ES 客户端类型只能在审计 impl 的持久化/配置包内引用（与现有 Entity/Mapper 归属规则同风格扩展），`audit-api` 保持 Spring/ES 框架自由。

## Risks / Trade-offs

- [Boot 托管的 elasticsearch-java 版本与 ES 8 集群兼容性] → 已核实托管版本为 9.4.8（面向 ES 9）；目标为 ES 8，故在 audit-impl pom 显式固定 8.19.26，依赖树确认无冲突传递（rest-client 8.19.18），并通过本机 ES 8.19.2 的完整契约测试实证（2026-12-16）。传输层 JSON 映射选用客户端的 Jackson3JsonpMapper 与项目统一的 Jackson 3，不引入 Jackson 2 databind；另实证 create 冲突在传输层可能以 ResponseException（409）抛出而非类型化异常，实现层两种形态都按幂等成功处理。README 依赖归属中说明。
- [MySQL MATCH 模式选型影响中文/代码片段命中] → 已实证选定 BOOLEAN 短语模式（NATURAL 模式 bigram OR 误报全命中已复现并排除），契约测试覆盖中文短语、英文 token、含引号片段与无命中四类，结论见决策 5。
- [ES 搜索近实时导致“刚写入搜不到”] → `findById` 走实时 GET，列表查询接受秒级延迟并在文档说明；契约测试用显式刷新钩子，不为测试把生产写入改成逐条 wait_for。
- [运维预建索引的 max_result_window 默认值与深分页边界冲突] → 应用自建索引时写入放宽后的窗口值；文档提示预建索引需对齐该设置，边界页失败时走既有明确报错而非错误结果。
- [delete_by_query 大批量删除引发段合并压力] → 沿用现有批大小/最大批数配置钳制单轮规模，冲突策略 proceed；若后续存量规模证明不可行，再以 ILM 变更替换本节决策。
- [MySQL ngram token size 为服务端只读变量，依赖部署方 MySQL 配置] → 以默认 2 为契约前提（keyword 最小 2 字符）并在文档注明；若部署方改大该值，单字与二字查询行为由统一最小长度校验兜底，不产生静默错误结果。
- [两模式分词语义不一致导致切换模式后同一关键词结果不同] → spec 已定义为近似匹配允许不一致；文档中列出典型差异（英文整词 vs 子串片段、中文词元），管理端不做模式感知提示。

## Migration Plan

1. 先在目标 MySQL 执行加 FULLTEXT 索引所需的 schema 更新（本项目无自动迁移，按既有删库重建约定执行，开发阶段数据不保留）；代码与 schema 同版本发布。
2. 发布新版本（默认仍是 `repository=mysql`），先验证 MySQL 模式下 `detailKeyword` 与加索引后的回归。
3. 部署方预备 ES 8 集群与账号/网络后，在生产配置将 `identity-hub.audit.repository` 切为 `elasticsearch` 并注入 `IDENTITY_HUB_AUDIT_ELASTICSEARCH_*` 环境变量，重启应用；启动日志应能证明索引已就绪，管理端审计查询返回 ES 数据（空库时列表为空属预期）。
4. 回滚：把 `repository` 切回 `mysql` 并重启即可（MySQL 表与新数据完整保留）；ES 期间写入的事件留在 ES 中不可见，作为已接受的数据分叉，不提供回迁工具。代码回滚需同时回退 schema（删 FULLTEXT 索引）与重新构建前端产物。

## Open Questions

- 目标 ES 8 集群的安全形态（是否启用 TLS、证书由谁签发、账号权限范围）决定 Transport 的 SSL 配置细节；不影响本设计的接口与任务拆分，落地前由运维确认后填入配置示例。
- 客户端托管版本与 ES 8 的实证兼容结果、MySQL MATCH 模式的样本验证结论，均为实现阶段第一步的验证项，结论回填本文档决策 5 与风险项，不改变 spec。
