# Spec Delta

## MODIFIED Requirements

### Requirement: 内联与验证码型认证必须共用统一凭据提交端点

系统 SHALL 提供统一端点 `POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/authenticate`，请求体包含 `traceId` 与带类型的 `credential`；`credential` 由 `type` 和 `values` 组成。宿主 MUST 通过 `CredentialAuthenticationPlugin` 契约调用插件，MUST NOT 在认证端点或完成编排中按 password/verification_code 分支。插件 MUST 解释 `type` 与 `values`、校验必填字段，并在非法时返回 `INVALID_CREDENTIAL`。验证码发送端点 MUST 保持独立。

#### Scenario: 密码凭据提交

- **WHEN** 请求携带 `credential.type=password` 及加密凭据字段 `encryptedCredential`，且实例插件实现 `CredentialAuthenticationPlugin`
- **THEN** 宿主 MUST 把渠道无关凭据交给插件统一认证方法
- **AND** 插件 MUST 将加密凭据解密并转换为密码校验输入，返回认证结果
- **AND** 成功后宿主 MUST 回填认证轨迹

#### Scenario: 验证码凭据提交

- **WHEN** 请求携带 `credential.type=verification_code` 及目标地址、验证码，且实例插件实现 `CredentialAuthenticationPlugin`
- **THEN** 宿主 MUST 把渠道无关凭据交给插件统一认证方法
- **AND** 插件 MUST 将凭据转换为验证码校验输入并返回认证结果
- **AND** 成功后宿主 MUST 回填认证轨迹

#### Scenario: 插件拒绝非法凭据

- **WHEN** 插件收到类型不匹配、缺少凭据或缺少必填字段的 credential
- **THEN** 插件 MUST 返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 进入具体业务校验
- **AND** 宿主 MUST NOT 回填认证身份

#### Scenario: 插件不支持统一凭据提交

- **WHEN** 实例插件没有实现 `CredentialAuthenticationPlugin`
- **THEN** 系统 MUST 返回 `PLUGIN_TYPE_MISMATCH`
- **AND** MUST NOT 回退到其他插件

#### Scenario: 发送验证码仍为独立端点

- **WHEN** 验证码插件需要发送验证码
- **THEN** 客户端 MUST 调用独立的 `send_verification_code` 端点
- **AND** 该端点 MUST NOT 消费认证轨迹或建立登录会话
