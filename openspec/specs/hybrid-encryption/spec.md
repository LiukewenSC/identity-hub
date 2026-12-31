# hybrid-encryption Specification

## Purpose

定义宿主混合文本加解密能力的契约边界：独立 `ihh1` 信封、复用非对称密钥对封装一次性 DEK、可配置内容算法与对称 AEAD 正文加密、信封头完整性绑定、失败关闭与敏感信息保护。

## Requirements

### Requirement: 统一混合文本加解密与独立信封

系统 SHALL 提供独立的混合文本加解密服务，调用方按逻辑密钥名加密与解密字符串。密文 MUST 为独立自描述信封 `ihh1.<wrapAlgorithm>.<contentAlgorithm>.<keyName>.<keyId>.<base64url(payload)>`，各段以 `.` 分隔；信封版本 MUST 独立于 `iha1` 与 `ihc1`，MUST NOT 改变既有对称与非对称信封的解析和加解密行为。解密 MUST 校验调用方逻辑密钥名与信封一致，并依据信封中的封装算法、内容算法、逻辑密钥名与密钥版本定位配置。

#### Scenario: 加密产出可解析的 ihh1 信封

- **WHEN** 调用方使用已配置非对称逻辑密钥加密非空明文
- **THEN** 返回密文 MUST 以 `ihh1.` 开头并包含封装算法、内容算法、逻辑密钥名、active keyId
- **AND** 密文 MUST NOT 包含原文明文或未封装 DEK

#### Scenario: 合法信封可往返解密

- **WHEN** 调用方解密由同一逻辑密钥与保留版本加密的合法混合信封
- **THEN** 系统 MUST 返回原始明文

#### Scenario: 篡改或格式非法的信封被拒绝

- **WHEN** 混合信封字段被修改、Base64URL 载荷非法、信封格式不完整或信封版本未知
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文
- **AND** MUST NOT 尝试按 `iha1` 或 `ihc1` 语义解析

#### Scenario: 调用方密钥名与信封不一致

- **WHEN** 调用方使用与信封 `keyName` 不一致的逻辑密钥名解密
- **THEN** 系统 MUST 拒绝解密且 MUST NOT 尝试其它逻辑密钥

### Requirement: 混合载荷布局与一次性 DEK

混合载荷 SHALL 为 `2 字节大端 wrappedLen || wrappedDEK || 对称载荷`，其中 `wrappedLen` 等于 `wrappedDEK` 字节长度且 `wrappedDEK` 至少 1 字节，对称载荷 MUST 为内容算法提供者输出的 `IV || ciphertext || tag`。每次加密 MUST 使用安全随机数生成一次性 DEK，长度 MUST 等于内容算法要求的密钥长度；DEK MUST NOT 来自配置、缓存或持久化存储，使用后 MUST 尽力清零。解封后 MUST 校验解出的 DEK 长度等于内容算法要求，长度不符 MUST 失败关闭。

#### Scenario: 载荷可正确切分并往返解密

- **WHEN** 系统加密任意非空明文得到混合信封
- **THEN** 载荷 MUST 能按 `wrappedLen` 无歧义切分为 `wrappedDEK` 与对称载荷
- **AND** 解密 MUST 解封出长度等于内容算法要求的 DEK 并还原明文

#### Scenario: 相同明文重复加密产生不同密文

- **WHEN** 对同一明文使用同一逻辑密钥连续加密两次
- **THEN** 两次密文 MUST 不相同且均可正确解密为原明文

#### Scenario: 载荷长度或 DEK 长度非法被拒绝

- **WHEN** `wrappedLen` 超出载荷范围、载荷被截断或解封得到的 DEK 长度与内容算法要求不一致
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文
- **AND** MUST NOT 继续执行正文解密

### Requirement: 信封头与整段密文完整性绑定

信封头（信封版本、封装算法、内容算法、逻辑密钥名、keyId）SHALL 参与完整性绑定：内容 AEAD 的附加认证数据 MUST 同时绑定信封头与 `wrappedDEK`；`RSA_OAEP_SHA256` 封装 MUST 以信封头字节作为 OAEP label；`SM2` 封装无 AAD 参数时 MUST 由内容 AEAD 的附加认证数据承担信封头绑定。任一信封头字段、`wrappedLen`、`wrappedDEK`、IV、密文或认证标签被篡改时，解密 MUST 在认证阶段失败关闭，MUST NOT 回退其它算法或密钥。

#### Scenario: 篡改信封头导致解密失败

- **WHEN** 将合法混合信封的 `wrapAlgorithm`、`contentAlgorithm`、`keyName` 或 `keyId` 替换为其它值后解密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 篡改 wrappedDEK 或长度前缀导致解密失败

- **WHEN** 修改合法混合信封的 `wrappedLen` 或 `wrappedDEK` 任一字节后解密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

#### Scenario: 篡改对称载荷导致认证失败

- **WHEN** 修改合法混合信封对称载荷中的 IV、密文或认证标签后解密
- **THEN** 系统 MUST 返回认证失败类归一化加密错误且 MUST NOT 返回明文

### Requirement: 复用非对称密钥对与版本轮转

混合加密 SHALL 复用 `identity-hub.crypto.asymmetric.keys.<keyName>` 的非对称密钥对配置与多版本模型，MUST NOT 新增密钥类型或密钥材料配置。加密 MUST 使用 active 版本公钥封装 DEK；解密 MUST 按信封 `keyId` 使用对应保留版本私钥解封，MUST NOT 在版本未知或已移除时回退 active 版本或其它密钥。信封 `wrapAlgorithm` MUST 与逻辑密钥配置的算法一致，不同逻辑密钥 MUST 相互隔离。

