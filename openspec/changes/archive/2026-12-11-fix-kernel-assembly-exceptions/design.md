# Design

## Context

桥接溶入内核（`modularize-host-modules` 任务 8.5）后，内核 impl 编译依赖 `authentication-plugin-email-code`、`authentication-plugin-sms-code` 的发送端口接口（`EmailCodeNotificationSender`、`SmsCodeNotificationSender`），连同原有的 `application-plugin-oidc` 配置解析器共三项插件实现依赖。但 `module-structure` 规格只列了 OIDC 一项为例外。规格与 pom 不一致，后续按规格收敛依赖时可能误删桥接端口依赖。

## Goals / Non-Goals

**Goals:**

- 规格例外清单与实现一致：三项例外逐项列明用途
- 例外由 ArchUnit 守卫测试集中列明，防止新增第四项时无声扩散

**Non-Goals:**

- 不改变三项依赖本身，不把发送端口上提到 plugin-core（端口是 email/sms 插件模块的私有 SPI，桥接是宿主装配代码，依赖方向装配例外是既定形态）
- 不扩大范围复查其他模块的依赖例外

## Decisions

- **同步规格文本而非拆除依赖**：备选是把桥接发送端口接口上提到 `authentication-plugin-core` 使内核只依赖 core，但端口与验证码插件的挑战/发送模型同居一个模块，拆分会扩大变更面；规格例外机制本就为此预留，补全清单成本最低且留痕最清晰，选此。
- **守卫落在既有 `KernelModuleBoundaryTest`**：新增规则禁止内核主代码依赖三项例外包之外的插件实现包（oauth2/saml 应用插件、oidc/password/saml 认证插件、notification 三插件），允许包为 `plugin.application.oidc`、`plugin.authentication.emailcode`、`plugin.authentication.smscode`（测试类除外，与既有规则一致）。

## Risks / Trade-offs

- [守卫规则包名写错导致误报或漏报] → 实施时以目标测试类在内核 impl 单模块运行通过为准绳（`mvn -pl :identity-hub-sso-impl test -Dtest=KernelModuleBoundaryTest`），且规则字符串与 pom 依赖逐字核对
