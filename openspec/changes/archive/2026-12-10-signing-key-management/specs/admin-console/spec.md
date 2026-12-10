# Spec Delta

## ADDED Requirements

### Requirement: 设置分组必须提供密钥管理页面

管理端 SHALL 在“设置”分组提供“密钥管理”菜单与 `/settings/keys` 页面，用于管理 OIDC `id_token` 签名与 SAML IdP 断言签名两把全局密钥。页面 MUST 展示密钥状态、`keyId` 或证书指纹、算法、时间戳、公钥/证书和发布端点；MUST NOT 展示私钥、原始密钥集或实例级凭据。

#### Scenario: 打开密钥管理页面

- **WHEN** 管理员点击设置分组下的“密钥管理”
- **THEN** 内容区 MUST 显示全局签名密钥页面
- **AND** 设置分组与“密钥管理”菜单 MUST 高亮

#### Scenario: 展示两个插件的全局签名密钥

- **WHEN** 密钥管理页面加载成功
- **THEN** 页面 MUST 展示 OIDC `id_token` 签名与 SAML IdP 断言签名两个插件的签名密钥
- **AND** 每个插件 MUST 展示当前密钥列表及其状态

#### Scenario: 不展示私钥或实例凭据

- **WHEN** 管理员查看密钥详情或公钥/证书
- **THEN** 页面 MUST 只展示公钥/证书和元数据
- **AND** MUST NOT 展示私钥、原始密钥集、`clientSecret`、`smtpPassword` 或 `sendKey`

#### Scenario: 插件未加载时的空状态

- **WHEN** OIDC 或 SAML 插件未加载或未暴露签名密钥
- **THEN** 页面 MUST 显示对应签名密钥不可用或空状态
- **AND** MUST NOT 展示伪造的密钥数据

### Requirement: 密钥管理页面必须提供生命周期操作与安全确认

密钥管理页面 SHALL 提供轮转、激活、停用、销毁和紧急轮转操作，并按密钥状态启用或禁用对应按钮。破坏性操作 MUST 二次确认；销毁 MUST 要求输入 `keyId` 确认；紧急轮转 MUST 要求选择原因并提示已签发令牌可能验签失败。页面 MUST 明确说明停用不会追溯撤销已签发令牌。

#### Scenario: 轮转生成 NEXT

- **WHEN** 管理员点击某个插件的“轮转”
- **THEN** 页面 MUST 显示新生成的 `NEXT` 密钥
- **AND** 提示公钥已发布、尚未用于签名

#### Scenario: 激活 NEXT

- **WHEN** 管理员点击 `NEXT` 密钥的“激活”
- **THEN** 页面 MUST 二次确认并说明原 `ACTIVE` 将转为 `RETIRED`
- **AND** 成功后刷新密钥状态

#### Scenario: 停用密钥

- **WHEN** 管理员点击 `NEXT` 或 `RETIRED` 密钥的“停用”
- **THEN** 页面 MUST 二次确认并说明公钥将从发布端点移除
- **AND** MUST 提示已签发令牌在到期前仍可能被接受

#### Scenario: 拒绝停用唯一 ACTIVE

- **WHEN** 管理员尝试停用当前唯一 `ACTIVE` 密钥
- **THEN** 页面 MUST 禁用或拒绝该操作
- **AND** 提示先激活另一把密钥或使用紧急轮转

#### Scenario: 销毁密钥

- **WHEN** 管理员点击 `DISABLED` 密钥的“销毁”
- **THEN** 页面 MUST 要求输入 `keyId` 才能确认
- **AND** 说明私钥将被永久删除且不可恢复

#### Scenario: 紧急轮转

- **WHEN** 管理员点击“紧急轮转”
- **THEN** 页面 MUST 要求选择原因
- **AND** 警告旧公钥将立即从发布端点移除
- **AND** 警告旧密钥签发的令牌或断言可能立即验签失败

#### Scenario: 401 或 503 统一处理

- **WHEN** 密钥管理接口返回 401 或 503
- **THEN** 管理端壳层 MUST 按既有令牌门禁规则清除令牌或显示管理接口未启用提示
- **AND** 页面 MUST NOT 继续展示业务数据
