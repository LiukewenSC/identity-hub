# Spec Delta

## REMOVED Requirements

### Requirement: 外部身份必须通过显式绑定映射本地账号

**Reason**: 认证源实例已支持 `user_field_mapping`，不再需要独立的显式外部身份绑定记录。

**Migration**: 改用 `local-user-field-mapping` 能力，将 OIDC `sub` 或 SAML `NameID` 直接映射到本地账号白名单字段；开发阶段重建 SQLite 数据库。

### Requirement: 未绑定外部身份必须拒绝且不得自动建号

**Reason**: 显式绑定模型被删除，未匹配行为由本地字段映射能力统一规定。

**Migration**: 当协议主体在 `user_field_mapping` 指定字段中不存在时，继续拒绝登录且不自动建号。

### Requirement: 本地账号状态必须决定绑定是否可用

**Reason**: 绑定记录不再存在，但账号状态校验仍是登录完成的必要条件。

**Migration**: 由 `local-user-field-mapping` 能力保留禁用、锁定、归档账号的拒绝行为。

### Requirement: 身份绑定必须支持未来 SAML 复用

**Reason**: 本地用户映射已与协议解耦，可直接复用于 SAML `NameID`。

**Migration**: SAML 插件使用实例的 `user_field_mapping` 解析本地账号，无需新增绑定表或主流程分支。

### Requirement: 初始演示身份必须显式绑定

**Reason**: 演示身份改为通过字段映射定位，不再需要预置绑定记录。

**Migration**: 将 OIDC 演示实例的 `user_field_mapping` 配置为 `username`，使 `sub=admin` 映射到本地 `admin` 账号。
