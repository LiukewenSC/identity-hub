# Spec Delta

## ADDED Requirements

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

## MODIFIED Requirements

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
