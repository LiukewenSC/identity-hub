# Spec Delta

## MODIFIED Requirements

### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的应用实例视图与登录会话视图向插件传递应用信息。应用实例视图 MUST 包含 `applicationPluginInstanceId`、`applicationPluginInstanceKey`、`applicationPluginId`、名称与插件私有 attributes；登录会话视图 MUST 包含登录态标识、用户数字 ID、工号、登录会话标识、回跳地址与完整授权参数。宿主 MUST NOT 以协议私有语义解释插件私有配置，也 MUST NOT 解释实例键的协议含义。

#### Scenario: 插件读取应用实例

- **WHEN** 宿主把目标应用实例交给插件
- **THEN** 视图 MUST 提供实例标识、实例键、插件标识、名称与插件私有配置
- **AND** 宿主 MUST NOT 解析 `clientSecret`、`redirectUris`、`scopes` 等协议字段

#### Scenario: 插件读取完整授权参数

- **WHEN** 登录完成，宿主调用插件生成跨站跳转指令
- **THEN** 登录会话视图 MUST 提供发起授权时的回跳地址与授权参数
- **AND** 参数 MUST 包含插件解析阶段所需的 `state`、`scope`、`nonce` 或协议等价材料
- **AND** 宿主 MUST NOT 只写回 `state` 而丢弃其他协议参数

#### Scenario: 宿主把实例键当作不透明标识

- **WHEN** 插件或授权请求使用 `applicationPluginInstanceKey`
- **THEN** 宿主 MUST 只按插件标识与实例键做等值查找
- **AND** MUST NOT 判断该值是否为 `client_id`、`entityID` 或其他协议标识

## ADDED Requirements

### Requirement: 应用插件用户视图必须提供工号和部门编码

系统 SHALL 通过应用插件用户视图向插件提供稳定对外身份字段：工号、主部门编码和全部部门编码。数字用户 ID MUST 只用于宿主内部关联，MUST NOT 被应用插件写入 OIDC、SAML 或其他对外协议声明。部门编码 MUST 来自 `ud_dept.dept_code`，不得使用数字部门 ID 代替。

#### Scenario: 插件读取用户声明所需字段

- **WHEN** 应用插件需要生成 OIDC、SAML 或 OAuth2 用户声明
- **THEN** 用户视图 MUST 提供工号、用户名、显示名、邮箱、手机号、主部门编码和全部部门编码
- **AND** 用户视图 MAY 提供数字用户 ID 供宿主内部查找，但插件 MUST NOT 将其写入对外声明

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和多个兼职部门
- **THEN** 用户视图 MUST 提供主部门编码
- **AND** MUST 提供包含主部门和兼职部门的完整部门编码集合

#### Scenario: 用户没有有效部门

- **WHEN** 用户没有有效主部门或部门已归档
- **THEN** 应用插件 MUST 拒绝生成依赖部门编码的声明
- **AND** MUST NOT 使用空字符串或数字部门 ID 替代
