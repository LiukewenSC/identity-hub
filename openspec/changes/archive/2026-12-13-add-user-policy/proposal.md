# Proposal

## Why

管理端「账号策略」是占位页，承诺的密码强度与过期、登录失败锁定尚未实现：`password_expired_time` 与 `account_locked_deadline` 只有数据模型，现行规格明文禁止据此拦截或累计失败，密码写入无强度校验、无统一过期计算、无失败计数，管理员建号必须给初始密码。会话有效期与并发控制拆为下一步变更，本变更先落实密码与锁定两段。

## What Changes

- 新增全局用户策略能力：用户域以通用配置表 `ud_setting` 保存策略键值，`UserPolicyService` 解释键、提供默认值并校验后整组写入。密码强度只存一条正则表达式，管理端提供低/中/高三档预设与自定义输入，默认至少 6 位；另含密码有效期天数、失败锁定窗口分钟数/阈值次数/锁定时长，各段以 0 关闭。
- 密码写入唯一收口 `setPassword` 增加强度校验，并按有效期天数计算 `password_expired_time`；存量用户不回填，仅下一次设密/改密/重置后开始计时。
- 密码过期直接拒绝并返回 `PASSWORD_EXPIRED`，只拦密码认证（密码本身错误仍返回通用失败，不泄露过期状态）；短信、邮箱与外部认证不受影响，无其它认证源时由管理员重置兜底。**BREAKING**：删除 `password-authentication-plugin` 与 `user-management` 中"两字段不得拦截"的现行要求。
- 登录失败锁定覆盖全部第一步认证：新增独立宿主回调 `AuthenticationFailureRecorder.recordFailure(userId)`，密码/短信/邮箱插件在已定位本地用户且凭据失败时上报（失败口径由插件把控，用户不存在/无密码/验证码过期等不可计数失败不上报）；窗口计数存缓存（缓存丢失仅使计数归零，已落库的锁定截止时间不受影响），达阈值写入既有 `account_locked_deadline`；认证成功时宿主按结果清零。**BREAKING**：`LocalAccountView` 增加临时锁定标记、宿主回调新增一个接口，三个本地插件构造器与自动装配随之变更。
- 自动锁定跳过最后一个平台管理员持有者（复用最后持有者守卫），管理员可在用户详情解锁（清除截止时间并清计数）。
- 管理员建号默认不再提供初始密码：新用户无密码凭据、不能用密码登录，经其它认证源登录后在门户自助设密；门户提供登录态自助设密/改密端点，已有密码的改密必须验旧密，无密码的设密免旧密。**BREAKING**：建号表单移除初始密码必填语义（接口仍接受空密码）。
- 管理端「账号策略」页由占位转正式：本步只落密码段与锁定段，会话段明确标注第二步提供。

## Capabilities

### New Capabilities

- `user-policy`：全局用户策略的配置存储与解释（`ud_setting` 键值、默认值、各段启停）、密码强度表达式校验与过期时间计算、登录失败窗口计数与自动锁定/解锁语义、门户自助设密前置条件。

### Modified Capabilities

- `password-authentication-plugin`：密码已过期返回 `PASSWORD_EXPIRED` 失败；临时锁定（`account_locked_deadline` 未到期）按账号锁定拒绝且不比对密码；密码正确但未过期、未锁定仍成功。
- `user-management`：`password_expired_time` 与 `account_locked_deadline` 由只建模改为执法：设密时计算过期时间、过期拒绝密码认证、自动锁定与管理员解锁；普通用户修改接口仍不得直接改这两字段。
- `user-directory`：新增 `ud_setting` 表的归属与通用键值读写契约；密码凭据写入须经策略强度校验并回写过期时间。
- `authentication-plugin-spi`：新增失败上报宿主回调契约（单方法、仅报告不回问结论）；`LocalAccountView` 增加临时锁定标记；`PasswordVerificationOutcome` 与插件错误码增加密码过期表达。
- `admin-console`：账号策略页由"规划中"占位改为正式页，承载密码与锁定两段配置；建号页不再提供初始密码字段；用户详情支持解除自动锁定。

## Impact

- 数据库：`relation/sql/schema.sql` 新增 `ud_setting`（`setting_key` 唯一、`setting_value` 文本，雪花主键与毫秒时间戳基线）；不写策略种子，键缺失时由 `UserPolicyService` 提供代码默认值。
- 用户目录域：`identity-hub-user-directory-api` 新增 `UserPolicyService` 及策略视图/命令；`identity-hub-user-directory-impl` 新增建表实体/Mapper/仓储与默认实现，强化 `DefaultPasswordCredentialManager.setPassword`，在域内提供失败计数与锁定写入/解锁服务（守卫经 `identity-hub-permission-api` 调用）。
- 认证插件族：`authentication-plugin-core` 新增回调接口、新错误码与视图字段；password/sms/email 三插件在失败点上报（短信/邮箱需在失败路径按目标地址定位用户），OIDC/SAML 不接入报失败、仅经宿主登录完成路径的兜底拦截与成功清零受益；`identity-hub-authentication-impl` 新增回调适配器并映射新的口令校验结论。
- SSO 内核：`AuthenticationCompletionService` 在凭据与跳转两条成功路径按 userId 清空失败计数；`LoginServiceImpl.finishFirstAuth` 增加锁定截止时间兜底检查；门户控制器新增自助设密/改密端点。
- 管理端：`identity-hub-admin-web` 新增策略配置端点与用户解锁动作（服务收口至域服务，admin 只做映射）；admin 前端新增策略页实装、调整建号表单与用户详情；门户前端新增设密/改密页。
- 非目标：会话有效期与并发控制（第二步）、登录策略（认证链编排、MFA、风险拦截）、密码历史、首登强制改密、按用户覆盖的策略（本步只做全局策略，用户侧字段只是策略计算出的状态）。
