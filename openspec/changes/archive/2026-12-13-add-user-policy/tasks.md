# Tasks

## 1. 数据库表与用户域策略配置服务

- [x] 1.1 在 `relation/sql/schema.sql` 新增 `ud_setting` 表（雪花主键、`setting_key` 唯一、`setting_value` 文本、毫秒时间戳、无外键），并同步 `DatabaseSchemaConventionTest` 的表清单（若枚举）；验证：全新测试 schema 下表可建且同键二次写入只留一行（仓储测试断言）。
- [x] 1.2 在 `identity-hub-user-directory-impl` 新增 `UdSettingEntity`/`UdSettingMapper`/`UdSettingRepository`（按键读、upsert、删）与 MyBatis 实现，沿用通知设置仓储的 upsert 语义；验证：仓储集成测试（`MySqlTestSchema`）覆盖插入、覆盖更新、按键删除。
- [x] 1.3 在 `identity-hub-user-directory-api` 新增 `UserPolicyService` 及策略视图/命令（密码表达式、有效期天数、失败窗口/阈值/锁定时长，0 表示关闭），在 impl 新增 `DefaultUserPolicyService`：键缺失返回代码默认值（表达式 `.{6,}`、其余数值 0），更新时整组校验（表达式可编译、数值∈[0,上限]）后单事务写入；验证：单测覆盖默认值、非法正则拒绝、越界数值拒绝、合法整组写入后可读回。
- [x] 1.4 在用户目录自动装配中注册设置仓储与策略服务 Bean；验证：自动装配测试断言上下文含策略服务单 Bean，`mvn -pl :identity-hub-user-directory-impl -am test` 通过。

## 2. 密码写入收口：强度校验、过期计算与过期判定

- [x] 2.1 新增口令错误定义（如 `PASSWORD_POLICY_VIOLATION`）与 `PASSWORD_EXPIRED` 结论：`PasswordVerificationResult` 枚举加 `PASSWORD_EXPIRED`，`DefaultPasswordCredentialManager.verifyPassword` 在哈希匹配后判过期并返回该结论（不匹配仍返回 `MISMATCHED`）；验证：管理器单测覆盖"匹配+过期→PASSWORD_EXPIRED、匹配+未过期/空→MATCHED、不匹配+过期→MISMATCHED"。
- [x] 2.2 强化 `setPassword`：先以策略表达式全匹配校验（长度上限 256），不合规抛策略错误且不写库；合规后同一事务写入哈希并重算 `password_expired_time`（启用时 now+天数（秒）、关闭时置空），经由仓储 upsert 同步更新过期列；验证：管理器单测覆盖弱口令拒绝、90 天后过期值约为 now+90d、关闭策略置空、失败不改原凭据。
- [x] 2.3 同步修正经收口设密的存量测试口令（短于 6 位或不合规者），种子哈希直写路径保持不变；验证：`mvn -pl :identity-hub-user-directory-impl -am test -Dtest=DefaultPasswordCredentialManagerTest,DefaultUserManagementTest` 通过。

## 3. 登录失败计数、自动锁定与解锁（用户域）

- [x] 3.1 在 `identity-hub-user-directory-api` 新增登录失败服务接口（记录失败、清零、是否临时锁定、解锁），impl 以 `PrefixedCache` 作用域缓存按用户窗口计数（首次失败定窗口过期，`increment` 保留原过期），阈值=0 时直接返回；补齐所需模块依赖（cache、permission-api）并在自动装配注册；验证：服务单测覆盖窗口内累计、窗口键复用同一过期、阈值 0 不计数。
- [x] 3.2 实现达阈锁定：计数达阈先查最后持有者守卫（`RoleService.isLastPlatformAdminHolder`），非守卫时经凭据仓储写 `account_locked_deadline`（now+锁定时长，秒）并清计数，守卫命中时不写截止时间并清计数；解锁清截止时间与计数且不触碰 `ud_user` 状态；验证：单测覆盖达阈锁定、最后持有者不锁定、解锁恢复、已锁定期间重复失败不延长截止时间。
- [x] 3.3 验证缓存丢失不解锁语义：截止时间落库后新建计数缓存实例仍能由 `isTemporarilyLocked` 判真；验证：服务单测以新计数存储实例复现该断言。

## 4. 插件契约与三个本地插件上报

