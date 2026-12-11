# application-access-authorization Specification

## Purpose

定义应用准入授权：管理员为每个普通应用配置可进入的主体（用户、部门、角色），SSO 在签发任何协议凭据之前按准入行判定当前登录人是否能进入该应用，行内/行外语义失败关闭。

## Requirements

### Requirement: 准入授权必须按字符串主体存储且与权限系统解耦

每条准入授权 MUST 以一行表示某应用的一个准入主体，以字符串表达式存储且第一段恒为类型（`USER`/`DEPT`/`RELATIONDEPT`/`ROLE`/`DEPT_ROLE`），据此解析其余段：`USER:<employee_no>`、`DEPT:<dept_code>`、`RELATIONDEPT:<dept_code>`、`ROLE:<system_code>:<role_code>`、`DEPT_ROLE:<dept_code>:<system_code>:<role_code>`。前三型 MUST 直接关联用户目录事实、不带系统段；后两型的角色段 MUST 内嵌系统 code，表上 MUST NOT 设系统引用列。各 code 段 MUST 满足统一 code 规则、不含 `:`。同一应用同一表达式 MUST 至多一行。

#### Scenario: 保存用户型准入行

- **WHEN** 管理员为某应用添加 `USER:E0002` 准入行
- **THEN** 系统 MUST 持久化该行
- **AND** 列表回显 MUST 展示主体类型与完整表达式

#### Scenario: 重复准入行被拒绝

- **WHEN** 管理员再次为同一应用添加相同的表达式
- **THEN** 系统 MUST 拒绝第二行
- **AND** 已有行 MUST 保持不变

#### Scenario: 同名角色不同系统可并存

- **WHEN** 两个权限系统各有 code 为 `admin` 的角色
- **THEN** 系统 MUST 允许两行 `ROLE:<系统A code>:admin` 与 `ROLE:<系统B code>:admin` 分别存在（表达式不同）
- **AND** 两行 MUST NOT 被视为同一准入

### Requirement: 准入主体引用必须存在且可用

写入准入行时系统 MUST 校验被引主体存在且可用：`USER` 的用户 MUST 存在且未归档；`DEPT`、`RELATIONDEPT`、`DEPT_ROLE` 的部门 MUST 存在且未归档；`ROLE`、`DEPT_ROLE` 的角色 MUST 属于应用当前绑定的权限系统、所属系统 MUST 启用、角色 MUST 启用。应用未绑定权限系统时，角色型准入（`ROLE`、`DEPT_ROLE`）MUST 被拒绝；引用不存在的工号、部门 code 或角色 code MUST 被拒绝且 MUST NOT 写入任何行。

#### Scenario: 未知工号被拒绝

- **WHEN** 管理员以不存在的 `employee_no` 保存 `USER` 型准入行
- **THEN** 系统 MUST 拒绝写入
- **AND** 错误 MUST 只指出字段与原因类别，不回显提交值

#### Scenario: 归档部门被拒绝

- **WHEN** 管理员以已归档部门的 `dept_code` 保存 `DEPT` 型准入行
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 未绑定时添加角色型准入被拒绝

- **WHEN** 目标应用未绑定任何权限系统且管理员保存 `ROLE` 型准入行
- **THEN** 系统 MUST 拒绝写入并提示先绑定权限系统

#### Scenario: 跨系统角色被拒绝

- **WHEN** 应用绑定权限系统 A 而准入行引用只属于权限系统 B 的角色
- **THEN** 系统 MUST 拒绝写入

### Requirement: 准入判定必须失败关闭

普通应用的准入判定 MUST 在用户完成认证、身份已知后进行：用户在该应用的准入行中任一行命中时才可进入，全部未命中 MUST 拒绝。应用没有任何准入行时 MUST 无人可进入。`USER` 行命中当且仅当行内工号等于当前用户；`DEPT` 行命中当且仅当当前用户直属部门（含兼职）含行内部门；`RELATIONDEPT` 行命中当且仅当当前用户的部门祖先链含行内部门；`ROLE` 行命中当且仅当行内系统启用、该系统为应用绑定系统且当前用户在该系统持有行内角色；`DEPT_ROLE` 行命中当且仅当 `ROLE` 条件成立且直属部门含行内部门。已归档、已锁定或已禁用的用户 MUST 无任何命中。绑定系统被禁用时角色型行 MUST 不生效，用户与部门型行 MUST 仍按用户目录事实判定。

#### Scenario: 零准入行无人可进入

- **WHEN** 某普通应用不存在任何准入行且任一已认证用户发起授权
- **THEN** 系统 MUST 拒绝并返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 签发授权码或任何协议凭据

#### Scenario: 上级部门准入覆盖下级部门用户

- **WHEN** 应用存在 `RELATIONDEPT:D001` 行而当前用户直属部门为 D001 的子部门
- **THEN** 系统 MUST 判定命中并允许进入

#### Scenario: 直属部门准入不覆盖下级

- **WHEN** 应用仅存在 `DEPT:D001` 行而当前用户直属部门为 D001 的子部门且无其他行命中
- **THEN** 系统 MUST 拒绝并返回 `APP_ACCESS_DENIED`

#### Scenario: 部门角色组合缺一不可

- **WHEN** 应用存在 `DEPT_ROLE:D001:admin` 行且当前用户在绑定系统中持有 `admin` 但直属部门不是 D001
- **THEN** 系统 MUST 拒绝进入

### Requirement: 准入判定必须在签发凭据之前执行

