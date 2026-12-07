# Proposal

## Why

应用侧协议目前仍耦合在主模块：`ApplicationPlugin`、`OAuth2ApplicationPlugin`、OAuth2 参数解析、授权码/令牌服务、token 与 userinfo 端点分散在 `sso-server` 内，新增一种应用协议必须修改主模块。与此同时，roadmap 已要求完成 OIDC 应用插件，并用真实 SP 验证插件链路；OIDC 客户端不仅需要回跳，还需要 discovery、JWKS、`id_token`、token 与 userinfo，现有只负责 `generateCsrd` 的接口无法承载。

本次变更把应用侧协议按认证源插件已经验证过的边界抽离为独立模块，使主模块只保留登录编排、登录状态机和通用授权入口，并交付一个可被真实 OIDC SP 使用的 OIDC 应用插件。

## What Changes

- 新增 `application-plugin-core` 模块：应用插件 SPI、注册表、应用实例/登录会话视图、CSRD、宿主应用查询与用户声明查询接口、插件引导上下文、插件错误语义。
- 新增 `application-plugin-oauth2` 模块：承接现有 OAuth2 授权码、CSRD、token 交换与 userinfo 行为，并保留 `/oauth/authorize`、`/oauth/token`、`/oidc/userinfo` 兼容路径。
- 新增 `application-plugin-oidc` 模块：在 OAuth2 授权码能力之上提供 OIDC Provider 行为，包括 discovery、JWKS、`id_token`、`nonce` 校验链、token 与 userinfo。
- 主模块新增通用应用授权入口 `GET/POST /application/{applicationPluginId}/authorize`：负责解析插件、解析应用、创建登录态、处理 SSO 快速回跳，并调用插件生成 CSRD；主模块 MUST NOT 认识 `client_id`、`response_type`、`nonce` 等协议字段。
- 新增通用 `application` 注册表：以 `application_plugin_id`、`application_key` 与 `application_plugin_attributes` 表达应用实例，插件私有配置由插件解释；`oauth_application` 不再作为主模块读取的应用配置表。
- 主模块删除具体应用插件实现与 OAuth2 专属链路：`application/` 包、`SecuritySSOFilter`、`OAuthController`、`OAuthService(Impl)`、`OAuthApplication`、`OAuthCode` 及其仓储全部移出。
- 保留现有静态 SP 与 OAuth2 回调闭环；新增 OIDC 应用种子，并调整 `login-boot-sample` 的 issuer 与客户端配置，完成真实 OIDC 登录联调。
- 插件通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自注册，仅新增模块依赖即可获得对应应用协议能力。

## Capabilities

### New Capabilities

- `application-plugin-spi`: 定义应用插件与宿主之间的模块边界、插件发现与注册、通用授权入口、跨边界视图、CSRD、插件私有状态与错误语义。
- `application-plugin-instance`: 定义应用作为插件实例的注册、解析、默认应用与插件私有配置边界。
- `oauth2-application-plugin`: 定义 OAuth2 应用的授权码回跳、token 交换、userinfo 与兼容端点行为。
- `oidc-application-plugin`: 定义 OIDC 应用的 discovery、JWKS、授权码、`id_token`、token、userinfo 与真实 SP 联调行为。

### Modified Capabilities

<!-- 本次不修改现有认证源相关 spec；应用侧能力为新增 capability。 -->

## Impact

- 构建：父 `pom.xml` 新增 `application-plugin-core`、`application-plugin-oauth2`、`application-plugin-oidc` 三个模块；`sso-server` 改为依赖插件模块。
- 主模块：删除 `com.cu.sso.server.application`、`filter/SecuritySSOFilter`、`controller/OAuthController`、`service/OAuthService(Impl)`、OAuth 应用/授权码模型与仓储；`LoginServiceImpl` 改依赖 `ApplicationPluginRegistry` 与通用 `ApplicationRegistry`。
- 接口：新增 `/application/{applicationPluginId}/authorize`；OIDC 插件新增 discovery、JWKS、token、userinfo；旧 OAuth2 路径保留为兼容别名。
- 数据库：新增 `application` 表；应用插件各自初始化私有授权码/token 状态表；旧 `oauth_application` 数据不再读取，本地演示数据通过种子重建。
- 示例：修改 `C:\Users\kewen\Projects\kewen-framework\sample\login-boot-sample` 的 OIDC issuer/端点配置，并新增 identity-hub 侧 OIDC 应用种子。
- 测试与文档：新增应用插件边界测试、OIDC 协议测试、真实 sample 联调步骤；更新登录流程文档中仍指向主模块应用插件的描述。