#### Scenario: 切换 active 版本后新旧密文均可读

- **WHEN** 非对称逻辑密钥新增密钥对版本并将 `active-key-id` 切换到新版本
- **THEN** 新加密 MUST 使用新版本 keyId
- **AND** 使用旧版本公钥封装的混合密文 MUST 仍可用保留的旧版本私钥解密

#### Scenario: 移除旧版本后旧密文失败关闭

- **WHEN** 非对称逻辑密钥配置中删除某历史版本后解密引用该版本的混合密文
- **THEN** 系统 MUST 返回密钥不可用错误且 MUST NOT 回退到 active 版本

#### Scenario: 封装算法与密钥配置不一致

- **WHEN** 混合信封声明的 `wrapAlgorithm` 与该逻辑密钥配置的算法不一致
- **THEN** 系统 MUST 返回算法不支持错误且 MUST NOT 尝试其它封装算法

#### Scenario: 逻辑密钥之间相互隔离

- **WHEN** 使用逻辑密钥 A 生成的混合信封以逻辑密钥 B 解密
- **THEN** 系统 MUST 拒绝且 MUST NOT 返回明文

### Requirement: 内容算法配置与默认值

系统 SHALL 通过 `identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm` 配置加密使用的内容算法，缺省 MUST 为 `AES_256_GCM`；可选值为已注册的对称认证加密算法（内置 `AES_256_GCM`、`AES_128_GCM`、`SM4_GCM`、`CHACHA20_POLY1305`）。非法配置项、未注册内容算法或引用未配置的非对称逻辑密钥 MUST 拒绝启动；信封声明未注册内容算法 MUST 解密失败关闭。解密 MUST 按信封 `contentAlgorithm` 选择已注册提供者，不要求等于当前配置，使切换内容算法后旧密文仍可解密。

#### Scenario: 未配置内容算法时使用默认 AES-256-GCM

- **WHEN** 某个已配置非对称逻辑密钥未配置 `hybrid.keys.<keyName>` 并使用混合服务加密
- **THEN** 产出的信封 `contentAlgorithm` 段 MUST 为 `AES_256_GCM` 且可正确解密

#### Scenario: 配置 SM4-GCM 后按配置加密

- **WHEN** 某逻辑密钥配置 `content-algorithm: SM4_GCM` 且应用启动成功
- **THEN** 使用该密钥新加密的信封 `contentAlgorithm` 段 MUST 为 `SM4_GCM` 且可正确解密

#### Scenario: 切换内容算法后旧密文仍可解密

- **WHEN** 将某逻辑密钥的 `content-algorithm` 从 `AES_256_GCM` 切换为 `SM4_GCM` 后解密此前生成的 `AES_256_GCM` 混合信封
- **THEN** 系统 MUST 按信封声明使用 `AES_256_GCM` 解密并还原明文

#### Scenario: 非法内容算法配置拒绝启动

- **WHEN** `hybrid.keys.<keyName>.content-algorithm` 为非法令牌、未注册算法或引用了未配置的非对称逻辑密钥
- **THEN** 应用启动 MUST 失败并给出归一化配置错误

#### Scenario: 信封声明未注册内容算法失败关闭

- **WHEN** 混合信封的 `contentAlgorithm` 段为未注册算法标识
- **THEN** 系统 MUST 返回算法不支持错误且 MUST NOT 猜测或回退其它算法

### Requirement: 任意长度明文与失败关闭

混合加密 SHALL 支持超过纯 `RSA_OAEP_SHA256` 单块明文上限的任意长度非空 UTF-8 文本；空明文 MUST 拒绝且 MUST NOT 产出信封。混合解密 MUST 只接受合法 `ihh1` 信封，MUST NOT 将纯非对称或纯对称信封当作混合信封解密；任一阶段失败 MUST 返回归一化加密错误，MUST NOT 返回明文、截断明文或自动切换纯算法。

#### Scenario: 超过纯 RSA 单块上限的明文可加解密

- **WHEN** 调用方使用 `RSA_OAEP_SHA256` 逻辑密钥通过混合服务加密长度超过 190 字节的 UTF-8 明文
- **THEN** 系统 MUST 成功产出 `ihh1` 信封并完整解密为原明文

#### Scenario: 空明文被拒绝

- **WHEN** 调用方传入空明文请求混合加密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 产出信封

#### Scenario: 非混合信封不被接受

- **WHEN** 将合法 `iha1` 或 `ihc1` 信封传给混合服务解密
- **THEN** 系统 MUST 返回归一化加密错误且 MUST NOT 返回明文

### Requirement: 敏感信息不得泄露

混合加解密错误、异常消息、日志与接口响应 MUST NOT 包含 DEK、私钥、密钥材料、明文或完整密文；允许出现的元数据限于归一化错误码、逻辑密钥名、keyId、封装算法与内容算法标识。密钥材料 MUST 仅通过既有非对称密钥配置或环境变量注入，混合加密配置 MUST NOT 存放任何密钥材料，仓库 MUST NOT 内置默认非对称私钥。

#### Scenario: 异常与日志脱敏

- **WHEN** 因密钥缺失、密钥非法、DEK 长度非法、密文损坏、篡改或算法不支持产生错误
- **THEN** 错误消息与日志 MUST NOT 出现 DEK、私钥、明文或完整密文

#### Scenario: 混合配置不含密钥材料

- **WHEN** 检查 `identity-hub.crypto.hybrid.keys` 配置结构
- **THEN** 该配置 MUST 只包含内容算法选择，MUST NOT 接受或回显密钥材料
