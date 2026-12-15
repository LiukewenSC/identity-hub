# Spec Delta

## ADDED Requirements

### Requirement: 应用实例图标必须作为宿主字段维护

系统 SHALL 将应用图标引用 `iconFileId` 作为应用实例的宿主字段保存，它与既有 `systemId`、`requireSecondAuth` 同级，MUST NOT 进入插件私有配置 `application_plugin_attributes`，MUST NOT 在列表或详情响应中泄露插件配置值、密钥或文件存储地址。`iconFileId` 为可空字段，创建时未提交 MUST 默认为空；修改 MUST 允许更新或显式清空。非空图标引用 MUST 指向存在且就绪、业务类型为应用图标类的文件，校验不通过 MUST 拒绝更新且 MUST NOT 改变已有图标引用。内部系统应用的图标修改 MUST 遵循既有「禁止编辑」要求被拒绝。

#### Scenario: 管理员为应用设置图标

- **WHEN** 管理员上传位图图标并在创建或修改应用实例时提交其文件引用
- **THEN** 系统 MUST 校验文件就绪与业务类型后保存图标引用
- **AND** 管理列表与详情 MUST 返回该图标引用（雪花 ID 按字符串表示）

#### Scenario: 无效图标引用被拒绝且不改变既有值

- **WHEN** 提交的图标文件不存在、已删除或业务类型不是应用图标类
- **THEN** 系统 MUST 拒绝本次创建或修改
- **AND** 已有实例的图标引用 MUST 保持不变

#### Scenario: 清空图标恢复无图标展示

- **WHEN** 管理员显式清空应用实例的图标引用
- **THEN** 系统 MUST 保存空引用
- **AND** 后续列表与详情 MUST 返回空图标引用

#### Scenario: 内部系统应用图标修改被拒绝

- **WHEN** 修改请求试图设置或清空内部系统应用实例的图标引用
- **THEN** 系统 MUST 拒绝该修改
- **AND** MUST NOT 改变已存储的实例
