# asymmetric-encryption Specification

## Purpose

定义宿主非对称文本加解密能力的契约边界：独立 `iha1` 信封、按逻辑密钥与版本组织的非对称密钥对密钥环、`RSA_OAEP_SHA256` 与 `SM2` 两种纯公钥块加解密算法、失败关闭与敏感信息保护，并明确混合加密等后续能力的边界。

## Requirements

### Requirement: 统一非对称文本加解密与独立信封

系统 SHALL 提供非对称文本加解密服务，调用方按逻辑密钥名加密与解密字符串。密文 MUST 为自描述信封 `iha1.<algorithm>.<keyName>.<keyId>.<base64url(payload)>`，各段以 `.` 分隔；该信封 MUST 独立于对称 `ihc1` 信封语义，MUST NOT 改变既有 `ihc1` 信封的解析与加解密行为。解密 MUST 校验调用方逻辑密钥名与信封一致，并依据信封中的算法、逻辑密钥名与密钥版本定位配置。

#### Scenario: 加密产出可解析的 iha1 信封

- **WHEN** 调用方使用已配置非对称逻辑密钥加密非空明文
- **THEN** 返回密文 MUST 以 `iha1.` 开头并包含该逻辑密钥的 active keyId 与算法标识
- **AND** 密文 MUST NOT 包含原文明文

#### Scenario: 合法信封可往返解密

- **WHEN** 调用方解密由同一逻辑密钥与保留版本加密的非对称信封
- **THEN** 系统 MUST 返回原始明文

#### Scenario: 篡改或格式非法的信封被拒绝

- **WHEN** 非对称信封字段被修改、Base64URL 载荷非法、信封格式不完整或信封版本未知
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文
- **AND** MUST NOT 尝试按 `ihc1` 或其它版本语义解析

#### Scenario: 调用方密钥名与信封不一致

- **WHEN** 调用方使用与信封 `keyName` 不一致的逻辑密钥名解密
- **THEN** 系统 MUST 拒绝解密且 MUST NOT 尝试其它逻辑密钥

### Requirement: 信封头完整性绑定

非对称信封头（信封版本、算法标识、逻辑密钥名、keyId）SHALL 参与完整性绑定或等价校验。任一信封头字段被篡改、与密钥配置不匹配或算法不支持时，解密 MUST 失败关闭，MUST NOT 解出明文或回退其它算法或密钥。

#### Scenario: 篡改信封头导致解密失败

- **WHEN** 将有效非对称密文的 `algorithm`、`keyName` 或 `keyId` 替换为其它值后解密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 信封算法与密钥配置不匹配

- **WHEN** 非对称信封声明的算法与逻辑密钥配置的算法不一致
- **THEN** 系统 MUST 返回算法不支持错误且 MUST NOT 尝试其它算法

#### Scenario: 未注册算法标识失败关闭

- **WHEN** 非对称信封声明了未注册的算法标识
- **THEN** 系统 MUST 返回算法不支持错误且 MUST NOT 猜测或回退其它实现

### Requirement: 非对称密钥对配置与启动校验

系统 SHALL 通过 `identity-hub.crypto.asymmetric.keys.<keyName>` 为每个非对称逻辑密钥配置算法、`active-key-id`、`required` 与各 keyId 的密钥对材料：私钥 MUST 为 PKCS#8 DER 的 Base64 编码，公钥 MUST 为 X.509 SubjectPublicKeyInfo DER 的 Base64 编码；同一 keyId MUST 同时提供可解析且相互匹配的公私钥。`required=true` 的逻辑密钥 MUST 在启动时完成校验，任一材料缺失或非法 MUST 拒绝启动；`required` 缺省为 `false`，其密钥 MAY 在未使用时缺失，首次用于加解密时 MUST 失败关闭。

#### Scenario: 合法密钥对配置可正常加解密

- **WHEN** 逻辑密钥配置合法算法、有效 keyId 与相互匹配的 PKCS#8 私钥和 SubjectPublicKeyInfo 公钥
- **THEN** 加密使用 active 版本公钥并产出 `iha1` 信封
- **AND** 解密使用信封 keyId 对应私钥还原明文

#### Scenario: 公私钥不匹配被拒绝

- **WHEN** 某 keyId 配置的公钥与私钥不属于同一密钥对
- **THEN** 该密钥 MUST 被判定为非法
- **AND** `required=true` 时应用启动 MUST 失败

#### Scenario: RSA 密钥长度不足被拒绝

