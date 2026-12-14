# Spec Delta

## MODIFIED Requirements

### Requirement: 应用实例注册来源必须唯一

系统 SHALL 以 `application_plugin_instance` 作为唯一应用实例查询来源。主模块 MUST NOT 读取或依赖已删除的 `application` 与 `oauth_application` 表。管理端与用户端系统应用 MUST 通过基础种子初始化；演示应用 MUST 只在 sample 种子中提供，基础种子 MUST NOT 包含演示应用。外部联调所需应用实例 MAY 由管理员创建或由 sample 初始化数据提供。

#### Scenario: 数据库只包含新注册表

- **WHEN** 应用连接一个只包含 `application_plugin_instance` 的数据库并启动
- **THEN** 公开授权流程 MUST 正常工作
- **AND** MUST NOT 因缺少旧表而失败

#### Scenario: 全新数据库启动

- **WHEN** 操作者执行基础初始化并启动应用
- **THEN** 管理端与用户端系统应用 MUST 从应用实例种子初始化
- **AND** 公开授权流程 MUST 正常工作

#### Scenario: 演示应用只在 sample 种子

- **WHEN** 操作者只执行基础初始化
- **THEN** 应用实例 MUST 只包含管理端与用户端两个系统应用
- **WHEN** 操作者追加执行 sample 初始化
- **THEN** 与 IdP/SP 联调匹配的演示应用 MUST 从 sample 种子写入
