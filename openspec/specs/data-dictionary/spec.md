# data-dictionary Specification

## Purpose

定义全局数据字典能力：通过可管理的字典定义为用户、部门与权限系统角色保存单值扩展信息，统一值类型校验、默认值、落库加密、存储策略分发与管理接口行为。

## Requirements

### Requirement: 字典定义管理接口

系统 SHALL 在 `/api/admin/v1/dictionary-definitions` 提供字典定义列表、分页、新增、修改和删除接口；请求与响应 MUST 使用独立模型，包含类型、编码、名称、值类型、大小限制、选项、存储加密标记、展示加密标记、脱敏规则配置、明文默认值、备注与毫秒时间戳。

#### Scenario: 新增 TEXT 定义成功

- **WHEN** 管理员提交有效的 `type`、`code`、`name`、`valueType=TEXT`、`maxLength`、`storageEncrypted`、`displayEncrypted`、`maskConfig` 与 `defaultValue`
- **THEN** 系统 MUST 持久化该字典定义并返回包含值类型、大小限制、加密标记、脱敏规则配置与明文默认值的响应

#### Scenario: 新增 LIST 定义保持选项顺序

- **WHEN** 管理员提交 `valueType=LIST` 与有序 `value`/`label` 选项
- **THEN** 系统 MUST 按提交顺序保存并返回选项

#### Scenario: 列表按类型过滤且不包含值数据

- **WHEN** 管理员请求 `GET /api/admin/v1/dictionary-definitions?type=USER` 且已存在 USER 与 DEPT 定义
- **THEN** 响应 MUST 只包含 USER 定义
- **AND** MUST NOT 包含任何对象的字典值

#### Scenario: 分页查询定义

- **WHEN** 管理员请求字典定义分页接口并可选传入 `type`、`page`、`size`
- **THEN** 响应 MUST 按定义主键稳定分页并同步返回匹配类型的总数

#### Scenario: 不支持的字典类型或值类型被拒绝

- **WHEN** 管理员提交未被任何值存储策略支持的 `type`，或 `valueType` 不在 `TEXT`、`NUMBER`、`LIST`、`BOOLEAN` 中
- **THEN** 系统 MUST 返回业务错误且不产生字典定义记录

### Requirement: 字典定义唯一性与建档字段不可变

同一 `(type, code)` MUST 全局唯一且不按权限系统隔离；`type`、`code`、`valueType` 与 `storageEncrypted` 建档后 MUST 不可修改。修改接口可更新 `name`、`remark`、大小限制、`options`、`displayEncrypted`、`maskConfig` 与 `defaultValue`，持久化后的建档字段 MUST 保持原值。

#### Scenario: 重复类型与编码被拒绝

- **WHEN** 已存在 `type=USER, code=employee_no` 的定义时再次新增相同 `(type, code)`
- **THEN** 系统 MUST 返回业务错误且原定义保持不变

#### Scenario: 修改可编辑字段成功

- **WHEN** 管理员对已有定义提交新的名称、备注、大小限制、选项、展示加密配置或默认值
- **THEN** 系统 MUST 保存允许修改的字段
- **AND** `type`、`code`、`valueType` 与 `storageEncrypted` MUST 保持建档值

#### Scenario: 修改请求携带不可变字段

- **WHEN** 修改请求试图变更 `type`、`code`、`valueType` 或 `storageEncrypted`
- **THEN** 系统 MUST NOT 改变这些建档字段

### Requirement: 字典编码与名称校验

新增时 `type`、`code`、`name` MUST 非空；`code` MUST 去除首尾空白后匹配统一 code 规则且最长 64 字符，`name` MUST 去除首尾空白且最长 128 字符，`remark` 最长 255 字符。`valueType` 为空时 MUST 默认 `TEXT`。

#### Scenario: 合法编码被接受

- **WHEN** 管理员提交 `employee_no`、`job-level` 或 `level.v2` 等合法编码
- **THEN** 系统 MUST 接受并保存去除首尾空白后的编码

#### Scenario: 非法编码被拒绝

- **WHEN** 管理员提交包含冒号、空格、非法字符或超过 64 字符的编码
- **THEN** 系统 MUST 返回字段错误且不产生定义记录

#### Scenario: 类型、名称或备注校验

- **WHEN** 管理员提交空类型、空名称或超过 255 字符的备注
- **THEN** 系统 MUST 拒绝请求且不产生定义记录

#### Scenario: 空值类型默认 TEXT

- **WHEN** 管理员新增定义时不提供 `valueType`
- **THEN** 系统 MUST 按 `TEXT` 定义处理

### Requirement: 类型专属配置必须合法

