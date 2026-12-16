# saml-application-plugin Specification

## Purpose

定义 identity-hub 作为 SAML 2.0 IdP 的应用插件能力：发布 IdP metadata，校验 SP 通过 HTTP-Redirect 发起的 AuthnRequest，登录完成后以 HTTP-POST 下发签名 SAMLResponse，并支持由 identity-hub 直接发起的 IdP-initiated 登录。

## Requirements

### Requirement: SAML 应用必须通过独立应用插件注册

系统 SHALL 以应用插件标识 `saml` 提供 SAML IdP 能力。SAML 应用实例 MUST 以 SP entityID 作为 `applicationPluginInstanceKey`；宿主 MUST 只按插件标识与实例键做等值查找，MUST NOT 解释 `SAMLRequest`、`RelayState` 或断言字段。仅新增插件依赖与已启用应用实例 MUST 足以启用授权入口。

#### Scenario: 已注册 SAML 应用发起授权

- **WHEN** 请求访问 `/application/saml/authorize` 且携带的 SP entityID 对应一个已启用应用实例
- **THEN** 系统 MUST 把请求交给 SAML 应用插件处理
- **AND** MUST NOT 在宿主代码中解析 SAML 协议字段

#### Scenario: 未注册的 SAML 应用

- **WHEN** AuthnRequest 的 Issuer 没有对应已启用应用实例
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 回退到其他应用

### Requirement: 应用配置必须描述 ACS、NameID 与签名策略

每个 SAML 应用实例 MUST 提供 ACS 地址；MAY 配置 NameID 格式、NameID 属性来源、Audience 覆盖、是否签名 Response、SP 请求签名证书以及 SLO 地址（`sloUrl`）。SP 请求签名证书 MUST 为公钥证书材料，配置时 MUST 校验可解析，非法材料 MUST 拒绝该配置。NameID 属性来源 MUST 来自 `employeeNo`、`username`、`email` 或 `displayName`，MUST NOT 再接受旧的 `uuid`。配置缺失或非法时 MUST 拒绝授权，MUST NOT 回显配置内容。

#### Scenario: 合法配置

- **WHEN** 应用实例配置了合法 ACS、NameID 格式与属性来源
- **THEN** 系统 MUST 能据此校验 AuthnRequest 并生成断言

#### Scenario: ACS 缺失或非法

- **WHEN** 应用实例未配置 ACS 或 ACS 不是合法 URL
- **THEN** 系统 MUST 拒绝授权
- **AND** 错误响应 MUST NOT 包含应用配置原文

#### Scenario: 请求中的 ACS 与登记值不一致

- **WHEN** AuthnRequest 的 `AssertionConsumerServiceURL` 与应用实例登记的 ACS 不一致
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 创建登录态

#### Scenario: 旧 uuid 属性来源

- **WHEN** 应用实例配置的 NameID 属性来源仍为 `uuid`
- **THEN** 系统 MUST 拒绝该配置
- **AND** MUST NOT 提示使用 `employeeNo` 或其他受支持字段

#### Scenario: SLO 地址登记

- **WHEN** 应用实例配置了合法的 `sloUrl`
- **THEN** 登出响应 MUST 以该地址为回送目标
- **AND** 未配置时 MUST 回落到该实例的 ACS 地址

#### Scenario: SP 签名证书不可解析

- **WHEN** 应用实例配置的 SP 请求签名证书不是可解析的 X.509 公钥证书
- **THEN** 系统 MUST 拒绝该配置
- **AND** MUST NOT 回显证书原文以外的配置内容

### Requirement: IdP metadata 必须发布可被标准 SP 消费的端点与签名证书

系统 SHALL 提供 `GET /application/saml/metadata`，返回 SAML 2.0 EntityDescriptor。文档 MUST 包含 entityID、IDPSSODescriptor、签名证书、HTTP-Redirect SingleSignOnService、NameIDFormat，并 MUST 显式声明 `WantAuthnRequestsSigned`。文档 MUST 发布密钥集中所有可验签证书（`ACTIVE`、`NEXT`、`RETIRED`），`ACTIVE` 证书 MUST 排在第一位；`DISABLED` 与 `DESTROYED` 证书 MUST NOT 发布。文档 MUST NOT 包含私钥材料；文档 MUST 发布 SingleLogoutService，含 HTTP-Redirect 与 HTTP-POST 两种绑定，Location MUST 指向统一登出入口的 SAML 地址（`/application/saml/logout`）。

