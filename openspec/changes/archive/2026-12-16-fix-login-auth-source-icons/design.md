# Design

## Context

动机见 proposal.md 的 Why。已核实的现状（2026-12-16）：后端公开取流端点
`GET /api/open/v2.0/public/login/authentication-source-icon/{id}` 与「自定义图优先、
插件默认图兜底」解析链已存在（`LoginAuthController`、`LoginServiceImpl.resolveAuthenticationSourceIcon`、
共享内核 `FileUtils.readClasspathResource` 已为相对位置补前导斜杠），8 个内置插件的
`default-icon.png` 资源齐备，当前前端源码已无条件渲染 `<img>` 并在失败时回退 emoji。
问题分两层：运行中的 starter jar 构建于合入之前，内嵌插件 jar 无默认图、内嵌登录
前端无取流代码；已提交的前端回退映射本身存在死分支且图片瓦片底色与图片主色同色系。

## Goals / Non-Goals

**Goals:**

- 重建并运行包含默认图资源与新登录前端的 starter，使登录列表 6 个示例认证源展示插件默认图（同插件实例共用默认图、以名称区分）。
- 图片不可用时占位按所属插件可区分，SAML 与短信验证码不再同图标。
- 图片成功渲染时瓦片为透明中性底，透明 PNG 自身颜色完整可见。

**Non-Goals:**

- 不改后端取流端点、解析链、插件默认图资源与列表响应契约；基线重建验证若失败，先停步定位，不在本变更预设后端改动。
- 不改管理端、门户的应用/认证源图标展示面，不引入图标字体或新依赖，不动表结构、种子与配置。

## Decisions

**决策 1：先基线重建验证，再改前端。**
先用当前 HEAD 重新打包并核对包内容（内嵌插件 jar 含 `default-icon.png`、内嵌登录 JS
含取流端点字符串），重启后对 6 个示例实例逐个 curl 取流端点（期望 200、`image/png`、
ETag 与仓库 PNG 的 SHA-256 一致）。理由：把「旧包未更新」这一运行层根因与前端代码
缺陷分开验证，避免改动后仍失败时无法定位层级。备选「先修前端再统一重建」被否决，
因为它把两个根因混在一次验收里。

**决策 2：回退占位以 `authenticationPluginId` 为准，实例标识仅作既有快捷兜底。**
`AuthenticationPluginInstanceList` 的 `iconClass`/`iconEmoji` 改为按插件标识映射：
password → 🔑、oidc → 🌐、email_code → ✉️、saml → 🛡️、sms_code → 📱，未知插件 → 🔗；
删除按 `authType` 的 SMS/EMAIL_CODE/WEBAUTHN 分支——公开列表的 `authType` 只有
`INLINE`/`REDIRECT`，这些分支不可达。保留既有 password/oidc 的实例标识快捷判断作为
兜底不改变行为；按插件标识为主是因为实例创建时必须选已加载插件，插件标识恒有值，
而按名称匹配对改名敏感。瓦片样式同步新增 `saml`（红色系）与 `sms`（绿色系）类供回退使用。

**决策 3：图片分支加 `has-image` 中性底，回退分支保留渐变底。**
外层 span 在图片分支（未标记加载失败）时附加 `has-image` 类，CSS 以透明底覆盖插件
渐变类；加载失败切回 emoji 时渐变底恢复。理由：透明 PNG 已自带颜色
（紫信封、绿气泡），同色渐变底会掩盖边缘；完全去掉渐变又会让 emoji 回退失去瓦片
识别度。备选「全量白底」被否决：卡片本身为白，透明即可，且不新增底色决策。

**决策 4：以运行时 curl + 页面截图为验收权威，不只依赖单测。**
既有 `LoginAuthenticationSourceIconTest` 用测试 classpath 上的桩插件验证解析链，
无法覆盖 Boot 嵌套 jar 的资源加载与真实包内容；因此验收包含包内容核对、6 端点
curl 与登录页截图，并用浏览器拦截图标请求单独验证回退占位可区分。

## Risks / Trade-offs

- [重建后端点仍 404：嵌套 jar 资源不可读、实例被禁用或插件未加载] → 基线步骤先行隔离；
  若发生，停止前端改动，按解析链门卫（启用状态、插件注册、资源读取）逐项定位，
 修复结论再回填本变更的 tasks 范围。
- [示例种子的 `email-code` 实例在种子脚本中默认禁用] → 验证前先确认目标库中该实例
  启用状态；禁用实例被正确排除在列表外且取流返回 404 是设计行为，不算失败。
- [浏览器缓存旧图片结果或旧哈希 JS] → 验证时硬刷新；`failedIcons` 按页面加载重置，
  并核对服务端下发登录资源哈希与仓库产物一致。
- [emoji 字形随操作系统渲染不同] → 回退可区分性按字形类别验收；主路径始终是 PNG 图片。
- [`npm run build` 同时重建三端产物] → 提交前检查 `git status`，仅预期登录端产物变动；
  其他端哈希文件无故变更时先查明原因，不盲目提交。

## Migration Plan

1. 基线重建：`mvn -q -DskipTests package`，包内容核对与 6 端点 curl 通过（或记录失败定位结论）。
2. 改 `AuthenticationPluginInstanceList.vue` 回退映射与图片分支类、`main.css` 瓦片底色，`npm run build` 更新登录产物并入库。
3. 后端相关测试与根目录 `mvn -q verify` 通过后重新打包，重启 9001，做 curl、截图与回退拦截验收。
4. 同一变更登记 BUG-063 到 `docs/Bug修复跟踪.md`（状态在验收后置为已修复）。

回滚：无数据迁移；代码层回滚为还原登录前端源码与产物、重新打包部署上一版本 jar，
端点与解析链未变，回滚不影响数据。
