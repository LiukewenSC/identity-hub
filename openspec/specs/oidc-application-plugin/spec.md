# oidc-application-plugin Specification

## Purpose

定义 OIDC 应用作为独立应用插件时的 discovery、JWKS、授权码、`id_token`、token、userinfo 与真实 SP 联调行为，使 identity-hub 可以作为标准 OIDC Provider 被外部 SP 接入。

## Requirements

### Requirement: OIDC Discovery 必须发布稳定 issuer 与端点

系统 SHALL 提供 `GET /.well-known/openid-configuration`。文档 MUST 包含与 SP 配置完全一致的 `issuer`，以及 `authorization_endpoint`、`token_endpoint`、`jwks_uri`、`userinfo_endpoint`、`end_session_endpoint`、`response_types_supported`、`subject_types_supported`、`id_token_signing_alg_values_supported`、`scopes_supported`、`grant_types_supported` 与 `token_endpoint_auth_methods_supported`。授权端点 MUST 指向主模块的通用应用授权入口，登出端点 MUST 指向主模块的通用登出入口（`/application/oidc/logout`）。

#### Scenario: SP 启动时拉取 Discovery

- **WHEN** OIDC SP 使用 `http://localhost:9001` 作为 issuer 拉取 discovery
- **THEN** 系统 MUST 返回合法 JSON
- **AND** `issuer` MUST 精确等于 `http://localhost:9001`
- **AND** 文档中的 token、JWKS 与 userinfo 地址 MUST 可访问

#### Scenario: Discovery 声明授权端点

- **WHEN** SP 读取 discovery 的 `authorization_endpoint`
- **THEN** 该地址 MUST 指向 `/application/oidc/authorize`
- **AND** SP 携带 OIDC 参数访问该地址时 MUST 进入通用应用授权流程

#### Scenario: Discovery 声明登出端点

- **WHEN** SP 读取 discovery 的 `end_session_endpoint`
- **THEN** 该地址 MUST 指向 `/application/oidc/logout`
- **AND** SP 退出时把浏览器送到该地址 MUST 能终止 IdP 登录会话

### Requirement: OIDC 授权请求必须校验 response_type、openid scope、nonce 与回调地址

系统 SHALL 只接受 Authorization Code 模式。授权请求 MUST 包含 `response_type=code`、`client_id`、已登记的 `redirect_uri`、包含 `openid` 的 `scope` 与 `nonce`；`scope` 的每个取值 MUST 属于该应用允许的 scope 清单。任一条件不满足时 MUST 拒绝授权，且 MUST NOT 创建登录态或签发授权码。

#### Scenario: 合法 OIDC 授权请求

- **WHEN** SP 携带 `response_type=code`、`scope=openid profile email`、`state`、`nonce` 与已登记回调地址发起授权
- **THEN** 系统 MUST 创建绑定该 OIDC 应用的登录态
- **AND** MUST 保留 `state`、`scope` 与 `nonce` 供登录完成使用

#### Scenario: 缺少 openid scope

- **WHEN** 授权请求的 `scope` 不包含 `openid`
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 签发 `id_token`

#### Scenario: scope 包含允许清单之外取值

- **WHEN** 授权请求的 `scope` 含该应用未登记的取值
- **THEN** 系统 MUST 以 `invalid_scope` 拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

#### Scenario: 缺少 nonce

- **WHEN** OIDC 授权请求没有携带 `nonce`
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态

#### Scenario: 回调地址未登记

- **WHEN** 授权请求的 `redirect_uri` 不在该 OIDC 应用的登记列表中
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 创建登录态或签发授权码

### Requirement: OIDC 授权码必须绑定 nonce、scope、客户端与用户

系统 SHALL 为每次 OIDC 登录完成签发一次性授权码，并设置短有效期。授权码 MUST 绑定客户端 ID、用户数字 ID、回跳地址、`state`、`scope` 与 `nonce`。兑换时 MUST 使用码内保存的 `scope` 签发 access token 并决定声明过滤，MUST NOT 以应用默认或空 scope 代替。授权码 MUST 在首次成功兑换后被消费，过期或重放 MUST 返回 `invalid_grant`。数字用户 ID MUST 只用于内部兑换关联，MUST NOT 进入对外声明。