`TEXT` MUST 提供正整数 `maxLength`；`NUMBER` MUST 提供合法十进制 `maxValue`；`LIST` MUST 提供至少一个选项，选项 `value` 与 `label` 去空白后非空且 `value` 唯一并保持顺序；`BOOLEAN` 不要求大小限制，`LIST` 与 `BOOLEAN` 的大小限制 MUST 归一化为空；`storageEncrypted` 与 `displayEncrypted` 缺省均为 `false`。展示加密的适用范围与规则配置按展示加密相关要求校验。

#### Scenario: TEXT 缺少或提交非法最大长度被拒绝

- **WHEN** 新增 `TEXT` 定义时未提供正整数 `maxLength`
- **THEN** 系统 MUST 返回业务错误且不产生定义记录

#### Scenario: NUMBER 缺少或提交非法最大值被拒绝

- **WHEN** 新增 `NUMBER` 定义时未提供合法十进制 `maxValue`
- **THEN** 系统 MUST 返回业务错误且不产生定义记录

#### Scenario: LIST 选项非法被拒绝

- **WHEN** 新增 `LIST` 定义时选项为空、任一 `value` 或 `label` 为空白，或 `value` 重复
- **THEN** 系统 MUST 返回业务错误且不产生定义记录

#### Scenario: BOOLEAN 定义不需要大小限制

- **WHEN** 管理员提交合法的 `BOOLEAN` 定义且不提供大小限制
- **THEN** 系统 MUST 新增成功且响应中大小限制为空

### Requirement: 默认值必须符合当前定义

非空 `defaultValue` MUST 通过当前值类型、大小限制与选项校验并规范化；`null` 或空白默认值 MUST 归一化为未配置。`storageEncrypted=true` 的定义，其默认值 MUST 加密落库，查询定义响应 MUST 返回可读明文默认值；展示加密只影响对象读取的展示形态，不改变默认值落库形态与定义响应的明文语义。

#### Scenario: 默认值不符合定义被拒绝

- **WHEN** 管理员提交的默认值不符合类型格式、大小限制或 `LIST` 选项
- **THEN** 系统 MUST 返回业务错误且不产生定义记录

#### Scenario: 空白默认值视为未配置

- **WHEN** 新增或修改定义时提交 `null`、空字符串或空白默认值
- **THEN** 定义 MUST 保存为无默认值

#### Scenario: 加密默认值落库为密文并返回明文

- **WHEN** 管理员创建 `storageEncrypted=true` 且配置了默认值的定义
- **THEN** 数据库中默认值列 MUST 不是该明文
- **AND** 定义查询响应与未配置值对象的有效字典值 MUST 返回原明文（同时开启展示加密时对象读取按展示脱敏要求处理）

### Requirement: 定义修改语义与后续保存约束

修改定义时提供的 `name` 为空白 MUST 被拒绝，`name` 为 `null` MUST 保持原值；`remark` 与 `defaultValue` 为 `null` MUST 保持原值，空字符串 MUST 清除；大小限制与 `options` 为 `null` MUST 保持原值。更新 MUST 以最终配置校验默认值，且 MUST NOT 回查或改写已有字典值。

#### Scenario: 修改大小限制不清理旧值

- **WHEN** 将 `TEXT` 定义的 `maxLength` 调小，而某对象已保存超出新上限的值
- **THEN** 更新定义 MUST 成功
- **AND** 该对象读取时 MUST 仍返回原值
- **AND** 下次保存超过新上限的值 MUST 被拒绝

#### Scenario: 移除 LIST 选项不清理旧值

- **WHEN** 从 `LIST` 定义移除某选项，而某对象已保存该选项值
- **THEN** 更新定义 MUST 成功
- **AND** 该对象读取时 MUST 仍返回原选项值
- **AND** 再次保存该旧值 MUST 被拒绝

#### Scenario: 修改后默认值失效被拒绝

- **WHEN** 修改限制、选项或默认值后导致默认值不符合最终约束
- **THEN** 系统 MUST 返回业务错误且原定义保持不变

#### Scenario: 清空备注与默认值

- **WHEN** 管理员修改定义时提交空的 `remark` 与 `defaultValue`
- **THEN** 系统 MUST 清除两者且不改变其它字段

### Requirement: 字典定义随删除级联清理值

删除字典定义 MUST 在同一事务内先删除该定义对应的全部字典值，再删除定义本身；任一步失败 MUST 整体回滚；删除 MUST NOT 影响其它定义、其它字典值或目标业务对象。

#### Scenario: 删除带值的定义清理其值

- **WHEN** 管理员删除一个已有字典值的定义
- **THEN** 该定义及其全部值记录 MUST 不存在
- **AND** 目标业务对象本身 MUST 仍然存在

#### Scenario: 删除定义不影响其它定义

