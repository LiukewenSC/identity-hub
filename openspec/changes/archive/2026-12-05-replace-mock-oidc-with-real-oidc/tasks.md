# Tasks

## 1. 依赖与基础配置

- [x] 1.1 在 `pom.xml` 增加 Nimbus JOSE/JWT 依赖，并执行 `mvn -q -DskipTests compile` 验证依赖解析与编译通过
- [x] 1.2 在配置属性与 `application.yml` 增加 OIDC issuer、client-id、client-secret、redirect-uri、scopes 和前端回调地址，并编写配置绑定测试验证必填项与环境变量覆盖
- [x] 1.3 将 `frontend/vite.config.js` 的后端代理统一指向 `http://localhost:9001`，并执行 `npm run build` 验证构建与代理配置

## 2. 数据库与外部身份绑定

- [x] 2.1 在 `schema.sql` 新增 `oidc_auth_context` 与 `external_identity` 表，使用临时 SQLite 数据库验证两张表可创建且唯一约束生效
- [x] 2.2 实现 OIDC 上下文仓储，覆盖保存、按 state 查询、过期判定与一次性消费，并编写对应单元测试
- [x] 2.3 实现外部身份绑定仓储，覆盖按 `auth_id + issuer + sub` 查询、唯一约束与本地账号关联，并编写对应单元测试
- [x] 2.4 在 `DataInitializer` 增加幂等种子修复，精确移除旧 Mock 认证源并写入真实 OIDC 认证源与 admin 绑定，使用已有数据库副本验证重复启动不会重复插入
- [x] 2.5 更新数据库设计说明，记录新表、唯一键、过期语义与旧 Mock 数据清理规则，并核对说明与 schema 一致

## 3. 跳转型插件扩展点

- [x] 3.1 新增 `RedirectAuthenticationPlugin` 与回调请求模型，保持 `InlineAuthenticationPlugin` 不变，并编写架构测试验证登录主流程不引用 OIDC 具体类型
- [x] 3.2 实现 OIDC 协议上下文服务，生成随机 state、nonce、code_verifier 与 S256 challenge，并编写单测验证随机性、绑定关系与过期行为
- [x] 3.3 增加一个假跳转插件集成测试，验证 `list_first_authns -> begin_first_auth -> 回调 -> finish_first_auth` 无需修改主流程即可走通

## 4. OIDC 协议实现

- [x] 4.1 实现 Discovery 与 JWKS 客户端，验证能读取 `http://localhost:9010/.well-known/openid-configuration` 与 `/oidc/jwks`，并在未知 kid 时刷新密钥
- [x] 4.2 实现 OIDC 授权 URL 构造，单测断言包含授权码、精确 redirect_uri、空格分隔 scope、state、nonce 与 `S256` PKCE 参数
- [x] 4.3 实现授权码交换与 ID Token 校验，覆盖合法签名、错误签名、issuer、audience、exp 和 nonce 场景
- [x] 4.4 新增 OIDC 回调控制器，验证合法回调只回填 trace 且不下发会话 Cookie，state 错误、IdP error、过期与重放均被拒绝
- [x] 4.5 在 trace 回写中保存 `open_id=sub`、用户名、显示名与本地 userUuid，并验证密码插件传 null 时仍兼容
- [x] 4.6 实现外部身份解析，验证已绑定 admin 可映射、未绑定身份被拒绝、相同用户名不同 issuer 被拒绝
- [x] 4.7 增加敏感信息泄露测试，验证日志与响应不包含 code、ID Token、access token、client_secret、state、nonce 或 code_verifier
- [x] 4.8 更新 OIDC 协议说明，记录 Discovery、PKCE、scope 分隔、ID Token 校验与错误处理差异，并核对文档与实现一致

## 5. 前端改造与 Mock 移除

- [x] 5.1 删除 `MockOidcPlugin` 与 Mock 免密回调方法，移除其专用依赖，验证旧 Mock 回调返回 404 且除 `DataInitializer` 迁移清理外源码检索无 Mock 标识
- [x] 5.2 删除 Mock Vue 页面、路由、API 与登录页 fallback，执行 `npm run build` 并验证新 bundle 不含 Mock 回调路径
- [x] 5.3 新增通用 `/auth/callback` 前端页，验证从 fragment 读取 loginStateId 与 traceId、调用 finish、清理 traceId 并继续 fetch_result
- [x] 5.4 修正前端认证类型判断，直接使用后端返回的 `INLINE` 与 `REDIRECT`，验证密码登录进入表单、OIDC 登录跳转外部地址
- [x] 5.5 更新前端登录流程文档，说明真实 OIDC 跳转、回调完成页与 Mock 资产删除范围，并核对文档路径与代码一致

## 6. Finish 事务与一致性

- [x] 6.1 调整 `finishFirstAuth` 为先校验本地账号状态再消费 trace，编写测试验证禁用、锁定或归档账号不会消费已认证轨迹
- [x] 6.2 将条件消费 trace、LoginState 更新、状态机推进与会话持久化放入同一事务，编写回滚测试验证任一步失败时不留下部分状态
- [x] 6.3 将会话 Cookie 写入延迟到事务提交后，编写测试验证事务回滚响应不包含 `Set-Cookie`
- [x] 6.4 更新登录完成流程说明，记录校验顺序、事务边界与 Cookie 写入时机，并核对文档与实现一致

## 7. IdP 客户端注册与联调配置

- [x] 7.1 使用 `idp-simple` 管理 API 注册 OIDC 客户端，验证 clientId、精确 9001 回调 URI、`authorization_code`、空格分隔 scopes、`sub=username` 与 `requirePkce=true` 均正确
- [x] 7.2 将注册得到的 client_secret 配置到登录 Demo 的环境变量或本地配置，验证应用可读取且日志、文档与提交内容不泄露密钥

## 8. 集成验证

- [x] 8.1 使用 `idp-simple` 的 admin 账号完成端到端登录，验证 OIDC 回调、trace 回填、finish、会话 Cookie、fetch_result 与示例 SP 回调全部成功
- [x] 8.2 执行 OIDC 负路径验证，覆盖 state 不匹配、nonce 不匹配、签名无效、issuer 或 audience 错误、授权码重放与未绑定身份
- [x] 8.3 执行密码登录回归，验证原有密码认证源、finish、会话与示例 SP 闭环不受影响
- [x] 8.4 全仓检索 Mock OIDC 插件、路由、API、种子数据与文档引用，验证仅保留变更历史或迁移说明中的受控引用
- [x] 8.5 运行 `mvn test`、前端构建与 `openspec validate replace-mock-oidc-with-real-oidc --strict`，验证测试、构建与规格校验全部通过
