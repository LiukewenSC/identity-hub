# Spec Delta

## MODIFIED Requirements

### Requirement: 模块按家族划分并统一命名

系统 SHALL 将模块划分为平台、宿主域、宿主内核、应用端与插件五类并按家族组织目录；宿主类模块 artifactId SHALL 统一使用 `identity-hub-` 前缀，插件模块 SHALL 保持 `<种类>-plugin-*` 命名。工程处于开发期，模块与 artifact 重命名 MUST NOT 保留旧名别名或过渡模块。

#### Scenario: 按清单核查模块家族与命名

- **WHEN** 按根聚合 pom 的模块清单逐项核查
- **THEN** 每个模块 MUST 可归入平台、宿主域、宿主内核、应用端或插件之一
- **AND** 宿主类模块 artifactId MUST 以 `identity-hub-` 开头，插件模块 MUST 以 `authentication-plugin-`、`application-plugin-` 或 `notification-plugin-` 开头

#### Scenario: 插件可按家族整组搬出

- **WHEN** 将插件家族目录移出本仓库作为独立反应堆构建
- **THEN** 插件模块 MUST 只依赖自身家族的 `*-plugin-core`、平台核心模块 `identity-hub-core` 与白名单基础契约 api（当前仅 `identity-hub-crypto-api`）
- **AND** MUST NOT 需要宿主域实现、宿主内核或应用端模块参与构建

## ADDED Requirements

### Requirement: 插件只能依赖白名单基础契约 api

系统 SHALL 将无状态、无框架依赖的基础服务契约列为插件可依赖白名单（当前仅 `identity-hub-crypto-api`）；插件只能依赖其 `-api` 模块，MUST NOT 依赖对应 `-impl`。宿主业务域 api/实现、用户目录、宿主内核、应用端与平台实现模块 MUST NOT 进入插件编译依赖。新增白名单 api 须经边界评审并同步更新规格、约定与守卫。

#### Scenario: 白名单基础契约 api 允许插件直接依赖

- **WHEN** 检查认证插件密码模块的构建依赖
- **THEN** 其 MAY 依赖 `identity-hub-crypto-api` 并使用其公开接口类型
- **AND** MUST NOT 依赖 `identity-hub-crypto-impl`

#### Scenario: 非白名单宿主模块依赖被拒绝

- **WHEN** 插件依赖 `identity-hub-dictionary-api`、`identity-hub-file-api`、`identity-hub-user-directory-api`、任一宿主域 `*-impl`、`identity-hub-sso-impl` 或 `identity-hub-cache`
- **THEN** 构建与 ArchUnit 守卫 MUST 拒绝该依赖

#### Scenario: 宿主业务能力仍经插件契约回调

- **WHEN** 插件需要宿主业务数据、口令校验、失败计数或外部主体解析
- **THEN** 插件 MUST 使用 `plugin-core` 定义的宿主回调或插件自有端口
- **AND** MUST NOT 借白名单基础契约直接调用宿主业务域服务
