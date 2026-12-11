# Tasks

## 1. 平台先行

- [x] 1.1 将 `identity-hub-core` 包名改为 `com.cu.identityhub.core.*`，迁入 `ApiResult` 与异常三件套（`BusinessException`/`CommonErrors`/`AuthorizationException`），全仓同步 import 与 ArchUnit 字符串；验证：`mvn -q verify` 通过且仓库无 `com.cu.sso` 残留（core 相关包）
- [x] 1.2 抽出 `identity-hub-cache` 模块（InMemory/Redis 实现、`PrefixedCache`/`CacheKeyFactory`/`CacheKeyHasher` 与装配配置），包名 `com.cu.identityhub.cache.*` 并注册 `Cache`/`CacheFactory` Bean；验证：`mvn -pl host/identity-hub-cache test` 通过，cache 既有单测（配置切换/前缀缓存/Redis 本地）全绿
- [x] 1.3 `test-support` 改名 `identity-hub-test-support` 并迁移包名，消费方同步；验证：全仓 `mvn -q verify` 通过

## 2. 目录与聚合骨架

- [x] 2.1 建 `host/`、`apps/`、`plugins/` 三组聚合 pom（parent 指向根 pom），根 pom 改为只聚合三组；验证：`mvn validate` 通过且 reactor 模块清单与迁移目标一致
- [x] 2.2 全部现存模块按新 artifactId 与家族目录归位（内容与包名暂不动），修正各模块 parent 相对路径与 surefire 工作目录假设；验证：`mvn -q verify` 通过

## 3. user-directory 拆分

- [x] 3.1 建 `identity-hub-user-directory-api`（现有公共接口与读模型平移至 `host.userdirectory` 包）与 `identity-hub-user-directory-impl`（`internal.*` 实现、持久化与自注册装配，`PasswordCredentialStore` 收进 impl）；验证：api 模块依赖纯度检查通过（无 Spring/MyBatis 实现依赖）
- [x] 3.2 全部消费方（sso-server 存量、permission、admin、三个认证插件）改依赖 api，删除对旧单模块的引用；验证：`mvn -q verify` 通过，user-directory 既有测试全绿

## 4. permission 拆分

- [x] 4.1 建 `identity-hub-permission-api/-impl`（六个 Service 接口与模型进 api，`internal.repository` 与实体/Mapper 进 impl 并自注册）；验证：`mvn -pl host/identity-hub-permission-api,host/identity-hub-permission-impl test` 通过
- [x] 4.2 admin 与 sso 存量改依赖 permission-api，admin 的 permission 集成测试改走接口（impl 仅 test 作用域或 mock 接口）；验证：`mvn -q verify` 通过且测试源码不再 import `internal.*`

## 5. application 域拆分

- [x] 5.1 建 `identity-hub-application-api`：`ApplicationInstanceManagementService`、`ApplicationInstanceQueryService` 接口，Bo、`SystemApplicationIds` 与 `ApplicationInstanceErrors` 归位；验证：管理面与门户的全部调用点在 api 接口上可编译
- [x] 5.2 建 `identity-hub-application-impl`：实例/PluginState 持久化、`RepositoryApplicationRegistry`、状态服务实现收进 `host.application.internal.*` 并自注册（含 MapperScan 与标识生成器配置）；验证：application 既有 Repository/Registry/State 测试在 impl 模块全绿
- [x] 5.3 规则下沉：admin 的 `ApplicationPluginInstanceAdminService` 改为“schema 校验 + 调管理服务”，portal 改调查询服务，sso 的 `InternalAppLoginClient` 与授权入口改调查询服务/`ApplicationRegistry`；验证：admin/portal/sso 相关测试全绿且 HTTP 行为断言不变

## 6. authentication 域拆分与插件回调

- [x] 6.1 在 `authentication-plugin-core` 的 host 包新增账号查找与口令校验回调类型（中立模型，不含密码材料）并补契约测试；验证：`mvn -pl plugins/authentication-plugin-core test` 通过且新类型不引用任何主模块类型
- [x] 6.2 建 `identity-hub-authentication-api`（管理/查询服务接口、Bo 与错误定义）与 `identity-hub-authentication-impl`（实例持久化、`ExternalIdentityResolver` 及新回调的宿主 adapter，adapter 经 user-directory-api 实现）；验证：`mvn -pl host/identity-hub-authentication-impl test` 通过，adapter 单测覆盖查找/校验/凭据不存在三分支
- [x] 6.3 sso 的登录编排与两个认证 Controller 改调 authentication 查询服务（Repository 直连消除）；验证：`mvn -q verify` 通过

