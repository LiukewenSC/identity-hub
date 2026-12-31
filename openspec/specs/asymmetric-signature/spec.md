# asymmetric-signature Specification

## Purpose

定义宿主独立非对称签名/验签能力的契约边界：`ihs1` 自描述签名信封与头绑定、独立签名密钥配置与多版本轮转（支持纯验签公钥）、`RSA_PSS_SHA256` 与 `SM2_SM3` 两种内置算法、失败关闭与敏感信息保护，并明确与加密能力、外部协议互通及插件签名密钥管理的边界。

## Requirements

### Requirement: 统一签名验签与独立 ihs1 信封

系统 SHALL 提供非对称签名与验签服务，调用方按逻辑密钥名对非空 UTF-8 文本签名与验签。签名结果 MUST 为自描述信封 `ihs1.<algorithm>.<keyName>.<keyId>.<base64url(signature)>`，各段以 `.` 分隔，令牌字符集与无填充 Base64URL 约定与现有信封一致。签名 MUST 使用 active 版本私钥并携带其 keyId；验签 MUST 校验调用方 keyName 与信封 keyName 一致，并依据信封算法、keyName 与 keyId 定位配置与公钥。

#### Scenario: 签名产出可解析的 ihs1 信封

- **WHEN** 调用方使用已配置且具备 active 私钥的逻辑密钥签署非空文本
- **THEN** 返回签名 MUST 以 `ihs1.` 开头并包含算法标识、逻辑密钥名与该 active keyId
- **AND** 重复签署同一文本 MUST 产出不同签名值（随机化算法）

#### Scenario: 合法签名可验签通过

- **WHEN** 调用方以相同逻辑密钥名、原文与签名信封调用验签
- **THEN** 系统 MUST 验签通过且不修改原文
- **AND** 验签 MUST 仅按信封 keyId 使用对应保留版本公钥

#### Scenario: 篡改或格式非法的签名信封被拒绝

- **WHEN** 签名信封段数、版本、令牌、Base64URL 载荷非法，或签名载荷、信封头任一字段被修改
- **THEN** 系统 MUST 返回归一化签名/信封错误且 MUST NOT 视为验签通过
- **AND** MUST NOT 尝试按 `ihc1`、`iha1` 或 `ihh1` 语义解析

#### Scenario: 调用方密钥名或原文不一致

- **WHEN** 调用方传入的 keyName 与信封不一致，或待验签文本与签名时原文不一致
- **THEN** 系统 MUST 验签失败且 MUST NOT 尝试其它逻辑密钥或版本

#### Scenario: 空文本被拒绝

- **WHEN** 调用方以 null 或空文本调用签名或验签
- **THEN** 系统 MUST 返回归一化签名错误且 MUST NOT 产出或通过签名

### Requirement: 信封头完整性绑定

签名信封头（版本、算法标识、逻辑密钥名、keyId）SHALL 与待签原文一起纳入签名输入，并以无歧义分隔，防止信封头被替换或跨用途复用。信封头字段与密钥配置不匹配、算法不支持或版本不存在时，验签 MUST 失败关闭，MUST NOT 回退 active 版本、其它逻辑密钥或其它算法。

#### Scenario: 篡改信封头导致验签失败

- **WHEN** 将有效签名信封的 `algorithm`、`keyName` 或 `keyId` 替换为其它值后验签
- **THEN** 系统 MUST 返回归一化错误且 MUST NOT 验签通过

#### Scenario: 信封算法与密钥配置不匹配

- **WHEN** 签名信封声明的算法与逻辑密钥配置的算法不一致或算法未注册
- **THEN** 系统 MUST 返回算法不支持或信封错误且 MUST NOT 尝试其它算法

### Requirement: 签名密钥配置与材料格式

系统 SHALL 通过 `identity-hub.crypto.signature.keys.<keyName>` 配置签名逻辑密钥，含 `algorithm`、可选 `active-key-id`、`required` 与各 keyId 的 `materials`：`public-key` MUST 为 X.509 SubjectPublicKeyInfo DER 的 Base64 文本且必填，`private-key` 为 PKCS#8 DER 的 Base64 文本且可选。同一版本同时提供公私钥时 MUST 校验二者可解析且相互匹配；RSA 密钥 MUST 不低于 2048 位，SM2 密钥 MUST 为 `sm2p256v1` 曲线；非法材料失败关闭。

