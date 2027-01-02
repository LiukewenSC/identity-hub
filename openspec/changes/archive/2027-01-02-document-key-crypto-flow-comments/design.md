# Design

## Context

见 proposal.md 的 Why 与 What Changes。本设计只定「注释补在哪些落点、按什么口径写、如何证明没改逻辑」，不重复范围清单。存量事实：平台加密层 Javadoc 齐全而方法体行内注释近乎为空（43 文件行内 `//` 仅 14 处）；签名密钥管理一侧已有文件行内注释 19–25 处/文件，属补漏而非重写；插件 secret 合并（`PluginConfigAttributesCodec`、`PluginConfigSchemaParser`）是平台层之外第二大缺口。

## Goals / Non-Goals

**Goals:**

- 每个关键判断处有解释「为什么／约束／失败含义」的行内注释，读者不查 `docs/统一加密服务.md` 流程图也能跟完一条加解密链路。
- 注释与代码同源可核：实施时逐条对照代码与统一加密服务文档核实，不臆测算法语义。

**Non-Goals:**

- 不改任何逻辑、签名、信封格式、配置或错误语义；不重写已有 Javadoc 的措辞（确有错误才修正并在 diff 中单列）。
- 不补 getter/setter、单行 `@Bean` 转发、Properties 字段样板与测试代码的注释（规范豁免项）。

## Decisions

- **落点按文件类型分类，而非逐行铺满**：① KeyRing 构造（token 校验次序、`null` 归一为 `""` 后延迟到 `resolve` 才失败关闭的原因、settings 全部建成后才对 `required` 密钥跑启动校验的原因）与 `resolve`（`putIfAbsent` 竞态下败者丢弃重复解析、材料不出环）与 `decryptKey`（算法不匹配与不回退 active 的失败语义）；② EnvelopeCodec.decode（`split(..., -1)` 保留末尾空段、段数→版本→token→Base64URL→最短载荷的校验次序、AAD 由分段重构而非截取原串保证规范形态）；③ Default*Service 编排（加密取 active、解密按信封 keyId 且不回退、空明文先行拒绝、签名需私钥而验签可纯公钥）；④ 算法实现（AES-GCM 每次随机 IV 与 `IV||密文||tag` 拼接/切分偏移、SM4 轻量 API 不注册全局 provider、ChaCha JDK 原生、RSA-OAEP 以信封头为 label 且超限失败不截断、SM2 的 `[d]G` 公私钥匹配校验与 `headerBytes` 不参与运算的原因）；⑤ 混合加密（DEK 按内容算法长度生成、wrappedDEK 长度上界、AAD = 信封头 || wrappedDEK、加解密两条路径 `finally` 清零 DEK、解密按信封自描述算法而非当前配置）；⑥ secret 合并（keep/replace/clear 三态语义表落在合并点：absent/`""` 保留、非空替换、`null` 清除且必填清除被拒；`visibleWhen` 更新后重求值、不可见字段连 secret 一并移除；详情只回 `secretStates` 不回值）；⑦ 消费方（`SpCodeCipher` 吞 cause 只抛固定文案的防泄露原因、`DecryptRequestBodyAdvice` 先限大小与 Content-Type 再解密、`PasswordPlugin` 解密后先核 traceId 再验口令且明文凭据一律拒绝）。
  备选（逐行注释）被弃：规范明文禁止复述代码，且会制造噪声与漂移面。
- **已注释文件只补漏**：`SigningKeySetTransitions`、`SigningKeyAdminService`、`OidcSigningKeyManager`、`SamlSigningKeyManager`、`DefaultHybridEncryptionService` 已有行内注释的行不动，仅补其内部仍无注释的关键分支。
- **前端 `loginCrypto.js` 沿用文件内既有注释语言与风格**，只补与后端互通的布局（SM2 C1C3C2、公钥点提取、信封拼装）等后端读者需要的落点；Java 侧注释统一中文、术语与 `docs/统一加密服务.md` 一致。

## Risks / Trade-offs

- [注释与代码漂移、搬运错误结论] → 实施时对每处注释回读对应代码与统一加密服务文档的信封/密钥环章节核对；收尾用 `git diff` 审计只含注释行，并跑受影响模块测试证明行为未变。
- [过度注释稀释可读性] → 只注释规范 §4 列举的落点（顺序依赖、安全防御、吞异常/错误归一原因），自解释语句不加。
- [大 diff 评审负担、跨模块误改逻辑] → 按组独立实施（见 tasks.md），每组自带该模块 `checkstyle:check` + 定向测试，组间可独立回滚（纯注释可整组 revert）。

## Migration Plan

无部署与迁移（纯注释变更）；回滚即 revert 注释提交。无 Open Questions。
