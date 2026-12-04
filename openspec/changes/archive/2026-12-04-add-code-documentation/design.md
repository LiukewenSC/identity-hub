# Design

## Context

见 proposal.md 的 Why。影响本设计的关键现状：

- 90 个 Java 文件按包分布：controller（含 14 个 DTO）22、model 16、repository（7 接口 + 7 实现）14、service 11、plugin 10、filter 4、application 4、config/exception/resolver 8、启动类 1。72 个文件零 Javadoc，62 个文件连行注释都没有。
- 大量代码是 getter/setter 样板，注释价值集中在字段语义、状态机、跨阶段数据流三处。
- 事实来源齐备：README 是《登录流程核心设计决策说明》，`openspec/changes/add-minimal-login-flow/` 下有 7 份 spec，`src/main/resources/db/schema.sql` 定义持久化结构。
- 已发现两类特殊字段：`checkApplicationPermission`（init 恒置 true、全仓无读取方）、`require2Fa`（仅状态机内部置位、不经 LoginSteps 暴露给前端）。类似的「只写不读/预留」语义必须如实标注。
- LoginFlowEngine 已有零散英文注释；Java 17 + Maven + Spring Boot，无 Javadoc 插件或注释 lint。

## Goals / Non-Goals

**Goals:**

- 类级注释 100% 覆盖（90/90）：职责一句话 + `@author kewen` + `@since` 真实创建日期。
- 字段级注释 100% 覆盖：实体、DTO、枚举常量、配置属性类逐字段说明。
- 方法级覆盖：全部 public 方法 + 有实际分支/数据流逻辑的 private 方法。
- 每条注释可通过查证阶梯落到代码证据或设计文档上；无法落地的死字段进入跳过清单并附证据。
- 零行为变更：只新增注释行，不改任何语句、导入、格式化。
- 每批可独立验证：`mvn -q compile` 通过，`git diff` 增量仅注释。

**Non-Goals:**

- 不注释前端 `frontend/src/**`（15 个文件，已有部分注释）。
- 不翻译或重写 LoginFlowEngine 现有英文注释。
- 不改 README、docs、OpenSpec 历史 spec。
- 不引入 Javadoc 插件、注释 lint、CI 检查。
- 不修 bug、不重构、不删除任何代码（发现矛盾只报告）。

## Decisions

### D1. 中文 Javadoc + 固定类级模板

新增注释统一中文 `/** */`（IDE 悬浮可见），沿用用户既定约定：

```java
/**
 * 一句话中文描述
 * @author kewen
 * @since YYYY-MM-DD
 */
```

`@since` 用该文件在 git 的最早新增提交日期，批量取法：

```bash
git log --diff-filter=A --follow --format=%ad --date=short -- <file> | tail -1
```

备选「写今天日期」被否：与历史约定不一致，且 `@since` 的语义是引入时间。

### D2. 字段注释写「语义 + 约束」，不写废话

每个字段一行 Javadoc，优先承载从代码可证实的信息：ID 前缀（`LS_` 登录态、`SS_` 会话）、时间字段单位（秒）、TTL 来源（AppProperties）、JSON 载荷结构（如 `spCodePayload` 序列化的是 SpCodePayload）、布尔字段的置位时机与消费方。枚举常量逐个注释；`LoginStage` 必须说明 `next()` 依赖 ordinal 顺序推进，以及 LOGIN_COMPLETE 建会话、FINISHED 一次性消费的含义。

备选「只写业务名词解释」被否：无法覆盖生命周期与消费方，读者仍需翻代码。

### D3. 方法注释覆盖规则

- 写：public 业务方法、状态机推进方法、私有但含分支/持久化/跨对象协作的方法。
- 不写：getter/setter、`@Override` 的 toString/equals/hashCode、纯字段赋值构造器/委托构造器、`main`。
- 方法注释以行为描述为主（做了什么、何时被调用、副作用）；参数或返回值语义不明显时补 `@param`/`@return`，明显时不堆标签。
- `@Override` 实现若与接口语义一致，不重复接口注释；若有限定条件（如 Demo 恒 false）必须写明。

### D4. 准确性走「查证阶梯」，跳过必须带证据

对每个拿不准的声明，按顺序查证直到能下结论：

1. 调用链：grep 所有写入点与读取点（setter/getter 调用方），确认谁赋值、谁消费。
2. 持久化：repository SQL 列映射、JSON 序列化、`schema.sql` 默认值。
3. 契约：README、OpenSpec spec、前端对响应字段的消费。
4. 种子数据：`data.sql`、示例请求。
5. 穷尽后仍无业务读写 → 不写业务语义，列入跳过清单：写明查证过的位置、结论（如「恒置 true、无消费方」）与代码证据。

禁止凭标识符名字联想。既有注释与代码矛盾时只报告、不修改；疑似 bug 只报告。

### D5. 按包分批 + 双重验证

批次顺序按依赖从底向上：exception/model → repository → plugin/application → service → filter/resolver/config → controller(+dto) → 启动类。每批完成后：

- `mvn -q compile` 必须通过（注释不改变编译结果）。
- `git diff -U0` 过滤出以 `+` 开头且去掉空白后不以 `//`、`/*`、`*`、`*/` 开头的行，必须为空；出现非注释新增行即回退该批。

备选「一次性全量提交」被否：90 个文件的大 diff 无法人工核对，出问题难定位。

### D6. 跳过清单作为交付物的一部分

最终交付附一张清单：文件 / 声明 / 查证路径 / 结论。当前已知候选：`checkApplicationPermission`（init 恒 true、无读取方）、`require2Fa`（仅内部置位且不暴露前端）。两者仍会写字段注释，但注释内容就是「查证到的事实」，不算静默跳过；真正不写的只在第 5 级穷尽后出现。

## Risks / Trade-offs

- [注释与未来代码漂移] → 注释只写稳定事实（职责、生命周期、消费方），不抄实现细节；不引入自动校验（超出本次范围）。
- [大批量 diff 难以评审] → D5 分批 + 非注释行过滤，每批独立可回退。
- [@since 取错（文件重命名/历史压缩）] → 用 `--follow` 取最早新增提交；取不到时回退到合理的最早批量提交日期并在跳过清单中注明。
- [中文术语不统一（登录态/会话/认证源等）] → 以 README 与 spec 的既有用词为准：登录态（LoginState）、登录会话（LoginSession）、认证源（AuthSource）、跨站跳转指令（CSRD）。
- [注释噪音反而降低可读性] → 访问器不写、明显参数不堆标签、字段注释控制在一到两行。
- [现有英文注释与新增中文混排] → 明确保留不译；同一文件内英文行注释与中文 Javadoc 并存可接受。

## Migration Plan

无行为迁移。回滚策略：按批次 revert 对应提交即可恢复；注释不参与运行时逻辑，回滚无兼容性风险。

## Open Questions

无。注释风格、覆盖规则、查证流程与分批方式已在探索阶段与用户确认。
