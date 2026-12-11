# Spec Delta

## MODIFIED Requirements

### Requirement: 宿主响应类型归属与线格式不变

宿主 `*Req/*Resp` 类型 SHALL 由宿主内核与应用端（admin/portal）模块拥有并在服务边界完成与库读模型、业务对象的映射；收口过程 MUST 保持 HTTP 路径、JSON 字段名与类型不变，雪花 ID 的 `@JsonLongString` 字符串表示 MUST 随 Resp 字段保留。

#### Scenario: 用户详情线格式不变

- **WHEN** 客户端调用用户详情接口修改前后对比
- **THEN** 响应 JSON 的字段名、字符串型雪花 ID 与数字字段类型 MUST 与收口前一致

#### Scenario: 库读模型退回库内

- **WHEN** 检查宿主 Controller 的请求与返回签名
- **THEN** 签名中 MUST NOT 出现 `identity-hub-user-directory` 的 `UserDetail/UserPage` 或 `identity-hub-permission` 的 `*View` 类型，应出现宿主 Resp 类型
