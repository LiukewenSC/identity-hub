# Design

## Context

仓库目前没有任何上传链路：`ud_user` 无头像列，`application_plugin_instance` 无图标列，门户个人信息页是占位页。本设计的约束来自既有基线：宿主域必须 `-api`/`-impl` 物理分离且 impl 只由 starter 装配（`module-structure` spec）；表结构只由中央 `relation/sql/schema.sql` 拥有、雪花主键、毫秒时间戳、无外键（`database-baseline` spec）；缓存/MQ 已确立的「配置显式选择实现、缺失或非法拒绝启动、故障 fail-closed 不静默回退、同一套契约测试」模式（`cache-abstraction`、`mq-abstraction` spec）；前端构建产物直接写入各模块静态目录。需求全文见本变更的 specs，动机见 proposal.md。

## Goals / Non-Goals

**Goals:**

- 落地宿主域 `file` 的两个模块与统一契约：`store`（写流）、`read`（按 ID 回调取流）、`getMetadata`（绑定校验）、`delete`（删除），契约零框架依赖。
- 三种后端（database/local/s3）同一契约、同一套契约测试；按行记录的后端使切换配置只影响新文件。
- 头像与图标两个纵向切片完整可用：域列、绑定校验、业务上传与取流端点、前端展示与更换。

**Non-Goals:**

- 证书上传/导入、任何私钥材料存储；Excel 导入导出业务（只预留 bizType 策略机制）。
- 文件服务自身的 HTTP 端点、公开 URL、预签名 URL、Range 断点续传、分片上传、图片裁剪/缩略图、病毒扫描。
- 孤儿 Blob 的定期清扫任务（本期只保证不产生悬空元数据；孤儿 Blob 不可被任何 ID 读取，后续单独变更补清扫）。
- SVG 头像/图标。

## Decisions

### 1. 模块归属：宿主域 file（两模块），不进 core

选 `identity-hub-file-api`（包 `com.cu.identityhub.host.file`）+ `identity-hub-file-impl`，与 audit 等宿主域同构。理由：本能力带持久化元数据表和状态语义，是域服务而非纯 SPI；且共享内核规范要求进 core 的内容必须先证明「两个以上模块需要或属基础契约」，当前消费方全部在宿主侧。备选的平台模式（SPI 进 `core.file` + 单 impl 模块，照 cache/mq）被否决：它会让元数据服务寄居在一个没有表的平台模块里，且插件目前没有直接消费证据；将来出现插件消费方时，把存储 SPI 提升进 core 即可（开发期无兼容负担）。

两个模块沿用准入清单：file-api 只依赖 `identity-hub-core`（若契约需要 Jackson 注解则与各域 api 保持一致的做法）；file-impl 在 leaf pom 本地声明 Enforcer 通配禁令 `identity-hub-*-impl`（新模块自动被其它模块的同名禁令覆盖），自带 ArchUnit 测试（禁止暴露 internal/entity/mapper、禁止被非 starter 模块依赖的包级检查），经 `META-INF/spring/...AutoConfiguration.imports` 自注册并登记到 starter pom（含 MapperScan 只在 impl 内）。

### 2. 对外契约形状：纯值对象 + InputStream，不出现框架类型

file-api 定义：

- 服务接口（命名与各域风格对齐，如 `FileManagement` 或 `StoredFileService`，实现期按域内惯例定名）：`store(StoreFileCommand)`、`read(long fileId, FileStreamConsumer)`、`getMetadata(long fileId)`、`delete(long fileId)`。读取用回调而非返回流：流由服务打开、在消费者回调返回后由服务关闭（try-with-resources），调用方拿不到流所有权，从根上避免忘记关流泄漏连接；消费者的 IOException 原样上抛，存储打开失败才包装为存储故障。
- `StoreFileCommand`：内容流、`originalName`、`bizType`、`uploadedBy`，以及可空的声明大小提示（仅作提示，不作裁决依据）。
- `StoredFileView`：雪花 ID（`@JsonLongString`）、消毒后的展示名、嗅探后的 `contentType`、`sizeBytes`、`sha256`、`bizType`、`uploadedBy`、`storageProvider`、`createdAt`。不含存储键与任何地址。
- `FileStreamConsumer`：读取回调，入参为文件元数据视图与服务打开的内容流，均仅在回调期间有效（元数据进回调是因为消费逻辑常需文件名/类型/大小，避免二次查询；`read` 因此返回 void）。
- `FileErrors` 错误常量集：不存在、超限、类型不符、业务类型未配置策略、存储失败、后端不可用等，与各域 `*Errors` + `ErrorDefinition` 的现有模式一致。

`MultipartFile` 只允许出现在 admin/portal 的 Controller 层，域服务与文件契约都不接触它。

### 3. 写入管线：先落临时文件，边写边算，再分发到后端，最后登记元数据

一次 `store` 的固定顺序：

