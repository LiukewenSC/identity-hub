# application-plugin-spi Specification

## Purpose

定义应用插件与宿主之间的构建边界与运行时契约，使 OAuth2、OIDC、SAML 等应用协议可以在不修改主模块编排的前提下独立构建、注册并参与登录完成。

## Requirements

### Requirement: 应用插件必须能在不依赖主模块的前提下构建

系统 SHALL 将应用插件契约置于独立共享模块，将缓存契约置于平台基础契约模块 `identity-hub-cache-api`。应用插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件可以使用通用框架库完成装配、HTTP 端点与协议交互，但 MUST NOT 直接访问数据库（JDBC、DataSource、SQL 或数据库表），MUST NOT 借此承载宿主的登录状态机、会话建立或登录态持久化。

#### Scenario: 插件模块声明最小依赖
- **WHEN** 检查任一应用插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含应用契约模块、共享 `identity-hub-core` 模块、经插件契约模块暴露的平台基础契约 api（当前为 `identity-hub-cache-api`）、协议自身所需的库与通用装配/HTTP 框架
- **AND** MUST NOT 出现主模块、任何 `*-impl` 实现模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型
- **AND** MUST NOT 声明 JDBC 驱动、连接池或直接数据库访问依赖

#### Scenario: 主模块内部类型变更不影响插件
- **WHEN** 主模块重命名或调整其内部领域实体、仓储或登录服务
- **THEN** 已存在的应用插件 MUST 无需修改源码即可重新编译通过
### Requirement: 主模块必须通过通用授权入口分发应用协议

系统 SHALL 提供 `GET/POST /application/{applicationPluginId}/authorize` 作为应用协议的统一授权入口。该入口 MUST 按插件标识查找插件、由插件解析目标应用与协议参数、创建登录态，并在登录完成时调用插件生成跨站跳转指令。主模块 MUST NOT 解释 `client_id`、`response_type`、`scope`、`nonce` 等具体协议字段。

#### Scenario: OIDC 应用通过通用入口发起授权
- **WHEN** 客户端访问 `/application/oidc/authorize` 并携带有效 OIDC 授权参数
- **THEN** 主模块 MUST 调用 OIDC 插件解析目标应用与授权参数
- **AND** MUST 创建绑定该应用的登录态或复用已有登录会话
- **AND** MUST NOT 在主模块代码中出现 OIDC 专有参数解析分支

#### Scenario: 未注册的应用插件
- **WHEN** 客户端访问的 `applicationPluginId` 在当前进程中没有对应插件
- **THEN** 系统 MUST 拒绝该授权请求
- **AND** MUST NOT 回退到其他应用插件
### Requirement: 跨边界数据必须以中立契约类型交付

系统 SHALL 以契约模块定义的应用实例视图与登录会话视图向插件传递应用信息。应用实例视图 MUST 包含 `applicationPluginInstanceId`、`applicationPluginInstanceKey`、`applicationPluginId`、名称与插件私有 attributes；登录会话视图 MUST 包含登录态标识、用户数字 ID、工号、登录会话标识、回跳地址与完整授权参数。宿主 MUST NOT 以协议私有语义解释插件私有配置，也 MUST NOT 解释实例键的协议含义。

#### Scenario: 插件读取应用实例

- **WHEN** 宿主把目标应用实例交给插件
- **THEN** 视图 MUST 提供实例标识、实例键、插件标识、名称与插件私有配置
- **AND** 宿主 MUST NOT 解析 `clientSecret`、`redirectUris`、`scopes` 等协议字段

#### Scenario: 插件读取完整授权参数

- **WHEN** 登录完成，宿主调用插件生成跨站跳转指令
- **THEN** 登录会话视图 MUST 提供发起授权时的回跳地址与授权参数
- **AND** 参数 MUST 包含插件解析阶段所需的 `state`、`scope`、`nonce` 或协议等价材料
- **AND** 宿主 MUST NOT 只写回 `state` 而丢弃其他协议参数

#### Scenario: 宿主把实例键当作不透明标识