#### Scenario: 合法兑换 OIDC 授权码

- **WHEN** SP 使用有效授权码、匹配的客户端凭据与回跳地址请求 token
- **THEN** 系统 MUST 消费该授权码
- **AND** MUST 使用签发时保存的 `nonce` 与 `scope` 生成 `id_token`

#### Scenario: 重放已消费的授权码

- **WHEN** SP 尝试再次使用已经兑换过的 OIDC 授权码
- **THEN** 系统 MUST 返回 `invalid_grant`
- **AND** MUST NOT 再次签发 token 或 `id_token`

#### Scenario: 授权码过期

- **WHEN** SP 在授权码有效期之后发起 token 兑换
- **THEN** 系统 MUST 返回 `invalid_grant`
- **AND** MUST NOT 返回任何令牌

### Requirement: OIDC Token 端点必须签发 access_token 与 id_token

系统 SHALL 提供 OIDC token 端点，支持 `grant_type=authorization_code` 与 `client_secret_basic` / `client_secret_post` 客户端认证。成功响应 MUST 包含 `access_token`、`token_type=Bearer`、`expires_in`、`scope` 与 `id_token`。`id_token` MUST 使用 RS256 签名，并包含 `iss`、`sub`、`aud`、`exp`、`iat`、`nonce`；附加声明（`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email`、`phone_number`）MUST 按授权码绑定的已授予 scope 过滤（`profile` 授予资料类声明、`email` 授予邮箱、`phone` 授予手机号）。`aud` MUST 等于客户端 ID，`sub` MUST 等于登录用户的工号。

#### Scenario: 成功兑换返回可验签的 id_token

- **WHEN** SP 使用有效授权码与客户端凭据请求 token
- **THEN** 响应 MUST 包含 access token 与 RS256 `id_token`
- **AND** SP MUST 能使用 discovery 指向的 JWKS 验证 `id_token` 签名
- **AND** `id_token` 的 `nonce` MUST 与授权请求一致
- **AND** `sub` MUST 等于登录用户的 `employee_no`

#### Scenario: id_token 包含部门和工号

- **WHEN** 用户有一个主部门和一个或多个兼职部门，且授权授予了 `profile`
- **THEN** `id_token` MUST 包含 `employee_no`
- **AND** MUST 包含主部门编码 `dept_code`
- **AND** MUST 包含包含主部门和兼职部门的 `dept_codes`
- **AND** MUST NOT 包含数字用户 ID 或数字部门 ID

#### Scenario: 未授予 profile 时 id_token 不含附加资料声明

- **WHEN** 授权仅授予 `openid` 并完成兑换
- **THEN** `id_token` MUST NOT 包含 `employee_no`、`dept_code`、`dept_codes`、`email` 或 `phone_number`
- **AND** `id_token` 标准声明（iss/sub/aud/exp/iat/nonce）MUST 完整

#### Scenario: 客户端密钥错误

- **WHEN** token 请求使用错误的客户端密钥
- **THEN** 系统 MUST 返回 `invalid_client`
- **AND** MUST NOT 消费授权码或签发 `id_token`

#### Scenario: 不支持的授权类型

- **WHEN** token 请求使用 `authorization_code` 之外的 `grant_type`
- **THEN** 系统 MUST 返回 `unsupported_grant_type`
- **AND** MUST NOT 返回任何令牌

### Requirement: JWKS 必须发布当前签名公钥

系统 SHALL 提供 JWKS 端点，发布当前 `id_token` 签名密钥集中所有可验签公钥：`ACTIVE`、`NEXT` 与 `RETIRED`。每把公钥 MUST 包含 `kty=RSA`、`use=sig`、`kid` 与 `alg=RS256`，且 MUST NOT 包含私钥材料。`DISABLED` 与 `DESTROYED` 密钥 MUST NOT 出现在 JWKS 中。`id_token` MUST 使用 `ACTIVE` 密钥签名，其 `kid` MUST 对应 JWKS 中的 `ACTIVE` 公钥。

