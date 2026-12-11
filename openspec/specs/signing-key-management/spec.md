# signing-key-management Specification

## Purpose

定义 OIDC 与 SAML 应用插件全局签名密钥的统一管理能力：受信管理面、密钥集状态机、轮转/激活/停用/销毁/紧急轮转语义，以及多实例一致性和私钥保护边界。

## Requirements

### Requirement: 管理面必须只管理全局签名密钥

系统 SHALL 在受信管理面提供全局签名密钥清单，覆盖 OIDC `id_token` 签名与 SAML IdP 断言签名两个插件。每个插件的签名密钥 MUST 为 `scope=global`，MUST NOT 按应用实例或租户拆分。管理响应 MUST 只包含公钥/证书和元数据，MUST NOT 返回私钥、原始密钥集或实例级凭据。

#### Scenario: 列出两个插件的全局签名密钥

- **WHEN** 管理员请求全局签名密钥清单
- **THEN** 响应 MUST 包含 OIDC `id_token` 签名与 SAML IdP 断言签名两个插件
- **AND** 两个插件的签名密钥作用域 MUST 为 `global`
- **AND** 响应 MUST NOT 包含按应用实例拆分的密钥

#### Scenario: 不返回私钥或原始密钥集

- **WHEN** 管理员查询密钥清单或任意单把密钥
- **THEN** 响应 MUST 只包含公钥/证书、`keyId`、状态、算法和时间戳
- **AND** MUST NOT 包含私钥参数、原始密钥集 JSON 或密钥库口令

#### Scenario: 实例级凭据不进入全局密钥清单

- **WHEN** 管理员查询全局签名密钥清单
- **THEN** 响应 MUST NOT 包含 `clientSecret`、`smtpPassword`、`sendKey` 或其他实例级凭据
- **AND** 实例级凭据 MUST 继续由各自配置页面管理

### Requirement: 每个插件必须有且只有一个 ACTIVE 签名密钥

每个插件的全局签名密钥 SHALL 维护一个密钥集，密钥状态 MUST 为 `NEXT`、`ACTIVE`、`RETIRED`、`DISABLED` 或 `DESTROYED`。同一插件 MUST 同时只有一把 `ACTIVE` 私钥用于新签名；`NEXT`、`ACTIVE` 与 `RETIRED` 公钥可以同时发布用于验签。

#### Scenario: 密钥集缺失时生成 ACTIVE 密钥

- **WHEN** 插件启动时没有持久化密钥集
- **THEN** 系统 MUST 生成一把密钥并标记为 `ACTIVE`
- **AND** 对应公钥 MUST 立即可被公开端点发布

#### Scenario: 激活新密钥后仍只有一把 ACTIVE

- **WHEN** 管理员激活一把 `NEXT` 密钥
- **THEN** 该密钥 MUST 变为 `ACTIVE`
- **AND** 原 `ACTIVE` MUST 变为 `RETIRED`
- **AND** 密钥集 MUST NOT 同时存在两把 `ACTIVE`

#### Scenario: 多把公钥同时发布

- **WHEN** 密钥集同时包含 `ACTIVE`、`NEXT` 与 `RETIRED`
- **THEN** 公开端点 MUST 发布这三类公钥
- **AND** `DISABLED` 与 `DESTROYED` 密钥 MUST NOT 被发布

### Requirement: 旧单密钥格式必须被拒绝

本工程未发布，系统 MUST NOT 迁移或兼容旧单密钥 `plugin_state` 格式（OIDC JWK、SAML `{privateKey, certificate}`）。启动时检测到旧格式 MUST 失败并返回归一化错误，MUST NOT 静默生成替代密钥。

#### Scenario: 旧格式启动失败

- **WHEN** 插件启动时读取到旧单密钥格式状态
- **THEN** 插件启动 MUST 失败
- **AND** MUST NOT 迁移旧格式或生成新密钥
- **AND** 运维 MUST 删除旧状态或重建数据库后才能启动

### Requirement: 轮转必须先发布新公钥再激活