## 7. notification 域合一

- [x] 7.1 建 `identity-hub-notification-api`：`NotificationInstanceManagementService`、`NotificationSettingService`、`NotificationService`、`NotificationInstanceResolver` 及 Bo/错误定义；验证：admin 三个旧 Repository/具体类的调用点全部可改注接口
- [x] 7.2 建 `identity-hub-notification-impl`：合并现 runtime 模块与 sso 的设置持久化、发送服务实现并自注册（含插件注册表 Bean）；验证：notification 相关测试（实例仓储、设置仓储、发送服务）在 impl 全绿
- [x] 7.3 删除旧 `notification` runtime 模块与 sso 内的 notification 包，admin 改为薄适配（schema 校验留 admin、规则与发送走域服务）；验证：`mvn -q verify` 通过

## 8. 内核拆分与应用端脱离

- [x] 8.1 建 `identity-hub-sso-api`：`LoginService` 及 login DTO/类型、`LoginSessionStore` 接口、`InternalAppLoginClient` 接口与会话值对象；验证：admin/portal 对 sso 的 import 只剩 api 类型
- [x] 8.2 建 `identity-hub-sso-impl`：按 design 决策 5 接收 login 编排、授权入口、认证轨迹/完成、internalclient 实现、web、配置与注册表装配，包名迁至 `com.cu.identityhub.kernel.*`，模块自注册（限定扫描本包）；验证：sso 既有 login/authentication/internalclient 测试在 impl 全绿
- [x] 8.3 admin/portal 删除对 sso-server 的依赖，改声明五域 api（按域）+ sso-api + plugin-cores + core；验证：两端依赖树（`mvn dependency:tree`）无任何 `*-impl` 与 sso-impl；两端测试全绿
- [x] 8.4 `identity-hub-starter` 改至 `apps/` 与 `com.cu.identityhub.starter` 包、移除组件扫描，声明全部 impl/插件实现/admin/portal 依赖并加入启动冒烟测试；验证：`mvn -pl apps/identity-hub-starter verify` 通过且上下文冒烟（含关键 Bean 存在性）全绿
- [x] 8.5 桥接解散：`AuthenticationNotificationBridge` 迁入 sso-impl（`kernel` 包），删除桥接模块与原 AutoConfiguration；验证：验证码通知发送的既有集成测试在内核模块全绿

## 9. 插件迁移

- [x] 9.1 三族插件包名统一迁移至 `com.cu.identityhub.plugin.<种类>.*`，`AutoConfiguration.imports` 与 ArchUnit 字符串同步；验证：`mvn -q verify` 通过且无旧包残留
- [x] 9.2 password/email-code/sms-code 改走 6.1 回调（构造与 AutoConfiguration 注入回调 Bean），删除对 user-directory 的依赖；验证：三插件测试全绿，`mvn dependency:tree` 显示三插件不含 user-directory 与任何宿主域 artifact
- [x] 9.3 全仓依赖图终检：插件家族脱离宿主域后单独构建通过（以 `plugins` 聚合为根 `mvn -f plugins/pom.xml verify`，排除 starter 依赖侧）；验证：该命令全绿

## 10. 守卫与文档收尾

- [x] 10.1 根 pom 引入 Enforcer bannedDependencies（禁 `identity-hub-*-impl`，仅 starter 在自身 pom 显式豁免并注释），各消费模块补齐 ArchUnit 禁依赖规则（禁 `internal`/Repository/Entity/Mapper 与 impl 包）；验证：故意给 admin 声明一个 impl compile 依赖时构建失败，撤除后全仓 `mvn -q verify` 通过
- [x] 10.2 同步 `conventions/` 与 `AGENTS.md` 的模块名、包名与模块边界表述（旧名 `sso-server`、`user-directory` 等单模块表述全部更新）；验证：文档中无旧模块名/包名残留（grep 核查）
- [x] 10.3 全量收口验证：`mvn -q verify` 全绿、三端依赖树复核（仅 starter 含 impl）、三端登录与管理面主路径人工冒烟留痕；验证：三项均有可复查的命令输出

## Workflow follow-up

- 实施完成后按项目流程归档本变更，并同步更新 `openspec/specs/`（module-structure 新规格与三份 delta）。
