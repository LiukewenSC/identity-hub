# authentication-plugin-spi Specification

## Purpose

定义认证源插件与宿主之间的构建边界与运行时契约：插件侧接口与跨边界数据类型、认证轨迹与插件私有状态的归属、宿主必须提供的回调能力、插件发现注册方式，以及插件失败语义到宿主错误码的映射。

## Requirements

### Requirement: 认证源插件必须能在不依赖主模块的前提下构建

系统 SHALL 将认证源插件契约置于独立共享模块，将缓存契约置于平台基础契约模块 `identity-hub-cache-api`。插件模块 MUST NOT 依赖主模块（宿主域、宿主内核、应用端）artifact，MUST NOT 依赖用户目录模块，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件模块可以使用通用框架库完成装配、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录流程编排。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一认证源插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含认证契约模块、共享 `identity-hub-core` 模块、经插件契约模块暴露或白名单显式声明的平台基础契约 api（当前为 `identity-hub-cache-api` 与密码插件显式依赖的 `identity-hub-crypto-api`）、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块、用户目录模块或任何 `*-impl` 实现模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块或用户目录模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的认证源插件 MUST 无需修改源码即可重新编译通过
### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的中立类型向插件传递认证源实例与认证轨迹信息，并以契约定义的宿主回调类型向插件交付本地账号视图。认证产出的账号引用 MUST NOT 包含口令散列或账号状态；回调交付的账号视图 MUST NOT 包含口令散列，但 MAY 包含账号状态（含临时锁定标记）供认证插件判断。密码哈希 MUST NOT 进入任何插件可见类型（账号引用、账号视图、认证结果或轨迹视图），口令校验 MUST 由宿主回调完成。

#### Scenario: 插件收到的账号引用不含口令材料

- **WHEN** 插件把认证主体返回给宿主
- **THEN** 返回给宿主的账号引用 MUST 包含用户数字 ID、工号、用户名和显示名
- **AND** MUST NOT 含口令散列、锁定或归档等账号状态字段

#### Scenario: 用户目录查询视图不含口令材料

- **WHEN** 密码或验证码插件通过宿主回调查询本地用户
- **THEN** 回调交付的账号视图 MAY 返回启用、锁定、临时锁定和归档状态
- **AND** MUST NOT 包含口令散列
- **AND** 插件 MUST NOT 能通过账号视图或任何回调读取密码哈希

#### Scenario: 临时锁定标记交付

- **WHEN** 本地账号处于临时锁定期
- **THEN** 回调交付的账号视图 MUST 标记其处于临时锁定
- **AND** 视图 MUST NOT 包含锁定截止时间本身

#### Scenario: 插件收到的轨迹视图不含认证结果

- **WHEN** 宿主将认证轨迹交给插件用于协议求值
- **THEN** 该视图 MUST NOT 提供身份回填字段或其写入口
- **AND** 除第二步轨迹携带的预期用户数字 ID 外，插件 MUST 无法通过该视图读取上一条认证产生的身份
- **AND** 预期用户数字 ID MUST NOT 被插件当作已证明身份，认证结果身份 MUST 仍由插件本次校验产生

#### Scenario: 第二步轨迹视图携带预期身份

- **WHEN** 宿主将第二步认证轨迹交给插件用于发送或校验
- **THEN** 轨迹视图 MUST 提供该轨迹的预期用户数字 ID
- **AND** 第一步轨迹视图的该字段 MUST 为空

#### Scenario: 认证结果不再携带 UUID

- **WHEN** 插件返回认证成功结果
- **THEN** 结果 MUST 包含数字用户 ID 和工号
- **AND** MUST NOT 包含旧的用户 UUID 字段
### Requirement: 认证轨迹读写权必须由宿主独占

系统 SHALL 由主模块独占认证轨迹的创建、归属校验、结果回填与消费。插件 MUST NOT 获得轨迹仓储或等价的轨迹写入能力。轨迹存在性、未过期、状态为待认证、插件标识匹配与认证源实例匹配校验 MUST 由宿主在执行插件协议逻辑之前完成。

#### Scenario: 轨迹归属校验失败时不执行协议逻辑

