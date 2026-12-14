# Spec Delta

## MODIFIED Requirements

### Requirement: Sample 环境必须显式启用

系统 SHALL 仅在初始化命令显式传入 `--include-sample` 时写入演示数据；未传入时 MUST 只写入基础种子。演示数据 MUST 位于独立的 sample 种子文件，MUST NOT 混入基础 `data.sql`。`sample-run.sh` 是固定启动 IdP、identity-hub 与 SP 三端的 sample 入口，MUST NOT 提供无-sample 启动模式；只启动 identity-hub 时操作者经 `db-init.sh` 初始化后手工启动 Hub jar。

#### Scenario: 不启用 sample

- **WHEN** 操作者执行 `db-init.sh` 且未传入 `--include-sample`
- **THEN** 数据库 MUST 只包含基础种子
- **AND** MUST NOT 写入演示用户、演示部门、演示认证源或演示应用实例

#### Scenario: 启用 sample

- **WHEN** 操作者执行 `sample-run.sh`
- **THEN** 系统 MUST 先写入基础种子，再写入 Hub sample 种子与 IdP sample 种子
- **AND** 启动顺序 MUST 为 IdP、identity-hub、SP

### Requirement: Sample 数据必须可重复初始化

Sample 种子 MUST 使用 `seed_state` 守卫，重复执行 MUST NOT 产生重复行；`--reset` MUST 删库重建并重新写入基础与 sample 种子。未使用 `--reset` 且检测到任一旧分段种子主键标记时，初始化 MUST 拒绝执行并给出明确提示。

#### Scenario: 重复执行 sample 初始化

- **WHEN** 操作者连续两次执行 `db-init.sh --include-sample`
- **THEN** 每类 sample 种子 MUST 只存在一份
- **AND** `seed_state` MUST 不产生重复键

#### Scenario: 旧库检测

- **WHEN** 操作者未传 `--reset` 且数据库中存在任一旧分段种子主键标记（旧种子行或旧 `seed_state` 行）
- **THEN** 初始化 MUST 停止
- **AND** 错误信息 MUST 提示使用 `--reset` 重建

### Requirement: Sample 启动必须具备固定顺序与健康检查

`sample-run.sh` SHALL 按 IdP → identity-hub → SP 的顺序启动进程，并在启动下一步前等待上一步健康检查通过。健康检查失败或超时 MUST 停止本次启动并输出日志位置。`sample-stop.sh` MUST 按记录的 PID 停止全部进程，MUST NOT 依赖端口扫描误杀其他进程。`sample-run.sh --init-only` MUST 只完成数据库初始化并退出，MUST NOT 要求三端 jar 已构建，也 MUST NOT 启动任何进程。

#### Scenario: 按顺序启动

- **WHEN** 操作者执行 `sample-run.sh`
- **THEN** IdP MUST 在 `9010` 可用后才启动 identity-hub
- **AND** identity-hub MUST 在 `9001` 可用后才启动 SP
- **AND** SP MUST 在 `8081` 可用后才输出成功信息

#### Scenario: 只初始化数据库

- **WHEN** 操作者执行 `sample-run.sh --init-only` 且 Hub jar 尚未构建
- **THEN** 初始化 MUST 完成基础与 sample 种子写入
- **AND** MUST NOT 因缺少三端 jar 失败
- **AND** MUST NOT 启动 IdP、identity-hub 或 SP

#### Scenario: 停止 sample

- **WHEN** 操作者执行 `sample-stop.sh` 或在运行中按 Ctrl+C
- **THEN** 脚本 MUST 停止本次启动的 IdP、identity-hub 与 SP
- **AND** MUST NOT 停止其他 Java 或 MySQL 进程