- **WHEN** 插件或授权请求使用 `applicationPluginInstanceKey`
- **THEN** 宿主 MUST 只按插件标识与实例键做等值查找
- **AND** MUST NOT 判断该值是否为 `client_id`、`entityID` 或其他协议标识
### Requirement: 应用插件必须通过稳定标识注册并无需主模块改动即可发现

系统 SHALL 使用插件提供的 `applicationPluginId` 作为应用协议类型标识。插件 MUST 通过 Spring Boot 自动装配声明自注册；仅新增插件模块依赖 MUST 足以让对应应用协议能力可用。主模块 MUST NOT 维护具体应用插件的白名单或条件分支。

#### Scenario: 仅新增依赖即生效
- **WHEN** 主模块新增一个应用插件依赖而未修改主模块源码与配置文件
- **THEN** 该插件的通用授权入口 MUST 可用
- **AND** 配置了该插件标识的应用实例 MUST 能发起授权

#### Scenario: 未注册插件必须拒绝授权
- **WHEN** 应用实例引用的 `applicationPluginId` 没有对应插件
- **THEN** 系统 MUST 拒绝发起授权
- **AND** MUST NOT 使用其他插件处理该应用
### Requirement: 应用插件私有协议状态必须通过宿主提供的 scoped cache 管理

系统 SHALL 通过 `ApplicationPluginBootstrap.cacheFor(pluginId, version)` 向应用插件提供只作用于该插件命名空间的缓存视图。授权码、access token 与协议上下文等短期状态 MUST 存储在 scoped cache 中并设置有效期；一次性消费 MUST 使用 `getAndDelete` 或 CAS。插件 MUST NOT 为这些短期状态自建数据库表或依赖宿主事务回滚。SAML 签名密钥等持久材料 MUST NOT 存入缓存，MUST 通过宿主提供的 `ApplicationPluginStateService` 持久化；持久表结构 MUST 由宿主中央 `schema.sql` 拥有，插件 MUST NOT 直接访问数据库。

#### Scenario: 授权码通过 scoped cache 签发与消费

- **WHEN** 登录完成时应用插件签发一次性授权码
- **THEN** 授权码 MUST 写入该插件的 scoped cache 并设置短 TTL
- **AND** token 端点 MUST 使用 `getAndDelete` 消费，重复兑换 MUST 失败

#### Scenario: access token 使用 TTL 失效

- **WHEN** 应用插件签发 access token
- **THEN** token MUST 写入 scoped cache 并设置有效期
- **AND** 超过有效期的 token MUST 无法用于 userinfo 查询

#### Scenario: 宿主登录提交失败不要求插件状态回滚

- **WHEN** 插件已签发授权码或写入协议上下文，而宿主随后的登录态 CAS 失败
- **THEN** 系统 MUST NOT 依赖数据库事务回滚删除插件状态
- **AND** 残留状态 MUST 由 TTL 清理
- **AND** 客户端 MUST 能重新发起授权

#### Scenario: 插件命名空间隔离

- **WHEN** 两个应用插件分别写入授权码或协议上下文
- **THEN** 实际 key MUST 包含各自的插件标识
- **AND** 一个插件 MUST NOT 读取或覆盖另一个插件的状态

#### Scenario: 持久签名密钥不得进入缓存

- **WHEN** 应用插件需要保存 SAML 签名私钥等持久密钥材料
- **THEN** 该材料 MUST 通过 `ApplicationPluginStateService` 持久化
- **AND** MUST NOT 写入统一缓存
- **AND** MUST NOT 使用 JDBC 或 `DataSource` 直接读写数据库
- **AND** 缓存清空或重启 MUST NOT 改变已发布的签名证书

#### Scenario: 插件不得创建持久表

- **WHEN** 检查应用插件模块的源码和资源
- **THEN** MUST NOT 包含建表、改表或删表语句
- **AND** 持久表结构 MUST 由宿主中央 `schema.sql` 创建
- **AND** 插件 MUST 只通过 `ApplicationPluginStateService` 读写持久状态
### Requirement: 持久插件状态必须通过宿主状态存储管理

