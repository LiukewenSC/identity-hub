# Design

## Context

参见 `proposal.md - Why`。当前约束：

- `sso-server` 有 162 个主类、14 个顶层包，功能分包与技术层分包混用。
- MyBatis-Plus 持久化迁移刚落地，Repository 接口、MyBatis 实现、Entity、Mapper 已集中在 `repository` 包，适合顺势归位到功能包。
- `IdentityHubServerApp` 在 `com.cu.sso.server` 根包，`@SpringBootApplication` 依赖该包作为组件扫描起点；`@MapperScan` 目前写死 `com.cu.sso.server.repository.mybatis.mapper`。
- 已有 ArchUnit 规则：`PersistenceBoundaryTest` 约束 Entity/Mapper 不泄漏，`UserDirectoryBoundaryTest` 约束跨模块内部包，插件模块各有不依赖 `sso-server` 的规则。
- 工程处于开发阶段、尚未发布，按 `AGENTS.md` 不保留兼容路径、废弃接口或双实现。
- 本次是纯结构重构，`.openspec.yaml` 设置 `skip_specs: true`，不创建 spec delta。

## Goals / Non-Goals

**Goals:**

- 顶层包按业务能力或基础设施划分，消除全局 `controller`、`service`、`model`、`repository` 杂物间。
- 每个业务功能拥有自己的 API、应用服务、领域模型和持久化适配器，改动尽量落在一个包内。
- 保持 REST 契约、错误码、JSON 载荷、数据库 schema、登录流程和部署方式不变。
- 用 ArchUnit 固化依赖方向，避免包结构在后续迭代中回退。

**Non-Goals:**

- 不拆 Maven 模块，不改变插件模块边界。
- 不修改业务行为、接口签名语义、事务边界或缓存 key。
- 不在本次拆分 `AppProperties`，不调整 `login-demo.*` 配置前缀。
- 不强行消除所有包级依赖环；`login` 与 `application` 的业务双向协作本次接受。
- 不重构 `admin` 的管理服务实现，只移动 `AdminTokenFilter` 并更新 import。

## Decisions

### D1: 功能优先的顶层分包

顶层包固定为 `login`、`authentication`、`application`、`notification`、`admin`、`cache`、`web`、`error`、`config`。不再保留全局 `controller`、`service`、`model`、`repository`、`store`、`resolver`、`filter`、`plugin`、`exception`。

**理由：** 代码定位从“这个类属于哪一层”变成“这个类服务于哪个能力”；登录、认证、应用授权、通知的改动可以落在一个功能包内。

**替代方案：**

- 继续按技术层分包：改动仍会散落在 6～8 个包，`model`/`repository` 会继续膨胀。否决。
- 只按功能分包、功能内不再分层：`login` 有 40+ 个类，单包难以导航。否决。

### D2: `admin` 保持独立交付层

`admin` 保留 `user`、`department`、`authentication`、`application`、`notification`、`pluginconfig` 子包，继续承载 `/api/admin/**` 的管理端 Controller、Service、DTO 和 schema。`AdminTokenFilter` 迁入 `admin/security`。

**理由：** 管理端有独立的安全边界（`X-Admin-Token`）和交付路径；现有 52 个 admin 类已经按子功能组织，整体搬进业务功能包收益有限、改动面更大。

**替代方案：**

- 把管理端点并进 `authentication/admin`、`application/admin`、`notification/admin`：概念更集中，但运行时代码包变大，管理端安全与路由边界分散。本次不采用。

**已知取舍：** `admin` 可能直接依赖业务功能的 Repository。第一版接受，后续如需要再通过功能内的管理服务或端口收紧。

### D3: 功能内固定分层

业务功能内部统一使用：

- `api`：Controller 与 HTTP 请求/响应 DTO。
- `service`：应用服务、流程编排、结果对象。
- `domain`：领域模型、值对象、读模型。
- `repository`：数据库持久化接口、MyBatis 实现、Entity、Mapper。
- `store`：缓存承载的短期权威状态。
- `config`：该功能的 Spring 装配。

