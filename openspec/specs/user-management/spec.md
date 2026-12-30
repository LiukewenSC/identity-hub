# user-management Specification

## Purpose

定义用户账号的管理端行为：内部数字主键、稳定工号、账号状态、密码凭据、主部门与兼职部门分配、归档和登录会话失效。

## Requirements

### Requirement: 用户必须有内部数字主键和稳定工号

系统 SHALL 使用 `ud_user.id` 作为用户内部主键，并使用 `employee_no` 作为对外身份键。`employee_no` MUST 非空、全局唯一、创建后不可修改且不可复用；数字 `id` MUST NOT 出现在 OIDC、SAML 或其他对外协议声明中。

#### Scenario: 创建用户生成内部主键

- **WHEN** 管理员提交合法的工号、用户名和用户资料创建用户
- **THEN** 系统 MUST 生成唯一的数字 `id`
- **AND** MUST 持久化工号并在管理端返回该用户标识

#### Scenario: 重复工号

- **WHEN** 创建或修改用户时提交已存在的 `employee_no`
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 产生两个具有相同工号的用户

#### Scenario: 修改工号

- **WHEN** 更新请求试图修改已创建用户的 `employee_no`
- **THEN** 系统 MUST 拒绝该修改
- **AND** 原工号 MUST 保持不变

#### Scenario: 归档后复用工号

- **WHEN** 创建一个与已归档用户相同 `employee_no` 的新用户
- **THEN** 系统 MUST 拒绝创建
- **AND** 归档用户的工号 MUST 继续保留

### Requirement: 用户资料必须包含身份和联系方式

系统 SHALL 保存用户名、姓名、昵称、邮箱、手机号和性别。用户名 MUST 全局唯一；非空邮箱和非空手机号 MUST 唯一。显示名 MUST 按昵称、姓名、用户名的顺序回退，不得要求调用方自行拼接。

#### Scenario: 显示名回退

- **WHEN** 用户填写了昵称
- **THEN** 用户视图的显示名 MUST 等于昵称
- **AND** 昵称为空但姓名存在时 MUST 回退到姓名
- **AND** 昵称和姓名都为空时 MUST 回退到用户名

#### Scenario: 用户名、邮箱或手机号冲突

- **WHEN** 创建或修改用户时提交已被其他用户占用的用户名、非空邮箱或非空手机号
- **THEN** 系统 MUST 拒绝写入并返回字段级冲突
- **AND** MUST NOT 覆盖已有用户的资料

#### Scenario: 联系方式为空

- **WHEN** 多个用户的邮箱或手机号为空
- **THEN** 系统 MUST 允许这些用户同时存在
- **AND** 按空邮箱或空手机号查询 MUST 返回空结果

### Requirement: 用户必须有且只有一个主部门

系统 SHALL 用 `ud_user_dept.is_primary` 区分主部门和兼职部门。每个用户 MUST 恰好有一个主部门，MAY 关联多个兼职部门；同一用户与同一部门 MUST 只有一条关联记录。

#### Scenario: 创建带主部门和兼职部门的用户

- **WHEN** 管理员提交一个主部门和一个或多个兼职部门创建用户
- **THEN** 系统 MUST 写入完整部门关联
- **AND** 主部门记录 MUST 为 `is_primary=1`
- **AND** 兼职部门记录 MUST 为 `is_primary=0`

#### Scenario: 缺少主部门

- **WHEN** 创建或更新用户时没有指定主部门
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 留下没有主部门的用户

#### Scenario: 多个主部门

- **WHEN** 提交的部门集合包含多个主部门
- **THEN** 系统 MUST 拒绝写入
- **AND** 用户原有部门关系 MUST 保持不变

#### Scenario: 重复部门关联

- **WHEN** 提交的部门集合包含重复部门
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 产生重复的用户部门关联

#### Scenario: 部门不存在或已归档

- **WHEN** 提交的主部门或兼职部门不存在、已归档或不是有效部门
- **THEN** 系统 MUST 拒绝写入
- **AND** MUST NOT 部分写入用户或部门关系

### Requirement: 用户状态必须区分启用、锁定和归档