#### Scenario: SP 通过 JWKS 验签

- **WHEN** SP 拉取 discovery 中的 JWKS 地址
- **THEN** 响应 MUST 包含可用于验证 `id_token` 的 RSA 公钥
- **AND** MUST NOT 返回私钥参数

#### Scenario: 密钥标识匹配

- **WHEN** SP 使用 JWKS 验证 `id_token`
- **THEN** `id_token` 头部的 `kid` MUST 对应 JWKS 中的一把公钥
- **AND** 签名 MUST 验证通过

#### Scenario: 轮转期间发布多把公钥

- **WHEN** 密钥集同时包含 `ACTIVE`、`NEXT` 与 `RETIRED` 密钥
- **THEN** JWKS MUST 同时发布这些密钥的公钥
- **AND** 每把公钥 MUST 带有各自的 `kid`

#### Scenario: 停用后移除公钥

- **WHEN** 一把密钥被停用或销毁
- **THEN** JWKS MUST NOT 再发布该密钥的公钥
- **AND** 其他可验签公钥 MUST 保持可用

#### Scenario: 紧急轮转后只保留新公钥

- **WHEN** 管理员执行紧急轮转
- **THEN** JWKS MUST 立即只发布新 `ACTIVE` 密钥及仍处于 `NEXT`/`RETIRED` 的公钥
- **AND** 旧 `ACTIVE` 公钥 MUST NOT 再出现

### Requirement: id_token 签名密钥必须持久化并可跨重启复用

系统 SHALL 通过宿主 `ApplicationPluginStateService` 持久化 `id_token` 签名密钥集，状态键 MUST 为 `pluginId=oidc`、`scope=global`、`stateKey=oidc-id-token-signing`。密钥集 MUST 支持 `NEXT`、`ACTIVE`、`RETIRED`、`DISABLED` 与 `DESTROYED` 状态，同一时间 MUST 只有一把 `ACTIVE` 私钥用于签名。后续启动与所有实例 MUST 复用同一密钥集和相同 `kid`；插件 MUST NOT 直接访问数据库。

#### Scenario: 首次启动生成并持久化密钥

- **WHEN** OIDC 插件首次在没有 `oidc-id-token-signing` 状态的状态存储上启动
- **THEN** 系统 MUST 生成 RSA 签名密钥并持久化为单 key 的密钥集
- **AND** JWKS MUST 发布对应公钥与 `kid`
- **AND** 之后签发的 `id_token` MUST 使用该 `ACTIVE` 密钥

#### Scenario: 重启复用密钥与 kid

- **WHEN** OIDC 插件在已有 `oidc-id-token-signing` 状态的状态存储上重启
- **THEN** JWKS 中的公钥与 `kid` MUST 保持不变
- **AND** 重启前签发且在有效期内的 `id_token` MUST 仍能通过 JWKS 验签

#### Scenario: 多实例共享同一 JWKS

- **WHEN** 多个 identity-hub 实例连接同一状态存储并共同提供 OIDC 端点
- **THEN** 所有实例 MUST 使用同一密钥集
- **AND** 任一实例 token 端点签发的 `id_token` MUST 能被其他实例 JWKS 端点的响应验证

#### Scenario: 并发首次启动只产生一把密钥

- **WHEN** 多个实例同时首次启动且都没有签名密钥
- **THEN** `putIfAbsent` MUST 只允许一个实例写入密钥集
- **AND** 未写入成功的实例 MUST 读取并使用已写入的密钥集
- **AND** 所有实例发布的 JWKS MUST 包含相同的公钥与 `kid`

#### Scenario: 插件不直接访问数据库

- **WHEN** 检查 `application-plugin-oidc` 的源码与构建依赖
- **THEN** MUST NOT 包含 JDBC、`DataSource` 或直接 SQL
- **AND** 签名密钥集 MUST 只通过 `ApplicationPluginStateService` 读写