准入判定 MUST 位于两种签发路径中插件生成凭据（授权码）之前：无 IdP 会话、完成认证后的路径与已有会话快速回跳路径都 MUST 先判定后签发。判定拒绝时系统 MUST 返回 `APP_ACCESS_DENIED` 统一错误，MUST NOT 调用插件签发、MUST NOT 向应用回调任何凭据；登录页在该错误下 MUST 呈现终态提示（无此应用访问权限、请联系管理员）且 MUST NOT 自动重试。已有会话快速路径发生在浏览器顶层导航，该路径拒绝 MUST 以统一错误响应呈现错误码（与既有应用解析失败一致），不要求渲染登录页终态。判定通过时既有签发行为 MUST 保持不变。

#### Scenario: 完成认证后被拒绝不签发

- **WHEN** 用户完成认证后进入 `fetchResult` 而准入判定未命中
- **THEN** 系统 MUST 返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 生成授权码、MUST NOT 重定向到应用回调地址

#### Scenario: 已有会话快速路径同样被拒绝

- **WHEN** 已持有 IdP 会话的用户经快速路径进入无准入行命中的普通应用
- **THEN** 系统 MUST 返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 签发任何凭据

#### Scenario: 判定通过签发不变

- **WHEN** 任一路径的准入判定命中
- **THEN** 系统 MUST 按既有行为签发授权码并回跳

### Requirement: 准入维护必须受管理端准入保护且即时生效

准入行的新增、列表与删除 MUST 只经管理端接口完成并受管理端登录准入保护；未通过管理端准入者 MUST NOT 读到或修改任何准入行。删除准入行 MUST 立即影响后续判定（下一次授权按剩余行判定）。应用的权限系统绑定变更 MUST 在存在角色型准入行时被拒绝，提示先删除角色型准入行；不存在角色型行时绑定变更 MUST 保持可用且 MUST NOT 改变用户与部门型准入行。内部系统应用的准入行维护按应用区分：管理端应用（`identity-hub-admin`）MUST 只允许维护 `ROLE` 型准入行（系统恒为内置系统），新增非 ROLE 型行 MUST 被拒绝，且 MUST 保留至少一行准入角色行（删除最后一行 MUST 被拒绝）；用户端应用（`identity-hub-portal`）MUST NOT 维护任何准入行。

#### Scenario: 删除准入行后立即拒绝

- **WHEN** 管理员删除某应用最后一行准入后该应用被原被授用户再次访问
- **THEN** 系统 MUST 按无准入行失败关闭拒绝

#### Scenario: 系统应用不得维护准入行

- **WHEN** 管理员对用户端系统应用请求新增准入行
- **THEN** 系统 MUST 拒绝并提示系统应用不适用准入行
- **AND** 系统应用准入 MUST 仍按内部应用规则判定

#### Scenario: 管理端只允许角色型准入行

- **WHEN** 管理员对管理端应用请求新增 USER、DEPT、RELATIONDEPT 或 DEPT_ROLE 型准入行
- **THEN** 系统 MUST 拒绝写入

#### Scenario: 平台管理员准入行不可删除

- **WHEN** 管理员试图删除管理端应用的平台管理员默认准入行（`ROLE:identity-hub:platform-admin`）
- **THEN** 系统 MUST 拒绝删除
- **AND** 该准入行 MUST 保持存在

#### Scenario: 管理端最后一行准入角色不可删

- **WHEN** 管理员试图删除管理端应用仅剩的一行准入角色行
- **THEN** 系统 MUST 拒绝删除
- **AND** 该准入行 MUST 保持存在

#### Scenario: 存在角色型准入时拒绝换绑

- **WHEN** 管理员试图把存在 `ROLE` 型准入行的应用换绑到另一权限系统或清除绑定
- **THEN** 系统 MUST 拒绝操作
- **AND** 现有绑定与准入行 MUST 保持不变

### Requirement: 系统管理员不得豁免外部应用准入

持有内置系统管理员角色的用户访问普通应用时，准入判定 MUST 与普通用户相同：无准入行命中 MUST 被拒绝，MUST NOT 因持有管理员角色自动放行。管理员角色只决定管理端准入与用户端进入资格，不决定任何普通应用的进入资格。

#### Scenario: 系统管理员无准入行时进入外部应用被拒

- **WHEN** 持有内置系统管理员角色的用户访问没有任何准入行命中的普通应用
- **THEN** 系统 MUST 返回 `APP_ACCESS_DENIED`
- **AND** MUST NOT 签发任何凭据

### Requirement: 系统应用授权页面必须列出两个系统应用并按规则渲染

管理端 SHALL 在授权管理下提供"系统应用授权"页面（`/authorization/system-apps`，位于应用授权下方），列表 MUST 只包含管理端与用户端两个系统应用。选中管理端应用时页面 MUST 展示准入角色行列表（角色展示名与表达式）并支持新增角色行与删除角色行（新增只能选内置系统角色）；选中用户端应用时页面 MUST 只展示固定规则说明（任意已完成登录的用户可进入、不可配置），MUST NOT 提供准入维护操作。页面 MUST NOT 因此改变应用授权页对普通应用的准入行维护。

#### Scenario: 系统应用列表可见

- **WHEN** 管理员打开系统应用授权页面
- **THEN** 列表 MUST 包含管理端与用户端两个系统应用

#### Scenario: 管理端准入角色可维护

- **WHEN** 管理员选中管理端应用并新增一行准入角色
- **THEN** 页面 MUST 保存该 ROLE 行并展示其表达式与角色展示名

#### Scenario: 用户端只读说明

- **WHEN** 管理员选中用户端应用
- **THEN** 页面 MUST 显示登录完成即可进入的固定规则说明
- **AND** MUST NOT 显示新增或删除准入行入口
