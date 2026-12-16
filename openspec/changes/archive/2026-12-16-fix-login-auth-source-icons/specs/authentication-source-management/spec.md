# Spec Delta

## ADDED Requirements

### Requirement: 登录页认证源图片成功渲染时必须以中性底呈现

登录页 SHALL 在认证源图片加载成功时以透明中性底展示图片，MUST NOT 以与所属插件主色同色系的瓦片底色掩盖透明图片的边缘；图片内容 MUST 完整可见。

#### Scenario: 插件默认图正常展示

- **WHEN** 已启用认证源实例未设置自定义图标、所属插件提供合法默认图且公开取流端点返回图片
- **THEN** 登录页 MUST 展示该默认图渲染结果
- **AND** 图标瓦片 MUST NOT 呈现插件主色渐变底

#### Scenario: 自定义图正常展示

- **WHEN** 认证源实例已设置自定义图标且公开取流端点返回自定义图片
- **THEN** 登录页 MUST 展示自定义图且瓦片 MUST 使用透明中性底

#### Scenario: 同插件实例共用默认图以名称区分

- **WHEN** 两个已启用实例所属插件相同且均未设置自定义图标
- **THEN** 登录页 MUST 为两者展示同一插件默认图
- **AND** 列表 MUST 以实例名称区分两者

### Requirement: 登录页认证源无图占位必须按所属插件区分

登录页 SHALL 在图片不可用时按认证源所属插件标识 `authenticationPluginId` 选择占位图标与瓦片样式，MUST NOT 依赖公开列表的 `authType` 取值（仅 `INLINE`/`REDIRECT`）选择占位；内置 SAML 与短信验证码插件 MUST 使用彼此可区分的占位。

#### Scenario: SAML 无图占位可区分

- **WHEN** SAML 认证源实例的公开取流返回不存在或失败
- **THEN** 登录页 MUST 以 SAML 专属占位图标展示该实例
- **AND** 该占位 MUST NOT 与短信验证码实例的占位相同

#### Scenario: 短信验证码无图占位可区分

- **WHEN** 短信验证码认证源实例的公开取流返回不存在或失败
- **THEN** 登录页 MUST 以短信专属占位图标展示该实例
- **AND** 用户 MUST 能从占位在列表中直接区分短信验证码与 SAML 实例

#### Scenario: 未知插件通用占位不阻断流程

- **WHEN** 某插件未提供默认图且其实例未设置自定义图标
- **THEN** 登录页 MUST 以通用占位展示该实例
- **AND** 用户 MUST 仍能选择该实例发起认证