- **WHEN** 回调携带的轨迹标识对应一条已消费或已过期轨迹
- **THEN** 宿主 MUST 拒绝该回调并返回轨迹失效错误
- **AND** 宿主 MUST NOT 调用插件的协议求值逻辑

#### Scenario: 轨迹与认证源实例不匹配

- **WHEN** 回调解析出的轨迹所属认证源实例与请求路径中的实例不一致
- **THEN** 系统 MUST 拒绝认证且 MUST NOT 回填成功身份
### Requirement: 跳转型认证回调必须以两阶段契约接入

系统 SHALL 要求跳转型认证插件先提供轨迹标识解析能力，由宿主完成轨迹校验后，再把轨迹视图交给插件执行协议求值。解析阶段 MUST 为只读，MUST NOT 消费插件私有状态或推进登录流程。

#### Scenario: 解析阶段无法定位轨迹

- **WHEN** 插件的轨迹解析对回调材料返回空结果
- **THEN** 宿主 MUST 拒绝该回调并返回可理解的认证失败
- **AND** 插件的协议状态 MUST 保持未被消费，供同一次认证重试

#### Scenario: 解析成功且轨迹校验通过

- **WHEN** 插件解析出轨迹标识且宿主校验通过
- **THEN** 宿主 MUST 将轨迹视图交给插件完成协议求值
- **AND** 插件 MUST 返回认证主体与协议主体而非自行写入登录状态
### Requirement: 插件私有认证状态必须通过宿主提供的 scoped cache 管理

系统 SHALL 通过 `PluginBootstrap.cacheFor(pluginId, version)` 向认证源插件提供只作用于该插件命名空间的缓存视图。插件私有状态 MUST 设置有效期，MUST 通过 `getAndDelete`、CAS 或 TTL 实现一次性或防重放语义；插件 MUST NOT 为临时状态自建数据库表或依赖宿主事务回滚。宿主认证轨迹状态是重放保护的权威；插件状态删除失败 MUST 不影响轨迹 CAS 的正确性。

#### Scenario: 插件使用 scoped cache 保存协议上下文

- **WHEN** 认证源插件需要保存 state、nonce、PKCE verifier 或验证码挑战
- **THEN** 插件 MUST 通过 `cacheFor(pluginId, version)` 返回的视图读写
- **AND** MUST NOT 在宿主数据源上创建新的私有状态表

#### Scenario: 插件命名空间隔离

- **WHEN** 两个认证源插件分别写入各自的 state 或 challenge
- **THEN** 实际 key MUST 包含各自的插件标识
- **AND** 一个插件 MUST NOT 覆盖另一个插件的状态

#### Scenario: 宿主轨迹回填失败不要求插件状态回滚

- **WHEN** 插件已读取或删除私有状态，而宿主随后的轨迹 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚恢复插件状态
- **AND** 本次认证 MUST 按 fail-closed 结束，用户 MUST 能重新发起认证
- **AND** 残留状态 MUST 在 TTL 到期后被清理

#### Scenario: 过期状态不可用于重放

- **WHEN** 插件私有状态已超过 TTL 或已被显式删除
- **THEN** 后续回调 MUST 视为状态无效
- **AND** MUST NOT 回填认证身份或建立会话
### Requirement: 插件必须通过用户目录获取账号并自行校验凭据

系统 SHALL 通过认证契约模块定义的宿主回调向插件提供本地账号查询（按用户名、邮箱、手机号等）与账号状态；密码口令的校验 SHALL 由宿主回调完成，插件 MUST NOT 读取密码哈希或在插件内比对口令。宿主 MUST NOT 向插件暴露用户目录契约类型。协议主体到本地账号的映射字段选择 MUST 保留在宿主侧，MUST NOT 作为插件可见配置。

#### Scenario: 密码插件获取用户与凭据

- **WHEN** 密码插件需要校验用户名和密码
- **THEN** 插件 MUST 通过宿主回调按用户名查询用户并获得账号状态
- **AND** MUST 通过宿主回调提交口令完成校验
- **AND** MUST NOT 读取密码哈希或在插件内完成密码比对

#### Scenario: 插件以协议主体换取本地账号