- [x] 4.1 在 `authentication-plugin-core` 新增宿主回调 `AuthenticationFailureRecorder`（单方法上报用户数字 ID）、`PasswordVerificationOutcome` 增加 `PASSWORD_EXPIRED`、`AuthenticationPluginErrors` 增加 `PASSWORD_EXPIRED` 错误码、`LocalAccountView` 增加 `temporarilyLocked` 布尔；验证：契约视图测试（字段集合断言）与枚举数量断言更新后通过。
- [x] 4.2 密码插件：验密前查临时锁定→`USER_IS_LOCKED`；结论映射增加过期分支；仅 `MISMATCHED` 时上报失败后抛 `USER_ERROR_PASSWORD`；验证：`PasswordPluginTest` 覆盖锁定拒绝不验密、过期错误码、错密+过期仍通用错误、错密上报一次。
- [x] 4.3 短信/邮箱插件：在账号可用性判定中纳入 `temporarilyLocked`；验码不匹配分支按目标地址补查本地用户（查到才上报），过期/已消费/格式非法不上报；验证：两插件单测覆盖锁定拒绝、错码上报、码过期不上报、无此用户不上报。
- [x] 4.4 宿主适配器（authentication-impl）：`PasswordVerifierAdapter` 映射新增结论，`LocalAccountLookupAdapter` 填充临时锁定标记（经失败服务判定，视图不带截止时间），新增失败上报适配器转发到域服务并吞异常只记类名日志；同步三插件 AutoConfiguration 与构造器、三插件单测替身；验证：适配器单测及三模块 `mvn test` 通过，ArchUnit 边界测试仍绿。

## 5. SSO 内核集成与门户自助设密

- [x] 5.1 `AuthenticationCompletionService` 在凭据与跳转两条成功路径于轨迹 CAS 成功后按结果 userId 清零失败计数（清零失败只记日志不回滚成功）；验证：`AuthenticationCompletionServiceTest` 覆盖成功清零调用、清零异常不越轨迹 CAS 失败。
- [x] 5.2 `LoginServiceImpl.finishFirstAuth` 在账号状态检查段增加临时锁定兜底（与管理员锁定同错误码），覆盖跳转型来源成功但已锁定的情形；验证：`LoginFinishTransactionTest` 或 LoginService 相关测试覆盖已锁定外部来源被拒。
- [x] 5.3 门户自助设密端点（PortalController 下新增 POST）：凭会话取当前用户，无密码免验旧密、已有密码验旧密（MATCHED 或 PASSWORD_EXPIRED 均视为旧密正确），统一走 `setPassword`；未登录调用被拒绝；验证：控制器/服务测试覆盖无密设密、错旧密拒绝、过期旧密放行改密、未登录拒绝。
- [x] 5.4 门户前端新增设密/改密页面并接入端点，跑 `npm run build` 提交产物（outDir 入库路径）；验证：构建成功且门户以短信登入后可完成设密→密码登入（手工或集成记录）。

## 6. 管理端策略页、建号无密码与解锁

- [x] 6.1 `identity-hub-admin-web` 新增策略配置端点（GET/PUT）与用户解锁动作，service 只做映射与薄校验，整组校验与守卫压力留在域服务；验证：控制器测试覆盖获取策略、非法表达式整组拒绝、解锁调用域服务。
- [x] 6.2 admin 前端"账号策略"页实装：密码段（低/中/高预设单选=模板正则、自定义编辑、有效期天数；预填建议 90 天）与锁定段（窗口 10 分钟、阈值 5、锁定 30 分钟）可保存并回显服务端实际值，会话段只显示后续说明；`menu.js`/`router` 将该项设为 ready；验证：`npm run build` 成功，页面加载回显与服务端值一致（手工冒烟记录）。
- [x] 6.3 建号表单移除初始密码字段（后端保持可空）；用户详情只读展示过期时间与锁定截止时间并在锁定时提供二次确认的解锁操作；验证：前端构建通过，创建用户后详情显示无密码状态（手工冒烟记录）；后端 `UserAdminControllerTest` 相关用例通过。
- [x] 6.4 更新 `README.md` 中账号策略"规划中"表述为已实装（会话段除外）；验证：文档与页面状态一致。

## 7. 全量验证

- [x] 7.1 在仓库根执行 `mvn -q verify`；验证：全量构建（含 Enforcer/ArchUnit/Checkstyle）通过。
- [x] 7.2 执行 `openspec validate add-user-policy --strict`；验证：六份规格 delta 与四类制品校验通过。
- [x] 7.3 冒烟主链路：管理员无密建号→短信登入→门户设密→密码登入；连续错密达阈锁定→锁定期间拒绝→管理员解锁恢复；过期密码拒绝并提示 `PASSWORD_EXPIRED`；验证：本地起服手工记录通过（命令与结果留痕于变更验证说明）。

## Workflow follow-up

- 全部任务完成后走 `openspec-apply-change` 之外的归档流程：审查通过后归档本变更并同步主规格。