#### Scenario: SP 拉取 metadata

- **WHEN** 标准 SP 访问 `/application/saml/metadata`
- **THEN** 响应 MUST 是合法 SAML 2.0 metadata XML
- **AND** `SingleSignOnService` MUST 指向 `/application/saml/authorize`
- **AND** `ACTIVE` 签名证书 MUST 与当前断言签名密钥对应

#### Scenario: metadata 不泄露私钥

- **WHEN** 任何人访问 metadata
- **THEN** 响应 MUST NOT 包含私钥、密钥库口令或对称密钥

#### Scenario: 未发布 SLO

- **WHEN** SP 解析 metadata
- **THEN** 文档 MUST 包含 SingleLogoutService 的 HTTP-Redirect 与 HTTP-POST 两个端点
- **AND** 两端点 Location MUST 均指向 `/application/saml/logout`
- **AND** SP 的本地登出 MUST 能把 LogoutRequest 送到该端点终止 IdP 会话
- **AND** 仍在本次发布前缓存的旧 metadata（不含 SingleLogoutService）执行本地登出的 SP MUST 不被要求调用不存在的 SLO 端点，其下次拉取 MUST 得到含 SingleLogoutService 的文档

#### Scenario: 轮转期间发布多张证书

- **WHEN** 密钥集同时包含 `ACTIVE`、`NEXT` 与 `RETIRED` 密钥
- **THEN** metadata MUST 同时发布这些密钥的证书
- **AND** `ACTIVE` 证书 MUST 排在第一位

#### Scenario: 停用后移除证书

- **WHEN** 一把 SAML 密钥被停用或销毁
- **THEN** metadata MUST NOT 再发布该密钥的证书
- **AND** 其他可验签证书 MUST 保持可用

#### Scenario: 紧急轮转后只保留新证书

- **WHEN** 管理员执行紧急轮转
- **THEN** metadata MUST 立即只发布新 `ACTIVE` 证书及仍处于 `NEXT`/`RETIRED` 的证书
- **AND** 旧 `ACTIVE` 证书 MUST NOT 再出现

### Requirement: SP 发起的 AuthnRequest 必须通过 HTTP-Redirect 绑定校验

系统 SHALL 只接受 HTTP-Redirect 绑定且未签名的 AuthnRequest。插件 MUST 解码 `SAMLRequest`，校验 Version、ID、IssueInstant、Destination、Issuer 与 ACS，并 MUST 原样保留 `RelayState` 供 Response 回传。任一校验失败 MUST 拒绝授权且 MUST NOT 创建登录态。

#### Scenario: 合法 AuthnRequest

- **WHEN** SP 通过 HTTP-Redirect 发送合法 AuthnRequest，Issuer 与 ACS 均对应已登记应用
- **THEN** 系统 MUST 创建绑定该应用的登录态
- **AND** MUST 保存 AuthnRequest ID 与 `RelayState` 供登录完成使用

#### Scenario: Destination 不匹配

- **WHEN** AuthnRequest 的 Destination 不是当前 identity-hub 的 SAML SSO 地址
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 创建登录态

#### Scenario: 过期或缺少 ID

- **WHEN** AuthnRequest 缺少 ID，或 IssueInstant 超出允许的时间窗口
- **THEN** 系统 MUST 拒绝授权
- **AND** MUST NOT 创建登录态

#### Scenario: 不支持的绑定

- **WHEN** SP 以 HTTP-POST 或非 Redirect 方式提交 AuthnRequest
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 回退到其他绑定

#### Scenario: 签名 AuthnRequest

- **WHEN** AuthnRequest 携带 `Signature` 或 `SigAlg` 参数
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态

#### Scenario: 不支持的认证语义

- **WHEN** AuthnRequest 要求强制重新认证、被动认证或非 HTTP-POST 响应绑定
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态

### Requirement: 登录完成必须下发签名 SAMLResponse

