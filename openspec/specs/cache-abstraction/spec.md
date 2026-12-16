# cache-abstraction Specification

## Purpose

定义宿主统一缓存抽象：通过配置选择 memory 或 Redis、统一 key 命名空间、绝对 TTL、单键原子操作与 fail-closed 约束，使流程状态从业务数据库中分离并支持多实例共享。

## Requirements

### Requirement: 缓存实现必须通过统一 SPI 选择且生产环境必须使用 Redis

系统 SHALL 提供统一的缓存访问接口，并通过配置文件 `identity-hub.cache.provider` 选择 `memory` 或 `redis` 实现。`memory` 仅允许用于开发、测试或单实例运行；生产环境 MUST 使用 `redis`，否则 MUST 拒绝启动。非法或缺失的 provider 配置 MUST 导致启动失败，MUST NOT 静默回退。

#### Scenario: 开发环境使用内存缓存

- **WHEN** `identity-hub.cache.provider=memory` 且服务以本地或测试 profile 启动
- **THEN** 系统 MUST 使用进程内缓存
- **AND** MUST NOT 要求 Redis 连接

#### Scenario: 生产环境使用 Redis

- **WHEN** `identity-hub.cache.provider=redis` 且 Redis 可用
- **THEN** 系统 MUST 使用 Redis 共享缓存
- **AND** 多个实例 MUST 能读取彼此写入的流程状态

#### Scenario: 生产环境禁止内存缓存

- **WHEN** 生产 profile 下配置 `identity-hub.cache.provider=memory`
- **THEN** 系统 MUST 拒绝启动
- **AND** 错误信息 MUST 说明生产环境必须使用 Redis

#### Scenario: 非法配置启动失败

- **WHEN** provider 值不是 `memory` 或 `redis`，或配置缺失
- **THEN** 系统 MUST 拒绝启动
- **AND** MUST NOT 回退到任意默认实现

### Requirement: 缓存 key 必须使用统一命名空间、租户与版本

系统 SHALL 按 `ih:<domain>:<component>:<tenant>:<version>:<businessKey>` 组织缓存 key。根前缀 MUST 可配置；租户缺省为 `0`；版本 MUST 按缓存空间独立管理；businessKey MUST 限制为安全字符集，允许由 component 定义的 `:` 子段，但 MUST NOT 以 `:` 开头、包含空段或控制字符，也 MUST NOT 超过长度上限。bearer secret 与 PII MUST 先哈希或 HMAC 再进入 key。插件 MUST 只能通过宿主绑定的 scoped cache 访问自己的命名空间，MUST NOT 通过 businessKey 改变命名空间前缀。

#### Scenario: 插件只能访问自己的命名空间

- **WHEN** 认证源插件或应用插件通过宿主提供的 scoped cache 读写状态
- **THEN** 实际 key MUST 包含该插件的 `domain/pluginId`
- **AND** 插件 MUST NOT 能覆盖其他插件或宿主的 key

#### Scenario: 敏感标识不以明文进入 key

- **WHEN** 缓存授权码、access token、OIDC/SAML state、session id 或手机号/邮箱
- **THEN** key 中的业务段 MUST 使用哈希或 HMAC 结果
- **AND** 原始值 MUST NOT 出现在 key 中

#### Scenario: 版本升级隔离旧条目

- **WHEN** 某个缓存空间的版本从 `v1` 升到 `v2`
- **THEN** 新代码 MUST 只读取 `v2` 条目
- **AND** 旧 `v1` 条目 MUST 在 TTL 到期后自然消失，无需扫描删除

#### Scenario: 非法业务 key 被拒绝

- **WHEN** 业务 key 以 `:` 开头、包含空段、控制字符或超出长度限制
- **THEN** 缓存操作 MUST 拒绝该 key
- **AND** MUST NOT 通过拼接把该 key 写出自己的命名空间

### Requirement: 缓存条目必须使用绝对过期时间且不得因容量淘汰

