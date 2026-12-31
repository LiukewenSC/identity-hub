# password-authentication-plugin Specification

## Purpose

定义密码认证插件的可观察行为：通过用户目录定位用户、校验账号状态与密码，并返回稳定的认证结果与细粒度错误码。

## Requirements

### Requirement: 密码插件必须自行完成凭据校验

密码认证插件 SHALL 通过用户目录定位用户、通过密码凭据接口按用户数字 ID 读取密码哈希和凭据启用状态，并在插件内部完成密码比对和凭据状态判断。宿主 MUST NOT 提供等价的密码校验服务。

#### Scenario: 密码正确

- **WHEN** 用户存在、账号状态可用、凭据已启用且提交的密码与密码哈希匹配
- **THEN** 插件 MUST 返回认证成功
- **AND** 结果 MUST 包含用户数字 ID、工号、用户名和显示名

#### Scenario: 密码错误

- **WHEN** 用户存在且账号状态可用，但提交的密码与密码哈希不匹配
- **THEN** 插件 MUST 返回认证失败
- **AND** 错误码 MUST 为 `USER_ERROR_PASSWORD`

#### Scenario: 用户不存在

- **WHEN** 提交的用户名在用户目录中不存在
- **THEN** 插件 MUST 返回认证失败
- **AND** 错误码 MUST 为 `USER_NOT_FOUND`

### Requirement: 密码插件必须按账号状态拒绝认证

密码插件 SHALL 在比对密码之前检查账号状态。账号被锁定、未启用或已归档时，插件 MUST 拒绝认证并返回对应错误码。

#### Scenario: 账号被锁定

- **WHEN** 用户存在但账号处于锁定状态
- **THEN** 插件 MUST 返回 `USER_IS_LOCKED`
- **AND** MUST NOT 继续比对密码

#### Scenario: 账号未启用

- **WHEN** 用户存在但账号未启用
- **THEN** 插件 MUST 返回 `USER_IS_NOT_ENABLED`

#### Scenario: 账号已归档

- **WHEN** 用户存在但账号已归档
- **THEN** 插件 MUST 返回 `USER_IS_ARCHIVED`

### Requirement: 密码插件不得直接访问用户表

密码认证插件 MUST 只通过用户目录和密码凭据接口获取认证所需数据，MUST NOT 直接查询或修改用户账号表、密码凭据表或组织机构表。

#### Scenario: 插件实现检查

- **WHEN** 检查密码插件模块的数据访问代码
- **THEN** 插件 MUST NOT 包含用户账号表或密码凭据表的 SQL
- **AND** 所有用户数据 MUST 来自用户目录接口

### Requirement: 密码插件不得泄露密码材料

密码插件 MUST NOT 在认证结果、认证轨迹、登录会话、响应体或应用日志中输出明文密码或密码哈希。

#### Scenario: 认证成功后的结果

- **WHEN** 密码认证成功并返回认证结果
- **THEN** 结果 MUST 只包含用户身份字段
- **AND** MUST NOT 包含明文密码或密码哈希

#### Scenario: 认证失败日志

- **WHEN** 密码认证失败
- **THEN** 应用日志 MUST NOT 包含明文密码或密码哈希

### Requirement: 密码插件必须保持第一步认证能力

密码认证插件 SHALL 支持作为第一步认证源，MUST NOT 声明支持第二步认证；认证入口 MUST 返回内联密码表单地址。

#### Scenario: 认证源列表

- **WHEN** 密码认证源实例已启用并出现在第一步认证源列表
- **THEN** 插件 MUST 被识别为内联认证插件
- **AND** 前端 MUST 进入密码表单而不是外部跳转

#### Scenario: 第二步认证

- **WHEN** 系统查询密码插件是否支持第二步认证
- **THEN** 插件 MUST 返回不支持

### Requirement: 密码插件必须遵守凭据启用状态

密码插件 SHALL 在比对密码前检查密码凭据是否存在且已启用。凭据缺失或停用时 MUST 拒绝密码认证，MUST NOT 回退到其他认证方式。

#### Scenario: 凭据已停用

- **WHEN** 用户密码凭据存在但 `credential.enabled` 为 false
- **THEN** 插件 MUST 返回认证失败
- **AND** 错误码 MUST 为 `USER_CREDENTIAL_DISABLED`
- **AND** MUST NOT 继续比对密码

#### Scenario: 凭据缺失

- **WHEN** 用户没有密码凭据记录
- **THEN** 插件 MUST 返回认证失败
- **AND** MUST NOT 建立登录会话

#### Scenario: 外部认证用户使用密码登录

- **WHEN** 用户只有外部认证身份且没有设置密码
- **THEN** 密码认证 MUST 失败
- **AND** 该用户通过邮箱、短信或外部认证源登录 MUST 不受影响

