# Design

## Context

邮箱验证码已经落地，并留下了渠道无关的 `VerificationCodeAuthenticationPlugin` 与两个通用端点。短信验证码可以复用同一套宿主编排、轨迹校验、前端完成流程和错误映射，差异集中在：

- 目标标识从邮箱变为手机号，需要规范化并保证用户目录中非空手机号唯一。
- 发送通道从 SMTP 变为可替换的短信通道；当前没有真实提供商，先用 mock 通道把流程跑通。
- 短信按条计费，需要比邮箱更严格的发送频率与每日额度保护。
- 宿主两个验证码请求 DTO 仍以 `email` 命名目标字段，需要泛化。

见 `proposal.md` 了解动机，见 `specs/sms-code-authentication-plugin/spec.md` 了解行为契约。

## Goals / Non-Goals

**Goals:**

- 新增可独立装配的短信验证码插件，认证流程不修改登录状态机、轨迹消费与会话建立。
- 用 `SmsCodeSender` 隔离发送通道；本次只实现 mock，真实提供商后续以新 Sender 接入。
- 手机号规范化、唯一约束、验证码哈希、TTL、重发冷却、尝试次数、一次性消费与每日限额完整可用。
- 邮箱与短信共用一套前端验证码表单和完成认证流程。
- mock 通道不把验证码写进日志、响应或数据库，只写本地忽略目录。

**Non-Goals:**

- 不实现 textbee、webhook、阿里云、腾讯云等真实短信 Sender；只保留接口与配置扩展点。
- 不支持国际号码；本次固定中国大陆 11 位手机号，后续再切 E.164。
- 不实现短信模板管理、签名申请、发送回执、失败重试队列或短信余额查询。
- 不实现账号管理、手机号变更、自动建号或短信作为第二因素。
- 不把邮箱插件重构成共享验证码库；本次复制其挑战逻辑，保持插件独立。

## Decisions

### D1: 新增独立插件模块，而不是扩展邮箱插件

新增 `authentication-plugin-sms-code`，插件标识 `system_plugin_sms_code`，实例标识 `sms-code`。模块内包含：

```text
authentication-plugin-sms-code/
  SmsCodePlugin
  SmsCodePluginConfig
  SmsCodeChallenge / SmsCodeChallengeRepository / JdbcSmsCodeChallengeRepository
  SmsCodeGenerator / SmsCodeHasher
  SmsCodeSender / SmsCodeMessage / MockSmsCodeSender
  PhoneNumberNormalizer
  SmsCodePluginAutoConfiguration
  META-INF/authentication-plugin/system_plugin_sms_code/schema.json
  META-INF/spring/...AutoConfiguration.imports
```

理由：插件 ID、实例配置、schema、私有表和 Sender 都独立，邮箱插件保持稳定；认证源列表可以分别展示“Email Login”和“SMS Login”。备选方案是做一个通用通知验证码插件，用 `channel` 选择邮箱/短信/方糖，但三者的目标标识语义不同（邮箱、手机号、SendKey），合并会让配置和身份定位都变复杂，不采用。

挑战逻辑从邮箱插件复制，不抽公共模块。理由：插件之间保持零耦合，复制量约 300 行；等第三个验证码渠道（例如方糖）出现、重复真正成为负担时再抽 `verification-code-support`。备选方案是现在就抽公共模块，但会同时改动已验证的邮箱插件，风险和收益不匹配。

### D2: `SmsCodeSender` 抽象 + mock 优先

```text
SmsCodePlugin
   | sendCode / verifyCode
   v
SmsCodeSender (interface)
   +-- MockSmsCodeSender      -> data/sms-outbox/*.txt
   +-- (later) TextbeeSender  -> api.textbee.dev
   +-- (later) WebhookSender  -> 任意 HTTP 网关
   +-- (later) Aliyun/Tencent -> 模板短信
```

`SmsCodeSender` 接收当前实例配置和 `SmsCodeMessage`（规范化手机号、消息正文），失败统一抛 `AuthenticationPluginException(SMS_SEND_FAILED)`。插件不感知具体提供商。

`MockSmsCodeSender` 行为：

