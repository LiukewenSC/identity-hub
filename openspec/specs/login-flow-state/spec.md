# login-flow-state Specification

## Purpose

定义宿主登录流程状态在统一缓存中的生命周期与提交语义：login state、浏览器绑定、认证轨迹与登录会话的存储、单键 CAS 提交点、绝对过期、旧轨迹失效与 fail-closed 行为。

## Requirements

### Requirement: 宿主登录流程状态必须存储在统一缓存

系统 SHALL 将登录态、浏览器绑定、认证轨迹与登录会话存储在统一缓存中。关系数据库 MUST NOT 继续保存这些流程状态。每类状态 MUST 设置有效期；缓存丢失或过期时，相关请求 MUST 按无效状态失败并允许重新发起登录，MUST NOT 回退到数据库或进程内副本。

#### Scenario: 开发环境完成登录闭环

- **WHEN** 服务使用 memory provider 启动并完成一次密码或跳转型登录
- **THEN** 登录态、认证轨迹与登录会话 MUST 全部从缓存读写
- **AND** 关系数据库中 MUST NOT 出现这些流程状态记录

#### Scenario: 多实例共享登录流程

- **WHEN** 两个服务实例使用 Redis provider，请求分别落到不同实例
- **THEN** 实例 B MUST 能读取实例 A 创建的登录态、认证轨迹与登录会话
- **AND** 登录流程 MUST 能跨实例继续完成

#### Scenario: 流程状态丢失时 fail-closed

- **WHEN** 登录态、认证轨迹或会话因过期或缓存清空而缺失
- **THEN** 请求 MUST 返回无效状态或重新登录
- **AND** MUST NOT 使用数据库中的旧记录或本地副本继续认证

### Requirement: 登录流程必须以单键 CAS 作为提交点

系统 SHALL 使用单键 CAS 作为认证回调与登录完成的唯一提交点：回调 MUST 以认证轨迹状态 CAS 标记认证成功；finish 与 fetch MUST 以登录态 revision CAS 推进阶段。会话、轨迹、授权码等 MUST 视为可 TTL 清理的派生物；系统 MUST NOT 依赖跨 key 事务保证一致性。

#### Scenario: 并发回调只有一个成功

- **WHEN** 两个并发回调携带同一认证轨迹并尝试标记认证成功
- **THEN** 最多一个回调 MUST 通过轨迹 CAS
- **AND** 另一个 MUST 收到冲突或已处理结果

#### Scenario: 并发 finish 只有一个成功

- **WHEN** 两个请求同时对同一登录态执行 finish
- **THEN** 最多一个请求 MUST 通过登录态 CAS
- **AND** 另一个 MUST 因阶段冲突失败
- **AND** MUST NOT 向客户端下发第二个会话或使其可用

#### Scenario: finish 提交失败不留下可用会话

- **WHEN** 会话已写入缓存但登录态 CAS 失败
- **THEN** 响应 MUST NOT 下发会话 Cookie
- **AND** 残留会话 MUST 只能通过 TTL 清理，MUST NOT 被客户端使用

#### Scenario: 成功后重放被阶段拒绝

- **WHEN** 登录态已推进到下一阶段或已完成，攻击者重放旧请求
- **THEN** 系统 MUST 因阶段不匹配拒绝
- **AND** MUST NOT 重新建立会话或签发协议凭据

#### Scenario: 并发 fetch 只签发一次协议凭据

- **WHEN** 两个请求同时对同一登录态执行 fetch_result
- **THEN** 最多一个请求 MUST 通过登录态 CAS
- **AND** 另一个 MUST 失败，MUST NOT 返回第二份授权码或协议结果
- **AND** 即使内部已生成凭据，也只能成为 TTL 孤儿，MUST NOT 被客户端获得

### Requirement: 旧认证轨迹必须通过 authEpoch 失效

系统 SHALL 在登录态中维护 `authEpoch`。创建认证轨迹时 MUST 记录当时的 epoch；完成认证时 MUST 要求轨迹 epoch 与登录态当前 epoch 一致；undo 或重置认证步骤时 MUST 递增 epoch。epoch 不匹配的轨迹 MUST 被拒绝。

#### Scenario: undo 后旧轨迹不能被复用

- **WHEN** 登录态完成第一步认证后执行 undo，`authEpoch` 从 7 递增到 8
- **THEN** 携带 epoch 7 的旧认证轨迹 MUST 被拒绝
- **AND** MUST NOT 用旧轨迹跳过第一步认证

#### Scenario: undo 后新轨迹可以继续

- **WHEN** undo 后重新发起第一步认证
- **THEN** 新轨迹 MUST 记录当前 epoch
- **AND** 完成认证时 MUST 能通过 epoch 校验

#### Scenario: epoch 缺失或不匹配时拒绝

- **WHEN** 认证轨迹没有 epoch 或 epoch 与当前登录态不一致
- **THEN** 系统 MUST 拒绝该轨迹
- **AND** MUST NOT 推进登录阶段

### Requirement: 登录态与会话必须使用绝对过期时间

系统 SHALL 以绝对过期时间写入登录态、认证轨迹、浏览器绑定与登录会话。普通更新 MUST NOT 延长登录态或认证轨迹的有效期；登录会话只有显式 touch 时 MUST 延长。超过绝对过期时间的状态 MUST 按不存在处理。