登录完成时，插件 MUST 生成 SAMLResponse 并以 HTTP-POST 绑定回送登记 ACS。Response MUST 包含成功状态、Issuer、Destination、Subject NameID、Audience、条件时间窗口与认证语句；SP 发起时 MUST 回填 `InResponseTo`。Assertion MUST 使用 IdP 签名密钥签名；配置要求时 Response 也 MUST 签名。`RelayState` 存在时 MUST 原样回传。

#### Scenario: SP 发起登录完成

- **WHEN** 登录完成且本次流程来自 SP 发起的 AuthnRequest
- **THEN** 系统 MUST 生成带 `InResponseTo` 的签名 SAMLResponse
- **AND** MUST 以 POST 表单回送 ACS
- **AND** 标准 SP MUST 能通过签名、Audience 与 `InResponseTo` 校验

#### Scenario: IdP 发起登录完成

- **WHEN** 登录完成且本次流程由 identity-hub 直接发起
- **THEN** 系统 MUST 生成不含 `InResponseTo` 的签名 SAMLResponse
- **AND** MUST 以 POST 表单回送登记 ACS

#### Scenario: 应用在登录期间被停用

- **WHEN** 登录完成时应用实例已被停用或删除
- **THEN** 系统 MUST NOT 生成 SAMLResponse
- **AND** MUST NOT 建立新的应用会话

### Requirement: IdP 发起必须通过直接入口完成且不依赖 AuthnRequest

系统 SHALL 支持 `GET /application/saml/authorize?sp=<SP entityID>` 作为 IdP 发起入口。该入口 MUST 按 SP entityID 解析已启用应用，MUST 使用应用登记的 ACS 作为回跳目标，MAY 接受可选 `RelayState`。缺少或未知 `sp` 参数时 MUST 拒绝。

#### Scenario: IdP 直接发起

- **WHEN** 浏览器访问携带已登记 `sp` 的 IdP 发起入口
- **THEN** 系统 MUST 创建绑定该应用的登录态
- **AND** 登录完成后 MUST 向该应用 ACS 下发未请求响应

#### Scenario: 缺少 sp

- **WHEN** 访问 IdP 发起入口但没有 `SAMLRequest` 也没有 `sp` 参数
- **THEN** 系统 MUST 拒绝请求
- **AND** MUST NOT 创建登录态

#### Scenario: 未知 sp

- **WHEN** `sp` 参数没有对应已启用应用实例
- **THEN** 系统 MUST 拒绝请求
- **AND** MUST NOT 回退到其他应用

### Requirement: 签名密钥必须持久化并可跨重启复用

系统 SHALL 通过宿主提供的 `ApplicationPluginStateService` 持久化 SAML IdP 签名密钥集，状态键 MUST 为 `pluginId=saml`、`scope=global`、`stateKey=saml-idp-signing`。密钥集 MUST 支持 `NEXT`、`ACTIVE`、`RETIRED`、`DISABLED` 与 `DESTROYED` 状态，同一时间 MUST 只有一把 `ACTIVE` 私钥用于签名。首次启动时如无状态 MUST 生成 RSA 2048 自签密钥与证书；后续启动与所有实例 MUST 复用同一密钥集。私钥 MUST NOT 出现在响应、日志或 metadata 中。插件 MUST NOT 直接访问数据库。该密钥集是 IdP/租户级签名身份，MUST NOT 随应用实例增删、停用或重建而变化。

#### Scenario: 首次启动生成密钥

- **WHEN** 插件首次在没有 `saml-idp-signing` 状态的状态存储上启动
- **THEN** 系统 MUST 生成 RSA 2048 密钥与自签证书并持久化为单 key 的密钥集
- **AND** metadata 与断言签名 MUST 使用该 `ACTIVE` 密钥

#### Scenario: 重启复用密钥

- **WHEN** 插件在已有 `saml-idp-signing` 状态的状态存储上重启
- **THEN** metadata 中的证书 MUST 保持不变

#### Scenario: 私钥不外泄

- **WHEN** 检查 metadata、错误响应与应用日志
- **THEN** MUST NOT 出现私钥材料或密钥库口令

#### Scenario: 并发首次启动

- **WHEN** 多个应用实例同时首次启动且都没有签名密钥
- **THEN** `putIfAbsent` MUST 只允许一个实例写入密钥集
- **AND** 其他实例 MUST 读取并使用已写入的密钥集
- **AND** 所有实例发布的 metadata 证书 MUST 相同