- 默认目录 `./data/sms-outbox/`，目录不存在时创建。
- 每次发送写一个文件 `{epochMillis}-{traceId}.txt`，内容包含规范化手机号、验证码明文、过期时间和 traceId。
- 文件写入失败时抛 `SMS_SEND_FAILED`；`SmsCodePlugin` 捕获后删除刚写入的挑战，避免留下永远收不到码的状态。
- 不打印验证码，不把验证码放进响应；明文只存在于本地忽略文件。

备选方案：固定开发验证码（例如 `123456`）实现简单，但会绕过随机码、哈希和一次性消费的真实路径；写控制台日志会违反“验证码不得进日志”；写数据库再用调试接口读取会扩大泄露面。均不采用。

### D3: 宿主 HTTP 契约泛化为 `destination`

`SendVerificationCodeRequest` 与 `ValidateVerificationCodeRequest` 的目标字段从 `email` 改为 `destination`，`AuthenticateController` 直接把 `destination` 交给既有 `AuthenticationCompletionService`。前端邮箱表单和 `login.js` 同步改为发送 `destination`。

理由：SPI 的 `VerificationCodeRequest` 已经使用 `destination`，HTTP 层继续叫 `email` 会让短信插件收到语义错误的字段；新增 `phone` 字段则会出现两个同义字段，宿主还要选择。备选方案是保留 `email` 作为兼容别名，本次不做：仓库内只有一个前端，直接改干净；如果以后有外部客户端，再在 DTO 中接受 `email` 回退。

这是一次 **BREAKING** 的请求体字段变更，后端与前端必须一起发布。

### D4: 手机号规范化与唯一约束

本次固定中国大陆手机号：

- `PhoneNumberNormalizer.normalize` 去掉空格、连字符、括号；去掉 `+86` 或 `86` 国家码前缀；要求结果为 11 位且匹配 `^1[3-9]\d{9}$`。
- 校验失败抛 `INVALID_PHONE_NUMBER`，不调用发送通道。
- 查询用户前先规范化；`ud_account.phone` 和种子数据统一存 11 位规范形式。
- `user-directory` 增加部分唯一索引：

```sql
CREATE UNIQUE INDEX IF NOT EXISTS idx_ud_account_phone
    ON ud_account(phone) WHERE phone IS NOT NULL;
```

理由：`UserDirectory.findByPhone` 返回 `Optional`，重复手机号会让登录映射到任意账号；邮箱已有同类唯一索引。备选方案是 E.164 全量存储，但现有种子和登录映射都是 11 位，迁移成本大于收益；国际号码留到后续变更。

规范化放在插件而不是用户目录：用户目录只负责按规范值查询，输入清洗属于渠道适配。账号管理或种子写入方必须写入规范值。

### D5: 挑战状态、事务与限流

新增 `sms_code_challenge` 表，结构对齐 `email_code_challenge`：

```sql
CREATE TABLE IF NOT EXISTS sms_code_challenge (
    trace_id TEXT PRIMARY KEY,
    authentication_plugin_instance_id TEXT NOT NULL,
    phone TEXT NOT NULL,
    code_salt TEXT NOT NULL,
    code_hash TEXT NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL,
    last_sent_at INTEGER NOT NULL,
    consumed_at INTEGER,
    send_count INTEGER NOT NULL DEFAULT 1,
    FOREIGN KEY (trace_id) REFERENCES auth_trace(trace_id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_sms_code_challenge_instance_phone_last_sent
    ON sms_code_challenge(authentication_plugin_instance_id, phone, last_sent_at);
CREATE INDEX IF NOT EXISTS idx_sms_code_challenge_instance_created_at
    ON sms_code_challenge(authentication_plugin_instance_id, created_at);
```

- 验证码有效期取 `min(codeTtlSeconds, 轨迹剩余有效期)`。
- 数据库只保存随机盐和 SHA-256(salt || ":" || code)；比较使用 `MessageDigest.isEqual`。
- 校验成功用单条 `UPDATE ... WHERE consumed_at IS NULL AND expires_at > now` 原子消费；失败用单条 `UPDATE` 累加尝试次数，达到上限时同时写 `consumed_at`。
- 仓储使用宿主 `DataSource` 创建的 `JdbcClient`，不裸取连接，保证与轨迹回填共享事务。

限流顺序（已注册手机号）：

