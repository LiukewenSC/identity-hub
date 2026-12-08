# Spec Delta

## MODIFIED Requirements

### Requirement: 认证源插件必须能在不依赖主模块的前提下构建

系统 SHALL 将认证源插件契约、用户目录契约与缓存契约置于独立共享模块。插件模块 MUST NOT 依赖主模块 artifact，MUST NOT 引用主模块的领域实体、仓储、服务、配置类或异常类型。插件模块可以使用通用框架库完成装配、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录流程编排。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一认证源插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含认证契约模块、用户目录契约模块、共享 identity-hub-core 模块、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现主模块 artifact
- **AND** 插件源码 MUST NOT 引用主模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的认证源插件 MUST 无需修改源码即可重新编译通过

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

### Requirement: 认证轨迹读写权必须由宿主独占

系统 SHALL 由主模块独占认证轨迹的创建、归属校验、结果回填与使用标记。插件 MUST NOT 获得轨迹仓储或等价的轨迹写入能力。轨迹存在性、未过期、状态为待认证、插件标识匹配与认证源实例匹配校验 MUST 由宿主在执行插件协议逻辑之前完成。

#### Scenario: 轨迹归属校验失败时不执行协议逻辑

- **WHEN** 回调携带的轨迹标识对应一条已认证、已被使用或已过期的轨迹
- **THEN** 宿主 MUST 拒绝该回调并返回轨迹失效错误
- **AND** 宿主 MUST NOT 调用插件的协议求值逻辑

#### Scenario: 轨迹与认证源实例不匹配

- **WHEN** 回调解析出的轨迹所属认证源实例与请求路径中的实例不一致
- **THEN** 系统 MUST 拒绝认证且 MUST NOT 回填成功身份

## REMOVED Requirements

### Requirement: 插件私有认证状态由插件自行管理且与宿主事务对齐

**Reason**: 流程状态统一迁入缓存后，插件不再通过宿主数据源自建私有表，也不再把状态写入与宿主轨迹回填绑定在同一数据库事务中。

**Migration**: 使用 `PluginBootstrap.cacheFor(pluginId, version)` 获取 scoped cache；短期状态设置 TTL，一次性状态使用 `getAndDelete` 或 CAS；重放保护由宿主认证轨迹 CAS 承担，删除失败的状态由 TTL 清理。

## ADDED Requirements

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