#### Scenario: 应用实例增删不改变签名密钥

- **WHEN** 管理员创建、停用、删除或重建 SAML 应用实例
- **THEN** 全局 `saml-idp-signing` 密钥集 MUST 保持不变
- **AND** 已发布的 metadata 证书 MUST NOT 因此变化

#### Scenario: 插件不直接访问数据库

- **WHEN** 检查 `application-plugin-saml` 的源码与构建依赖
- **THEN** MUST NOT 包含 JDBC、`DataSource`、SQL 或 `saml_idp_signing_key` 表访问
- **AND** 持久密钥集 MUST 只通过 `ApplicationPluginStateService` 读写

#### Scenario: SAML 与 OIDC 签名密钥隔离

- **WHEN** SAML 与 OIDC 同时需要签名密钥
- **THEN** SAML MUST 使用 `stateKey=saml-idp-signing`
- **AND** OIDC `id_token` MUST 使用自己的签名密钥
- **AND** 两者 MUST NOT 共用私钥材料

#### Scenario: 密钥轮换

- **WHEN** 管理员通过签名密钥管理接口执行轮转并激活新密钥
- **THEN** 轮转 MUST 先生成 `NEXT` 并在 metadata 中发布其证书
- **AND** 激活后新签发的断言 MUST 使用新的 `ACTIVE` 密钥
- **AND** 原 `ACTIVE` MUST 转为 `RETIRED`
- **AND** metadata MUST 同时包含新旧证书
- **AND** 管理员 MUST 可以在宽限期后停用旧密钥

#### Scenario: 紧急轮转立即替换 ACTIVE

- **WHEN** 管理员执行紧急轮转
- **THEN** 新 `ACTIVE` 密钥 MUST 立即用于签发断言
- **AND** 旧 `ACTIVE` MUST 转为 `DISABLED` 并从 metadata 移除
- **AND** 旧密钥签发的断言在到期前仍可能在已缓存 metadata 的 SP 上通过验签

#### Scenario: 停用与销毁后不再签名

- **WHEN** 一把 SAML 密钥被停用或销毁
- **THEN** 该密钥 MUST NOT 用于签发新的断言
- **AND** 其证书 MUST NOT 出现在 metadata 中

#### Scenario: 旧单密钥格式不再支持

- **WHEN** 插件启动时读取到旧版 `{privateKey, certificate}` 单密钥状态
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 迁移旧格式或静默生成新密钥
- **AND** 运维 MUST 删除旧状态或重建数据库后才能启动

#### Scenario: 损坏的密钥集不得静默换钥

- **WHEN** 持久化密钥集 JSON 无法解析或校验失败
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 静默生成新密钥替换损坏状态

### Requirement: NameID 与用户属性必须按配置映射

系统 SHALL 支持 `unspecified`、`emailAddress`、`persistent` 与 `transient` NameID 格式。`unspecified` MUST 使用配置的属性来源（`employeeNo`、`username`、`email` 或 `displayName`）；`emailAddress` MUST 使用邮箱；`persistent` MUST 使用稳定工号 `employee_no`；`transient` MUST 每次登录生成新的不可关联值。断言 MUST 包含工号和主部门/全部部门编码属性，MUST NOT 包含数字用户 ID 或数字部门 ID。

#### Scenario: 默认 employeeNo NameID

- **WHEN** 应用配置 NameID 格式为 `unspecified`、属性来源为 `employeeNo`
- **THEN** NameID MUST 等于登录用户的工号
- **AND** 示例 SP MUST 能据此映射到本地用户

#### Scenario: 默认 username NameID

- **WHEN** 应用配置 NameID 格式为 `unspecified`、属性来源为 `username`
- **THEN** NameID MUST 等于登录用户的用户名
- **AND** 示例 SP MUST 能据此映射到本地用户

#### Scenario: emailAddress NameID

- **WHEN** 应用配置 NameID 格式为 `emailAddress`
- **THEN** NameID MUST 等于用户邮箱

#### Scenario: persistent NameID

