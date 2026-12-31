# Tasks

## 1. 公钥导出与密钥配置

- [x] 1.1 在 `identity-hub-crypto-api` 新增只读 active 公钥查询契约与视图模型（逻辑密钥名、active keyId、算法标识、X.509 SPKI DER Base64 公钥），在 `identity-hub-crypto-impl` 复用 `AsymmetricKeyRing` 实现并在自动配置注册；补测试覆盖合法导出、轮转后返回新 active、未配置/非法材料失败关闭且结果与异常不包含私钥。验证：`mvn -q -pl :identity-hub-crypto-impl -am test` 通过。
- [x] 1.2 在 `identity-hub-sso-impl` 新增公开公钥端点 `GET /api/open/v2.0/public/login/credential-key` 与响应 DTO，字段为 `keyName`、`keyId`、`algorithm`、`publicKey`，密钥不可用时返回归一化错误；补控制器测试覆盖成功响应字段、不返回私钥、缺失密钥错误。验证：`mvn -q -pl :identity-hub-sso-impl -am test` 通过。
- [x] 1.3 在 `application.yml` / `application-prod.yml` 增加逻辑密钥 `login-credential` 的 SM2 配置占位（基线 `required: false`、生产 `required: true`，私钥/公钥由环境变量注入且默认为空），新增本地 SM2 密钥生成脚本并更新 `docs/统一加密服务.md` 与 README/sample 配置说明。验证：基线配置可启动且无默认私钥入仓；生成脚本输出的 Base64 PKCS#8 私钥与 SPKI 公钥能被密钥环解析；检查 `git status` 无密钥文件或私钥变更。

## 2. 密码凭据加密与认证插件回调

- [x] 2.1 更新插件依赖边界规格与守卫：`module-structure` 与 `authentication-plugin-spi` 明确插件可依赖白名单无状态基础契约 api（当前仅 `identity-hub-crypto-api`，只允许 api、不得依赖 impl），禁止宿主业务域/实现/内核/应用端；starter 新增 ArchUnit 守卫锁定白名单并验证通过。
- [x] 2.2 清理密码专用耦合：移除 `authentication-plugin-core` 的密码凭据解密回调/结果模型与加密凭据工厂常量，移除 `identity-hub-authentication-impl` 适配器及新增依赖；`authentication-plugin-password` 增加 `identity-hub-crypto-api`（与 JSON 解析）依赖，由自动配置直接注入 `AsymmetricEncryptionService` 与 `ObjectMapper`。
- [x] 2.3 改造 `PasswordPlugin` 覆写统一凭据认证入口：只接受 `credential.type=password` 且 `values` 仅含 `encryptedCredential` 的凭据，直接调用 `AsymmetricEncryptionService.decryptText("login-credential", envelope)` 并解析载荷，校验 `traceId` 等于 `AuthTraceView.traceId`，再执行原有账号状态、凭据启用、口令校验、失败上报与过期判断；明文凭据、缺失/非法信封、解密/解析失败与 `traceId` 不匹配统一返回 `INVALID_CREDENTIAL` 且不查询账号。补单元测试覆盖上述场景，验证：`mvn -q -pl :authentication-plugin-password -am test` 通过。
- [x] 2.4 更新 `identity-hub-sso-impl` 与 starter 中依赖明文密码凭据或旧回调的测试夹具（如 `AuthenticateControllerUnifiedEndpointTest`、`AuthenticationCompletionServiceTest`、`PasswordEncryptedLoginFlowTest`），密码凭据使用加密信封、不再依赖插件核心专用工厂，并保留验证码凭据明文提交测试；验证统一 `authenticate` 端点无 password 宿主分支、验证码流程与完整装配登录流程不变。验证：相关单模块与 starter 测试通过。
- [x] 2.5 更新 `docs/登录流程完全指南.md`、`docs/统一加密服务.md`、`docs/开发与运维参考.md`、README 与 `conventions/共享内核规范.md` 中密码凭据请求示例、错误语义、`traceId` 绑定及插件基础契约白名单说明；核对文档请求体字段与实现 DTO、测试夹具一致。

## 3. 前端登录加密与脚本

