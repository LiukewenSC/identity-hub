# Spec Delta

## MODIFIED Requirements

### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的中立类型向插件传递认证源实例与认证轨迹信息，并以契约定义的宿主回调类型向插件交付本地账号视图。认证产出的账号引用 MUST NOT 包含口令散列或账号状态；回调交付的账号视图 MUST NOT 包含口令散列，但 MAY 包含账号状态（含临时锁定标记）供认证插件判断。密码哈希 MUST NOT 进入任何插件可见类型（账号引用、账号视图、认证结果或轨迹视图），口令校验 MUST 由宿主回调完成。

#### Scenario: 插件收到的账号引用不含口令材料

- **WHEN** 插件把认证主体返回给宿主
- **THEN** 返回给宿主的账号引用 MUST 包含用户数字 ID、工号、用户名和显示名
- **AND** MUST NOT 含口令散列、锁定或归档等账号状态字段

#### Scenario: 用户目录查询视图不含口令材料

- **WHEN** 密码或验证码插件通过宿主回调查询本地用户
- **THEN** 回调交付的账号视图 MAY 返回启用、锁定、临时锁定和归档状态
- **AND** MUST NOT 包含口令散列
- **AND** 插件 MUST NOT 能通过账号视图或任何回调读取密码哈希

#### Scenario: 临时锁定标记交付

- **WHEN** 本地账号处于临时锁定期
- **THEN** 回调交付的账号视图 MUST 标记其处于临时锁定
- **AND** 视图 MUST NOT 包含锁定截止时间本身

#### Scenario: 插件收到的轨迹视图不含认证结果

- **WHEN** 宿主将认证轨迹交给插件用于协议求值
- **THEN** 该视图 MUST NOT 提供身份回填字段或其写入口
- **AND** 插件 MUST 无法通过该视图读取上一条认证产生的身份

#### Scenario: 认证结果不再携带 UUID

- **WHEN** 插件返回认证成功结果
- **THEN** 结果 MUST 包含数字用户 ID 和工号
- **AND** MUST NOT 包含旧的用户 UUID 字段

## ADDED Requirements

### Requirement: 插件必须在可计数的凭据失败后上报宿主

系统 SHALL 提供独立的宿主回调，插件在已定位本地用户且发生可计数的凭据失败（口令不匹配、验证码不匹配）后 MUST 调用该回调报告用户数字 ID；回调 MUST NOT 返回校验结论、不改变本次认证的错误语义，报告本身失败 MUST NOT 覆盖本次认证失败的错误码。用户不存在、凭据缺失或停用、验证码仅过期等不可计数失败 MUST NOT 上报。跳转型插件在回调失败时无法定位本地用户，MUST NOT 被要求上报。

#### Scenario: 口令错误后上报

- **WHEN** 密码插件已定位用户且口令校验不匹配
- **THEN** 插件 MUST 调用失败上报回调并传入该用户数字 ID
- **AND** 插件 MUST 仍按既有语义返回 `USER_ERROR_PASSWORD`

#### Scenario: 不可计数失败不上报

- **WHEN** 用户不存在、密码凭据缺失或停用、验证码仅已过期
- **THEN** 插件 MUST NOT 调用失败上报回调
- **AND** MUST NOT 因上报缺失改变原有错误码

#### Scenario: 上报失败不改变认证语义

- **WHEN** 宿主失败上报通道本身异常
- **THEN** 本次认证 MUST 仍返回原凭据失败错误码
- **AND** MUST NOT 建立登录会话

### Requirement: 密码过期必须有稳定错误码

系统 SHALL 为"口令正确但密码已过期"提供稳定错误码 `PASSWORD_EXPIRED`，由密码插件经契约错误定义表达，宿主 MUST 按失败分类映射为带该错误码的统一响应。口令本身不匹配时 MUST NOT 使用该错误码，外部认证与验证码认证 MUST NOT 返回该错误码。

#### Scenario: 过期错误码对外稳定

- **WHEN** 密码插件判定口令正确但密码已过期
- **THEN** 对外错误码 MUST 为 `PASSWORD_EXPIRED`
- **AND** 响应 MUST NOT 包含密码、哈希或过期时间

#### Scenario: 口令错误不返回过期码

- **WHEN** 口令不匹配（无论过期时间是否已过）
- **THEN** 对外错误码 MUST 为 `USER_ERROR_PASSWORD`
- **AND** MUST NOT 返回 `PASSWORD_EXPIRED`
