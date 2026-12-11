# Design

## Context

`modularize-host-modules` 与 `sync-spec-module-names` 已归档，但复查主规格仍发现两处模块指代未对齐现行结构（见 proposal）：`authentication-plugin-spi` 的通知复用需求以裸名 `identity-hub-notification` 指代已拆分的 notification 域，`module-structure` 的一处场景正文以简写 `admin-web` 指代现行模块。本变更只做这批残留的名称同步，不改任何需求语义。

## Goals / Non-Goals

**Goals:**

- 两份主规格中模块指代与归档后的现行模块结构一致：notification 域的禁止项覆盖 `identity-hub-notification-api` 与 `identity-hub-notification-impl`，桥接允许项精确到 `identity-hub-notification-api`；应用端简写统一为全称 `identity-hub-admin-web`
- 同步路径走正规 delta + 归档流程，保留变更记录可审计

**Non-Goals:**

- 不改动任何需求的判定标准与场景名称，不扩大或收窄依赖禁止/允许的范围
- 不处理 `module-structure` 与 `pojo-object-conventions` 中禁止语境下提及的旧名（`com.cu.sso`、`identity-hub-user-directory` 等是规范的禁止对象本身）
- 不重写已归档变更 artifacts 中的历史表述

## Decisions

- **用 MODIFIED delta 而非直接编辑主规格**：主规格是契约层文本，绕过变更流程直接改字会失去可审计记录。备选是直接编辑主规格后单独提交，速度快但无变更留痕，否决。
- **notification 禁止项覆盖 `-api` 与 `-impl` 两模块**：原裸名指代拆分前的 notification 宿主域单模块；现行认证插件 pom 已核实不依赖任何通知宿主模块，"两模块皆禁"与原意一致，且与 `module-structure` 对非 starter 模块的全局准入互为表里。只写 `-api` 会在字面上漏掉 `-impl`；写集合表述（"notification 宿主域的 `-api` 与 `-impl` 模块"）同时保留域归属语境。桥接代码位于内核 impl，按依赖方向只依赖域 api，故允许项精确到 `identity-hub-notification-api`。
- **同需求内指代精度一并对齐**：该需求场景正文另有两处「notification 宿主域 api」的泛指，与首句精确化同属同一指代，一并精确为 `identity-hub-notification-api`；场景标题与「通知宿主域模块」等集合性泛指保持不变（其语义本就是集合指代，无错误模块名断言）。
- **场景标题保持不变**：MODIFIED 块按工具规则必须保留原场景名，过时感由场景正文的新模块名补足，不做场景改名。

## Risks / Trade-offs

- [MODIFIED 块漏抄场景导致归档拒绝] → 每条需求整块复制（含全部场景）后再替换模块名，归档前 `openspec validate --strict` 校验拦截
- [把 `-impl` 误写到本应指向 api 的允许项表述] → 按职责分流逐句核对：禁止项指向两模块，桥接允许项只指向 `-api`
