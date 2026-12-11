# Proposal

## Why

当前 24 个模块中，application 与 authentication 域困在 `sso-server` 内核里、notification 域三处分裂，`admin-web`/`portal-web` 仅声明依赖 `sso-server` 却靠传递依赖直接注入各域 Repository，模块边界形同虚设；同时主工程、插件、通知三类模块命名混杂、包名三套标准，插件还直连宿主 `user-directory` 无法独立搬出。工程尚未发布、无需保留兼容，现在是按“接口/实现物理分离 + 依赖准入强校验”一次性重整模块结构、命名与包名的窗口期。

## What Changes

- **BREAKING** 宿主五域（application、authentication、notification、user-directory、permission）拆为 api/impl 双模块（`identity-hub-<域>-api` / `identity-hub-<域>-impl`）：api 承载 Service 接口与 Command/Query/Bo/Errors 等中立契约且不依赖 Spring/MyBatis 实现，impl 承载 Default 服务、MyBatis Repository/Entity/Mapper 并通过 `AutoConfiguration.imports` 自注册；notification 域同时收敛现 `notification` runtime 模块与 sso-server 内的通知设置/发送服务三处代码。
- **BREAKING** `sso-server` 解散为内核 api/impl 对（`identity-hub-sso-api` / `identity-hub-sso-impl`，保留 login 编排、internalclient、web 基础设施与配置）与 `identity-hub-cache` 平台模块；`ApiResult` 与异常三件套下沉 `identity-hub-core`。`identity-hub-starter` 成为唯一可运行入口与唯一允许依赖宿主 `*-impl` 的装配模块。
- **BREAKING** 全部 Java 包名按新模块对齐：基础域由 `com.cu.sso` 改为 `com.cu.identityhub`，插件包统一为 `plugin.<种类>.*`，starter 移出组件扫描范围，全部模块改自注册装配。
- **BREAKING** 模块目录按家族分组（`host/`、`apps/`、`plugins/`），宿主模块 artifactId 统一 `identity-hub-` 前缀，插件保持 `<种类>-plugin-*` 名称以便整组搬出。
- 域 Service 承载业务规则（存在性、唯一性、不可变、系统应用保护、启停、设置项等），admin/portal 收缩为 HTTP 映射与插件 schema 校验的适配层；HTTP 路径、JSON 字段与行为语义保持不变。
- **BREAKING** 认证插件解耦宿主直连：`authentication-plugin-core` 新增宿主回调（本地账号查找、密码校验），password/email-code/sms-code 插件改走回调、只依赖 `*-plugin-core` 与 `identity-hub-core`；通知桥接模块解散并入内核 impl。内核 impl 对 application-plugin-oidc 配置解析器的依赖作为内部客户端装配例外保留。
- 依赖准入双层强校验：各消费模块 ArchUnit 禁止依赖 impl/internal/Repository/Mapper；根 pom 引入 Maven Enforcer bannedDependencies，除 starter 外任何模块声明宿主 `*-impl` 依赖即构建失败。

## Capabilities

### New Capabilities
- `module-structure`: 模块家族划分与命名、api/impl 物理分离、依赖方向与装配准入、包名对齐、目录组织等结构性契约

### Modified Capabilities
- `authentication-plugin-spi`: 凭据型插件改为通过 plugin-core 宿主回调获取本地账号并完成密码校验（不再直连用户目录契约）；验证码通知桥接由独立桥接模块改为宿主内核 impl 承担
- `user-directory`: 公共接口的消费方由“主模块与认证插件”收敛为宿主模块与宿主适配器，密码凭据接口的消费方同步收敛
- `pojo-object-conventions`: 宿主 Req/Resp 的归属模块由 `sso-server` 改述为宿主内核与应用端模块

## Impact

- 构建结构：根 pom 与三组聚合 pom、全部子模块 pom 的 parent 相对路径与依赖声明重写；reactor 由 24 个工程变为约 33 个。
- 代码迁移：`sso-server` 119 个文件按域拆分归位；admin-web 96 个文件、portal-web 8 个文件改注域 Service 接口并脱离对 sso-server 的整体依赖；`notification` runtime 与 sso 通知代码合并；user-directory、permission-system 拆 api/impl；插件模块改包名并切换账号/密码回调；桥接模块删除。
- 行为不变面：HTTP 路径、DTO 字段、错误码、数据库表结构与种子、插件 SPI 的协议语义、登录流程状态机均保持不变；仅插件→宿主的用户目录访问方式改变（对插件可见类型收敛为 plugin-core 回调类型）。
- 校验体系：新增根 pom Enforcer 规则与各 api/impl/消费模块的 ArchUnit 边界测试；`conventions/` 与 `AGENTS.md` 中涉及旧模块名/包名的表述同步更新。
- 风险面：全量包名与模块迁移是一次大爆炸式重构，需按平台 → 宿主域 → 内核 → 应用端 → 插件的顺序分步迁移并在每步跑全量 `mvn verify`；starter 组件扫描移除后，任何遗漏的自注册装配都会在启动期暴露。