- **WHEN** 逻辑密钥算法为 `RSA_OAEP_SHA256` 且私钥或公钥强度低于 2048 位
- **THEN** 系统 MUST 拒绝使用该密钥（`required=true` 时拒绝启动）且 MUST NOT 继续加解密

#### Scenario: 密钥材料格式非法被拒绝

- **WHEN** 私钥或公钥不是合法 Base64、不是合法 PKCS#8 / SubjectPublicKeyInfo DER 或缺少任一侧材料
- **THEN** 系统 MUST 返回密钥非法或密钥不可用错误，失败关闭

#### Scenario: 可选密钥未配置时可启动

- **WHEN** 某个 `required=false` 的逻辑密钥未配置材料且启动过程未使用该密钥
- **THEN** 应用 MUST 正常启动
- **AND** 首次使用该密钥加解密时 MUST 返回密钥不可用错误

### Requirement: 非对称密钥多版本轮转与隔离

同一逻辑密钥 SHALL 支持同时保留多个密钥版本：加密只使用 active 版本对应的公钥，解密 MUST 按信封 keyId 使用对应保留版本私钥，MUST NOT 在版本未知或已移除时回退 active 版本或其它密钥。不同逻辑密钥 MUST 相互隔离，使用某一逻辑密钥生成的信封 MUST NOT 能被另一逻辑密钥解密。

#### Scenario: 切换 active 版本后新旧密文均可读

- **WHEN** 逻辑密钥新增密钥对版本并将 `active-key-id` 切换到新版本
- **THEN** 新加密 MUST 使用新版本 keyId
- **AND** 使用旧版本公钥加密的历史密文 MUST 仍可用保留的旧版本私钥解密

#### Scenario: 移除旧版本后旧密文失败关闭

- **WHEN** 逻辑密钥配置中删除某历史密钥版本后解密引用该版本的密文
- **THEN** 系统 MUST 返回密钥不可用错误且 MUST NOT 回退到 active 版本

#### Scenario: 逻辑密钥之间相互隔离

- **WHEN** 使用逻辑密钥 A 生成的信封以逻辑密钥 B 解密
- **THEN** 系统 MUST 拒绝且 MUST NOT 返回明文

### Requirement: 内置非对称算法与明文长度边界

系统 SHALL 内置两种纯公钥块加解密算法：`RSA_OAEP_SHA256`（RSA-OAEP，哈希与 MGF1 均为 SHA-256，RSA 密钥至少 2048 位）与 `SM2`（曲线 sm2p256v1，密文布局为 C1C3C2）。两者加密 MUST 使用每次加密独立的随机性，使相同明文重复加密得到不同密文；`RSA_OAEP_SHA256` 对超出算法明文长度上限的输入 MUST 拒绝且 MUST NOT 静默截断。

#### Scenario: 两种内置算法均可往返加解密

- **WHEN** 逻辑密钥分别配置为 `RSA_OAEP_SHA256` 与 `SM2` 并提供合法匹配密钥对
- **THEN** 两者加密产出的信封 `algorithm` 段分别为对应算法标识且解密可还原原始明文
- **AND** 相同明文在同一逻辑密钥下连续加密两次 MUST 产生不同密文

#### Scenario: RSA 明文超过长度上限被拒绝

- **WHEN** 调用方使用 `RSA_OAEP_SHA256` 加密超出该密钥允许长度的明文
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 截断明文或自动切换为混合加密

#### Scenario: 密文载荷或算法参数被篡改

- **WHEN** 非对称信封载荷（含 SM2 的 C1/C3/C2 或 RSA-OAEP 密文）被篡改后解密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 算法与密钥配置不匹配

- **WHEN** 逻辑密钥声明 `SM2` 却配置 RSA 密钥对，或声明 `RSA_OAEP_SHA256` 却配置 SM2 密钥对
- **THEN** 系统 MUST 拒绝该密钥材料并失败关闭

### Requirement: 非对称能力边界

本能力 SHALL 只提供纯公钥块加解密，MUST NOT 在非对称服务中实现混合加密、签名/验签或 KEM；后续新增混合加密等能力 MUST NOT 改变既有纯算法的 `iha1` 信封语义、密钥对模型与密钥轮转语义。

#### Scenario: 不自动降级为混合加密

- **WHEN** 调用方请求加密的明文超出纯非对称算法可处理范围
- **THEN** 系统 MUST 返回加密失败且 MUST NOT 自动改为对称封装或混合加密

