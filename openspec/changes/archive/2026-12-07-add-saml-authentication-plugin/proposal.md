# Proposal

## Why

系统目前只有 OIDC 跳转型认证源，无法对接只提供 SAML 2.0 的企业 IdP。现有 `RedirectAuthenticationPlugin`、GET/POST 通用回调入口、两阶段轨迹校验与 NameID 本地映射契约已经为 SAML 预留了接缝，现在需要一个独立插件把这条链路真正走通，并用 kw-idp-simple（端口 9010）完成真实联调验证。

## What Changes

- 新增 `authentication-plugin-saml` Maven 模块，基于 OpenSAML 5.2.3 实现 SP 侧 SAML 2.0 认证源插件。
- AuthnRequest 使用 HTTP-Redirect binding，`buildAuthUrl` 继续返回 String；SAMLResponse 使用 HTTP-POST binding，复用现有通用回调入口。
- 插件从认证源实例的 `auth_plugin_attributes` 解析全部 SAML 私有配置：IdP EntityID、IdP SSO URL、SP EntityID、ACS URL、IdP 签名证书、NameID 格式与展示名属性名。
- 新增插件私有表 `saml_auth_context`，保存 RelayState、AuthnRequest ID 与 traceId 的绑定，一次性消费并与宿主事务对齐。
- 回调阶段完成 SAMLResponse 解析、XML 安全防护、签名验证、Issuer/Audience/Recipient/InResponseTo/时间窗口校验、NameID 与展示名提取，再交给宿主的 `ExternalIdentityResolver` 映射本地账号。
- 新增 `saml_relay_state` 浏览器绑定 Cookie：前端在跳转 IdP 前从 `RelayState` 写入，回调由现有控制器统一清理；HTTPS 跨站场景使用 `SameSite=None; Secure`，本地 HTTP 使用 `SameSite=Lax`。
- 在 `sso-server/pom.xml` 增加插件依赖，使插件通过自动装配被发现；不修改登录状态机、会话建立或结果获取流程。
- 新增 kw-idp-simple 侧 SAML 应用与 identity-hub 侧认证源实例的本地联调脚本/种子步骤，并提供针对 9010 的真实端到端验证。
- 更新 README 与登录流程文档中的模块、依赖与 SAML 联调说明。

## Capabilities

### New Capabilities

- `saml-authentication-plugin`: 定义系统作为 SAML 2.0 SP 接入外部 IdP 时的授权发起、回调验证、协议上下文一次性消费、NameID 本地映射、错误处理与敏感材料保护行为。

### Modified Capabilities

<!-- 现有 authentication-plugin-spi、authentication-plugin-instance、local-user-field-mapping 与 oidc-authentication-plugin 的要求已覆盖 SAML 复用，本次不修改这些能力的要求。 -->

## Impact

- 新增模块：`authentication-plugin-saml`。
- 修改构建：父 `pom.xml` 增加模块与 OpenSAML 版本属性；`sso-server/pom.xml` 增加插件依赖；SAML 模块声明 Shibboleth Maven 仓库。
- 修改前端：`frontend/src/views/LoginPage.vue` 增加 SAML RelayState Cookie 写入，并重新构建 `sso-server/src/main/resources/static/frontend/login` 产物。
- 新增测试：插件单测、`sso-server` 集成测试（本地生成签名断言）、针对 kw-idp-simple 9010 的真实联调脚本/验收步骤。
- 本地数据：kw-idp-simple 新增 SAML 应用（SP EntityID `identity-hub-sp`，ACS 指向 identity-hub）；identity-hub 新增 `system_plugin_saml` 认证源实例。
- 不改变现有 OIDC、密码认证、认证轨迹、登录状态机、会话建立与结果获取接口。
