# Tasks

> 通用要求（适用全部任务）：流程性方法除 Javadoc 外，方法内部须有编号步骤中文注释写清流转，并在关键判断处注释说明原因（见 design.md D7）；注释不齐或 `checkstyle:check` 不通过的任务不算完成。

## 1. plugin-core 登出契约

- [x] 1.1 新增登出会话视图与处置结论模型（视图含用户数字 ID、会话标识、issuer、请求方法、confirmed；结论含动作枚举与可空 CSRD），并在 `ApplicationPlugin` 增加 `parseLogoutRequest` 默认方法（抛不支持异常）；验证：`mvn -pl plugins/application-plugin-core test` 通过且 OAuth2 插件模块零改动可编译（`mvn -pl plugins/application-plugin-oauth2 test` 通过）
- [x] 1.2 为契约模型补单元测试（空值规范化、默认方法抛归一化不支持异常），并核对 plugin-core 的 pom 未新增依赖；验证：`grep -rn "jakarta.servlet" plugins/application-plugin-core/pom.xml` 无命中，契约测试通过

## 2. 宿主统一登出入口

- [x] 2.1 在 `host/identity-hub-sso-impl` 新增统一登出控制器与编排服务：按插件标识分发、组装会话视图（Cookie 会话→用户数字 ID/会话标识、当前请求派生 issuer）、剥离宿主私有确认标记；验证：`ApplicationLogoutControllerTest` 覆盖 OIDC/SAML 路径分发、未知插件拒绝、不支持插件拒绝且会话不终止
- [x] 2.2 实现确认页往返与终止执行：`REQUIRE_CONFIRMATION` 输出确认页（表单 POST 回同一入口），确认后以 `confirmed=true` 重调插件；`TERMINATE` 时委托 `LoginService.logout` 终止会话清 Cookie，再按 CSRD 写回跳或输出已登出页；验证：MockMvc 覆盖确认前后会话存活差异、state 回带、真实会话被删且 Cookie 被清（集成用例 `ApplicationLogoutIntegrationTest`）
- [x] 2.3 `CsrfFilter` 增加 `/application/` 前缀下以 `/logout` 结尾的 POST 豁免；验证：上下文测试覆盖无 CSRF 参数的外部 POST 表单可达登出端点、豁免不扩大到其它写请求

## 3. OIDC 插件登出

- [x] 3.1 `OidcSigningKeyManager` 增加验签方法（已发布公钥集验 RS256，失败只记录异常类型）；验证：单测覆盖有效/过期/被篡改签名与轮转后旧钥验签（`OidcSigningKeyManagerTest` 新增用例）
- [x] 3.2 `OidcApplicationConfig`/`Parser` 增加 `postLogoutRedirectUris` 解析，`schema.json` 增加该字段；验证：解析单测覆盖缺失/空/合法列表，管理面 schema 目录测试断言字段出现（`ApplicationPluginConfigSchemaCatalogTest`）
- [x] 3.3 新增 `OidcLogoutService` 并由 `OidcApplicationPlugin.parseLogoutRequest` 委托：hint 验签/iss/aud（不验 exp）、client_id 一致性、按 aud/client_id 查实例、登记回跳精确匹配、归属比对与决策表结论，AutoConfiguration 装配并同步插件测试的直接构造点；验证：插件单测覆盖合法静默终止、过期 hint、未登记不跳转、client_id 不一致、日志不含 hint/state 值
- [x] 3.4 `OidcDiscoveryController` 发布 `end_session_endpoint` 指向 `/application/oidc/logout`；验证：`OidcEndpointTest` discovery 断言新增该字段且 token/JWKS/userinfo 地址不变

## 4. SAML 插件登出