系统 SHALL 在写入缓存时指定绝对过期时间。更新已有条目 MUST NOT 自动延长其过期时间，除非调用方显式指定新的过期时间。缓存实现 MUST NOT 因容量压力淘汰流程状态；条目只能因 TTL 到期或显式删除而消失。

#### Scenario: 更新不延长登录态有效期

- **WHEN** 登录流程多次更新同一个 login state，且未显式修改过期时间
- **THEN** 该条目的绝对过期时间 MUST 保持不变

#### Scenario: 会话续期必须显式指定新过期时间

- **WHEN** 会话因用户活动需要滑动续期
- **THEN** 调用方 MUST 显式写入新的绝对过期时间
- **AND** 未调用续期的会话 MUST 按原过期时间失效

#### Scenario: 过期条目不可见

- **WHEN** 当前时间超过缓存条目的绝对过期时间
- **THEN** 读取 MUST 视为不存在
- **AND** 后续写入 MUST 按新条目处理

#### Scenario: 容量压力不得淘汰流程状态

- **WHEN** 缓存存储接近容量上限
- **THEN** 系统 MUST 继续保留未过期且未显式删除的流程状态
- **AND** MUST NOT 使用 LRU 或其他容量淘汰策略移除流程状态

### Requirement: 缓存实现必须提供值隔离和容量保护

系统 SHALL 在读写缓存时进行序列化/反序列化或等价复制，调用方修改读取到的对象 MUST NOT 影响缓存中的值。Memory 实现 MUST NOT 直接返回共享对象引用。Memory 实现 MUST 配置安全容量上限；达到上限时 MUST 拒绝新写入并告警，MUST NOT 淘汰已有流程状态。Redis 达到 `maxmemory` 时 MUST 按 fail-closed 失败。

#### Scenario: 修改读取值不影响缓存

- **WHEN** 调用方读取一个可变对象并修改其字段
- **THEN** 再次读取同一 key MUST 返回修改前的值
- **AND** 缓存中的值 MUST NOT 被调用方引用直接修改

#### Scenario: 两个读取者互不影响

- **WHEN** 两个请求同时读取同一个 login state 或 session
- **THEN** 各自获得独立的值副本
- **AND** 一个请求对返回值的修改 MUST NOT 影响另一个请求

#### Scenario: Memory 达到上限拒绝写入

- **WHEN** `InMemoryCache` 达到配置的最大条目数
- **THEN** 新写入 MUST 失败并返回明确错误
- **AND** MUST 记录告警
- **AND** MUST NOT 淘汰任何未过期条目

#### Scenario: Redis 写满 fail-closed

- **WHEN** Redis 达到 `maxmemory` 且策略为 `noeviction`
- **THEN** 写入 MUST 失败并中止当前流程
- **AND** MUST NOT 静默淘汰流程状态或回退到 memory

### Requirement: 缓存必须提供单键原子操作

系统 SHALL 提供 `getAndDelete`、`putIfAbsent`、`increment` 与基于 revision 的条件替换（CAS）。这些操作 MUST 在单个 key 上原子执行；MUST NOT 承诺跨 key 事务。CAS 冲突 MUST 返回失败而不是覆盖；`getAndDelete` MUST 最多返回一次值。

#### Scenario: 并发一次性消费只有一个成功

- **WHEN** 多个请求同时对同一个授权码或协议上下文执行 `getAndDelete`
- **THEN** 最多一个请求 MUST 获得值
- **AND** 其他请求 MUST 视为不存在

#### Scenario: 并发 CAS 只有一个赢家

- **WHEN** 多个请求携带相同 revision 对同一个 login state 或 trace 执行条件替换
- **THEN** 最多一个请求 MUST 成功
- **AND** 其余请求 MUST 收到冲突失败

#### Scenario: 计数器精确累加

- **WHEN** 多个请求并发对同一个限流或尝试次数 key 执行 `increment`
- **THEN** 最终值 MUST 等于所有增量之和
- **AND** 首次写入 MUST 设置调用方指定的过期时间

#### Scenario: 不存在时才写入

