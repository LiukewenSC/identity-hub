# Tasks

## 1. 模板与忽略规则

- [x] 1.1 更新 `sample/config-dev.properties.template`：4 个 `sample.*.enabled` 改回 `false`，敏感项保持 `xxxxx` 占位，`sample.notification.default-user-plugin` / `default-system-plugin` / `default-system-recipient` 留空，文件头写明复制为本地 `sample/config-dev.properties` 且真实值不入库；验证：模板中 `enabled=true` 为 0 处、`enabled=false` 为 4 处，`default-*` 值均为空，无真实邮箱或密钥样式值。
- [x] 1.2 更新 `.gitignore` 中旧的“入库脱敏模板”注释并保留 `sample/config-dev.properties` 忽略项；验证：`git check-ignore sample/config-dev.properties` 命中，`git ls-files sample/config-dev.properties` 为空，`git ls-files sample/config-dev.properties.template` 存在。

## 2. 初始化脚本改造与配套文档

- [x] 2.1 修改 `scripts/lib/common.sh`：`load_config()` 在 `IDENTITY_HUB_CONFIG_DEV` 或默认本地 `sample/config-dev.properties` 缺失时保持成功，并输出模板复制提示与“可选数据将跳过”日志，注释改为 `.template` 口径；验证：`bash -n scripts/lib/common.sh` 通过，且 3.1 联调日志出现缺失提示。
- [x] 2.2 在 `scripts/db-init.sh` 增加占位值校验：显式 `enabled=true` 时，必填/敏感字符串字段（SMTP 主机、用户名、密码、发件地址、ServerChan SendKey、默认系统收件人等）为空或等于 `xxxxx` 即 `die` 并指出配置键；保留现有数字/布尔/格式校验与通知邮件 username/password 成对语义；验证：`bash -n scripts/db-init.sh` 通过，3.3 用例中占位配置失败且错误包含键名。
- [x] 2.3 修改 `scripts/db-init.sh`：把 `apply_sample_email_config` 与 `apply_sample_notification_config` 拆为“校验并构建 SQL（不写库）”和“执行 SQL”两阶段，先完成两段校验与构建，全部通过后再执行；验证：代码检查所有配置写库调用均位于两段校验之后，3.3 失败用例未产生任何由本次配置引起的写入。
- [x] 2.4 同步文档与注释到“仓库仅模板 + 本地 `sample/config-dev.properties` 被忽略”口径，写明缺失文件仍可初始化、启用需替换 `xxxxx`、未启用/缺失不写通知实例与设置、`email-code-notification` 依赖邮件通知源：`README.md`、`AGENTS.md`、`sample/README.md`、`sample/config.properties` 注释、`host/identity-hub-sso-impl/src/main/resources/static/index.html` 提示文案；验证：除 `openspec/changes/archive/` 与本变更目录外全仓检索不再有“config-dev 入库脱敏模板/在 config-dev 填真实值”旧表述，文档复制命令可直接执行。
- [x] 2.5 在 `docs/Bug修复跟踪.md` 登记本次设计/联调发现的缺陷（顺延编号 BUG-109：sample 占位配置可被当作有效凭据写入，且多步配置校验失败留下半套已更新数据），写明发现日期、级别、位置、现象与根因、修复方案；验证：编号未复用、条目不含密钥/口令/真实邮箱，验证完成后条目状态更新为已修复。

## 3. 隔离 MySQL 联调与验收

- [x] 3.1 缺失本地配置场景：临时移开本地 `sample/config-dev.properties`（不读取或打印内容，测后恢复）或使用干净副本，以隔离库执行 `./scripts/db-init.sh --include-sample --reset --yes --db-name identity_hub_sample_test --idp-db-name kw_idp_simple_test`；验证：退出码 0、日志出现缺失模板提示，查询 `notification_plugin_instance` 与 `notification_setting` 无 sample 行，`email-code` 保持 `enabled=0` 且 SMTP 仍为空，`email-code-notification` 仍启用，清理测试库并恢复本地文件。
- [x] 3.2 原样复制模板场景：在仓库外临时目录复制 `.template` 为配置文件并通过 `IDENTITY_HUB_CONFIG_DEV` 指向它，对隔离库执行 `--include-sample`；验证：初始化成功，无通知实例/设置写入，无 `xxxxx` 占位凭据落库，`email-code` 保持未启用；清理临时文件与测试库。
- [x] 3.3 启用不完整/占位失败无半套：用仓库外临时配置先放合法格式的 dummy 邮箱配置并启用邮箱验证码，再启用 ServerChan 且 `send-key=xxxxx`（或非法格式），对隔离库执行 `--include-sample`；验证：退出码非 0 且错误指出 `sample.notification.serverchan.send-key`，`email-code` 未被更新为启用、无通知实例/设置写入；另测 `sample.email.enabled=true` 且用户名为 `xxxxx` 时失败并指出 `sample.email.smtp-username`。只使用非真实测试值，清理临时文件与测试库。
- [x] 3.4 显式启用成功场景：用仓库外临时配置启用邮件/短信/ServerChan 通知源与邮箱验证码，填入格式合法但非真实的 dummy 值（ServerChan 为符合正则的假 key），对隔离库执行 `--include-sample`；验证：退出码 0，`notification_plugin_instance` 100001–100003 均 `enabled=1` 且 `notification_plugin_attributes` 为合法 JSON，`notification_setting` 按非空默认项写入，`email-code` 启用且 SMTP JSON 为给定 dummy 值；清理临时文件与测试库。
- [x] 3.5 静态与规格验收：执行 `bash -n scripts/lib/common.sh scripts/db-init.sh scripts/sample-run.sh`、`openspec validate sample-config-dev-template --strict` 与全仓旧口径检索（排除 `openspec/changes/archive/`、本变更目录及归档时由本变更同步的 `openspec/specs/sample-environment/spec.md`）；验证：全部通过，`git status` 仅含预期文件，`docs/Bug修复跟踪.md` 状态已更新，无遗漏的旧“入库模板”引用。

## Workflow follow-up

- 实现与验收通过后归档本变更，将 delta 同步到 `openspec/specs/sample-environment/spec.md`。
- 归档后复核 `openspec/specs/sample-environment/spec.md` 中不再保留旧的“入库 `sample/config-dev.properties` 模板”要求。
