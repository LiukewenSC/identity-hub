# Spec Delta

## MODIFIED Requirements

### Requirement: 应用插件必须能在不依赖主模块的前提下构建

系统 SHALL 将应用插件契约置于独立共享模块，将缓存契约置于平台基础契约模块 `identity-hub-cache-api`。应用插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件可以使用通用框架库完成装配、HTTP 端点与协议交互，但 MUST NOT 直接访问数据库（JDBC、DataSource、SQL 或数据库表），MUST NOT 借此承载宿主的登录状态机、会话建立或登录态持久化。

#### Scenario: 插件模块声明最小依赖
- **WHEN** 检查任一应用插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含应用契约模块、共享 `identity-hub-core` 模块、经插件契约模块暴露的平台基础契约 api（当前为 `identity-hub-cache-api`）、协议自身所需的库与通用装配/HTTP 框架
- **AND** MUST NOT 出现主模块、任何 `*-impl` 实现模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型
- **AND** MUST NOT 声明 JDBC 驱动、连接池或直接数据库访问依赖

#### Scenario: 主模块内部类型变更不影响插件
- **WHEN** 主模块重命名或调整其内部领域实体、仓储或登录服务
- **THEN** 已存在的应用插件 MUST 无需修改源码即可重新编译通过
