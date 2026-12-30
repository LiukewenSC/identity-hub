# Spec Delta

## MODIFIED Requirements

### Requirement: 落库加密与可替换加解密

`encrypted=true` 的定义，其字典值与默认值落库前 MUST 加密，读取时解密；默认实现 MUST 委托宿主统一加密服务，使用逻辑密钥 `dictionary` 与 `ihc1` 信封格式的 AES-256-GCM，加解密 MUST 经独立且可替换的实现完成。密钥缺失、非法、密文损坏或解密失败 MUST 报错且 MUST NOT 回退明文或返回密文；接口与页面 MUST 返回明文，不做掩码或字段级隐藏。

#### Scenario: 加密值落库为密文且读取为明文

- **WHEN** 对 `encrypted=true` 的 `TEXT` 定义保存合法明文并随后查询对象详情
- **THEN** 数据库值列 MUST 不是该明文
- **AND** 详情响应 `dicts` MUST 返回原明文

#### Scenario: 默认实现使用统一加密服务

- **WHEN** 宿主未声明自定义文本加解密实现且写入 `encrypted=true` 的字典值或默认值
- **THEN** 落库值 MUST 为以 `ihc1.` 开头、keyName 为 `dictionary` 的统一加密信封
- **AND** 读取 MUST 通过逻辑密钥 `dictionary` 的密钥环配置解密为原明文

#### Scenario: 替换加解密实现

- **WHEN** 宿主提供自定义文本加解密实现替换默认实现
- **THEN** 字典值与默认值的写入和读取 MUST 调用替换实现
- **AND** 字典校验、值存储策略与接口契约 MUST 无需修改

#### Scenario: 自定义策略接管时不接触加解密

- **WHEN** 某类型注册自定义值存储策略且该类型定义启用加密
- **THEN** 策略写入与读出的 MUST 仍是加密后的字符串
- **AND** 业务详情响应 MUST 返回解密后的明文

#### Scenario: 密钥缺失或解密失败不回退

- **WHEN** 使用加密定义时缺少 `dictionary` 密钥、密钥非法或读取到无法解密的密文
- **THEN** 操作 MUST 返回错误
- **AND** 响应 MUST NOT 返回密文或替代明文

#### Scenario: 字典密钥未配置时非加密定义仍可用

- **WHEN** `dictionary` 逻辑密钥未配置材料且本次操作只涉及 `encrypted=false` 的定义
- **THEN** 定义与字典值读写 MUST 正常成功且不触发密钥校验失败