- **WHEN** 跳转型插件将协议主体交给宿主的账号解析能力
- **THEN** 宿主 MUST 按该认证源实例配置的映射字段定位本地账号
- **AND** 映射字段 MUST 来自 `employeeNo`、`username`、`email` 或 `phone`
- **AND** 命中时 MUST 返回包含数字用户 ID 和工号的账号引用，未命中时 MUST 返回空结果而不是自动建号

#### Scenario: 插件读取宿主运行时参数

- **WHEN** 插件需要认证轨迹有效期等宿主参数
- **THEN** 宿主 MUST 通过契约提供该参数
- **AND** 插件 MUST NOT 直接读取主模块配置类
### Requirement: 插件必须无需主模块改动即可被发现和注册

系统 SHALL 使主模块在装配期自动发现所有实现契约接口的插件，并按插件标识索引。仅新增一个插件依赖 MUST 足以让该插件的认证能力出现在可用认证源列表中。

#### Scenario: 仅新增依赖即生效

- **WHEN** 主模块新增一个插件依赖而未修改任何主模块源码与配置文件
- **THEN** 配置了该插件标识且已启用的认证源实例 MUST 出现在第一步认证源列表中

#### Scenario: 插件未被装配

- **WHEN** 认证源实例引用的插件标识在当前进程中没有对应插件
- **THEN** 该实例 MUST NOT 出现在认证源列表
- **AND** 对其发起认证 MUST 被拒绝且 MUST NOT 回退到其他插件
### Requirement: 插件失败必须以契约错误语义传递并映射到宿主错误码

系统 SHALL 要求认证插件以 `AuthenticationException` 携带模块内错误定义与失败分类表达认证失败、协议校验失败与配置非法；错误定义 MUST 包含稳定错误码与安全提示消息。宿主 MUST 按异常携带的失败分类返回 HTTP 401、400 或 500 的统一 `ApiResult`，MUST NOT 维护插件错误码枚举或逐码映射表。插件抛出的未预期运行时异常 MUST 归一为系统失败并中止本次认证。响应体与应用日志 MUST NOT 泄露协议材料、插件私有配置内容或异常堆栈细节。

#### Scenario: 协议校验失败映射为细粒度错误码

- **WHEN** 插件以认证异常抛出协议状态校验失败
- **THEN** 宿主 MUST 返回 HTTP 400 与对应的既有细粒度错误码
- **AND** 响应与日志 MUST NOT 包含授权码、令牌、state、nonce 或客户端密钥

#### Scenario: 凭据或账号状态失败

- **WHEN** 插件判定密码错误、验证码错误、账号锁定或账号未启用
- **THEN** 宿主 MUST 返回 HTTP 401 与对应认证错误码
- **AND** 对外提示 MUST 使用宿主控制的安全文案

#### Scenario: 插件抛出未预期异常

- **WHEN** 插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 返回 HTTP 500 与系统失败错误码
- **AND** MUST NOT 回填成功身份或建立会话
- **AND** MUST NOT 在响应中输出异常堆栈
### Requirement: 验证码型内联认证必须通过发送与校验两阶段契约接入

系统 SHALL 在内联认证扩展中提供渠道无关的验证码型插件契约，使插件在不依赖宿主类型的前提下完成发送与校验。宿主 MUST 在发送阶段校验轨迹但不改变其状态，在校验阶段校验轨迹后再把只读轨迹视图交给插件。验证码私有状态 MUST 由插件管理并存储在宿主提供的 scoped cache 中，MUST 设置有效期；宿主提交失败时 MUST NOT 依赖数据库事务回滚，验证码一次性由缓存原子操作或轨迹状态保证。

#### Scenario: 发送阶段不消费轨迹

- **WHEN** 插件通过验证码发送端点请求发送验证码
- **THEN** 宿主 MUST 校验轨迹存在、未过期、状态为 `PENDING` 且插件与实例匹配
- **AND** 宿主 MUST NOT 将轨迹标记为认证成功或回填认证身份

#### Scenario: 校验成功由宿主回填轨迹

- **WHEN** 插件返回验证码校验成功及身份
- **THEN** 宿主 MUST 在轨迹 CAS 成功后回填认证身份
- **AND** 插件私有验证码状态 MUST 不依赖与轨迹回填的同一数据库事务
- **AND** 残留状态 MUST 由 TTL 或后续显式删除清理