1. 按 `bizType` 查策略（上限与允许类型），无策略直接拒绝。
2. 把入参流落到临时文件，同时累计实际字节数、计算 sha256、留存前 16 字节用于嗅探；超过策略上限或超过 database 后端上限（见决策 5）立即中止并删除临时文件。
3. 以魔数嗅探判定 contentType（手写小表：PNG/JPEG/WebP 等 magic bytes，只在 file-impl 内），不在允许集合内拒绝。客户端声明类型与扩展名不参与判定。
4. 生成雪花文件 ID 与存储键 `files/{yyyy}/{MM}/{dd}/{fileId}`，把临时文件送入当前激活后端。临时文件在 `finally` 中删除。
5. Blob 成功后插入元数据行（状态就绪）。插行失败时尽力删除刚写入的 Blob 并记录告警；失败残留的孤儿 Blob 因存储键随机且无元数据行，不可被任何文件 ID 读到，留待后续清扫变更处理。

先落临时文件的理由：入参流长度未知（S3 PutObject 需要长度信息）、嗅探与摘要需要边读边算、策略上限需要实际计数，三者统一在落盘阶段完成，后端适配只需面对「已知的本地文件」这一简单输入。代价是多一次本地磁盘I/O 与临时空间占用，v1 文件以图片与未来 Excel 为主、策略上限在 MB 量级，可接受。

存储键只含日期与雪花 ID（纯安全字符），不嵌入任何用户信息；local 后端解析路径后必须再校验位于根目录内（纵深防御）。

### 4. 存储后端抽象在 impl 内部，读取按行分发

file-impl 内部定义包级存储 SPI（不进 api、不进 core）：按存储键 `put/get/delete`，以本地临时文件为输入、以 `InputStream` 为输出。三个实现：

- `database`：内容写 `file_blob` 表。大小硬上限单独配置（默认 10 MiB，与策略上限取小者），超出按超限拒绝；读出用流式查询避免整载进内存时按实现可行性决定，v1 上限下整载可接受。
- `local`：根目录由 `identity-hub.file.local.base-path` 配置，按存储键分级目录存放；写入用临时文件 + 原子重命名；启动（作为激活后端时）校验目录可创建可写。单实例语义，生产 profile 拒绝启用（镜像 cache 的 memory 拒绝规则）。
- `s3`：AWS SDK v2 的 S3 客户端，只落 file-impl 的 pom（版本在本模块 pom 显式声明）。endpoint/region/bucket 与访问密钥经配置与环境变量注入；自建端点默认开启 path-style。桶须预置为私有，代码不负责建桶。

激活后端只决定新写入去向。读取按元数据行的 `storage_provider` 分发到对应适配器（database/local 适配器可随时构造，s3 客户端懒构建），因此切换 `provider` 配置后旧文件仍可读；若对应适配器不可用则按存储失败显式报错，不回退其它后端。配置校验在启动期完成：provider 缺失/非法拒绝启动；激活后端为 s3 时缺 bucket 或凭据拒绝启动；激活后端为 local 时在生产 profile 拒绝启动并校验目录。

### 5. 表结构

- `file_object`：`id` BIGINT 主键（雪花）、`storage_key` VARCHAR(255) 唯一、`storage_provider` VARCHAR(32)、`original_name` VARCHAR(255)、`content_type` VARCHAR(128)、`size_bytes` BIGINT、`sha256` CHAR(64)、`biz_type` VARCHAR(64)、`uploaded_by` BIGINT、`status` TINYINT（0 就绪、1 已删除，预留扩展）、`create_time`/`update_time` BIGINT 毫秒。索引：唯一键 `storage_key`，普通键 `(status, create_time)` 供后续清扫。
- `file_blob`：`file_id` BIGINT 主键、`content` LONGBLOB、`create_time`/`update_time`。不设外键（基线要求）。
- `ud_user` 增加 `avatar_file_id` BIGINT NULL；`application_plugin_instance` 增加 `icon_file_id` BIGINT NULL。不设外键，引用完整性由域服务校验（与基线一致）。
- 删除语义在行上落地：先把 `status` 置已删除并过滤掉一切后续读取，再删物理内容，删成功后删除元数据行；物理删除失败时保留已删除行待清扫，调用方已得到「删除」结果但日志告警。重复删除命中已删除行按不存在报错（与 spec 一致）。

### 6. 业务策略与 bizType

策略以配置声明：`identity-hub.file.policies.<bizType>.max-size-bytes` 与 `.allowed-content-types`。首期内置两条默认策略（写在 file-impl 配置类默认值或 starter 配置中，实现期定其一并保持一致）：`user-avatar`、`application-icon`，均为 png/jpeg/webp、上限 5 MiB。database 后端另受其自身上限约束。未知 bizType 拒绝写入（spec 已定）。Excel 等将来业务只需新增策略条目即可复用全部管线。

### 7. 头像与图标的绑定与端点

