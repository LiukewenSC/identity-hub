# pojo-object-conventions Specification

## Purpose

定版项目 POJO 对象的分层命名与跨层边界：HTTP 请求/响应、业务传递、插件 SPI 与持久化实体各有唯一后缀家族，类型归属与引用方向受架构测试强制，使对象身份可以仅凭名称与包位置判定。

## Requirements

### Requirement: HTTP 请求对象统一使用 Req 后缀

宿主普通 API 的请求体类型 SHALL 使用以 `Req` 结尾的名称并定义于宿主 dto 包；库模块的写入意图对象（`*Command`）MUST NOT 直接作为 HTTP 请求体，Controller SHALL 接收 `*Req` 并在服务边界转换为业务对象。

#### Scenario: 管理端创建请求

- **WHEN** 管理端提交创建用户、创建权限系统等请求体
- **THEN** Controller 接收类型 MUST 为对应的 `*Req`，且请求体中 MUST NOT 出现 `*Command` 或 `*Request` 类型的宿主对象

#### Scenario: 嵌套请求字段

- **WHEN** 请求体包含嵌套对象（如凭据、配置项）
- **THEN** 嵌套对象 MUST 同样使用 `*Req` 家族命名或业务值对象语义名，MUST NOT 使用无层级后缀的临时传输类

### Requirement: HTTP 响应对象统一使用 Resp 家族后缀

宿主普通 API 的返回体类型 SHALL 定义于宿主 dto 包并以 `Resp` 结尾；列表项、详情与分页 SHALL 分别使用 `*SummaryResp`/`*ItemResp`、`*DetailResp`、`*PageResp` 等形状中缀加 Resp 后缀的家族命名，MUST NOT 使用 `*Response`、`*Detail`、`*Summary`、`*View`、`*Dto` 作为宿主返回体后缀。

#### Scenario: 列表与详情返回

- **WHEN** 管理端列表接口与详情接口返回资源
- **THEN** 列表项类型 MUST 以 `SummaryResp` 或 `ItemResp` 结尾、详情类型 MUST 以 `DetailResp` 结尾，二者 MUST NOT 共用同一个扁平 Resp 类型

#### Scenario: 分页返回

- **WHEN** 管理端分页接口返回结果
- **THEN** 返回体类型 MUST 为 `*PageResp` 且内嵌列表项 Resp 类型，MUST NOT 直接返回库模块的 `*Page` 类型

### Requirement: 宿主响应类型归属与线格式不变

宿主 `*Req/*Resp` 类型 SHALL 由宿主内核与应用端（admin/portal）模块拥有并在服务边界完成与库读模型、业务对象的映射；收口过程 MUST 保持 HTTP 路径、JSON 字段名与类型不变，雪花 ID 的 `@JsonLongString` 字符串表示 MUST 随 Resp 字段保留。

#### Scenario: 用户详情线格式不变

- **WHEN** 客户端调用用户详情接口修改前后对比
- **THEN** 响应 JSON 的字段名、字符串型雪花 ID 与数字字段类型 MUST 与收口前一致

#### Scenario: 库读模型退回库内

- **WHEN** 检查宿主 Controller 的请求与返回签名
- **THEN** 签名中 MUST NOT 出现 `identity-hub-user-directory` 的 `UserDetail/UserPage` 或 `identity-hub-permission` 的 `*View` 类型，应出现宿主 Resp 类型

### Requirement: 新增 Req 与 Resp 使用 record 形态

收口后新增或改造的宿主请求与响应类型 SHALL 为 Java `record`，其组件即为 JSON 字段；MUST NOT 为同类对象保留可变 bean 与 record 两种形态并存。

#### Scenario: 旧可变响应类型改造

- **WHEN** 旧登录响应类与 `AuthInfoDto` 被收口
- **THEN** 对应类型 MUST 为 record 且位于宿主 dto 包，JSON 序列化结果 MUST 与改造前一致

### Requirement: 业务层传递对象采用 BO 伞命名