#### Scenario: 签名与 KEM 不在本能力内

- **WHEN** 调用方查找非对称文本加解密服务
- **THEN** 该服务 MUST NOT 承诺签名/验签或密钥封装/解封装能力

### Requirement: 敏感信息不得泄露与失败关闭

非对称加解密错误、异常消息、日志与接口响应 MUST NOT 包含私钥、公钥材料原文、明文或完整密文；允许出现的元数据限于归一化错误码、逻辑密钥名、keyId 与算法标识。私钥 MUST 仅通过配置或环境变量注入，开发与生产配置 MUST NOT 内置默认非对称私钥。任何密钥缺失、非法、密文损坏或解密失败 MUST 返回稳定归一化错误，MUST NOT 回退明文、其它密钥或其它算法。

#### Scenario: 异常与日志脱敏

- **WHEN** 因密钥缺失、密钥非法、密文损坏、篡改或算法不支持产生错误
- **THEN** 错误消息与日志 MUST NOT 出现私钥、明文或完整密文

#### Scenario: 不内置默认私钥

- **WHEN** 检查仓库与生产配置中的非对称密钥项
- **THEN** MUST NOT 包含可用于生产或开发默认注入的非对称私钥材料

#### Scenario: 解密失败不回退明文

- **WHEN** 解密损坏、被篡改或密钥缺失的非对称密文
- **THEN** 操作 MUST 返回错误且 MUST NOT 返回密文本身或替代明文

### Requirement: 逻辑密钥 active 公钥只读导出

系统 SHALL 提供按逻辑密钥名导出当前 active 版本公钥的只读能力，返回逻辑密钥名、active keyId、算法标识与 X.509 SubjectPublicKeyInfo DER 的 Base64 公钥；MUST NOT 返回或记录私钥。导出 MUST 读取既有非对称密钥配置的 active 版本，密钥缺失、算法不支持或材料非法 MUST 失败关闭。

#### Scenario: 导出 active 公钥及元数据

- **WHEN** 调用方按已配置的合法非对称逻辑密钥名请求导出公钥
- **THEN** 系统 MUST 返回该逻辑密钥的 keyName、active keyId、算法标识与 X.509 SPKI DER Base64 公钥
- **AND** 返回结果 MUST 足以让外部客户端按现有 `iha1` 信封格式构造密文

#### Scenario: 导出不暴露私钥

- **WHEN** 调用方导出任意已配置逻辑密钥的公钥
- **THEN** 结果、异常消息与日志 MUST NOT 包含私钥材料、私钥或可还原私钥的字段
- **AND** 允许出现的元数据限于逻辑密钥名、keyId、算法标识与公钥

#### Scenario: 密钥轮转后导出新 active 版本

- **WHEN** 配置新增密钥版本并将 `active-key-id` 切换到新版本，同时保留旧版本材料
- **THEN** 公钥导出 MUST 返回新 active 版本的 keyId 与公钥
- **AND** 使用旧版本公钥生成、引用旧 keyId 的历史密文 MUST 仍可用保留的旧版本私钥解密

#### Scenario: 未配置或非法密钥失败关闭

- **WHEN** 调用方请求导出未配置逻辑密钥、active 版本缺失或材料非法的公钥
- **THEN** 系统 MUST 返回归一化加密错误
- **AND** MUST NOT 返回任何公钥、猜测默认密钥或回退其它逻辑密钥

### Requirement: 公钥导出不改变既有信封与能力边界

公钥导出 SHALL 只公开公钥与元数据，MUST NOT 改变既有 `iha1` 信封格式、算法分发、active 加密与按 keyId 解密语义。系统 MUST NOT 因导出能力新增私钥下发、客户端直接解密、混合加密、签名/验签或 KEM 行为。

#### Scenario: 导出后既有加解密语义保持不变

- **WHEN** 客户端使用导出的公钥按 `SM2` 规则构造 `iha1` 信封并提交
- **THEN** 服务端 MUST 能按既有 `iha1` 规则使用对应版本私钥解密
- **AND** 密钥版本移除后引用该版本的信封 MUST 继续失败关闭且不回退 active 版本

#### Scenario: 导出接口不返回私钥能力

- **WHEN** 检查公钥导出契约与公开响应的字段
- **THEN** 响应 MUST NOT 包含私钥、导出私钥的操作或明文解密入口
- **AND** 导出结果 MUST 仅限公钥与匹配元数据