- 绑定校验在域服务内完成（user-directory 的 `UserManagement`、application 的实例管理服务），它们依赖 file-api 的 `getMetadata`：存在且就绪、bizType 匹配、头像类要求 `uploadedBy == 目标用户` 或操作者为管理员、图标类要求上传者为执行配置的管理员上下文（最终以实现期会话主体为准，写入 spec 的是结果语义）。绑定失败不改原引用。
- 头像更换在用户行更新成功后删除旧文件：域服务在事务提交后尽力调用 `delete`，失败只告警不回滚（旧文件成为孤儿由清扫兜底），顺序与语义在实现注释中写明「为什么」。
- 端点沿用现有前缀习惯（实现期按各 Controller 既有风格确认）：上传接收在 portal 的当前用户头像端点与 admin 的用户头像/应用图标端点，均为 multipart 并先做会话校验；取流端点为 admin 的用户头像、portal 的用户头像与已授权应用图标、admin 的应用图标预览。取流响应头统一由业务层写：位图内联、`X-Content-Type-Options: nosniff`、`ETag` 取 sha256 并支持条件请求。portal 应用图标端点必须先确认该应用在当前用户的准入列表内（列表过滤不是安全边界，端点内仍须做判定）。
- 应用图标作为宿主字段进入创建/修改命令与查询视图（与 `systemId` 模式一致）；内部系统应用的修改被拒规则自动覆盖 `iconFileId`。

### 8. 前端

- portal：个人信息页展示头像与「更换头像」（ElUpload），无头像回退文字；应用列表有图标时请求业务取流端点展示、无图标回退现状。
- admin：用户管理列表/编辑展示头像并可上传更换；应用管理表单增加图标上传与列表图标展示、详情可清空。
- 列表接口相应增加 `avatarFileId`/`iconFileId` 字段（雪花按字符串），前端只拼业务端点路径，不接触存储地址。

### 9. 测试策略

镜像 cache/mq 的契约测试做法：file-impl 内一份共享契约测试基类（覆盖保真读写、摘要与大小、策略超限、类型伪装拒绝、不存在与删除语义、嗅探结果），三个后端各以自己的夹具运行同一基类——database 用 `MySqlTestSchema` 真实 MySQL，local 用临时目录，s3 用 MinIO Testcontainers（无 Docker 时按既有约定 `disabledWithoutDocker` 跳过且报告中标记，不视为通过）。另加：域层绑定校验测试（借用他人文件、错误 bizType、更换删旧文件）、端点层测试（未登录拒绝、图标端点未准入拒绝、响应头与 ETag）、ArchUnit 边界测试与 Enforcer 校验（`mvn -pl :identity-hub-file-impl -am verify` 及消费方编译依赖检查）。

## Risks / Trade-offs

- [临时落盘占用磁盘与空间] → 策略上限先行计数，超限即删临时文件；临时目录用系统临时盘并在 `finally` 清理。local 后端与临时盘同卷时为额外拷贝，可接受。
- [database 后端的大 Blob 拖垮 MySQL] → 独立硬上限（默认 10 MiB）与策略上限取小，文档明确该后端只适合小文件；`max_allowed_packet` 在部署说明中提示。
- [S3 SDK 版本与 MinIO/OSS 兼容差异] → 只使用最基础的 Put/Get/Delete 与 path-style 兼容模式；契约测试用 MinIO 实测，OSS 侧以 S3 兼容端点为前提在联调时验证。
- [孤儿 Blob 与已删除行累积] → 本期不做清扫，但存储键随机、无元数据行不可达；`(status, create_time)` 索引为后续清扫变更预留。
- [雪花文件 ID 可枚举] → 安全边界明确不依赖 ID 不可猜：元数据不外泄存储键，业务端点逐个做归属/准入判定，绑定校验上传者（spec 分别定死）。
- [魔数嗅探覆盖面有限] → 本期策略类型只有三种位图，嗅探表按此范围实现并写明不支持即拒绝；Excel 等新类型将来随策略扩表，不改变语义（仍是「嗅探为准」）。

## Migration Plan

- 开发期无数据迁移：按既有基线修改 `schema.sql` 后删库重建（`scripts/db-init.sh`），不做增量迁移脚本。回滚 = 还原代码与 `schema.sql` 后重建库；已上传文件随库重建一并消失（开发期可接受，本期无生产数据）。
- 存储后端切换不需要停机：改 `identity-hub.file.provider` 重启生效，旧文件按行分发读取；如需真正搬迁内容，用后续运维手段逐个搬 Blob 并翻转 `storage_provider`（工具化不在本期）。

## Open Questions

- 孤儿 Blob 与已删除行的清扫采用定时任务还是运维手动触发——延后到清扫变更时定，不影响本期 spec 与管线。
- database 后端读取是否需要真正的流式游标——本期上限下整载可接受，实测后决定是否优化。
- 内置策略的最终数值（5 MiB）与阈值配置写在 impl 默认值还是 starter 配置文件——实现期按仓库配置惯例选一即可，不改变契约。