业务层 SHALL 按意图使用四种后缀：写入意图 `*Command`、读条件 `*Query`、内部步骤输出 `*Result`、仓储聚合输出 `*Bo`；超过两个查询参数 MUST 封装为 `*Query`，MUST NOT 使用 `Map` 承载查询条件或跨层数据。`*Result` MUST NOT 直接作为 HTTP 返回体。

#### Scenario: 服务边界写入

- **WHEN** 宿主服务调用库模块创建或修改
- **THEN** 传入对象 MUST 为 `*Command`，且该对象 MUST NOT 出现在 Controller 签名中

#### Scenario: 登录步骤结果不直接上网

- **WHEN** 登录服务产生步骤结果并返回给 Controller
- **THEN** Controller MUST 将其映射为 Resp 类型，MUST NOT 直接返回 `*Result` 类型

### Requirement: 形状名与语义名豁免

库模块的读模型 SHALL 保留 `Detail`、`Summary`、`View`、`Page` 形状名作为业务输出；`Message`、`Config`、`State`、`Session`、`Challenge` 等语义后缀及值对象裸名（仅凭领域名词即可表意，如 `PermissionSubject`、`PasswordCredential`）MUST NOT 被强制改加 `*Bo` 后缀。豁免仅适用于非 HTTP 边界的类型。

#### Scenario: 值对象保持裸名

- **WHEN** 代码审查业务传递对象
- **THEN** `PermissionSubject`、`AuthenticatedPrincipal` 等值对象 MUST 保持原名，MUST NOT 改名为 `*Bo`

#### Scenario: 形状名不越界上网

- **WHEN** 库读模型 `FunctionView`、`UserDetail` 被宿主使用
- **THEN** 其形状名 MAY 在库内保留，但 MUST 经宿主映射为 Resp 后才可出现在 HTTP 签名中

### Requirement: SPI 词汇族定版且与宿主术语隔离

插件契约 SHALL 使用语义词汇族：宿主调用输入 `*Request`、只读投影 `*View`、消息 `*Message`、配置 `*Config`、插件返回 `*Result`、值对象裸名；插件→宿主的解析输出 MUST NOT 以 `*Request` 命名。SPI 类型 MUST NOT 使用 `*Req`、`*Resp`、`*Bo`、`*Entity` 后缀。协议标准名豁免，协议端点返回格式 MUST 保持不变。

#### Scenario: 认证输入保持 Request

- **WHEN** 宿主向认证插件传递认证输入
- **THEN** 输入类型 MUST 保持 `*Request` 语义名，MUST NOT 改名为 `*Req` 或 `*Command`

#### Scenario: 发送与校验输入分离

- **WHEN** 宿主调用验证码插件的发送与校验方法
- **THEN** 两次调用 MUST 使用不同输入类型（发送类型不含验证码字段、校验类型必填验证码），MUST NOT 共用一个靠空字段区分阶段的类型

#### Scenario: 解析输出正名

- **WHEN** 应用插件解析授权请求并返回协议材料
- **THEN** 返回类型 MUST 使用表示解析结果的名称（如 `ParsedAuthorizationRequest`），MUST NOT 以 `*Request` 命名该插件→宿主输出

#### Scenario: 协议对象豁免

- **WHEN** OIDC/OAuth2 令牌或 SAML 请求对象被检查
- **THEN** 其协议标准命名与字段 MUST 保持不变，MUST NOT 为统一后缀而改名

### Requirement: SPI 结果不可变且模型形态统一

SPI 模型（请求、视图、结果与跳转指令）SHALL 为不可变 record；认证结果 SHALL 组合 `AuthenticatedPrincipal` 而非摊平复制其字段，MUST NOT 提供 setter 供宿主回填轨迹等上下文。配置解析型类 MAY 保持 final class 加解析工厂的形态；record 化 MUST 保持既有序列化字段名不变。

#### Scenario: 认证结果不可回填

- **WHEN** 认证插件返回认证结果给宿主
- **THEN** 结果中 MUST 包含组合的主体值对象，宿主 MUST NOT 通过修改结果对象回填 trace 等上下文，MUST 从自身上下文取得

#### Scenario: 认证端点响应不变

- **WHEN** 宿主完成凭据认证或跳转回调认证并返回给浏览器
- **THEN** 认证响应字段与回调重定向参数的取值 MUST 与改造前一致，其 traceId/loginStateId SHALL 由宿主上下文提供而非插件结果携带