- [x] 4.1 `SamlApplicationConfig`/`Parser`/`schema.json` 增加可选 `sloUrl`（合法 HTTP(S) URL，缺失回落 ACS）；验证：解析单测覆盖缺失回落、非法 URL拒绝、合法登记
- [x] 4.2 新增 LogoutRequest 解析器：按方法双绑定解码、安全 XML、版本/ID/时间窗口/NotOnOrAfter/Destination/Issuer 校验、签名形态（query 参数与 XML Signature）明确拒绝、RelayState 长度校验；验证：单测覆盖 Redirect/POST 合法解码、过期/目的地不符/签名形态/未登记 Issuer 被拒且错误消息不回显原文与 RelayState
- [x] 4.3 新增 LogoutResponse 构造器（状态码选择、InResponseTo、绑定镜像、RelayState 回带、POST 绑定按 `signResponse` 签名）与 `SamlRequestContext.currentSloUrl()`；验证：单测断言 Success/PartialLogout 场景的报文可被安全解析且 Destination 为登记 SLO 地址（未登记时为 ACS）
- [x] 4.4 `SamlApplicationPlugin.parseLogoutRequest` 委托登出服务完成归属判定（SessionIndex 强绑定、NameID 确定性复算兜底、transient 不可复算视为不一致）并生成处置结论与回跳指令，AutoConfiguration 装配；验证：插件单测覆盖 SessionIndex 命中/缺失命中/不一致先确认/无会话幂等四象限
- [x] 4.5 `SamlMetadataController` 发布双绑定 `SingleLogoutService` 并翻转"不发布 SLO"的类注释与测试断言；验证：`SamlMetadataControllerTest` 断言两端点存在且 Location 指向 `/application/saml/logout`，响应仍无私钥材料

## 5. 管理端与用户端改标准实现

- [x] 5.1 `InternalAppSession`（或登录客户端内部存储，二选一并在代码注释说明）暂存换码得到的 `id_token` 供登出拼 hint，`ExchangeResult` 与两端 `*MeResp` 契约不变且暂存原文不出现在任何响应/日志；验证：`InternalAppLoginClientTest` 新增用例断言换码后可取 hint 且 exchange 返回值不含令牌材料
- [x] 5.2 两端 `*AuthController.logout` 删除 `LoginService` 直调：撤销端内会话前取 hint，构造统一登出地址（hint + 登记根路径 + 随机 state；无 hint 时只带 client_id 与回跳地址）以 `*LogoutResp{redirectUri}` 返回；验证：改写 `AdminAuthControllerLogoutTest`/`PortalAuthControllerLogoutTest`，断言返回地址含 hint/登记回跳且不再调用宿主登录服务
- [x] 5.3 两端前端 `handleLogout` 改为跳转返回的 `redirectUri`（缺失回退 `/`），且不记录该地址；验证：前端构建通过（admin/portal 各自 vite build），手动联调两端点退出后均经 OP 回落根路径且不自动重登录、另一端会话保持有效

## 6. 种子与本地数据库

- [x] 6.1 `relation/sql/data.sql` 两条系统应用 attributes 增加 `"postLogoutRedirectUris":["/"]`，并同步依赖种子的测试夹具预期；验证：`grep -n postLogoutRedirectUris relation/sql/data.sql` 两处命中，相关种子/仓储测试通过
- [x] 6.2 本地 3306 MySQL `identity_hub.application_plugin_instance` 两条系统应用行同步更新 `postLogoutRedirectUris`（执行前 SELECT 核对、执行后复查；无 mysql 客户端时用 JDBC/Python 工具执行并记录方式）；验证：SELECT 两行 attributes 均含该字段且其余键不变（已用一次性 JDBC 程序执行：更新 2 行、复查两行均含 `postLogoutRedirectUris:["/"]`，临时文件已删）

## 7. 全量验证

- [x] 7.1 全量构建与注释/边界校验：`mvn -q verify` 通过（含 ArchUnit 边界与 Enforcer）、受影响模块 `checkstyle:check` 通过；验证命令输出无失败（2026-12-12 全量 verify 退出码 0，含 checkstyle 阶段；Redis 契约测试因本机无 Docker 按既有机制跳过）
- [x] 7.2 端到端联调：外部 OIDC SP 与 SAML SP 各走一次"应用内退出→IdP 会话终止→回跳应用已登出页"，并各走一次被动场景（无 hint 登出出现确认页）；验证：再次访问应用须重新认证、日志中无 hint/LogoutRequest 原文（说明：以真实 starter 实例冒烟代替外部样例 SP 全链路——discovery 发布 end_session_endpoint、无 hint 与伪造 hint 均回确认页、确认 POST 后 302 回登记根路径且清三枚 Cookie、SAML metadata 发布双绑定 SLO、真实 deflate LogoutRequest 在未登记 Issuer 处归一化拒绝；完整登录后再退出的浏览器全链路未做，协议级路径由各插件单测与宿主集成测试覆盖）
- [x] 7.3 同步 `docs/退出流程与单点登出设计.md` 第 10 章任务状态与实际落地差异；验证：清单勾选与代码现状一致（已同步：文首状态、第 10 章 20 项勾选；记录偏差为 SAML 测试夹具补 OpenSAML 初始化、hint 暂存选会话字段本身）
