# Proposal

## Why

上个变更（`add-application-access-authorization`）把管理端准入判定写死为"持有内置 `platform-admin` 角色"，应用授权页也不列两个系统应用：管理端准入只能绕到权限系统页间接配置，用户端规则无处可见（发现性差）；更关键的是写死单一角色堵死了将来管理端分级管理的路——第二种管理员身份连门都进不了。本变在授权管理下新增独立的"系统应用授权"菜单列出两个系统应用：管理端应用准入改为可配的内置角色集合（ROLE-only 准入行，默认仅 platform-admin，行为不变），用户端应用展示固定规则说明，为后续功能分级（路线乙）铺好准入层。

## What Changes

- 新增"系统应用授权"菜单与页面（`/authorization/system-apps`，位于应用授权下方）：只列管理端与用户端两个系统应用；应用授权页保持普通应用专属、概念不混杂。
- 管理端应用准入从写死的 platform-admin 改为**可配的准入角色集合**：复用 `application_access_grant` 表，管理端应用只允许维护 `ROLE:identity-hub:<role_code>` 行（只能配角色，不能配用户/机构/组合型）；种子预置 `ROLE:identity-hub:platform-admin` 一行，默认行为与现状一致。判定改为"持有内置系统任一准入角色行中的角色即放行"。
- 防锁死底线：管理端准入角色行至少保留一行（删最后一行拒绝）；`platform-admin` 角色自身的保护不变（不可删、不可禁用、不可清空全部持有者）。上述平台管理员保护规则收拢到权限域内一个守卫类集中校验（`PlatformAdminProtection`），角色服务与用户管理委托它执行，不再分散。
- 用户端应用在页面上只展示固定规则说明（任意已完成登录的用户可进入、不可配置），没有任何维护操作；其准入行仍禁止新增/删除。
- 本期仍**不做**管理端功能级判定（路线乙另行变更）：新增的准入角色持有者与 platform-admin 一样可进入管理端全部功能。

## Capabilities

### New Capabilities

- 无。

### Modified Capabilities

- `application-access-authorization`: 准入维护条文由"系统应用一律不得维护准入行"改为分应用规则——管理端只允许 ROLE 型准入行且至少保留一行，用户端仍禁止；新增"系统应用授权"页面必须列出两系统应用并按各自规则渲染的要求。
- `internal-application-login`: 管理端准入由"必须持有 platform-admin"改为"必须持有管理端准入角色集合（ROLE 准入行）中的任一角色"，默认集合仅含 platform-admin。

## Impact

- 后端：判定服务管理端分支改为按管理端 ROLE 准入行集合判定；授予服务对管理端放开 ROLE-only 并加最后一行守卫（用户端维持拒绝）；permission-impl 新增 `PlatformAdminProtection` 守卫类，`DefaultRoleService` 的删/禁/最后持有者校验与 `isLastPlatformAdminHolder` 委托它；`data.sql` 预置管理端默认准入行（新 seed_state 守卫）。
- 前端：新增系统应用授权页与路由、菜单项；共享选择器增加 ROLE-only 模式。
- 非目标：管理端功能级判定与菜单推导（路线乙）；普通应用准入规则不变；用户/机构型准入不开放给管理端应用。
