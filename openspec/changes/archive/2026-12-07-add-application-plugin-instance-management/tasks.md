# Tasks

## 1. 数据库与种子

- [x] 1.1 在 `sso-server/src/main/resources/db/schema.sql` 中删除 `application` 与 `oauth_application` 表，新增 `application_plugin_instance` 表和默认应用部分唯一索引；验证：用 SQLite 执行 `schema.sql` 后 `PRAGMA table_info` 显示新表字段，旧表不存在
- [x] 1.2 重写 `sso-server/src/main/resources/db/data.sql` 的应用种子：删除旧表插入，写入 `demo-app`、`demo-app-b` 和 OIDC 示例实例，attributes 中不再包含 `clientId`/`entityId`；验证：种子 SQL 可重复执行且不产生重复实例
- [x] 1.3 为应用实例种子增加 `seed_state` 的 `application-plugin-instances-v1` 守卫；验证：删除种子实例后重新执行 `data.sql`，实例不复活
- [x] 1.4 验证 OIDC 种子的实例键、密钥和回调地址与 `login-boot-sample` 实际配置一致，消除当前 `identity-hub-oidc-demo` 与 `client_50d901b5844247df` 的漂移；验证：sample 能完成 discovery、授权、token 与 userinfo 闭环
- [x] 1.5 重写 `ApplicationSeedTest`，断言新表种子数量、默认应用、实例键与幂等性；验证：`mvn -q -pl sso-server -am test -Dtest=ApplicationSeedTest` 通过

## 2. 核心 SPI 与宿主持久化

- [x] 2.1 将 `ApplicationInstanceView` 重命名为 `ApplicationPluginInstanceView`，增加 `applicationPluginInstanceKey`，并把 getter 改为 `getApplicationPluginInstanceId()` / `getApplicationPluginInstanceKey()`；验证：`application-plugin-core` 模块编译并运行契约测试
- [x] 2.2 调整 `ApplicationRegistry` 方法为 `findByApplicationPluginInstanceId`、`findByApplicationPluginIdAndKey` 和 `findDefault`，并更新 `ApplicationPlugin.resolveApplication` 默认实现；验证：`application-plugin-core` 单元测试通过
- [x] 2.3 新增宿主模型 `ApplicationPluginInstance` 和 `ApplicationPluginInstanceRepository` 接口；验证：模型字段覆盖 `application_plugin_instance` 表全部宿主字段
- [x] 2.4 实现 `JdbcApplicationPluginInstanceRepository` 的列表、按实例 ID 查询、按插件 + 实例键查询、默认应用查询、插入、更新、启停、默认切换和删除；验证：新增仓储测试覆盖启用过滤、同插件实例键唯一、默认唯一与硬删除
- [x] 2.5 改造 `JdbcApplicationRegistry` 为 `ApplicationPluginInstanceView` 的只读适配器，只返回启用实例；验证：`JdbcApplicationRegistryTest` 覆盖按实例 ID、插件 + 实例键和默认应用查询
- [x] 2.6 更新 `ApplicationSessionView`、`ApplicationSessionViewFactory` 和 `ApplicationAuthorizationService` 的类型与字段引用；验证：`sso-server` 编译通过且应用授权控制器测试通过

## 3. OAuth2 / OIDC 插件适配

- [x] 3.1 在 OAuth2 插件中把 `getApplicationKey()` 替换为 `getApplicationPluginInstanceKey()`，授权码签发继续使用实例键作为 client_id；验证：`OAuth2ApplicationPluginTest` 与端点测试通过
- [x] 3.2 在 OIDC 解析器与插件中同步替换实例键引用，保证 `aud` 与授权请求的 `client_id` 一致；验证：`OidcEndpointTest` 与 `OidcApplicationPluginTest` 通过
- [x] 3.3 将 `OAuth2TokenEndpointService` 的客户端解析改为 `findByApplicationPluginIdAndKey`；验证：token 端点测试覆盖合法凭据、错误 secret、跨客户端授权码和禁用实例
- [x] 3.4 更新 OAuth2/OIDC 测试中的 fake `ApplicationRegistry` 实现；验证：两个插件模块的测试全部通过
- [x] 3.5 确认 OAuth2/OIDC 的 `schema.json` 不新增 `clientId`/`entityId`，仍只声明 `clientSecret`、`redirectUris`、`scopes`；验证：schema 解析测试通过

## 4. 登录态与公开登录数据

- [x] 4.1 将 `login_state.application_id` 重命名为 `application_plugin_instance_id`，同步 `LoginState`、`JdbcLoginStateRepository` 与相关 SQL；验证：登录态仓储测试与登录流程测试通过
- [x] 4.2 将 `SpCodePayload.applicationId` 和 `LoginSteps.applicationId` 重命名为 `applicationPluginInstanceId`，更新 `LoginServiceImpl`、`ApplicationAuthorizationService` 与 `ApplicationSessionViewFactory`；验证：`sp_code` 往返和已有会话快速路径测试通过
- [x] 4.3 修改 `LoginDataController` / `LoginDataResponse`，不再返回默认应用的 `clientId`，改为返回默认应用名称（可附带实例标识）；验证：`LoginDataControllerTest` 断言响应不含 `clientId`
- [x] 4.4 从 `PasswordForm.vue`、`login.js`、`ValidatePasswordRequest`、`AuthenticateController` 和 `AuthRequest` 移除死掉的 `clientId` 参数；验证：密码登录与邮箱验证码登录前端/后端测试通过
- [x] 4.5 更新登录前端 `LoginPage.vue` 使用默认应用名称展示；验证：`npm run build` 成功且登录页无 `clientId` 依赖

