# audit-log Specification

## Purpose

定义身份认证系统的审计事件记录、异步投递、单存储查询与留存边界，使登录、会话、应用准入和管理操作可被持久化追溯，同时保证审计故障不改变业务流程。

## Requirements

### Requirement: 审计事件必须携带稳定语义字段

系统 SHALL 将每条审计事件表示为包含事件 ID、发生时间、类别、动作、结果、操作者、目标与关联标识的不可变记录。类别 MUST 为 `AUTHN`、`SESSION`、`APP_ACCESS`、`ADMIN_OP` 之一；结果 MUST 为 `SUCCESS`、`FAILURE`、`DENIED` 之一；事件 ID MUST 在发布前生成且全局唯一，并作为持久化主键与消费幂等键。操作者与目标按事件语义可为空，但 MUST 明确区分匿名、用户、管理员与系统。目标非空时 MUST 标识被操作对象本身，MUST NOT 以父级容器标识（如所属权限系统、插件实例）冒充操作对象。

#### Scenario: 登录成功事件

- **WHEN** 用户完成一次登录并建立会话
- **THEN** 系统 MUST 生成一条 `AUTHN` 类别、`SUCCESS` 结果的审计事件
- **AND** 事件 MUST 包含操作者、应用实例、认证源、登录态标识与发生时间
- **AND** MUST NOT 包含密码、验证码、令牌或会话原文

#### Scenario: 登录失败事件

- **WHEN** 一次认证因凭据错误、账号状态或验证码失败而结束
- **THEN** 系统 MUST 生成一条 `AUTHN` 类别、`FAILURE` 结果的事件
- **AND** 事件 MUST 包含认证源、追踪标识、客户端 IP 与稳定错误码
- **AND** MUST NOT 包含用户提交的密码或验证码

#### Scenario: 应用准入拒绝事件

- **WHEN** 已认证用户因应用准入规则被拒绝签发
- **THEN** 系统 MUST 生成一条 `APP_ACCESS` 类别、`DENIED` 结果的审计事件
- **AND** 事件 MUST 包含应用实例、用户标识与稳定错误码

#### Scenario: 管理操作事件

- **WHEN** 管理员完成一次用户、认证源、应用实例、权限授权或签名密钥的写操作
- **THEN** 系统 MUST 生成一条 `ADMIN_OP` 类别的事件
- **AND** 事件 MUST 包含操作者身份、目标类型与目标标识、动作与结果
- **AND** 目标标识 MUST 标识被操作对象本身

#### Scenario: 创建类管理操作的目标标识

- **WHEN** 管理员创建角色、权限系统或签名密钥等对象，请求路径上只有所属容器的标识
- **THEN** 事件 MUST NOT 把父级容器标识填入目标标识
- **AND** 对象在操作时点尚无可用自身标识时目标标识 MAY 为空

### Requirement: 审计记录入口不得阻断或改变业务

`AuditRecorder` SHALL 接受调用方显式构造的审计命令并立即返回；实现 MUST NOT 在请求线程等待消息发布确认、访问存储或回查业务服务。审计通道故障、队列满或载荷处理失败 MUST NOT 改变原业务流程的返回值、异常、事务或登录状态。

#### Scenario: 消息通道不可用

- **WHEN** 审计事件发布因 broker 不可用或确认超时失败
- **THEN** 原登录或管理操作 MUST 按原结果完成
- **AND** 系统 MUST 记录告警并计数
- **AND** MUST NOT 向调用方抛出审计异常

#### Scenario: 本地队列已满

- **WHEN** 审计 handoff 队列达到容量上限
- **THEN** 新事件 MUST 被丢弃并记录告警
- **AND** 调用线程 MUST NOT 阻塞或等待
- **AND** MUST NOT 淘汰已入队事件

### Requirement: 审计事件必须通过统一消息契约异步传递

系统 SHALL 通过统一消息契约的单一主题 `audit.event.v1` 传递审计事件；发布方 MUST 显式提供发生时间、操作者与追踪标识，监听器 MUST NOT 依赖线程上下文。主题结构或载荷不兼容时 MUST 使用新版本主题，不修改既有主题语义。

#### Scenario: 上下文跨线程保留

- **WHEN** 请求线程发布一条带操作者与追踪标识的审计事件
- **THEN** 消费线程上的监听器 MUST 收到相同的发生时间、操作者与追踪标识
- **AND** 监听器 MUST NOT 读取请求作用域或线程本地变量

#### Scenario: 不兼容变更使用新主题

- **WHEN** 审计载荷发生不兼容变更
- **THEN** 系统 MUST 启用新版本主题
- **AND** 旧主题队列 MUST 自然排空，不迁移旧消息

### Requirement: 消费必须幂等且失败按消息语义重试

审计消费者 SHALL 以事件 ID 作为唯一键写入存储；重复投递 MUST 被视为成功且 MUST NOT 产生重复记录或进入死信。存储瞬时故障 MUST 抛出异常以触发消息实现的有界重试；超过上限 MUST 进入该主题死信队列，MUST NOT 无限重投。

#### Scenario: 重复投递不产生重复行

- **WHEN** 同一条审计事件因确认丢失被再次投递
- **THEN** 消费者 MUST 按事件 ID 识别重复
- **AND** 存储中 MUST 只保留一条记录
- **AND** 消费者 MUST 正常返回

#### Scenario: 存储故障进入死信

- **WHEN** 审计存储持续不可用且重试达到上限
- **THEN** 消息 MUST 进入 `audit.event.v1` 的死信队列
- **AND** 消费者 MUST NOT 无限重投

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

