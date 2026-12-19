# Design

## Context

动机见 `proposal.md`，规格见 `specs/sample-environment/spec.md`。当前实现的相关约束：

- `scripts/lib/common.sh` 的 `load_config()` 先加载 `sample/config.properties`，再在文件存在时加载 `IDENTITY_HUB_CONFIG_DEV` 或 `sample/config-dev.properties`；文件缺失已被容忍，但默认路径仍指向旧的入库模板文件。
- `scripts/db-init.sh --include-sample` 在写入 `sample-data.sql` 后依次调用 `apply_sample_email_config` 与 `apply_sample_notification_config`。前者校验后立即执行 `UPDATE`，后者先校验全部通知源再一次性写 SQL；后者失败时前者的更新已落库，形成半套数据。
- 当前工作树的 `.template` 仍是 `enabled=true` + `xxxxx`，底部 `default-*` 非空；`sample-data.sql` 始终种入 `email-code` 禁用占位行和启用 `email-code-notification`（`deliveryMode=notification`）。
- 仓库无自动化脚本测试，校验靠 `bash -n`、`openspec validate` 与本地 MySQL 8 对隔离库执行初始化。

## Goals / Non-Goals

**Goals:**

- 仓库仅保留不可含真实凭据的 `.template`，本地 `sample/config-dev.properties` 被忽略且由用户按需复制填写。
- 缺失本地配置、原样复制模板（全禁用）均成功初始化且不写入由 config-dev 控制的可选数据。
- 显式 `enabled=true` 的配置在任何写库前完成完整性/占位值/格式校验，失败时指出配置键且无半套数据。
- 所有旧文档、规格与注释统一到新口径。

**Non-Goals:**

- 不改变 `sample-data.sql` 中始终种入的认证源/应用/用户等种子集合，不把 `email-code` 或 `email-code-notification` 改为按配置动态实例化。
- 不新增独立部署脚本，不让脚本自动复制模板生成 `config-dev.properties`（只提示）。
- 不改变 `IDENTITY_HUB_CONFIG_DEV` 覆盖优先级，不引入旧文件名兼容或迁移逻辑。
- 不校验 `notification_setting` 引用的通知源实例是否存在/启用（现有行为，留待独立需求）。

## Decisions

### 1. 模板与本地文件模型

仓库跟踪 `sample/config-dev.properties.template`；`sample/config-dev.properties` 继续由 `.gitignore` 忽略。模板恢复为四个 `enabled=false`，敏感项保持 `xxxxx` 占位，底部 `sample.notification.default-*` 留空。

- 理由：本地文件与仓库模板分离，用户不会在受跟踪文件里填真实密钥；模板全禁用 + 设置留空使“原样复制”天然等价于未配置。
- 备选：保留入库脱敏模板（旧方案）已被需求方否决；脚本自动复制模板会让“未创建”状态不可观测并可能把占位值误当用户配置，否决。

### 2. 未填行为：仅按“未启用/缺失”跳过，不放宽启用后的校验

`load_config()` 继续容忍本地配置文件缺失，并在缺失时输出一段提示（模板路径 + 可选数据将跳过）。配置解析后：

- 各可选源 `enabled=false`（含模板默认、`config.properties` 默认、缺失文件默认）→ 走现有禁用路径：不插入通知实例，不写非空 `notification_setting`，邮箱验证码保持未启用；不报错。
- 各可选源 `enabled=true` → 必填字段缺失、格式非法、或必填/敏感字符串字段等于占位值 `xxxxx` 时 `die`，错误信息包含配置键。

理由：符合已确认的 A 方案（仅缺失文件/未启用跳过），保留显式启用的 fail-fast，避免把 `xxxxx` 写入假凭据。备选“占位值自动跳过并警告”会掩盖拼写错误且弱化既有规格，否决。

占位值判定采用模板固定哨兵 `xxxxx`（精确匹配），覆盖 SMTP 用户名/密码/发件地址、ServerChan SendKey、默认系统收件人等字段；数字/布尔字段由现有格式校验拒绝，ServerChan SendKey 仍由 `scx-...` 正则拒绝。`notification.email` 的“用户名/密码同时为空或同时非空”语义保留，但任一非空且为 `xxxxx` 视为未填完并失败。

### 3. 两阶段校验后写库

把 `apply_sample_email_config` 与 `apply_sample_notification_config` 拆为“构建/校验 SQL（纯函数，不写库）”与“执行 SQL”两步：先在内存中生成并校验邮箱验证码更新 SQL 和全部通知实例/设置 SQL，两者都通过后再依次执行。任一步校验失败直接退出，之前不执行任何写库语句。

- 理由：修复当前 Email 更新先落库、通知校验后失败的半套数据问题，满足规格“任何写库前校验”。
- 备选：把两个 apply 调用包裹在 MySQL 事务中——脚本通过多次 mysql 客户端调用执行、且未来可能包含 DDL，改为先校验更简单直接；执行期数据库错误不在配置校验契约内。

### 4. 保持两个 sample 邮箱认证源始终种入

`sample-data.sql` 不动：`email-code`（id=100002）始终为禁用占位行，`email-code-notification`（id=100005）始终启用，只有其 SMTP（通过 `sample.email.*`）与通知实例/设置受 config-dev 控制。`email-code-notification` 在无启用 `system_notify_email` 实例时运行时返回 `NOTIFICATION_CHANNEL_NOT_CONFIGURED` 属已知现状，文档说明即可。

- 理由：需求方确认保持现状，最小化变更范围。

### 5. 文档与规格同步

统一将旧口径“`sample/config-dev.properties` 是入库脱敏模板”改为“仓库仅提供 `sample/config-dev.properties.template`；本地 `sample/config-dev.properties` 被忽略；真实凭据经本地文件或 `IDENTITY_HUB_CONFIG_DEV` 外部文件提供”。涉及：`openspec/specs/sample-environment/spec.md`（归档时同步，本变更 delta 已覆盖）、`README.md`、`AGENTS.md`、`sample/README.md`、`sample/config.properties` 注释、`scripts/lib/common.sh` 注释、`.gitignore` 注释、`host/identity-hub-sso-impl/src/main/resources/static/index.html` 提示文案（该页为手写静态页，不在三端 Vite 构建产物目录内，直接改文本即可）。

## Risks / Trade-offs

- [本地旧 `sample/config-dev.properties` 掩盖缺失分支] → 验证时在仓库外临时备份并移开该文件，或在干净副本上执行缺失/原样复制场景。
- [占位值检测只识别 `xxxxx`] → 模板只提供该哨兵并注释说明需替换；用户自造其它假值无法识别，属人工配置责任。
- [旧文档/前端提示残留旧口径] → 任务清单逐项列出并在验收时全仓 grep `config-dev.properties` 核对（历史归档与规格变更文件除外）。
- [两阶段校验后执行期仍可能因数据库错误中途失败] → 校验目标是配置完整性/占位/格式，数据库错误不属于本契约；隔离测试库验证所有配置失败路径均不写库。
- [`email-code-notification` 在无通知源时仍出现在登录页且发送失败] → 已确认保持现状；在 sample 文档说明其依赖邮件通知源，后续如需按需实例化另开变更。

## Migration Plan

- 无数据库结构与生产配置迁移。开发者本地已有被忽略的 `sample/config-dev.properties` 可继续使用；clean clone 无该文件也能直接初始化 sample。
- 更新后无需 `--reset` 即可重新执行 `db-init.sh --include-sample` 应用模板/配置变更；回滚只需还原模板、脚本与文档。
