# Spec Delta

## MODIFIED Requirements

### Requirement: 同一时刻只能启用一个审计存储实现

系统 SHALL 通过配置选择 `mysql`、`elasticsearch` 或 `sls` 中的唯一审计存储实现，其中 `mysql` 与 `elasticsearch` MUST 已实现落地；配置缺失、取值非法、对应实现未装配或所选模式尚未实现落地时 MUST 拒绝启动。运行期 MUST NOT 回退到其他实现，MUST NOT 同时写入多个存储。装配守卫 MUST 按配置模式校验已装配实现与所选模式一致，仅存在任意实现不构成匹配。切换模式 MUST NOT 自动迁移原存储中的历史事件，切换后的查询 MUST 只返回当前模式存储中的事件。

#### Scenario: 非法或缺失配置拒绝启动

- **WHEN** 审计存储配置缺失或不在允许取值内
- **THEN** 应用 MUST 拒绝启动
- **AND** 错误信息 MUST 指出合法取值

#### Scenario: 不并行双写

- **WHEN** 系统以 MySQL 实现启动
- **THEN** MUST 只写入 MySQL
- **AND** MUST NOT 同时向 ES 或 SLS 写入

#### Scenario: ES 模式只写 ES

- **WHEN** 系统以 Elasticsearch 实现启动
- **THEN** MUST 只写入 Elasticsearch
- **AND** MUST NOT 同时向 MySQL 或 SLS 写入

#### Scenario: 配置模式与实现不匹配拒绝启动

- **WHEN** 配置选择尚未实现落地存储模式（如 `sls`），或已装配实现与所选模式不一致，而上下文中存在其他模式的实现
- **THEN** 应用 MUST 拒绝启动
- **AND** MUST NOT 以其他模式的实现静默替代

#### Scenario: 切换模式不迁移历史事件

- **WHEN** 系统从 MySQL 模式切换为 Elasticsearch 模式后启动并查询切换前的事件
- **THEN** 查询结果 MUST NOT 包含 MySQL 存储中的历史事件
- **AND** 系统 MUST NOT 在切换时自动回填历史事件到 Elasticsearch

### Requirement: 查询接口必须使用中立的结构化过滤

审计查询 SHALL 支持时间范围、类别、动作、结果、操作者、目标、应用实例、认证源、登录态、追踪标识、IP 与结果码的结构化过滤，并按发生时间与事件 ID 倒序返回分页结果。查询 SHALL 另支持可选的详情关键词 `detailKeyword`，只作用于详情内容，两个已实现存储模式 MUST 都支持该参数，但允许各存储按自身分词与匹配语义近似实现、不承诺逐条一致，除详情关键词外 MUST NOT 依赖存储专有的全文检索或 SQL 语义。`detailKeyword` 非空时去空白后长度 MUST 至少为 2 个字符，不足时 MUST 明确拒绝而非静默忽略。查询 MUST 返回总数。详情 MUST 按事件 ID 返回单条记录，详情关键词 MUST NOT 改变详情返回内容。

#### Scenario: 按用户与时间过滤

- **WHEN** 管理员按用户标识与时间范围查询登录审计
- **THEN** 结果 MUST 只包含匹配的事件
- **AND** 结果 MUST 按发生时间倒序、事件 ID 倒序排列
- **AND** 响应 MUST 包含匹配总数与分页信息

#### Scenario: 按详情关键词查询

- **WHEN** 管理员传入非空且至少 2 个字符的 `detailKeyword` 并可叠加任意结构化过滤
- **THEN** 结果 MUST 只包含详情命中该关键词的事件与全部结构化过滤条件同时匹配的事件
- **AND** 命中判定 MUST 按当前存储模式的分词与匹配语义执行，允许与另一模式在边界用例上不一致
- **AND** 响应 MUST 包含匹配总数与分页信息

#### Scenario: 详情关键词过短拒绝

- **WHEN** 管理员传入的 `detailKeyword` 去空白后少于 2 个字符
- **THEN** 系统 MUST 明确拒绝该查询并返回校验错误
- **AND** MUST NOT 静默忽略该参数返回未过滤结果
- **AND** MUST NOT 静默返回必然为空的结果冒充无匹配

#### Scenario: 超出深分页上限

- **WHEN** 请求的页码超出系统允许的深分页上限
- **THEN** 系统 MUST 明确拒绝
- **AND** MUST NOT 静默截断或回退到第一页

## ADDED Requirements

### Requirement: Elasticsearch 索引必须在启动时就绪

Elasticsearch 模式下，系统 SHALL 在启动完成前确保审计索引存在：索引缺失时 MUST 按应用内置 mapping 与配置的分片/副本参数创建，索引已存在时 MUST 保留既有数据。Elasticsearch 不可达或索引确保失败时，应用 MUST 拒绝启动而不得以其他存储模式替代。索引名称、分片数、副本数与连接参数 SHALL 可通过配置调整，凭据 MUST 只经配置或环境变量注入且不得出现在日志与错误信息中。

#### Scenario: 首次启用 ES 自动建索引

- **WHEN** 系统首次以 Elasticsearch 模式对空集群启动且审计索引不存在
- **THEN** 系统 MUST 按内置 mapping 创建审计索引并正常提供审计写入与查询
- **AND** 后续事件 MUST 写入该索引

#### Scenario: 索引已存在保留数据

- **WHEN** 系统以 Elasticsearch 模式重启且审计索引已存在并含既有事件
- **THEN** 系统 MUST 保留既有事件不清空
- **AND** 既有事件 MUST 仍可按事件 ID 查询与结构化过滤查询

#### Scenario: ES 不可达拒绝启动

- **WHEN** 系统以 Elasticsearch 模式启动但 Elasticsearch 集群不可达或索引确保操作失败
- **THEN** 应用 MUST 拒绝启动并给出可诊断的错误
- **AND** MUST NOT 改用 MySQL 或其他存储继续运行
- **AND** 错误信息 MUST NOT 包含连接凭据
