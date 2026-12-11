# Proposal

## Why

`module-structure` 规格“装配例外集中列明”场景称内核 impl 允许的插件实现依赖只有 `application-plugin-oidc`，但桥接解散入内核后，内核 impl 还编译依赖 `authentication-plugin-email-code` 与 `authentication-plugin-sms-code` 的发送端口——规格文本与已落地实现不一致，后续代码若按规格字面收敛会误拆桥接。趁热把例外清单同步为三项并补上守卫测试，让例外集中、可审计。

## What Changes

- 修订 `module-structure` 规格“依赖方向必须沿契约向下”需求：装配例外由单一 OIDC 解析器扩展为三项并逐项列明用途——`application-plugin-oidc`（内部客户端回环登录的配置解析）、`authentication-plugin-email-code` 与 `authentication-plugin-sms-code`（内核内验证码通知桥接实现的发送端口）。
- 在内核 impl 的 ArchUnit 边界测试中新增规则：内核主代码不得依赖上述三项之外的任何插件实现包，使例外清单由测试集中列明而非散落在 pom 注释中。
- 无行为变化：不改依赖、不改代码路径，只同步规格文本与补守卫测试。

## Capabilities

### New Capabilities
- 无

### Modified Capabilities
- `module-structure`: “依赖方向必须沿契约向下”需求的装配例外清单由一项扩为三项并逐项列明用途

## Impact

- 仅 `openspec/specs/module-structure/spec.md` 一条需求文本与 `identity-hub-sso-impl` 的一条 ArchUnit 测试规则；无代码、API、数据库或运行时行为变化。
- 归档同步后，规格中“允许出现的插件实现依赖”清单与 pom 实际编译依赖一致。