- **WHEN** 管理员删除字典定义 A
- **THEN** 其它字典定义及其值 MUST 保持不变

### Requirement: 字典值以单值文本持久化

字典定义 MUST 持久化于 `dict_define`，字典值 MUST 持久化于 `dict_value`；值表 MUST 以 `(dict_id, target_id)` 唯一，同一目标在同一字典定义下至多一个字符串值。目标 ID 对应用户、部门或权限系统角色主键，`ROLE` 定义全局适用于所有权限系统角色。

#### Scenario: 同一目标在不同定义下分别存值

- **WHEN** 同一用户分别保存两个 USER 类型字典定义的值
- **THEN** 值表中 MUST 产生两条记录，每个定义一条

#### Scenario: 重复保存覆盖原值

- **WHEN** 同一目标与同一字典定义再次保存新值
- **THEN** 该 `(dict_id, target_id)` MUST 仍只有一条记录且值更新为新值

#### Scenario: 不同目标的值相互独立

- **WHEN** 两个用户或不同权限系统中的两个角色分别保存同一定义的值
- **THEN** 每个目标 MUST 拥有各自独立的值记录

#### Scenario: 四种值类型均以字符串存取

- **WHEN** 分别保存 `TEXT`、`NUMBER`、`LIST` 与 `BOOLEAN` 类型定义的值
- **THEN** 值列与接口读取结果 MUST 均为字符串

### Requirement: 值读写删按目标类型分发

字典值的读取、保存与删除 MUST 按定义 `type` 选择值存储策略；自定义策略 MUST 优先于默认策略，默认策略 MUST 读写 `dict_value` 并支持 `USER`、`DEPT`、`ROLE`。新增策略实现 MUST 无需修改业务接口或定义管理接口即可接管某类型。

#### Scenario: 默认策略处理三类值

- **WHEN** 未注册任何自定义值存储策略
- **THEN** `USER`、`DEPT`、`ROLE` 类型值的读、写、删 MUST 均落在 `dict_value`

#### Scenario: 自定义 USER 策略接管

- **WHEN** 宿主为 `USER` 类型注册自定义值存储策略
- **THEN** `USER` 类型值的读、写、删 MUST 全部由自定义策略处理
- **AND** `DEPT` 与 `ROLE` 类型值 MUST 仍由默认策略处理

#### Scenario: 切换存储后业务契约不变

- **WHEN** `USER` 类型值改由自定义策略写入独立存储
- **THEN** 用户新增、修改、详情与删除请求对 `dicts` 的进出语义 MUST 保持不变

### Requirement: TEXT 与 BOOLEAN 值规则

保存 `TEXT` 值时，保存前明文字符串长度 MUST 不超过定义 `maxLength`，空白值 MUST 按清除处理；保存 `BOOLEAN` 值时，值 MUST 严格等于 `true` 或 `false`，其它大小写、数字或近似写法 MUST 被拒绝。

#### Scenario: TEXT 达到边界长度允许保存

- **WHEN** 保存的 `TEXT` 明文长度等于定义 `maxLength`
- **THEN** 系统 MUST 接受并保存该值

#### Scenario: TEXT 超过最大明文长度被拒绝

- **WHEN** 保存的 `TEXT` 明文长度超过定义 `maxLength`
- **THEN** 系统 MUST 返回业务错误且原值保持不变

#### Scenario: BOOLEAN 合法值保存

- **WHEN** 保存 `BOOLEAN` 值时提交 `true` 或 `false`
- **THEN** 系统 MUST 保存成功且读取返回同一字符串

#### Scenario: BOOLEAN 非法字符串被拒绝

- **WHEN** 保存 `BOOLEAN` 值时提交 `TRUE`、`1`、`yes` 等非 `true`/`false` 字符串
- **THEN** 系统 MUST 返回业务错误且原值保持不变

### Requirement: NUMBER 值十进制规则

`NUMBER` 值 MUST 仅接受可选负号、整数部分与可选小数部分组成的普通十进制写法，拒绝空白、正号、千分位、科学计数法与 `NaN`；数值 MUST 小于等于 `maxValue`，负数无下限。保存值与默认值 MUST 规范化为无多余前导零和末尾小数零的普通十进制，零统一为 `0`。

#### Scenario: 数字边界与负数允许

- **WHEN** `NUMBER` 定义 `maxValue=100.5`，保存 `100.5`、`-20` 或 `0`
- **THEN** 系统 MUST 接受保存

#### Scenario: 超过最大值被拒绝

- **WHEN** `NUMBER` 定义 `maxValue=100`，保存 `100.01` 或 `101`
- **THEN** 系统 MUST 返回业务错误且原值保持不变

#### Scenario: 非法数字格式被拒绝

