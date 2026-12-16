# Proposal

## Why

变更1（`fix-security-and-correctness-findings`）已归档，但全量扫描中一批
协议行为与存储契约类问题当时移交本变更：OAuth2/OIDC 的 scope 只在授权时
打标却不校验、不传播，userinfo 无差别返回全部声明（含邮箱/手机）；验证码
失败按攻击者提交的目的地计入他人锁定计数，可临时锁死任意账号；审计把
登录态/轨迹标识明文落库并经视图返回；批量准入决策与门户图标仍是逐项
查库的 N+1/O(N²)；SAML 登出在变更1 只做了「未签名强制确认」的廉价收敛，
SP 请求签名校验（证书配置 + Redirect/POST 验签）尚未落地，NameID 兜底
因此一直不可用。工程仍处开发期、无兼容包袱，现在收口成本最低。

## What Changes

- **BREAKING** OAuth2/OIDC scope 全链路执法：授权请求 scope 必须为应用允许清单的子集（超出以 `invalid_scope` 拒绝；OIDC 必须含 `openid`），缺省时取应用默认 scope；授权码已保存的 scope 在换码时读出并写入 access token，token 响应回带 `scope`；userinfo 与 id_token 附加声明按已授予 scope 过滤（`profile` 解锁资料类声明、`email` 解锁邮箱、`phone` 解锁手机号，自定义声明 employee_no/dept_* 归入 profile 类），未授予的声明不再返回。样本 SP 的 scope 配置同步补齐 `phone` 等实际所需项或删去对应种子声明。
- **BREAKING** 验证码失败不再喂入账号锁定：邮箱/短信验证码插件停止把未认证失败（目的地不符、口令错误）上报账号锁定计数（消除「触发发码+错猜即可锁他人账号」），保留轨迹尝试上限；新增按目的地（HMAC 化键）的失败窗口计数与发送/校验频控，达阈值后在窗口内拒绝校验（错误文案保持泛化）；手机号/邮箱目的地作缓存键的材料由裸值/无盐哈希改 HMAC。成功校验重置该目的地失败计数。
- **BREAKING** 审计敏感标识哈希存储：`login_state_id`/`trace_id` 落库前做 SHA-256 摘要（列宽不变），视图层掩码展示；按原始标识的精确查询在查询侧先摘要再匹配（过滤能力不变，原文不再落库或经 API 返回）。开发期删库重建，无存量迁移。
- SAML SP 请求签名完整校验：应用配置新增可选的 SP 签名证书（schema.json 声明、`secret: false`）；Redirect 绑定校验查询签名、POST 绑定校验 XML 签名——配置了证书时签名存在但验签失败直接拒绝、无签名降级为不可信路径（登出必须先确认、NameID 兜底不生效）；未配置证书时维持变更1 的保守口径。验签通过的 LogoutRequest 恢复确定性 NameID 兜底（与 SessionIndex 强绑定并列），未验签维持强制确认。样本 SP 种子配置补其签名证书以便活体联调走已签路径。
- 批量准入决策去 N+1：实例与准入行改批量 `IN` 查询并在内存分组判定，部门祖先改逐层批量取行；内置主体仅在请求含管理端实例时装载。接口与结果语义不变。
- 门户图标去全量装载：图标端点改为单实例查询 + 单项准入判定（不再每次装载全部准入应用）；插件默认图标字节进程内缓存（随摘要做 ETag 既有路径不变）；前端图标改为懒加载。缩略图生成不在本变更（见 design 备选）。
- 顺带收口（同文件同类低危）：验证码挑战存储中目的地键的 HMAC 化（并入频控项）、OIDC 后置步骤失败耗授权码留孤儿 token 的归属注释与防御（若实现成本在界内，见 design）。

非目标：BUG-107 其余性能/结构低危（选择器全表扫描、S3 客户端关闭、本地路径符号链接、脚本口令命令行、Element Plus 分包、Resp 分层等）继续暂缓，触达对应代码时顺手处理，不在本变更开任务；application-plugin-oauth2 与 oidc 的既有兼容端点（`/oauth/token`、`/oidc/userinfo` 别名）行为不变，仅补齐 scope 执法；不引入新依赖。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `oauth2-application-plugin`: 授权码绑定增加已授予 scope；token 响应必须回带 scope；userinfo 必须按 token 的已授予 scope 过滤声明（无对应 scope 不返回该声明）。
- `oidc-application-plugin`: 授权请求 scope 必须为允许清单子集（`invalid_scope`）；码绑定的 scope 必须传播到 token 签发；id_token 附加声明与 userinfo 按已授予 scope 过滤。
- `email-code-authentication-plugin`: 验证码失败不得上报账号锁定计数；校验与发送受按目的地频控约束（窗口计数达阈值后拒绝，错误泛化）。
- `sms-code-authentication-plugin`: 同上（手机号目的地）；目的地缓存键材料必须 HMAC 化。
- `audit-log`: 登录态/轨迹标识必须摘要存储且视图掩码；按原文精确查询经查询侧摘要匹配。
- `saml-application-plugin`: 应用配置增加 SP 签名证书；Redirect/POST 请求签名校验规则与未验签降级；已验签 LogoutRequest 可用确定性 NameID 兜底，未验签不得静默终止。

（批量准入 M6 与门户图标 M21 为实现层去 N+1，结果语义与既有规格承诺一致，无需求变更，故不设 delta。）

## Impact

- Affected code: `plugins/application-plugin-oauth2`（授权解析、TokenEndpointService、UserInfoService、ProtocolSupport）、`plugins/application-plugin-oidc`（授权解析器、TokenService）；`plugins/authentication-plugin-email-code`、`plugins/authentication-plugin-sms-code`（失败上报、挑战存储与频控键）；`host/identity-hub-audit-impl` + `audit-api` + `relation/sql/schema.sql`（列语义不变、值形态变更）；`host/identity-hub-application-impl`（决策批量查询）与两仓储；`apps/identity-hub-portal-web`（图标解析、默认图缓存）与门户前端；`plugins/application-plugin-saml`（配置、schema.json、两绑定解析器、登出处置）与 `sample/sample-data.sql`（SP 证书与 scope 配置）。
- APIs: token 响应新增 `scope` 字段；userinfo/id_token 声明集合按 scope 收缩（已申请但无需的声明将消失，与既有消费者需回归）；登出/授权端点对「已配置证书但签名无效」由接受改为拒绝；审计视图标识字段由原文变掩码摘要。
- Dependencies: 无新增外部依赖（OpenSAML 既有、复用）；HMAC 材料复用缓存既有 `CacheKeyHasher`（插件挑战存储已在用缓存栈）。
- Data: 审计两列值形态变更（开发期删库重建，无迁移）；access token 记录新增 scope 值（缓存，无持久化负担）；SAML 应用配置新增可选字段，老配置无证书时行为与变更1 一致。
