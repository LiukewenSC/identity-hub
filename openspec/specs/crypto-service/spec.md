# crypto-service Specification
## Purpose

定义宿主统一加密服务的契约边界：自描述密文信封、按逻辑密钥与版本组织的密钥环、AES-256-GCM 默认加解密行为、失败关闭与敏感信息保护，为后续算法扩展提供稳定基础。

## Requirements
### Requirement: 统一文本加解密与自描述信封

系统 SHALL 提供宿主统一文本加解密服务，调用方按逻辑密钥名加密与解密字符串。密文 MUST 为自描述信封 `ihc1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>`，各段以 `.` 分隔；解密 MUST 依据信封中的版本、算法、逻辑密钥名与密钥版本定位配置，MUST NOT 在版本未知或已移除时回退到 active 版本或其它密钥。

#### Scenario: 加密产出可解析信封

- **WHEN** 调用方使用已配置逻辑密钥加密非空明文
- **THEN** 返回密文 MUST 以 `ihc1.` 开头并包含该逻辑密钥的 active keyId 与算法标识
- **AND** 密文 MUST NOT 包含原文明文

#### Scenario: 合法信封可往返解密

- **WHEN** 调用方解密由同一逻辑密钥与保留版本加密的信封
- **THEN** 系统 MUST 返回原始明文

#### Scenario: 篡改或格式非法的密文被拒绝

- **WHEN** 密文任一字段被修改、Base64URL 载荷非法或信封格式不完整
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 未知信封版本被拒绝

- **WHEN** 密文使用未支持的信封版本前缀
- **THEN** 系统 MUST 失败关闭且 MUST NOT 尝试按其它版本解析

### Requirement: 信封头完整性绑定

信封头（信封版本、算法标识、逻辑密钥名、keyId）SHALL 作为 AEAD 附加认证数据参与加解密。任何信封头字段被篡改、与密钥配置不匹配或算法不支持时，解密 MUST 在认证阶段失败，MUST NOT 解出明文或回退其它算法或密钥。

#### Scenario: 篡改信封头导致认证失败

- **WHEN** 将有效密文的 keyName、keyId 或算法标识替换为其它值后解密
- **THEN** 系统 MUST 返回认证失败错误且 MUST NOT 返回明文

#### Scenario: 信封头与密钥配置不匹配

- **WHEN** 信封中的 keyName 与配置中该 keyId 所属逻辑密钥不匹配
- **THEN** 系统 MUST 拒绝解密且 MUST NOT 尝试其它逻辑密钥

### Requirement: 默认算法为 AES-256-GCM

系统默认对称算法 SHALL 为 AES-256-GCM，使用 256 位密钥、每次加密独立生成的 12 字节随机 IV 与 128 位认证标签。密文载荷 MUST 为无填充 Base64URL 编码的 `IV || ciphertext || tag`；相同明文重复加密 MUST 产生不同密文。调用方 MUST NOT 需要感知 IV 与标签的拼接细节。

#### Scenario: 相同明文产生不同密文

- **WHEN** 对同一明文使用同一逻辑密钥连续加密两次
- **THEN** 两次密文 MUST 不相同且均可正确解密为原明文

#### Scenario: 载荷过短或标签损坏被拒绝

- **WHEN** 密文载荷长度不足或认证标签被破坏
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 未支持的算法标识被拒绝

- **WHEN** 密文声明的算法标识未被注册或与逻辑密钥声明的算法不一致
- **THEN** 系统 MUST 失败关闭且 MUST NOT 尝试其它算法

### Requirement: 配置化密钥环与版本轮转

系统 SHALL 通过 `identity-hub.crypto.symmetric.keys.<keyName>` 为每个逻辑密钥配置算法、`active-key-id`、`required` 及各 keyId 对应的密钥材料；密钥材料 MUST 为 Base64 编码的字节值，解码后长度 MUST 等于该逻辑密钥所声明内置算法要求的密钥长度。同一逻辑密钥 MUST 支持同时保留多个版本：加密只使用 active 版本，解密可按信封 keyId 使用任一保留版本；移除某版本后引用该版本的密文 MUST 解密失败。

