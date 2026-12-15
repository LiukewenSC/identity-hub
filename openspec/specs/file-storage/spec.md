# file-storage Specification

## Purpose

定义宿主统一文件存储能力：业务方通过文件 ID 在后端写入、读取元数据与内容流、绑定校验和删除文件，存储位置、内容类型与上限由文件服务统一裁决，文件内容本身不通过文件服务直接对外暴露。

## Requirements

### Requirement: 文件服务不直接对外暴露访问端点

文件服务 SHALL 只提供后端服务契约（写入、按文件 ID 读取、元数据查询、删除），MUST NOT 提供任何 HTTP 下载或预览端点，MUST NOT 向调用方返回存储地址、存储键或可公开访问的 URL。所有上传接收与内容返回 MUST 由业务端点在完成鉴权后调用文件服务完成。

#### Scenario: 业务端点鉴权后取流

- **WHEN** 业务端点在校验当前登录人与文件归属通过后按文件 ID 请求内容流
- **THEN** 文件服务 MUST 返回文件元数据与内容流
- **AND** 返回内容 MUST NOT 包含存储键、服务器路径或对象存储地址

#### Scenario: 不存在按文件 ID 直达的公开访问路径

- **WHEN** 未经业务端点鉴权的请求方试图仅凭文件 ID 访问文件内容
- **THEN** 系统 MUST NOT 提供可达的下载或预览路径
- **AND** 文件 ID 本身 MUST NOT 被视为访问凭据

### Requirement: 存储后端必须显式选择且不得静默回退

系统 SHALL 通过 `identity-hub.file.provider` 显式选择 `database`、`local` 或 `s3` 后端。配置缺失或取值非法时 MUST 拒绝启动。运行期某个后端不可用时 MUST 明确失败，MUST NOT 自动切换到其他后端继续提供服务。`local` 后端仅适用于单实例开发与测试，生产 profile 下 MUST 拒绝启动。

#### Scenario: 非法或缺失的后端配置启动失败

- **WHEN** `identity-hub.file.provider` 缺失或不是 `database`、`local`、`s3` 之一
- **THEN** 应用 MUST 拒绝启动
- **AND** 错误信息 MUST 指出合法取值

#### Scenario: 生产环境拒绝本地文件后端

- **WHEN** 生产 profile 下配置 `identity-hub.file.provider=local`
- **THEN** 应用 MUST 拒绝启动
- **AND** 错误信息 MUST 说明本地文件存储不可用于多实例生产部署

#### Scenario: 后端故障不静默回退

- **WHEN** 当前后端在运行期不可用或读写失败
- **THEN** 本次读写 MUST 明确失败
- **AND** 系统 MUST NOT 改用其他后端读写同一文件

### Requirement: 写入必须按业务策略校验类型与大小

文件写入 SHALL 按调用方声明的业务类型（`bizType`）执行对应策略：允许的内容类型集合与最大字节数决定可否写入。大小 MUST 按实际写入字节流统计，MUST NOT 信任调用方声明的大小。超出上限时 MUST 中止写入并拒绝，MUST NOT 留下可按文件 ID 读取的记录。新增业务类型 MUST 能通过新增一条策略配置获得独立的类型与上限约束，MUST NOT 需要修改文件服务契约。

#### Scenario: 超过业务类型上限被拒绝

- **WHEN** 写入的实际字节数超过该 `bizType` 的策略上限
- **THEN** 写入 MUST 被拒绝
- **AND** 系统 MUST NOT 产生可按文件 ID 读取该内容的文件记录

#### Scenario: 未声明的业务类型被拒绝

- **WHEN** 调用方使用未配置策略的 `bizType` 写入
- **THEN** 写入 MUST 被拒绝
- **AND** 错误 MUST 指出该业务类型未配置策略

### Requirement: 内容类型必须由内容嗅探决定

系统 SHALL 以文件内容本身的特征（magic bytes）判定内容类型，MUST NOT 信任调用方声明的 contentType 或文件名扩展名，判定结果 MUST 作为该文件的 contentType 保存。嗅探结果不在业务类型允许集合内时 MUST 拒绝写入。本期允许的类型仅限位图图片（png/jpeg/webp）；html、svg、javascript 与可执行类内容 MUST 一律拒绝写入。

#### Scenario: 扩展名伪装被识破

- **WHEN** 写入内容实际不是图片但文件名或声明类型声称是 png
- **THEN** 写入 MUST 被拒绝
- **AND** 拒绝原因 MUST 指出内容类型与策略不符

#### Scenario: 声明类型错误但内容合法图片