- **WHEN** 多个请求同时执行 `putIfAbsent`
- **THEN** 只有第一个请求 MUST 成功
- **AND** 后续请求 MUST 返回未写入

#### Scenario: 不承诺跨 key 事务

- **WHEN** 一次业务操作写入多个缓存 key 后失败
- **THEN** 系统 MUST NOT 依赖缓存回滚已写入的 key
- **AND** 调用方 MUST 通过单键 CAS、TTL 与幂等设计处理残留状态

### Requirement: 缓存故障必须 fail-closed 且不得静默降级

缓存不可用或操作失败时，系统 MUST 返回失败并中止当前流程；MUST NOT 回退到进程内缓存或数据库。错误响应与日志 MUST NOT 包含缓存值、token、授权码、state 或其他敏感材料。生产启动时 MUST 校验 Redis 可用性，或通过健康检查将实例标记为不可用。

#### Scenario: Redis 不可用时登录失败

- **WHEN** 生产环境 Redis 不可用
- **THEN** 依赖缓存的登录流程 MUST 返回可理解的失败
- **AND** MUST NOT 使用进程内缓存继续处理

#### Scenario: 不静默回退

- **WHEN** Redis 操作超时或连接失败
- **THEN** 系统 MUST 明确失败
- **AND** MUST NOT 切换到 memory 实现或读取数据库中的旧状态

#### Scenario: 错误信息不泄露缓存内容

- **WHEN** 缓存操作因任意原因失败
- **THEN** 响应体与日志 MUST NOT 包含缓存值、token、授权码、state、nonce 或完整 key 中的敏感段

#### Scenario: 生产健康检查

- **WHEN** 生产实例无法连接 Redis
- **THEN** 健康检查 MUST 报告不健康
- **AND** 编排系统 MUST 能据此停止向该实例转发流量

### Requirement: 缓存实现必须通过同一套契约测试

`memory` 与 `redis` 实现 MUST 通过同一套契约测试，覆盖 TTL、`getAndDelete`、`putIfAbsent`、`increment`、revision CAS 与并发行为。Redis 契约测试 MUST 使用真实 Redis 实例（Testcontainers 或等价的隔离环境），MUST NOT 仅使用 mock 替代。

#### Scenario: 两种实现通过同一套契约

- **WHEN** 运行缓存契约测试套件
- **THEN** `InMemoryCache` 与 `RedisCache` MUST 全部通过
- **AND** 两者在 TTL、原子操作和并发语义上的结果 MUST 一致

#### Scenario: Redis 测试使用真实实例

- **WHEN** 执行 Redis 契约测试
- **THEN** 测试 MUST 连接隔离的真实 Redis 实例
- **AND** MUST NOT 用内存 map 或 mock 替代 Redis 的原子操作与 TTL 行为

#### Scenario: 并发契约可重复

- **WHEN** 并发执行 `getAndDelete`、CAS、`putIfAbsent` 与 `increment` 测试
- **THEN** 结果 MUST 满足单键原子性
- **AND** 测试 MUST 能稳定重复通过

### Requirement: 缓存损坏值的读取不得无条件删除条目

读取到无法解码的缓存值时，实现 MUST NOT 无条件删除该 key。实现只能二选一：立即以失败关闭向上抛出缓存异常，或仅当 key 的当前值仍是本次读到的损坏原值时才精确删除。并发下另一写入方刚写入的新值 MUST NOT 被读方删除。

#### Scenario: 损坏值失败关闭且不删 key

- **WHEN** 某权威条目（如会话、登录态）的值无法解码（内容损坏或类型变更）
- **THEN** 读取 MUST 以失败关闭方式报错（或返回未命中），且 MUST NOT 无条件删除该 key

#### Scenario: 并发新写入的值不被误删

- **WHEN** 一方读到损坏旧值期间，另一方已把该 key 覆盖为合法新值
- **THEN** 先读方的损坏处理 MUST NOT 删除该合法新值，后续读取 MUST 能得到新值