#### Scenario: 切换 active 版本后新旧密文均可读

- **WHEN** 某逻辑密钥新增版本并将 `active-key-id` 切换到新版本
- **THEN** 新加密 MUST 使用新版本 keyId
- **AND** 使用旧版本加密的历史密文 MUST 仍可用保留的旧版本材料解密

#### Scenario: 移除旧版本后旧密文失败关闭

- **WHEN** 逻辑密钥配置中删除某历史版本后解密引用该版本的密文
- **THEN** 系统 MUST 返回密钥不可用错误且 MUST NOT 回退到 active 版本

#### Scenario: 非法密钥材料被拒绝

- **WHEN** 密钥材料不是合法 Base64 或解码后的长度与该逻辑密钥所声明算法要求的密钥长度不一致
- **THEN** 系统 MUST 拒绝使用或启动失败且 MUST NOT 继续执行加解密

#### Scenario: 对称配置前缀生效且旧前缀不再绑定

- **WHEN** 逻辑密钥配置写在 `identity-hub.crypto.symmetric.keys.<keyName>` 下
- **THEN** 系统 MUST 按该配置完成加解密
- **AND** 仅配置在旧前缀 `identity-hub.crypto.keys.<keyName>` 下的逻辑密钥 MUST NOT 被绑定为对称逻辑密钥；使用该逻辑密钥加解密 MUST 返回密钥不可用错误

### Requirement: 密钥校验时机与失败关闭

标记 `required=true` 的逻辑密钥 MUST 在应用启动时校验 active keyId 存在、算法支持且密钥材料合法，任一条件不满足 MUST 拒绝启动；`required` 缺省为 `false`，其密钥 MAY 在未使用时缺失，但首次用于加解密时 MUST 失败关闭。任何密钥缺失、非法、密文损坏或认证失败 MUST 返回归一化加密错误，MUST NOT 回退明文、其它密钥或其它算法。

#### Scenario: required 密钥缺失拒绝启动

- **WHEN** 应用启动时某个 `required=true` 的逻辑密钥缺少 active 版本、材料为空或材料非法
- **THEN** 应用启动 MUST 失败并给出归一化配置错误

#### Scenario: 可选密钥未使用时可启动

- **WHEN** 某个 `required=false` 的逻辑密钥未配置材料且启动过程未使用该密钥
- **THEN** 应用 MUST 正常启动
- **AND** 首次使用该密钥加解密时 MUST 返回密钥不可用错误

#### Scenario: 解密失败不回退明文

- **WHEN** 读取或解密一段损坏、被篡改或密钥缺失的密文
- **THEN** 操作 MUST 返回错误且 MUST NOT 返回密文本身或替代明文

### Requirement: 逻辑密钥隔离与调用方密钥归属

数据字典落库加密与 `sp_code` 载荷加密 MUST 分别使用逻辑密钥 `dictionary` 与 `sp-code`，二者 MUST 独立配置密钥材料且 MUST NOT 互相回退。`sp-code` 密钥 MUST 标记为 `required=true`；`dictionary` 密钥 MUST 允许按需缺失。使用某一逻辑密钥生成的信封 MUST NOT 能被另一逻辑密钥解密。

#### Scenario: 两处用途使用独立密钥

- **WHEN** 同时配置 `dictionary` 与 `sp-code` 两个逻辑密钥并分别加密
- **THEN** 两个信封 MUST 携带各自的 keyName 与 keyId
- **AND** 用 `dictionary` 密钥无法解密 `sp-code` 信封，反之亦然

#### Scenario: sp-code 密钥缺失阻断启动

- **WHEN** 应用以生产配置启动且 `sp-code` 逻辑密钥材料为空
- **THEN** 启动 MUST 失败且不得以空密钥或其它密钥继续运行

#### Scenario: dictionary 密钥缺失仅影响加密字典

- **WHEN** `dictionary` 逻辑密钥缺失但本次启动未读写加密字典定义
- **THEN** 应用 MUST 正常启动且 `sp-code` 加解密 MUST 不受影响

