# Spec Delta

## MODIFIED Requirements

### Requirement: SAML 登出状态码必须反映会话归属判定

会话归属 MUST 以 LogoutRequest 的 SessionIndex 与当前会话标识比对为强绑定依据；SessionIndex 缺失时才以 NameID 比对兜底，且仅当该 NameID 格式可确定复算（persistent、emailAddress 或 unspecified 按配置属性源）、与当前用户一致、**且该兜底所依据的请求已经通过签名校验**时才视为归属一致。未通过签名校验的 LogoutRequest 无论 NameID 是否命中，MUST 先经用户确认（确认前不得终止）。归属一致或浏览器已无 IdP 会话时，LogoutResponse 状态 MUST 为 Success；会话存在但归属不一致或请求未验签时 MUST 先经用户确认，确认后终止当前会话且 LogoutResponse 状态 MUST 为 PartialLogout。

#### Scenario: SessionIndex 命中回 Success

- **WHEN** LogoutRequest 的 SessionIndex 等于当前会话标识
- **THEN** LogoutResponse MUST 为 Success 状态
- **AND** 系统 MUST 终止该 IdP 会话

#### Scenario: 无 SessionIndex 时按可复算 NameID 命中回 Success

- **WHEN** LogoutRequest 未带 SessionIndex、NameID 与当前用户按其格式确定计算的值一致，且该请求已通过签名校验
- **THEN** LogoutResponse MUST 为 Success 状态

#### Scenario: 未签名请求以可复算 NameID 命中也不得静默终止

- **WHEN** LogoutRequest 未通过签名校验、未带 SessionIndex，且 NameID 的确定计算值与当前用户一致
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后系统 MUST 终止当前会话并以 PartialLogout 状态回复 SP

#### Scenario: 归属不一致先确认后回 PartialLogout

- **WHEN** 当前 IdP 会话存在但 LogoutRequest 的 SessionIndex 与 NameID 均不匹配当前会话
- **THEN** 系统 MUST 先呈现确认页且 MUST NOT 立即终止会话
- **AND** 用户确认后 MUST 终止当前会话并以 PartialLogout 状态回复 SP

#### Scenario: 已无会话时重复登出回 Success

- **WHEN** 浏览器已无 IdP 会话且收到合法 LogoutRequest
- **THEN** 系统 MUST 以 Success 状态回复 SP
- **AND** MUST NOT 返回错误