- [x] 3.1 在 `frontend/package.json` 引入锁定版本的 SM2 JS 库，新增 `frontend/src/utils/loginCrypto.js` 实现 SPKI DER 公钥点提取、SM2 C1C3C2 加密、无填充 Base64URL 与 `iha1` 信封拼装，并在 `frontend/src/api/login.js` 增加公钥获取方法、`PasswordForm.vue` 在提交前获取公钥并加密 `{traceId, username, password}`；公钥获取或加密失败时阻断提交并提示，不降级明文。验证：`npm run build` 通过并更新 `host/identity-hub-sso-impl/src/main/resources/static/frontend/login` 产物。
- [x] 3.2 增加前后端 SM2 互通固定测试向量：验证 `loginCrypto` 生成的 C1C3C2 密文（含 `04` 前缀、无填充 Base64URL、正确信封头）可被后端 `AsymmetricEncryptionService.decryptText("login-credential", ...)` 解出原始 JSON；若前端库不互通则在不改后端契约前提下替换实现。验证：Node 向量校验脚本与对应 Java 解密测试通过。
- [x] 3.3 更新 `scripts/saml-application-live-e2e.ps1` 与 `relation/script/verify_roles.py`（以及相关 README/文档）为先获取公钥、再调用共享 SM2 辅助脚本构造加密凭据，移除明文密码登录提交；说明新增的前置工具依赖。验证：静态检查脚本不再提交明文密码；在可运行环境（sample 或本地服务）完成一次真实密码登录，且 Node/Java 互通向量校验通过。

## 4. 通用请求体解密注解

- [x] 4.1 在 `identity-hub-sso-impl` 的 `kernel/web` 新增 `@DecryptRequestBody(keyName = "...")` 注解与 `RequestBodyAdvice` 实现，仅对标注的 `@RequestBody` 方法在反序列化前读取请求体、校验并解密 `iha1` 信封、回写明文 JSON 供原 DTO 绑定；限制读取大小，明文/非法信封/密钥名不匹配/密钥不可用/篡改失败直接走统一错误响应且不调用控制器，禁止记录请求体与密钥细节；如需要则在 `GlobalExceptionHandler` 补充 `HttpMessageNotReadableException` 的统一 400 处理。补 MockMvc 测试覆盖标注端点成功、未标注端点行为不变、明文拒绝、密钥名不匹配、篡改失败、解密结果非 JSON 拒绝与控制器不被调用。验证：`mvn -q -pl :identity-hub-sso-impl -am test` 通过，且现有 SAML/OIDC/认证端点测试通过。
- [x] 4.2 在 `docs/统一加密服务.md`（或相关开发文档）补充通用 `@DecryptRequestBody` + `RequestBodyAdvice` 使用方式、明文拒绝与失败关闭语义、禁止标注标准协议端点的边界说明；确认 `AuthenticateController` 未标注该注解且验证码/标准协议请求不受影响。验证：文档与测试覆盖一致，检查相关源码无错误标注。

## 5. 集成验证与收尾

- [x] 5.1 在具备 MySQL/MySQL 测试环境的本地执行全量后端校验 `mvn -q verify`（含 Enforcer、ArchUnit、Checkstyle、注释校验）与前端 `npm run build`，修复所有失败并确认前端构建产物与源码同步。验证：两条命令均成功且无额外未提交生成物。
- [x] 5.2 运行 `openspec validate add-browser-public-key-encryption --strict`，确认变更规格与任务清单无校验错误；检查文档、脚本、前端构建产物与实现一致。验证：命令通过且 `git status` 仅包含本次预期文件。
- [x] 5.3 启动本地样例或完整装配服务执行端到端验证：未配置密钥时应用可启动但密码登录失败关闭；配置 SM2 密钥后合法加密凭据登录成功、明文凭据被拒、密钥轮转保留旧版本可解密旧密文、验证码登录保持原样；发现问题按仓库规则登记到 `docs/Bug修复跟踪.md`。验证：端到端结果与规格场景一致。

## Workflow follow-up

- 实现与评审完成后归档 OpenSpec 变更并同步主规格。
- 若实现/联调中发现非需求缺陷，按 `docs/Bug修复跟踪.md` 规则登记编号、根因与验证结果。
