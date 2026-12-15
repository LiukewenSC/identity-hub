# 短信验证码插件

插件标识：`system_plugin_sms_code`  
默认实例：`sms-code`  
认证类型：`INLINE`，第一步认证  
模块：`authentication-plugin-sms-code`

当前只实现本地开发用的 `mock` 发送通道。它不会真正发送短信，而是把验证码写入仓库根目录下的 `data/sms-outbox/`，供本地联调读取。真实短信提供商后续通过实现 `SmsCodeSender` 接入，认证流程、登录状态机、前端页面和轨迹消费都不需要修改。

---

## 1. 当前 Mock 模式：验证码在哪里取

### 1.1 登录流程

1. 打开登录页：`http://localhost:9001/frontend/login/`
2. 选择 **短信认证源示例（本地MOCK）**。
3. 输入本地测试手机号：`13900000003`（对应演示账号 `kewen`）。
4. 点击 **Send Code**。页面会显示统一提示「If this phone number is registered, a verification code has been sent.」，避免通过发送结果判断手机号是否存在。
5. 在仓库根目录读取最新 outbox 文件：

```powershell
Get-ChildItem data/sms-outbox/*.txt |
  Sort-Object LastWriteTime -Descending |
  Select-Object -First 1 |
  Get-Content
```

Bash / Git Bash：

```bash
ls -t data/sms-outbox/*.txt | head -1 | xargs cat
```

6. 文件中的 `code=...` 就是验证码，填入页面完成登录。

### 1.2 统一凭据提交

最终提交走统一认证端点：

```text
POST /api/bff/v2.0/public/authenticate/sms-code/authenticate
```

```json
{
  "traceId": "trace-1",
  "credential": {
    "type": "verification_code",
    "values": {
      "destination": "13900000003",
      "code": "123456"
    }
  }
}
```

`send_verification_code` 仍作为独立的发送端点。旧 `validate_verification_code` 端点已删除，最终提交统一走 `authenticate`。

统一端点由宿主调用 `CredentialAuthenticationPlugin.authenticate`，验证码插件通过默认实现把 `values.destination` / `values.code` 转换为 `VerifyVerificationCodeRequest`；凭据类型和必填字段校验都在插件侧完成。

### 1.3 outbox 文件格式

文件名：

```text
data/sms-outbox/<epochMillis>-<traceId>.txt
```

内容示例：

```text
phone=13900000003
code=123456
expiresAt=1796632398
traceId=6a4a4a07703146ee8530b307174220e6

Your login verification code is 123456. It expires in 5 minutes.
```

说明：

- 验证码明文只出现在这个本地文件里；不会进入响应体、应用日志或数据库。
- 数据库 `sms_code_challenge` 只保存验证码哈希（以及手机号、尝试次数、时间戳等挑战元数据），不保存验证码明文。
- `data/sms-outbox/` 已加入 `.gitignore`，不要提交。
- 联调结束后可以删除整个目录：

```powershell
Remove-Item -Recurse -Force data/sms-outbox
```

### 1.3 为什么没有生成文件

手机号格式合法但用户目录中不存在时，发送阶段返回统一成功，但不会创建挑战、不会写文件（防止枚举本地账号）。前端因此只显示中性提示，不提示「已发送到该号码」。

以下情况会直接返回错误：

| 错误码 | 原因 |
|---|---|
| `INVALID_PHONE_NUMBER` | 手机号不是中国大陆 11 位格式 |
| `SMS_SEND_FAILED` | mock 文件写入失败，或后续真实通道发送失败 |
| `SMS_SEND_LIMIT_EXCEEDED` | 单手机号或实例每日上限耗尽 |
| `VERIFICATION_CODE_RESEND_TOO_SOON` | trace 或手机号冷却中 |
| `VERIFICATION_CODE_INVALID` | 验证码错误、缺失或已消费 |
| `VERIFICATION_CODE_EXPIRED` | 验证码过期 |
| `VERIFICATION_CODE_ATTEMPTS_EXCEEDED` | 错误尝试次数超限 |

---

## 2. 本地运行与测试

### 2.1 构建与启动

