# Spec Delta

## REMOVED Requirements

### Requirement: OIDC 协议上下文必须绑定认证轨迹且一次性使用

**Reason**: 协议上下文统一迁入缓存后，不再与宿主轨迹回填共享数据库事务；一次性与重放保护改由缓存 TTL 和宿主认证轨迹 CAS 承担。

**Migration**: OIDC 插件通过 `PluginBootstrap.cacheFor(pluginId, version)` 保存 state、nonce 与 code_verifier，设置与轨迹对齐的 TTL；成功回调后删除上下文作为 best effort；宿主轨迹 CAS 失败时残留上下文由 TTL 清理，用户重新发起认证。

## ADDED Requirements

### Requirement: OIDC 协议上下文必须绑定认证轨迹并通过缓存一次性使用

系统 SHALL 将 `state`、`nonce` 和 code_verifier 与对应认证轨迹绑定，MUST 设置有效期，MUST 保证同一 state 只能成功完成一次回调，且 MUST 将 state 绑定到发起认证的浏览器。协议上下文 MUST 由 OIDC 插件的 scoped cache 管理，宿主 MUST NOT 解释其内容。回调的轨迹解析阶段 MUST 只读取上下文，MUST NOT 消费。成功回调删除上下文 MUST 为 best effort；重放保护 MUST 以宿主认证轨迹状态为准，MUST NOT 依赖上下文删除与轨迹回填处于同一数据库事务。

#### Scenario: 发起认证时写入缓存上下文

- **WHEN** OIDC 插件为一次认证生成 state、nonce 与 code_verifier
- **THEN** 上下文 MUST 写入该插件的 scoped cache
- **AND** MUST 设置与认证轨迹对齐的绝对过期时间
- **AND** MUST NOT 在宿主数据源上创建私有上下文表

#### Scenario: 首次回调成功消费协议上下文

- **WHEN** OIDC 回调通过全部校验并完成认证轨迹 CAS
- **THEN** 系统 MUST 删除或标记该 state 对应的协议上下文
- **AND** 后续重放 MUST 被认证轨迹状态或上下文不存在拒绝

#### Scenario: 上下文删除失败不破坏重放保护

- **WHEN** 认证轨迹 CAS 已成功，但协议上下文删除因缓存故障失败
- **THEN** 后续重放 MUST 仍被已认证的轨迹状态拒绝
- **AND** 残留上下文 MUST 在 TTL 到期后清理

#### Scenario: 回调来自不同浏览器

- **WHEN** OIDC 回调携带的 state 与发起认证的浏览器绑定值不一致
- **THEN** 系统 MUST 拒绝认证，MUST NOT 回填成功身份，MUST NOT 建立会话

#### Scenario: 协议上下文过期

- **WHEN** 回调到达时 state 对应的认证轨迹或协议上下文已过期
- **THEN** 系统 MUST 拒绝认证，MUST NOT 建立登录会话

#### Scenario: 解析阶段保留上下文

- **WHEN** 插件在轨迹解析阶段成功用 state 定位到协议上下文
- **THEN** 该上下文 MUST 仍可被后续协议求值阶段读取
- **AND** 解析阶段 MUST NOT 删除或标记该上下文

#### Scenario: 宿主提交失败时上下文不要求回滚

- **WHEN** 协议上下文已被读取或删除，而宿主随后的轨迹 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚恢复上下文
- **AND** 本次认证 MUST 按 fail-closed 结束
- **AND** 残留上下文 MUST 由 TTL 清理，用户 MUST 能重新发起认证
