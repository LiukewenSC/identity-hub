# Spec Delta

## MODIFIED Requirements

### Requirement: 应用配置必须描述 ACS、NameID 与签名策略

每个 SAML 应用实例 MUST 提供 ACS 地址；MAY 配置 NameID 格式、NameID 属性来源、Audience 覆盖以及是否签名 Response。NameID 属性来源 MUST 来自 `employeeNo`、`username`、`email` 或 `displayName`，MUST NOT 再接受旧的 `uuid`。配置缺失或非法时 MUST 拒绝授权，MUST NOT 回显配置内容。

#### Scenario: 合法配置

- **WHEN** 应用实例配置了合法 ACS、NameID 格式与属性来源
- **THEN** 系统 MUST 能据此校验 AuthnRequest 并生成断言

#### Scenario: ACS 缺失或非法

- **WHEN** 应用实例未配置 ACS 或 ACS 不是合法 URL
- **THEN** 系统 MUST 拒绝授权
- **AND** 错误响应 MUST NOT 包含应用配置原文

#### Scenario: 请求中的 ACS 与登记值不一致

- **WHEN** AuthnRequest 的 `AssertionConsumerServiceURL` 与应用实例登记的 ACS 不一致
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 创建登录态

#### Scenario: 旧 uuid 属性来源

- **WHEN** 应用实例配置的 NameID 属性来源仍为 `uuid`
- **THEN** 系统 MUST 拒绝该配置
- **AND** MUST 提示使用 `employeeNo` 或其他受支持字段

### Requirement: NameID 与用户属性必须按配置映射

系统 SHALL 支持 `unspecified`、`emailAddress`、`persistent` 与 `transient` NameID 格式。`unspecified` MUST 使用配置的属性来源（`employeeNo`、`username`、`email` 或 `displayName`）；`emailAddress` MUST 使用邮箱；`persistent` MUST 使用稳定工号 `employee_no`；`transient` MUST 每次登录生成新的不可关联值。断言 MUST 包含工号和主部门/全部部门编码属性，MUST NOT 包含数字用户 ID 或数字部门 ID。

#### Scenario: 默认 employeeNo NameID

- **WHEN** 应用配置 NameID 格式为 `unspecified`、属性来源为 `employeeNo`
- **THEN** NameID MUST 等于登录用户的工号
- **AND** 示例 SP MUST 能据此映射到本地用户

#### Scenario: 默认 username NameID

- **WHEN** 应用配置 NameID 格式为 `unspecified`、属性来源为 `username`
- **THEN** NameID MUST 等于登录用户的用户名
- **AND** 示例 SP MUST 能据此映射到本地用户

#### Scenario: emailAddress NameID

- **WHEN** 应用配置 NameID 格式为 `emailAddress`
- **THEN** NameID MUST 等于用户邮箱

#### Scenario: persistent NameID

- **WHEN** 同一用户多次以 `persistent` 格式登录同一应用
- **THEN** NameID MUST 保持稳定
- **AND** MUST 等于用户的 `employee_no`

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和一个或多个兼职部门
- **THEN** 断言 MUST 包含 `employeeNo`
- **AND** MUST 包含主部门编码 `deptCode`
- **AND** MUST 包含包含主部门和兼职部门的 `deptCodes`
- **AND** MUST NOT 包含数字用户 ID 或数字部门 ID