#### Scenario: 验证码插件未注册

- **WHEN** 认证源实例引用的验证码插件未注册
- **THEN** 系统 MUST 拒绝发送与校验请求
- **AND** MUST NOT 回退到密码或其他插件
### Requirement: 可配置插件必须能声明配置 schema

系统 SHALL 允许认证插件在插件 JAR 内提供 `META-INF/authentication-plugin/{pluginId}/schema.json`，并声明该资源位置。未提供 schema 的插件 MUST 仍可作为认证插件加载；其配置描述状态 MUST 被标记为不可用，且不得影响公开登录流程。

#### Scenario: 插件提供合法 schema

- **WHEN** 已加载插件声明了一个存在的 schema 资源
- **THEN** 宿主 MUST 能读取并解析该 schema
- **AND** 管理面 MUST 能获得该插件的字段描述

#### Scenario: 插件未提供 schema

- **WHEN** 已加载插件未声明 schema 位置或资源不存在
- **THEN** 宿主 MUST 将该插件的配置描述标记为缺失
- **AND** 该插件 MUST 仍可参与认证
### Requirement: 配置 schema 必须使用宿主可校验的字段描述格式

系统 SHALL 要求 schema 包含 `schemaVersion`、`pluginId` 和 `fields`。`pluginId` MUST 与插件标识一致；`schemaVersion` MUST 为宿主支持的版本；每个字段 MUST 声明唯一的 `key`、`label` 和受支持的 `type`。schema MUST NOT 为 `secret` 字段提供默认值。字段 MAY 声明 `visibleWhen`，其 `key` MUST 引用同一 schema 中更早声明的字段，`equals` MUST 与该字段的类型或选项匹配；无法求值的 `visibleWhen` MUST 使 schema 非法。

#### Scenario: schema 字段格式合法

- **WHEN** 宿主读取包含唯一 key、合法 type、匹配 pluginId 且可选用 `visibleWhen` 的 schema
- **THEN** 宿主 MUST 接受该 schema 并缓存字段描述

#### Scenario: 条件字段引用更早字段

- **WHEN** 字段声明 `visibleWhen`，其 `key` 指向同一 schema 中更早声明的 select 字段，且 `equals` 是该字段的合法选项
- **THEN** 宿主 MUST 接受该条件声明
- **AND** 管理面 MUST 能获得条件字段的描述

#### Scenario: 条件字段引用不存在或更后的字段

- **WHEN** 字段的 `visibleWhen.key` 指向不存在或排在其后的字段
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: 条件字段 equals 不匹配

- **WHEN** 字段的 `visibleWhen.equals` 不是控制字段的合法类型或选项值
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: schema 与插件标识不匹配

- **WHEN** schema 的 `pluginId` 与插件标识不一致
- **THEN** 宿主 MUST 拒绝该 schema
- **AND** 管理面 MUST 将该插件的配置描述标记为非法

#### Scenario: secret 字段带默认值

- **WHEN** schema 为 `secret: true` 的字段声明默认值
- **THEN** 宿主 MUST 拒绝该 schema
### Requirement: schema 驱动的校验不得解释协议语义

系统 SHALL 仅依据 schema 声明的字段类型、必填、格式和选项执行通用校验。宿主 MUST NOT 在管理面写死任何协议私有字段名或协议语义；协议配置的最终解释 MUST 仍由插件在认证时完成。

#### Scenario: 通用校验

- **WHEN** 管理面校验一个 URL 字段
- **THEN** 宿主 MUST 按 URL 格式校验
- **AND** MUST NOT 需要知道该字段属于 OIDC 还是 SAML

#### Scenario: 协议语义仍由插件解释

- **WHEN** 管理面保存一个满足 schema 的 OIDC 配置
- **THEN** 宿主 MUST 只做通用校验
- **AND** issuer、scope 等协议语义 MUST 由 OIDC 插件在认证时解释
### Requirement: 验证码插件的短信渠道失败必须映射为稳定错误码