#### Scenario: SAML 与 OIDC 签名密钥隔离

- **WHEN** SAML 与 OIDC 同时需要签名密钥
- **THEN** OIDC MUST 使用 `stateKey=oidc-id-token-signing`
- **AND** SAML MUST 使用自己的 `stateKey=saml-idp-signing`
- **AND** 两者 MUST NOT 共用私钥材料

#### Scenario: 显式密钥轮换

- **WHEN** 管理员通过签名密钥管理接口执行轮转并激活新密钥
- **THEN** 轮转 MUST 先生成 `NEXT` 并在 JWKS 中发布其公钥
- **AND** 激活后新签发的 `id_token` MUST 使用新的 `ACTIVE` 密钥
- **AND** 原 `ACTIVE` MUST 转为 `RETIRED`
- **AND** JWKS MUST 同时包含新旧公钥
- **AND** 管理员 MUST 可以在宽限期后停用旧密钥

#### Scenario: 紧急轮转立即替换 ACTIVE

- **WHEN** 管理员执行紧急轮转
- **THEN** 新 `ACTIVE` 密钥 MUST 立即用于签发 `id_token`
- **AND** 旧 `ACTIVE` MUST 转为 `DISABLED` 并从 JWKS 移除
- **AND** 旧密钥签发的 `id_token` 在到期前仍可能在已缓存 JWKS 的客户端上通过验签

#### Scenario: 停用与销毁后不再签名

- **WHEN** 一把 OIDC 密钥被停用或销毁
- **THEN** 该密钥 MUST NOT 用于签发新的 `id_token`
- **AND** 其公钥 MUST NOT 出现在 JWKS 中

#### Scenario: 旧单密钥格式不再支持

- **WHEN** 插件启动时读取到旧版单密钥 JWK JSON
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 迁移旧格式或静默生成新密钥
- **AND** 运维 MUST 删除旧状态或重建数据库后才能启动

#### Scenario: 损坏的密钥集不得静默换钥

- **WHEN** 持久化密钥集 JSON 无法解析或校验失败
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 静默生成新密钥替换损坏状态

### Requirement: OIDC Userinfo 必须与 id_token 的 sub 一致

系统 SHALL 提供 userinfo 端点，使用 Bearer access token 返回用户声明。响应 MUST 至少包含 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`，且 `sub` MUST 与同一登录签发的 `id_token` 一致。缺失、无效或过期 token MUST 返回 401 与 `invalid_token`。

#### Scenario: 合法 token 查询 userinfo

- **WHEN** SP 使用有效 Bearer access token 请求 userinfo
- **THEN** 系统 MUST 返回 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`
- **AND** `sub` MUST 等于 `employee_no`
- **AND** `sub` MUST 与 `id_token` 中的 `sub` 一致

#### Scenario: 无效 access token

- **WHEN** userinfo 请求使用不存在、已过期或属于其他客户端的 token
- **THEN** 系统 MUST 返回 401 与 `invalid_token`
- **AND** MUST NOT 返回用户声明

### Requirement: OIDC 应用必须能与真实 SP 完成登录

系统 SHALL 在管理员已创建或由 sample 初始化数据提供与 `login-boot-sample` 配置匹配（客户端标识、凭据与回调地址）的 OIDC 应用实例时，能作为 OIDC Provider 与该 sample 完成真实登录。identity-hub MUST 在 `http://localhost:9001` 提供 discovery 与 OIDC 端点；sample MUST 使用该 issuer 与登记的回调地址完成启动、授权、token、`id_token` 验证、userinfo 与本地用户映射。基础 `data.sql` MUST NOT 提供演示 OIDC 应用；sample 初始化数据 MAY 提供匹配实例，且 MUST 只在显式启用 sample 环境时写入。

#### Scenario: sample 完成 OIDC 登录