#### Scenario: 合法密钥材料可用于签名验签

- **WHEN** 逻辑密钥配置有效算法与匹配的 PKCS#8 私钥和 SubjectPublicKeyInfo 公钥
- **THEN** 签名 MUST 使用 active 版本私钥并产出 `ihs1` 信封
- **AND** 验签 MUST 使用信封 keyId 对应公钥通过验签

#### Scenario: 公私钥不匹配或密钥非法被拒绝

- **WHEN** 某版本公私钥不属于同一密钥对、Base64/DER 非法、RSA 低于 2048 位或 SM2 曲线不是 `sm2p256v1`
- **THEN** 系统 MUST 返回密钥非法或配置错误且 MUST NOT 继续签名或验签
- **AND** `required=true` 时应用启动 MUST 失败

#### Scenario: 算法与密钥材料不匹配

- **WHEN** 逻辑密钥声明 `RSA_PSS_SHA256` 却配置 SM2 密钥，或声明 `SM2_SM3` 却配置 RSA 密钥
- **THEN** 系统 MUST 拒绝该密钥材料并失败关闭

### Requirement: 纯验签公钥与签名私钥职责

同一签名密钥配置 SHALL 同时支持签名用途与纯验签用途：`public-key` 每版本必填；`private-key` 仅本服务需要以该 keyName 签名时配置。未配置 `active-key-id` 或私钥的逻辑密钥 SHALL 可正常用于验签，但 MUST NOT 用于签名。签名要求 `active-key-id` 存在且对应版本具备合法私钥，否则 MUST 返回密钥不可用/非法错误。

#### Scenario: 仅配置公钥可验签

- **WHEN** 逻辑密钥只配置一个或多个版本的 `public-key` 且未配置 `active-key-id`
- **THEN** 应用 MUST 正常启动（`required=true` 且公钥合法时）
- **AND** 使用信封 keyId 对应公钥验签 MUST 正常通过
- **AND** 使用该逻辑密钥调用签名 MUST 返回密钥不可用错误

#### Scenario: 缺私钥的 active 版本拒绝签名

- **WHEN** 逻辑密钥配置了 `active-key-id` 但该版本缺少私钥或材料非法
- **THEN** 使用该逻辑密钥签名 MUST 失败关闭且 MUST NOT 回退其它版本

### Requirement: 启动校验与延迟失败关闭

标记 `required=true` 的逻辑密钥 MUST 在应用启动时校验全部已声明版本的材料：公钥可解析且符合算法要求，同时配置私钥时必须可解析且与公钥匹配；若配置 `active-key-id`，该版本 MUST 存在且具备合法私钥。任一条件不满足 MUST 拒绝启动。`required` 缺省为 `false`，其密钥 MAY 在未使用时缺失，首次用于签名或验签时 MUST 失败关闭。

#### Scenario: required 密钥缺失或非法阻断启动

- **WHEN** 应用启动时某个 `required=true` 的逻辑密钥缺少材料、公钥非法或 active 版本缺少私钥
- **THEN** 应用启动 MUST 失败并给出归一化配置错误

#### Scenario: 可选密钥未使用时可启动

- **WHEN** 某个 `required=false` 的逻辑密钥未配置材料且启动过程未使用该密钥
- **THEN** 应用 MUST 正常启动
- **AND** 首次使用该密钥签名或验签 MUST 返回密钥不可用错误

### Requirement: 签名密钥多版本轮转与隔离

同一签名逻辑密钥 SHALL 支持同时保留多个版本：签名只使用 active 版本私钥，验签 MUST 按信封 keyId 使用对应保留版本公钥，MUST NOT 在版本未知或已移除时回退 active 版本或其它版本。不同逻辑密钥 MUST 相互隔离；签名密钥配置 MUST 独立于加解密密钥配置与 OIDC/SAML 插件签名密钥管理，MUST NOT 混用。

#### Scenario: 切换 active 后新旧签名均可验签

