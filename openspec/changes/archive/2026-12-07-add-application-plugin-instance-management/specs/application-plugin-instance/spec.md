# Spec Delta

## REMOVED Requirements

### Requirement: 搴旂敤蹇呴』鏄簲鐢ㄦ彃浠朵笅鐨勫疄渚?
**Reason**: Replaced by the `application_plugin_instance` model with a stable instance id and instance key.
**Migration**: No data migration; development stage. Recreate the database and use `application_plugin_instance`.

### Requirement: 鎻掍欢绉佹湁閰嶇疆蹇呴』涓庡簲鐢ㄥ疄渚嬬粦瀹?
**Reason**: Replaced by the rewritten requirement that keeps plugin-private configuration in `application_plugin_attributes`.
**Migration**: No data migration; development stage. Recreate the database and use `application_plugin_instance`.

### Requirement: 搴旂敤蹇呴』鍙寜鎻掍欢鏍囪瘑涓庡簲鐢ㄩ敭瑙ｆ瀽
**Reason**: Replaced by lookup through `applicationPluginId` and `applicationPluginInstanceKey`.
**Migration**: No data migration; development stage. Recreate the database and use the new instance key.

### Requirement: 鍋滅敤搴旂敤蹇呴』鎷掔粷鎺堟潈
**Reason**: Replaced by the rewritten disabled-instance requirement using the new instance model.
**Migration**: No data migration; development stage. Recreate the database and use `application_plugin_instance`.

### Requirement: 榛樿搴旂敤蹇呴』鏀寔鏃?SP 鐨勭洿鎺ョ櫥褰?
**Reason**: Replaced by the rewritten default-application requirement with explicit default selection and enabled-state rules.
**Migration**: No data migration; development stage. Recreate the database and use `application_plugin_instance`.

### Requirement: 搴旂敤娉ㄥ唽鏉ユ簮蹇呴』鍞竴
**Reason**: The `application` and `oauth_application` tables are removed; `application_plugin_instance` becomes the only registry.
**Migration**: No data migration; development stage. Recreate the database and use the new seed scripts.

## ADDED Requirements

### Requirement: 应用必须是应用插件实例

系统 SHALL 将每个应用注册为某个应用插件下的 `application_plugin_instance`。实例 MUST 包含稳定的 `applicationPluginInstanceId`、`applicationPluginInstanceKey`、`applicationPluginId`、名称、插件私有属性、启用状态与默认标记。`applicationPluginInstanceId` MUST 全局唯一；`applicationPluginInstanceKey` MUST 在同一 `applicationPluginId` 下唯一；两者创建后 MUST NOT 被修改。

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

### Requirement: 插件私有配置必须与应用实例绑定

系统 SHALL 将插件私有配置保存在应用实例的 `application_plugin_attributes` 中，并由对应插件解释。宿主 MUST NOT 以协议私有语义解释 attributes；MUST NOT 在公开授权响应或应用日志中返回 attributes；受信管理面 MAY 返回 schema 派生的字段级视图，但密钥字段 MUST 只返回配置状态。

#### Scenario: 公开授权面不泄露客户端密钥
- **WHEN** 客户端发起 OAuth2 或 OIDC 授权
- **THEN** 响应 MUST NOT 包含 `application_plugin_attributes` 或其中的 `clientSecret`
- **AND** 错误响应 MUST NOT 回显该实例的配置内容

#### Scenario: 插件配置缺失或非法
- **WHEN** 应用实例的 attributes 缺少该插件要求的配置或格式非法
- **THEN** 系统 MUST 拒绝该应用的授权请求
- **AND** 错误响应 MUST NOT 泄露 attributes 内容

### Requirement: 应用必须可按插件标识与实例键解析

系统 SHALL 提供按 `applicationPluginId` 与 `applicationPluginInstanceKey` 查询启用应用实例的能力，供插件在授权入口解析目标应用。`applicationPluginInstanceKey` 对宿主 MUST 保持不透明；插件负责把它映射为 `client_id`、`entityID` 或等价协议标识。查询 MUST 只返回已启用的实例；未命中时 MUST 返回空结果而不是创建实例或回退到默认应用。

#### Scenario: 按 client_id 解析 OIDC 应用
- **WHEN** OIDC 插件以 `client_id` 作为应用实例键查询应用
- **THEN** 宿主 MUST 返回同一插件下匹配该键的启用实例
- **AND** 插件 MUST 使用该实例的配置校验回调地址与客户端凭据

#### Scenario: 未知实例键
- **WHEN** 授权请求携带未登记的 `client_id`
- **THEN** 系统 MUST 拒绝该授权请求
- **AND** MUST NOT 回退到默认应用或其他应用

#### Scenario: 停用实例不参与解析
- **WHEN** 应用实例已被停用但实例键仍被请求
- **THEN** 宿主 MUST 返回空结果
- **AND** MUST NOT 返回该实例的配置

### Requirement: 停用应用必须拒绝授权

系统 SHALL 在解析应用时校验启用状态。已停用的应用 MUST NOT 发起新的授权，也 MUST NOT 使用已有登录态完成回调。

#### Scenario: 停用应用发起授权
- **WHEN** 客户端使用已停用应用的 `client_id` 访问授权入口
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

#### Scenario: 应用在登录过程中被停用
- **WHEN** 登录完成时所属应用已被停用
- **THEN** 系统 MUST 拒绝生成跨站跳转指令
- **AND** MUST NOT 建立新的登录会话或签发协议凭据

### Requirement: 默认应用必须支持无 SP 的直接登录

系统 SHALL 允许标记最多一个已启用的应用实例为默认应用。未携带 SP 授权上下文的直接登录 MUST 使用默认应用；默认应用不存在、已停用或所属插件未注册时 MUST 返回明确失败，而不是静默选择任意应用。设置默认应用 MUST 要求该实例已启用；禁用或删除默认应用可以发生，但直接登录随后 MUST 明确失败。

#### Scenario: 直接打开登录页
- **WHEN** 用户在没有 SP 授权上下文的情况下打开登录页
- **THEN** 系统 MUST 使用默认应用创建登录态
- **AND** 登录完成后 MUST 由默认应用所属插件生成回跳指令

#### Scenario: 默认应用不可用
- **WHEN** 默认应用不存在、已停用或所属插件未注册
- **THEN** 系统 MUST 拒绝创建登录态
- **AND** MUST NOT 回退到其他应用或插件

#### Scenario: 新默认应用替换旧默认应用
- **WHEN** 管理员把另一个已启用实例设为默认
- **THEN** 系统 MUST 清除旧默认标记并只保留新默认
- **AND** 后续直接登录 MUST 使用新默认应用

### Requirement: 应用实例注册来源必须唯一

系统 SHALL 以 `application_plugin_instance` 作为唯一应用实例查询来源。主模块 MUST NOT 读取或依赖已删除的 `application` 与 `oauth_application` 表；演示应用 MUST 通过新应用实例种子重建。

#### Scenario: 数据库只包含新注册表
- **WHEN** 应用连接一个只包含 `application_plugin_instance` 的数据库并启动
- **THEN** 公开授权流程 MUST 正常工作
- **AND** MUST NOT 因缺少旧表而失败

#### Scenario: 全新数据库启动
- **WHEN** 应用连接一个全新的数据库并启动
- **THEN** 演示应用 MUST 从应用实例种子初始化
- **AND** 现有静态 SP 的 OAuth2 闭环 MUST 仍然可用
