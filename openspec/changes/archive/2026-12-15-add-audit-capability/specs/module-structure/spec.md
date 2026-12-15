# Spec Delta

## MODIFIED Requirements

### Requirement: 宿主域必须以 api/impl 双模块物理分离

application、authentication、notification、user-directory、permission、audit 六个宿主域 SHALL 各拆为 `-api` 与 `-impl` 两个模块。api 模块 SHALL 只承载 Service 接口、`Command`/`Query`/`Bo`/`Errors` 等中立契约；impl 模块 SHALL 承载服务实现、Repository 实现、Entity 与 Mapper。api 模块 MUST NOT 依赖 Spring/MyBatis 等实现栈。

#### Scenario: 检查 api 模块的依赖纯度

- **WHEN** 检查任一宿主域 api 模块的构建依赖与源码
- **THEN** 其依赖 MUST NOT 包含 Spring 持久化/事务实现、MyBatis 或数据库驱动
- **AND** 源码 MUST NOT 出现 `*Entity`、`*Mapper` 或 MyBatis Repository 实现类型

#### Scenario: 持久化类型只在 impl 内

- **WHEN** 检查六个宿主域 impl 模块之外的源码
- **THEN** MUST NOT 出现任一域的 `*Entity` 或 `*Mapper` 类型引用

### Requirement: 业务规则由域服务承载且外部行为不变

各宿主域的业务规则（实例的存在性、唯一性、不可变、系统应用保护、启停与设置项，审计事件的记录与查询等）SHALL 由域 api 的 Service 承载并由 impl 实现；admin/portal SHALL 只保留 HTTP 映射与插件 schema 校验。收口 MUST 保持 HTTP 路径、JSON 字段、错误码与登录流程语义不变。

#### Scenario: 管理面行为收口前后一致

- **WHEN** 对同一应用实例执行创建、重复创建、停用系统应用等管理操作
- **THEN** 返回的状态码、错误码与响应字段 MUST 与收口前一致

#### Scenario: 规则拒绝在域边界发生

- **WHEN** 管理端提交违反唯一性或系统保护规则的请求
- **THEN** 拒绝 MUST 由域 Service 给出稳定错误语义
- **AND** admin 层 MUST NOT 复制一份等价的 Repository 直查校验
