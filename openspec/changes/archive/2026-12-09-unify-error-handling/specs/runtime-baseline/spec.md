# Spec Delta

## MODIFIED Requirements

### Requirement: 升级后既有 JSON 契约必须保持兼容

系统 SHALL 在迁移到 Jackson 3 后保持现有 REST 请求/响应结构、OIDC Discovery 的 snake_case 映射、OIDC Token 响应字段以及数据库中的业务 JSON 载荷格式不变。统一错误处理契约明确调整的认证失败响应除外：认证失败 MUST 使用标准 HTTP 401 与统一 `ApiResult`，认证成功的认证结果 MUST 只包含身份字段。OAuth2、OIDC、SAML 标准协议端点的成功与错误返回 MUST 保持升级前一致。升级 MUST NOT 导致协议端点字段缺失、字段改名、类型变化或敏感字段泄露。

#### Scenario: 登录相关接口的 JSON 结构不变

- **GIVEN** 客户端按升级前的请求/响应格式调用登录、认证源列表、结果获取等接口
- **WHEN** 服务端运行在升级后的基线上
- **THEN** 除认证失败的统一错误契约外，响应字段名称、类型和敏感字段裁剪行为 MUST 与升级前一致
- **AND** 认证失败 MUST 按统一错误契约返回 HTTP 401 与 `ApiResult`

#### Scenario: 协议端点保持原有返回

- **GIVEN** OAuth2、OIDC 或 SAML 客户端按协议标准调用 token、userinfo、authorize、metadata 或回调端点
- **WHEN** 请求成功或按协议失败
- **THEN** 响应结构、状态码与错误字段 MUST 保持升级前一致
- **AND** MUST NOT 被普通 API 的统一错误契约改写

#### Scenario: 既有持久化 JSON 仍可读取

- **GIVEN** 数据库中已存在升级前写入的认证源实例属性、应用实例属性和 sp_code 载荷
- **WHEN** 升级后的服务读取并继续处理这些业务记录
- **THEN** 反序列化成功，认证流程不因 JSON 格式变化而失败
- **AND** 登录态、认证轨迹与登录会话 MUST 从统一缓存读取，不再依赖旧数据库记录

#### Scenario: 流程状态不再从数据库读取

- **GIVEN** 升级前的数据库中仍残留旧登录态或登录会话记录
- **WHEN** 升级后的服务处理登录流程
- **THEN** 系统 MUST 只从统一缓存读取流程状态
- **AND** MUST NOT 把残留数据库记录当作有效登录态或会话
