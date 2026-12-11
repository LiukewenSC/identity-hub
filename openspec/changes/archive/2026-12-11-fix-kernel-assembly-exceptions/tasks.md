# Tasks

## 1. 守卫测试与校验

- [x] 1.1 在 `KernelModuleBoundaryTest` 新增规则：内核主代码不得依赖三项装配例外之外的插件实现包，例外包与用途在测试中集中列明；验证：`mvn -pl :identity-hub-sso-impl test -Dtest=KernelModuleBoundaryTest` 通过
- [x] 1.2 运行 `openspec validate fix-kernel-assembly-exceptions --strict`；验证：校验通过（MODIFIED 块场景完整）

## Workflow follow-up

- 归档本变更（`openspec archive fix-kernel-assembly-exceptions --yes`）同步主规格，随后运行 `openspec validate --specs --strict` 复查。
- 将本变更连同上一轮 AGENTS/conventions 修订一并提交并推送到远端 `master`，推送后以 `git log origin/master` 核对提交落位。
