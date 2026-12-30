## MODIFIED Requirements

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