## 5. 共享 schema 与配置校验

- [x] 5.1 将通用 schema 类型（`PluginConfigField`、`PluginConfigOption`、`PluginConfigSchema`、`PluginConfigSchemaDescriptor`、`PluginConfigSchemaParser`、`PluginConfigSchemaStatus`）移动到 `com.cu.sso.server.admin.pluginconfig`；验证：认证源 schema 测试全部通过
- [x] 5.2 从 `AuthenticationSourceAdminService` 抽取 `PluginConfigAttributesCodec`，提供创建构建、更新合并、可见字段、密钥状态和字段级错误；验证：认证源管理控制器测试全部通过且行为不变
- [x] 5.3 让 `AuthenticationSourceAdminService` 改用共享 codec，并保留原有错误码映射；验证：创建、更新、密钥保留/替换/清除测试通过
- [x] 5.4 新增 `ApplicationPluginConfigSchemaCatalog`，用应用插件注册表和共享 parser 加载 OAuth2/OIDC schema；验证：新增 schema catalog 测试断言两个插件状态为 OK
- [x] 5.5 确认 schema 缺失或非法时只标记不可用，不阻断应用启动或公开授权；验证：缺失/非法 schema 测试通过

## 6. 应用实例管理后端

- [x] 6.1 新增应用实例管理错误码：未找到、已存在、非法实例 ID、非法配置、实例停用；验证：错误码枚举编译且控制器测试断言对应 code
- [x] 6.2 新增管理 DTO：插件目录项、列表摘要、详情、创建请求、修改请求、启停请求、默认请求；验证：DTO 字段与设计文档一致且 JSON 序列化测试通过
- [x] 6.3 实现 `ApplicationPluginInstanceAdminService` 的插件目录、列表、详情、创建、修改、启停、默认切换和删除；验证：服务测试覆盖 schema 校验、密钥规则、实例身份/实例键不可变和唯一性
- [x] 6.4 实现 `ApplicationPluginInstanceAdminController`，暴露设计中的 8 个管理端点；验证：MockMvc 测试覆盖 200/400/401/503 与字段级错误
- [x] 6.5 实现默认应用事务：设置新默认前清除旧默认，停用实例拒绝设为默认，删除或停用默认后直接登录明确失败；验证：默认应用控制器测试覆盖切换、拒绝和删除
- [x] 6.6 增加应用管理架构测试，确保管理服务不依赖 OAuth2/OIDC 实现类型；验证：ArchUnit/反射测试通过

## 7. 管理前端

- [x] 7.1 将 `AdminApp.vue` 重构为令牌门禁 + 顶部 tab 的外壳，抽取现有认证源页面到 `AuthenticationSourceView.vue`；验证：认证源列表、创建、修改、启停、删除行为不变
- [x] 7.2 新增 `ApplicationPluginInstanceView.vue`，展示名称/实例 ID、插件、实例键、默认、状态和操作；验证：列表包含禁用实例且不显示配置值或密钥
- [x] 7.3 新增 `ApplicationPluginInstanceForm.vue`，宿主字段与 schema 字段分区，复用 `DynamicField.vue` 与密钥清除逻辑；验证：创建/修改 OAuth2 与 OIDC 实例时表单字段正确
- [x] 7.4 在 `api.js` 增加应用插件目录、列表、详情、创建、修改、启停、默认和删除请求；验证：前端构建成功且请求路径与管理 API 一致
- [x] 7.5 为默认应用操作增加确认提示：设置默认仅对启用实例可用，禁用/删除默认应用时提示直接登录会失败；验证：手动走查三种操作均出现正确提示

## 8. 文档与主 spec 清理

- [x] 8.1 更新 `docs/OIDC应用插件.md`、`docs/登录流程详解.md`、`docs/登录流程完全指南.md` 等仍引用 `application`、`application_key` 或 `oauth_application` 的内容；验证：`rg "application_key|oauth_application|application 表"` 不再命中过时说明
- [x] 8.2 将 `openspec/specs/application-plugin-instance/spec.md` 与 `openspec/specs/application-plugin-spi/spec.md` 的 Purpose 段落重写为正常 UTF-8 中文；验证：两份文件可正常阅读且不再出现双重编码乱码
- [x] 8.3 确认仓库内没有残留对 `ApplicationInstanceView`、`getApplicationKey()`、`findByPluginIdAndKey()` 的引用（测试与归档变更除外）；验证：全仓 `rg` 检查通过

## 9. 集成验证

- [x] 9.1 运行 `mvn test`，确保全部模块测试通过；验证：Maven 输出 BUILD SUCCESS
- [x] 9.2 运行 `npm run build`，确保登录页与管理页构建成功；验证：两个 Vite 构建产物更新且无编译错误
- [x] 9.3 删除 `./data/login-demo.db` 及 WAL/SHM 文件后启动服务，验证全新数据库能完成应用种子初始化；验证：管理列表出现 3 个种子应用且默认应用正确
- [x] 9.4 在管理页完成一次 OAuth2 实例创建、修改、禁用、启用、设为默认和删除；验证：公开授权面立即反映启停和默认变化
- [x] 9.5 完成 OAuth2 与 OIDC 的真实登录闭环（授权、token、userinfo），并验证禁用应用后授权与回调均被拒绝；验证：静态 SP 与 `login-boot-sample` 均可完成或明确失败

## Workflow follow-up

- 按项目评审要求归档本次 change。
- 归档后检查 `openspec/specs/application-plugin-instance/spec.md` 与 `application-plugin-spi/spec.md` 的最终内容，确认旧 requirement 已移除且新 requirement 已合并。
