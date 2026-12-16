# Spec Delta

## ADDED Requirements

### Requirement: 认证插件必须能声明默认图片资源

系统 SHALL 允许认证插件在插件 JAR 内提供 `META-INF/authentication-plugin/{pluginId}/default-icon.png` 并声明该资源位置。默认方法 MUST 按该约定返回位置，插件可覆盖。未提供声明、资源不存在或资源内容不是 png、jpeg、webp 位图时，宿主 MUST 将其视为无默认图；插件 MUST 仍可加载并参与认证，宿主 MUST NOT 因此阻断公开登录流程。

#### Scenario: 插件提供合法默认图

- **WHEN** 已加载插件声明的默认图资源存在且内容为合法位图
- **THEN** 宿主 MUST 能读取该图片作为该插件的默认图
- **AND** 引用该插件的实例在无自定义图片时 MUST 能展示该默认图

#### Scenario: 插件未提供默认图

- **WHEN** 已加载插件未声明默认图位置或对应资源不存在
- **THEN** 宿主 MUST 将该插件视为无默认图
- **AND** 该插件 MUST 仍可参与认证，公开登录流程 MUST 不受影响

#### Scenario: 默认图资源非法

- **WHEN** 已加载插件声明的默认图资源存在但内容不是 png、jpeg、webp 位图
- **THEN** 宿主 MUST 将其视为无默认图且 MUST NOT 对外提供该资源
- **AND** 该插件 MUST 仍可参与认证，公开登录流程 MUST 不受影响
