# Proposal

## Why

审计能力落地后的代码复审发现四类问题：管理操作失败结果码靠全局异常处理逐处回写请求属性，新增异常处理漏写即静默丢失精确码；`@Audited` 创建类端点把父级路径标识误作目标标识；`AuditRepository.purgeBefore` 的留存批次参数由配置对象注入仓储实现、存储选择守卫只判存在不判匹配；客户端 IP 提取逻辑在三处复制且无可信代理假设说明。本变更在不改变既有审计语义与模块边界的前提下收敛这些问题。

## What Changes

- 管理操作失败结果码改由审计模块自有 `HandlerExceptionResolver` 集中提取并写入请求属性后放行解析器链；`GlobalExceptionHandler` 删除逐处理器的回写调用。`ApplicationPluginException` 的 wire 码不经此通道，属已接受的精确码降级。
- `@Audited` 目标语义收紧：`targetIdParam` 只可指向被操作对象自身的路径变量；创建类端点不填父级标识，目标标识可为空。删除拦截器按任意同名请求参数兜底取目标的方式。
- `AuditRepository.purgeBefore` 改为由留存清理任务传入批次参数，仓储实现不再依赖 `AuditProperties`；存储选择守卫按配置模式显式校验实现匹配，未实现的模式在实现落地前一律拒绝启动。
- 客户端 IP 提取收敛为单一纯函数实现并与登录链共用；`X-Forwarded-For` 首段信任前提写入设计文档（直连公网部署须先评估）。
- 雪花 ID 生成器只保留一个实例：由 `PersistenceIdentifierConfig` 暴露生成器 Bean 供 MyBatis 与审计共用；移除审计自动装配的重复定义。
- sso 侧审计埋点助手收敛：事件类别显式传参，删除按动作名前缀推导类别；失败结果码白名单校验集中一处。
- 操作者快照（过滤器写入请求属性）与拦截器待审计快照的既有机制保留，仅补决策记录，不新增请求抽象。

## Capabilities

### New Capabilities

<!-- 无新增能力 -->

### Modified Capabilities

- `audit-log`: 目标标识语义收紧、存储选择守卫按模式匹配、管理操作失败结果码必须集中产生

## Impact

- 代码：`host/identity-hub-audit-impl`（拦截器、新增异常解析器、仓储与装配）、`host/identity-hub-audit-api`（注解语义、`AuditClientIp` 纯函数）、`host/identity-hub-sso-impl`（`GlobalExceptionHandler` 回写删除、`AuditRequestContexts` 与 `LoginServiceImpl` 埋点收敛、雪花 Bean 暴露）、`apps/identity-hub-admin-web`（各 Controller 的 `@Audited` 参数清理）。
- HTTP 路径与 JSON 线格式不变；已写入 `audit_event` 的创建类事件目标标识不再回溯修正（开发阶段删库重建）。
- 依赖不变；不新增模块。
