# email-code-authentication-plugin Specification

## Purpose

定义邮箱验证码认证源的可观察行为：通过邮箱定位本地账号、发送一次性验证码、校验验证码并返回稳定身份，同时保证验证码与 SMTP 配置不泄露。

## Requirements

### Requirement: 邮箱验证码必须作为第一步内联认证源

系统 SHALL 将邮箱验证码插件注册为支持第一步认证的 INLINE 插件，认证入口返回邮箱验证码页面地址。插件 MUST NOT 声明支持第二步认证，MUST NOT 自动创建本地账号。

#### Scenario: 认证源列表展示邮箱登录

- **WHEN** 邮箱验证码实例已启用且插件已注册
- **THEN** 第一步认证源列表 MUST 返回该实例，交互类型为 INLINE
- **AND** 前端 MUST 进入邮箱验证码页面而不是密码页面

#### Scenario: 邮箱未匹配本地账号

- **WHEN** 用户提交的邮箱在用户目录中不存在
- **THEN** 系统 MUST 拒绝完成认证
- **AND** MUST NOT 自动创建账号
- **AND** 发送阶段 MUST 返回统一的成功提示，不暴露邮箱是否存在

### Requirement: 验证码发送必须绑定认证轨迹并限制频率

系统 SHALL 在发送验证码前校验认证轨迹存在、未过期、未消费且属于当前插件实例。验证码 MUST 与轨迹绑定、设置有效期、按配置限制重发间隔。宿主在发送阶段 MUST NOT 消费轨迹或回填认证身份。

#### Scenario: 发送验证码

- **WHEN** 用户为有效轨迹提交已注册邮箱
- **THEN** 插件 MUST 生成一次性验证码并通过当前实例的 SMTP 配置发送
- **AND** 验证码 MUST 只在配置的有效期内可用
- **AND** 宿主 MUST NOT 将轨迹标记为认证成功

#### Scenario: 重发过于频繁

- **WHEN** 同一轨迹在重发冷却期内再次请求验证码
- **THEN** 系统 MUST 拒绝发送并返回可理解的限流错误
- **AND** MUST NOT 使旧验证码重新生效

#### Scenario: 轨迹已过期或已消费

- **WHEN** 发送请求携带的轨迹不存在、已过期或已消费
- **THEN** 系统 MUST 拒绝发送验证码
- **AND** MUST NOT 调用 SMTP 发送

### Requirement: 验证码校验必须一次性且限制尝试次数

系统 SHALL 在宿主完成轨迹校验后由插件校验验证码。验证码 MUST 使用常量时间比较、MUST 在成功后原子消费、MUST 在失败时累计尝试次数，超过上限后 MUST 失效。

#### Scenario: 验证码正确

- **WHEN** 用户在有效期内提交与当前轨迹匹配的正确验证码
- **THEN** 插件 MUST 返回匹配本地账号的用户 UUID、用户名和显示名
- **AND** 验证码 MUST 被消费，后续重复提交 MUST 失败
- **AND** 宿主 MUST 将轨迹标记为认证成功

#### Scenario: 验证码错误

- **WHEN** 用户提交的验证码与当前轨迹不匹配
- **THEN** 插件 MUST 拒绝认证并返回验证码错误
- **AND** 本次尝试 MUST 计入尝试次数
- **AND** MUST NOT 回填认证成功身份

#### Scenario: 尝试次数超限

- **WHEN** 同一验证码的失败尝试达到配置上限
- **THEN** 插件 MUST 使该验证码失效并拒绝后续校验
- **AND** 用户 MUST 需要重新发送验证码

#### Scenario: 验证码过期

- **WHEN** 用户提交的验证码已超过有效期
- **THEN** 插件 MUST 拒绝认证
- **AND** MUST NOT 消费该验证码对应的认证轨迹

### Requirement: 邮箱验证码登录必须校验本地账号状态

系统 SHALL 在发送和校验阶段检查本地账号状态。账号被锁定、未启用或已归档时，插件 MUST 拒绝认证并返回对应错误码，MUST NOT 发送验证码或建立登录会话。

#### Scenario: 账号被锁定

- **WHEN** 邮箱匹配的本地账号处于锁定状态
- **THEN** 系统 MUST 返回 USER_IS_LOCKED
- **AND** MUST NOT 继续校验验证码或建立会话

#### Scenario: 账号未启用或已归档

- **WHEN** 邮箱匹配的本地账号未启用或已归档
- **THEN** 系统 MUST 返回 USER_IS_NOT_ENABLED 或 USER_IS_ARCHIVED
- **AND** MUST NOT 建立登录会话

### Requirement: SMTP 配置必须按认证源实例隔离且允许初始化密钥

系统 SHALL 从当前认证源实例的私有配置读取 SMTP 主机、端口、加密方式、账号、密码、发件人与验证码参数。实例配置 MUST NOT 出现在认证源列表、响应体或应用日志中。初始化 SQL MAY 包含本地联调 SMTP 密码，但响应、异常与应用日志 MUST NOT 泄露该密码。