依赖方向为 `api -> service -> domain/repository|store`。`domain` 不依赖 `api`/`service`；`api` 不直接依赖 MyBatis Entity/Mapper。

**理由：** 与现有 `admin` 的子包习惯一致，同时让 `login` 这类大功能保持可导航。

### D4: `store` 与 `repository` 保持分离

`Store` 是缓存中的短期权威状态（登录态、会话、认证轨迹、绑定），依赖 CAS/TTL；`Repository` 是数据库中的持久配置（插件实例、通知设置）。二者不合并、不互相替代。

**理由：** 失败语义不同。Store 丢失意味着流程中断或重新登录；Repository 丢失意味着配置丢失。混在一起会掩盖缓存与数据库的边界。

### D5: 每个功能自己的 `*PersistenceConfiguration` 与 `@MapperScan`

删除 `IdentityHubServerApp` 上的集中 `@MapperScan`，在每个功能的 `repository` 包内新增 `*PersistenceConfiguration`，只扫描本功能的 Mapper 包。参考 `user-directory` 的 `UserDirectoryPersistenceConfiguration`。

**理由：** 功能拥有自己的持久化装配，新增或删除功能时不需要改主类；避免 `bootstrap` 与所有功能耦合。

**替代方案：** 在主类维护多个 Mapper 包的 `@MapperScan` 数组。包路径集中但容易遗漏，且主类持续增长。否决。

### D6: `IdentityHubServerApp` 保留根包

启动类继续放在 `com.cu.sso.server`，不迁入任何子包。

**理由：** `@SpringBootApplication` 默认扫描启动类所在包及子包；保留根包可确保 `login`、`authentication` 等兄弟包都被扫描。

**替代方案：** 迁入 `bootstrap` 并显式设置 `scanBasePackages = "com.cu.sso.server"`。可行但增加配置噪音，本次不采用。

### D7: 拆分 `WebMvcConfig`

`WebMvcConfig` 拆为两部分：

- `login/config/LoginWebMvcConfig`：注册 `LoginStateResolver`。
- `web/config/WebMvcConfig`：静态资源映射与登录页/管理页/SP 回调页转发。

**理由：** 避免 `web` 基础设施包反向依赖 `login`。`login` 依赖 `web` 是允许的方向。

### D8: 登录结果对象归入 `login/service`

`FinishAuthResult`、`FetchResultResponse`、`LogoutResponse` 以及 `BeginAuthResult`、`ListAuthResult`、`LoginInitResult` 统一放 `login/service`，Controller 直接返回或包装为 `ApiResult`。

**理由：** 当前 `LoginService` 反向 import `controller.dto`，是明显的层间倒置。搬入同一功能后顺便消除该依赖。

### D9: 拆分认证轨迹错误

把 `LOGIN_TRACE_ID_EXPIRED`、`TRACE_NOT_MATCH_LOGIN_STATE`、`TRACE_ALREADY_CONSUMED` 从 `LoginErrors` 拆到 `authentication/error/AuthTraceErrors`。

**理由：** `AuthenticationCompletionService` 需要轨迹错误，但不应因此依赖 `login`。拆分后 `login -> authentication` 保持单向。

### D10: 删除无引用 DTO

删除 `FinishAuthRequest`、`TokenResponse`、`UndoRequest`。

**理由：** 当前只有定义、没有引用；搬迁前删除，避免把死代码带到新结构。

### D11: 用 ArchUnit 固化边界

新增或更新以下规则：

- `web`、`cache`、`error` 不得依赖任何业务功能包。
- 业务功能包不得依赖 `admin`。
- `api` 不得依赖 `repository.mybatis.entity` 与 `repository.mybatis.mapper`。
- `domain` 不得依赖 `api` 或 `service`。
- Entity/Mapper 只能出现在 `..repository.mybatis..`。
- `admin` 可以依赖业务功能，但业务功能不能反向依赖。

**理由：** 包名只提供导航，依赖方向必须由构建规则保证，否则后续迭代会重新长回技术层。

### D12: 接受 `login` 与 `application` 的双向依赖

本次保留 `ApplicationAuthorizationService` 在 `application`，它调用 `LoginService` 创建登录态；`LoginServiceImpl.fetchResult` 调用应用插件生成 CSRD。两者形成包级双向依赖。

