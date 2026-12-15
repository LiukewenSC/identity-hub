
## SAML应用插件的IDP发起

# 其它

## 初始化脚本
## 可以初始化demo，通过一个test_init.json，把可以设置默认值的都加上，可以在初始化之前配置；
## AuthTrace的openId是否可以清理掉，顺带，其它有没有类似压根没有用的字段
## AuthTraceView、LoginState、LoginSession 中没有使用的几个字段看是否需要

# 安全

```
密钥轮换后续 TODO：专用 signing_key 表（独立 change）
背景：当前签名密钥集通过 ApplicationPluginStateService 写入 plugin_state，状态值是插件私有的 key set JSON。这是 application-plugin-spi 和 persist-oidc-signing-key 的统一规划：插件不直接访问数据库，宿主只保存不透明值。

为什么现在不拆：

当前只有 OIDC/SAML 两把全局密钥，plugin_state 的容量和 CAS 足够。
拆表不是单纯建表：需要把密钥状态机、列表查询和审计从插件迁到宿主，或新增一套宿主密钥契约，改动明显更大。
当前 key set 的轮转、激活、停用、销毁、紧急轮转和旧格式拒绝逻辑已经稳定，先不混入结构性重构。
后续拆表建议（signing_key）：

一行一把密钥，建议字段：plugin_id、key_id、status、algorithm、material、public_material、format、created_at、activated_at、retired_at、disabled_at、reason、not_after、version、create_time、update_time。
宿主负责密钥列表、状态机、审计和后台查询；插件通过通用契约提供材料生成、解析和签名能力，宿主仍不解析 JWK/X.509。
用 (plugin_id, key_id) 唯一键和事务/CAS 保证同一插件只有一把 ACTIVE；不要把状态完全藏在 JSON 里。
迁移时从 plugin_state 的 key set 读取并写入新表，完成后删除旧 state 行；客户端可能需要重新拉取一次 JWKS/metadata。
需要同步更新 application-plugin-spi、database-baseline、oidc-application-plugin、saml-application-plugin、admin-console 及对应测试。
触发条件：需要 SQL 直接查询密钥状态、按密钥做审计/统计、接入 KMS/HSM、多租户或按应用实例分密钥时，再单独开 change。
```

## 二次认证按照安全等级来

目前是按照开关来的

```
分叉四：何时需要二次认证？（这是阻塞性决策，先定这个）

方案	触发依据	代价	说明
A. 全局开关	AppProperties 一个布尔，所有应用一律 2FA	最小	"财务和 wiki 一刀切"，与状态机当初为动态 2FA 设计的初衷不符，但 MVP 可接受
B. 按应用配置（推荐）	应用实例上加宿主字段，只有敏感应用要求	中等	符合 docs/登录流程核心设计决策说明.md 里"同用户不同应用不同强度"的原始设计；列表页天然只对该应用触发
C. 安全等级比较	应用要求等级 > 第一步认证源 securityLevel 时触发	最大	字段都已预留（认证源等级、会话等级目前全是硬编码 5），但等级语义、SSO 会话的等级继承都要定义，适合作为演进方向
```

## 会话有效期与并发控制将在第二步提供，当前页面不提供编辑。
现在用户安全策略没有做 会话有效期和并发控制；