- **WHEN** 同一用户多次以 `persistent` 格式登录同一应用
- **THEN** NameID MUST 保持稳定
- **AND** MUST 等于用户的 `employee_no`

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和一个或多个兼职部门
- **THEN** 断言 MUST 包含 `employeeNo`
- **AND** MUST 包含主部门编码 `deptCode`
- **AND** MUST 包含包含主部门和兼职部门的 `deptCodes`
- **AND** MUST NOT 包含数字用户 ID 或数字部门 ID

### Requirement: SP 接入必须通过真实标准 SP 验证

系统 SHALL 在管理员已创建或由 sample 初始化数据提供与 `login-boot-sample` 的 Spring Security SAML SP 配置匹配（entityID 与 ACS）的应用实例时，能与该 SP 完成真实登录。SP 只通过配置接入，不修改其 Java 代码。SP 发起与 IdP 发起两种流程 MUST 都能完成，且 SP 的 `/api/me` MUST 返回登录用户。基础 `data.sql` MUST NOT 提供演示 SAML 应用；sample 初始化数据 MAY 提供匹配实例，且 MUST 只在显式启用 sample 环境时写入。

#### Scenario: SP 发起联调成功

- **WHEN** identity-hub 与示例 SP 均已启动且已登记匹配的应用实例，浏览器从示例 SP 的 SAML 入口发起登录并完成 identity-hub 登录
- **THEN** 示例 SP MUST 通过签名、Audience、Destination 与 `InResponseTo` 校验
- **AND** `/api/me` MUST 返回 `admin`

#### Scenario: IdP 发起联调成功

- **WHEN** identity-hub 已有登录会话，浏览器访问 IdP 发起入口
- **THEN** 示例 SP MUST 接受未请求响应并建立会话
- **AND** `/api/me` MUST 返回 `admin`

#### Scenario: 基础种子不含演示 SAML 应用

- **WHEN** 操作者只执行基础初始化
- **THEN** `application_plugin_instance` MUST NOT 包含与 `login-boot-sample` 匹配的演示 SAML 应用
- **AND** 管理员 MAY 通过管理端手工创建

#### Scenario: sample 种子提供匹配实例

- **WHEN** 操作者执行 sample 初始化
- **THEN** MUST 写入 entityID 与 ACS 均与 `login-boot-sample` 配置一致的 SAML 应用实例
- **AND** 应用准入 MUST 允许 sample 演示用户完成登录

### Requirement: 敏感协议材料不得泄露

系统 MUST NOT 在错误消息或应用日志中输出 `SAMLRequest`、`SAMLResponse`、`RelayState`、断言内容、私钥或密钥库口令。错误消息 MUST 只包含归一化原因。

#### Scenario: AuthnRequest 校验失败

- **WHEN** AuthnRequest 因请求格式、ACS、Destination 或时间校验失败而被拒绝
- **THEN** 错误响应 MUST NOT 回显 `SAMLRequest` 原文
- **AND** 应用日志 MUST NOT 包含完整 `SAMLRequest` 或 `RelayState`

#### Scenario: 登录完成失败

- **WHEN** 生成 SAMLResponse 过程中发生配置或签名错误
- **THEN** 响应 MUST NOT 包含 SAMLResponse 或断言内容
- **AND** 日志 MUST 只记录归一化错误

### Requirement: SP 发起的 SAML 登出必须校验 LogoutRequest 并回复 LogoutResponse

系统 SHALL 支持 SP 以 HTTP-Redirect 或 HTTP-POST 绑定把 LogoutRequest 送到 `/application/saml/logout`。插件 MUST 安全解码 XML 并校验 Version、ID、IssueInstant 时间窗口、NotOnOrAfter、Destination 与 Issuer 对应已启用实例。LogoutRequest 携带签名时 MUST 按下述分级处理：应用配置了 SP 签名证书的，签名 MUST 验签通过才可进入归属判定，验签失败 MUST 拒绝且 MUST NOT 终止会话；未配置证书的，带签名请求 MUST 明确拒绝（无可信公钥不得静默接受）。无签名请求按未验签进入归属判定。任一校验失败 MUST 拒绝且 MUST NOT 终止 IdP 会话。校验通过时 MUST 生成 LogoutResponse（回填 InResponseTo、回带 RelayState）作为终止后回跳指令发回 SP 的 SLO 地址（未登记 `sloUrl` 时回落 ACS），响应绑定 MUST 与请求绑定一致。