- **WHEN** 保存 `NUMBER` 值时提交 `1e3`、`1,000`、`+10`、` 10 ` 或 `NaN`
- **THEN** 系统 MUST 返回业务错误且原值保持不变

#### Scenario: 数字保存时规范化

- **WHEN** 保存 `NUMBER` 值 `0010.50` 或 `0.00`
- **THEN** 系统 MUST 保存并返回 `10.5` 或 `0`

### Requirement: LIST 值选项规则

保存 `LIST` 值时，值 MUST 严格等于当前定义某个选项的 `value`；提交 `label`、已移除的旧选项或未配置的值 MUST 被拒绝。读取时接口 MUST 返回选项 `value`，找不到对应选项的旧值 MUST 原样返回而不报错。

#### Scenario: 保存合法选项值

- **WHEN** `LIST` 定义包含 `{value: "HIGH", label: "高级"}` 且保存 `HIGH`
- **THEN** 系统 MUST 保存成功且读取返回 `HIGH`

#### Scenario: 提交标签或未知值被拒绝

- **WHEN** `LIST` 定义保存时提交 `高级` 或不在当前选项中的值
- **THEN** 系统 MUST 返回业务错误且原值保持不变

#### Scenario: 已移除选项的旧值仍可读取

- **WHEN** 某对象已保存选项值 `LOW`，随后定义移除 `LOW` 选项
- **THEN** 读取该对象时 `dicts` MUST 仍包含 `LOW`
- **AND** 再次保存 `LOW` MUST 被拒绝

### Requirement: 数值等值按规范化结果比较

保存值与默认值 MUST 在各自规范化后比较是否相等；规范化后等于当前默认值的已保存值 MUST 按未覆盖处理，不保留显式值记录，读取时返回默认值。

#### Scenario: 规范化后等于数字默认值按未覆盖处理

- **WHEN** `NUMBER` 定义默认值为 `10`，保存值为 `010.0`
- **THEN** 两者规范化后 MUST 相等
- **AND** MUST NOT 保留显式值记录
- **AND** 读取 MUST 返回 `10`

### Requirement: 字典值读取默认值兜底

对象有效字典值映射 MUST 以已保存值优先，否则采用非空默认值；既无已保存值也无非空默认值的定义 MUST NOT 出现；默认值 MUST NOT 回写值表。映射 MUST 只包含与对象类型匹配的定义，键 MUST 为字典 `code`。开启展示加密的定义，其普通读取返回的生效值 MUST 按展示脱敏要求转换为脱敏形态。

#### Scenario: 已保存值优先返回

- **WHEN** 用户存在已保存的 USER 类型字典值且该定义同时配置了默认值
- **THEN** 用户详情 `dicts` MUST 返回已保存值（开启展示加密时为其脱敏形态）
- **AND** `DEPT`、`ROLE` 类型定义 MUST NOT 出现在该映射中

#### Scenario: 未设置值时返回默认值

- **WHEN** USER 类型定义配置了非空默认值但用户没有对应已保存值
- **THEN** 用户详情 `dicts` MUST 包含 `code -> 默认值`（开启展示加密时为默认值的脱敏形态）
- **AND** MUST NOT 因此产生该用户的字典值记录

#### Scenario: 无值且默认值为空时不出现

- **WHEN** 同一类型定义既无已保存值也无非空默认值
- **THEN** 该定义 MUST NOT 出现在对象的 `dicts` 映射中

### Requirement: 新增对象同事务写入字典值

新增用户、部门或角色时请求可选携带 `dicts`（`code -> 字符串`）；提供映射时 MUST 在新增主对象的同一事务内保存对应类型值。未知或跨类型 `code`、不合法值 MUST 抛业务错误并回滚主对象新增；空白值与规范化后等于当前默认值的值 MUST NOT 写入显式记录；缺失 `dicts` MUST 正常新增且不写值。

#### Scenario: 新增对象携带合法字典值

- **WHEN** 新增用户时携带 `dicts` 且键为有效的 USER 类型定义 `code`
- **THEN** 主对象 MUST 创建成功
- **AND** 对应字典值 MUST 被保存

#### Scenario: 非法编码或值校验失败使新增回滚

- **WHEN** 新增请求的 `dicts` 包含未知 `code`、其它类型 `code`，或值不符合定义约束
- **THEN** 系统 MUST 返回业务错误
- **AND** 主对象 MUST 未被创建且没有写入任何字典值

#### Scenario: 新增不带字典值正常成功

- **WHEN** 新增用户、部门或角色时不提供 `dicts`
- **THEN** 主对象 MUST 创建成功且不产生该对象的字典值记录

#### Scenario: 新增空白值或默认值不写显式记录

- **WHEN** 新增请求中某 `code` 的值为空白，或规范化后等于当前默认值
- **THEN** 主对象 MUST 创建成功
- **AND** 该 `code` MUST NOT 产生显式值记录