- **WHEN** 写入内容实际是 png 但调用方声明为其他类型
- **THEN** 系统 MUST 以嗅探得到的 png 作为文件 contentType 保存并允许写入

#### Scenario: SVG 与 HTML 内容被拒绝

- **WHEN** 写入内容嗅探为 svg 或 html
- **THEN** 无论业务类型为何，写入 MUST 被拒绝

### Requirement: 元数据表是文件 ID 到存储位置的唯一映射

系统 SHALL 用元数据表记录每个文件的数字主键、服务端生成的存储键、实际存储后端、原始文件名、嗅探后的内容类型、实际大小、sha256、业务类型、上传者与毫秒时间戳。存储键 MUST 由服务端生成且全局唯一，MUST NOT 使用用户提交的文件名作为存储路径的任何部分；原始文件名只用于展示，写入前 MUST 消毒（去除路径分隔符与控制字符）。写入顺序 MUST 是先落内容后登记元数据，写入失败 MUST NOT 留下可读取的悬空元数据。

#### Scenario: 路径穿越文件名被消毒

- **WHEN** 调用方提交形如 `../../x.png` 的原始文件名（内容为合法图片）
- **THEN** 保存的展示名 MUST NOT 包含路径分隔符或穿越片段
- **AND** 实际存储位置 MUST 由服务端存储键决定且位于存储根目录内

#### Scenario: 写入失败不产生可读记录

- **WHEN** 内容写入过程中失败或被策略中止
- **THEN** 按任何文件 ID MUST NOT 能读到该次写入的内容
- **AND** 系统 MUST NOT 在元数据中留下处于就绪状态的对应记录

#### Scenario: 元数据查询返回绑定校验所需信息

- **WHEN** 业务方按文件 ID 查询元数据
- **THEN** 返回 MUST 包含业务类型、上传者、状态、contentType、大小与 sha256
- **AND** 返回 MUST NOT 包含存储键或服务器存储路径

### Requirement: 删除后文件不可再被读取

文件删除 SHALL 先使元数据失效再回收物理内容。删除完成后，按文件 ID 读取内容或查询元数据 MUST 按不存在处理；对不存在或已删除的文件执行删除 MUST 同样按不存在失败，MUST NOT 返回成功假象。删除与错误信息 MUST NOT 包含文件内容、存储键或存储凭据。

#### Scenario: 删除后读取按不存在处理

- **WHEN** 业务方删除文件后再次按文件 ID 打开内容流
- **THEN** 系统 MUST 返回文件不存在
- **AND** MUST NOT 返回任何内容字节

#### Scenario: 重复删除按不存在失败

- **WHEN** 对已删除或从未存在的文件 ID 执行删除
- **THEN** 系统 MUST 返回文件不存在错误
- **AND** 系统状态 MUST 保持不变

### Requirement: 三种后端必须通过同一套契约测试

`database`、`local`、`s3` 三种实现 MUST 通过同一套共享契约测试，覆盖流式读写保真、大小与摘要正确、类型策略拒绝、删除语义与不存在处理。`database` 用例 MUST 使用真实 MySQL 实例，`s3` 用例 MUST 使用隔离的真实 S3 兼容服务（MinIO 或等价 Testcontainers)，MUST NOT 仅用 mock 替代。无 Docker 等环境原因导致的跳过 MUST 在报告中明确标记，MUST NOT 视为通过。

#### Scenario: 三种后端运行同一套契约

- **WHEN** 执行文件存储契约测试套件
- **THEN** 三种后端 MUST 全部通过正常写入读取与策略拒绝用例
- **AND** 三者在内容字节、元数据语义与错误类别上 MUST 一致

#### Scenario: s3 契约使用真实对象存储

- **WHEN** 执行 s3 后端契约用例
- **THEN** 用例 MUST 连接隔离的真实 S3 兼容实例
- **AND** MUST NOT 用进程内 map 或本地文件冒充对象存储行为

### Requirement: 失败与日志不得泄露内容与凭据

文件服务的错误响应与日志 MUST NOT 包含文件内容、原始文件字节、存储键、存储路径，以及对象存储访问密钥等凭据材料。错误 MAY 包含文件 ID、业务类型与归一化失败原因。密钥类配置 MUST 只经环境变量注入，MUST NOT 落入数据库或仓库文本配置。

#### Scenario: 后端故障信息不泄露内容与凭据

- **WHEN** 存储后端读写失败
- **THEN** 异常消息与日志 MUST NOT 包含文件内容、存储键或对象存储凭据
- **AND** 调用方 MUST 能据错误类别区分不存在、超限、类型不符与后端故障
