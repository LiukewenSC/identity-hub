# Design

## Context

`modularize-host-modules` 已归档，其 delta 只覆盖了被点名修改的需求；归档后复查发现 `openspec/specs/user-directory/spec.md` 与 `organization-management/spec.md` 中未被 delta 覆盖的需求仍以拆分前的单模块名 `user-directory` 表述（10 处），且已同步条目中留有一个拆分前的中间名 `identity-hub-user-directory`。本变更只做这批残留的名称同步，不改任何需求语义。

## Goals / Non-Goals

**Goals:**

- 两份主规格中模块指代与归档后模块结构一致：公共接口归 `identity-hub-user-directory-api`，数据访问与业务校验职责归 `identity-hub-user-directory-impl`
- 同步路径走正规 delta + 归档流程，保留变更记录可审计

**Non-Goals:**

- 不改动任何需求的判定标准、场景名称与场景内容语义（场景标题按 MODIFIED 规则保持不变）
- 不重命名能力路径（`user-directory`、`organization-management` 仍为规格 id 与标题）
- 不处理 `docs/` 历史设计文档中的旧表述（已在上一轮文档同步时以注记方式交代）

## Decisions

- **用 MODIFIED delta 而非直接编辑主规格**：主规格是契约层文本，绕过变更流程直接改字会失去可审计记录（这正是上一轮没有顺手改掉的原因）。备选是直接编辑主规格后单独提交，速度快但无变更留痕，否决。
- **职责分流映射固定**：凡“拥有数据/保留数据访问与校验/拒绝写入”等实现职责表述指向 `-impl`；凡“通过公共接口调用”的表述指向 `-api`。混合句中两边各就其位（如封装边界需求第一句归 impl、第二句归 api）。
- **场景标题保持不变**：MODIFIED 块按工具规则必须保留原场景名（含 `user-directory 不再建表或播种`），过时感由场景正文的新模块名补足，不做场景改名。

## Risks / Trade-offs

- [MODIFIED 块漏抄场景导致归档拒绝] → 每条需求整块复制（含全部场景）后再替换模块名，归档前 `openspec validate --strict` 校验拦截
- [把 `-impl` 误写到本应指向 api 的调用方表述] → 按职责分流规则逐句核对：调用方经 api，职责方在 impl