### Requirement: 修改对象按需全量替换字典值

修改对象时 `dicts` 缺失或为 `null` MUST 保持已存值不变；传入映射（含空映射）时 MUST 按当前对象类型全量替换：出现的 `code` 经校验规范化后保存或覆盖，未出现的已存 `code` 删除，值为空白或规范化后等于当前默认值的 `code` MUST 清除显式值；开启展示加密的定义提交脱敏回写值时按“脱敏值回写视为未修改”要求处理。未知或跨类型 `code`、不合法值 MUST 抛业务错误并回滚主对象与全部值变更。

#### Scenario: 不传字典值保持原值

- **WHEN** 修改请求不携带 `dicts` 或 `dicts` 为 `null`
- **THEN** 该对象已有字典值 MUST 保持不变

#### Scenario: 传入映射时全量替换

- **WHEN** 修改请求的 `dicts` 更新了一个已存 `code` 并省略了另一个已存 `code`
- **THEN** 出现的 `code` MUST 更新为新值
- **AND** 未出现的已存 `code` MUST 被删除

#### Scenario: 空映射清空全部值

- **WHEN** 修改请求传入空的 `dicts` 映射
- **THEN** 该对象当前业务类型下的全部显式字典值 MUST 被删除
- **AND** 读取时 MUST 按各定义默认值兜底

#### Scenario: 清空值回退默认值

- **WHEN** 修改请求把已有显式值的字段提交为空字符串且定义存在非空默认值
- **THEN** 该字段的显式值记录 MUST 被删除
- **AND** 之后读取 MUST 返回该默认值（开启展示加密时为默认值的脱敏形态）

#### Scenario: 保存值等于默认值按未覆盖处理

- **WHEN** 修改请求中某字段的值规范化后等于当前默认值
- **THEN** 该字段已有显式值记录 MUST 被删除

#### Scenario: 非法编码或值错误使修改回滚

- **WHEN** 修改请求的 `dicts` 包含未知或跨类型 `code`，或某个值不符合定义约束
- **THEN** 系统 MUST 返回业务错误
- **AND** 主对象修改与字典值变更 MUST 全部回滚

### Requirement: 落库加密与可替换加解密

`storageEncrypted=true` 的定义，其字典值与默认值落库前 MUST 加密，读取时解密；默认实现 MUST 委托宿主统一加密服务，使用逻辑密钥 `dictionary` 与 `ihc1` 信封格式的 AES-256-GCM，加解密 MUST 经独立且可替换的实现完成。密钥缺失、非法、密文损坏或解密失败 MUST 报错且 MUST NOT 回退明文或返回密文；未开启展示加密时接口与页面 MUST 返回可读明文；开启展示加密时按展示脱敏要求返回脱敏值。存储加密与展示加密 MUST 相互独立。

#### Scenario: 加密值落库为密文且读取为明文

- **WHEN** 对 `storageEncrypted=true`、`displayEncrypted=false` 的 `TEXT` 定义保存合法明文并随后查询对象详情
- **THEN** 数据库值列 MUST 不是该明文
- **AND** 详情响应 `dicts` MUST 返回原明文

#### Scenario: 默认实现使用统一加密服务

- **WHEN** 宿主未声明自定义文本加解密实现且写入 `storageEncrypted=true` 的字典值或默认值
- **THEN** 落库值 MUST 为以 `ihc1.` 开头、keyName 为 `dictionary` 的统一加密信封
- **AND** 读取 MUST 通过逻辑密钥 `dictionary` 的密钥环配置解密为原明文

#### Scenario: 替换加解密实现

- **WHEN** 宿主提供自定义文本加解密实现替换默认实现
- **THEN** 字典值与默认值的写入和读取 MUST 调用替换实现
- **AND** 字典校验、值存储策略与接口契约 MUST 无需修改

#### Scenario: 自定义策略接管时不接触加解密

- **WHEN** 某类型注册自定义值存储策略且该类型定义仅开启存储加密
- **THEN** 策略写入与读出的 MUST 仍是加密后的字符串
- **AND** 业务详情响应 MUST 返回解密后的明文

#### Scenario: 密钥缺失或解密失败不回退

- **WHEN** 使用存储加密定义时缺少 `dictionary` 密钥、密钥非法或读取到无法解密的密文
- **THEN** 操作 MUST 返回错误
- **AND** 响应 MUST NOT 返回密文或替代明文

#### Scenario: 字典密钥未配置时非加密定义仍可用

- **WHEN** `dictionary` 逻辑密钥未配置材料且本次操作只涉及 `storageEncrypted=false` 的定义
- **THEN** 定义与字典值读写 MUST 正常成功且不触发密钥校验失败