系统 SHALL 为短信验证码渠道提供稳定的对外错误语义：手机号格式非法、短信发送失败、发送限额耗尽 MUST 分别映射为 `INVALID_PHONE_NUMBER`、`SMS_SEND_FAILED`、`SMS_SEND_LIMIT_EXCEEDED`。宿主 MUST 按插件给出的对外错误码映射；未识别的错误码 MUST 退化为通用认证失败，MUST NOT 泄露通道配置或验证码。

#### Scenario: 手机号格式非法

- **WHEN** 插件收到不符合实例配置规则的手机号
- **THEN** 对外错误码 MUST 为 `INVALID_PHONE_NUMBER`
- **AND** MUST NOT 调用短信发送通道

#### Scenario: 短信发送失败

- **WHEN** 发送器因网络、认证或提供商错误未能发出短信
- **THEN** 对外错误码 MUST 为 `SMS_SEND_FAILED`
- **AND** 错误响应 MUST NOT 包含密钥、完整手机号或提供商原始错误

#### Scenario: 发送限额耗尽

- **WHEN** 同一手机号或当前实例达到配置的每日发送上限
- **THEN** 对外错误码 MUST 为 `SMS_SEND_LIMIT_EXCEEDED`
- **AND** MUST NOT 调用短信发送通道
### Requirement: 内联与验证码型认证必须共用统一凭据提交端点

系统 SHALL 提供统一端点 `POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/authenticate`，请求体包含 `traceId` 与带类型的 `credential`；`credential` 由 `type` 和 `values` 组成。宿主 MUST 通过 `CredentialAuthenticationPlugin` 契约调用插件，MUST NOT 在认证端点或完成编排中按 password/verification_code 分支。插件 MUST 解释 `type` 与 `values`、校验必填字段，并在非法时返回 `INVALID_CREDENTIAL`。验证码发送端点 MUST 保持独立。

#### Scenario: 密码凭据提交

- **WHEN** 请求携带 `credential.type=password` 及加密凭据字段 `encryptedCredential`，且实例插件实现 `CredentialAuthenticationPlugin`
- **THEN** 宿主 MUST 把渠道无关凭据交给插件统一认证方法
- **AND** 插件 MUST 将加密凭据解密并转换为密码校验输入，返回认证结果
- **AND** 成功后宿主 MUST 回填认证轨迹

#### Scenario: 验证码凭据提交

- **WHEN** 请求携带 `credential.type=verification_code` 及目标地址、验证码，且实例插件实现 `CredentialAuthenticationPlugin`
- **THEN** 宿主 MUST 把渠道无关凭据交给插件统一认证方法
- **AND** 插件 MUST 将凭据转换为验证码校验输入并返回认证结果
- **AND** 成功后宿主 MUST 回填认证轨迹

#### Scenario: 插件拒绝非法凭据

- **WHEN** 插件收到类型不匹配、缺少凭据或缺少必填字段的 credential
- **THEN** 插件 MUST 返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 进入具体业务校验
- **AND** 宿主 MUST NOT 回填认证身份

#### Scenario: 插件不支持统一凭据提交

- **WHEN** 实例插件没有实现 `CredentialAuthenticationPlugin`
- **THEN** 系统 MUST 返回 `PLUGIN_TYPE_MISMATCH`
- **AND** MUST NOT 回退到其他插件

#### Scenario: 发送验证码仍为独立端点

- **WHEN** 验证码插件需要发送验证码
- **THEN** 客户端 MUST 调用独立的 `send_verification_code` 端点
- **AND** 该端点 MUST NOT 消费认证轨迹或建立登录会话
### Requirement: 新增凭据型插件不得要求修改宿主认证流程

系统 SHALL 允许新增凭据型插件仅通过实现 `CredentialAuthenticationPlugin` 接入统一端点。宿主认证端点、完成编排、登录状态机与会话建立 MUST 不需要为该插件新增类型分支或重编译修改。

#### Scenario: 新增插件后统一端点仍可工作

- **WHEN** 新增一个实现 `CredentialAuthenticationPlugin` 的插件并注册到插件注册表
- **THEN** 统一凭据提交端点 MUST 能调用该插件
- **AND** 宿主 controller 与 completion service MUST NOT 需要新增该插件的专用分支

#### Scenario: 现有插件复用默认适配