#### Scenario: 多次更新不延长登录态

- **WHEN** 登录态在有效期内被多次更新，且未显式修改过期时间
- **THEN** 其绝对过期时间 MUST 保持不变

#### Scenario: 会话显式续期

- **WHEN** 用户活动触发会话 touch
- **THEN** 会话 MUST 写入新的绝对过期时间
- **AND** 未触发 touch 的会话 MUST 按原过期时间失效

#### Scenario: 过期状态不可继续使用

- **WHEN** 登录态、轨迹、绑定或会话已超过绝对过期时间
- **THEN** 读取 MUST 视为不存在
- **AND** 流程 MUST 要求重新发起登录

### Requirement: 登录态必须绑定发起浏览器

系统 SHALL 为每个登录态生成随机绑定令牌，缓存中只保存其哈希，并与登录态使用相同过期时间。后续读取或修改登录态的请求 MUST 校验绑定令牌；缺失、不匹配或过期 MUST 拒绝。登录态完成或删除时 MUST 清理绑定。

#### Scenario: 同一浏览器继续流程

- **WHEN** 请求携带与登录态匹配的绑定 Cookie
- **THEN** 系统 MUST 允许继续读取或修改该登录态

#### Scenario: 其他浏览器不能使用登录态

- **WHEN** 请求携带有效 loginStateId 但缺少绑定 Cookie 或令牌不匹配
- **THEN** 系统 MUST 拒绝
- **AND** MUST NOT 返回或修改登录态

#### Scenario: 绑定过期后拒绝

- **WHEN** 绑定条目已超过绝对过期时间
- **THEN** 系统 MUST 视为绑定不存在
- **AND** MUST NOT 继续登录流程

#### Scenario: 登录完成或删除时清理绑定

- **WHEN** 登录态完成或显式删除
- **THEN** 系统 MUST 删除对应绑定条目或让其随 TTL 失效
- **AND** 后续请求 MUST NOT 复用该绑定

### Requirement: 登录完成必须只在提交成功后下发会话 Cookie

系统 SHALL 在登录态 CAS 成功后才写入会话 Cookie。CAS 失败时 MUST NOT 下发 Cookie。新会话可以在 CAS 前写入缓存，但 CAS 失败 MUST 只留下可 TTL 清理的孤儿，MUST NOT 成为客户端可用的会话。

#### Scenario: CAS 成功后下发 Cookie

- **WHEN** 登录态 CAS 成功推进到完成阶段
- **THEN** 响应 MUST 下发对应会话 Cookie

#### Scenario: CAS 失败不下发 Cookie

- **WHEN** 登录态 CAS 因阶段冲突失败
- **THEN** 响应 MUST NOT 下发会话 Cookie
- **AND** MUST NOT 返回登录完成结果

#### Scenario: 孤儿会话不可使用

- **WHEN** 会话已写入但登录态 CAS 失败
- **THEN** 该会话 MUST 不被任何 Cookie 引用
- **AND** MUST 在 TTL 到期后被清理

### Requirement: 用户会话必须支持批量失效

系统 SHALL 支持按用户 ID（当前为数字 ID）使用户在此前创建的所有会话失效。实现 MUST 使用按用户的撤销时间戳 key，读取会话时比较 `session.userId` 与 `session.createdAt`；MUST NOT 依赖全量扫描或用户→会话索引。撤销时间戳 MUST 覆盖最长会话 TTL；撤销后新创建的会话 MUST 不受影响。撤销时间戳 MUST 在用户状态更新之前写入；撤销写入失败 MUST NOT 继续更新用户状态。用户状态更新失败时，已写入的撤销时间戳 MAY 保留，按保守失效处理。

#### Scenario: 禁用用户后旧会话失效

- **WHEN** 用户被禁用、锁定或归档，系统写入该用户的撤销时间戳
- **THEN** 创建时间早于或等于该时间戳的会话 MUST 按不存在处理
- **AND** 使用这些会话的请求 MUST 被拒绝

#### Scenario: 重新启用后新会话可用

- **WHEN** 用户重新启用并重新登录，创建了新的会话
- **THEN** 新会话的 `createdAt` 晚于撤销时间戳
- **AND** 新会话 MUST 正常可用

#### Scenario: 批量失效不扫描全部会话

- **WHEN** 系统需要失效某个用户的全部会话
- **THEN** 实现 MUST 只写入或读取一个按用户的撤销时间戳 key
- **AND** MUST NOT 扫描 session key 或维护用户→会话索引

#### Scenario: 撤销写入失败不更新用户状态

- **WHEN** 用户禁用、锁定或归档时，撤销时间戳写入失败
- **THEN** 系统 MUST NOT 继续更新用户状态
- **AND** 用户现有会话 MUST 保持原状

#### Scenario: 用户状态更新失败时撤销保留

- **WHEN** 撤销时间戳已写入，但随后的用户状态更新失败
- **THEN** 用户状态 MUST 保持原值
- **AND** 已写入的撤销时间戳 MAY 保留，该用户需要重新登录
- **AND** 系统 MUST NOT 出现“用户已禁用但旧会话仍可用”的窗口
