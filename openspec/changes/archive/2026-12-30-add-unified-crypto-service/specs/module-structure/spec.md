# Spec Delta

## MODIFIED Requirements

### Requirement: 宿主域必须以 api/impl 双模块物理分离

application、authentication、notification、user-directory、permission、dictionary、audit、file、crypto 九个宿主域 SHALL 各拆为 `-api` 与 `-impl` 两个模块。api 模块 SHALL 只承载 Service 接口、`Command`/`Query`/`Bo`/`Errors` 等中立契约；impl 模块 SHALL 承载服务实现、运行期装配，以及需要持久化时的 Repository 实现、Entity 与 Mapper。api 模块 MUST NOT 依赖 Spring/MyBatis 等实现栈。

#### Scenario: 检查 api 模块的依赖纯度

- **WHEN** 检查任一宿主域 api 模块的构建依赖与源码
- **THEN** 其依赖 MUST NOT 包含 Spring 持久化/事务实现、MyBatis 或数据库驱动
- **AND** 源码 MUST NOT 出现 `*Entity`、`*Mapper` 或 MyBatis Repository 实现类型

#### Scenario: 持久化类型只在 impl 内

- **WHEN** 检查九个宿主域 impl 模块之外的源码
- **THEN** MUST NOT 出现任一域的 `*Entity` 或 `*Mapper` 类型引用

#### Scenario: 数据字典域按契约被业务域依赖

- **WHEN** 检查 user-directory、permission 与 dictionary 域的依赖
- **THEN** user-directory 与 permission 的 impl MUST 只依赖 `identity-hub-dictionary-api`，MUST NOT 依赖其 impl
- **AND** dictionary impl MUST NOT 依赖 user-directory 或 permission 的 impl
- **AND** dictionary 域 MUST 具备 api 契约模块、impl 实现模块与自注册装配

#### Scenario: 统一加密域按契约被业务域依赖

- **WHEN** 检查 dictionary、sso 内核、starter 与 crypto 域的依赖与装配
- **THEN** dictionary impl 与 sso impl MUST 只依赖 `identity-hub-crypto-api`，MUST NOT 依赖 `identity-hub-crypto-impl`
- **AND** crypto impl MUST NOT 依赖任何业务域 impl 或插件实现
- **AND** crypto 域 MUST 具备 api 契约模块、impl 实现模块、自注册装配与 ArchUnit 边界测试
