# 内置 RBAC 验收脚本

对全新数据库逐用户真实登录（授权跳转 → 公钥加密密码认证 → 换码建管理端会话），校验内置五角色的菜单面、接口 403 面与菜单授权链路。脚本依赖 Python 3 标准库，并通过 Node.js 调用前端同款 SM2 加密 helper（`frontend/scripts/encrypt-login-credential.mjs`），需先在 `frontend/` 执行 `npm install`。

## 背景（为什么这样验）

- 单元与守卫测试（`mvn verify` 中的 `AdminFunctionAnnotationGuardTest`/`BuiltinSeedGuardTest` 等）证明的是"代码标注与种子目录对齐"，但不证明真实登录链路在全新库上走通。本脚本补上这一段：每用户用独立 Cookie 罐完整走一遍前端同款登录流程——`GET /application/oidc/authorize`（拿 loginStateId）→ `begin_first_auth` 拿 traceId → `POST .../authenticate/password/authenticate` 提交口令 → `finish_first_auth` → `fetch_result` 取授权码 → `POST /api/admin/v1/auth/exchange` 换管理端会话 Cookie；之后所有矩阵请求都带该会话，与浏览器操作等价。
- 脚本开头会先以种子管理员 `admin` 登录，自举给测试用户分配四分工角色（`PUT .../users/{id}/roles`），因为全新库的种子只给 `admin` 一个人发了角色，其余角色无人持有、不分配则登录在准入步被 `APP_ACCESS_DENIED` 拒绝。`plainuser` 故意不分配，用于验证准入拒绝。
- 设计与运维总说明见 `docs/permission-system.md` 的"内置管理端权限：种子、守卫与运维"章节；本目录只负责可重复执行的验收。

## 启动步骤

在仓库根目录执行（连接参数换成你的 MySQL 实例，端口按实例实际监听为准）：

```bash
# 1) 建全新验证库并写入基础种子（内置 RBAC 种子随 data.sql 一并落地）
./scripts/db-init.sh --mysql-exe <mysql客户端路径> \
  --db-host 127.0.0.1 --db-port <端口> --db-user root --db-password <密码> \
  --db-name ih_verify_rbac

# 2) 种入验收测试用户（admin 之外的 hr/audit/plugin/perm/plain 五用户，口令均为 admin123）
mysql -h <host> -P <端口> -u <user> -p<密码> --default-character-set=utf8mb4 \
  ih_verify_rbac < relation/script/seed_test_users.sql

# 3) 准备前端 SM2 加密 helper 依赖，并以该库启动应用（9001 若被已有实例占用，用空闲端口如 9111；相对 redirect_uri 同源可用）
#    密码登录的 SM2 密钥由 scripts/generate-login-credential-key.sh 生成并导出环境变量（基线未配置时密码登录失败关闭）
(cd frontend && npm install)
# 在启动应用的 shell 中先执行：source <(scripts/generate-login-credential-key.sh)
IDENTITY_HUB_DB_URL='jdbc:mysql://<host>:<端口>/ih_verify_rbac' \
IDENTITY_HUB_DB_USERNAME=<user> IDENTITY_HUB_DB_PASSWORD=<密码> \
  java -jar apps/identity-hub-starter/target/identity-hub-starter-0.0.1-SNAPSHOT.jar --server.port=9111

# 4) 跑全矩阵（脚本会先以 admin 登录自举分配四分工角色；可加用户名参数只跑一人，
#    如 python relation/script/verify_roles.py hruser）
#    admin 默认口令 admin123（首次登录后必须修改）；如已改密用 IH_VERIFY_ADMIN_PASSWORD 传入新口令
python relation/script/verify_roles.py

# 5) 跑菜单授权替换链路（清空/恢复 audit 角色授权 + 平台授权保护）
python relation/script/verify_replace_grants.py
```

应用不在 9111 或改了测试口令时，用环境变量覆盖：`IH_VERIFY_BASE_URL`（应用基址）、`IH_VERIFY_USER_PASSWORD`（测试用户口令，默认 admin123）、`IH_VERIFY_ADMIN_PASSWORD`（种子管理员 admin 口令，默认 admin123；首次登录改密后须传入新口令）。

## 预期结果

- `admin`：登录 OK，全部接口 200，操作数 71（15 功能全展开），建内置/外部权限系统与角色均 200。
- `hruser`：仅 `users/deptTree/policy` 200，其余 403，操作数 15。
- `audituser`：仅 `audit` 200，操作数 1。
- `pluginuser`：仅 `authSources/appInstances/notifSources` 200，操作数 18。
- `permuser`：`permSystems/userOptions` 200；建外部系统及系统内角色 200；在内置系统建角色 403；操作数 28。
- `plainuser`：登录在取码步被拒（`APP_ACCESS_DENIED`），不进入管理端。
- 规划页菜单（登录策略、系统设置）种子未绑功能，按失败关闭不出现，菜单分组只含角色实际授权的业务组。

`verify_replace_grants.py` 预期：清空调授权后预览操作为空，写回 `audit.read` 后恢复 1 项；对 `platform-admin` 批量替换授权返回 400 `PLATFORM_ADMIN_GRANT_PROTECTED`。

## 收尾

```bash
# 停应用后删验证库
mysql -h <host> -P <端口> -u <user> -p<密码> -e "DROP DATABASE ih_verify_rbac;"
```

注意：`verify_roles.py` 中 permuser/admin 分支会真实创建权限系统与角色，重复运行会因 code 唯一约束返回 400（属预期）；需要干净结果时重建验证库再跑。

## 常见坑

- **端口不是 3306**：`sample/config.properties` 里 `db.port=3306` 只是默认值，本机实例可能在 3307（`mysql` 客户端的 my.cnf 还会默认切到 3307）。建库与应用连接必须指向同一个真实监听端口，否则应用连不上库或连错实例。先用 `SELECT @@port` 确认。
- **9001 被占用**：本机可能已在跑一个 identity-hub 实例，验证应用绑 9001 会直接失败且你打到的其实是旧实例。用 `--server.port=9111` 之类空闲端口，并把脚本基址指过去（默认已是 9111）。
- **菜单授权对话框不能只靠后端脚本证明**：`verify_replace_grants.py` 验证的是对话框背后的批量替换接口与预览一致性；对话框本身的勾选渲染建议在浏览器以平台管理员打开"权限系统 → 内置系统 → 菜单授权"目视确认一次。
- **浏览器里切换用户**：管理端登出走 OP 登出终止 IdP 会话，无 hint 时再次进管理端会被静默重新登录为同一用户；逐角色登录验证请用本脚本（独立 Cookie 罐），不要用同一浏览器反复切换。

## 验证记录

- 2026-12-15：全新库 `ih_verify_rbac` 首轮实跑通过——五角色登录与 403 矩阵、内置写保护（403）、菜单授权清空/恢复、平台授权保护（400）均与上文预期一致；截图确认侧栏由种子菜单动态渲染。结论记录于 OpenSpec 变更 `admin-rbac-enforcement`。
