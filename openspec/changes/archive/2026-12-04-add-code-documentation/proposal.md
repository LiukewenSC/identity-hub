# Proposal

## Why

工程 90 个 Java 文件、约 5058 行，其中 72 个文件零 Javadoc、62 个文件连行注释都没有。实体与 DTO 字段全裸（LoginState 的 18 个字段无一注释），状态机枚举 LoginStage 没有任何语义说明，读者无法从代码判断字段含义、生命周期和状态迁移规则。当前登录流程实现已完整，且 README、openspec spec、schema.sql 等设计资料齐备，具备准确补注释的事实基础。

## What Changes

- 为 `src/main/java` 下全部 90 个 Java 文件补齐中文 Javadoc：
  - 类级注释：职责一句话描述 + `@author kewen` + `@since` 该类 git 首次提交日期
  - 字段级注释：所有字段（含实体、DTO、枚举常量）逐个补 `/** */`
  - 方法级注释：public 方法及有实际逻辑的 private 方法；跳过 getter/setter、toString/equals/hashCode、纯委托构造器
- 准确性执行「查证阶梯」：调用链读写点 → 持久化/SQL 映射 → README/spec → 种子数据；穷尽后确属死字段/预留字段的不写业务语义，列入交付跳过清单并附查证证据
- 只插入注释行，不改任何代码逻辑；按包分批，每批以 `mvn -q compile` 验证，最终用 `git diff` 确认增量仅注释
- 明确不做：前端 Vue/JS 注释、现有英文注释翻译、测试代码（`src/test` 为空）、README 与 docs 改写

## Capabilities

### New Capabilities

- 无。本变更为纯代码文档变更，不引入任何行为能力。

### Modified Capabilities

- 无。现有 spec 与运行时行为均不改变。

本变更在 `.openspec.yaml` 中声明 `skip_specs: true`：注释不改变任何可观察行为，按规则不生成 delta spec。

## Impact

- 影响代码：`src/main/java/com/example/logindemo/**` 共 90 个文件，仅新增注释行
- 不影响：API 契约、数据库 schema、前端代码、构建配置、运行时行为
- 验证方式：每批 `mvn -q compile` 通过；`git diff` 检查增量只有注释；交付附跳过清单
