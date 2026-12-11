# Design

## Context

上个变更已把判定层特判做完（管理端看 platform-admin、用户端任意已认证、普通应用走准入行），但管理端判定写死了单一角色且页面不可见。本设计只动两点：管理端准入集合可配（复用准入表 ROLE 行）+ 保护规则收拢一处。其余判定语义不变。

## Goals / Non-Goals

**Goals:** 管理端准入角色集合可经页面维护（ROLE-only）；DEFAULT（种子一行 platform-admin）下行为不变；防锁死（角色行≥1、平台管理员角色与持有者保护不变）；保护规则集中一个类。

**Non-Goals:** 管理端功能级判定/菜单推导（路线乙）；用户端任何配置；普通应用规则变更。

## Decisions

### D1 复用 application_access_grant，管理端 ROLE-only 例外

授予服务对 `identity-hub-admin` 放开维护但限定：只能 ROLE 型、系统恒为内置（findBuiltin 解析，忽略实例行 systemId）、角色须属内置且已启用；用户端维持全拒绝；普通应用不变。删除守卫：平台管理员默认行不可删（其角色本身亦受 PlatformAdminProtection 保护），且管理端准入角色行至少保留一行。种子行 `ROLE:identity-hub:platform-admin`（新 seed_state 键 `builtin-admin-access-v1`，保留区段 ID）。

### D2 判定服务管理端分支泛化

admin 实例改判为：解析其 ROLE 行集合，任一行 ∈ 内置主体装载集合（listSubjects(builtin)）即放行。行只认 ROLE 型（脏数据中的其他型不命中）。无行（种子缺失等异常）失败关闭；正常运行由"至少一行"守卫防空。platform-admin 不再被判定层写死，种子行使默认行为不变。

### D3 保护规则收拢 PlatformAdminProtection

permission-impl 新增单类 `PlatformAdminProtection`（internal 包），集中：isProtectedRole / assertRoleDeletable / assertRoleDisableable / assertNotRemovingLastHolder / isLastHolder / 有效持有者计数。`DefaultRoleService` 的 setEnabled、delete、replaceUserRoles 与 `isLastPlatformAdminHolder` 全部委托它，校验逻辑只此一处；用户管理侧仍经 `RoleService.isLastPlatformAdminHolder` 调用（入口收敛、规则单点）。管理端 ROLE 行"至少一行"守卫属应用域对自身行数的规则，留在授予服务（与角色/持有者保护相邻但分属两域专长，不强行合并跨域类）。