- **WHEN** 密码插件实现 `InlineAuthenticationPlugin`，或邮箱/短信插件实现 `VerificationCodeAuthenticationPlugin`
- **THEN** 两者 MUST 通过接口默认方法获得统一凭据认证能力
- **AND** 现有插件业务校验代码 MUST NOT 需要重写
### Requirement: 旧凭据提交端点必须移除

系统 MUST NOT 继续暴露 `validate_password` 与 `validate_verification_code`，也 MUST NOT 保留其旧 DTO 或旧完成路径。客户端 MUST 使用统一 `authenticate` 端点；旧端点请求 MUST 不被接受。

#### Scenario: 旧端点不再可用

- **WHEN** 客户端调用 `validate_password` 或 `validate_verification_code`
- **THEN** 系统 MUST NOT 接受该认证请求
- **AND** 客户端 MUST 改用统一 `authenticate` 端点

#### Scenario: 统一端点保持可用

- **WHEN** 客户端按 `type + values` 提交凭据
- **THEN** 统一端点 MUST 正常完成认证或返回插件定义的错误
### Requirement: 认证结果必须只承载成功身份

系统 SHALL 让认证插件返回的认证结果只承载认证成功后的身份字段。认证失败 MUST 以 `AuthenticationException` 表达，认证结果 MUST NOT 携带 `success`、`errorCode`、`errorMessage` 或插件错误分类字段。宿主 MUST NOT 通过判断结果对象的成功标志来决定是否回填认证轨迹或建立登录会话。

#### Scenario: 认证成功

- **WHEN** 插件完成密码、验证码或跳转型回调认证并确定本地账号
- **THEN** 认证结果 MUST 只包含用户名、用户数字 ID、工号、显示名与协议主体等成功字段
- **AND** 宿主 MUST 在认证轨迹 CAS 成功后回填身份

#### Scenario: 认证失败

- **WHEN** 插件判定密码错误、验证码错误、账号状态不可用或协议校验失败
- **THEN** 插件 MUST 抛出 `AuthenticationException`
- **AND** MUST NOT 返回携带 `success=false` 的结果对象
### Requirement: 条件字段必须由宿主按 schema 通用求值

宿主 SHALL 仅按字段声明的 `visibleWhen` 通用求值，MUST NOT 写死 `deliveryMode`、SMTP 或 provider 等渠道字段名。条件不成立的字段 MUST 不参与必填校验、MUST NOT 被持久化、MUST NOT 出现在管理详情；字段从可见变为不可见时，其已存储值（包括 secret）MUST 被移除。

#### Scenario: 创建时忽略不可见字段

- **WHEN** 创建请求包含条件不成立的字段值
- **THEN** 宿主 MUST 不把该字段写入实例 attributes
- **AND** 响应 MUST NOT 回显该字段值

#### Scenario: 更新时清理不可见字段

- **WHEN** 更新请求使某字段从可见变为不可见
- **THEN** 宿主 MUST 从已存储 attributes 中移除该字段
- **AND** 密钥字段 MUST 一并移除，不得保留旧密钥

#### Scenario: 详情不返回不可见字段

- **WHEN** 存储中存在条件不成立的字段
- **THEN** 管理详情 MUST NOT 返回该字段值
- **AND** 该字段的密钥状态 MUST NOT 返回

#### Scenario: 宿主按 schema 求值而不解释渠道语义

- **WHEN** 插件把控制字段从 `deliveryMode` 改为其他 key 并更新 schema
- **THEN** 宿主 MUST 按新 schema 求值
- **AND** MUST NOT 需要修改宿主代码或新增渠道字段特判
### Requirement: 认证插件复用通知能力不得直接依赖通知运行时或实现

认证插件 MUST NOT 依赖 notification 宿主域的 `identity-hub-notification-api` 与 `identity-hub-notification-impl` 模块、`notification-plugin-core`、`notification-plugin-email`、`notification-plugin-sms` 或宿主通知服务类型。需要复用通知时，插件 SHALL 定义自己的发送端口，由宿主内核 impl 内的验证码通知桥接实现；桥接 SHALL 只依赖 `identity-hub-notification-api` 与 `notification-plugin-core`，按通知插件标识解析当前启用实例并调用 `UserNotificationPlugin.send`，MUST NOT 依赖具体通知插件实现。宿主 `NotificationService` 继续负责内部默认/系统通知编排，认证桥接不经过它。

