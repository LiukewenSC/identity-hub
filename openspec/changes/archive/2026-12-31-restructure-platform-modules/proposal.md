# Proposal

## Why

当前基础能力同时存在两套组织范式：cache 与 mq 把契约放在 `identity-hub-core`、实现独立成模块；crypto 与 file 却按宿主域拆成 `-api` / `-impl`。由此产生身份混淆（crypto 既是“第九个宿主域”又是插件白名单基础契约）、依赖泄漏（消费方直接依赖 `identity-hub-cache` 中的 `PrefixedCache`）与边界不一致（core 里已有 `core.file` 纯工具，file 能力契约又在 `host.file`）。此外 `host/` 目录混放了平台实现、宿主业务域、内核与测试支持，无法从目录和 pom 看出真实的基础件边界。

本次按“每个有运行期实现的能力 = 一个零框架 `-api` 契约模块 + 一个仅由 starter 装配的 `-impl` 实现模块；`identity-hub-core` 只留无运行期实现的共享原语”的统一模型重组模块：基础能力独立为 `platform/` 家族，`host/` 只保留宿主业务域与内核。

## What Changes

- 新增顶层 `platform/` 家族（聚合模块 `identity-hub-platform`，其余家族聚合方式一致），包含：
  - `identity-hub-core`：只保留无运行期实现的共享原语与纯工具（异常、ID、JSON、Web 包装、纯资源/图片工具等），零框架依赖；
  - 四组基础能力 `-api` / `-impl` 成对模块：`identity-hub-cache-api` / `-cache-impl`、`identity-hub-mq-api` / `-mq-impl`、`identity-hub-crypto-api` / `-crypto-impl`、`identity-hub-file-api` / `-file-impl`。
- **BREAKING** 缓存与消息契约从 `identity-hub-core` 迁出到 `identity-hub-cache-api` 与 `identity-hub-mq-api`；`identity-hub-cache` 更名为 `identity-hub-cache-impl`；`PrefixedCache`、`CacheKeyFactory` 等命名空间绑定工具归入 `cache-api`，消费方不再依赖缓存实现模块。
- **BREAKING** `identity-hub-crypto-api/-impl` 与 `identity-hub-file-api/-impl` 从 `host/` 迁至 `platform/`，包根由 `com.cu.identityhub.host.crypto` / `com.cu.identityhub.host.file` 统一为 `com.cu.identityhub.crypto` / `com.cu.identityhub.file`（实现位于各自 `.internal` 子包）；不保留旧名别名或过渡模块。
- **BREAKING** `core.file` 纯工具不再与 file 能力重名，迁至 core 的中性纯工具包（不与 `file-api` 能力包重叠）。
- `host/` 只保留 application、authentication、notification、user-directory、permission、dictionary、audit 七个业务域与 sso 内核；`identity-hub-test-support` 移出 `host/`，作为独立测试基础设施模块（不进入 `platform/` 生产基础件家族）。
- 统一依赖准入：任何模块只能编译依赖所用到的平台 `*-api`（及 `identity-hub-core`），不得依赖平台 `*-impl`（仅 starter 例外）；插件依赖边界收窄为自身 `*-plugin-core`、`identity-hub-core` 与显式声明的平台 `*-api`（当前为 `cache-api`、密码插件的 `crypto-api`），不再依赖 `file-api` / `mq-api`；同步更新 Maven Enforcer、各模块 ArchUnit 边界测试与自注册装配。
- 同步更新 `module-structure` 与插件 SPI 规格的模块划分、包根与依赖方向要求；更新 README、开发与运维参考、共享内核规范及加密/文件相关文档中的模块坐标。

## Capabilities

### New Capabilities

（无新增能力：本次为模块结构与依赖边界重构，不新增产品行为。）

### Modified Capabilities

- `module-structure`: 模块家族由“host 内混放平台与宿主域”调整为独立 `platform/` 家族；平台能力统一 `-api` / `-impl` 双模块；core 收敛为无运行期实现的共享原语；更新包名归属、依赖方向、impl 准入与插件平台 api 白名单场景。
- `authentication-plugin-spi`: 缓存契约所在模块由 `identity-hub-core` 改为 `identity-hub-cache-api`；认证插件最小编译依赖允许自身插件契约、`identity-hub-core` 及显式声明的平台基础契约 api（如密码插件的 `identity-hub-crypto-api`）。
- `application-plugin-spi`: 缓存契约由独立平台契约模块 `identity-hub-cache-api` 承载；应用插件最小编译依赖允许自身插件契约、`identity-hub-core` 与经插件契约模块暴露的平台基础契约 api。

## Impact

- 模块与目录：新增 `platform/` 聚合及 `identity-hub-cache-api`、`identity-hub-mq-api`；`identity-hub-cache` 更名 `identity-hub-cache-impl`；crypto/file 的 api/impl 四个模块迁入 `platform/`；`identity-hub-test-support` 移出 `host/`；`host/pom.xml` 只登记宿主业务域与内核。
- Java 包与引用：`com.cu.identityhub.core.cache` / `core.mq` 迁至 `com.cu.identityhub.cache` / `com.cu.identityhub.mq` 契约包，对应实现位于 `.internal`；`host.crypto` / `host.file` 的契约与实现引用统一改包，涉及宿主域、内核、admin/portal、starter 与密码插件等大量源码与测试的 import 调整。
- 依赖与构建：所有消费方 pom 增加显式平台 api 依赖、移除实现依赖；starter 登记全部平台 impl；Enforcer 的 impl 禁令覆盖平台与宿主域全部 `-impl`；各模块 ArchUnit 边界测试改为按新包根与平台 api 白名单守卫。
- 文档与规范：`openspec/specs/module-structure`、插件 SPI 相关 spec、`conventions/共享内核规范.md`、`README.md`、`docs/开发与运维参考.md`、`docs/统一加密服务.md`、`docs/登录流程完全指南.md` 及模块 README 同步更新。
- 行为与线协议：不改变 HTTP 路径、JSON 字段、错误码、配置前缀、协议端点与登录流程语义；仅模块坐标、包名与编译依赖关系变化。