系统 SHALL 通过 `ApplicationPluginStateService` 向应用插件提供持久状态读写能力，状态 MUST 以 `pluginId + scope + stateKey` 隔离。契约 MUST 提供原子比较并替换（CAS）能力，供多实例并发更新使用；CAS 失败 MUST NOT 覆盖其他实例的更新。宿主 MUST 以中央 `plugin_state` 表实现该契约，状态值对宿主 MUST 保持不透明；插件 MUST NOT 依赖自有数据库表、直接执行 SQL 或通过 `ApplicationPluginBootstrap` 获取 `DataSource`。不同密钥材料 MUST 使用不同的 `stateKey`，MUST NOT 共用私钥材料。

#### Scenario: 并发首次生成只产生一个值

- **WHEN** 两个应用实例同时为同一 `pluginId + scope + stateKey` 生成持久状态
- **THEN** `putIfAbsent` MUST 只允许一个写入成功
- **AND** 未写入成功的实例 MUST 读取并使用已获胜的值
- **AND** 两个实例最终 MUST 得到相同状态

#### Scenario: 并发更新必须使用 CAS

- **WHEN** 两个实例同时读取同一状态并尝试写入不同结果
- **THEN** 只有基于最新状态的 CAS 写入 MUST 成功
- **AND** 另一个实例 MUST 收到失败结果并重新读取后重试

#### Scenario: CAS 失败不得丢失已提交更新

- **WHEN** 一个实例的 CAS 因其他实例先提交而失败
- **THEN** 该实例 MUST NOT 覆盖已提交状态
- **AND** 重新读取后 MUST 能看到其他实例的更新

#### Scenario: 插件之间状态隔离

- **WHEN** 两个应用插件使用相同的 `scope` 和 `stateKey`
- **THEN** 状态 MUST 按 `pluginId` 分开存储
- **AND** 一个插件 MUST NOT 读取或覆盖另一个插件的状态

#### Scenario: 作用域隔离

- **WHEN** 同一插件分别以 `global` 和 `tenant:<id>` 作用域读写同一个 `stateKey`
- **THEN** 两个作用域 MUST 分开存储
- **AND** 一个作用域的值 MUST NOT 出现在另一个作用域

#### Scenario: 状态值对宿主不透明

- **WHEN** 插件写入任意字符串状态值
- **THEN** 宿主 MUST 原样保存并返回该值
- **AND** MUST NOT 解析其中的协议语义

#### Scenario: 协议签名密钥不得共用

- **WHEN** SAML 与 OIDC 都需要签名密钥
- **THEN** 两者 MUST 使用不同的 `stateKey` 或密钥标识
- **AND** 一个协议的私钥 MUST NOT 用于另一个协议的签名

#### Scenario: 密钥集并发轮转不丢失状态

- **WHEN** 多个实例同时对同一签名密钥集执行轮转或激活
- **THEN** 密钥集更新 MUST 通过 CAS 或等价原子操作完成
- **AND** 最终密钥集 MUST NOT 丢失已激活密钥或产生两个 `ACTIVE`
### Requirement: 应用插件必须通过通用契约暴露签名密钥管理能力

系统 SHALL 在应用插件契约模块定义通用签名密钥管理契约，插件 MUST 暴露其全局签名密钥描述、密钥列表、轮转、激活、停用、销毁和紧急轮转。插件 MUST 实现该契约并拥有密钥材料格式；宿主 MUST 只聚合和转发，MUST NOT 解析 JWK、X.509 或协议私有密钥字段。未暴露签名密钥的插件 MUST 仍可正常加载和参与授权。

#### Scenario: OIDC 暴露 id_token 签名密钥

- **WHEN** 宿主查询已加载插件的签名密钥
- **THEN** OIDC 插件 MUST 暴露其全局签名密钥，`stateKey` 为 `oidc-id-token-signing`
- **AND** 该描述 MUST 包含算法、公钥发布位置和密钥状态

#### Scenario: SAML 暴露 IdP 断言签名密钥

- **WHEN** 宿主查询已加载插件的签名密钥
- **THEN** SAML 插件 MUST 暴露其全局签名密钥，`stateKey` 为 `saml-idp-signing`
- **AND** 该描述 MUST 包含算法、证书发布位置和密钥状态

#### Scenario: 宿主不解析密钥材料

- **WHEN** 插件返回密钥列表或公钥/证书
- **THEN** 宿主 MUST 原样展示插件提供的公开材料
- **AND** MUST NOT 解析或解释 JWK 字段、X.509 扩展或协议私有密钥内容