1. 同一 trace 的 `resendIntervalSeconds` 冷却。
2. 同一手机号的 `phoneResendIntervalSeconds` 冷却；该冷却跨实例生效，避免通过新建实例绕过。
3. 同一实例内同一手机号的 `maxPerPhonePerDay` 每日上限。
4. 当前实例的 `dailySendLimit` 全局每日上限。
5. 生成验证码并调用 Sender。

每日统计按 UTC 天（`now / 86400`）计算，并用 `authentication_plugin_instance_id` 隔离，避免多个短信实例互相消耗限额；`send_count` 在重发时累加，保证重发也计入限额。冷却错误复用 `VERIFICATION_CODE_RESEND_TOO_SOON`，每日上限使用 `SMS_SEND_LIMIT_EXCEEDED`。

未注册手机号沿用邮箱插件的反枚举策略：发送阶段返回统一成功和冷却秒数，不创建挑战、不调用 Sender；校验阶段按验证码错误拒绝。账号锁定/未启用/归档仍返回明确错误码，与邮箱插件保持一致。

### D6: 插件配置与 schema

`SmsCodePluginConfig.fromJson` 从实例 `auth_plugin_attributes` 解析：

| 字段 | 默认值 | 说明 |
|---|---|---|
| `provider` | 必填 | 当前仅 `mock`，后续扩展 |
| `phoneRegion` | `CN` | 当前仅 `CN`，后续扩展 |
| `codeLength` | `6` | 4-10 位数字 |
| `codeTtlSeconds` | `300` | 30-3600 秒 |
| `resendIntervalSeconds` | `60` | 同一 trace 冷却 |
| `phoneResendIntervalSeconds` | `60` | 同一手机号冷却 |
| `maxPerPhonePerDay` | `5` | 单手机号每日上限 |
| `dailySendLimit` | `50` | 实例全局每日上限 |
| `maxAttempts` | `5` | 错误尝试上限 |
| `messageTemplate` | 内置英文模板 | 必须包含 `{code}`，可含 `{minutes}` |

`messageTemplate` 在发送前替换 `{code}` 与 `{minutes}`；缺少 `{code}` 视为配置非法。未来阿里云/腾讯云使用预审核模板时，消息正文由模板 ID 和参数决定，`messageTemplate` 只对 mock/webhook 等自由文本通道生效。

schema 只暴露当前可用字段：`provider`（select，当前只有 mock）、`phoneRegion`（select，CN）、验证码参数、消息模板。`mockOutboxDir` 不作为管理字段，固定默认目录，避免管理员填写任意文件路径。`secret` 字段规则由宿主 schema 解析器统一处理；本次没有密钥字段，后续真实 Sender 增加 `apiKey`/`secret` 时必须标记 `secret: true` 且不给默认值。

schema 不支持“按 provider 条件必填”，所以未来 provider 私有字段先在 schema 中设为可选，由 `SmsCodePluginConfig` 在发送时按 provider 校验；如果 provider 数量增多、配置复杂度上升，再考虑拆成 provider 专属插件模块。

### D7: 前端共用验证码表单

把 `EmailCodeForm.vue` 泛化为 `VerificationCodeForm.vue`，通过路由 props 传入渠道配置：

```js
{ path: '/email-code', component: VerificationCodeForm, props: { channel: 'email' } }
{ path: '/sms-code', component: VerificationCodeForm, props: { channel: 'sms' } }
```

渠道配置只影响标题、目标字段标签、输入类型、占位符和提示文案；发送/校验 API、冷却倒计时、`finishFirstAuth`、`fetchResult`、CSRD 跳转完全共用。`sendVerificationCode` / `validateVerificationCode` 的参数从 `email` 改为 `destination`。

理由：两个渠道的两步交互完全同构，复制表单会产生 260 行重复；共用组件也保证以后方糖等渠道只需要加一份文案配置。备选方案是复制 `EmailCodeForm`，实现快但维护成本高，不采用。

### D8: 种子实例与已有数据库

在 `data.sql` 新增独立 seed key `auth-instances-sms-v1` 的插入块：

```sql
INSERT OR IGNORE INTO authentication_plugin_instance (...)
SELECT 'auth_uuid_sms_code', 'sms-code', 'system_plugin_sms_code',
       'SMS Code Login', 5, 1, 5,
       '{"provider":"mock","phoneRegion":"CN","codeLength":6,...}',
       'phone'
WHERE NOT EXISTS (SELECT 1 FROM seed_state WHERE seed_key = 'auth-instances-sms-v1');
```

