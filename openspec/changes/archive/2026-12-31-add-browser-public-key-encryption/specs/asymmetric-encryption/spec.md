# Spec Delta

## ADDED Requirements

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