系统 SHALL 以 `enabled`、`locked`、`archived` 分别表示账号总开关、管理员锁定和归档。归档 MUST NOT 物理删除用户；归档用户 MUST 不能登录，但 MUST 保留身份、凭据和部门关系。归档用户 MUST 可以恢复。

#### Scenario: 禁用、锁定和归档

- **WHEN** 管理员禁用、锁定或归档一个用户
- **THEN** 后续认证 MUST 按账号状态拒绝该用户
- **AND** 系统 MUST NOT 删除该用户的工号、凭据或部门关系

#### Scenario: 归档用户仍可管理

- **WHEN** 管理员查询包含已归档用户的管理列表
- **THEN** 已归档用户 MUST 可见并标记为归档
- **AND** 默认列表 MUST 不包含已归档用户

#### Scenario: 恢复归档用户

- **WHEN** 管理员恢复一个已归档用户
- **THEN** 系统 MUST 清除归档状态
- **AND** 工号和关联数据 MUST 保持原值

### Requirement: 密码凭据必须独立管理且允许缺失

系统 SHALL 将密码凭据保存在 `ud_user_credential`，并与用户保持一对一关系。密码 MUST 允许为空，以支持只使用外部认证、邮箱验证码或短信验证码的用户。密码哈希 MUST NOT 出现在任何管理响应、日志、认证轨迹或会话中。

#### Scenario: 创建无密码用户

- **WHEN** 管理员创建用户且不提供初始密码
- **THEN** 系统 MUST 创建用户和凭据记录
- **AND** 密码字段 MUST 为空
- **AND** 密码认证 MUST 失败，其他认证方式 MUST 不受影响

#### Scenario: 设置或重置密码

- **WHEN** 管理员为用户设置或重置密码
- **THEN** 系统 MUST 只保存密码哈希
- **AND** 响应 MUST NOT 包含明文密码或哈希

#### Scenario: 停用密码凭据

- **WHEN** 管理员将 `credential.enabled` 设为 false
- **THEN** 密码认证 MUST 被拒绝
- **AND** 邮箱、短信和外部认证 MUST 不受该开关影响

### Requirement: 用户列表必须支持搜索、过滤和分页

系统 SHALL 提供用户管理列表，支持按工号、用户名、姓名、昵称、邮箱和手机号搜索，按部门、启用状态、锁定状态和归档状态过滤，并返回分页结果。按部门过滤 MUST 支持是否包含子部门；默认 MUST 匹配主部门和兼职部门，`primaryOnly=true` 时 MUST 只匹配主部门。默认 MUST 排除已归档用户。

#### Scenario: 关键字搜索

- **WHEN** 管理员输入工号、用户名、姓名、昵称、邮箱或手机号的一部分
- **THEN** 系统 MUST 返回匹配的用户
- **AND** 结果 MUST 遵守分页参数

#### Scenario: 按部门过滤

- **WHEN** 管理员按部门过滤用户并选择包含子部门
- **THEN** 系统 MUST 返回该部门及其所有后代部门的主部门或兼职用户
- **AND** 未选择包含子部门时 MUST 只返回直接归属该部门的用户

#### Scenario: 仅主部门过滤

- **WHEN** 管理员开启“仅主部门”并按部门过滤
- **THEN** 系统 MUST 只返回主部门属于该部门（或其后代，若包含子部门）的用户
- **AND** 仅通过兼职关系关联该部门的用户 MUST 不出现在结果中

#### Scenario: 兼职用户匹配

- **WHEN** 用户的主部门是研发中心，同时在市场部兼职
- **THEN** 按市场部过滤且未开启“仅主部门”时 MUST 返回该用户
- **AND** 管理端 MUST 能识别该用户是通过兼职部门匹配的

#### Scenario: 分页边界

- **WHEN** 管理员请求超出范围的分页参数
- **THEN** 系统 MUST 使用受控的默认值和最大值
- **AND** MUST NOT 一次返回不受限制的全部用户

### Requirement: 用户状态变更必须立即失效登录会话

系统 SHALL 在用户被禁用、锁定或归档时立即删除该用户的 `login_session`。删除会话 MUST 与状态变更处于同一事务边界；OAuth2 访问令牌本期 MUST NOT 被主动撤销，按各自过期时间失效。

