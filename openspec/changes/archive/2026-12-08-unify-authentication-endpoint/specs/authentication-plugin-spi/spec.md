# Spec Delta

## ADDED Requirements

### Requirement: 内联与验证码型认证必须共用统一凭据提交端点

系统 SHALL 提供统一端点 `POST /api/bff/v2.0/public/authenticate/{authenticationPluginInstanceId}/authenticate`，请求体包含 `traceId` 与带类型的 `credential`；`credential` 由 `type` 和 `values` 组成。宿主 MUST 通过 `CredentialAuthenticationPlugin` 契约调用插件，MUST NOT 在认证端点或完成编排中按 password/verification_code 分支。插件 MUST 解释 `type` 与 `values`、校验必填字段，并在非法时返回 `INVALID_CREDENTIAL`。验证码发送端点 MUST 保持独立。

#### Scenario: 密码凭据提交

- **WHEN** 请求携带 `credential.type=password` 及用户名、密码，且实例插件实现 `CredentialAuthenticationPlugin`
- **THEN** 宿主 MUST 把渠道无关凭据交给插件统一认证方法
- **AND** 插件 MUST 将凭据转换为密码校验输入并返回认证结果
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

### Requirement: 新增凭据型插件不得要求修改宿主认证流程

系统 SHALL 允许新增凭据型插件仅通过实现 `CredentialAuthenticationPlugin` 接入统一端点。宿主认证端点、完成编排、登录状态机与会话建立 MUST 不需要为该插件新增类型分支或重编译修改。

#### Scenario: 新增插件后统一端点仍可工作

- **WHEN** 新增一个实现 `CredentialAuthenticationPlugin` 的插件并注册到插件注册表
- **THEN** 统一凭据提交端点 MUST 能调用该插件
- **AND** 宿主 controller 与 completion service MUST NOT 需要新增该插件的专用分支

#### Scenario: 现有插件复用默认适配

- **WHEN** 密码插件实现 `InlineAuthenticationPlugin`，或邮箱/短信插件实现 `VerificationCodeAuthenticationPlugin`
- **THEN** 两者 MUST 通过接口默认方法获得统一凭据认证能力
- **AND** 现有插件业务校验代码 MUST NOT 需要重写

### Requirement: 旧凭据提交端点必须移除

系统 MUST NOT 继续暴露 `validate_password` 与 `validate_verification_code`，也 MUST NOT 保留其旧 DTO 或旧完成路径。客户端 MUST 使用统一 `authenticate` 端点；旧端点请求 MUST 不被接受。

#### Scenario: 旧端点不再可用

- **WHEN** 客户端调用 `validate_password` 或 `validate_verification_code`
- **THEN** 系统 MUST NOT 接受该认证请求
- **AND** 客户端 MUST 改用统一 `authenticate` 端点

#### Scenario: 统一端点保持可用

- **WHEN** 客户端按 `type + values` 提交凭据
- **THEN** 统一端点 MUST 正常完成认证或返回插件定义的错误