- **WHEN** identity-hub 已启动且已登记与 sample 匹配的应用实例，sample 使用 `http://localhost:9001` 作为 issuer 启动并访问 OIDC 登录入口
- **THEN** sample MUST 能拉取 discovery 并跳转到 identity-hub 登录页
- **AND** 使用种子管理员 `admin / admin123`（默认演示口令）完成登录后 MUST 回到 sample 并建立本地会话
- **AND** sample 的 `/api/me` MUST 返回 `admin`

#### Scenario: 已登录用户再次进入 OIDC 应用

- **WHEN** identity-hub 已有有效登录会话，用户再次从 sample 发起 OIDC 登录
- **THEN** 系统 MUST 复用会话并直接签发授权码
- **AND** sample MUST 无需再次输入密码即可完成登录

#### Scenario: 基础种子不含演示 OIDC 应用

- **WHEN** 操作者只执行基础初始化
- **THEN** `application_plugin_instance` MUST NOT 包含与 `login-boot-sample` 匹配的演示 OIDC 应用
- **AND** 管理员 MAY 通过管理端手工创建

#### Scenario: sample 种子提供匹配实例

- **WHEN** 操作者执行 sample 初始化
- **THEN** MUST 写入客户端标识、凭据与回调地址均与 `login-boot-sample` 配置一致的 OIDC 应用实例
- **AND** 应用准入 MUST 允许 sample 演示用户完成登录

### Requirement: OIDC 敏感材料不得泄露

系统 MUST NOT 在响应体、错误信息或应用日志中输出 `id_token`、access token、`client_secret`、授权码、`nonce` 或 `state`。错误描述 MUST 只包含归一化原因，不得回显请求中的协议材料。

#### Scenario: OIDC 失败日志检查

- **WHEN** OIDC 授权、token 兑换或 userinfo 查询因任意原因失败
- **THEN** 应用日志 MUST NOT 包含本次 `id_token`、access token、`client_secret`、授权码、`nonce` 或 `state`

#### Scenario: 登出处理日志检查

- **WHEN** 登出请求因 hint 验签失败、回跳地址未登记或会话归属不一致进入确认或拒绝路径
- **THEN** 应用日志与错误信息 MUST NOT 包含本次 `id_token_hint`、`state` 或 `post_logout_redirect_uri` 的值

### Requirement: RP 发起的 OIDC 登出必须校验 hint 与已登记回跳地址

系统 SHALL 支持 RP 把浏览器以 GET 或 POST 送到登出端点请求终止 IdP 会话。携带 `id_token_hint` 时 MUST 验签并校验 `iss` 与 `aud`（允许已过期），且 `client_id` 若同时出现 MUST 与 `aud` 一致；`post_logout_redirect_uri` 若出现 MUST 精确匹配该客户端已登记的登出回跳地址，匹配时回跳 MUST 回带 `state`。任一项校验失败 MUST NOT 使用该 hint 的声明，MUST NOT 向未登记地址跳转。

#### Scenario: 合法 hint 静默终止并回跳

- **WHEN** RP 携带验签通过且属于当前会话用户的 `id_token_hint` 与已登记的 `post_logout_redirect_uri`、可选 `state` 发起登出
- **THEN** 系统 MUST 终止 IdP 登录会话并清理其 Cookie
- **AND** MUST 跳回该登记地址并原样回带 `state`

#### Scenario: 过期 hint 在会话仍有效时仍可登出

- **WHEN** `id_token_hint` 的签名、`iss`、`aud` 均有效但 `exp` 已过期，且其用户仍是当前会话用户
- **THEN** 系统 MUST 按合法 hint 终止会话
- **AND** MUST NOT 因过期拒绝登出

#### Scenario: 回跳地址未登记时绝不跳转

- **WHEN** 请求携带的 `post_logout_redirect_uri` 不在该客户端的登记列表中
- **THEN** 系统 MUST NOT 向该地址跳转
- **AND** 该请求 MUST 按未确认路径处理（见确认要求）

#### Scenario: client_id 与 aud 不一致按无效 hint 处理

