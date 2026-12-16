# Design

## Context

现状核实（已读代码）：授权码的 `protocolData` 已在授权时保存 scope（OIDC 含 nonce），
断裂点在换码：`OAuth2TokenEndpointService` 签发 token 时传 `null` scope，
`OidcTokenService` 只读 nonce；授权解析（OAuth2 插件入口与 `OidcAuthorizationRequestParser`）
只查 openid 存在性，不比对应用允许清单；userinfo 恒返回全量声明。
验证码插件的失败上报有两条路径：目的地不符分支按**提交值**上报、口令错分支按挑战
目的地上报，二者都进同一账号锁定计数。审计的 `loginStateId/traceId` 在净化器里只截断
128 后明文落库（列 VARCHAR(128) + 精确匹配索引）。SAML 应用配置无 SP 证书字段，
解析器只接收解码后的参数列表。批量判定与门户图标的 N+1 形态见 proposal。

## Goals / Non-Goals

- Goals: scope 从授权→码→token→userinfo/id_token 全链路可追溯且声明按授予过滤；
  验证码失败与账号锁定解耦并加目的地维度频控；审计两标识摘要化且过滤能力不变；
  SAML 已签请求可走 NameID 兜底、未签维持保守口径；批量判定与图标解析去全量装载。
- Non-Goals: BUG-107 其余低危（性能/结构类，登记暂缓）；缩略图生成；新外部依赖；
  存量审计数据迁移（删库重建）；OIDC/OAuth2 兼容别名端点（`/oauth/token` 等）的行为变更，
  仅在其共用同一 token 服务时自然获得 scope 执法。

## Decisions

### D1 scope 校验、传播与声明过滤

- 校验点：两插件授权入口解析 scope 后，与应用配置 `scopes` 做子集校验
  （请求 scope 缺省/空白时授予配置默认清单）；超出清单抛 `invalid_scope`
  （OIDC 另保留 openid 必含校验，错误码不变）。共享校验放 oauth2 插件 support 层
  （M25 已立法的允许边内 OIDC 可直接复用）。
- 传播：换码时从已消费授权码的 `protocolData` 读出已授予 scope（复用
  `OidcTokenService.nonce()` 同款 JSON 读取方式，解析失败按配置默认清单回退），
  传给 `issueAccessToken(..., scope)`；token 响应在 scope 非空时回带 `scope` 字段；
  access token 记录的 scope 字段即存此值。
- 存量 token（scope 为空，缓存 TTL ≤1h）：userinfo 按「仅 sub」过滤（失败关闭），
  不按全量放行；开发期环境重建即失效，窗口可接受。
- 声明映射（userinfo 与 id_token 附加声明共用同一映射表，防两处漂移）：
  `sub` 恒返回；`profile` → preferred_username、name、employee_no、dept_code、dept_codes；
  `email` → email；`phone` → phone_number；openid 之外的未知已授予 scope 不产生额外声明。
- sample 种子与 spdemo 若依赖 phone_number 等声明，须同步把 scope 清单补齐；
  活体 OIDC 冒烟时以实际返回为准调整种子（见 tasks 验证门槛）。

### D2 验证码失败与账号锁定解耦 + 目的地频控

- 两插件删除对 `AuthenticationFailureRecorder` 的未认证失败上报（目的地不符与口令错
  两分支）；理由：失败发生在「证明持有该目的地」之前，任何上报键（提交值或挑战值）
  都可被攻击者挑选或触发，喂入账号锁定必然可污染他人。密码认证的失败上报不变。
- 新增目的地维度失败窗口：挑战存储以 HMAC(目的地) 为键维护失败计数（缓存
  `increment` 原子累加，TTL 1 小时，窗口内每次失败 +1）；校验开始时先查计数，
  达实例配置 `maxAttempts` 阈值即按泛化无效码拒绝（不区分原因，不消耗挑战）；
  校验成功删除该计数。轨迹级尝试上限与既有发送频控（lastSent/日上限）保持不变。
- 目的地作缓存键的材料统一走 `CacheKeyHasher.hmac`（含既有 lastSent/日计数键），
  不再出现裸值或无盐哈希；邮箱同理（此前按明文/弱派生进键的路径一并收口）。
- 两插件同构实现；阈值直接复用实例 `maxAttempts` 配置，不新增配置项（防配置面扩张）。

### D3 审计标识摘要化

- 净化器对 `loginStateId`、`traceId` 改存 SHA-256 十六进制摘要（64 字符，仍在
  VARCHAR(128) 列内、索引不变）；其余标识字段维持既有截断。
- 查询侧：审计查询服务在按两标识精确过滤时先对入参做同一摘要再查仓储
  （摘要函数只此一份，净化器与查询服务同在 audit-impl 内共用）。
- 视图：`AuditEventView` 映射时掩码为「前 8 位 + … + 后 4 位」；管理端按原始标识
  过滤的交互能力经查询侧摘要保持不变。
- detail 内的 `loginStateId/traceId` 键若未在敏感键清单中，本次顺手补入
  （值先摘要再落 JSON，与列语义一致）。

### D4 SAML 请求签名校验

- 配置：`SamlApplicationConfig` 新增可选 `spSigningCertificate`（PEM 文本），
  配置解析时剥离头尾与空白按 Base64 DER 解码为 `X509Certificate`，非法材料在
  配置期即报既有配置错误；`schema.json` 同步新增字段（非 secret，无默认值）。
