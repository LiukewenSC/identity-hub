# Design

## Context

现状约束（详见 proposal 与各规格）：`ud_user_credential` 已有 `password_expired_time`、`account_locked_deadline` 两列但无人写入、无人执法，现行规格明文禁止拦截；密码写入唯一收口是用户目录的 `DefaultPasswordCredentialManager.setPassword`，只判非空；口令校验经 `PasswordVerifier` 回调→`PasswordVerifierAdapter`→`PasswordCredentialManager.verifyPassword`，结果只有三值枚举；三个本地插件（密码/短信/邮箱）的失败发生在插件内部，宿主在 `AuthenticationCompletionService` 只能看到成功身份；登录状态机已有恒跳过的 `WAIT_CHANGE_PASSWORD` 骨架但无改密端点。模块边界按 module-structure 规格执行：业务规则归域服务，admin 只做映射，插件只依赖 plugin-core 与 core。

## Goals / Non-Goals

**Goals:**

- 在用户目录域内建全局策略（存、解释、校验、执法）并在既有收口上生效，不新增宿主域模块。
- 密码过期与失败锁定两段执法覆盖全部第一步认证的拦截面，计数口径统一一套。
- 管理端策略页由占位转正式，建号默认无初始密码、门户自助设密闭环。

**Non-Goals:**

- 不激活 `WAIT_CHANGE_PASSWORD` 强制改密（过期直接拒绝，用户改走其它认证源或门户自助改密）。
- 不做会话有效期/并发控制（第二步）、密码历史、按用户覆盖策略、失败类型分级统计。

## Decisions

### D1 策略存储用用户域通用配置表 `ud_setting`

选 KV 键值表（`setting_key` 唯一、`setting_value` 文本），仿通知域先例 `notification_setting`；键：`user.password.regex`、`user.password.validityDays`、`user.lock.windowMinutes`、`user.lock.maxFailures`、`user.lock.durationMinutes`。仓储层 `UdSettingRepository` 只做按键读/upsert/删；业务层 `UserPolicyService` 负责默认值（键缺失：强度至少 6 位，其余数值段为 0 关闭）、整组校验后单事务写入、解释为策略视图。备选否决：专用类型化表 `ud_user_policy`（命名易误读为每用户一行且新增配置需改表）；平台全局配置表（无平台归属模块，跨域写同一张表违反单域拥有）。代价：数值与类型约束落在服务校验而非表约束，靠整组校验补齐。

### D2 密码强度只存一条正则，三档只是页面预设模板

策略值 `password_regex` 为唯一真相，管理页低/中/高档位是模板：低 `.{6,}`、中 `^(?=.*[A-Za-z])(?=.*\d).{8,}$`、高 `^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{12,}$`，编辑后即自定义。保存时以 Java `Pattern.compile` 编译校验，写入以 `Matcher.matches()` 全匹配判定；`setPassword` 另设口令长度上限（256）以限制匹配成本。拒绝时只返回通用强度错误、不回显口令。备选否决：结构化规则字段（长度+字符类开关），用户已决策最终落到表达式。

### D3 过期时间的计算点与判定点分离

计算点唯一在写侧收口：`setPassword` 成功编码后，同一事务内按 `validityDays` 写 `password_expired_time`（秒），策略关闭时写空；存量空值不回填。判定点在读侧：`verifyPassword` 在哈希匹配后检查过期，返回新增结论 `PASSWORD_EXPIRED`（用户目录枚举、插件契约枚举、适配器映射、插件错误码四级同名贯通），插件映射为同样的错误码抛出；哈希不匹配仍走既有通用失败。备选否决：插件直接读过期时间字段（插件不得接触策略细节，且视图不携带截止时间）。

### D4 失败计数由域内服务执行，插件以独立回调形态二上报

新增独立宿主回调接口（单方法 `recordFailure(long userId)`，只报失败不回问结论），理由：与 `PasswordVerifier` 从 `LocalAccountLookup` 分离的先例一致；挂进只读 Lookup 接口会污染其语义并迫使全仓替身补方法。密码/短信/邮箱三插件在"已定位本地用户且凭据不匹配"时调用（短信/邮箱须在失败路径按目标地址补查用户，查不到则不上报）；计数执行体在用户目录域的登录失败服务：以缓存窗口计数（窗口键在首次失败时定绝对过期、`increment` 保留原过期）、达阈值经最后持有者守卫后写 `account_locked_deadline` 并清计数。成功清零不走回调：`AuthenticationCompletionService` 在凭据与跳转两条路径的轨迹 CAS 成功后按 `AuthResult.userId` 调域服务清零。适配器吞掉上报通道异常只记类名日志，保证计数故障永不改变本次认证错误语义（与"缓存丢失可接受"决策一致）。备选否决：宿主在 completion 层从 `AuthCredential.values` 抠身份计数（违反"宿主不解释插件字段"契约）；各插件自建 scoped-cache 计数（口径分裂、非权威）。