```bash
mvn -q -DskipTests package
java -jar sso-server/target/sso-server-0.0.1-SNAPSHOT.jar --login-demo.admin-token=dev-token
```

管理后台：`http://localhost:9001/frontend/admin/`  
管理令牌：`dev-token`

### 2.2 测试

只跑短信插件及依赖：

```bash
mvn -pl authentication-plugin-sms-code -am test
```

跑全部模块：

```bash
mvn test
```

前端改动后重新构建：

```bash
cd frontend
npm install
npm run build
```

### 2.3 前端路由

| 路由 | 渠道 |
|---|---|
| `/frontend/login/#/email-code` | 邮箱验证码 |
| `/frontend/login/#/sms-code` | 短信验证码 |

两个路由共用 `frontend/src/views/VerificationCodeForm.vue`，只是文案、输入类型和提示不同。

---

## 3. 配置字段

管理端创建或编辑 `system_plugin_sms_code` 实例时，按 schema 展示以下字段。schema 位置：

```text
authentication-plugin-sms-code/src/main/resources/META-INF/authentication-plugin/system_plugin_sms_code/schema.json
```

| 字段 | 必填 | 默认值 | 说明 |
|---|---|---|---|
| `deliveryMode` | 否 | `own` | `own` 使用实例 mock 通道；`notification` 复用 `system_notify_sms` 当前启用实例 |
| `provider` | own 模式必填 | `mock` | 发送通道；当前仅 `mock`；notification 模式隐藏 |
| `phoneRegion` | 否 | `CN` | 当前仅中国大陆 11 位手机号；两种模式均保留 |
| `codeLength` | 否 | `6` | 4-10 位数字 |
| `codeTtlSeconds` | 否 | `300` | 验证码有效期 |
| `resendIntervalSeconds` | 否 | `60` | 同一 trace 重发冷却 |
| `phoneResendIntervalSeconds` | 否 | `60` | 同一手机号重发冷却 |
| `maxPerPhonePerDay` | 否 | `5` | 单实例内单手机号每日上限 |
| `dailySendLimit` | 否 | `50` | 单实例全局每日上限 |
| `maxAttempts` | 否 | `5` | 错误尝试上限 |
| `messageTemplate` | 否 | 内置英文模板 | 必须包含 `{code}`，可含 `{minutes}` |

补充说明：

- 每日限额按 UTC 天统计，并按 `authentication_plugin_instance_id` 隔离。
- 手机号冷却跨实例生效，避免通过新建实例绕过。
- 手机号会去掉空格、连字符、括号和 `+86`/`86` 前缀，再按 `^1[3-9]\d{9}$` 校验。
- 用户目录中非空手机号必须唯一；已有数据库升级前先执行根 README 的重复手机号检查 SQL。

### 3.1 通知复用模式

`deliveryMode=notification` 时：

- 使用系统通知中 `system_notify_sms` 当前启用的唯一实例发送，认证源不再读取 `provider`。
- `phoneRegion` 仍由认证插件用于查询本地账号前的手机号归一化；`messageTemplate` 仍由认证插件渲染正文。
- 实际 provider 与通知实例的 `phoneRegion` 由短信通知插件解释；v1 通知侧只支持 `mock` 和 `CN`。
- 验证码写入 `data/notification-sms-outbox/`，不再写 `data/sms-outbox/`。
- 没有启用短信通知实例时返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`，不会回退到 mock。
- 从 `notification` 切回 `own` 时需要重新选择 `provider`。

---

## 4. 之后接入真实短信通道

### 4.1 扩展点

发送通道的唯一扩展点是：

```java
public interface SmsCodeSender {
    void send(SmsCodePluginConfig config, SmsCodeMessage message);
}
```

`SmsCodeMessage` 已经包含发送所需信息：

```java
public record SmsCodeMessage(
        String phone,      // 规范化后的手机号
        String code,       // 验证码明文
        long expiresAt,    // 过期时间，epoch 秒
        String traceId,    // 认证轨迹
        String body        // 按 messageTemplate 渲染后的正文
) {}
```

`SmsCodePlugin` 负责轨迹绑定、用户查询、账号状态、限流、验证码哈希、尝试次数和一次性消费。Sender 只负责把短信发出去，不参与认证判断。

`deliveryMode=notification` 时走 `SmsCodeNotificationSender` 桥接端口，由独立桥接模块委托宿主通知服务；真实 provider 优先在通知插件中扩展，避免在认证插件里重复实现发送逻辑。

### 4.2 新增一个 Sender

以 textbee 为例：

1. 新建 `TextbeeSmsCodeSender implements SmsCodeSender`。
2. 使用 `message.phone()`、`message.body()` 调用提供商 API。
3. 成功返回；任何网络、认证或提供商错误统一抛：

```java
throw new AuthenticationPluginException(
        PluginErrorCode.SMS_SEND_FAILED, "SMS_SEND_FAILED");