轮转 SHALL 生成一把新的 `NEXT` 密钥并立即发布其公钥，但 MUST NOT 用于签名。激活 MUST 将 `NEXT` 转为 `ACTIVE`，原 `ACTIVE` 转为 `RETIRED`。`RETIRED` 密钥 MUST 停止签名，但公钥 MUST 继续发布，直到管理员显式停用。

#### Scenario: 轮转只生成 NEXT

- **WHEN** 管理员对某个插件执行轮转
- **THEN** 系统 MUST 生成一把 `NEXT` 密钥并发布其公钥
- **AND** 新签发的令牌或断言 MUST 仍使用原 `ACTIVE` 密钥

#### Scenario: 激活 NEXT 后切换签名密钥

- **WHEN** 管理员激活 `NEXT` 密钥
- **THEN** 新签发的令牌或断言 MUST 使用新的 `ACTIVE` 密钥
- **AND** 原 `ACTIVE` MUST 转为 `RETIRED`
- **AND** 公开端点 MUST 同时包含新旧公钥

#### Scenario: 退役密钥保留验签宽限期

- **WHEN** 密钥处于 `RETIRED`
- **THEN** 它 MUST NOT 用于新签名
- **AND** 它的公钥 MUST 继续发布，供验证方校验旧令牌或旧断言
- **AND** 管理员 MUST 可以在宽限期结束后将其停用

#### Scenario: 没有 NEXT 时拒绝激活

- **WHEN** 管理员尝试激活一把不存在的 `NEXT` 密钥
- **THEN** 系统 MUST 拒绝操作
- **AND** 当前 `ACTIVE` 密钥 MUST 保持不变

### Requirement: 停用与销毁必须区分停止使用和删除材料

停用 SHALL 将 `NEXT` 或 `RETIRED` 密钥转为 `DISABLED`，停止签名并从公开端点移除公钥。`ACTIVE` 密钥 MUST NOT 被直接停用，必须先激活另一把或使用紧急轮转。销毁 SHALL 只允许 `DISABLED` 密钥，删除私钥并标记 `DESTROYED`；`DISABLED` 与 `DESTROYED` 密钥 MUST NOT 重新启用或用于签名。

#### Scenario: 停用 NEXT 或 RETIRED 密钥

- **WHEN** 管理员停用一把 `NEXT` 或 `RETIRED` 密钥
- **THEN** 该密钥 MUST 变为 `DISABLED`
- **AND** 它的公钥 MUST 从公开端点移除

#### Scenario: 拒绝停用唯一 ACTIVE 密钥

- **WHEN** 管理员尝试停用当前唯一 `ACTIVE` 密钥
- **THEN** 系统 MUST 拒绝操作并提示先激活另一把密钥或使用紧急轮转
- **AND** 当前签名密钥 MUST 保持不变

#### Scenario: 销毁 DISABLED 密钥

- **WHEN** 管理员销毁一把 `DISABLED` 密钥
- **THEN** 系统 MUST 删除该密钥的私钥材料
- **AND** 状态 MUST 变为 `DESTROYED`
- **AND** 该密钥 MUST NOT 再被启用或用于签名

#### Scenario: 拒绝销毁非 DISABLED 密钥

- **WHEN** 管理员尝试销毁 `ACTIVE`、`NEXT` 或 `RETIRED` 密钥
- **THEN** 系统 MUST 拒绝操作
- **AND** 密钥状态和材料 MUST 保持不变

#### Scenario: 停用不追溯撤销已签发令牌

- **WHEN** 管理员停用一把密钥
- **THEN** 该密钥 MUST 停止签名并从公开端点移除
- **AND** 已签发的令牌或断言在到期前仍可能被验证方接受
- **AND** 管理界面 MUST NOT 声称停用可以立即追溯撤销这些令牌

### Requirement: 紧急轮转必须立即替换并移除旧密钥

紧急轮转 SHALL 使用已有 `NEXT` 密钥（如存在）或生成新密钥，立即激活为新 `ACTIVE`，并将旧 `ACTIVE` 转为 `DISABLED`（原因 MUST 为 `COMPROMISED`）。旧公钥 MUST 立即从公开端点移除。操作 MUST 要求管理员填写原因，并 MUST 提示已签发令牌或断言可能立即验签失败。

