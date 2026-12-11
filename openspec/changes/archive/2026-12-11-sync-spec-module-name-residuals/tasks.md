# Tasks

## 1. Delta 同步验证

- [x] 1.1 运行 `openspec validate sync-spec-module-name-residuals --strict`；验证：校验通过（MODIFIED 块场景完整、无场景丢失）
- [x] 1.2 核对两份 delta 与主规格原文逐条对应（需求名、场景名不变，仅模块名替换）；验证：grep 两份 delta 确认无作为现行指代的裸名 `identity-hub-notification`（无 `-api`/`-impl` 后缀）与简写 `admin-web`

## Workflow follow-up

- 归档本变更（`openspec archive sync-spec-module-name-residuals --yes`）同步主规格，随后运行 `openspec validate --specs --strict` 并 grep 复查主规格中裸名与简写残留归零。
