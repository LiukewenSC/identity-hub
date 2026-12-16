# Tasks

## 1. 插件契约与默认图资源

- [x] 1.1 在 `AuthenticationPlugin` 增加 `defaultIconLocation()` 默认方法（按 `META-INF/authentication-plugin/{pluginId}/default-icon.png` 约定，允许覆盖），并补契约测试断言默认位置与覆盖值；验证：`mvn -pl :authentication-plugin-core test` 通过且既有插件测试无回归。
- [x] 1.2 在 `ApplicationPlugin` 增加同形 `defaultIconLocation()` 默认方法并补契约测试；验证：`mvn -pl :application-plugin-core test` 通过。
- [x] 1.3 制作 6 张通用特征默认图（512×512 透明 PNG、统一风格：password 钥匙、oidc 地球连接、saml 盾牌断言、email-code 信封、sms-code 手机短信、oauth2 令牌圆币），放入 8 个插件位置（OIDC 与 SAML 图各一份用于认证与应用两侧，路径见 design 决策 5）；验证：逐文件校验 PNG 魔数、尺寸与落位路径清单一致，且未使用带商标或署名义务的官方 Logo。
- [x] 1.4 为 8 个内置插件补资源存在性断言（在既有 schema 加载测试旁，断言各插件 `defaultIconLocation()` 资源可读且嗅探为 png）；验证：对应宿主测试类通过。

## 2. 认证源自定义图标：表结构、文件策略与域服务

- [x] 2.1 `relation/sql/schema.sql` 的 `authentication_plugin_instance` 新增 `icon_file_id BIGINT NULL`，并同步认证域 Entity/Bo/Mapper/仓储映射；验证：`mvn -pl :identity-hub-authentication-impl -am test` 通过，且种子脚本执行后新列存在且既有种子实例该列为空。
- [x] 2.2 在 `identity-hub-authentication-api` 新增 `AuthenticationIconBizType` 常量，`FilePolicyResolver` 内置策略名单增加 `authentication-icon`；验证：`FilePolicyResolverTest` 新增用例断言该业务类型解析到默认位图策略且名称拼写与常量一致。
- [x] 2.3 认证实例管理服务增加图标引用设置/清除（校验文件存在、就绪、业务类型，失败不改变既有引用；替换成功删除旧文件），与应用域既有图标逻辑同构；验证：域服务单测覆盖设置成功、业务类型不符拒绝、文件不存在拒绝、清空成功，全部通过。

## 3. 取流端点、解析链与 Resp 收敛

- [x] 3.1 管理端认证源图标三件套：上传绑定、清除并删文件、取流（自定义优先、插件默认兜底、无图 404），受管理会话与 `authentication-source` 操作权限保护并写审计；验证：管理端测试覆盖上传绑定后详情带引用、清除后取流回退默认图、无会话拒绝、无效文件拒绝且引用不变。
- [x] 3.2 管理端应用既有图标取流改为解析链兜底（自定义 → 插件默认 → 404），上传/清除行为不变；验证：既有 `AdminFileControllerTest` 更新后覆盖自定义优先、默认兜底、两者皆无 404 三种情形并通过。
- [x] 3.3 门户应用图标取流改为解析链兜底，准入判定先行，未准入与无图统一 404；验证：`PortalApplicationListTest` 更新后覆盖准入用户无自定义图时得到默认图、未准入用户即使存在默认图也得到 404。
- [x] 3.4 登录公开面新增取流端点 `GET /api/open/v2.0/public/login/authentication-source-icon/{authenticationPluginInstanceId}`，门卫为实例已启用且插件已加载，解析链同上，`GET` 请求不依赖 CSRF 头；验证：控制器/服务测试覆盖已启用实例返回自定义与默认图、已禁用返回 404、插件未加载返回 404、无图返回 404。
- [x] 3.5 Resp 收敛：`PortalApplicationResp` 与 `ApplicationPluginInstanceSummaryResp` 移除 `iconFileId`，认证源管理详情新增 `iconFileId`，`AuthInfoResp` 与认证源列表不加字段；验证：全仓编译通过且相关测试更新通过，代码检索确认列表代码路径不再引用已移除字段。

## 4. 前端三端展示

- [x] 4.1 登录页：`AuthenticationPluginInstanceList` 无条件渲染实例图片（URL 指向公开取流端点），加载失败时隐藏图片并回退既有 emoji 占位，一步与二步共用同一行为；验证：`npm run build` 成功，浏览器中带默认图的认证源显示图片、取流失败项显示 emoji 且仍可点击选择。
- [x] 4.2 管理端：认证源列表（表格与卡片）与应用列表改为经取流端点渲染有效图片（卡片用既有 `iconUrl` 入参并补加载失败隐藏）；认证源表单与详情新增图标区（上传、清除、预览当前生效图，无自定义时预览插件默认图），与应用表单体验一致；验证：`npm run build` 成功，管理端两类列表显示默认图，认证源上传/清除后预览即时切换。
- [x] 4.3 门户：应用列表项改为经取流端点无条件渲染图片，失败时隐藏图片只剩名称与插件类型文字；验证：`npm run build` 成功，门户中无自定义图的应用显示插件默认图，断网取图失败时列表文字照常展示。
- [x] 4.4 三端构建产物入库：构建输出写入各自 `src/main/resources/static/frontend/{login,admin,portal}` 且无手工修改生成文件；验证：`git status` 确认变更仅含源码与三端构建产物，产物目录内容与本地构建一致。

## 5. 文档与全量校验

- [x] 5.1 在 README 插件配置章节补充默认图约定（位置、格式、降级规则）与 OIDC/SAML/OAuth2 不使用官方 Logo 的理由；验证：文档与 design 决策 1、5 表述一致。
- [x] 5.2 全仓校验：根目录执行 `mvn -q verify` 通过；Docker/MySQL 等环境依赖的跳过项在报告中明确标注，不视为通过；验证：输出无失败用例，跳过清单已记录。
- [x] 5.3 本地联调验收：删库重建后启动 starter，逐项确认登录页（一步/二步）显示插件默认图、管理端认证源上传自定义图后各列表改显自定义图、清除后恢复默认图、门户应用列表显示默认图；验证：四项均可观察到预期图片且列表数据在图片不可用时仍完整。

## Workflow follow-up

- 评审通过后归档本变更（`openspec archive`），并校验归档后的 5 个主 spec 已正确吸收 delta。
- 归档时确认 6 张默认图的来源与许可结论已在 design 中留痕，不引入新的官方 Logo 素材。