#### Scenario: 跳转指令线格式不变

- **WHEN** 应用插件返回跨站跳转指令且宿主将其序列化给浏览器
- **THEN** 指令的 JSON 字段名与取值 MUST 与 record 化前一致

#### Scenario: 配置类型豁免

- **WHEN** 插件从实例配置解析出带默认值与校验的配置对象
- **THEN** 该类型 MAY 保持现有解析工厂形态，MUST NOT 因统一 record 而丢失默认值或校验行为

### Requirement: Entity 位于功能级 entity 包并与表对齐

每个持久化表 SHALL 对应一个以 `Entity` 结尾的 MyBatis-Plus 类，类 SHALL 位于所属功能或模块的功能级 `entity` 包，类名语义 SHALL 与 `@TableName` 对应的表对齐。仅供初始化脚本守卫、无运行时读写的表 MAY 豁免建 Entity，但 MUST 在规范中列明豁免及用途。

#### Scenario: 表与 Entity 对照检查

- **WHEN** 对照 `schema.sql` 表清单与 Entity 清单
- **THEN** 除列明豁免的表外，每张表 MUST 有且仅有一个对应功能级 `entity` 包中的 Entity 类

#### Scenario: seed_state 豁免

- **WHEN** 检查 `seed_state` 表
- **THEN** 该表 MUST 保持仅由 `data.sql` 种子守卫使用，MAY 不存在对应 Entity 类，且豁免原因 MUST 记录在规范中

### Requirement: 持久化类型不泄漏出持久化层

`*Entity`、`*Row` 与 `*Mapper` SHALL 只在持久化装配、仓储实现与 Mapper 接口中出现；对外 Repository 端口的入参/返回值 MUST NOT 为 Entity 或 Row，Service、Controller 与插件契约 MUST NOT 引用上述类型。模块内部仓储接口（internal 包）MAY 以内部行参数与读模型写入参数传值，但其类型 MUST NOT 出现在模块对外 API。`*Row` 形态按所在包定版：mapper 包为 class、repository 包为 record。

#### Scenario: 仓储接口返回业务对象

- **WHEN** 审查任一对外 Repository 端口签名
- **THEN** 返回值 MUST 为业务对象、读模型、`Optional` 或基本类型，MUST NOT 为 `*Entity` 或 `*Row`

#### Scenario: 非持久化层禁止引用

- **WHEN** 架构测试扫描 Service、Controller、插件模块
- **THEN** 其源码 MUST NOT 出现对 `*.entity`、`*.mapper` 类型的引用

### Requirement: 响应不得暴露敏感字段

宿主 `*Resp` SHALL 只包含该接口所需的展示字段；密码、密码哈希、验证码与密钥等材料 MUST NOT 进入 Resp，业务对象中的敏感字段 MUST 在宿主映射时被剔除，密钥类配置 MUST 只以已配置状态等非值形式出现。

#### Scenario: 创建用户响应

- **WHEN** 管理端创建用户成功并获得响应
- **THEN** 响应体 MUST NOT 包含密码或其哈希、验证码等敏感材料

#### Scenario: 插件配置详情

- **WHEN** 管理端查看认证源、通知源或应用实例详情
- **THEN** 密钥字段 MUST 只返回已配置状态，MUST NOT 返回密钥明文

### Requirement: 架构测试强制执行命名与边界规则

构建 SHALL 通过架构测试强制本规范：dto 包类型后缀、Controller 签名中库类型与 Command 的缺席、SPI 的宿主术语缺席、Entity 包位置与引用范围。违规 MUST 使 `mvn verify` 失败，规则豁免 MUST 集中列明（协议对象、seed_state 等）。

#### Scenario: 合规构建通过

- **WHEN** 在收口完成的代码上执行 `mvn -q verify`
- **THEN** 全部架构测试 MUST 通过

#### Scenario: 违规类型被拦截

- **WHEN** 任一模块新增不符合后缀或越界引用的类型
- **THEN** 对应架构测试 MUST 失败并指出违规类型，MUST NOT 静默通过