### D5 临时锁定用视图布尔标记拦截，登录完成再兜底

`LocalAccountView` 新增 `temporarilyLocked` 布尔（不带截止时间本身）。密码插件在验密前、短信/邮箱插件在账号可用性判定中把它与既有 `locked` 并列拒绝（错误码同为 `USER_IS_LOCKED`）。跳转型插件不查视图，故 `LoginServiceImpl.finishFirstAuth` 的成功前置检查增加同一判定兜底（经域服务 `isTemporarilyLocked(userId)`）。解锁动作清截止时间并清计数，不触碰管理员锁定标记。

### D6 最后管理员守卫挂在写截止时间瞬间

域内写锁定前调 `identity-hub-permission-api` 的 `RoleService.isLastPlatformAdminHolder`：为真则不写截止时间并清计数（本次仍按失败处理）。理由：守卫语义已存在且集中在 permission 域（`PlatformAdminProtection`），自动锁定路径是归档设计已标记的必挂点；管理员手动锁定路径（admin 层）保持现状不变。

### D7 门户自助设密复用同一收口，不做会话撤销

门户端点在 sso-impl 的 PortalController 增加：凭会话取当前用户，已有密码者先验旧密（`verifyPassword` 返回 MATCHED 或 PASSWORD_EXPIRED 均视为旧密正确——过期语义下旧密知识仍是证明），无密码者免验；之后统一走 `setPassword`（强度+过期计算）。备选否决：改密后调用 `revokeAllForUser`（会连当前会话一起踢下线且与现行管理员重置不撤销会话的行为不一致），本步接受"改密不踢既有会话"的已知限制，与重置密码现状一致。

### D8 管理端策略页的取值契约

admin 服务只做 HTTP 映射与 schema 校验（遵 module-structure 既有裁法）：GET 返回策略视图（含服务端实际值），PUT 提交整组策略由域服务整组校验。界面档位由当前表达式与预设比对推导（编辑即变自定义）；建号表单移除初始密码字段，后端 `CreateUserCommand.password` 保持可空、重置密码端点不变。

## Risks / Trade-offs

- [任意正则的匹配成本/ReDoS] → 仅平台管理员可保存表达式且先编译校验，`setPassword` 设 256 长度上限并只做全匹配；风险限于受控管理面。
- [缓存计数在多实例下依赖共享缓存] → 生产强制 Redis（既有基线），memory 仅单机开发；计数丢失被接受，已落库截止时间不受影响。
- [最后持有者守卫与写锁定非同一事务存在竞态窗口] → 窗口内双路同时达阈的概率极低且后果可由管理员解锁恢复（解锁不要求被锁者先登录）；接受并登记为已知限制。
- [验证码失败路径新增一次账号查询] → 仅失败时发生，量级与现有失败处理相同；抽象上不改变成功路径性能。
- [默认 6 位可能拒绝存量测试/初始化短口令] → 种子哈希直写绕过收口不受影响；实现阶段同步修正经收口的测试口令。
- [改密不撤销既有会话] → 与现行重置行为一致；会话级强制下线留待会话策略步统一处理。

## Migration Plan

开发期无存量发布环境：`schema.sql` 追加 `ud_setting` 建表（`CREATE TABLE IF NOT EXISTS` 附唯一键），全新库直接生效，存量开发库重建即可；不写策略种子行，键缺失走代码默认值。回滚 = 回滚本变更代码提交后重建开发库；已写入的 `password_expired_time`/`account_locked_deadline` 值在回滚代码下被忽略。

## Open Questions

- 各数值段的页面预填建议值（建议：有效期 90 天、失败窗口 10 分钟、阈值 5 次、锁定时长 30 分钟）与三档预设正则的最终措辞——属可延迟参数，apply 阶段在管理页与测试中定稿，不影响已定规格与任务拆分。