#### Scenario: 禁用用户后会话失效

- **WHEN** 管理员禁用一个已有登录会话的用户
- **THEN** 该用户的 `login_session` MUST 被删除
- **AND** 浏览器再次发起 SSO 登录时 MUST NOT 复用旧会话

#### Scenario: 锁定或归档用户后会话失效

- **WHEN** 管理员锁定或归档一个已有登录会话的用户
- **THEN** 该用户的 `login_session` MUST 被删除
- **AND** 状态变更和会话删除 MUST 一起提交或一起回滚

#### Scenario: OAuth2 令牌到期前仍有效

- **WHEN** 用户被禁用但已签发的 OAuth2 access token 尚未过期
- **THEN** 本期系统 MAY 继续接受该令牌直到过期
- **AND** 该行为 MUST 在文档中明确为已知限制

### Requirement: 用户管理必须保护敏感信息

系统 MUST NOT 在管理响应、错误消息、认证轨迹、登录会话或应用日志中输出明文密码、密码哈希或完整的凭据字段。字段级错误 MUST 只包含字段名和错误类型。

#### Scenario: 创建或重置密码后的响应

- **WHEN** 管理员创建用户或重置密码成功
- **THEN** 响应 MUST 只返回用户标识和状态
- **AND** MUST NOT 返回明文密码或密码哈希

#### Scenario: 冲突错误不回显敏感值

- **WHEN** 创建用户因用户名、邮箱、手机号或工号冲突失败
- **THEN** 错误 MUST 只标识冲突字段
- **AND** MUST NOT 回显用户提交的密码或其他敏感值

### Requirement: 密码过期与锁定截止时间必须由策略驱动执法

系统 SHALL 在成功设置或重置密码时按当前用户策略计算 `password_expired_time`（策略关闭过期时置空）；密码认证在口令正确但已过期时 MUST 被拒绝（见密码认证插件规格）。`account_locked_deadline` MUST 由失败锁定策略写入、到期自动失效，管理员 MUST 能通过解锁动作清除。普通用户资料修改接口 MUST NOT 直接写入这两个字段，管理端 MUST 只读展示并提供解锁动作。

#### Scenario: 设密计算过期时间

- **WHEN** 管理员为用户设置或重置密码且过期策略启用（90 天）
- **THEN** 系统 MUST 写入约等于当前时刻加 90 天的 `password_expired_time`
- **AND** 响应 MUST NOT 包含明文密码或密码哈希

#### Scenario: 关闭过期策略时置空

- **WHEN** 过期策略关闭且管理员为用户重置密码
- **THEN** 系统 MUST 将该用户 `password_expired_time` 置空

#### Scenario: 解锁清除截止时间

- **WHEN** 管理员对存在未来锁定截止时间的用户执行解锁
- **THEN** 系统 MUST 清空 `account_locked_deadline`
- **AND** MUST NOT 修改该用户的启用、管理员锁定、归档或凭据状态

#### Scenario: 普通修改不写执法字段

- **WHEN** 管理员通过普通用户修改接口提交用户资料
- **THEN** 系统 MUST NOT 因该请求修改 `password_expired_time` 或 `account_locked_deadline`

### Requirement: 用户头像必须通过文件引用保存并校验归属

系统 SHALL 在 `ud_user` 上以可空的 `avatar_file_id` 保存头像文件引用，用户视图 MUST 返回该引用（雪花 ID 按字符串表示，无头像时为空）。绑定头像时，域服务 MUST 校验目标文件存在且处于就绪状态、`bizType` 为头像类、且上传者为目标用户本人或操作者具备管理员权限；校验不通过 MUST 拒绝绑定且 MUST NOT 改变现有头像引用。更换头像成功后，旧头像文件 MUST 被提交删除。

#### Scenario: 本人绑定自己上传的头像

- **WHEN** 已登录用户上传位图头像并请求将其绑定为自己的头像
- **THEN** 系统 MUST 校验文件就绪、业务类型与上传者归属通过后更新该用户的头像引用
- **AND** 后续用户视图 MUST 返回新的头像文件引用

#### Scenario: 借用他人上传的文件被拒绝

