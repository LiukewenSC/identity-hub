# Spec Delta

## REMOVED Requirements

### Requirement: 协议上下文消费必须与宿主轨迹回填同事务

**Reason**: SAML 协议上下文统一迁入缓存后，不再与宿主轨迹回填共享数据库事务；重放保护改由宿主认证轨迹 CAS 承担。

**Migration**: 将 RelayState 对应的上下文写入插件 scoped cache 并设置与轨迹对齐的 TTL；成功回调后删除上下文作为 best effort；宿主轨迹 CAS 失败时残留上下文由 TTL 清理，用户重新发起认证。

## ADDED Requirements

### Requirement: SAML 协议上下文必须通过 scoped cache 管理并依赖轨迹状态防重放

系统 SHALL 将 SAML 协议上下文存储在插件 scoped cache 中，并设置与认证轨迹对齐的有效期。同一 RelayState 对应的上下文 MUST 只能成功完成一次回调；重放保护 MUST 以宿主认证轨迹 CAS 为准，MUST NOT 依赖上下文删除与轨迹回填处于同一数据库事务。成功回调删除上下文 MUST 为 best effort。

#### Scenario: 发起认证时写入缓存上下文

- **WHEN** SAML 插件为一次认证创建协议上下文
- **THEN** 上下文 MUST 写入该插件的 scoped cache
- **AND** MUST 保存 traceId、AuthnRequest ID、RelayState 与绝对过期时间
- **AND** MUST NOT 在宿主数据源上创建私有上下文表

#### Scenario: 首次回调成功消费上下文

- **WHEN** SAML 回调通过全部校验并完成认证轨迹 CAS
- **THEN** 系统 MUST 删除或标记该 RelayState 对应的上下文
- **AND** 后续使用相同 RelayState 的重放 MUST 被拒绝

#### Scenario: 并发回调只有一个成功

- **WHEN** 两个并发回调使用同一个 RelayState 和有效响应
- **THEN** 最多一个回调 MUST 通过认证轨迹 CAS
- **AND** 另一个 MUST 因轨迹状态或上下文不存在失败

#### Scenario: 宿主提交失败时上下文不要求回滚

- **WHEN** 插件已读取或删除协议上下文，而宿主随后的轨迹 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚恢复上下文
- **AND** 本次认证 MUST 按 fail-closed 结束
- **AND** 残留上下文 MUST 由 TTL 清理，用户 MUST 能重新发起认证

#### Scenario: 上下文删除失败不破坏重放保护

- **WHEN** 认证轨迹 CAS 已成功，但协议上下文删除因缓存故障失败
- **THEN** 后续重放 MUST 仍被已认证的轨迹状态拒绝
- **AND** 残留上下文 MUST 在 TTL 到期后清理

#### Scenario: 过期上下文不可使用

- **WHEN** 回调到达时 RelayState 对应的协议上下文已超过 TTL
- **THEN** 系统 MUST 拒绝认证
- **AND** MUST NOT 回填成功身份或建立会话
