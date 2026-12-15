# Proposal

## Why

系统目前没有任何文件上传能力：用户头像、应用图标/Logo 无处存放，前端只能用文字或 emoji 占位，后续 Excel 导入导出也会面临同样的问题。此前用户组织管理设计明确把文件存储排除在本期之外，现在需要一个统一、可信的文件存储地基：文件内容不直接对外暴露路径或 URL，业务方只通过文件 ID 在后端取流，由业务端点完成鉴权后再返回，这样才能避免路径穿越、任意文件访问和图片内容注入等问题。

## What Changes

- 新增宿主文件域两个模块，遵循现有 `-api`/`-impl` 物理分离：`identity-hub-file-api`（包 `com.cu.identityhub.host.file`，只承载服务契约、`Command`/`View`/错误定义等中立契约，不依赖 Spring/MyBatis）与 `identity-hub-file-impl`（承载服务实现、Entity/Mapper、三种存储后端适配与自动配置，仅 `identity-hub-starter` 可依赖）。
- 新增统一文件服务契约：业务方通过 `store` 写入流并获得文件 ID，通过 `read` 回调按文件 ID 消费内容流（流由服务打开并在回调后关闭，调用方不持有流归属），通过 `getMetadata` 做绑定校验，通过 `delete` 删除。契约只使用 `InputStream` 与纯值对象，不出现 `MultipartFile` 等 Web 框架类型。
- 新增按业务类型（`bizType`）的策略：每种业务类型（首期为 `user-avatar`、`application-icon`）声明允许的内容类型与大小上限，由文件服务统一执法；Excel 等后续业务只增加策略配置，不改文件服务代码。
- 新增三种可切换的存储后端，通过 `identity-hub.file.provider` 选择 `database`、`local` 或 `s3`，缺失或非法值拒绝启动，不静默回退：`database` 用 MySQL 存储小文件（元数据表 + 独立 Blob 表）；`local` 用操作系统文件目录（仅适合单实例开发）；`s3` 用 S3 兼容对象存储（MinIO、阿里云 OSS、AWS S3 同一套代码，服务端桶私有）。元数据行记录实际后端，切换仅影响新文件。
- 新增中央表 `file_object`（文件 ID 映射、原始文件名、嗅探后的 contentType、大小、sha256、storageKey、storageProvider、bizType、上传者、状态与毫秒时间戳，由 `relation/sql/schema.sql` 拥有）；`database` 后端另用 `file_blob` 表存内容。写入顺序为先写 Blob 成功后插元数据行，失败残留的孤儿 Blob 按最终一致方式回收（清扫任务为后续工作，本期只保证不产生悬空元数据引用）。
- 头像纵向切片：`ud_user` 增加 `avatar_file_id` 列；用户域在绑定头像时校验文件状态、`bizType` 与上传者归属，拒绝借用他人文件 ID 的绑定；portal 个人信息页由纯占位改为仅头像展示与更换（其余账号修改接口仍不开放）；portal/admin 提供业务端点完成上传接收与带鉴权的头像取流展示，位图内联返回并带 `nosniff` 与基于 sha256 的 ETag。
- 图标同构接入：`application_plugin_instance` 增加宿主字段 `icon_file_id`（与既有 `requireSecondAuth`、`systemId` 同级，不进入插件私有配置）；admin 应用管理提供图标上传/绑定与取流端点，portal 应用列表在有图标时展示图标、无图标时回退现状展示。
- 第一期类型策略只允许位图（png/jpeg/webp），SVG 不纳入（内联 SVG 存在同源脚本注入面，后续单独评估）；危险内容类型（html、js、可执行文件等）一律拒绝。
- 文件服务本身不暴露任何 HTTP 端点，不生成公开或预签名 URL；所有上传接收与下载返回都由业务 Controller 完成，文件服务只提供后端流访问。
- 本变更不实现证书相关功能：不接受证书文件上传，不存储任何私钥/PFX 材料（签名密钥继续走既有持久存储）。Excel 只预留 `bizType` 策略契约，不实现导入导出业务。

## Capabilities

### New Capabilities

- `file-storage`: 统一文件存储能力 —— 文件写入/读取/元数据/删除契约、按 bizType 的类型与大小策略、内容嗅探与校验、三种存储后端（database/local/s3）的选择与契约一致性、元数据表与存储键的安全规则，以及「文件服务不直接对外暴露访问端点」的边界。

### Modified Capabilities

- `module-structure`: 宿主域由六个增加为七个（新增 `file` 域），同步更新家族划分、api/impl 分离、包根对齐（`host.file`）与 impl 禁令清单中对文件域的表述。
- `user-management`: 用户资料增加头像文件引用（`avatarFileId`），规定头像绑定的归属与类型校验、更换时旧文件处理，以及头像引用在管理视图中的返回方式；原有需求不改变。
- `application-plugin-instance-management`: 应用实例增加宿主字段 `iconFileId`（创建/更新/列表/详情可读写，不泄露插件配置的既有约束保持不变），内部系统应用遵循既有禁止编辑约束。
- `user-portal`: 个人信息页由「仅占位、不得提供修改类操作」收窄修改为允许头像展示与更换，其余账号信息修改仍不开放；门户显著位置展示当前用户头像（无头像时回退现状）；应用列表在应用配置了图标时展示图标。

> 说明：`database-baseline` 与 `runtime-baseline` 的既有需求不变化，本变更只是新增表与配置时遵守它们（雪花主键、毫秒时间戳、无外键、环境变量注入密钥），故不列为 Modified。

## Impact

- 新增模块：`host/identity-hub-file-api`、`host/identity-hub-file-impl`，并登记到 `host/pom.xml` 聚合与 `identity-hub-starter` 的依赖（impl 仅 starter 可依赖，自动满足 Enforcer 通配禁令）。
- 修改模块：`identity-hub-user-directory-api/-impl`（头像引用与绑定校验）、`identity-hub-application-api/-impl`（图标宿主字段）、`identity-hub-admin-web`（用户头像维护、应用图标上传与取流端点）、`identity-hub-portal-web`（头像上传/取流端点、应用列表图标展示）、前端三端中的 portal 个人信息页与 admin 用户/应用管理页（上传组件与展示）。
- 数据库：`relation/sql/schema.sql` 新增 `file_object`、`file_blob` 表，`ud_user` 与 `application_plugin_instance` 各增加一列文件引用；无结构变更脚本外的新增迁移机制（开发期直接删库重建，遵守既有基线）。
- 配置：新增 `identity-hub.file.provider` 及各后端配置（local 目录、s3 endpoint/region/bucket 与经环境变量注入的访问密钥）；生产 profile 下 `local` 后端的处理在设计中明确（倾向拒绝启动）。
- 依赖：S3 SDK 只落在 `identity-hub-file-impl` 的 pom；内容类型嗅探实现只在 file-impl 内，不上提 core；file-api 不新增框架依赖。
- 构建与规范同步：`module-structure` spec、AGENTS.md、`conventions/共享内核规范.md` 中枚举六个宿主域的表述同步增加文件域；file-api/file-impl 自带 ArchUnit 边界测试。
- 测试：三种后端共用一套契约测试（database 用真实 MySQL 的 `MySqlTestSchema`、local 用临时目录、s3 用 MinIO Testcontainers）；无 Docker 跳过不视为通过，与既有契约测试口径一致。
- 不影响：登录流程、协议端点、插件契约与既有 HTTP 路径/JSON 字段；新字段为增量添加。
