# Spec Delta

## ADDED Requirements

### Requirement: 应用插件必须提供门户启动能力

系统 SHALL 在应用插件契约中定义门户启动目标解析能力：输入应用实例视图，输出可选的启动目标地址。默认实现 MUST 表示不支持启动。门户与宿主 MUST 只按插件标识分发并使用插件返回的目标，MUST NOT 解释实例键含义或解析插件私有配置来拼装启动地址。

#### Scenario: SAML 插件返回 IdP 发起目标

- **WHEN** 门户请求已启用 SAML 应用的启动目标
- **THEN** SAML 插件 MUST 返回指向通用 SAML 授权入口且携带该 SP entityID 的 IdP 发起地址
- **AND** 登录完成后 MUST 按既有 IdP 发起流程向登记 ACS 下发未请求响应

#### Scenario: OIDC 与 OAuth2 插件返回登记的登录入口

- **WHEN** 门户请求已登记合法 SP 登录入口的 OIDC 或 OAuth2 应用启动目标
- **THEN** 所属插件 MUST 返回该登记的登录入口地址原值
- **AND** 后续授权请求 MUST 由 SP 发起，插件与宿主 MUST NOT 代拟授权参数

#### Scenario: 未实现的插件默认不支持

- **WHEN** 应用插件未覆盖门户启动能力
- **THEN** 契约默认实现 MUST 表示不支持启动
- **AND** 门户 MUST NOT 为该应用跳转，且该插件的授权与登录完成 MUST 保持可用

#### Scenario: 启动配置不可用时归一化为不支持

- **WHEN** 插件的启动配置缺失或非法
- **THEN** 插件 MUST 表示不支持启动而非返回部分拼装的目标
- **AND** 错误与日志 MUST NOT 回显实例私有配置原文或任何密钥材料

#### Scenario: 宿主拒绝形状不安全的启动目标

- **WHEN** 插件返回含控制字符/反斜杠、非 http(s) 协议、缺少 host、含内嵌凭据或以 `//` 开头的目标
- **THEN** 宿主 MUST 拒绝该目标并按不支持启动处理，MUST NOT 将其下发为跳转地址

#### Scenario: 宿主不解释启动地址来源

- **WHEN** 检查宿主与门户的启动实现
- **THEN** 其源码 MUST NOT 出现按插件标识拼装启动地址的分支
- **AND** MUST NOT 解析 client_id、entityID、signInUrl 或等价插件私有字段
