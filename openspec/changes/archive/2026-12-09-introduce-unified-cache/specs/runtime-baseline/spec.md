# Spec Delta

## MODIFIED Requirements

### Requirement: 升级后既有 JSON 契约必须保持兼容

系统 SHALL 在迁移到 Jackson 3 后保持现有 REST 请求/响应结构、OIDC Discovery 的 snake_case 映射、OIDC Token 响应字段以及数据库中的业务 JSON 载荷格式不变。升级 MUST NOT 导致字段缺失、字段改名、类型变化或敏感字段泄露。登录态、认证轨迹与登录会话已迁入统一缓存，MUST NOT 再要求从关系数据库读取这些流程状态。

#### Scenario: 登录相关接口的 JSON 结构不变

- **GIVEN** 客户端按升级前的请求/响应格式调用登录、认证源列表、结果获取等接口
- **WHEN** 服务端运行在升级后的基线上
- **THEN** 响应字段名称、类型和敏感字段裁剪行为与升级前一致

#### Scenario: 既有持久化 JSON 仍可读取

- **GIVEN** 数据库中已存在升级前写入的认证源实例属性、应用实例属性和 sp_code 载荷
- **WHEN** 升级后的服务读取并继续处理这些业务记录
- **THEN** 反序列化成功，认证流程不因 JSON 格式变化而失败
- **AND** 登录态、认证轨迹与登录会话 MUST 从统一缓存读取，不再依赖旧数据库记录

#### Scenario: 流程状态不再从数据库读取

- **GIVEN** 升级前的数据库中仍残留旧登录态或登录会话记录
- **WHEN** 升级后的服务处理登录流程
- **THEN** 系统 MUST 只从统一缓存读取流程状态
- **AND** MUST NOT 把残留数据库记录当作有效登录态或会话

### Requirement: 认证主流程必须通过升级回归

系统 SHALL 在升级后保持密码登录、OIDC 跳转登录、认证轨迹回填、登录会话建立和结果获取流程可用。认证状态机的阶段语义 MUST 保持不变；流程状态的提交边界 MUST 由统一缓存定义的单键 CAS 语义决定；插件契约 MAY 随统一缓存调整，但插件 MUST 仍能在不依赖主模块的前提下构建和运行。

#### Scenario: 密码登录闭环

- **GIVEN** 使用预置的本地账号
- **WHEN** 完成密码认证、会话建立和结果获取
- **THEN** 登录成功，返回的协议结果与升级前一致

#### Scenario: OIDC 跳转登录闭环

- **GIVEN** 已配置可用的 OIDC 认证源实例
- **WHEN** 发起授权、完成回调、回填轨迹并获取登录结果
- **THEN** 登录成功，ID Token 校验与敏感材料保护行为保持有效

#### Scenario: 统一缓存后仍保持阶段语义

- **WHEN** 服务分别使用 memory 与 Redis provider 完成密码或 OIDC 登录
- **THEN** 登录阶段顺序、阶段判定和对外错误语义 MUST 与升级前一致
- **AND** 流程状态提交 MUST 使用单键 CAS
- **AND** MUST NOT 依赖数据库事务回滚恢复流程状态