### Requirement: 敏感信息不得泄露

加密错误、异常消息、日志与接口响应 MUST NOT 包含密钥材料、明文或完整密文内容；允许出现的元数据限于归一化错误码、逻辑密钥名、keyId 与算法标识。密钥材料 MUST 仅通过配置或环境变量注入；开发占位密钥 MUST 明确仅限本地开发，生产环境 MUST 不提供默认密钥。

#### Scenario: 异常与日志脱敏

- **WHEN** 因密钥缺失、密钥非法、密文损坏或认证失败产生错误
- **THEN** 错误消息与日志 MUST NOT 出现密钥材料、明文或完整密文
- **AND** 错误 MUST 以稳定错误语义供调用方映射为业务错误

#### Scenario: 生产配置不内置默认密钥

- **WHEN** 检查生产配置中的加密密钥项
- **THEN** 密钥 MUST 为空占位并由环境变量提供
- **AND** 仓库文本 MUST NOT 包含可用于生产的真实密钥

### Requirement: 算法标识可扩展且未知算法失败关闭

系统 SHALL 以算法标识分发加解密实现，新增算法 MUST 通过注册新的算法标识接入而 MUST NOT 改变既有 `ihc1` 信封语义或既有调用方契约；未知算法标识 MUST 失败关闭。信封格式变更 MUST 使用新的信封版本标识，MUST NOT 改变既有版本解析语义。

#### Scenario: 注册新算法不改变既有信封行为

- **WHEN** 系统新增一种算法实现并为其注册新算法标识
- **THEN** 既有 `ihc1` AES-256-GCM 信封 MUST 继续按原语义加解密
- **AND** 调用方仍按逻辑密钥名调用而无需感知算法切换

#### Scenario: 未知算法标识失败关闭

- **WHEN** 遇到未注册的算法标识
- **THEN** 系统 MUST 返回不支持算法的归一化错误且 MUST NOT 尝试其它实现

### Requirement: 内置对称算法集合与密钥长度

系统 SHALL 内置以下使用 12 字节独立随机 IV 与 128 位认证标签的对称认证加密算法，载荷统一为 `IV || ciphertext || tag` 且继续使用 `ihc1` 信封：`AES_256_GCM`（默认，32 字节密钥）、`AES_128_GCM`（16 字节密钥）、`SM4_GCM`（16 字节密钥）、`CHACHA20_POLY1305`（32 字节密钥）。逻辑密钥通过配置的 `algorithm` 选用内置算法；未显式切换算法的既有逻辑密钥与密文 MUST 保持原语义。

#### Scenario: 配置新内置算法可加解密

- **WHEN** 逻辑密钥配置为 `AES_128_GCM`、`SM4_GCM` 或 `CHACHA20_POLY1305` 并提供对应算法要求长度的 Base64 密钥材料
- **THEN** 加密产出的信封第二段 MUST 为所配置的算法标识，且解密 MUST 还原原始明文
- **AND** 相同明文在同一逻辑密钥下连续加密两次 MUST 产生不同密文

#### Scenario: 新内置算法的密文篡改失败关闭

- **WHEN** 使用新内置算法加密得到的信封被篡改信封头、载荷、IV 或认证标签后解密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 算法与密钥长度不匹配被拒绝

- **WHEN** 逻辑密钥声明 `SM4_GCM` 或 `AES_128_GCM` 但密钥材料解码后为 32 字节，或声明 `AES_256_GCM` 或 `CHACHA20_POLY1305` 但密钥材料解码后为 16 字节
- **THEN** 系统 MUST 拒绝使用该密钥（`required=true` 时拒绝启动）且 MUST NOT 继续执行加解密

#### Scenario: 既有 AES-256-GCM 配置与密文不受影响

- **WHEN** 既有逻辑密钥 `dictionary` 与 `sp-code` 保持 `AES_256_GCM` 配置
- **THEN** 既有配置、信封格式与加解密行为 MUST 保持不变
