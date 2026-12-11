# Proposal

## Why

`modularize-host-modules` 归档同步与后续 `sync-spec-module-names` 只覆盖了被点名修改的需求，主规格仍有两处模块指代未对齐现行结构：`authentication-plugin-spi` 中裸名 `identity-hub-notification`（notification 域已拆为 `-api`/`-impl`，无此单模块），`module-structure` 场景正文以简写 `admin-web` 指代现行模块 `identity-hub-admin-web`。趁 `separate-admin-portal-apps` 归档复查一并做一次纯名称同步，避免后续规格引用继续沿用错误模块名。

## What Changes

- 将 `authentication-plugin-spi`「认证插件复用通知能力不得直接依赖通知运行时或实现」需求中的通知域模块指代对齐现行名：禁止依赖精确为 `identity-hub-notification-api` 与 `identity-hub-notification-impl`，桥接允许依赖精确为 `identity-hub-notification-api`（含同需求另两处场景正文的同一指代）。
- 将 `module-structure`「宿主 impl 只准装配模块依赖」需求「仅 starter 的依赖树含全部 impl」场景正文的简写 `admin-web` 改为现行模块名 `identity-hub-admin-web`，与同场景首行表述一致。
- 无任何行为变化：需求语义、场景名称与判定标准保持不变，仅模块命名与职责归属的文字对齐现行结构。`module-structure` 与 `pojo-object-conventions` 中以禁止语境提及的旧名（`com.cu.sso`、`identity-hub-user-directory` 等）是规范本身的禁止对象，不在本次范围。

## Capabilities

### New Capabilities

- 无

### Modified Capabilities

- `authentication-plugin-spi`: 1 条需求的通知域模块指代同步为现行 `-api`/`-impl` 名
- `module-structure`: 1 条需求场景正文的模块简写同步为现行全称

## Impact

- 仅 `openspec/specs/authentication-plugin-spi/spec.md` 与 `openspec/specs/module-structure/spec.md` 两份主规格文本（经本变更 delta 在归档时同步），不涉及代码、API、数据库或运行时行为。
- 归档后主规格中作为现行模块指代的裸名 `identity-hub-notification` 应清零，`module-structure` 中的简写 `admin-web` 应清零。