- **WHEN** 新增新版本密钥并将 `active-key-id` 切换到新版本，同时保留旧版本公钥
- **THEN** 新签名 MUST 使用新版本 keyId
- **AND** 使用旧版本私钥签发的历史签名 MUST 仍可用保留的旧版本公钥验签

#### Scenario: 移除旧版本后旧签名失败关闭

- **WHEN** 删除某历史版本公钥后验签引用该 keyId 的签名
- **THEN** 系统 MUST 返回密钥不可用错误且 MUST NOT 回退到 active 版本或其它密钥

#### Scenario: 签名与加解密密钥及插件签名密钥隔离

- **WHEN** 系统配置对称、非对称或混合加密逻辑密钥，或 OIDC/SAML 插件签名密钥
- **THEN** 这些密钥 MUST NOT 被用作签名能力的签名或验签密钥
- **AND** 签名配置 MUST NOT 改变既有加解密密钥配置与行为

### Requirement: 内置签名算法与参数约定

系统 SHALL 内置两种非对称签名算法：`RSA_PSS_SHA256`（RSASSA-PSS，摘要与 MGF1 均为 SHA-256，固定 32 字节 salt，RSA 至少 2048 位）与 `SM2_SM3`（曲线 `sm2p256v1`，SM3 摘要，签名编码为 ASN.1 DER `(r, s)`，固定标准默认用户 ID `1234567812345678`）。两者 MUST 使用随机化签名，相同文本重复签名 MUST 产生不同签名值；非法或截断签名 MUST 验签失败且不抛出未归一化异常。

#### Scenario: 两种内置算法均可签名验签

- **WHEN** 逻辑密钥分别配置为 `RSA_PSS_SHA256` 与 `SM2_SM3` 并提供合法匹配密钥
- **THEN** 签名信封算法段分别为对应算法标识且验签通过
- **AND** 对签名值或原文做任意篡改后验签 MUST 失败

#### Scenario: 未知算法标识失败关闭

- **WHEN** 签名信封声明未注册算法标识
- **THEN** 系统 MUST 返回算法不支持错误且 MUST NOT 猜测或回退其它实现

### Requirement: 能力边界

本能力 SHALL 只提供自有系统调用的非对称文本签名/验签，MUST NOT 包含前端浏览器持私钥签名、对称/非对称/混合加解密、KEM、HTTP/MQ 签名原文规范化、时间戳/nonce 防重放、外部系统协议适配、密钥自动生成、KMS 或管理后台。后续外部协议互通与微服务接入 MUST 在调用方或独立适配层实现，且 MUST NOT 改变既有 `ihc1`、`iha1`、`ihh1` 信封语义与既有加解密行为。

#### Scenario: 不承诺加解密与外部协议能力

- **WHEN** 调用方查找签名服务
- **THEN** 该服务 MUST NOT 承诺加解密、KEM、防重放或外部标准签名格式互通能力

#### Scenario: 不改变既有信封语义

- **WHEN** 新增签名能力后继续使用既有对称、非对称与混合加解密服务
- **THEN** 既有 `ihc1`、`iha1`、`ihh1` 信封解析、密钥配置与加解密行为 MUST 保持不变

### Requirement: 敏感信息不得泄露与失败关闭

签名错误、异常消息、日志与接口响应 MUST NOT 包含私钥、待签原文或完整签名值；允许出现的元数据限于归一化错误码、逻辑密钥名、keyId 与算法标识。私钥 MUST 仅通过配置或环境变量注入，开发与生产配置 MUST NOT 内置默认签名私钥。任何密钥缺失、非法、签名损坏或验签失败 MUST 返回稳定归一化错误，MUST NOT 回退到通过或其它密钥。

#### Scenario: 异常与日志脱敏

- **WHEN** 因密钥缺失、密钥非法、签名损坏、信封非法或验签失败产生错误
- **THEN** 错误消息与日志 MUST NOT 出现私钥、待签原文或完整签名值

#### Scenario: 不内置默认签名私钥

- **WHEN** 检查仓库与生产配置中的签名密钥项
- **THEN** MUST NOT 包含可用于生产或开发默认注入的签名私钥材料
- **AND** starter 默认配置 MUST NOT 预置 `identity-hub.crypto.signature.keys.*` 条目
