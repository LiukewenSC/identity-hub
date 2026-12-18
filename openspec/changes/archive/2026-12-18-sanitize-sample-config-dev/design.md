# Design

## Context

`sample/config-dev.properties` 已被 Git 跟踪并进入远端历史，文件内含真实 SMTP 凭据、ServerChan SendKey 与个人邮箱；而仓库文档旧口径称其为 gitignored 的本地文件。需求方确认保留该文件但不保留任何敏感值，并准备推送 GitHub，因此需要同时处理当前文件与历史提交。

## Goals / Non-Goals

**Goals:**

- 保留 `sample/config-dev.properties` 为入库脱敏模板：全部 `enabled=false`，敏感项为 `xxxxx`，不含真实凭据/邮箱。
- 清理全部 Git 历史中的真实 SMTP 密码、SendKey 与旧邮箱，保留提交信息、提交时间、merge 拓扑与冲突解决内容。
- 演示用户邮箱统一为 `kewen@example.com`，文档与规格口径改为「入库模板 + `IDENTITY_HUB_CONFIG_DEV` 仓库外覆盖」。
- 更新 BUG-064 与 OpenSpec 主规格，不推送远端。

**Non-Goals:**

- 不删除 `sample/config-dev.properties` 路径，不引入 `.example` 文件，不执行 `git rm --cached`。
- 不修改脚本加载逻辑（`IDENTITY_HUB_CONFIG_DEV` 已存在）。
- 不处理 Gitee/GitHub 远程推送、Gitee 旧对象清理或凭据轮换本身。

## Decisions

**决策 1：保留文件为脱敏模板，真实值走 `IDENTITY_HUB_CONFIG_DEV`。**
`scripts/lib/common.sh` 已支持用 `IDENTITY_HUB_CONFIG_DEV` 指定覆盖文件并替代 `sample/config-dev.properties`；因此模板入库不会阻止本地真实联调，同时避免后续再次把真实值写入受跟踪文件。文档统一改为该口径。

**决策 2：只做历史内容替换，不删除历史路径。**
使用 `git filter-repo --replace-text` 在全部可达提交中替换旧密码、SendKey 与旧邮箱，保留每个提交的消息、作者、时间、merge 拓扑与除目标字符串外的文件树。受影响提交哈希变化属于清理历史的必然结果；本地真实 config-dev 与旧仓库状态先备份到仓库外临时目录。

**决策 3：演示邮箱与模板敏感项分别处理。**
当前其他文件（文档、样例种子、测试断言、静态页、历史 openspec 归档）中的演示用户邮箱统一替换为 `kewen@example.com`；`sample/config-dev.properties` 作为模板，其 SMTP 用户名/发件地址/默认收件人与密码、SendKey 一律为 `xxxxx`，默认关闭所有通知源。

**决策 4：清理本地旧对象与 `.git` 残留。**
重写前清理 `._*`、非法 `._master` ref 与不可用 pack；重写后清理 reflog、旧 pack、multi-pack-index 残留并运行 gc，验证全部可达提交与当前工作区中旧值检索为 0。

## Risks / Trade-offs

- 提交哈希变化：仅影响 `ec674a9` 起的受影响提交，不影响提交信息、日期和 merge 拓扑；由于当前无协作者依赖，风险可接受。
- Gitee 远程仍含旧历史：本变更不推送，需后续强推/重建并轮换旧凭据。
- 本地备份（旧 config-dev、旧 pack/bundle）含旧敏感值：放在仓库外临时目录，验证完成后由操作者确认删除。