```

4. 不要把验证码、API Key、完整手机号或提供商原始响应写进日志、异常消息或响应体。
5. 设置连接和读取超时，避免慢调用长时间占用请求线程。

`SmsCodePlugin` 已经处理了“发送失败时删除刚写入的挑战”，Sender 不需要自己清理数据库状态。

### 4.3 选择 Sender

当前 `SmsCodePluginAutoConfiguration` 固定创建 `MockSmsCodeSender`。接入多个 provider 时，推荐两种方式：

**方式 A：工厂/策略（推荐）**

```text
SmsCodePlugin
   |
   v
SmsCodeSenderResolver -- provider --> TextbeeSmsCodeSender
                                   --> AliyunSmsCodeSender
                                   --> MockSmsCodeSender
```

- 保留 `SmsCodeSender` 接口不变。
- 在自动装配中注册所有 Sender Bean，例如 `Map<String, SmsCodeSender>`。
- 根据 `SmsCodePluginConfig.getProvider()` 选择实现。
- 未知 provider 按配置非法处理，不要回退到 mock。

**方式 B：provider 专属插件模块**

如果某个提供商的配置字段很多、模板规则差异大，可以拆成独立插件模块，例如 `system_plugin_aliyun_sms`。代价是认证源列表会出现多个短信入口；适合提供商差异大到不值得共用配置的情况。

### 4.4 扩展配置和 schema

1. 在 `schema.json` 的 `provider.options` 增加新选项，例如：

```json
{"value": "textbee", "label": "textbee (own Android phone)"}
```

2. 增加 provider 私有字段，例如：

```json
{
  "key": "textbeeApiKey",
  "label": "textbee API Key",
  "type": "text",
  "required": false,
  "secret": true,
  "help": "只写字段；留空表示保留原值"
}
```

3. 在 `SmsCodePluginConfig` 中解析新字段，并只在 `provider` 匹配时校验必填。
4. 密钥字段必须：

- `secret: true`
- 不声明默认值
- 管理详情只返回已配置状态
- 不进入版本库、日志或响应

当前 schema 不支持“按 provider 条件必填”，所以 provider 私有字段在 schema 中先设为可选，由 `SmsCodePluginConfig` 在发送时做最终校验。如果 provider 数量继续增加，再考虑拆分插件模块。

### 4.5 中国短信提供商的模板限制

阿里云、腾讯云等国内短信要求：

- 短信签名（`signName`）提前报备；
- 短信正文模板（`templateCode`/`templateId`）提前审核；
- 验证码变量通常是 6 位数字；
- 发送时只能传模板参数，不能直接发任意自由文本。

因此真实通道的配置通常需要：

```text
signName
templateCode
templateParamName（例如 code）
```

`messageTemplate` 只适用于 textbee、webhook、mock 这类自由文本通道。接入模板短信时，`SmsCodeMessage.body()` 仍会生成，但 Sender 可以只使用 `message.code()` 填充模板参数。

另外，腾讯云自 2025-09-18 起不再支持个人自用签名，个人认证用户发国内短信需要企业资质或“他用签名”授权；阿里云也要求实名和签名/模板审核。个人开发者优先考虑自带 Android 手机 + SIM 的 textbee 或 sms-gate.app。

### 4.6 限流和成本

接入真实通道后，建议按提供商额度调整：

- textbee 免费额度约 300 条/月、50 条/天；
- 国内云短信约 0.04-0.05 元/条；
- 保持 `maxPerPhonePerDay` 和 `dailySendLimit`，避免被刷；
- 生产环境还需要在网关层增加 IP 限流、CAPTCHA 或风控；当前插件只做手机号和实例维度限额。

### 4.7 测试真实 Sender

1. Sender 单测使用本地假 HTTP 服务，断言请求方法、路径、Header、JSON 字段和超时配置，不访问真实网络。
2. 插件测试继续注入假 `SmsCodeSender`，不要依赖真实短信。
3. 管理面测试加载新 schema，断言 provider 选项、字段和 secret 规则。
4. 联调阶段再用提供商沙箱或自己的测试号码发一条真实短信，并检查：

- 响应和日志没有验证码、密钥或完整手机号；
- 数据库只有哈希；
- 发送失败时挑战被删除；
- 冷却、尝试次数、一次性消费仍然生效。

### 4.8 回滚

真实通道出问题时，把实例的 `provider` 改回 `mock` 或禁用 `sms-code` 实例即可。认证流程、前端和数据库结构都不需要回退；`sms_code_challenge` 表可以保留。

---

## 5. 代码结构

```text
authentication-plugin-sms-code/
├── pom.xml
└── src/main/
    ├── java/com/cu/sso/plugin/sms/
    │   ├── SmsCodePlugin.java                 认证流程与限流
    │   ├── SmsCodePluginConfig.java           实例配置解析
    │   ├── SmsCodeChallenge.java              挑战模型
    │   ├── SmsCodeChallengeRepository.java    挑战仓储接口
    │   ├── JdbcSmsCodeChallengeRepository.java
    │   ├── SmsCodeGenerator.java              随机数字码
    │   ├── SmsCodeHasher.java                 盐 + SHA-256 + 常量时间比较
    │   ├── PhoneNumberNormalizer.java         中国大陆手机号规范化
    │   ├── SmsCodeSender.java                 发送通道扩展点
    │   ├── SmsCodeMessage.java                待发送内容
    │   ├── MockSmsCodeSender.java             本地 outbox
    │   └── SmsCodePluginAutoConfiguration.java
    └── resources/META-INF/
        ├── authentication-plugin/system_plugin_sms_code/schema.json
        └── spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