#### Scenario: Redirect 绑定合法 LogoutRequest 完成登出

- **WHEN** SP 以 HTTP-Redirect 绑定发送合法 LogoutRequest 且 SessionIndex 与当前 IdP 会话一致
- **THEN** 系统 MUST 终止 IdP 登录会话
- **AND** MUST 以 Redirect 绑定回送 Success 状态的 LogoutResponse 并回带 RelayState

#### Scenario: POST 绑定合法 LogoutRequest 完成登出

- **WHEN** SP 以 HTTP-POST 绑定发送合法 LogoutRequest 且 SessionIndex 与当前 IdP 会话一致
- **THEN** 系统 MUST 终止 IdP 登录会话
- **AND** MUST 以 POST 表单回送 LogoutResponse 到 SP 的 SLO 地址

#### Scenario: Destination 不匹配被拒绝

- **WHEN** LogoutRequest 的 Destination 不是当前 SAML 登出地址
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: 过期请求被拒绝

- **WHEN** LogoutRequest 的 IssueInstant 超出允许窗口或 NotOnOrAfter 已过期
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: 配置证书后签名无效的 LogoutRequest 被拒绝

- **WHEN** 应用已配置 SP 签名证书但 LogoutRequest 的签名验签失败
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: 签名 LogoutRequest 不被静默接受

- **WHEN** 应用未配置 SP 签名证书且 LogoutRequest 携带 `Signature`/`SigAlg` 参数或 XML 内含 `Signature` 元素
- **THEN** 系统 MUST 明确拒绝该请求
- **AND** MUST NOT 终止 IdP 登录会话

#### Scenario: Issuer 未登记被拒绝

- **WHEN** LogoutRequest 的 Issuer 没有对应已启用应用实例
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 回退到其他应用或终止会话

#### Scenario: 登出失败不泄露协议材料

- **WHEN** LogoutRequest 因格式、时间或签名形态被拒绝
- **THEN** 错误响应与日志 MUST NOT 包含 `SAMLRequest` 原文
- **AND** MUST NOT 包含 `RelayState` 值

### Requirement: SAML 登出状态码必须反映会话归属判定

会话归属 MUST 以 LogoutRequest 的 SessionIndex 与当前会话标识比对为强绑定依据；SessionIndex 缺失时才以 NameID 比对兜底，且仅当该 NameID 格式可确定复算（persistent、emailAddress 或 unspecified 按配置属性源）、与当前用户一致、**且该兜底所依据的请求已经通过签名校验**时才视为归属一致。未通过签名校验的 LogoutRequest 无论 NameID 是否命中，MUST 先经用户确认（确认前不得终止）。归属一致或浏览器已无 IdP 会话时，LogoutResponse 状态 MUST 为 Success；会话存在但归属不一致或请求未验签时 MUST 先经用户确认，确认后终止当前会话且 LogoutResponse 状态 MUST 为 PartialLogout。

#### Scenario: SessionIndex 命中回 Success

- **WHEN** LogoutRequest 的 SessionIndex 等于当前会话标识
- **THEN** LogoutResponse MUST 为 Success 状态
- **AND** 系统 MUST 终止该 IdP 会话

#### Scenario: 无 SessionIndex 时按可复算 NameID 命中回 Success

- **WHEN** LogoutRequest 未带 SessionIndex、NameID 与当前用户按其格式确定计算的值一致，且该请求已通过签名校验
- **THEN** LogoutResponse MUST 为 Success 状态

#### Scenario: 未签名请求以可复算 NameID 命中也不得静默终止

- **WHEN** LogoutRequest 未通过签名校验、未带 SessionIndex，且 NameID 的确定计算值与当前用户一致
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后系统 MUST 终止当前会话并以 PartialLogout 状态回复 SP

#### Scenario: 归属不一致先确认后回 PartialLogout

- **WHEN** 当前 IdP 会话存在但 LogoutRequest 的 SessionIndex 与 NameID 均不匹配当前会话
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后 MUST 终止当前会话并以 PartialLogout 状态回复 SP

#### Scenario: 已无会话时重复登出回 Success

- **WHEN** 浏览器已无 IdP 会话且收到合法 LogoutRequest
- **THEN** 系统 MUST 以 Success 状态回复 SP
- **AND** MUST NOT 返回错误
