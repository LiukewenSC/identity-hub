
# 认证源相关
## SAML认证源插件(ok)
## 邮件认证源插件 (ok)
## 认证源实例管理 (ok)
## 认证源实例管理导致的所有插件不可用修复(ok)
## 邮件认证源与邮件通知的复用；ok


# 应用插件相关
## 抽离应用插件 (ok)
## 完成OIDC应用插件 (ok)
## 完成SAML应用插件 (ok)
## 用户端和管理端分离，并且也都作为一个应用插件
## SAML应用插件的IDP发起

## 授权
## 权限系统 (ok)
## 应用授权

# 通知渠道
## 通知插件设计 (ok)
## 邮件通知以及邮箱认证源的改动 (ok)
## 短信通知以及短信认证源的改动 (olk)
## 方糖通知 (ok)


# 后端技术架构
## 统一后端异常，不应该在业务中返回异常实体，而应该抛出异常  (ok)
## 缓存统一  (ok)
## mybatis-plus  (ok)
## 主工程sso-server 分包 (ok)
##
## 初始化脚本
## application-plugin-saml 插件不依赖数据库，需要的数据保存在instance中

# 管理接口相关
## 账号管理  ok
## 组织机构管理   ok

# 其它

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

# 架构设计备注
## OIDC和SAML的 OP/IDP 退出，通知RP/SP退出没做   back-channel 

这个退出没做，因为依赖网络，除了实现标准协议依赖的，还需要考虑网络无法从 OP -> RP 的情况下的RP主动轮询

## saml还没实现 AuthnRequest  请求带签名的