#### Scenario: 未实现契约的插件仍可加载

- **WHEN** 一个应用插件没有全局签名密钥或未实现密钥管理契约
- **THEN** 宿主 MUST 仍能加载该插件并参与授权
- **AND** 密钥管理清单 MUST 跳过该插件
### Requirement: 登录完成必须由插件生成跨站跳转指令

系统 SHALL 在登录态到达完成阶段时调用所属应用插件生成跨站跳转指令（CSRD），并由宿主或前端按 CSRD 的 `method`、`action`、`parameters`、`postParameters` 执行跳转。CSRD MUST 支持 GET query 与 POST form 两种形式。主模块 MUST NOT 为具体协议拼装授权码、`id_token`、SAMLResponse 或等价协议凭据。

#### Scenario: 应用插件生成 GET 跳转
- **WHEN** 登录完成且所属插件选择 GET 回跳
- **THEN** CSRD MUST 包含目标地址与 query 参数
- **AND** 浏览器 MUST 按这些参数回到 SP

#### Scenario: 应用插件生成 POST 跳转
- **WHEN** 登录完成且所属插件选择 POST 回跳
- **THEN** CSRD MUST 包含目标地址与表单参数
- **AND** 浏览器 MUST 通过隐藏表单提交回到 SP
### Requirement: 应用插件失败必须以契约错误语义传递

系统 SHALL 要求应用插件通过契约错误类型表达协议校验失败与配置非法，宿主 MUST 将其映射为对外错误码。宿主 MUST 将插件抛出的未预期运行时异常归入通用失败。响应体与应用日志 MUST NOT 泄露客户端密钥、授权码、令牌、`state`、`nonce` 等协议材料。

#### Scenario: 非法授权请求映射为协议错误
- **WHEN** 应用插件判定授权请求缺少必要参数或回调地址未登记
- **THEN** 宿主 MUST 返回可理解的授权失败响应
- **AND** 响应与日志 MUST NOT 包含客户端密钥、授权码、令牌、`state` 或 `nonce`

#### Scenario: 插件抛出未预期异常
- **WHEN** 应用插件在执行期间抛出契约之外的运行时异常
- **THEN** 宿主 MUST 归一为通用失败并中止本次授权
- **AND** MUST NOT 建立登录会话或签发协议凭据
### Requirement: 应用插件必须提供可管理的配置 schema

系统 SHALL 允许应用插件在插件 JAR 内提供 `META-INF/application-plugin/{pluginId}/schema.json` 并声明资源位置。未提供 schema 的插件 MUST 仍可加载并参与授权；宿主 MUST NOT 因 schema 缺失阻断启动或登录流程。管理面 MUST 能读取合法 schema；schema 缺失或非法时 MUST 只把该插件的配置描述标记为不可用。

#### Scenario: 插件提供合法 schema
- **WHEN** 已加载应用插件声明了一个存在的 schema 资源
- **THEN** 宿主 MUST 能读取该资源
- **AND** 管理面 MUST 能获得该插件的字段描述

#### Scenario: 插件未提供 schema
- **WHEN** 已加载应用插件未声明 schema 位置或资源不存在
- **THEN** 该插件 MUST 仍可参与授权与登录完成
- **AND** 宿主 MUST NOT 因 schema 缺失拒绝该插件

#### Scenario: 插件 schema 非法
- **WHEN** 应用插件的 schema 资源存在但无法解析或校验失败
- **THEN** 管理面 MUST 将该插件的配置描述标记为不可用
- **AND** 公开授权与登录 MUST 保持可用
### Requirement: 应用插件用户视图必须提供工号和部门编码

系统 SHALL 通过应用插件用户视图向插件提供稳定对外身份字段：工号、主部门编码和全部部门编码。数字用户 ID MUST 只用于宿主内部关联，MUST NOT 被应用插件写入 OIDC、SAML 或其他对外协议声明。部门编码 MUST 来自 `ud_dept.dept_code`，不得使用数字部门 ID 代替。

#### Scenario: 插件读取用户声明所需字段