不复用 `auth-instances-v1`：已有数据库已经记录了该 key，复用会导致短信实例永远不插入；独立 key 也保持“删除种子实例后重启不复活”的既有语义。`display_order=5`，SAML 保持 4。

### D9: 错误码与宿主映射

在 `PluginErrorCode` 与宿主 `ErrorCode` 增加：

- `INVALID_PHONE_NUMBER`：手机号格式非法，不调用发送通道。
- `SMS_SEND_FAILED`：Sender 网络、认证或提供商失败；响应不包含原始错误。
- `SMS_SEND_LIMIT_EXCEEDED`：单手机号或实例每日上限耗尽。

插件在发送阶段抛 `AuthenticationPluginException`，在校验阶段返回 `AuthResult.failure`；宿主沿用 `resolveErrorCode` 按 wire code 映射，未识别时退化为 `AUTHENTICATION_FAILED`。`GlobalExceptionHandler` 只记录映射后的错误码，不记录异常消息，避免提供商原始错误进入日志。

### D10: 安全与隐私

- 验证码明文只允许出现在 mock outbox 文件中；数据库、响应、日志、异常消息都不出现。
- `data/sms-outbox/` 加入 `.gitignore`；README 说明该目录只用于本地联调，联调后可删除。
- 验证码使用 `SecureRandom` 生成、随机盐 + SHA-256 存储、常量时间比较、一次性消费、尝试次数上限。
- 实例配置从 `auth_plugin_attributes` 读取；列表与公开响应不返回 attributes；管理详情只返回 `secretStates`。
- 错误消息不拼接完整手机号、验证码、密钥或提供商响应体。
- 每日限额与冷却降低短信轰炸和额度耗尽风险；本次不引入 IP 限流或 CAPTCHA，生产部署需要另行补充。

## Risks / Trade-offs

- [mock 通道被误用于非开发环境] → schema 标签与 README 明确标注“local development only”；种子只用于演示；真实部署必须显式选择真实 provider。
- [outbox 文件泄露验证码] → `data/sms-outbox/` 加入 `.gitignore`；不写日志/响应；文档提示联调后清理。
- [手机号唯一索引在已有重复数据上创建失败] → 上线前执行重复检查 SQL；发现重复先人工合并或清空；演示库无重复。
- [`email` → `destination` 是破坏性字段变更] → 后端与前端同版本发布；如有外部客户端，后续增加 `email` 兼容回退。
- [schema 不能条件必填 provider 私有字段] → 本次只有 mock；未来真实 provider 由插件配置解析器校验，必要时拆分插件模块。
- [UTC 日界与本地午夜不一致] → 文档说明；限额是保护性上限，不要求精确按本地自然日结算。
- [复制邮箱挑战逻辑带来重复代码] → 接受短期重复；第三个验证码渠道出现时再抽公共模块。
- [没有 IP 限流/CAPTCHA，仍可能被刷] → 本次只做手机号与实例级限额；生产前补充边缘限流。

## Migration Plan

1. 先在目标数据库执行重复手机号检查；有重复则先清理，再创建 `idx_ud_account_phone`。
2. 发布 `authentication-plugin-core` 与宿主错误码新增（枚举追加，向后兼容）。
3. 后端与前端同时发布 `destination` 字段变更；重新构建 `frontend` 静态产物。
4. 在根 `pom.xml` 与 `sso-server/pom.xml` 加入新模块依赖；启动时插件自动装配并创建 `sms_code_challenge`。
5. 新 seed key 在已有数据库插入 `sms-code` 实例；全新数据库同时获得邮箱、短信实例。
6. 验证：`mvn test`；启动后登录页出现 SMS Code Login；用 `13900000003` 发送验证码；从 `data/sms-outbox/` 读取验证码；完成 `finish_first_auth` 与 `fetch_result`；确认日志和响应无验证码。
7. 回滚：移除 `sso-server` 对新模块的依赖与种子实例，回退 DTO/前端；`sms_code_challenge` 表可保留或删除，不影响其他插件。seed key 保留但不再产生实例。

## Open Questions

- 第一个真实短信 provider 选 textbee 还是通用 webhook，取决于是否有可长期在线的 Android 手机；该选择不影响本次插件结构，只影响后续新增的 Sender 与 schema 字段。
