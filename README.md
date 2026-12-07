# identity-hub

统一身份认证中枢：服务端驱动的登录状态机、一次性认证轨迹、可插拔的认证源插件与应用协议插件。

## 模块结构

```text
identity-hub (聚合父工程, packaging=pom)
├── sso-server                     主模块，可执行 jar（Spring Boot 4.1 / Java 21）
├── authentication-plugin-core     认证源插件契约，纯 Java，零 Spring、零 JDBC
├── authentication-plugin-oidc     OIDC 认证源插件
└── authentication-plugin-password 密码认证源插件
```

依赖方向单向：插件模块与主模块都只依赖 `authentication-plugin-core`；插件模块不引用主模块的任何类型。主模块依赖插件模块，仅仅为了把它们的 Bean 带进容器。

`frontend/` 是独立的 Vue 3 + Vite 工程，构建产物放在 `sso-server/src/main/resources/static/`。

## 依赖归属

| 依赖 | 所在模块 | 原因 |
|---|---|---|
| `spring-boot-starter-web/jdbc/validation` | `sso-server` | 主流程与 Web 层 |
| `sqlite-jdbc` | `sso-server`（插件模块仅 test 作用域） | 数据源由宿主提供 |
| `spring-security-crypto` | `sso-server` | BCrypt 在宿主侧凭据校验实现内 |
| `nimbus-jose-jwt` | `authentication-plugin-oidc` | 只有 OIDC 插件解析 JWT |
| `spring-boot-autoconfigure`、`spring-jdbc`、`spring-web` | `authentication-plugin-oidc` | 装配、访问宿主数据源、协议 HTTP |
| `spring-boot-autoconfigure` | `authentication-plugin-password` | 仅装配 |
| `spring-boot-maven-plugin` | 只在 `sso-server` | 只有主模块需要可执行 jar |

## 构建与运行

```bash
mvn -q -DskipTests package     # 构建全部模块，产出 sso-server/target/sso-server-0.0.1-SNAPSHOT.jar
mvn test                       # 全部模块测试
java -jar sso-server/target/sso-server-0.0.1-SNAPSHOT.jar
```

在**仓库根目录**运行。SQLite 数据文件与本地演示密钥按工作目录相对路径解析（`./data/login-demo.db`、`data/oidc-client-secret.txt`）；`sso-server/pom.xml` 已把 surefire 与 `spring-boot-maven-plugin` 的 `workingDirectory` 固定为仓库根，所以 `mvn test`、`mvn -pl sso-server spring-boot:run` 同样有效。

OIDC 客户端密钥的读取顺序：环境变量 `LOGIN_DEMO_OIDC_CLIENT_SECRET` → `data/oidc-client-secret.txt`。两者都不存在时，`DataInitializer` 打印告警并跳过注入。

## 认证源管理

管理面入口：`/frontend/admin/`。管理接口统一挂在 `/api/admin/v1/**`，由 `X-Admin-Token` 保护。

```bash
# 管理令牌；未设置时管理接口整体禁用，公开登录不受影响
export IDENTITY_HUB_ADMIN_TOKEN=dev-token
# PowerShell: $env:IDENTITY_HUB_ADMIN_TOKEN="dev-token"
```

管理接口：

- `GET /api/admin/v1/authentication-plugins`
- `GET /api/admin/v1/authentication-sources`
- `POST /api/admin/v1/authentication-sources`
- `GET /api/admin/v1/authentication-sources/{instanceId}`
- `PUT /api/admin/v1/authentication-sources/{instanceId}`
- `PATCH /api/admin/v1/authentication-sources/{instanceId}/enabled`
- `DELETE /api/admin/v1/authentication-sources/{instanceId}`

密钥字段只写不回显：详情只返回 `secretStates`；更新时密钥缺失或空字符串保留原值，`null` 清除（必填密钥清除返回 400）。

