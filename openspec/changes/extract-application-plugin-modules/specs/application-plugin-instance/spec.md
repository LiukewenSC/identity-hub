# Spec Delta

## Purpose

定义应用作为插件实例的注册、解析、默认应用与插件私有配置边界，使同一应用插件可以承载多个相互隔离的 SP 应用，并由插件解释各自协议配置。

## ADDED Requirements

### Requirement: 应用必须是应用插件下的实例

系统 SHALL 将每个应用注册为某个应用插件下的实例。实例 MUST 包含稳定的应用标识、应用名称、`applicationPluginId`、应用键、插件私有配置与启用状态。应用键 MUST 在同一个 `applicationPluginId` 下唯一，不同插件之间 MAY 复用相同的应用键。

#### Scenario: 同一插件配置多个应用

- **WHEN** 系统为同一 OIDC 插件注册两个应用并分别配置不同的客户端密钥与回调地址
- **THEN** 两个应用 MUST 能独立发起授权与完成 token 交换
- **AND** 一个应用的配置 MUST NOT 被另一个应用使用

#### Scenario: 不同插件复用应用键

- **WHEN** OAuth2 应用与 OIDC 应用使用相同的 `client_id`
- **THEN** 系统 MUST 能按 `applicationPluginId` 和应用键分别解析到各自的应用实例
- **AND** MUST NOT 发生跨插件串用

### Requirement: 插件私有配置必须与应用实例绑定

系统 SHALL 将插件私有配置保存在应用实例的 `application_plugin_attributes` 中，并由对应插件解释。宿主 MUST NOT 以协议私有语义解释 attributes；MUST NOT 在公开授权响应或应用日志中返回 attributes；受信管理面 MAY 返回 schema 派生的字段级视图，但密钥字段 MUST 只返回配置状态。

#### Scenario: 公开授权面不泄露客户端密钥

- **WHEN** 客户端发起 OAuth2 或 OIDC 授权
- **THEN** 响应 MUST NOT 包含 `application_plugin_attributes` 或其中的 `client_secret`
- **AND** 错误响应 MUST NOT 回显该应用配置内容

#### Scenario: 插件配置缺失或非法

- **WHEN** 应用实例的 attributes 缺少该插件要求的配置或格式非法
- **THEN** 系统 MUST 拒绝该应用的授权请求
- **AND** 错误响应 MUST NOT 泄露 attributes 内容

### Requirement: 应用必须可按插件标识与应用键解析

系统 SHALL 提供按 `applicationPluginId` 与应用键查询应用实例的宿主能力，供插件在授权入口解析目标应用。宿主 MUST 只返回已启用的应用；未命中时 MUST 返回空结果而不是创建应用或回退到默认应用。

#### Scenario: 按 client_id 解析 OIDC 应用

- **WHEN** OIDC 插件以 `client_id` 作为应用键查询应用
- **THEN** 宿主 MUST 返回同一插件下匹配该键的启用应用
- **AND** 插件 MUST 使用该实例的配置校验回调地址与客户端凭据

#### Scenario: 未知应用键

- **WHEN** 授权请求携带未登记的 `client_id`
- **THEN** 系统 MUST 拒绝该授权请求
- **AND** MUST NOT 回退到默认应用或其他应用

### Requirement: 停用应用必须拒绝授权

系统 SHALL 在解析应用时校验启用状态。已停用的应用 MUST NOT 发起新的授权，也 MUST NOT 使用已有登录态完成回跳。

#### Scenario: 停用应用发起授权

- **WHEN** 客户端使用已停用应用的 `client_id` 访问授权入口
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

#### Scenario: 应用在登录过程中被停用

- **WHEN** 登录完成时所属应用已被停用
- **THEN** 系统 MUST 拒绝生成跨站跳转指令
- **AND** MUST NOT 建立新的登录会话或签发协议凭据

### Requirement: 默认应用必须支持无 SP 的直接登录

系统 SHALL 允许标记一个启用的应用为默认应用。未携带 SP 授权上下文的直接登录 MUST 使用默认应用；默认应用不存在或已停用时 MUST 返回明确的失败，而不是静默选择任意应用。

#### Scenario: 直接打开登录页

- **WHEN** 用户在没有 SP 授权上下文的情况下打开登录页
- **THEN** 系统 MUST 使用默认应用创建登录态
- **AND** 登录完成后 MUST 由默认应用所属插件生成回跳指令

#### Scenario: 默认应用不可用

- **WHEN** 默认应用不存在、已停用或所属插件未注册
- **THEN** 系统 MUST 拒绝创建登录态
- **AND** MUST NOT 回退到其他应用或插件

### Requirement: 应用注册来源必须唯一

系统 SHALL 以通用 `application` 注册表作为唯一应用查询来源。主模块 MUST NOT 读取旧 `oauth_application` 表来解析应用；旧表数据 MUST NOT 影响新授权流程。演示应用 MUST 通过通用应用种子重建。

#### Scenario: 旧表存在但未被读取

- **WHEN** 本地数据库仍保留旧 `oauth_application` 行
- **THEN** 新授权流程 MUST 只使用通用 `application` 注册表
- **AND** 旧表行 MUST NOT 改变应用解析结果

#### Scenario: 全新数据库启动

- **WHEN** 应用连接一个没有旧表数据的新数据库并启动
- **THEN** 演示应用 MUST 从通用应用种子初始化
- **AND** 现有静态 SP 的 OAuth2 闭环 MUST 仍然可用
