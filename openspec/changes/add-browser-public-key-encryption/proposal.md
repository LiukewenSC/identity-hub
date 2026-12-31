# Proposal

## Why

账号密码登录目前由浏览器在请求体中以明文提交用户名和口令，仅依赖传输层 HTTPS 保护；在网关、TLS 终止点或请求体日志场景下仍可能暴露凭据。同时系统缺少一个可复用的“前端公钥加密、后端在 Controller 之前自动解密”的通用能力，后续其它自有 JSON API 需要保护敏感请求体时只能各自实现。

本次在复用统一非对称加密能力（`iha1` 信封与 SM2 算法）的前提下，为账号密码登录增加浏览器端公钥加密能力，并沉淀一套显式启用的注解式请求体解密基础设施；标准协议端点（SAML/OIDC 回调、token 等）保持原有报文格式与行为不变。

## What Changes

- **BREAKING** 账号密码登录改为凭据级公钥加密：浏览器获取服务端 SM2 公钥，将 `{traceId, username, password}` 整体加密为 `iha1.SM2.<keyName>.<keyId>.<base64url(payload)>` 信封，放入 `credential.type=password` 的加密凭据字段；密码插件只接受加密凭据，拒绝明文账密凭据，不做向后兼容。
- 新增只读 active 公钥导出能力与公开公钥端点，只返回逻辑密钥名、active keyId、算法标识与 X.509 SPKI DER 公钥，不暴露私钥；沿用既有非对称密钥配置前缀与多版本轮转，支持保留旧版本私钥解密历史密文。
- 密码认证插件直接依赖白名单基础契约 `identity-hub-crypto-api`，使用 `AsymmetricEncryptionService` 解密凭据信封并自行解析载荷；插件不依赖宿主加密实现或宿主业务域，不向 `authentication-plugin-core` 新增密码专用回调；解密后校验 `traceId` 与当前认证轨迹一致，再执行原有账号状态、口令校验、失败计数与过期判断；明文密文均不得进入日志、轨迹或会话。
- 将 `identity-hub-crypto-api` 明确为插件可依赖的白名单无状态基础契约 api（仅 api、不得依赖 impl）；更新 `module-structure` 与 `authentication-plugin-spi` 边界要求，插件依赖宿主业务域实现、非白名单业务域 api 或宿主内核仍被禁止，并由启动模块 ArchUnit 守卫覆盖。
- 新增通用注解 `@DecryptRequestBody` 与 `RequestBodyAdvice` 实现：仅对显式标注的自有 JSON `@RequestBody` 方法，在参数反序列化前把整请求体 `iha1` 信封解密为原始 JSON；明文请求、非法信封、密钥不匹配或解密失败时失败关闭，不回退明文解析；当前不标注 `authenticate` 端点，也不影响任何未标注端点与标准协议端点。
- 前端统一加密工具与登录页改造：提供 SM2 信封构造 helper（无填充 Base64URL、C1C3C2、C1 以 `04` 开头），密码表单获取公钥后加密提交；同步更新登录联调脚本、种子/测试夹具、文档与前端构建产物。
- 按仓库红线不提交任何默认非对称私钥；本地开发/示例环境通过脚本生成密钥写入被忽略的本地配置，生产通过环境变量注入，并保持 `required=true` 启动校验。

## Capabilities

### New Capabilities

- `encrypted-request-body`: 注解驱动的通用请求体解密能力：范围、信封约束、失败关闭、对标准协议端点的无影响边界。

### Modified Capabilities

- `asymmetric-encryption`: 增加逻辑密钥 active 公钥只读导出契约与导出边界（仅公钥与元数据，保持既有 `iha1` 加密/解密与版本轮转语义不变）。
- `password-authentication-plugin`: 密码凭据改为仅接受加密信封，插件通过 `identity-hub-crypto-api` 直接解密并校验 `traceId` 绑定，再执行既有校验。
- `authentication-plugin-spi`: 更新插件构建依赖边界（允许白名单基础契约 api `identity-hub-crypto-api`，禁止宿主业务域与实现）及统一凭据端点中密码凭据提交形态；宿主仍不得按凭据类型分支。
- `module-structure`: 增加插件可依赖白名单无状态基础契约 api 的边界与守卫要求，明确业务域能力仍走插件契约回调。

## Impact

- 模块：`identity-hub-crypto-api`、`identity-hub-crypto-impl`、`authentication-plugin-password`、`identity-hub-sso-impl`（含 `kernel/web` 与前端登录静态资源）；`authentication-plugin-core` 不新增密码专用模型/回调，`identity-hub-authentication-impl` 不新增适配器；starter 增加插件依赖边界 ArchUnit 守卫。
- HTTP：新增公开公钥端点；`POST /api/bff/v2.0/public/authenticate/{instanceId}/authenticate` 的 `credential.type=password` 凭据形态变更，其它凭据类型与标准协议端点不变；通用注解解密能力为后续自有 API 提供 opt-in 扩展点。
- 配置：新增 `identity-hub.crypto.asymmetric.keys.login-credential`（或设计确定的逻辑密钥名）SM2 密钥对配置；不新增默认私钥，更新本地密钥生成/文档与启动校验说明。
- 前端/脚本/测试：登录页新增 SM2 依赖与信封构造逻辑；密码登录相关 E2E 脚本、集成测试、单元测试、注释与前端构建产物同步更新；新增通用注解解密的 MockMvc 测试。
- 安全：公钥可公开但需通过 HTTPS 下发；不改变标准协议端点；防重放由密文内 `traceId` 绑定与既有一次性轨迹校验承担。
