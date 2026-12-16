# Tasks

## 1. OAuth2/OIDC scope 全链路执法（M24）

- [x] 1.1 授权 scope 子集校验：OAuth2 与 OIDC 授权入口在解析后与应用配置 `scopes` 做子集校验（缺省取默认清单，OIDC 保留 openid 必含），超出抛 `invalid_scope` 且不建登录态；共享校验落 oauth2 support 层（M25 允许边内复用）
- [x] 1.2 换码传播：`OAuth2TokenEndpointService` 从已消费授权码的 protocolData 读已授予 scope（解析失败回退默认清单）传入 `issueAccessToken`，两插件 token 响应回带 `scope`
- [x] 1.3 声明过滤表落地：userinfo 与 id_token 附加声明共用同一 scope→声明映射（profile/email/phone 分组）；空 scope 存量 token 按仅 sub 失败关闭
- [x] 1.4 测试：授权越界 scope 拒绝、码内 scope 传播到 token 记录、token 响应含 scope、userinfo 按授予过滤（openid-only 只回 sub）、id_token 未授予 profile 不含附加声明
- [x] 1.5 样本对齐：核对 `sample/sample-data.sql` 与 spdemo 实际所需 scope/声明，补齐种子 scope 清单并在活体验证时以 userinfo 实测为准

## 2. 验证码失败与账号锁定解耦 + 目的地频控（M23）

- [x] 2.1 两插件删除未认证失败向 `AuthenticationFailureRecorder` 的上报（目的地不符与口令错两分支）；密码插件上报不变；确认成功登录路径的锁定计数重置语义不受影响（宿主完成侧核查）
- [x] 2.2 挑战存储新增按目的地失败窗口计数（HMAC 键、原子累加、1 小时 TTL、阈值复用实例 `maxAttempts`、成功清零）；校验前先查窗口达阈值即泛化拒绝
- [x] 2.3 目的地键材料收口：邮箱/手机的 lastSent、日计数、窗口计数等缓存键统一走 `CacheKeyHasher.hmac`（含既有裸值/弱哈希键的迁移：新键新计数，旧键自然过期）
- [x] 2.4 测试：目的地不符不再产生锁定上报（mock recorder verify never）、他人触发失败不锁账号、窗口达阈值后拒绝且文案泛化、成功后计数清零、两插件同构用例

## 3. 审计标识摘要化（M8）

- [x] 3.1 净化器：`loginStateId`/`traceId` 改存 SHA-256 摘要（与查询侧共用同一摘要函数，放在 audit-impl 内部单一工具）；detail 敏感键清单补两键（如未含）
- [x] 3.2 查询侧：审计查询服务按两标识过滤时先摘要入参再查仓储；视图映射（AuditEventView 出处）掩码为前 8 + … + 后 4
- [x] 3.3 测试：入队后存储值为摘要且不等于原文、按原文精确查询仍命中、列表/详情响应为掩码（断言原文不出现）
- [x] 3.4 schema 确认两列 VARCHAR(128) 与索引对 64 字符摘要的兼容（无需改表结构；开发库删库重建验证）

## 4. 批量判定与门户图标去全量（M6/M21）

- [x] 4.1 仓储批量：实例 `IN` 查询（含禁用）与准入行按实例集合批量查询并在服务层分组；空集合短路
- [x] 4.2 决策服务改批量装载（一次实例 + 一次分组准入行），内置主体仅在请求含管理端时懒装载
- [x] 4.3 祖先装载仓储实现改逐层批量 `IN` 取行（接口不变），补层级批量等价性测试
- [x] 4.4 门户图标改单项路径：按 ID 查实例（不存在/禁用/系统类统一不存在）+ `canAccess` 单项判定，再取自定义图或默认图
- [x] 4.5 默认图标进程内缓存（两份 PluginDefaultIcons 同改，字节+摘要一次加载）；门户前端图标加懒加载；重跑 `npm run build` 提交产物
- [x] 4.6 测试：批量调用次数断言（实例/准入各 1 次、祖先层数与旧结果等价）、图标单项解析不触全量列表、未准入统一不存在不泄露

## 5. SAML SP 请求签名完整校验

- [x] 5.1 配置面：`SamlApplicationConfig` + 解析器 + `schema.json` 新增可选 `spSigningCertificate`（PEM，配置期校验可解析为 X.509 公钥证书，非法报既有配置错误）
- [x] 5.2 Redirect 绑定验签：按 spec 顺序以表单编码重建签名原文验 `Signature` 参数；POST 绑定以 OpenSAML SignatureValidator 验 XML 签名。解析结果携带内部已验签标记
- [x] 5.3 分级处置：配证书+有签名验错必拒；配证书无签名按未验签降级；未配证书带签名维持拒绝。登出 NameID 兜底恢复条件为已验签（状态码规格不变）
- [x] 5.4 AuthnRequest 同分级（有签名必验、验错必拒、无签名照常受理）
- [x] 5.5 测试：自签向量（Redirect 签名验过/篡改拒、POST XML 签名验过/篡改拒）、无证书带签名拒绝、无签名降级先确认、已验签 NameID 兜底静默终止回归
- [x] 5.6 样本对齐：核查 spdemo 是否发签名请求；发则把其证书写入 sample 种子配置走已签路径，不发则保持无证书配置并在验证记录中注明

## 6. 登记与验证

- [x] 6.1 `docs/Bug修复跟踪.md` 更新：BUG-074/076/089/091/092 状态由暂缓改已修复并补验证；BUG-107 中 SAML 完整验签部分同步更新（其余余项维持暂缓）
- [x] 6.2 全量验证：`openspec validate` 通过；`mvn verify` 含测试全绿（带测试 MySQL；Testcontainers 跳过项明示）；前端构建通过
- [x] 6.3 活体联调：sample 三端栈重启后 `scripts/saml-live-e2e.ps1` 通过；OIDC 链路复跑并断言 userinfo 按 scope 过滤后的实际声明（openid-only 与全授予两种口径）
