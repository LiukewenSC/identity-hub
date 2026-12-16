# Tasks

## 1. 基线重建与运行层隔离验证

- [x] 1.1 用当前 HEAD 重新打包 starter（`mvn -q -DskipTests package`），并以脚本核对新 jar：5 个认证插件内嵌 jar 均含 `default-icon.png`、内嵌登录 JS 含 `authentication-source-icon`；验证：核对输出逐项为真且 jar 构建时间晚于 `plugin-default-icons` 合入时间。
- [x] 1.2 停旧进程后启动新 jar，对 `password`、`oidc`、`email-code`、`saml`、`sms-code`、`email-code-notification` 六个实例逐个请求公开取流端点；验证：均返回 200 与 `image/png`，ETag 与仓库对应 PNG 的 SHA-256 一致；任一失败即停步，按设计决策 1 定位到启用状态/插件加载/资源读取哪一层，并把结论回填本变更再调整范围。

## 2. 前端回退映射与瓦片底色

- [x] 2.1 改 `frontend/src/components/AuthenticationPluginInstanceList.vue`：`iconClass`/`iconEmoji` 按 `authenticationPluginId` 映射（saml → 🛡️、sms_code → 📱，其余内置插件保持既有映射），删除不可达的 `authType` SMS/EMAIL_CODE/WEBAUTHN 分支；验证：源码检索确认无 `authType === 'SMS'` 等死分支残留且五个内置插件标识均有映射。
- [x] 2.2 改 `frontend/src/assets/main.css`：图片分支瓦片加 `has-image` 透明中性底覆盖，新增回退用 `.saml`（红色系）与 `.sms`（绿色系）渐变类；验证：构建后登录 CSS 产物含 `has-image` 规则，源码中渐变类仅在回退分支生效。
- [x] 2.3 在 `frontend/` 执行 `npm run build` 更新三端构建产物并检查差异；验证：`git status` 确认仅登录端产物（`host/identity-hub-sso-impl/src/main/resources/static/frontend/login`）发生预期变动，生成 JS 含取流端点与新占位映射。

## 3. 回归测试与运行态验收

- [x] 3.1 运行后端相关测试：`mvn -pl :identity-hub-sso-impl -am test -Dtest=LoginAuthenticationSourceIconTest -Dsurefire.failIfNoSpecifiedTests=false` 与管理端 `PluginConfigSchemaParserTest` 的默认图存在性用例；验证：两组测试全部通过。
- [x] 3.2 根目录执行 `mvn -q verify`；验证：输出无失败用例，Docker/MySQL 等环境依赖的跳过项单独记录，不视为通过。
- [x] 3.3 重新打包并重启 9001 完成运行态验收；验证：6 端点 curl 全 200，登录页截图逐项符合预期图片（密码橙钥匙、OIDC 地球、邮箱紫信封、SAML 红盾、短信绿气泡，同插件邮箱两实例共用信封图），并在浏览器拦截图标请求后确认 SAML 与短信回退占位互不相同。

## 4. 文档记账

- [x] 4.1 在 `docs/Bug修复跟踪.md` 登记 BUG-063（表格行 + 详情条目）：发现日期 2026-12-16、级别 Low、位置、现象与双层根因、修复方案、验证方式与结果、状态已修复，条目不含任何凭据；验证：文件检索确认 BUG-063 编号唯一且最大编号更新为 63。

## Workflow follow-up

- 实现与验收完成后归档本变更（`openspec archive`），确认新增登录页图标展示要求已正确吸收进主规格 `authentication-source-management`。
- 归档后校验主规格中回退占位按插件区分的要求完整保留。
