# Design

## Context

见 proposal.md 的 Why。现状要点：应用实例已有自定义图标全套（列、上传/清除/取流、管理与门户两面）；认证源实例无图标字段；两个插件 SPI 只有展示名与 schema 资源声明；登录页用硬编码 emoji。文件存储已有位图策略（png/jpeg/webp、5 MiB、魔数嗅探、拒绝 SVG/HTML）与按实例取流、`ImageFileResponses` 条件请求（ETag）范式。

## Goals / Non-Goals

**Goals:**

- 两类插件都能随 JAR 声明一张默认图，宿主以与 schema 声明同形的方式读取并降级。
- 认证源实例获得与应用实例对等的自定义图标宿主字段与管理操作。
- 四个展示面（登录页一／二步、管理端认证源、管理端应用、门户）以独立取流端点展示“自定义优先、插件默认兜底”的有效图片，图片故障不影响列表数据与流程。

**Non-Goals:**

- 通知插件默认图（`NotificationPlugin` 不在本次范围，通知源无面向最终用户的展示面）。
- 管理端插件目录的默认图预览字段（创建实例表单不预览插件默认图；实例列表与详情的取流预览已覆盖管理需要）。
- 运行时更换插件默认图（默认图随插件 JAR 发布，变更需重新构建部署）。
- SVG 默认图或自定义图标（与文件存储位图口径保持一致）。

## Decisions

### 决策 1：默认图随插件 JAR 经 SPI 默认方法声明，仿 schema.json

在 `AuthenticationPlugin` 与 `ApplicationPlugin` 增加默认方法 `defaultIconLocation()`，默认按 `META-INF/authentication-plugin/{pluginId}/default-icon.png`、`META-INF/application-plugin/{pluginId}/default-icon.png` 约定，与既有 `configSchemaLocation()` 同形，插件可覆盖。宿主经插件注册表拿到插件 Bean 后，用其类加载器读取资源并按魔数嗅探校验（仅 png/jpeg/webp）；读不到或嗅探不符即视为无默认图。宿主只按 SPI 接口与不透明字节工作，不依赖任何具体插件实现类，与既有 schema 目录读取（`PluginConfigSchemaCatalog`）同模式，不新增编译期例外。

备选（已否决）：按插件存文件存储（插件不是 DB 实体，需新映射表且要定义插件级写权限）；前端按插件标识硬编码（现状，新增插件不自动生效）。

### 决策 2：解析链收进取流端点，列表 Resp 不带图片信息

取流端点按“自定义 → 插件默认 → 404”解析，前端无条件渲染 `<img>` 并以失败回退收尾。代价是插件无默认图且实例无自定义图时每项发一次 404 请求，接受（内置插件全配图后该情形只剩第三方缺图插件）。

据此收敛 Resp：门户 `PortalApplicationResp` 与管理端 `ApplicationPluginInstanceSummaryResp` 移除 `iconFileId`，`AuthInfoResp`、`AuthenticationSourceSummaryResp` 不新增字段；管理详情 Resp（应用已有、认证源新增）保留 `iconFileId` 供表单区分“已绑自定义图／空引用（展示默认图）”。

备选（已否决）：Resp 返回已解析 `iconUrl` 或 `iconSource` 枚举——前者推翻前端拼 URL 的存量模式，后者让前端重复端点已承担的解析逻辑。

### 决策 3：取流端点按面隔离，路径对齐存量

- 管理端认证源：`POST|DELETE|GET /api/admin/v1/authentication-sources/{instanceId}/icon`（仿应用侧三件套，`@AdminFunction(function="authentication-source", operation=update/read)`，上传/清除写审计）。
- 管理端应用：既有 `GET /api/admin/v1/application-plugin-instances/{instanceId}/icon` 改为解析链兜底。
- 门户：既有 `GET /api/portal/v1/applications/{instanceId}/icon` 改为解析链兜底，准入判定仍在服务层先行，未准入与无图统一 404。
- 登录公开面：新增 `GET /api/open/v2.0/public/login/authentication-source-icon/{authenticationPluginInstanceId}`，无登录态要求（`<img>` 无法带请求头），服务层门卫为“实例存在且已启用、插件已加载”才放行，其余统一 404；该端点是公开面纯展示取流，不校验登录态阶段与白名单，图标本身是公开素材，启用门卫保证禁用实例不外泄。

每面服务复用既有范式：自定义图走文件服务取流（`ImageFileResponses` 条件请求）；插件默认图为部署期不变字节，以内容哈希作 ETag 支持条件请求。前端展示 URL 不再带 `?v=` 破缓存（改由 ETag 协商），管理表单预览已知 `iconFileId` 时可继续带版本参数。

### 决策 4：认证源自定义图镜像应用侧既有实现

- 表：`authentication_plugin_instance` 新增 `icon_file_id BIGINT NULL`，Bo/Entity/Mapper 同步加字段（与应用表同形）。
- 业务类型：认证域常量 `AuthenticationIconBizType.AUTHENTICATION_ICON = "authentication-icon"`（置于 `identity-hub-authentication-api` 的 domain 包，仿 `ApplicationIconBizType`）；文件策略内置默认名单增加该值（`FilePolicyResolver` 现有内置名单为硬编码两项，同步加一项），仍为 png/jpeg/webp、5 MiB。
- 管理侧：鉴权后写文件服务（bizType=authentication-icon）再绑定引用、绑定成功删旧文件、清除时删文件，与应用侧 `ApplicationPluginInstanceAdminService.uploadIcon/clearIcon` 同构；域服务校验文件就绪与业务类型，不匹配拒绝且不改既有引用。创建/修改的 JSON 命令不加图标字段，图标只经专用上传/清除端点维护（认证源无系统应用保护概念，无此项拒绝逻辑）。

### 决策 5：内置默认图为通用特征图标，6 图 8 位

按插件特征制作 512×512 透明 PNG（同一风格、体积小）：password 钥匙、oidc 地球连接（认证/应用共用一份文件内容）、saml 盾牌断言（共用）、email-code 信封、sms-code 手机短信、oauth2 令牌圆币。避开官方 Logo：OpenID Logo 受 OIDF 商标政策限制非被许可方使用，OAuth Logo 是 CC BY-SA 入仓带署名义务，SAML 无官方 Logo 且 OASIS 草案图带回链条件。资源落位见 tasks，按 `META-INF/<种类>-plugin/{pluginId}/default-icon.png` 与各插件既有 `schema.json` 同目录。

## Risks / Trade-offs

- [第三方插件未配默认图且实例无自定义图时列表产生 404 噪声] → 接受；浏览器仅隐藏图片回退占位，日志层面端点 404 为预期内响应，不按异常记录。
- [公开取流端点可被遍历已启用实例图标] → 图标为公开展示素材且列表面本就向登录流程展示同批实例；禁用/未加载一律 404，不泄露配置类信息。
- [默认图魔数合法但图片本身损坏] → 嗅探只验类型头，损坏位图由浏览器渲染失败走前端回退，与自定义图同一兜底路径。
- [移除 `iconFileId` 的两个列表 Resp 字段] → 二者均为本仓内部契约（门户/管理前端同步改），无外部消费；构建与测试全量覆盖。
- [默认图更换需重建插件 JAR] → 与 schema 发布方式一致，接受；运行时可换需求出现时再另立项。

## Migration Plan

- 数据库为开发期基线：`schema.sql` 加列后删库重建，种子实例图标引用为空、自动回退默认图，无数据迁移。
- 无配置变更；文件策略内置名单随代码发布。
- 回滚 = 代码与前端构建产物整体回退；新增列无代码读取时无害，删库重建即清除。
