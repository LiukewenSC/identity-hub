# Spec Delta

## MODIFIED Requirements

### Requirement: 认证源插件必须能在不依赖主模块的前提下构建

系统 SHALL 将认证源插件契约与缓存契约（共享 identity-hub-core）置于独立共享模块。插件模块 MUST NOT 依赖宿主域实现、宿主内核或应用端 artifact，MUST NOT 依赖用户目录等宿主业务域服务，MUST NOT 引用宿主的领域实体、仓储、服务、配置类或异常类型；插件实现 MAY 仅依赖白名单中的无状态基础契约 api（当前仅 `identity-hub-crypto-api`），且 MUST NOT 依赖对应 `-impl`。插件模块可以使用通用框架库完成装配、数据访问与协议交互，但 MUST NOT 借此承载宿主的登录流程编排。

#### Scenario: 插件模块声明最小依赖

- **WHEN** 检查任一认证源插件模块的构建依赖
- **THEN** 其编译期依赖 MUST 只包含认证契约模块、共享 identity-hub-core 模块、白名单基础契约 api（仅 `identity-hub-crypto-api`）、协议自身所需的库与通用框架库
- **AND** MUST NOT 出现宿主域实现、宿主内核、应用端、用户目录或其他宿主业务域 api/实现 artifact
- **AND** 插件源码 MUST NOT 引用宿主业务域或实现模块的任何类型

#### Scenario: 主模块内部类型变更不影响插件

- **WHEN** 主模块重命名或调整其内部领域实体、仓储或服务
- **THEN** 已存在的认证源插件 MUST 无需修改源码即可重新编译通过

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