- **WHEN** 应用插件需要生成 OIDC、SAML 或 OAuth2 用户声明
- **THEN** 用户视图 MUST 提供工号、用户名、显示名、邮箱、手机号、主部门编码和全部部门编码
- **AND** 用户视图 MAY 提供数字用户 ID 供宿主内部查找，但插件 MUST NOT 将其写入对外声明

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和多个兼职部门
- **THEN** 用户视图 MUST 提供主部门编码
- **AND** MUST 提供包含主部门和兼职部门的完整部门编码集合

#### Scenario: 用户没有有效部门

- **WHEN** 用户没有有效主部门或部门已归档
- **THEN** 应用插件 MUST 拒绝生成依赖部门编码的声明
- **AND** MUST NOT 使用空字符串或数字部门 ID 替代
### Requirement: 主模块必须通过通用登出入口分发退出请求

系统 SHALL 提供 `GET/POST /application/{applicationPluginId}/logout` 作为应用协议的统一登出入口。主模块 MUST 按插件标识查找插件、由插件校验登出请求并返回处置结论，处置为终止时 MUST 由主模块终止当前登录会话并清理会话 Cookie。主模块 MUST NOT 解释 `id_token_hint`、`SAMLRequest` 等协议字段，MUST NOT 为任一已注册插件维护登出分支。

#### Scenario: OIDC 应用通过通用入口登出

- **WHEN** 浏览器访问 `/application/oidc/logout` 并携带 OIDC 登出参数与 IdP 会话 Cookie
- **THEN** 主模块 MUST 调用 OIDC 插件校验并取得处置结论
- **AND** 结论为终止时 MUST 删除当前登录会话并清理会话 Cookie

#### Scenario: SAML 应用通过同一入口登出

- **WHEN** SP 浏览器访问 `/application/saml/logout` 并携带 LogoutRequest
- **THEN** 主模块 MUST 调用 SAML 插件校验并取得处置结论
- **AND** MUST NOT 在主模块代码中出现 SAML 协议解析分支

#### Scenario: 未注册的应用插件

- **WHEN** 登出路径中的 `applicationPluginId` 在当前进程中没有对应插件
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 回退到其他应用插件
- **AND** MUST NOT 终止当前登录会话

#### Scenario: 插件不支持登出

- **WHEN** 目标插件未实现登出解析（使用契约默认实现）
- **THEN** 系统 MUST 以归一化协议错误拒绝该请求
- **AND** MUST NOT 终止当前登录会话
### Requirement: 登出处置必须以中立契约类型交付并由主模块执行

系统 SHALL 以契约模块定义的登出会话视图向插件传递处置所需事实：当前会话用户数字 ID（无会话时为空）、当前登录会话标识、当前 issuer、请求方法与已确认事实。已确认事实 MUST 只能由服务端签发、绑定当前登录会话与本次登出参数、一次性消费的确认令牌产生；客户端提交的任何字面标记 MUST NOT 构成已确认依据。插件 MUST 以契约处置结论交付动作（立即终止或先确认）与可选的终止后回跳指令（CSRD）；会话终止、确认页呈现与回跳写出 MUST 由主模块执行，插件 MUST NOT 终止会话、写 Cookie 或接触 servlet 类型。

#### Scenario: 需要确认时由主模块呈现确认页

- **WHEN** 插件对本次登出返回先确认结论且用户尚未确认
- **THEN** 主模块 MUST 呈现确认页且 MUST NOT 先终止登录会话
- **AND** 用户确认后主模块 MUST 以已确认状态重新调用插件解析并按新结论执行

#### Scenario: 终止后回跳由主模块按指令写出

- **WHEN** 插件在处置结论中附带终止后回跳指令
- **THEN** 主模块 MUST 先终止登录会话并清理会话 Cookie
- **AND** MUST 按指令的 GET 或 POST 形式把浏览器送到指令目标，参数 MUST 原样带出（如 OIDC 的 `state`）

#### Scenario: 插件不承载会话终止

- **WHEN** 检查应用插件模块的登出解析实现
- **THEN** 其源码 MUST NOT 引用主模块会话存储、Cookie 管理或登录服务类型
- **AND** 处置结论 MUST 只表达结论与回跳指令，不含会话删除动作

