# Spec Delta

## ADDED Requirements

### Requirement: 密码凭据必须使用公钥加密信封

密码插件 SHALL 只接受 `credential.type=password` 且 `values` 仅携带 `encryptedCredential` 字段的凭据；该字段 MUST 是 `iha1` 非对称密文信封，解密后的 UTF-8 JSON MUST 包含 `traceId`、`username`、`password`。解密 MUST 由密码插件直接通过白名单基础契约 `identity-hub-crypto-api` 的 `AsymmetricEncryptionService` 完成（逻辑密钥 `login-credential`），插件 MUST 自行解析载荷与校验字段，MUST NOT 依赖宿主加密实现或宿主业务域类型；明文凭据、缺失或非法信封 MUST 返回 `INVALID_CREDENTIAL` 且 MUST NOT 进入账号查找或口令校验。

#### Scenario: 合法加密凭据正常认证

- **WHEN** 密码凭据携带合法 `iha1` SM2 信封，插件通过统一非对称解密契约解密成功，且解密出的 `traceId` 与当前认证轨迹一致
- **THEN** 插件 MUST 使用解密出的 `username` 与 `password` 执行原有账号状态、凭据状态、口令校验与过期判断
- **AND** 成功后 MUST 按原语义返回认证结果并允许宿主回填轨迹

#### Scenario: 明文账密凭据被拒绝

- **WHEN** 请求以 `credential.type=password` 提交明文 `username`/`password` 字段、缺少 `encryptedCredential` 字段或直接提交明文 JSON
- **THEN** 插件 MUST 返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 调用用户目录查询或密码校验回调

#### Scenario: 密文解密失败或内容非法

- **WHEN** 信封格式非法、密钥不可用、解密失败、密文被篡改，或解密出的 JSON 缺少 `traceId`/`username`/`password` 字段
- **THEN** 插件 MUST 返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 调用账号查找或口令校验
- **AND** 响应与日志 MUST NOT 包含密文、解密得到的明文、口令、密钥材料或底层异常细节

#### Scenario: 密文绑定的 traceId 不匹配

- **WHEN** 解密出的 `traceId` 缺失或与当前 `AuthTraceView.traceId` 不一致
- **THEN** 插件 MUST 拒绝本次认证并返回 `INVALID_CREDENTIAL`
- **AND** MUST NOT 查询账号或校验口令

#### Scenario: 解密后的凭据不落持久状态

- **WHEN** 密码插件完成一次加密凭据解密与校验
- **THEN** 解密出的明文用户名、口令及中间密文 MUST NOT 写入认证轨迹、登录会话、审计详情、应用日志或响应
- **AND** 明文仅可用于本次认证校验