```
背景记录：会话策略为什么在第一步没做
1. 当时是主动拆分，不是遗漏
探索阶段你拍板的三步切分是：第一步只做密码+锁定，第二步单独做会话。拆分理由有三层：

风险隔离：第一步本身已横跨用户目录域、插件契约、内核登录编排、管理端、门户五处，再叠加会话会让登录流程的过期/撤销语义和账号策略混在一个变更里，没法独立评审和回滚。
消费点完全不同：密码/锁定全部收口在用户域（setPassword/verifyPassword/失败服务），改动边界清晰；会话策略的消费点在内核的 LoginFlowEngine、CacheLoginSessionStore、DefaultInternalAppLoginClient，且牵动 login-flow-state 规格最核心的几条不变式。先让策略存储（ud_setting + UserPolicyService）落地，第二步直接复用，不必重建配置管道——这正是 ud_setting 做成通用 KV 而非专用策略表的原因之一。
当时已预见会话段最难的是并发控制，需要单独就"踢旧还是拒新、允许多端还是全局一份"做语义决策，不适合在第一步里顺带拍板。
2. 三个技术硬点（当时就已识别，进入第二步时仍成立）
（1）TTL 与撤销时间戳的耦合。 会话 TTL 现在是部署期配置 AppProperties.sessionTtlSeconds=7200，被四处消费：LoginFlowEngine 建/续会话、LoginServiceImpl 两处传参、DefaultInternalAppLoginClient 的端内会话过期，以及 CacheLoginSessionStore 构造时冻结的撤销条目 TTL。规格要求"撤销时间戳必须覆盖最长会话 TTL"。一旦 TTL 改成管理端可运行时调整，构造时冻结的值就失效：管理员把 TTL 从 2 小时调到 24 小时后，新建会话活 24 小时，但撤销条目仍可能在 2 小时后过期先消失，批量失效（禁用/锁定踢人）会出现旧会话复活窗口。第二步必须先改这处为"写入撤销条目时按当前策略计算覆盖时长"，这是纯内核侧改造，与第一步的用户域工作互不依赖。

（2）触摸续期（touch）从未接线。 CacheLoginSessionStore.touch() 全仓零生产调用者；会话实际只有在新登录流复用已有会话时被 LoginFlowEngine 顺手续期。也就是说规格里写的"用户活动触发 touch 续期"没有活动钩子，当前行为接近固定 TTL。这意味着空闲超时不能直接在现有字段上加个判断就完事——要先回答"什么算活动"（每次 authorize？每次登录接口调用？SSO 会话在业务 API 请求时根本不被 IdP 校验，活动信号只有登录流入口），以及 touch 的写入频率问题（每次活动都回写缓存的放大效应）。

（3）并发计数与现行规格禁令正面冲突。 login-flow-state 明文禁止全量扫描和维护用户→会话索引，统一缓存 SPI 也只有单键原子操作。现有批量失效是"撤销时间戳"单键方案。因此：

并发上限为 1 可以用现有机制实现（新会话建立前先写撤销时间戳），但 LoginSession.createdAt 是秒粒度，撤销判定用 createdAt <= revokedBefore，同秒内"先撤销、后建会话"会把新会话自己误杀，这个时序坑当时就已识别、尚未解决；
并发上限为 N 必须引入 per-user 会话索引，等于推翻现行禁令，需要同步修订规格，并回答孤儿会话计数问题（会话先落缓存、登录态 CAS 后提交，CAS 失败的孤儿按规格不可用，但若在落库时登记索引会占一个名额）。
3. 当时识别但没展开的问题清单（第二步立项时要逐个拍板）
有效期字段集：沿用单一 TTL，还是拆成滑动窗口（空闲）+ 绝对上限（创建起算）两个数；默认值是否保持 7200 秒。
并发的作用域：只数 SSO 会话，还是管理端/门户的端内会话（InternalAppSession，另一套存储和 Cookie）也纳入、是否合并计数。
超限语义：踢最旧、踢全部旧的、还是拒绝新登录。
会话复用时（同浏览器再次 authorize 命中已有会话）绝对上限的起算点是否重置。
策略键放用户域 ud_setting（user.session.*）还是内核自有配置——前者复用现成管道但归属上是用户域的表管内核的参数。
4. 第一步已经为第二步留好的地基
ud_setting 通用 KV：加会话键不用改表结构，UserPolicyService 的整组校验模式可直接扩展。
管理端策略页已实装，AccountPolicyView 的会话段是显式占位卡，改成真实控件时只替换该段。
登录失败计数（缓存窗口 + 落库截止时间）已验证了"短期状态进缓存、权威状态落库"的分工模式，会话计数若走缓存索引可参考同一分工。
当前状态一句话：第二步没有任何代码、规格或配置层面的预留实现，唯一留下的就是 ud_setting 可加键、策略页会话段占位这两处无痛扩展点；其余全部待立项时定。
```


# 架构设计备注
## OIDC和SAML的 OP/IDP 退出，通知RP/SP退出没做   back-channel 

这个退出没做，因为依赖网络，除了实现标准协议依赖的，还需要考虑网络无法从 OP -> RP 的情况下的RP主动轮询

## saml还没实现 AuthnRequest  请求带签名的


