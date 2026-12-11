# Proposal

## Why

`modularize-host-modules` 归档同步时只应用了 delta 覆盖的需求条目，主规格中未被覆盖的需求仍以旧单模块名 `user-directory` 指代已拆分为 `-api`/`-impl` 的模块（共 10 处），与现行模块结构不一致、归属不清。趁归档刚完成立刻做一次纯名称同步，避免后续规格引用继续沿用错误模块名。

## What Changes

- 将 `user-directory` 规格中 4 条未同步需求的模块指代改为现行模块名：数据访问与业务校验职责归 `identity-hub-user-directory-impl`，公共接口归 `identity-hub-user-directory-api`；同时修正已同步条目中拆分前的中间名 `identity-hub-user-directory` 为精确的 api/impl 表述。
- 将 `organization-management` 规格中 1 条需求的模块指代同步为 `identity-hub-user-directory-impl`。
- 无任何行为变化：需求语义、场景与判定标准保持不变，仅模块命名与职责归属的文字对齐现行结构。

## Capabilities

### New Capabilities
- 无

### Modified Capabilities
- `user-directory`: 4 条需求（封装边界、协议中立、中央数据库基线、外键禁令）的模块指代同步为 api/impl 现行名
- `organization-management`: 引用完整性需求的模块指代同步为 impl 名

## Impact

- 仅 `openspec/specs/user-directory/spec.md` 与 `openspec/specs/organization-management/spec.md` 两份主规格文本（经本变更 delta 在归档时同步），不涉及代码、API、数据库或运行时行为。
- 归档后主规格中裸名 `user-directory` 应清零（能力路径名与规格标题除外），`identity-hub-user-directory` 中间名应被精确 api/impl 名取代。