#### Scenario: 不同实例使用各自 SMTP 配置

- **WHEN** 两个邮箱验证码实例配置不同的 SMTP 主机或账号
- **THEN** 每个实例 MUST 使用自己的配置发送验证码
- **AND** MUST NOT 串用另一实例的账号或密码

#### Scenario: 配置缺失或非法

- **WHEN** 实例缺少 SMTP 必填配置或配置格式非法
- **THEN** 系统 MUST 拒绝发起或完成邮箱验证码认证
- **AND** 错误响应 MUST NOT 包含 SMTP 账号、密码或主机细节

#### Scenario: 本地联调密钥允许进入初始化 SQL

- **WHEN** 本地种子实例需要 SMTP 配置
- **THEN** 初始化 SQL MAY 包含本地联调 SMTP 密码
- **AND** 响应、异常与应用日志 MUST NOT 泄露该密码

### Requirement: 验证码页面必须完成两步交互并复用既有登录完成流程

系统 SHALL 提供邮箱验证码页面：第一步提交邮箱并请求验证码，第二步提交验证码。校验成功后 MUST 通过既有完成认证接口消费轨迹、推进状态机并获取结果；发送或校验阶段 MUST NOT 直接建立登录会话。

#### Scenario: 邮箱验证码登录闭环

- **WHEN** 用户在邮箱验证码页面完成发送与校验，且宿主轨迹校验通过
- **THEN** 前端 MUST 调用完成认证接口并获取登录结果
- **AND** 登录会话 MUST 只在完成认证接口消费成功轨迹后建立

#### Scenario: 验证码校验成功但尚未完成登录

- **WHEN** 验证码校验接口返回成功
- **THEN** 响应 MUST NOT 下发登录会话 Cookie
- **AND** MUST NOT 直接创建登录会话

### Requirement: 验证码与 SMTP 敏感材料不得泄露

系统 MUST NOT 在响应体、错误信息或应用日志中输出验证码明文、验证码哈希、SMTP 密码或完整邮件内容。验证码在持久化时 MUST 只保存哈希或等价的不可逆摘要。

#### Scenario: 认证失败日志检查

- **WHEN** 邮箱验证码认证因任意原因失败
- **THEN** 应用日志 MUST NOT 包含验证码明文、SMTP 密码或完整邮件正文
- **AND** 响应体 MUST NOT 泄露插件私有配置

#### Scenario: 列表接口检查

- **WHEN** 客户端查询认证源列表
- **THEN** 响应 MUST NOT 包含 SMTP 配置或验证码挑战状态

### Requirement: 邮箱验证码插件必须提供管理面配置 schema

邮箱验证码插件 SHALL 随插件 JAR 提供 `META-INF/authentication-plugin/system_plugin_email_code/schema.json`，声明 SMTP 主机、端口、SSL、STARTTLS、用户名、密码、超时、发件人、主题与验证码参数。`smtpPassword` MUST 作为只写密钥字段，管理详情 MUST 只返回其已配置状态；创建和更新 MUST 按 schema 校验必填字段、类型与取值范围。

#### Scenario: 管理端读取邮箱验证码配置字段

- **WHEN** 管理员选择邮箱验证码插件创建认证源
- **THEN** 管理页 MUST 按 schema 展示全部 SMTP 与验证码配置字段
- **AND** `smtpPassword` MUST 以只写控件展示
- **AND** 已配置密码的实例详情 MUST 只返回已配置状态

#### Scenario: 仅通过管理端完成 SMTP 配置

- **WHEN** 管理员在管理端填写 SMTP 主机、端口、发件人与验证码参数并保存
- **THEN** 系统 MUST 将配置持久化到该实例的私有配置
- **AND** 邮箱验证码发送 MUST 使用该实例配置
- **AND** 系统 MUST NOT 要求本地 `data/email-code-config.json` 才能发送

#### Scenario: 管理端更新保留已配置密码

- **WHEN** 管理员修改 SMTP 主机或验证码参数但未输入新密码
- **THEN** 系统 MUST 保留原 SMTP 密码
- **AND** 详情 MUST 继续显示密码已配置

#### Scenario: 默认实例通过实例 attributes 提供 SMTP 配置

- **WHEN** 使用全新数据库启动服务并查看 `email-code` 实例
- **THEN** 该实例的 `auth_plugin_attributes` MUST 包含 SMTP 主机、端口、加密方式、账号、密码、发件人与验证码参数
- **AND** 系统 MUST NOT 依赖 `data/email-code-config.json` 等实例外文件才能发送验证码

#### Scenario: 缺少邮件必填配置

- **WHEN** 管理员创建邮箱验证码实例时缺少 SMTP 主机、端口或发件人
- **THEN** 系统 MUST 拒绝创建
- **AND** 错误 MUST 只标识字段与错误类型