#### Scenario: 客户端伪造的确认标记不构成确认

- **WHEN** 请求在未持有服务端签发的确认令牌时提交字面确认标记（例如参数值为 true 的自定义键）
- **THEN** 系统 MUST 按未确认处理：先呈现确认页且 MUST NOT 终止登录会话
- **AND** 伪造标记 MUST NOT 被记录或透传为已确认事实传给插件
### Requirement: 应用插件必须能声明默认图片资源

系统 SHALL 允许应用插件在插件 JAR 内提供 `META-INF/application-plugin/{pluginId}/default-icon.png` 并声明该资源位置。默认方法 MUST 按该约定返回位置，插件可覆盖。未提供声明、资源不存在或资源内容不是 png、jpeg、webp 位图时，宿主 MUST 将其视为无默认图；插件 MUST 仍可加载并参与授权，宿主 MUST NOT 因此阻断公开授权与登录流程。

#### Scenario: 插件提供合法默认图

- **WHEN** 已加载应用插件声明的默认图资源存在且内容为合法位图
- **THEN** 宿主 MUST 能读取该图片作为该插件的默认图
- **AND** 引用该插件的应用实例在无自定义图片时 MUST 能展示该默认图

#### Scenario: 插件未提供默认图

- **WHEN** 已加载应用插件未声明默认图位置或对应资源不存在
- **THEN** 宿主 MUST 将该插件视为无默认图
- **AND** 该插件 MUST 仍可参与授权与登录完成

#### Scenario: 默认图资源非法

- **WHEN** 已加载应用插件声明的默认图资源存在但内容不是 png、jpeg、webp 位图
- **THEN** 宿主 MUST 将其视为无默认图且 MUST NOT 对外提供该资源
- **AND** 该插件 MUST 仍可参与授权与登录完成
### Requirement: 应用插件必须提供门户启动能力

系统 SHALL 在应用插件契约中定义门户启动目标解析能力：输入应用实例视图，输出可选的启动目标地址。默认实现 MUST 表示不支持启动。门户与宿主 MUST 只按插件标识分发并使用插件返回的目标，MUST NOT 解释实例键含义或解析插件私有配置来拼装启动地址。

#### Scenario: SAML 插件返回 IdP 发起目标

- **WHEN** 门户请求已启用 SAML 应用的启动目标
- **THEN** SAML 插件 MUST 返回指向通用 SAML 授权入口且携带该 SP entityID 的 IdP 发起地址
- **AND** 登录完成后 MUST 按既有 IdP 发起流程向登记 ACS 下发未请求响应

#### Scenario: OIDC 与 OAuth2 插件返回登记的登录入口

- **WHEN** 门户请求已登记合法 SP 登录入口的 OIDC 或 OAuth2 应用启动目标
- **THEN** 所属插件 MUST 返回该登记的登录入口地址原值
- **AND** 后续授权请求 MUST 由 SP 发起，插件与宿主 MUST NOT 代拟授权参数

#### Scenario: 未实现的插件默认不支持

- **WHEN** 应用插件未覆盖门户启动能力
- **THEN** 契约默认实现 MUST 表示不支持启动
- **AND** 门户 MUST NOT 为该应用跳转，且该插件的授权与登录完成 MUST 保持可用

#### Scenario: 启动配置不可用时归一化为不支持

- **WHEN** 插件的启动配置缺失或非法
- **THEN** 插件 MUST 表示不支持启动而非返回部分拼装的目标
- **AND** 错误与日志 MUST NOT 回显实例私有配置原文或任何密钥材料

#### Scenario: 宿主拒绝形状不安全的启动目标

- **WHEN** 插件返回含控制字符/反斜杠、非 http(s) 协议、缺少 host、含内嵌凭据或以 `//` 开头的目标
- **THEN** 宿主 MUST 拒绝该目标并按不支持启动处理，MUST NOT 将其下发为跳转地址

#### Scenario: 宿主不解释启动地址来源

- **WHEN** 检查宿主与门户的启动实现
- **THEN** 其源码 MUST NOT 出现按插件标识拼装启动地址的分支
- **AND** MUST NOT 解析 client_id、entityID、signInUrl 或等价插件私有字段
