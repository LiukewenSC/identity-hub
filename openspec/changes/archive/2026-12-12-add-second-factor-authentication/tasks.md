# Tasks

## 1. 插件契约层

- [x] 1.1 `AuthTraceView` 增加 `expectedUserId` 组件并同步契约层全部构造点；验证：`mvn -pl :authentication-plugin-core -am test` 通过且第一步视图该字段为空的行为有测试覆盖
- [x] 1.2 `LocalAccountLookup` 增加按数字 ID 查询，宿主 `LocalAccountLookupAdapter` 委托用户目录实现并映射为既有账号视图；验证：适配器单测覆盖命中（返回绑定联系方式且无口令材料）与未命中（空结果）并通过
- [x] 1.3 `AuthenticationPluginErrors` 新增 `DESTINATION_NOT_BOUND` 错误定义（失败分类）；验证：契约模块测试通过
- [x] 1.4 `VerificationCodeAuthenticationPlugin` 默认适配层改为：轨迹携带预期身份时 `destination` 可缺省（`code` 仍必填），无预期身份时维持必填拒绝；验证：契约测试新增"第二步缺地址转交插件"与"第一步缺地址被拒绝"两例并通过

## 2. 宿主登录编排

- [x] 2.1 `LoginState` 增加第二步要求快照字段，`createLoginState` 从宿主应用实例记录读出 `requireSecondAuth` 写入快照；`AuthTrace` 增加 `expectedUserId` 并由 `PluginParamsConverter` 投影到视图；验证：登录服务单测覆盖快照写入与开始后改开关不影响进行中登录
- [x] 2.2 `LoginFlowEngine.needStep2Authn()` 改为三段判定（应用快照要求、绑定会话第二步来源），`LoginSession` 增加第一步/第二步来源字段并在新建与复用分支正确写入；验证：`LoginFlowEngine` 单测覆盖"无要求跳过、会话已完成跳过、其余停留第二步"三例并通过
- [x] 2.3 `LoginService` 增加第二步列表/发起/完成逻辑：仅第二步阶段可用、`supportSecondAuth()` 筛选并排除第一步实例、写入白名单、轨迹携带预期身份、完成时三方等式与既有归属/轮次/白名单校验后以 CAS 推进；`undoStep1Authn` 增加清除 `bindSessionId`；验证：服务单测覆盖排除、非白名单拒绝、身份不一致拒绝、回退后旧轨迹失效与绑定清除并通过
- [x] 2.4 `LoginAuthController` 暴露 `list_second_authns`、`begin_second_auth`、`finish_second_auth` 三个端点（完成端点带 CSRF，与第一步一致）；验证：接口测试覆盖三端点的阶段守卫与完成推进并通过

## 3. 短信验证码插件第二步

- [x] 3.1 `SmsCodePlugin.supportSecondAuth()` 改为 `true`，更新插件单测断言；验证：`mvn -pl :authentication-plugin-sms-code -am test -Dtest=SmsCodePluginTest` 通过
- [x] 3.2 `sendCode` 第二步分支：按预期 ID 查账号、忽略客户端地址、用绑定手机号归一化发码，账号不可用返回既有状态错误码、未绑定返回 `DESTINATION_NOT_BOUND` 且不走静默成功，并保留轨迹绑定与全部限流；验证：插件单测新增直发成功、异地址被忽略、未绑定显式失败、状态不可用四例并通过
- [x] 3.3 `verifyCode` 第二步分支：不要求传入地址，以挑战固化号码校验并断言解出账号 ID 等于预期 ID，只提交验证码的凭据可成功，第一步行为（含空白地址拒绝与防枚举静默成功）保持不变；验证：插件单测新增第二步成功、身份不一致拒绝，并回归第一步既有用例全绿

## 4. 邮箱验证码插件第二步

- [x] 4.1 `EmailCodePlugin.supportSecondAuth()` 改为 `true`，更新插件单测断言；验证：`mvn -pl :authentication-plugin-email-code -am test -Dtest=EmailCodePluginTest` 通过
- [x] 4.2 `sendCode` 第二步分支与 `verifyCode` 第二步分支按邮箱镜像短信的绑定直发、忽略客户端地址、未绑定显式失败、身份断言逻辑实现，第一步行为保持不变；验证：插件单测新增第二步直发成功、未绑定失败、异地址被忽略、身份一致成功与不一致拒绝五例并通过

## 5. 应用实例字段与管理面

- [x] 5.1 中央脚本为 `application_plugin_instance` 增加 `require_second_auth` 列（默认关闭），同步应用实例 Entity/Bo 字段与种子（种子保持默认关闭）；验证：MySQL 测试 schema 初始化通过且宿主应用域测试全绿
- [x] 5.2 应用实例创建/修改/详情映射 `requireSecondAuth` 宿主字段（未提交默认关闭、不得进入插件配置值），管理端 DTO 与服务同步；验证：管理面接口测试覆盖创建默认、显式开启、修改关闭与详情返回并通过
- [x] 5.3 认证源插件目录项增加 `supportSecondAuth` 暴露；验证：目录接口测试断言短信插件为支持、密码插件为不支持并通过

## 6. 前端

- [x] 6.1 登录端：`api/login.js` 增加第二步三接口与回退封装；`LoginPage` 的 `WAIT_STEP2_AUTHN` 改为真实列表与选择并支持回退、空列表提示；验证码表单按 `query_steps` 阶段双模式运行（第二步隐藏地址输入、发送不带地址、凭据只含验证码、完成调用对应步骤接口）；验证：`npm run build` 成功且登录端产物重新生成并入库
- [x] 6.2 管理端：应用实例表单增加"要求第二步认证"开关并与详情回显打通，插件目录展示第二步支持标识；验证：`npm run build` 成功且管理端产物重新生成并入库

## 7. 集成验证

- [x] 7.1 全量校验：`mvn -q verify` 通过（DB/Redis 相关跳过按仓库既有规则区分环境跳过与真实失败），触及模块 `checkstyle:check` 通过；验证：命令退出码为 0 或仅环境跳过
- [x] 7.2 端到端手工验证（全新库启动 9001）：应用开启第二步后密码登录直达短信第二步、验证码发至绑定手机号（mock outbox 核对且页面无地址输入）并完成回跳；关闭开关时行为与现状一致；验证：全程可复现并记录关键现象
- [x] 7.3 端到端验证 SSO 与边界：仅密码会话访问开启应用只补第二步（不重做第一步）、已做第二步的会话直接放行、第一步与第二步同实例被排除、未绑定手机号显式失败后回退改选邮箱成功；验证：四种情形逐一可复现
- [x] 7.4 提案校验：`openspec validate add-second-factor-authentication` 通过；验证：命令输出无错误

## Workflow follow-up

- 完成代码评审后归档本变更，并核对语言规格增量已同步到主规格。
