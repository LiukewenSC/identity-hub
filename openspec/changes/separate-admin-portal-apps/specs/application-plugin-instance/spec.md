# Spec Delta

## MODIFIED Requirements

### Requirement: 应用必须是应用插件实例

系统 SHALL 将每个应用注册为某个应用插件下的 `application_plugin_instance`。实例 MUST 包含稳定的 `applicationPluginInstanceId`、`applicationPluginInstanceKey`、`applicationPluginId`、名称、插件私有属性与启用状态。`applicationPluginInstanceId` MUST 全局唯一；`applicationPluginInstanceKey` MUST 在同一 `applicationPluginId` 下唯一；两者创建后 MUST NOT 被修改。

#### Scenario: 同一插件配置多个应用
- **WHEN** 系统为同一 OIDC 插件注册两个实例并分别配置不同的客户端密钥与回调地址
- **THEN** 两个实例 MUST 能独立发起授权与完成 token 交换
- **AND** 一个实例的配置 MUST NOT 被另一个实例使用

#### Scenario: 不同插件复用相同实例键
- **WHEN** OAuth2 应用与 OIDC 应用使用相同的 `applicationPluginInstanceKey`
- **THEN** 系统 MUST 按 `applicationPluginId` 和 `applicationPluginInstanceKey` 分别解析到各自实例
- **AND** MUST NOT 发生跨插件串用

#### Scenario: 实例身份不可变
- **WHEN** 修改请求尝试更改 `applicationPluginInstanceId`、`applicationPluginId` 或 `applicationPluginInstanceKey`
- **THEN** 系统 MUST 拒绝修改
- **AND** MUST NOT 改变已存储的实例

### Requirement: 应用必须可按插件标识与实例键解析

系统 SHALL 提供按 `applicationPluginId` 与 `applicationPluginInstanceKey` 查询启用应用实例的能力，供插件在授权入口解析目标应用。`applicationPluginInstanceKey` 对宿主 MUST 保持不透明；插件负责把它映射为 `client_id`、`entityID` 或等价协议标识。查询 MUST 只返回已启用的实例；未命中时 MUST 返回空结果而不是创建实例或回退到其他应用。

#### Scenario: 按 client_id 解析 OIDC 应用
- **WHEN** OIDC 插件以 `client_id` 作为应用实例键查询应用
- **THEN** 宿主 MUST 返回同一插件下匹配该键的启用实例
- **AND** 插件 MUST 使用该实例的配置校验回调地址与客户端凭据

#### Scenario: 未知实例键
- **WHEN** 授权请求携带未登记的 `client_id`
- **THEN** 系统 MUST 拒绝该授权请求
- **AND** MUST NOT 回退到其他应用

#### Scenario: 停用实例不参与解析
- **WHEN** 应用实例已被停用但实例键仍被请求
- **THEN** 宿主 MUST 返回空结果
- **AND** MUST NOT 返回该实例的配置

### Requirement: 应用实例注册来源必须唯一

系统 SHALL 以 `application_plugin_instance` 作为唯一应用实例查询来源。主模块 MUST NOT 读取或依赖已删除的 `application` 与 `oauth_application` 表。管理端与用户端系统应用 MUST 通过应用实例种子初始化；演示应用种子已删除，外部联调所需应用实例由管理员创建。

#### Scenario: 数据库只包含新注册表
- **WHEN** 应用连接一个只包含 `application_plugin_instance` 的数据库并启动
- **THEN** 公开授权流程 MUST 正常工作
- **AND** MUST NOT 因缺少旧表而失败

#### Scenario: 全新数据库启动
- **WHEN** 应用连接一个全新的数据库并启动
- **THEN** 管理端与用户端系统应用 MUST 从应用实例种子初始化
- **AND** 公开授权流程 MUST 正常工作

## REMOVED Requirements

### Requirement: 默认应用必须支持无 SP 的直接登录

**Reason**: 无授权上下文的直接登录废弃后，"默认应用"不再被任何入口使用；管理端与用户端均以自身客户端身份发起授权，外部应用按其 `client_id` 解析。

**Migration**: 删除默认标记、设置默认操作与直接登录创建登录态的分支；直接打开登录页改为拒绝并提示从应用进入。
