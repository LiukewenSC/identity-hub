# Spec Delta

## ADDED Requirements

### Requirement: 主模块必须通过通用登出入口分发退出请求

系统 SHALL 提供 `GET/POST /application/{applicationPluginId}/logout` 作为应用协议的统一登出入口。主模块 MUST 按插件标识查找插件、由插件校验登出请求并返回处置结论，处置为终止时 MUST 由主模块终止当前登录会话并清理会话 Cookie。主模块 MUST NOT 解释 `id_token_hint`、`SAMLRequest` 等协议字段，MUST NOT 为任一已注册插件维护登出分支。

#### Scenario: OIDC 应用通过通用入口登出

- **WHEN** 浏览器访问 `/application/oidc/logout` 并携带 OIDC 登出参数与 IdP 会话 Cookie
- **THEN** 主模块 MUST 调用 OIDC 插件校验并取得处置结论
- **AND** 结论为终止时 MUST 删除当前登录会话并清理会话 Cookie

#### Scenario: SAML 应用通过同一入口登出

- **WHEN** SP 浏览器访问 `/application/saml/logout` 并携带 LogoutRequest
- **THEN** 主模块 MUST 调用 SAML 插件校验并取得处置结论
- **AND** MUST NOT 在主模块代码中出现 SAML 协议解析分支

#### Scenario: 未注册的应用插件

- **WHEN** 登出路径中的 `applicationPluginId` 在当前进程中没有对应插件
- **THEN** 系统 MUST 拒绝该请求
- **AND** MUST NOT 回退到其他应用插件
- **AND** MUST NOT 终止当前登录会话

#### Scenario: 插件不支持登出

- **WHEN** 目标插件未实现登出解析（使用契约默认实现）
- **THEN** 系统 MUST 以归一化协议错误拒绝该请求
- **AND** MUST NOT 终止当前登录会话

### Requirement: 登出处置必须以中立契约类型交付并由主模块执行

系统 SHALL 以契约模块定义的登出会话视图向插件传递处置所需事实：当前会话用户数字 ID（无会话时为空）、当前登录会话标识、当前 issuer、请求方法与用户是否已在主模块确认页明确确认。插件 MUST 以契约处置结论交付动作（立即终止或先确认）与可选的终止后回跳指令（CSRD）；会话终止、确认页呈现与回跳写出 MUST 由主模块执行，插件 MUST NOT 终止会话、写 Cookie 或接触 servlet 类型。

#### Scenario: 需要确认时由主模块呈现确认页

- **WHEN** 插件对本次登出返回先确认结论且用户尚未确认
- **THEN** 主模块 MUST 呈现确认页且 MUST NOT 先终止登录会话
- **AND** 用户确认后主模块 MUST 以已确认状态重新调用插件解析并按新结论执行

#### Scenario: 终止后回跳由主模块按指令写出

- **WHEN** 插件在处置结论中附带终止后回跳指令
- **THEN** 主模块 MUST 先终止登录会话并清理会话 Cookie
- **AND** MUST 按指令的 GET 或 POST 形式把浏览器送到指令目标，参数 MUST 原样带出（如 OIDC 的 `state`）

#### Scenario: 插件不承载会话终止

- **WHEN** 检查应用插件模块的登出解析实现
- **THEN** 其源码 MUST NOT 引用主模块会话存储、Cookie 管理或登录服务类型
- **AND** 处置结论 MUST 只表达结论与回跳指令，不含会话删除动作
