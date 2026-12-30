# Spec Delta

## MODIFIED Requirements

### Requirement: 配置化密钥环与版本轮转

系统 SHALL 通过 `identity-hub.crypto.keys.<keyName>` 为每个逻辑密钥配置算法、`active-key-id`、`required` 及各 keyId 对应的密钥材料；密钥材料 MUST 为 Base64 编码的字节值，解码后长度 MUST 等于该逻辑密钥所声明内置算法要求的密钥长度。同一逻辑密钥 MUST 支持同时保留多个版本：加密只使用 active 版本，解密可按信封 keyId 使用任一保留版本；移除某版本后引用该版本的密文 MUST 解密失败。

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

## ADDED Requirements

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
