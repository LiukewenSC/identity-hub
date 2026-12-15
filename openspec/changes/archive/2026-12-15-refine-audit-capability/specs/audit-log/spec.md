# Spec Delta

## MODIFIED Requirements

### Requirement: 审计事件必须携带稳定语义字段

系统 SHALL 将每条审计事件表示为包含事件 ID、发生时间、类别、动作、结果、操作者、目标与关联标识的不可变记录。类别 MUST 为 `AUTHN`、`SESSION`、`APP_ACCESS`、`ADMIN_OP` 之一；结果 MUST 为 `SUCCESS`、`FAILURE`、`DENIED` 之一；事件 ID MUST 在发布前生成且全局唯一，并作为持久化主键与消费幂等键。操作者与目标按事件语义可为空，但 MUST 明确区分匿名、用户、管理员与系统。目标非空时 MUST 标识被操作对象本身，MUST NOT 以父级容器标识（如所属权限系统、插件实例）冒充操作对象。

#### Scenario: 登录成功事件

- **WHEN** 用户完成一次登录并建立会话
- **THEN** 系统 MUST 生成一条 `AUTHN` 类别、`SUCCESS` 结果的审计事件
- **AND** 事件 MUST 包含操作者、应用实例、认证源、登录态标识与发生时间
- **AND** MUST NOT 包含密码、验证码、令牌或会话原文

#### Scenario: 登录失败事件

- **WHEN** 一次认证因凭据错误、账号状态或验证码失败而结束
- **THEN** 系统 MUST 生成一条 `AUTHN` 类别、`FAILURE` 结果的事件
- **AND** 事件 MUST 包含认证源、追踪标识、客户端 IP 与稳定错误码
- **AND** MUST NOT 包含用户提交的密码或验证码

#### Scenario: 应用准入拒绝事件

- **WHEN** 已认证用户因应用准入规则被拒绝签发
- **THEN** 系统 MUST 生成一条 `APP_ACCESS` 类别、`DENIED` 结果的审计事件
- **AND** 事件 MUST 包含应用实例、用户标识与稳定错误码

#### Scenario: 管理操作事件

- **WHEN** 管理员完成一次用户、认证源、应用实例、权限授权或签名密钥的写操作
- **THEN** 系统 MUST 生成一条 `ADMIN_OP` 类别的事件
- **AND** 事件 MUST 包含操作者身份、目标类型与目标标识、动作与结果
- **AND** 目标标识 MUST 标识被操作对象本身

#### Scenario: 创建类管理操作的目标标识

- **WHEN** 管理员创建角色、权限系统或签名密钥等对象，请求路径上只有所属容器的标识
- **THEN** 事件 MUST NOT 把父级容器标识填入目标标识
- **AND** 对象在操作时点尚无可用自身标识时目标标识 MAY 为空

### Requirement: 同一时刻只能启用一个审计存储实现

系统 SHALL 通过配置选择 `mysql`、`elasticsearch` 或 `sls` 中的唯一审计存储实现。配置缺失、取值非法或对应实现未装配时 MUST 拒绝启动；运行期 MUST NOT 回退到其他实现，MUST NOT 同时写入多个存储。装配守卫 MUST 按配置模式校验已装配实现与所选模式一致，仅存在任意实现不构成匹配。

#### Scenario: 非法或缺失配置拒绝启动

- **WHEN** 审计存储配置缺失或不在允许取值内
- **THEN** 应用 MUST 拒绝启动
- **AND** 错误信息 MUST 指出合法取值

#### Scenario: 不并行双写

- **WHEN** 系统以 MySQL 实现启动
- **THEN** MUST 只写入 MySQL
- **AND** MUST NOT 同时向 ES 或 SLS 写入

#### Scenario: 配置模式与实现不匹配拒绝启动

- **WHEN** 配置选择尚未实现落地存储模式，而上下文中存在其他模式的实现
- **THEN** 应用 MUST 拒绝启动
- **AND** MUST NOT 以其他模式的实现静默替代

## ADDED Requirements

### Requirement: 管理操作失败结果码必须集中产生

管理操作的失败事件 MUST 携带稳定结果码，来源集中于审计模块的统一提取点，MUST NOT 依赖各异常处理器逐个回写标记。成功路径 MUST NOT 产生结果码。

#### Scenario: 业务异常失败

- **WHEN** 管理写操作以统一业务异常结束
- **THEN** 审计事件 MUST 为 `FAILURE` 且结果码 MUST 等于该异常的稳定错误码
- **AND** 响应语义 MUST 与改动前一致

#### Scenario: 未被业务异常覆盖的失败

- **WHEN** 管理写操作以状态码不小于 400 的响应或未捕获异常结束
- **THEN** 审计事件 MUST 为 `FAILURE` 且结果码 MUST 为稳定的兜底码
- **AND** 审计提取 MUST NOT 改变异常处理链的既有结果

#### Scenario: 协议异常的已接受降级

- **WHEN** 管理写操作失败原因为应用插件协议异常
- **THEN** 审计事件 MUST 为 `FAILURE`
- **AND** 结果码 MAY 为兜底码而非协议线码，该降级为本变更已接受的取舍