#### Scenario: 使用已有 NEXT 紧急轮转

- **WHEN** 管理员在有 `NEXT` 密钥时执行紧急轮转
- **THEN** 该 `NEXT` MUST 立即变为 `ACTIVE`
- **AND** 旧 `ACTIVE` MUST 变为 `DISABLED`，原因为 `COMPROMISED`
- **AND** 旧公钥 MUST 立即从公开端点移除

#### Scenario: 没有 NEXT 时生成新密钥紧急轮转

- **WHEN** 管理员在没有 `NEXT` 密钥时执行紧急轮转
- **THEN** 系统 MUST 生成一把新密钥并立即变为 `ACTIVE`
- **AND** 旧 `ACTIVE` MUST 变为 `DISABLED`，原因为 `COMPROMISED`
- **AND** 旧公钥 MUST 立即从公开端点移除

#### Scenario: 紧急轮转必须填写原因

- **WHEN** 管理员执行紧急轮转但没有提供原因
- **THEN** 系统 MUST 拒绝操作
- **AND** 当前 `ACTIVE` 密钥 MUST 保持不变

#### Scenario: 紧急轮转提示已签发令牌风险

- **WHEN** 紧急轮转成功
- **THEN** 管理界面 MUST 提示旧密钥签发的令牌或断言可能立即验签失败
- **AND** MUST NOT 声称这些令牌已被追溯撤销

### Requirement: 管理接口必须受保护且不泄露私钥

所有签名密钥管理接口 MUST 受管理端登录会话保护。无有效会话 MUST 被拒绝且 MUST NOT 返回任何密钥数据。响应、异常消息和应用日志 MUST NOT 包含私钥、原始密钥集、口令或可还原私钥的材料。每次密钥操作 MUST 记录结构化审计日志，至少包含动作、插件、`keyId`、结果和原因，MUST NOT 记录私钥。

#### Scenario: 未授权访问被拒绝

- **WHEN** 请求缺少有效的管理端登录会话
- **THEN** 系统 MUST 返回未授权错误
- **AND** MUST NOT 返回任何密钥数据

#### Scenario: 操作响应不含私钥

- **WHEN** 管理员执行查询、轮转、激活、停用、销毁或紧急轮转
- **THEN** 响应 MUST 只包含公钥/证书和元数据
- **AND** MUST NOT 包含私钥材料或原始密钥集

#### Scenario: 失败日志不含密钥材料

- **WHEN** 任意密钥操作失败
- **THEN** 应用日志 MUST NOT 包含私钥、原始密钥集或口令
- **AND** 错误消息 MUST 只包含归一化原因

#### Scenario: 记录密钥操作审计日志

- **WHEN** 密钥操作成功或失败
- **THEN** 系统 MUST 记录动作、插件、`keyId`、结果和原因
- **AND** 审计记录 MUST NOT 包含私钥材料

### Requirement: 多实例并发操作不得破坏密钥集

多个实例同时执行轮转、激活、停用或紧急轮转时，系统 SHALL 保证密钥集更新原子且最终一致。系统 MUST NOT 丢失已激活密钥，MUST NOT 产生两个 `ACTIVE` 密钥；竞争失败方 MUST 收到冲突错误，或在重试后得到一致结果。

#### Scenario: 并发轮转最多产生一把 NEXT

- **WHEN** 两个实例同时为同一插件执行轮转
- **THEN** 最多只有一把新密钥被创建为 `NEXT`
- **AND** 另一个操作 MUST 收到冲突错误，或读取到同一把 `NEXT`

#### Scenario: 并发激活不丢失密钥

- **WHEN** 两个实例同时尝试激活不同的 `NEXT` 密钥
- **THEN** 最终密钥集 MUST 只有一把 `ACTIVE`
- **AND** 另一把密钥 MUST 保持可识别状态，MUST NOT 丢失

#### Scenario: 损坏的密钥集不得静默替换

- **WHEN** 持久化密钥集无法解析或校验失败
- **THEN** 插件启动或密钥操作 MUST 失败
- **AND** MUST NOT 静默生成新密钥替换损坏状态