审计查询 SHALL 支持时间范围、类别、动作、结果、操作者、目标、应用实例、认证源、登录态、追踪标识、IP 与结果码的结构化过滤，并按发生时间与事件 ID 倒序返回分页结果。登录态与追踪标识的过滤 MUST 按其存储摘要匹配（查询侧对入参做同一摘要），调用方仍以原文传入。查询 SHALL 另支持可选的详情关键词 `detailKeyword`，只作用于详情内容，两个已实现存储模式 MUST 都支持该参数，但允许各存储按自身分词与匹配语义近似实现、不承诺逐条一致；除详情关键词外 MUST NOT 依赖存储专有的全文检索或 SQL 语义。`detailKeyword` 非空时去空白后长度 MUST 至少为 2 个字符，不足时 MUST 明确拒绝而非静默忽略。查询 MUST 返回总数。详情 MUST 按事件 ID 返回单条记录，详情关键词 MUST NOT 改变详情返回内容。

#### Scenario: 按用户与时间过滤

- **WHEN** 管理员按用户标识与时间范围查询登录审计
- **THEN** 结果 MUST 只包含匹配的事件
- **AND** 结果 MUST 按发生时间倒序、事件 ID 倒序排列
- **AND** 响应 MUST 包含匹配总数与分页信息

#### Scenario: 按原文登录态与追踪标识过滤

- **WHEN** 管理员以原始登录态标识或追踪标识精确查询
- **THEN** 结果 MUST 包含标识一致的事件
- **AND** 响应中该标识字段 MUST 为掩码摘要而非原文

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
### Requirement: 审计数据必须限制敏感信息与留存期

审计记录 SHALL 只包含追溯所需的字段；MUST NOT 存储密码、密码哈希、验证码、令牌、会话原文、密钥材料、请求头或请求体。登录态标识与追踪标识 MUST 以单向摘要形式存储，查询与详情视图 MUST 掩码展示，原文 MUST NOT 落库或经接口返回。IP MAY 存原文用于安全取证；User-Agent MUST 截断；详情 MUST 在写入前按统一规则净化并限制大小。审计记录 MUST NOT 提供更新或删除接口；默认留存 180 天，过期数据 MUST 按存储实现清理或由存储生命周期策略清理。

#### Scenario: 详情包含敏感键

- **WHEN** 调用方提交的详情包含密码、令牌、密钥或验证码字段
- **THEN** 这些字段 MUST 在入队前被丢弃
- **AND** 事件其余字段 MUST 正常记录

#### Scenario: 登录态与追踪标识仅以摘要存储

- **WHEN** 审计事件携带登录态标识与追踪标识入库
- **THEN** 存储值 MUST 为摘要且 MUST NOT 等于原文
- **AND** 查询响应中该字段 MUST 掩码展示

#### Scenario: 过期数据清理

- **WHEN** 审计记录超过配置的留存期
- **THEN** 存储实现 MUST 在清理周期内删除或使其不可查询
- **AND** 清理 MUST NOT 影响未过期记录

### Requirement: 死信必须可观测且重放安全

系统 SHALL 对审计主题的死信队列深度进行周期性监控，深度大于零时 MUST 记录包含主题与数量的告警。死信重放 MUST 由具备运维权限的人员在修复根因后执行；由于消费按事件 ID 幂等，重放 MUST NOT 产生重复记录。

#### Scenario: 死信深度告警

- **WHEN** 审计死信队列消息数大于零
- **THEN** 监控 MUST 记录告警
- **AND** MUST NOT 将整个实例健康状态标记为不可用

#### Scenario: 修复后重放

- **WHEN** 运维人员修复存储故障并把死信消息移回审计主题队列
- **THEN** 消费者 MUST 按事件 ID 幂等处理
- **AND** 已写入的事件 MUST NOT 产生重复记录

### Requirement: 审计查询不得改变被审计业务状态

审计查询 SHALL 为只读操作；MUST NOT 修改登录态、会话、账号、应用实例、权限或审计记录本身。查询失败 MUST 返回统一错误响应，MUST NOT 影响其他管理功能。

#### Scenario: 查询失败

- **WHEN** 审计存储查询失败
- **THEN** 接口 MUST 返回统一错误响应
- **AND** MUST NOT 修改任何业务状态或审计记录

### Requirement: 管理操作失败结果码必须集中产生

管理操作的失败事件 MUST 携带稳定结果码，来源集中于审计模块的统一提取点，MUST NOT 依赖各异常处理器逐个回写标记。成功路径 MUST NOT 产生结果码。

#### Scenario: 业务异常失败

- **WHEN** 管理写操作以统一业务异常结束
- **THEN** 审计事件 MUST 为 `FAILURE` 且结果码 MUST 等于该异常的稳定错误码
- **AND** 响应语义 MUST 与改动前一致

#### Scenario: 未被业务异常覆盖的失败

- **WHEN** 管理写操作以状态码不小于 400 的响应或未捕获异常结束
- **THEN** 审计事件 MUST 为 `FAILURE` 且结果码 MUST 为稳定的兜底码
- **AND** 审计提取 MUST NOT 改变异常处理链的既有结果

#### Scenario: 协议异常的已接受降级

- **WHEN** 管理写操作失败原因为应用插件协议异常
- **THEN** 审计事件 MUST 为 `FAILURE`
- **AND** 结果码 MAY 为兜底码而非协议线码，该降级为本变更已接受的取舍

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
