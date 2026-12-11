# Spec Delta

## MODIFIED Requirements

### Requirement: 宿主 impl 只准装配模块依赖

除 `identity-hub-starter` 外，任何模块 MUST NOT 在编译期依赖宿主域 `-impl` 或 `identity-hub-sso-impl`。该准入 SHALL 由 Maven Enforcer 的 bannedDependencies 与各模块 ArchUnit 测试双层强制；违规 MUST 使 `mvn verify` 失败。测试作用域依赖 impl 不在此列，但测试依赖 MUST NOT 泄漏为 compile 依赖。

#### Scenario: 消费模块声明 impl 依赖被拦截

- **WHEN** 任一非 starter 模块在 pom 中声明宿主 `*-impl` 的 compile 依赖并构建
- **THEN** 构建 MUST 失败且失败原因指向被禁依赖

#### Scenario: 仅 starter 的依赖树含全部 impl

- **WHEN** 查看 `identity-hub-starter` 与 `identity-hub-admin-web` 的编译依赖树
- **THEN** starter 的依赖树 MUST 包含全部宿主域 impl 与插件实现
- **AND** `identity-hub-admin-web` 的编译依赖树 MUST NOT 包含任何宿主域 impl