- Redirect 绑定：按 SAMLRequest、RelayState（存在时）、SigAlg 的顺序以
  `application/x-www-form-urlencoded` 编码重建签名原文（插件收到的是已解码参数，
  以 `URLEncoder.encode(..., UTF-8)` 重编码），用 cert 公钥验签 `Signature` 参数。
  重编码与发送方原始编码可能存在字节差异，此为已知的规范化风险，
  以样本 SP 活体联调作为门槛验证（若样本 SP 不发签名则以单测构造签名向量覆盖）。
- POST 绑定：存在 `Signature` 元素时用 OpenSAML `SignatureValidator` +
  `BasicX509Credential(cert)` 验签；不存在则按未验签处理。
- 信任分级（解析结果携带内部 `signatureVerified` 标记，不进 SPI）：
  - 配置了证书且带签名：验签通过 → 已验签；验签失败 → 整个请求拒绝
    （既有 invalidRequest 契约错误）。
  - 配置了证书但无签名：按未验签处理（登出先确认、NameID 兜底不生效），不拒绝
    （兼容样本 SP 未签名的现状，避免样本直接不可用；文档提示生产 SP 应签名）。
  - 未配置证书：维持变更1 口径（SessionIndex 强绑定直接终止，其余先确认）。
- 登处置：NameID 兜底恢复条件 = `signatureVerified && NameID 确定性命中`；
  SessionIndex 命中维持直接终止（不依赖签名现状，变更1 已立口径不变）。
- AuthnRequest：同分级——有签名必验、验错必拒；无签名照常受理
  （发起登录本身不授予信任，断言只会发往登记的 ACS）。

### D5 批量判定与祖先装载

- 仓储新增两批量方法：按实例 ID 集合 `IN` 查实例（含禁用）、按实例 ID 集合查
  准入行；空集合直接短路不查库。服务层一次取回后内存分组判定，逐实例语义不变。
- 祖先装载在仓储实现内改逐层批量：先整批取用户部门行，再按层收集父 ID
  `IN` 查询直至根；接口（组织目录服务）不变，调用面零变化。
- 内置主体懒装载：ids 含管理端实例时才装载 builtin 主体与系统码（现无条件装载）。

### D6 门户图标单项解析与默认图缓存

- `resolveIcon` 改单项路径：按 ID 查实例（不存在/禁用/系统应用 → 统一不存在）→
  `canAccess(instanceId, employeeNo)` 单项判定 → 自定义图或默认图。不再走
  `allowedInstances` 全量装载（列表端仍走批量 evaluateAll，两条路径共用同一判定来源）。
- `PluginDefaultIcons` 两份拷贝（admin/portal）同改：按插件 ID + 位置进程内缓存
  字节与摘要（资源为打包内只读文件，进程生命周期内不变）；缓存无过期需求。
- 前端门户应用列表图标加 `loading="lazy"`；缩略图生成否决（需图片处理依赖与转码管道，
  收益/成本不划算，登记触发条件：图标体积成为实测瓶颈时再开）。

### D7 实施顺序与联调门槛

- 顺序：M24（scope）→ M23（频控）→ M8（摘要）→ M6/M21（性能）→ SAML 签名。
  前四项互不耦合可独立验证；SAML 签名风险最高放最后，且以活体联调为完成门槛。
- 每项落地后跑所属模块测试；全部完成后跑全反应堆 `mvn verify`（带测试 MySQL）、
  前端构建、sample 三端活体（重启栈后 SAML e2e 必过，OIDC 手测链路复跑并核对
  userinfo 声明过滤结果）。

## Risks / Trade-offs

- [scope 过滤误伤存量消费者] 样本 SP 或既有对接方依赖未授予声明将拿不到字段 →
  种子 scope 同步补齐 + 活体门槛核对；空 scope 存量 token 按仅 sub 处理的行为变化已注明。
- [Redirect 签名重编码不一致] 已解码参数重编码可能与发送方原始字节有差异导致验签恒失败 →
  配置证书且带签名时验错必拒的口径下样本 SP 若签名会直接表现为登录失败，
  活体联调第一时间暴露；届时备选为经 SPI 透传原始查询串（契约变更，另行评估）。
- [频控阈值误伤合法用户] 目的地窗口达阈值后合法用户 1 小时内无法用验证码登录 →
  成功即清零、窗口 1 小时、错误文案与其他失败一致不泄露状态；阈值复用 maxAttempts 与
  轨迹级上限同值，直觉上与既有尝试限制同量级。
- [审计掩码影响排障] 视图不再给完整标识 → 精确过滤仍可用原文（查询侧摘要），
  日志侧完整标识另有渠道；掩码仅作用于审计 API 视图。
- [批量 IN 查询规模] 实例/准入集合规模受应用数量约束（当前量级小），IN 参数无截断风险；
  祖先逐层批量最坏层数=组织深度，仍为常数级往返。

## Migration Plan

- 数据：审计两列值形态变更，开发库删库重建（sample-run --reset）；无生产存量。
  access token 的 scope 为缓存内字段，重启即新口径，无迁移。
- 配置：SAML 证书为新增可选字段，老配置行为与变更1 一致；scope 默认清单不变，
  仅样本种子按 D1 补齐所需 scope。
- 验证：`mvn verify`（测试 MySQL）全绿 + 前端构建 + 三端活体（SAML e2e + OIDC 链路含 userinfo 断言）。
- 回滚：按项拆分提交可逐项回退；scope 过滤回退需注意已收窄的声明方不会自动恢复预期，属契约收紧的单向门，靠种子清单对齐兜底。
