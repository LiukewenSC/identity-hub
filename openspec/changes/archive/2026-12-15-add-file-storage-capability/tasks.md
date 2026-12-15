# Tasks

## 1. 模块地基与契约

- [x] 1.1 新建 `identity-hub-file-api` 模块（parent=`identity-hub-host`、包 `com.cu.identityhub.host.file`、只依赖 core），包含文件服务接口、`StoreFileCommand`、`StoredFileView`、`FileStreamConsumer` 与 `FileErrors`；验证：`mvn -pl :identity-hub-file-api validate` 通过且依赖树无 Spring/MyBatis
- [x] 1.2 新建 `identity-hub-file-impl` 模块骨架（Enforcer 通配禁令、ArchUnit 边界测试、自动配置 imports 占位），登记到 `host/pom.xml` 与 `identity-hub-starter` pom；验证：`mvn -pl :identity-hub-file-impl -am validate` 通过，非 starter 模块编译依赖中无 file-impl
- [x] 1.3 同步模块结构文档口径：AGENTS.md 与 `conventions/共享内核规范.md` 中「六个宿主域」表述增加 file 域；验证：grep 全仓「六个宿主域」无遗漏表述（归档时 spec 本体随 delta 生效；实测该枚举仅存在于 README 模块树，已同步）

## 2. 持久化与三后端实现

- [x] 2.1 在 `relation/sql/schema.sql` 新增 `file_object`、`file_blob`，`ud_user` 加 `avatar_file_id`、`application_plugin_instance` 加 `icon_file_id`（雪花/毫秒/无外键）；验证：对空 MySQL 执行 `scripts/db-init.sh` 两次均成功且表结构与基线一致（本机无 bash，以 mysql 客户端对临时库连续执行 schema.sql 两次 + data.sql 一次验证幂等，临时库已删除）
- [x] 2.2 实现 Entity（`*Entity`）与 Mapper、`file_object`/`file_blob` 仓储，收进 impl 的 `internal` 包；验证：file-impl 的 MyBatis 冒烟测试用真实 MySQL 插入并读回一行元数据
- [x] 2.3 实现写入管线：临时落盘、实际字节计数、sha256、魔数嗅探（png/jpeg/webp）、按 bizType 策略裁决、存储键生成与元数据后置登记；验证：单测覆盖超限中止、伪装类型拒绝、路径穿越文件名消毒、SVG/HTML 拒绝
- [x] 2.4 实现 `database` 与 `local` 适配器及按行 `storage_provider` 分发读取、删除的失效顺序；验证：单测/集成测试覆盖落库读回、本地目录读写、删除后不可读、路径逃逸拦截
- [x] 2.5 实现 `s3` 适配器（AWS SDK v2 只入 file-impl pom；endpoint/region/bucket/凭据走配置与环境变量；自建端点 path-style）及懒构建；验证：以 MinIO 或 mock S3 端点完成一次 put/get/delete 冒烟，凭据不出现在日志中
- [x] 2.6 实现配置绑定与启动校验：`identity-hub.file.provider` 缺失/非法拒绝启动、s3 激活缺 bucket/凭据拒绝启动、prod profile 下 local 拒绝启动、local 目录可写校验；验证：file-impl 配置测试覆盖上述拒绝路径
- [x] 2.7 在 README 配置章节登记 `identity-hub.file.*` 配置与环境变量、三种后端适用边界；验证：文档中的变量名与代码注解逐一对齐

## 3. 契约测试

- [x] 3.1 编写共享文件存储契约测试基类（三后端同一套用例：保真读写、摘要与大小、策略拒绝、删除语义、不存在处理、错误不含内容与凭据）；验证：基类不引用任何后端专有类型
- [x] 3.2 接入三后端夹具运行契约：database 用真实 MySQL（`MySqlTestSchema`）、local 用临时目录、s3 用 MinIO Testcontainers（无 Docker 标记跳过不算通过）；验证：`mvn -pl :identity-hub-file-impl test -Dtest=*Contract*` 三后端全部通过或明确标记跳过原因

## 4. 头像纵向切片

- [x] 4.1 user-directory：`ud_user` 读写模型与 `UserView` 增加 `avatarFileId`（可空、雪花字符串），新增绑定方法并在域服务内校验就绪/bizType/上传者归属、成功后删除旧头像文件；验证：域服务单测覆盖本人绑定、借用他人文件拒绝、错误类型拒绝、管理员绑定、换头像删旧文件
- [x] 4.2 portal：个人信息响应增加头像引用，新增本人头像上传（multipart）与头像取流端点（本会话校验、位图内联、`nosniff`、sha256 ETag）；验证：端点测试覆盖未登录拒绝、本人上传绑定成功、取流响应头正确
- [x] 4.3 admin：用户管理视图返回头像引用并提供头像上传/取流端点（管理会话校验）；验证：端点测试覆盖未登录拒绝与管理员绑定成功
- [x] 4.4 前端：portal 个人信息页展示头像与更换头像（ElUpload）、admin 用户列表/编辑展示与更换头像；验证：`npm run build` 成功且产物写入既有静态目录

## 5. 图标纵向切片

- [x] 5.1 application：`iconFileId` 作为宿主字段进入创建/修改命令与查询视图（不进插件私有配置），域服务校验文件就绪与 `bizType`，内部系统应用修改按既有规则被拒；验证：域服务单测覆盖设置/清空/无效引用拒绝/系统应用拒绝
- [x] 5.2 admin：应用管理响应返回图标引用，新增图标上传绑定与图标取流预览端点（管理会话校验）；验证：端点测试覆盖未登录拒绝、上传绑定、取流响应头
- [x] 5.3 portal：应用列表响应增加图标引用，新增应用图标取流端点且先做当前用户对该应用的准入判定；验证：端点测试覆盖未准入拒绝、已准入返回图片、无图标返回 404
- [x] 5.4 前端：admin 应用表单图标上传与列表图标展示，portal 应用列表有图标时展示图标、无图标回退现状；验证：`npm run build` 成功

## 6. 全量校验

- [x] 6.1 全量构建：仓库根执行 `mvn -q verify`；验证：构建中 Enforcer、ArchUnit、Checkstyle 与全部测试通过（无 Docker 跳过的用例在输出中明确列出）
- [x] 6.2 启动冒烟：以 database 与 local 两种配置分别启动 starter，执行一次真实上传并按业务端点取回；验证：头像与图标各完成一次上传后展示，重复启动不执行 schema 变更
- [x] 6.3 变更工件校验：`openspec validate add-file-storage-capability`；验证：校验零错误

## Workflow follow-up

- 实现完成后更新本文件勾选状态，并执行全量校验（任务组 6）。
- 校验通过后与用户确认归档；归档时同步 `module-structure`、`user-management`、`application-plugin-instance-management`、`user-portal` 主 spec，并把 `user-portal` 的 Purpose 中「个人信息仅提供占位入口」表述一并更新。