### Requirement: 内置功能与种子授权

字典定义管理接口 MUST 按内置功能 `data-dictionary` 的 `read`、`create`、`update`、`delete` 操作判定并默认拒绝。种子 MUST 注册该功能及对应菜单按钮，授予 `platform-admin` 与 `hr-admin` 全部操作、`permission-admin` 仅 `read`，不授予 `audit-admin` 与 `plugin-admin`；字典定义写操作 MUST 记录审计事件。

#### Scenario: 种子功能与授权完整

- **WHEN** 全新数据库执行基础初始化
- **THEN** 内置系统 MUST 存在 `data-dictionary` 功能及其菜单、按钮节点
- **AND** `platform-admin`、`hr-admin` MUST 持有 `*` 授权
- **AND** `permission-admin` MUST 只持有 `read` 授权

#### Scenario: 无权限调用被拒绝

- **WHEN** 已登录但不持有对应 `data-dictionary` 操作的请求调用字典定义接口
- **THEN** 系统 MUST 返回 403
- **AND** 字典定义与值 MUST 保持不变

#### Scenario: 字典定义写入记录审计

- **WHEN** 管理员成功新增、修改或删除字典定义
- **THEN** 系统 MUST 记录操作审计事件
- **AND** 审计详情 MUST NOT 记录加密定义的明文值或密钥材料

### Requirement: 展示加密配置由类型策略校验

`displayEncrypted` 缺省 MUST 为 `false`。仅 `USER` 且值类型为 `TEXT` 或 `NUMBER` 的定义允许开启展示加密；`DEPT`、`ROLE`、`LIST`、`BOOLEAN` 开启 MUST 被拒绝。开启时 `maskConfig` MUST 非空且规则类型已注册并通过配置校验；关闭时 `maskConfig` MUST 归一化为 `null`。`storageEncrypted` 与 `displayEncrypted` 相互独立，可任意组合。修改时 `displayEncrypted` 为 `null` MUST 保持原值，开启状态下 `maskConfig` 为 `null` MUST 保持原规则；修改展示加密配置 MUST NOT 改写已存值。

#### Scenario: USER 的 TEXT 与 NUMBER 定义可开启展示加密

- **WHEN** 管理员为 USER 类型的 TEXT 或 NUMBER 定义提交 `displayEncrypted=true` 与合法 `maskConfig`
- **THEN** 定义 MUST 保存成功
- **AND** 响应 MUST 包含 `displayEncrypted=true` 与规范化后的 `maskConfig`

#### Scenario: 非 USER 类型开启展示加密被拒绝

- **WHEN** 对 DEPT 或 ROLE 类型定义提交 `displayEncrypted=true`
- **THEN** 系统 MUST 返回业务错误且不产生或修改定义

#### Scenario: LIST 与 BOOLEAN 定义开启展示加密被拒绝

- **WHEN** 对 USER 类型的 LIST 或 BOOLEAN 定义提交 `displayEncrypted=true`
- **THEN** 系统 MUST 返回业务错误且不产生或修改定义

#### Scenario: 展示加密缺少或提交非法规则配置被拒绝

- **WHEN** 提交 `displayEncrypted=true` 但 `maskConfig` 为空、规则类型未注册或规则配置不合法
- **THEN** 系统 MUST 返回业务错误且不产生或修改定义

#### Scenario: 关闭展示加密清空规则配置

- **WHEN** 将已有定义的 `displayEncrypted` 修改为 `false`
- **THEN** 持久化与响应中的 `maskConfig` MUST 为 `null`

#### Scenario: 展示加密与存储加密相互独立

- **WHEN** 对 USER TEXT 定义分别提交仅 `storageEncrypted=true`、仅 `displayEncrypted=true` 或两者同时为 `true`
- **THEN** 三种组合 MUST 均可成功保存

#### Scenario: 修改展示加密配置不回写已存值

- **WHEN** 对已有值记录的定义开启、关闭或更换展示加密规则
- **THEN** 修改 MUST 成功且已存值记录 MUST NOT 被改写
- **AND** 后续普通读取 MUST 按新配置返回脱敏值或明文

#### Scenario: 修改未提交展示配置时保持原配置

- **WHEN** 修改请求中 `displayEncrypted` 为 `null`，或定义保持展示加密开启且 `maskConfig` 为 `null`
- **THEN** 系统 MUST 保持原有展示加密开关与规则配置

### Requirement: 脱敏规则由可扩展策略提供

展示脱敏 MUST 由可替换的规则策略按规则类型执行；系统 MUST 内置 `PHONE`、`EMAIL`、`NAME`、`ID_CARD` 与 `CUSTOM` 五种规则；宿主可注册自定义规则策略扩展规则类型；未注册规则类型 MUST 在定义新增或修改时被拒绝。规则策略 MUST 只处理字符串与配置，不与具体存储或加解密实现绑定。

