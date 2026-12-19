# sample-environment Specification

## Purpose

定义可选的 IdP/SP 演示环境：显式启用、独立种子、固定启动顺序、健康检查，以及与 identity-hub 认证源和应用接入配置对齐的打包契约。

## Requirements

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

### Requirement: Sample IdP 数据必须最小且可直接对接

IdP sample 初始化 SQL SHALL 只写入 `admin/admin123`、供 identity-hub 作为 SP 使用的 OIDC 应用与 SAML 应用，以及 SAML 应用证书。MUST NOT 写入历史测试应用、应用历史记录或 OIDC 签名私钥。IdP 启动配置 MUST 禁用应用内 SQL 初始化，由初始化脚本独占建表与种子写入。

#### Scenario: 全新 IdP 数据库初始化

- **WHEN** 操作者以 `--include-sample` 初始化 IdP 数据库
- **THEN** IdP MUST 只有 `admin` 一个用户
- **AND** MUST 只有 `login-plugins-demo` 与 `identity-hub-sp` 两个应用
- **AND** `identity-hub-sp` MUST 有可用的签名证书
- **AND** MUST NOT 存在 `e2e-subject-check`、`sp-demo-app`、`cu-framework-local` 等历史应用

#### Scenario: IdP 启动不写库

- **WHEN** IdP 以 sample 配置启动
- **THEN** IdP MUST NOT 执行建表或种子脚本
- **AND** 表结构与数据 MUST 已由初始化脚本准备好

### Requirement: Sample Hub 与 SP 配置必须对齐

Hub sample 种子 SHALL 提供与 SP 配置匹配的 OIDC、OAuth2、SAML 应用实例，以及与 IdP 配置匹配的 OIDC、SAML 认证源实例。SP 配置 SHALL 只保留指向 Hub 的三条 registration。演示用户 MUST 通过应用准入行获得三个演示应用的访问权。

#### Scenario: SP 完成 OIDC 登录

- **WHEN** 操作者启动 sample 环境并从 SP 的 OIDC 入口登录
- **THEN** SP MUST 能拉取 Hub 的 discovery 并完成授权码、token、userinfo 与本地会话
- **AND** SP 的 `/api/me` MUST 返回 `admin`

#### Scenario: SP 完成 SAML 登录

- **WHEN** 操作者从 SP 的 SAML 入口发起登录
- **THEN** Hub MUST 使用 sample 种子中的应用实例签发响应
- **AND** SP MUST 通过签名、Audience、Destination 与 `InResponseTo` 校验
- **AND** SP 的 `/api/me` MUST 返回 `admin`

#### Scenario: Hub 使用 IdP 认证源登录

- **WHEN** 操作者从 Hub 登录页选择 OIDC 或 SAML 认证源
- **THEN** Hub MUST 使用 sample 种子中的认证源配置跳转到 IdP
- **AND** 完成登录后 MUST 回到 Hub 并建立本地会话

### Requirement: Sample 通知源必须由配置驱动

Sample 的邮件、短信、ServerChan 通知源与邮箱验证码 SMTP 配置 SHALL 默认不写入；`db-init.sh --include-sample` MUST 读取 `sample/config.properties`，存在本地 `sample/config-dev.properties` 时覆盖（`IDENTITY_HUB_CONFIG_DEV` 指向仓库外文件时替代）。仓库仅提供脱敏模板 `sample/config-dev.properties.template`（全禁用、占位值、默认设置留空），本地 `sample/config-dev.properties` MUST 被 gitignore 且不入库。本地配置缺失 MUST 正常初始化成功并跳过可选配置数据；显式启用 MUST 在写库前校验必填/占位/格式，失败指出配置键且不写半套数据；启用成功写入通知实例（ID 自 `100001`）与可选默认设置；始终种入的两个 sample 邮箱认证源行保持现状。

#### Scenario: 默认不写入通知源

- **WHEN** 操作者使用仓库默认 `sample/config.properties` 且未创建本地 `sample/config-dev.properties`（且未设置可用的 `IDENTITY_HUB_CONFIG_DEV`）执行 `--include-sample`
- **THEN** 初始化 MUST 成功且 MUST NOT 报错
- **AND** `notification_plugin_instance` MUST 不包含 sample 通知实例
- **AND** `notification_setting` MUST NOT 写入 sample 默认通知设置
- **AND** `email-code` 认证源 MUST 保持未启用且 MUST NOT 写入占位 SMTP 配置
- **AND** 始终种入的 `email-code` 禁用行与 `email-code-notification` 启用行 MUST 保持现状
- **AND** 管理端通知源页 MUST 显示“该插件还没有配置”

#### Scenario: 入库模板已脱敏

- **WHEN** 操作者检查仓库内模板与忽略规则
- **THEN** 仓库 MUST 仅提供 `sample/config-dev.properties.template`
- **AND** `sample/config-dev.properties` MUST 被 gitignore 且 MUST NOT 被跟踪
- **AND** 模板全部 `enabled` MUST 为 `false`
- **AND** SMTP 用户名/密码、发件地址、ServerChan SendKey 与默认系统收件人 MUST 为空或占位值（如 `xxxxx`），且默认通知设置项 MUST 留空
- **AND** 模板 MUST NOT 包含真实凭据或真实邮箱

#### Scenario: 原样复制模板不实例化数据

- **WHEN** 操作者将 `sample/config-dev.properties.template` 原样复制为 `sample/config-dev.properties` 后执行 `--include-sample`
- **THEN** 初始化 MUST 成功
- **AND** 所有 sample 可选源 MUST 保持未启用
- **AND** MUST NOT 写入通知实例、通知设置或任何占位凭据

#### Scenario: config-dev 启用通知源

- **WHEN** 操作者在本地配置（`sample/config-dev.properties` 或 `IDENTITY_HUB_CONFIG_DEV` 指定的仓库外文件）启用邮件、短信与 ServerChan 并完整填写必填字段后执行 `--include-sample`
- **THEN** 三类通知实例 MUST 以 `100001-100003` 写入且 `enabled=1`
- **AND** `notification_plugin_attributes` MUST 为合法 JSON
- **AND** 配置的默认通知源与系统收件人 MUST 写入 `notification_setting`
- **AND** `email-code` 认证源 MUST 启用且写入对应 SMTP 配置

#### Scenario: 通知配置不完整

- **WHEN** 某配置 `enabled=true` 但缺少必填字段、字段格式非法或必填项仍为占位值 `xxxxx`
- **THEN** `db-init.sh` MUST 失败并指出配置键
- **AND** MUST NOT 写入与该次配置相关的任何半套数据（包括其他已启用源的实例与邮箱验证码 SMTP 更新）

### Requirement: Sample 产物必须可追溯

Sample 环境 SHALL 在仓库内保存 IdP 与 SP 的可执行 jar、外部 `application.yml`、IdP 初始化 SQL 与校验和。README MUST 记录每个 jar 的源仓库、版本、构建提交与构建命令。Jar MUST 不包含生产凭据；sample SQL 中的凭据 MUST 明确标注为仅本地演示使用。

#### Scenario: 校验 sample 产物

- **WHEN** 操作者检查 `sample/` 目录
- **THEN** MUST 能找到两个 jar、各自配置、IdP 初始化 SQL 与 `SHA256SUMS`
- **AND** README MUST 记录源仓库与构建版本
- **AND** 初始化 SQL MUST NOT 包含生产环境凭据