#### Scenario: 认证插件依赖检查

- **WHEN** 检查邮箱或短信认证插件模块的构建依赖
- **THEN** 编译期依赖 MUST NOT 包含通知宿主域模块、通知插件契约、通知插件实现或宿主通知服务类型
- **AND** MUST 只包含认证契约、共享 `identity-hub-core`、平台基础契约 api（经插件契约模块暴露的 `identity-hub-cache-api` 与白名单声明）、自身所需库与通用框架库
- **AND** MUST NOT 出现任何 `*-impl` 实现模块 artifact

#### Scenario: 统一桥接依赖检查

- **WHEN** 检查宿主内核 impl 内验证码通知桥接的依赖
- **THEN** 桥接 MAY 依赖认证插件发送端口、`identity-hub-notification-api`、`notification-plugin-core` 和认证契约
- **AND** 认证插件 MUST NOT 依赖桥接
- **AND** 桥接 MUST NOT 依赖具体通知插件实现
- **AND** 仓库 MUST NOT 存在独立的认证通知桥接模块

#### Scenario: 桥接按插件标识解析启用实例

- **WHEN** 桥接需要发送邮件或短信验证码
- **THEN** 桥接 MUST 通过 `identity-hub-notification-api` 的解析能力按通知插件标识获取当前启用的唯一实例视图
- **AND** MUST 通过通知插件注册表获取实现 `UserNotificationPlugin` 的插件
- **AND** MUST 直接调用 `UserNotificationPlugin.send`
- **AND** MUST NOT 调用宿主 `NotificationService`

#### Scenario: 通知插件未装配或没有启用实例