挑战状态：

验证码挑战不落数据库，由插件写入宿主 scoped cache，并按 TTL 过期；`send_count` 在重发时累加，保证重发也计入每日限额。

---

## 6. 安全约束

- 验证码明文只允许出现在 mock outbox 文件中；数据库、响应、日志、异常消息都不出现。
- 验证码使用 `SecureRandom` 生成，随机盐 + SHA-256 存储，常量时间比较，一次性消费。
- 验证码有效期取 `min(codeTtlSeconds, 轨迹剩余有效期)`。
- 发送失败时删除刚创建的挑战，避免留下永远收不到码的状态。
- 管理详情不返回原始 attributes 或密钥明文。
- 错误消息不拼接完整手机号、验证码、密钥或提供商原始响应。
- 不要把真实 API Key、签名密钥或验证码提交到版本库。

---

## 7. 常见问题

**Q：点击 Send Code 成功，但没有 outbox 文件？**  
检查手机号是否已注册、是否在冷却期、是否达到每日上限。未注册手机号会统一成功但不会发送。

**Q：验证码在哪里？**  
`data/sms-outbox/` 下最新 `.txt` 文件的 `code=` 字段。

**Q：为什么收不到真实短信？**  
当前 `provider=mock`，不会调用运营商。接入真实 Sender 后才能发真短信。

**Q：管理端保存配置报 `INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG`？**  
检查 `codeLength` 是否在 4-10、`codeTtlSeconds` 是否在 30-3600、`maxAttempts` 是否在 1-10，以及 `messageTemplate` 是否包含 `{code}`。

**Q：启动时报手机号唯一索引创建失败？**  
已有数据库存在重复非空手机号。先执行根 README 的重复检查 SQL，清理重复数据后重启。

**Q：如何重置本地演示数据？**  
停止服务，删除并重建 MySQL 开发数据库（`DROP DATABASE identity_hub; CREATE DATABASE identity_hub ...`），同时清理 `data/sms-outbox/`，再启动。种子会重新写入演示账号和认证源实例。