**理由：** 这是同一个 SSO 用例的两端，强行引入端口会把一次结构搬迁扩大成行为重构。第一版接受，后续如需消环，把 `ApplicationAuthorizationService` 与 `ApplicationSessionViewFactory` 收到 `login/authorization`，让 `application` 只保留应用实例与注册表。

## Target Structure

```text
com.cu.sso.server
|
+-- IdentityHubServerApp.java
|
+-- login/
|   +-- api/
|   +-- service/
|   +-- domain/
|   +-- store/
|   +-- web/
|   +-- config/
|
+-- authentication/
|   +-- api/
|   +-- service/
|   +-- domain/
|   +-- repository/
|   +-- store/
|   +-- support/
|   +-- config/
|
+-- application/
|   +-- api/
|   +-- service/
|   +-- domain/
|   +-- repository/
|   +-- registry/
|   +-- web/
|   +-- config/
|
+-- notification/
|   +-- service/
|   +-- domain/
|   +-- repository/
|   +-- config/
|
+-- admin/
|   +-- user/
|   +-- department/
|   +-- authentication/
|   +-- application/
|   +-- notification/
|   +-- pluginconfig/
|   +-- security/
|
+-- cache/
+-- web/
+-- error/
+-- config/
```

## Risks / Trade-offs

- [`@MapperScan` 漏配导致启动失败] -> 每个功能自带 `*PersistenceConfiguration`，迁移后跑 Spring 上下文测试与仓储测试。
- [组件扫描范围变化导致 Bean 缺失] -> `IdentityHubServerApp` 保留根包，不设置额外扫描包。
- [测试包路径与 ArchUnit 规则字符串失效] -> 测试随主代码同步移动，更新 `PersistenceBoundaryTest` 并新增边界规则，最终跑 `mvn -q verify`。
- [大规模 Move Class 造成 `git blame` 噪音] -> 使用 IDE Move Class 保留重命名信息，按功能分阶段提交，每阶段可独立回滚。
- [`admin` 直接依赖业务 Repository] -> 第一版接受；后续通过功能内管理服务或端口收紧。
- [`AppProperties` 仍是跨功能配置袋] -> 本次保留在 `config`；后续再按功能拆分 `@ConfigurationProperties`。
- [`login` 与 `application` 包级环] -> 本次接受；后续在授权入口扩大或需要独立部署时再消环。
- [跨子包后 package-private 失效] -> 依赖 ArchUnit 而不是 Java 包访问控制来保证边界。

## Migration Plan

1. **基线**：运行 `mvn -q verify`；新增目标 ArchUnit 规则（允许当前结构暂时失败，或先以注释/TODO 记录）。
2. **login**：迁移登录 Controller、DTO、Service、Domain、Store、Resolver、错误；拆分 `WebMvcConfig`；删除死 DTO；更新测试。
3. **authentication**：迁移认证源 API、完成编排、轨迹、实例仓储、转换器、错误与装配；拆分 `AuthTraceErrors`；更新 `admin/authentication` import。
4. **application / notification**：迁移应用与通知的 model、repository、service、config；新增功能级 `*PersistenceConfiguration`；更新 `admin` import。
5. **web / error / config**：迁移 `ApiResult`、`GlobalExceptionHandler`、过滤器、Cookie、通用异常、`AppProperties`；更新所有 Controller 与测试。
6. **admin**：`AdminTokenFilter` 迁入 `admin/security`；更新剩余 import；保持子包结构不变。
7. **收尾**：删除空包，更新文档与 ArchUnit，运行 `mvn -q verify`。

回滚策略：每个阶段一个提交；若某阶段失败，只回滚该阶段提交，不影响已完成阶段。

## Open Questions

- `AppProperties` 何时按功能拆分？可等包结构稳定后单独做，不影响本次迁移。
- `admin` 直接依赖业务 Repository 何时收紧？可等 ArchUnit 基线建立后，通过功能内管理服务逐步替换。
- `login` 与 `application` 的包级环何时消除？取决于授权入口后续是否独立演进，本次不阻塞。