- **WHEN** 桥接请求引用的通知插件在当前进程未加载，或该插件没有任何启用实例
- **THEN** 桥接 MUST 返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED`
- **AND** MUST NOT 回退到其他通知插件或认证插件自有发送通道

#### Scenario: 宿主通知服务保持内部编排

- **WHEN** 管理员使用通知测试发送或系统通知默认源发送
- **THEN** 系统 MUST 继续使用宿主的 `NotificationService`
- **AND** 该服务 MUST NOT 被认证桥接调用或依赖
### Requirement: 账号查找回调必须支持按数字 ID 查询

系统 SHALL 通过契约定义的宿主回调向插件提供按用户数字 ID 查询本地账号视图的能力，供第二步认证按预期身份取得账号绑定信息。该查询 MUST NOT 返回口令散列，未命中时 MUST 返回空结果且 MUST NOT 自动创建账号。

#### Scenario: 按数字 ID 命中本地账号

- **WHEN** 插件以预期用户数字 ID 请求账号视图且该用户存在
- **THEN** 回调 MUST 返回包含该用户数字 ID 与绑定联系方式的账号视图
- **AND** 该视图 MUST NOT 包含口令散列

#### Scenario: 按数字 ID 未命中

- **WHEN** 插件以不存在的用户数字 ID 请求账号视图
- **THEN** 回调 MUST 返回空结果
- **AND** 系统 MUST NOT 自动创建本地账号
### Requirement: 验证码适配在第二步可缺省目标地址

验证码默认适配层 SHALL 在轨迹携带预期用户数字 ID 时允许凭据缺少目标地址，仅要求验证码必填；预期身份不存在（第一步）时目标地址 MUST 仍为必填。插件在第二步 MUST 以预期账号的绑定地址作为发送与校验目标 MUST 忽略客户端传入的目标地址，第一步行为保持不变。

#### Scenario: 第二步只提交验证码

- **WHEN** 第二步轨迹的验证码凭据只包含验证码不包含目标地址
- **THEN** 适配层 MUST 转交插件校验而非以缺少目标地址拒绝
- **AND** 插件 MUST 使用预期账号的绑定地址作为校验目标

#### Scenario: 第一步缺少目标地址仍被拒绝

- **WHEN** 第一步轨迹的验证码凭据缺少目标地址
- **THEN** 适配层 MUST 返回凭据非法拒绝认证
- **AND** 宿主 MUST NOT 回填认证身份

#### Scenario: 第二步传入异地址被忽略

- **WHEN** 第二步发码或校验请求携带与预期账号绑定地址不同的客户端传入地址
- **THEN** 插件 MUST 忽略该传入地址并使用预期账号的绑定地址
- **AND** 系统 MUST NOT 向该传入地址发送验证码
### Requirement: 插件必须在可计数的凭据失败后上报宿主

系统 SHALL 提供独立的宿主回调，插件在已定位本地用户且发生可计数的凭据失败（口令不匹配、验证码不匹配）后 MUST 调用该回调报告用户数字 ID；回调 MUST NOT 返回校验结论、不改变本次认证的错误语义，报告本身失败 MUST NOT 覆盖本次认证失败的错误码。用户不存在、凭据缺失或停用、验证码仅过期等不可计数失败 MUST NOT 上报。跳转型插件在回调失败时无法定位本地用户，MUST NOT 被要求上报。

#### Scenario: 口令错误后上报

- **WHEN** 密码插件已定位用户且口令校验不匹配
- **THEN** 插件 MUST 调用失败上报回调并传入该用户数字 ID
- **AND** 插件 MUST 仍按既有语义返回 `USER_ERROR_PASSWORD`

#### Scenario: 不可计数失败不上报

- **WHEN** 用户不存在、密码凭据缺失或停用、验证码仅已过期
- **THEN** 插件 MUST NOT 调用失败上报回调
- **AND** MUST NOT 因上报缺失改变原有错误码

#### Scenario: 上报失败不改变认证语义

- **WHEN** 宿主失败上报通道本身异常
- **THEN** 本次认证 MUST 仍返回原凭据失败错误码
- **AND** MUST NOT 建立登录会话
### Requirement: 密码过期必须有稳定错误码

系统 SHALL 为"口令正确但密码已过期"提供稳定错误码 `PASSWORD_EXPIRED`，由密码插件经契约错误定义表达，宿主 MUST 按失败分类映射为带该错误码的统一响应。口令本身不匹配时 MUST NOT 使用该错误码，外部认证与验证码认证 MUST NOT 返回该错误码。

#### Scenario: 过期错误码对外稳定

- **WHEN** 密码插件判定口令正确但密码已过期
- **THEN** 对外错误码 MUST 为 `PASSWORD_EXPIRED`
- **AND** 响应 MUST NOT 包含密码、哈希或过期时间

#### Scenario: 口令错误不返回过期码

- **WHEN** 口令不匹配（无论过期时间是否已过）
- **THEN** 对外错误码 MUST 为 `USER_ERROR_PASSWORD`
- **AND** MUST NOT 返回 `PASSWORD_EXPIRED`
### Requirement: 认证插件必须能声明默认图片资源

系统 SHALL 允许认证插件在插件 JAR 内提供 `META-INF/authentication-plugin/{pluginId}/default-icon.png` 并声明该资源位置。默认方法 MUST 按该约定返回位置，插件可覆盖。未提供声明、资源不存在或资源内容不是 png、jpeg、webp 位图时，宿主 MUST 将其视为无默认图；插件 MUST 仍可加载并参与认证，宿主 MUST NOT 因此阻断公开登录流程。

#### Scenario: 插件提供合法默认图

- **WHEN** 已加载插件声明的默认图资源存在且内容为合法位图
- **THEN** 宿主 MUST 能读取该图片作为该插件的默认图
- **AND** 引用该插件的实例在无自定义图片时 MUST 能展示该默认图

#### Scenario: 插件未提供默认图

- **WHEN** 已加载插件未声明默认图位置或对应资源不存在
- **THEN** 宿主 MUST 将该插件视为无默认图
- **AND** 该插件 MUST 仍可参与认证，公开登录流程 MUST 不受影响

#### Scenario: 默认图资源非法

- **WHEN** 已加载插件声明的默认图资源存在但内容不是 png、jpeg、webp 位图
- **THEN** 宿主 MUST 将其视为无默认图且 MUST NOT 对外提供该资源
- **AND** 该插件 MUST 仍可参与认证，公开登录流程 MUST 不受影响
