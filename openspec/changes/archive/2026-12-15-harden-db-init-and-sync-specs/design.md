# Design

## Context

见 `proposal.md` 的 Why。前置变更 `rebuild-init-and-sample-environment` 已实现脚本化初始化（外部 `db-init.sh` 独占写库、基础/sample 种子分离、每表 ID 从 10001 起），但尚未归档：其 delta 规格含 SP `8080` 幽灵文本、无-sample 的 `sample-run.sh` 场景与无实现支撑的「数据库未初始化」错误口径，主规格仍保留旧文本。本变更只做收口：修脚本的两个确定性缺陷、修规格漂移、补文档，并在最后按顺序归档两次变更。

## Goals / Non-Goals

**Goals:**

- `sample-run.sh --init-only` 在未构建 Hub jar 时可用；真正启动三端时才校验 jar 与运行时工具。
- 旧库检测覆盖旧分段种子的全部可查标记，管理员改名后旧库同样被拒绝并提示 `--reset`。
- delta 与实现、后续主规格三者一致（SP=8081、`sample-run.sh` 固定 sample 入口、空库启动仅承诺失败）。

**Non-Goals:**

- 不改变种子文件、ID 分配与 `seed_state` 守卫语义；不新增启动期探活或数据库版本检测框架。
- 不改通知/email 的"重跑应用配置"语义（审查另有记录，本变更不扩张范围）。
- 不清理 IdP 残留 `idp.demo.*` 配置、不处理 `docs/登录流程详解.md` 遗留文档、不调整脚本临时文件与命令行密码的既有做法。

## Decisions

### 1. `--init-only` 的检查分级

`sample-run.sh` 先解析 `--init-only`，仅在非 `--init-only` 时执行 `require_runtime_tools` 与三端 jar 存在性检查，并把 Hub jar 缺失提示保留在启动路径。端口占用检查现已正确跳过 `--init-only`，保持不变。

替代方案：让 `--init-only` 自动构建 Hub jar。放弃原因是构建是独立步骤（`mvn package`），初始化脚本不应隐式触发构建。

### 2. 旧种子标记集合（任一命中即拒绝）

`detect_legacy_seed` 在目标库存在时依次查询，任一命中即返回"旧库"：

- `ud_user` 中存在旧种子管理员行 `id = 30001`（不再按用户名查，覆盖改名情形）；
- `authz_permission_system` 中存在 `id = 70001` 的内置系统行；
- `seed_state` 中存在旧分段主键行 `id >= 90000`。

查询目标表不存在（空库）时按未命中处理，与现行行为一致。`db-init.sh` 的拒绝文案继续提示 `--reset`，无需改调用点。

替代方案：只加查 `ud_user.id = 30001`。放弃原因是管理员行可能被删除而其余旧种子行仍在，多标记互为兜底，误报风险极低（无表/无行均不命中）。

### 3. SP 端口定版 8081，并清掉 8080 残留

实现、SQL、SP 配置与健康检查已全部是 8081，本变更把规格文本（`sample-environment` 的「按顺序启动」场景）、`design.md` 中的回调示例与 `scripts/saml-application-live-e2e.ps1` 默认值同步到 8081。`8080` 只在测试夹具的自造数据中保留，不属于环境契约。

### 4. `sample-run.sh` 不做无-sample 模式

规格删去无-sample 场景。`sample-run.sh` 的定位是 sample 一键环境（初始化 + IdP→Hub→SP），新增 `--no-sample` 只启动 Hub 会再造一个半成品入口；只跑 Hub 的路径是 `db-init.sh`（基础种子）+ 按 README 手工启动 Hub jar，文档里写明。

替代方案：给 `sample-run.sh` 加开关跳过 IdP/SP。放弃原因是扩大用例矩阵且与规格"显式启用"原则重复，`db-init.sh` 已覆盖该需求。

### 5. 空库启动口径降格，不新增探活

应用不执行 SQL 的行为不变；空库启动因缺表自然失败。规格只承诺"启动失败 + 文档/脚本提示先 `db-init`"。不新增启动时查表探针：探针失败模式与缺表自然失败等价，却要多维护一套错误码与测试。

### 6. 归档顺序：先本变更纠偏、先后归档

delta 的 MODIFIED 基于前置变更归档后的主规格文本，因此归档顺序固定为：① 实现并验证本变更的脚本/文档修复；② 归档 `rebuild-init-and-sample-environment` 并同步其 delta 到主规格；③ 归档本变更，第二次同步覆盖 `database-baseline` 与 `sample-environment` 的纠偏文本。任一步失败时主规格只停留在已发布状态，不出现半同步。

## Risks / Trade-offs

- **旧库误判为新库** → 三标记互为兜底；新库（雪花运行时 ID、`seed_state` 10001–10009）不会命中任一标记。
- **顺序归档耦合** → 任务清单把归档拆成两步并在每步后 `openspec validate`；若先行变更需返工，先更新其 delta 再启动归档，不直接手改主规格。
- **文档路径变更感知** → `sample/README.md` 同步写明 Hub-only 启动步骤与"改种子值须 `--reset` 或管理端修改"，避免用户改 SQL 后困惑于不生效。

## Migration Plan

1. 按任务实现脚本与文档修复，在临时库验证：`--init-only` 无 Hub jar 可完成初始化；旧标记库（改名管理员）被拒、`--reset` 后正常；e2e 脚本默认端口与 sample SP 一致。
2. `openspec validate` 通过后归档前置变更，再归档本变更；每次归档后检查 `openspec/specs/database-baseline` 无 `spring.sql.init`/`30001` 残留文本、`openspec/specs/sample-environment` 已生成。
3. 回滚：脚本改动均为守卫/检查收紧，可直接回退对应提交；已同步的主规格如需回退，重新归档对应变更前的规格版本（无数据面变更，无需恢复库）。

## Open Questions

无。上节审查发现中超出本范围的事项（通知覆盖语义、IdP 演示残留配置、遗留文档、临时文件与命令行凭据）已在 proposal 的 Impact 中明确排除，另行决策。
