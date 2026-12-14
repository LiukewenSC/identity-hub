# Spec Delta

## MODIFIED Requirements

### Requirement: SP 接入必须通过真实标准 SP 验证

系统 SHALL 在管理员已创建或由 sample 初始化数据提供与 `login-boot-sample` 的 Spring Security SAML SP 配置匹配（entityID 与 ACS）的应用实例时，能与该 SP 完成真实登录。SP 只通过配置接入，不修改其 Java 代码。SP 发起与 IdP 发起两种流程 MUST 都能完成，且 SP 的 `/api/me` MUST 返回登录用户。基础 `data.sql` MUST NOT 提供演示 SAML 应用；sample 初始化数据 MAY 提供匹配实例，且 MUST 只在显式启用 sample 环境时写入。

#### Scenario: SP 发起联调成功

- **WHEN** identity-hub 与示例 SP 均已启动且已登记匹配的应用实例，浏览器从示例 SP 的 SAML 入口发起登录并完成 identity-hub 登录
- **THEN** 示例 SP MUST 通过签名、Audience、Destination 与 `InResponseTo` 校验
- **AND** `/api/me` MUST 返回 `admin`

#### Scenario: IdP 发起联调成功

- **WHEN** identity-hub 已有登录会话，浏览器访问 IdP 发起入口
- **THEN** 示例 SP MUST 接受未请求响应并建立会话
- **AND** `/api/me` MUST 返回 `admin`

#### Scenario: 基础种子不含演示 SAML 应用

- **WHEN** 操作者只执行基础初始化
- **THEN** `application_plugin_instance` MUST NOT 包含与 `login-boot-sample` 匹配的演示 SAML 应用
- **AND** 管理员 MAY 通过管理端手工创建

#### Scenario: sample 种子提供匹配实例

- **WHEN** 操作者执行 sample 初始化
- **THEN** MUST 写入 entityID 与 ACS 均与 `login-boot-sample` 配置一致的 SAML 应用实例
- **AND** 应用准入 MUST 允许 sample 演示用户完成登录
