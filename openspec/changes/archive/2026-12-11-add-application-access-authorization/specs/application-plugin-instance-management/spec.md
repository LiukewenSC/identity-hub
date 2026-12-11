# Spec Delta

## MODIFIED Requirements

### Requirement: 应用实例必须支持权限系统绑定

应用实例 SHALL 支持绑定至多一个权限系统，字段 `systemId` MUST 在创建、更新、列表和详情中可读写。绑定 MUST 引用存在且未禁用的非内置权限系统；未绑定表示该应用没有业务权限。绑定变更 MUST NOT 改变实例标识、插件标识或实例键。是否存在绑定 MUST NOT 决定应用能否被访问：准入与否由应用准入授权决定（见 `application-access-authorization`），未绑定时仅不可选择角色型准入主体。应用存在角色型准入行时，绑定变更（换绑或清除）MUST 被拒绝。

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
- **AND** 其能否进入 MUST 由其准入行决定：存在命中的用户或部门型准入行时允许进入；不存在任何准入行时 MUST 按零准入失败关闭拒绝

#### Scenario: 拒绝绑定内置权限系统

- **WHEN** 创建或更新请求把 `systemId` 指向内置权限系统
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 改变已有绑定

#### Scenario: 拒绝不存在或禁用的权限系统

- **WHEN** 创建或更新请求把 `systemId` 指向不存在或已禁用的权限系统
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 清除绑定

- **WHEN** 更新请求显式把 `systemId` 设置为空且应用不存在角色型准入行
- **THEN** 系统 MUST 清除绑定
- **AND** 该应用随后 MUST 被视为没有业务权限

#### Scenario: 存在角色型准入行时拒绝清除或换绑

- **WHEN** 更新请求试图清除或更换绑定而应用存在角色型准入行
- **THEN** 系统 MUST 拒绝写入并提示先删除角色型准入行
- **AND** 现有绑定 MUST 保持不变

#### Scenario: 绑定不改变实例身份

- **WHEN** 管理员修改应用实例的 `systemId`
- **THEN** 实例标识、插件标识和实例键 MUST 保持不变

### Requirement: 删除应用实例必须是永久删除

系统 SHALL 在删除应用实例时永久移除实例记录。删除后，实例 MUST 不出现在管理列表或公开解析中，MUST NOT 再被用于发起授权或完成回调。删除种子实例后，后续启动 MUST NOT 因种子脚本重新插入该实例。内部系统应用实例（管理端、用户端）MUST NOT 被删除，删除请求 MUST 被拒绝。删除普通应用时其全部准入行 MUST 在同一操作内一并删除（表无外键，由应用域服务联动清理）。

#### Scenario: 删除后不再可用

- **WHEN** 管理员删除一个应用实例
- **THEN** 管理列表和公开解析 MUST 不再返回该实例
- **AND** 使用其实例键发起授权 MUST 失败

#### Scenario: 删除种子实例后重启

- **WHEN** 管理员删除一个由种子创建的应用实例并重启服务
- **THEN** 该实例 MUST NOT 被种子脚本重新插入
- **AND** 其他种子实例 MUST 保持原状

#### Scenario: 删除内部系统应用被拒绝

- **WHEN** 管理员试图删除用户端系统应用实例
- **THEN** 系统 MUST 拒绝该操作
- **AND** 该实例 MUST 保持存在且启用

#### Scenario: 删除应用时准入行一并删除

- **WHEN** 管理员删除一个存在准入行的普通应用
- **THEN** 该应用实例与全部准入行 MUST 在同一操作内一并移除
- **AND** 后续启动 MUST NOT 恢复已删准入行
