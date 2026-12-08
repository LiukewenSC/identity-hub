# Spec Delta

## MODIFIED Requirements

### Requirement: Userinfo 必须返回用户声明

系统 SHALL 提供 userinfo 端点，使用 Bearer access token 查询 token 对应用户并返回 OIDC 风格声明。声明 MUST 至少包含 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`。缺失、无效或过期 token MUST 返回 401 与 `invalid_token`。

#### Scenario: 合法 access token 查询 userinfo

- **WHEN** SP 使用有效 Bearer token 请求 userinfo
- **THEN** 系统 MUST 返回该用户的 `sub`、`employee_no`、`dept_code`、`dept_codes`、`preferred_username`、`name`、`email` 与 `phone_number`
- **AND** `sub` MUST 等于工号 `employee_no`

#### Scenario: 用户有多个部门

- **WHEN** 用户有一个主部门和一个或多个兼职部门
- **THEN** `dept_code` MUST 等于主部门编码
- **AND** `dept_codes` MUST 包含主部门和兼职部门的完整编码集合

#### Scenario: 声明不包含内部 ID

- **WHEN** 系统生成 OAuth2 userinfo 响应
- **THEN** 响应 MUST NOT 包含数字用户 ID 或数字部门 ID
- **AND** MUST NOT 因内部 ID 变化改变对外用户标识

#### Scenario: 缺失 Bearer token

- **WHEN** userinfo 请求没有 `Authorization: Bearer` 头
- **THEN** 系统 MUST 返回 401 与 `invalid_token`
- **AND** MUST NOT 返回任何用户声明