插件配置由 `META-INF/authentication-plugin/{pluginId}/schema.json` 声明，目前支持 `text`、`textarea`、`url`、`number`、`boolean`、`select`、`multiselect`、`string-list`。`secret: true` 的字段不能声明默认值。

删除是硬删除；`seed_state` 记录 `auth-instances-v1` 种子是否已执行，删除种子实例后重启不会复活。

### 在 9002 端口测试

```bash
java -jar sso-server/target/sso-server-0.0.1-SNAPSHOT.jar \
  --server.port=9002 \
  "--spring.datasource.url=jdbc:sqlite:./data/login-demo-9002.db?journal_mode=WAL&busy_timeout=5000&foreign_keys=true" \
  --login-demo.admin-token=dev-token \
  --login-demo.frontend-base-url=http://localhost:9002/frontend/login/
```

前端：

```bash
cd frontend
npm install
npm run build        # 同时构建登录页与管理页
npm run dev:admin    # 管理页开发服务器，默认 5174
```


## 新增一个认证源插件模块

1. 新建 Maven 模块，父工程指向 `identity-hub`，依赖只声明 `authentication-plugin-core` 加协议自身所需的库。
2. 实现 `com.cu.sso.plugin.core.AuthenticationPlugin` 的分支接口：内联表单实现 `InlineAuthenticationPlugin`，跳转外部 IdP 实现 `RedirectAuthenticationPlugin`（必须实现 `resolveTraceId` 与 `evaluateCallback` 两个阶段）。
3. 需要宿主能力时依赖契约而不是主模块：本地账号解析用 `UserDirectory`，凭据校验用 `PasswordValidationService`，数据源与宿主参数从 `initialize(PluginBootstrap)` 拿。
4. 插件自己的表在 `initialize()` 里用宿主 `DataSource` 建（`CREATE TABLE IF NOT EXISTS`），不要往主模块 `schema.sql` 加内容。
5. 用 `@AutoConfiguration` 声明 Bean 并在 `@Bean` 方法里调用 `plugin.initialize(bootstrap)`，然后注册到 `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。
6. 在主模块 `sso-server/pom.xml` 加一条依赖即可。不改主模块源码、不改 `application.yml`、不扩组件扫描范围。
7. 在 `src/main/resources/META-INF/authentication-plugin/{authenticationPluginId}/schema.json` 声明插件私有配置字段；管理页按该 schema 渲染表单。无配置字段的插件写空 `fields` 数组。
8. 在 `authentication_plugin_instance` 里插入一条实例记录，`authentication_plugin_id` 填插件的 `authenticationPluginId()`，私有配置放 `auth_plugin_attributes`。也可以直接通过管理页创建。

### 插件必须遵守的约束

- 不得依赖主模块 artifact，也不得引用主模块的领域实体、仓储、服务、配置类或异常类型。
- 不得读写 `auth_trace`。认证轨迹的核验与回填由宿主的 `AuthenticationCompletionService` 独占。
- 不得自建数据库连接池，不得裸调 `DataSource.getConnection()`。必须经 `JdbcTemplate` / `DataSourceUtils` 取连接，否则插件的写入会脱离宿主事务，出现"协议上下文已消费但轨迹未认证成功"。
- 失败一律抛 `AuthenticationPluginException`（携带 `PluginErrorCode` 与对外错误码），不要抛宿主异常类型。
- 不得把授权码、令牌、`client_secret`、`state`、`nonce`、`code_verifier` 写进响应、异常消息或日志。

## 相关文档

- `docs/登录流程完全指南.md`：接口清单、状态机、逐步时序与数据模型
- `docs/登录流程核心设计决策说明.md`：每层复杂度解决什么问题，含"接口插件化 → 模块插件化"的边界说明
- `docs/登录流程详解.md`：早期逐层拆解
- `openspec/specs/`：已发布的能力契约；`openspec/changes/`：进行中的变更