#### Scenario: 内置五种规则类型可用于定义配置

- **WHEN** 定义提交内置五种规则类型之一及合法配置
- **THEN** 定义校验通过并持久化规范化后的规则配置

#### Scenario: 宿主自定义规则类型扩展

- **WHEN** 宿主注册支持新规则类型的规则策略并提交该规则类型的展示加密配置
- **THEN** 定义校验通过且读取脱敏值时调用该策略完成转换

#### Scenario: 未注册规则类型被拒绝

- **WHEN** 定义提交未内置且未由宿主策略支持的规则类型
- **THEN** 系统 MUST 返回业务错误且不产生或修改定义

### Requirement: 内置脱敏规则按规则类型转换值

内置脱敏规则 MUST 以 `*` 作为掩码字符，被隐藏的每个字符替换为一个 `*`（按原字符数计）。`PHONE` 保留前 3 与后 4 字符，总长不超过 7 时全掩码；`EMAIL` 在本地部分与域名均非空时保留本地部分首字符与 `@` 后域名，本地部分长度为 1 时本地字符也掩码为 `*`，缺少 `@` 或本地部分/域名为空时全掩码；`NAME` 保留首字符，长度为 1 时全掩码；`ID_CARD` 保留前 6 与后 4 字符，总长不超过 10 时全掩码；`CUSTOM` 要求 `prefix`、`suffix` 均为非负整数且二者之和大于 0，长度大于二者之和时保留首 `prefix` 与尾 `suffix` 字符、中间补 `*`，长度不大于二者之和时全掩码；非 `CUSTOM` 规则 MUST NOT 携带非空 `prefix` 或 `suffix`。

#### Scenario: PHONE 规则脱敏

- **WHEN** 对 `13800138000` 与 `1234567` 应用 `PHONE` 规则
- **THEN** 分别得到 `138****8000` 与 `*******`

#### Scenario: EMAIL 规则脱敏

- **WHEN** 对 `alice@example.com`、`a@example.com` 与 `not-an-email` 应用 `EMAIL` 规则
- **THEN** 分别得到 `a****@example.com`、`*@example.com` 与 `************`

#### Scenario: NAME 规则脱敏

- **WHEN** 对 `张三`、`欧阳娜娜` 与 `李` 应用 `NAME` 规则
- **THEN** 分别得到 `张*`、`欧***` 与 `*`

#### Scenario: ID_CARD 规则脱敏

- **WHEN** 对 `110101199001011234` 与 `1234567890` 应用 `ID_CARD` 规则
- **THEN** 分别得到 `110101********1234` 与 `**********`

#### Scenario: CUSTOM 规则脱敏与边界

- **WHEN** 对 `abcdef` 与 `abc` 应用 `prefix=1, suffix=2` 的 `CUSTOM` 规则
- **THEN** 分别得到 `a***ef` 与 `***`

#### Scenario: CUSTOM 规则或非 CUSTOM 规则配置非法被拒绝

- **WHEN** `CUSTOM` 规则的 `prefix` 或 `suffix` 为空、为负数或二者之和为 0，或非 `CUSTOM` 规则携带非空 `prefix`/`suffix`
- **THEN** 定义校验 MUST 返回业务错误且不产生或修改定义

### Requirement: 普通字典读取执行展示脱敏且失败关闭

普通字典读取（对象详情 `dicts` 与所有按目标装配读取）对开启展示加密的定义 MUST 先完成存储解密与默认值兜底，再返回生效值的脱敏形态；该行为对所有调用者一致，包括管理员与对象本人；展示加密定义的默认值同样返回脱敏形态，非展示加密定义按原规则返回明文。展示脱敏配置缺失、规则未注册或脱敏失败 MUST 返回业务错误且 MUST NOT 回退明文或返回空白替代值；管理端字典定义查询的 `defaultValue` MUST 保持可读明文。

#### Scenario: 普通读取对展示加密定义返回脱敏值

- **WHEN** USER 定义开启展示加密且目标存在已保存的有效值
- **THEN** 普通读取 MUST 返回该值的脱敏形态且响应中不出现明文

#### Scenario: 默认值兜底返回脱敏形态

- **WHEN** 展示加密定义配置了非空默认值，目标没有已保存值
- **THEN** 普通读取 MUST 返回默认值的脱敏形态
- **AND** MUST NOT 产生显式值记录

#### Scenario: 存储加密与展示加密叠加

- **WHEN** USER 定义同时开启存储加密与展示加密且目标存在已保存值
- **THEN** 普通读取 MUST 先按存储加密解密，再对明文执行展示脱敏
- **AND** 响应中 MUST NOT 出现明文或密文

