# runtime-baseline Specification

## Purpose

定义 identity-hub 的构建与运行基线，确保项目持续使用团队统一的 Java、Spring Boot、Jackson 与测试平台版本，并在升级后保持既有 JSON 契约和认证流程行为不变。

## Requirements

### Requirement: 项目必须以 Java 21 为构建与运行基线

系统 SHALL 使用 JDK 21 编译、测试和运行，Maven 编译目标 MUST 为 Java 21。构建 MUST NOT 依赖仅 Java 17 可用的工具链假设；在 JDK 17 上构建应当明确失败，而不是静默产出低版本字节码。

#### Scenario: 在 JDK 21 上完成构建与测试

- **GIVEN** 构建环境安装 JDK 21 和 Maven 3.9+
- **WHEN** 在仓库根目录执行 `mvn clean verify`
- **THEN** 所有模块按 Java 21 目标编译成功，全部测试通过

#### Scenario: 低版本 JDK 无法静默构建

- **GIVEN** 构建环境只安装 JDK 17
- **WHEN** 执行 Maven 构建
- **THEN** 编译器因无法满足 Java 21 release 目标而失败，并给出明确错误

### Requirement: 运行时与测试依赖必须对齐 Spring Boot 4.1.2 基线

系统 SHALL 使用 Spring Boot 4.1.2 及其管理的 Spring Framework 7、Spring Security 7、Jackson 3、JUnit 6 和 Tomcat 11。运行时类路径 MUST 使用 Jackson 3 的 `tools.jackson` 实现，MUST NOT 继续携带 Jackson 2 的 `com.fasterxml.jackson.core:jackson-databind`。测试基础设施 MUST 使用 JUnit 6 兼容的 ArchUnit 6 集成。

#### Scenario: 依赖树使用 Jackson 3

- **GIVEN** 项目已完成依赖升级
- **WHEN** 检查各模块的运行时依赖树
- **THEN** 存在 `tools.jackson.core:jackson-databind`，且不存在 `com.fasterxml.jackson.core:jackson-databind`

#### Scenario: 测试平台与 ArchUnit 兼容

- **GIVEN** 项目使用 JUnit Jupiter 6
- **WHEN** 执行全部测试
- **THEN** ArchUnit 架构测试被测试平台发现并执行，不出现引擎或版本不兼容错误

### Requirement: 升级后既有 JSON 契约必须保持兼容

系统 SHALL 在迁移到 Jackson 3 后保持现有 REST 请求/响应结构、OIDC Discovery 的 snake_case 映射、OIDC Token 响应字段以及数据库中的业务 JSON 载荷格式不变。统一错误处理契约明确调整的认证失败响应除外：认证失败 MUST 使用标准 HTTP 401 与统一 `ApiResult`，认证成功的认证结果 MUST 只包含身份字段。OAuth2、OIDC、SAML 标准协议端点的成功与错误返回 MUST 保持升级前一致。升级 MUST NOT 导致协议端点字段缺失、字段改名、类型变化或敏感字段泄露。

#### Scenario: 登录相关接口的 JSON 结构不变

- **GIVEN** 客户端按升级前的请求/响应格式调用登录、认证源列表、结果获取等接口
- **WHEN** 服务端运行在升级后的基线上
- **THEN** 除认证失败的统一错误契约外，响应字段名称、类型和敏感字段裁剪行为 MUST 与升级前一致
- **AND** 认证失败 MUST 按统一错误契约返回 HTTP 401 与 `ApiResult`

#### Scenario: 协议端点保持原有返回

- **GIVEN** OAuth2、OIDC 或 SAML 客户端按协议标准调用 token、userinfo、authorize、metadata 或回调端点
- **WHEN** 请求成功或按协议失败
- **THEN** 响应结构、状态码与错误字段 MUST 保持升级前一致
- **AND** MUST NOT 被普通 API 的统一错误契约改写

#### Scenario: 既有持久化 JSON 仍可读取

- **GIVEN** 数据库中已存在升级前写入的认证源实例属性、应用实例属性和 sp_code 载荷
- **WHEN** 升级后的服务读取并继续处理这些业务记录
- **THEN** 反序列化成功，认证流程不因 JSON 格式变化而失败
- **AND** 登录态、认证轨迹与登录会话 MUST 从统一缓存读取，不再依赖旧数据库记录

#### Scenario: 流程状态不再从数据库读取

- **GIVEN** 升级前的数据库中仍残留旧登录态或登录会话记录
- **WHEN** 升级后的服务处理登录流程
- **THEN** 系统 MUST 只从统一缓存读取流程状态
- **AND** MUST NOT 把残留数据库记录当作有效登录态或会话

### Requirement: 认证主流程必须通过升级回归

系统 SHALL 在升级后保持密码登录、OIDC 跳转登录、认证轨迹回填、登录会话建立和结果获取流程可用。认证状态机的阶段语义 MUST 保持不变；流程状态的提交边界 MUST 由统一缓存定义的单键 CAS 语义决定；插件契约 MAY 随统一缓存调整，但插件 MUST 仍能在不依赖主模块的前提下构建和运行。

#### Scenario: 密码登录闭环

- **GIVEN** 使用预置的本地账号
- **WHEN** 完成密码认证、会话建立和结果获取
- **THEN** 登录成功，返回的协议结果与升级前一致

#### Scenario: OIDC 跳转登录闭环

- **GIVEN** 已配置可用的 OIDC 认证源实例
- **WHEN** 发起授权、完成回调、回填轨迹并获取登录结果
- **THEN** 登录成功，ID Token 校验与敏感材料保护行为保持有效

#### Scenario: 统一缓存后仍保持阶段语义

- **WHEN** 服务分别使用 memory 与 Redis provider 完成密码或 OIDC 登录
- **THEN** 登录阶段顺序、阶段判定和对外错误语义 MUST 与升级前一致
- **AND** 流程状态提交 MUST 使用单键 CAS
- **AND** MUST NOT 依赖数据库事务回滚恢复流程状态
