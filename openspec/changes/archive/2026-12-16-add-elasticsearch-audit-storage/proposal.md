# Proposal

## Why

审计存储目前只有 MySQL 实现，`elasticsearch` 模式仅在契约与枚举中预留，装配守卫直接拒绝启动；同时管理端只能按结构化字段精确过滤，无法按审计详情内容检索。需要在保留单存储互斥与存储中立契约的前提下，补上 ES 8 替代实现，并为详情检索提供双模式一致的关键词能力。

## What Changes

- 新增 Elasticsearch 审计仓储实现（官方 Java Client），通过 `identity-hub.audit.repository=elasticsearch` 条件装配，与 MySQL 实现互斥、禁止双写、禁止静默回退；守卫从“仅 MYSQL”改为按配置模式匹配对应实现类。
- ES 模式使用单索引：事件 ID 作为文档 ID 与幂等键写入，启动时确保索引存在并按内置 mapping 建索引，ES 不可达时拒绝启动；留存清理仍由应用定时任务驱动，用 `delete_by_query` 分批删除过期事件，`purgeBefore` 契约与清理调度不变。
- `AuditQuery` 与管理端查询接口新增可选 `detailKeyword` 参数，只检索净化后的详情内容：ES 模式用 `match` 查询详情文本字段，MySQL 模式用 ngram FULLTEXT 索引匹配 `detail_json`；两模式统一要求至少 2 个字符，不足时显式校验拒绝，不静默返回无结果或未过滤结果。该参数引入存储相关的分词/匹配语义差异，契约只承诺“详情包含关键词”的近似匹配，不承诺两模式结果逐条一致。
- 新增嵌套 ES 配置（连接地址、认证、超时、索引名与分片/副本数），校验只在 ES 模式生效；生产配置通过环境变量注入连接与凭据。
- 管理端审计页面新增详情关键词搜索框，前端构建产物按现有流程重新生成并入库。
- 模式切换不迁移历史数据：MySQL 与 ES 各自保存启用期间写入的事件，切换模式后旧存储中的事件不可见（沿用单存储互斥的既有语义）。
- 同步更新审计文档、README 依赖归属与生产配置示例；契约测试增加关键词用例，MySQL 与 ES 两个实现共用同一套断言，ES 侧用 Testcontainers 验证。

## Capabilities

### New Capabilities
- 无。本变更不引入新的持久能力，行为仍归属既有审计能力。

### Modified Capabilities
- `audit-log`: 单存储选择需求由“elasticsearch 预留未实现”改为“elasticsearch 已实现并可装配”；结构化查询需求放宽为允许详情关键词检索并定义双模式语义与长度校验；新增 ES 启动时确保索引与拒绝启动的行为要求。

## Impact

- 代码：`host/identity-hub-audit-impl`（新增 ES 仓储与条件装配、守卫与配置扩展、MySQL FULLTEXT 查询分支）、`host/identity-hub-audit-api`（`AuditQuery` 新增字段）、`apps/identity-hub-admin-web`（查询参数映射与错误处理）、`frontend/admin`（审计页搜索框）与三端构建产物中 admin 的静态资源。
- 数据：`relation/sql/schema.sql` 为 `audit_event.detail_json` 增加 ngram FULLTEXT 索引（项目无自动迁移，按既有删库重建方式生效）。
- 依赖：`identity-hub-audit-impl` 新增 `co.elastic.clients:elasticsearch-java`（版本由 Spring Boot 4.1.2 父 pom 管理，落地时核实其依赖树与 ES 8 兼容性），不引入 Spring Data Elasticsearch；同步登记到 README 依赖归属表。
- 配置：`identity-hub.audit.elasticsearch.*`（uris、认证、超时、索引名、分片/副本数）与 `IDENTITY_HUB_AUDIT_ELASTICSEARCH_*` 环境变量；`application-prod.yml` 增加对应占位，默认模式仍为 `mysql`，本地配置不变。
- 测试：抽象契约测试增加 `detailKeyword` 用例（两实现子类共用）；ES 子类用 Testcontainers ElasticsearchContainer，无 Docker 时按现有约定跳过（跳过不等于通过）。
