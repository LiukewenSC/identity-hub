# Proposal

## Why

插件默认图与认证源图标解析链已合入（`plugin-default-icons`），且主规格已要求登录页按公开取流端点展示自定义图或插件默认图、无图时回退占位；但当前运行的 starter jar 是合入前构建的旧包，内嵌插件 jar 无 `default-icon.png`、登录前端无取流代码，登录列表实际仍渲染旧版 emoji 回退，SAML 与短信认证源甚至共用同一 🔗 占位、无法区分。即使重建新包，前端回退映射仍按公开列表不存在的 `authType` 取值（SMS/EMAIL_CODE/WEBAUTHN 死分支）选择图标，且透明 PNG 渲染在与插件主色同色系的渐变底上会掩盖边缘，需一并修复使既有契约在登录页可观察地成立。

## What Changes

- 登录页认证源列表图片加载成功时，图标瓦片改用透明中性底展示图片自身颜色，不再使用插件主色渐变底（避免紫信封对紫底、绿气泡对绿底的同色掩盖）。
- 图片不可用（取流 404、报错或插件无默认图）时的占位回退改为按认证源所属插件标识 `authenticationPluginId` 选择：SAML 与短信验证码等内置插件各有可区分的占位图标及瓦片样式，未知插件保持通用占位；删除按 `authType` 的死代码分支（其取值只有 `INLINE`/`REDIRECT`）。
- 重新构建登录前端产物并重新打包 starter，前置核对包内插件默认图与登录前端取流代码、运行期逐项验证 6 个示例认证源的取流端点与页面渲染结果（旧包问题属运行产物未更新，靠重建与包内容核对关闭，不改后端解析链契约）。
- 在同一变更中按仓库记账规则登记 BUG-063 到 `docs/Bug修复跟踪.md`。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `authentication-source-management`：新增登录页认证源图标展示要求——图片成功渲染时以中性底呈现、无图占位必须按所属插件标识可区分；既有「自定义优先、插件默认兜底、皆无回退占位」解析链要求不变。

## Impact

- 代码：`frontend/src/components/AuthenticationPluginInstanceList.vue`（占位映射与图片分支样式类）、`frontend/src/assets/main.css`（瓦片底色）；登录构建产物 `host/identity-hub-sso-impl/src/main/resources/static/frontend/login` 随 `npm run build` 更新并入库。
- 接口：无新增或变更；继续使用公开端点 `GET /api/open/v2.0/public/login/authentication-source-icon/{authenticationPluginInstanceId}`、`LoginServiceImpl.resolveAuthenticationSourceIcon` 解析链与插件 `default-icon.png` 资源均不动（基线重建验证若失败则另行定位，不在本变更预设改动）。
- 数据与配置：无表结构、种子数据或配置变更。
