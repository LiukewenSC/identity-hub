# application-plugin-instance-management Spec Delta

## ADDED Requirements

### Requirement: 应用实例必须支持权限系统绑定

应用实例 SHALL 支持绑定至多一个权限系统，字段 `systemId` MUST 在创建、更新、列表和详情中可读写。绑定 MUST 引用存在且未禁用的非内置权限系统；未绑定表示该应用没有业务权限。绑定变更 MUST NOT 改变实例标识、插件标识或实例键。

#### Scenario: 创建时绑定权限系统

- **WHEN** 管理员创建应用实例并在请求中携带合法的 `systemId`
- **THEN** 系统 MUST 保存该绑定
- **AND** 详情 MUST 返回该 `systemId`

#### Scenario: 列表和详情返回绑定

- **WHEN** 管理员请求应用实例列表或详情
- **THEN** 响应 MUST 包含 `systemId`
- **AND** 未绑定时 MUST 返回空值而不是省略字段

#### Scenario: 未绑定应用

- **WHEN** 应用实例没有绑定权限系统
- **THEN** 该应用 MUST 被视为没有业务权限
- **AND** 其公开授权与登录 MUST 保持可用

#### Scenario: 拒绝绑定内置权限系统

- **WHEN** 创建或更新请求把 `systemId` 指向内置权限系统
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 改变已有绑定

#### Scenario: 拒绝不存在或禁用的权限系统

- **WHEN** 创建或更新请求把 `systemId` 指向不存在或已禁用的权限系统
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 清除绑定

- **WHEN** 更新请求显式把 `systemId` 设置为空
- **THEN** 系统 MUST 清除绑定
- **AND** 该应用随后 MUST 被视为没有业务权限

#### Scenario: 绑定不改变实例身份

- **WHEN** 管理员修改应用实例的 `systemId`
- **THEN** 实例标识、插件标识和实例键 MUST 保持不变
