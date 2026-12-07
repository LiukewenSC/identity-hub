# Spec Delta

## REMOVED Requirements

### Requirement: 搴旂敤鎻掍欢蹇呴』鑳藉湪涓嶄緷璧栦富妯″潡鐨勫墠鎻愪笅鏋勫缓
**Reason**: Replaced by a rewritten requirement with the same boundary and updated terminology.
**Migration**: No data migration; development stage. Update application plugin modules to the rewritten contract.

### Requirement: 涓绘ā鍧楀繀椤婚€氳繃閫氱敤鎺堟潈鍏ュ彛鍒嗗彂搴旂敤鍗忚
**Reason**: Replaced by a rewritten requirement that keeps the generic authorization entry and explicitly delegates protocol parsing to the plugin.
**Migration**: No data migration; development stage. Update application plugin modules to the rewritten contract.

### Requirement: 璺ㄨ竟鐣屾暟鎹繀椤讳互涓珛濂戠害绫诲瀷浜や粯
**Reason**: The plugin-facing view now carries `applicationPluginInstanceId` and `applicationPluginInstanceKey`.
**Migration**: No data migration; development stage. Update application plugin modules to use the new view fields.

### Requirement: 搴旂敤鎻掍欢蹇呴』閫氳繃绋冲畾鏍囪瘑娉ㄥ唽骞舵棤闇€涓绘ā鍧楁敼鍔ㄥ嵆鍙彂鐜?
**Reason**: Replaced by a rewritten requirement with the same auto-configuration discovery contract.
**Migration**: No data migration; development stage. Update application plugin modules to the rewritten contract.

### Requirement: 鎻掍欢绉佹湁搴旂敤鍗忚鐘舵€佸繀椤荤敱鎻掍欢绠＄悊骞朵笌瀹夸富浜嬪姟瀵归綈
**Reason**: Replaced by a rewritten requirement with the same plugin-managed state and transaction boundary rules.
**Migration**: No data migration; development stage. Update application plugin modules to the rewritten contract.

### Requirement: 鐧诲綍瀹屾垚蹇呴』鐢辨彃浠剁敓鎴愯法绔欒烦杞寚浠?
**Reason**: Replaced by a rewritten requirement with the same CSRD contract.
**Migration**: No data migration; development stage. Update application plugin modules to the rewritten contract.

### Requirement: 搴旂敤鎻掍欢澶辫触蹇呴』浠ュ绾﹂敊璇涔変紶閫?
**Reason**: Replaced by a rewritten requirement with the same contract-error and sensitive-data rules.
**Migration**: No data migration; development stage. Update application plugin modules to the rewritten contract.

### Requirement: 应用插件可以声明配置 schema
**Reason**: The schema is now consumed by the application plugin instance management capability; the requirement is rewritten to include management-side behavior.
**Migration**: No data migration; development stage. Existing schema resources remain valid.

## ADDED Requirements

### Requirement: 应用插件必须能在不依赖主模块的前提下构建

系统 SHALL 将应用插件契约置于独立共享模块。应用插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件可以使用通用框架库完成装配、HTTP 端点、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录状态机、会话建立或登录态持久化。

#### Scenario: 插件模块声明最小依赖
- **WHEN** 检查任一应用插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含应用契约模块、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型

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

系统 SHALL 以契约模块定义的应用实例视图与登录会话视图向插件传递应用信息。应用实例视图 MUST 包含 `applicationPluginInstanceId`、`applicationPluginInstanceKey`、`applicationPluginId`、名称与插件私有 attributes；登录会话视图 MUST 包含登录态标识、用户 UUID、登录会话标识、回跳地址与完整授权参数。宿主 MUST NOT 以协议私有语义解释插件私有配置，也 MUST NOT 解释实例键的协议含义。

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

### Requirement: 插件私有应用协议状态必须由插件管理并与宿主事务对齐

系统 SHALL 允许应用插件拥有自己的授权码、令牌或协议上下文存储。插件 MUST 通过宿主交付的 `ApplicationPluginBootstrap` 取得数据源与宿主参数，MUST NOT 自建连接池或裸调 `DataSource.getConnection()`。插件私有状态的写入 MUST 与宿主登录完成时的事务提交共享事务边界，并 MUST 保证一次性消费与有效期。

#### Scenario: 插件安装即具备私有状态结构
- **WHEN** 主模块新增一个应用插件依赖且未修改宿主的建表脚本
- **THEN** 该插件 MUST 能在宿主数据源上自行完成私有状态结构初始化
- **AND** 系统 MUST 能正常发起并完成该应用的登录

#### Scenario: 宿主提交失败时插件状态回滚
- **WHEN** 插件已签发授权码或写入协议上下文而宿主随后的登录态更新失败
- **THEN** 系统 MUST 不留下协议状态已写入但登录态未完成的不一致结果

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