### Requirement: 密码插件必须拒绝临时锁定期的密码认证

密码插件 SHALL 在比对密码之前检查账号的临时锁定状态（锁定截止时间晚于当前时间）。处于临时锁定期的账号 MUST 返回 `USER_IS_LOCKED` 且 MUST NOT 继续比对密码；截止时间已到期或为空时 MUST NOT 因该状态拒绝认证。

#### Scenario: 临时锁定期内拒绝

- **WHEN** 用户存在且账号临时锁定截止时间晚于当前时间、提交密码正确
- **THEN** 插件 MUST 返回 `USER_IS_LOCKED`
- **AND** MUST NOT 继续比对密码

#### Scenario: 临时锁定到期后恢复

- **WHEN** 用户账号锁定截止时间不晚于当前时间且密码正确
- **THEN** 插件 MUST 返回认证成功
- **AND** MUST NOT 因历史锁定截止时间返回 `USER_IS_LOCKED`

### Requirement: 密码插件必须对过期密码返回过期错误

密码插件 SHALL 在口令校验通过后判断密码是否已过期：过期时间不为空且早于当前时间时 MUST 返回 `PASSWORD_EXPIRED` 认证失败，MUST NOT 建立登录会话；未过期或过期时间为空时 MUST 按校验结果正常返回。口令本身不匹配时 MUST 返回 `USER_ERROR_PASSWORD`，MUST NOT 泄露过期状态。

#### Scenario: 密码正确但已过期

- **WHEN** 用户提交的密码与哈希匹配且过期时间早于当前时间
- **THEN** 插件 MUST 返回 `PASSWORD_EXPIRED`
- **AND** MUST NOT 建立登录会话

#### Scenario: 密码错误且已过期不泄露状态

- **WHEN** 用户提交的密码不匹配且过期时间早于当前时间
- **THEN** 插件 MUST 返回 `USER_ERROR_PASSWORD`
- **AND** MUST NOT 返回 `PASSWORD_EXPIRED`

#### Scenario: 未设过期时间正常成功

- **WHEN** 用户密码正确且过期时间为空
- **THEN** 插件 MUST 返回认证成功

### Requirement: 密码凭据必须使用公钥加密信封

密码插件 SHALL 只接受 `credential.type=password` 且 `values` 仅携带 `encryptedCredential` 字段的凭据；该字段 MUST 是 `iha1` 非对称密文信封，解密后的 UTF-8 JSON MUST 包含 `traceId`、`username`、`password`。解密 MUST 由密码插件直接通过白名单基础契约 `identity-hub-crypto-api` 的 `AsymmetricEncryptionService` 完成（逻辑密钥 `login-credential`），插件 MUST 自行解析载荷与校验字段，MUST NOT 依赖宿主加密实现或宿主业务域类型；明文凭据、缺失或非法信封 MUST 返回 `INVALID_CREDENTIAL` 且 MUST NOT 进入账号查找或口令校验。

#### Scenario: 合法加密凭据正常认证

- **WHEN** 密码凭据携带合法 `iha1` SM2 信封，插件通过统一非对称解密契约解密成功，且解密出的 `traceId` 与当前认证轨迹一致
- **THEN** 插件 MUST 使用解密出的 `username` 与 `password` 执行原有账号状态、凭据状态、口令校验与过期判断
- **AND** 成功后 MUST 按原语义返回认证结果并允许宿主回填轨迹

#### Scenario: 明文账密凭据被拒绝

- **WHEN** 请求以 `credential.type=password` 提交明文 `username`/`password` 字段、缺少 `encryptedCredential` 字段或直接提交明文 JSON
- **THEN** 插件 MUST 返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 调用用户目录查询或密码校验回调

#### Scenario: 密文解密失败或内容非法

- **WHEN** 信封格式非法、密钥不可用、解密失败、密文被篡改，或解密出的 JSON 缺少 `traceId`/`username`/`password` 字段
- **THEN** 插件 MUST 返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 调用账号查找或口令校验
- **AND** 响应与日志 MUST NOT 包含密文、解密得到的明文、口令、密钥材料或底层异常细节

#### Scenario: 密文绑定的 traceId 不匹配

- **WHEN** 解密出的 `traceId` 缺失或与当前 `AuthTraceView.traceId` 不一致
- **THEN** 插件 MUST 拒绝本次认证并返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 查询账号或校验口令

#### Scenario: 解密后的凭据不落持久状态

- **WHEN** 密码插件完成一次加密凭据解密与校验
- **THEN** 解密出的明文用户名、口令及中间密文 MUST NOT 写入认证轨迹、登录会话、审计详情、应用日志或响应
- **AND** 明文仅可用于本次认证校验
