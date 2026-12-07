# identity-hub

统一身份认证中枢：可插拔认证源、可插拔应用协议、登录流程编排、SSO 会话与授权码下发。
技术栈：Java 21、Spring Boot 4.1、Maven 多模块。

## 模块

- `authentication-plugin-core`：认证插件 SPI、模型与宿主引导接口
- `user-directory`：本地账号目录
- `application-plugin-core`：应用协议插件 SPI
- `application-plugin-oauth2`、`application-plugin-oidc`：应用侧 OAuth2 / OIDC 协议实现
- `authentication-plugin-oidc`、`authentication-plugin-password`、`authentication-plugin-saml`、`authentication-plugin-email-code`：认证源实现
- `sso-server`：宿主服务、管理面与登录编排
- `frontend`、`scripts`、`data`：前端、脚本与本地数据

## 构建与校验

- 全量构建：`mvn -q verify`，`verify` 阶段会执行注释规范校验
- 只跑某个模块的注释校验：`mvn -pl <module> checkstyle:check`
- 单模块测试：`mvn -pl <module> test -Dtest=<类名>`
- 跳过测试但保留校验：`mvn -q verify -DskipTests`

## 代码注释规范（硬性要求）

1. 所有类、接口、枚举、record 必须有 Javadoc，说明职责与边界，并带 `@author kewen`、`@since yyyy-MM-dd`。
2. 所有 public / protected 方法必须有 Javadoc；用 `@param`、`@return`、`@throws` 说明语义，不要复述类型。
3. 认证编排、状态机迁移、轨迹核验、令牌与凭证处理、协议回调、加解密、权限判定等核心链路，必须在关键判断和顺序依赖处写行内注释，解释「为什么这样做」和业务约束。
4. 注释用中文，与现有代码保持一致。禁止无意义的 `// TODO`、注释掉的死代码、与实现不符的过期注释。
5. 简单 getter/setter、`@Override` 方法、单行赋值的构造器、显而易见的 DTO 字段可以只保留类级注释。

详细规则、模板与正反例见 [conventions/代码注释规范.md](conventions/代码注释规范.md)。

## 其他约定

- 宿主只做通用结构校验与流程编排，不解释 OIDC / SAML 等协议语义，协议细节留在对应插件内。
- 新增公共 API 时同步补齐 Javadoc，不要等提交前再补。
- 测试类需有类级注释；测试方法由方法名自解释，复杂夹具或非显然断言才加行内注释。