- **WHEN** 用户请求把另一用户上传的文件绑定为自己的头像
- **THEN** 系统 MUST 拒绝绑定
- **AND** 该用户的头像引用 MUST 保持不变

#### Scenario: 非头像类文件被拒绝绑定

- **WHEN** 绑定请求指向业务类型不是头像类或已删除的文件
- **THEN** 系统 MUST 拒绝绑定
- **AND** 系统 MUST NOT 把无效文件引用写入用户记录

#### Scenario: 管理员为用户设置头像

- **WHEN** 管理员上传头像并为其管理的用户绑定
- **THEN** 系统 MUST 允许绑定
- **AND** 用户视图 MUST 返回该头像引用

#### Scenario: 更换头像后旧文件被删除

- **WHEN** 用户在已有头像时绑定新头像文件
- **THEN** 系统 MUST 先更新头像引用为新文件
- **AND** 旧头像文件 MUST 被提交删除，后续按旧文件 ID 读取 MUST 按不存在处理

### Requirement: 用户管理支持数据字典扩展字段

用户新增与修改请求 MAY 携带可选 `dicts`（字典编码到字符串值）；其校验、默认值归一化、同事务写入、展示脱敏与脱敏回写保护 MUST 遵循 `data-dictionary` 规格。用户详情响应 MUST 返回 USER 类型的有效 `dicts` 映射（开启展示加密的定义返回脱敏形态）；用户列表与分页摘要 MUST NOT 新增 `dicts` 字段；用户归档与恢复 MUST 保留其字典值。

#### Scenario: 创建用户时写入字典值

- **WHEN** 管理员创建用户并携带合法的 USER 类型 `dicts`
- **THEN** 用户 MUST 创建成功
- **AND** 对应字典值 MUST 在创建用户的同一事务内保存

#### Scenario: 创建用户时字典校验失败回滚

- **WHEN** 创建用户的 `dicts` 包含未知、跨类型或不符合定义约束的值
- **THEN** 系统 MUST 返回业务错误
- **AND** 用户 MUST NOT 被创建且没有写入任何字典值

#### Scenario: 创建用户不启用展示加密回写保护

- **WHEN** 创建用户时提交的字面值恰好等于某展示加密默认值的脱敏形态且不等于默认值本身
- **THEN** 该字面值 MUST 按新明文校验并保存为显式值
- **AND** MUST NOT 被当作未修改跳过

#### Scenario: 修改用户字典值保持与全量替换

- **WHEN** 管理员修改用户时省略 `dicts` 或提交 `null`
- **THEN** 该用户已有字典值 MUST 保持不变
- **WHEN** 管理员修改用户时提交非空或空的 `dicts` 映射
- **THEN** 系统 MUST 按当前 USER 类型定义全量替换该用户显式值

#### Scenario: 修改用户时提交脱敏回写值视为未修改

- **WHEN** 管理员修改用户且 `dicts` 中某展示加密编码的值等于当前生效值的脱敏形态
- **THEN** 修改 MUST 成功
- **AND** 该编码原显式值 MUST 保持不变；当前生效值来自默认值时 MUST NOT 产生显式值记录

#### Scenario: 用户详情返回有效字典值

- **WHEN** 管理员查询存在已保存 USER 字典值或默认值的用户详情
- **THEN** 响应 `dicts` MUST 包含有效 `code -> value` 映射
- **AND** 仅开启存储加密而未开启展示加密的定义 MUST 返回明文
- **AND** 开启展示加密的定义 MUST 返回脱敏形态
- **AND** DEPT 与 ROLE 类型定义 MUST NOT 出现在该映射中

#### Scenario: 用户列表不返回字典值

- **WHEN** 管理员查询用户列表或分页摘要
- **THEN** 响应项 MUST NOT 包含 `dicts` 字段

#### Scenario: 用户归档与恢复保留字典值

- **WHEN** 管理员归档一个存在字典值的用户
- **THEN** 用户 MUST 被标记为归档且其字典值 MUST 保持不变
- **WHEN** 管理员恢复该归档用户
- **THEN** 其原有字典值 MUST 仍按展示规则可读取（展示加密定义保持脱敏形态）