#### Scenario: 仅存储加密定义仍返回明文

- **WHEN** 定义开启存储加密但未开启展示加密
- **THEN** 普通读取 MUST 返回存储解密后的可读明文

#### Scenario: 脱敏不可用时报错而非明文

- **WHEN** 展示加密定义的脱敏规则配置缺失、规则类型未注册或脱敏服务不可用
- **THEN** 普通读取 MUST 返回业务错误
- **AND** 响应 MUST NOT 出现明文或空白替代值

#### Scenario: 管理端定义查询保持可读默认值

- **WHEN** 管理员查询开启展示加密的定义列表或详情
- **THEN** 响应中的 `defaultValue` MUST 为可读明文，不因展示加密而脱敏

### Requirement: 脱敏值回写视为未修改

修改对象时，对开启展示加密的定义，若提交值等于当前生效值（已保存值经存储解密后的明文，否则为默认值）的脱敏形态，MUST 视为未修改：不校验、不写入、不删除已有显式值；当前生效值来自默认值时 MUST 保持无显式值记录。比较 MUST 在值规范化之前执行；空白提交仍按清除处理，其它值按新明文校验、规范化与保存。回写保护 MUST 仅作用于修改路径，新增路径 MUST NOT 把等于默认值脱敏形态的字面值判定为未修改。

#### Scenario: 回写已保存值的脱敏形态保留原值

- **WHEN** 目标已有展示加密字典值，修改请求提交的值等于当前生效值的脱敏形态
- **THEN** 修改 MUST 成功
- **AND** 原显式值 MUST 保持不变
- **AND** 后续普通读取 MUST 仍返回原值的脱敏形态

#### Scenario: 回写默认值的脱敏形态不产生显式值

- **WHEN** 目标没有展示加密定义的显式值且存在默认值，修改请求提交的值等于默认值的脱敏形态
- **THEN** 修改 MUST 成功
- **AND** MUST NOT 为该编码产生显式值记录
- **AND** 之后修改默认值 MUST 影响该对象的有效值

#### Scenario: 提交新的明文值正常保存

- **WHEN** 修改请求对展示加密定义提交不等于当前脱敏形态的新明文值
- **THEN** 系统 MUST 按现有规则校验并保存新值
- **AND** 后续普通读取 MUST 返回新值的脱敏形态

#### Scenario: 空白提交仍清除显式值

- **WHEN** 修改请求对展示加密定义提交空白值
- **THEN** 已有显式值 MUST 被删除并回退默认值兜底
- **AND** MUST NOT 视为脱敏回写

#### Scenario: NUMBER 脱敏形态回写不触发数字校验错误

- **WHEN** 展示加密 NUMBER 定义当前生效值为 `12345` 且脱敏形态为 `12***`，修改请求提交 `12***`
- **THEN** 修改 MUST 成功且原显式值 MUST 保持不变
- **AND** MUST NOT 返回数字格式业务错误

#### Scenario: 新增路径不启用回写保护

- **WHEN** 新增对象时提交的字面值恰好等于某展示加密默认值的脱敏形态且不等于默认值本身
- **THEN** 该字面值 MUST 按新明文校验并保存为显式值
- **AND** MUST NOT 被当作未修改跳过

### Requirement: 字典类型与脱敏策略独立于存储策略

字典类型专属展示规则、脱敏规则策略与值存储策略 MUST 相互独立：替换某类型的值存储策略 MUST NOT 改变该类型的展示规则；宿主可注册自定义类型展示规则决定类型是否允许展示加密及是否启用回写保护；未注册专属展示规则的类型 MUST 拒绝开启展示加密，且读取异常开启展示加密的定义时 MUST 失败关闭；值存储策略只接触存储形态字符串，不感知类型展示规则或加解密。

#### Scenario: 自定义存储策略接管时仍执行展示脱敏

- **WHEN** 某类型注册自定义值存储策略且该类型定义同时开启存储加密与展示加密
- **THEN** 策略写入与读出的 MUST 仍是密文
- **AND** 业务详情响应 MUST 返回存储解密后再按展示规则脱敏的结果

#### Scenario: 自定义类型展示规则扩展

- **WHEN** 宿主为某类型注册允许展示加密的自定义类型展示规则并提交合法定义
- **THEN** 定义 MUST 保存成功且普通读取 MUST 按该类型规则执行展示转换与回写保护

#### Scenario: 未注册类型展示规则失败关闭

- **WHEN** 未注册专属展示规则的类型尝试开启展示加密，或数据中异常存在开启展示加密的定义
- **THEN** 开启请求 MUST 被拒绝
- **AND** 读取异常定义 MUST 返回业务错误且不回退明文