- **WHEN** 请求同时携带 `client_id` 与 `id_token_hint` 且二者指向不同客户端
- **THEN** 系统 MUST 不使用该 hint 的声明作静默终止依据
- **AND** MUST NOT 向任何地址回跳

### Requirement: 无有效 hint 或归属不一致时必须先确认才终止会话

没有有效 `id_token_hint`、hint 验签失败、或 hint 用户与当前浏览器会话用户不一致时，系统 MUST 先向用户确认是否登出 IdP，用户确认后才可终止会话；确认前 MUST NOT 终止会话。确认后的回跳仅当客户端可识别且跳转地址精确登记时进行，否则停在 OP 页面。浏览器已无 IdP 会话时登出 MUST 幂等成功（hint 有效且地址已登记则直接回跳），MUST NOT 报错。

#### Scenario: 无 hint 时先确认后终止

- **WHEN** 请求未携带 `id_token_hint` 但浏览器持有有效 IdP 会话
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后 MUST 终止 IdP 登录会话

#### Scenario: hint 用户与当前会话用户不一致时先确认

- **WHEN** `id_token_hint` 验签有效但其用户不是当前浏览器会话用户
- **THEN** 系统 MUST 先呈现确认页
- **AND** 用户确认后 MUST 按浏览器 Cookie 终止当前会话

#### Scenario: 已登出时重复登出幂等

- **WHEN** 浏览器已无 IdP 会话且 RP 再次以合法 hint 与已登记回跳地址发起登出
- **THEN** 系统 MUST 直接回跳登记地址（或停在 OP 页面）
- **AND** MUST NOT 返回错误

### Requirement: OIDC 实例配置必须支持登记登出回跳地址

每个 OIDC 应用实例 MAY 配置 `postLogoutRedirectUris` 登记列表。未登记（缺失或为空）的实例，任何 `post_logout_redirect_uri` MUST 视为未登记而拒绝回跳；登记值 MUST 在管理面以该字段展示与编辑。配置解析失败时 MUST 归一化拒绝，MUST NOT 回显配置原文。

#### Scenario: 已登记登出地址可回跳

- **WHEN** 实例登记了 `postLogoutRedirectUris` 且登出请求的回跳地址与登记值精确一致
- **THEN** 系统 MUST 允许按该地址回跳

#### Scenario: 未配置登记时不回跳

- **WHEN** 实例未配置 `postLogoutRedirectUris` 且登出请求携带 `post_logout_redirect_uri`
- **THEN** 系统 MUST NOT 向该地址跳转

### Requirement: OIDC 实例配置必须支持登记门户启动目标

每个 OIDC 应用实例 MAY 在插件私有配置中登记可选的 SP 登录入口地址 `signInUrl`，并 MUST 在管理面以该字段展示与编辑。登记值 MUST 为绝对 http/https 地址；门户启动只能跳转到登记值原值，MUST NOT 由门户或宿主代拟 OIDC 授权参数。

#### Scenario: 已登记合法登录入口可门户启动

- **WHEN** OIDC 实例登记了合法的 `signInUrl` 且用户从门户点击该应用
- **THEN** 系统 MUST 把浏览器整页跳转到登记的 `signInUrl`
- **AND** SP 随后发起的授权请求 MUST 携带 SP 自行生成的 `state` 与 `nonce`

#### Scenario: 未登记登录入口时门户不可启动但不影响既有流程

- **WHEN** OIDC 实例未登记 `signInUrl`
- **THEN** 门户 MUST NOT 为该应用提供可用跳转
- **AND** SP 发起的授权、token 兑换与 userinfo 流程 MUST 保持可用

#### Scenario: 非法登录入口不影响既有流程且不回显配置

- **WHEN** OIDC 实例的 `signInUrl` 为空值以外的非法值（如相对地址、非 http/https 协议或无法解析）
- **THEN** 门户 MUST NOT 跳转到该值
- **AND** SP 发起的既有流程 MUST 保持可用
- **AND** 错误响应与日志 MUST NOT 回显 `signInUrl` 或其他配置原文
