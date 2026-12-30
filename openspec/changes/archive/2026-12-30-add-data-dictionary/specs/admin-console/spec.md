# admin-console Spec Delta

## ADDED Requirements

### Requirement: 数据字典页面必须具备定义管理能力

管理端 SHALL 在账号管理下提供数据字典正式页面（`/accounts/dictionary`），在卡片顶部以横向 Tab 展示“用户 / 部门 / 角色”三个类型（分别对应 `USER` / `DEPT` / `ROLE`，默认选中“用户”），分页展示当前类型定义并支持新增、编辑与删除；操作按钮 MUST 按 `data-dictionary` 操作显隐，页面 MUST 提供加载态、空态与后端业务错误提示，且 MUST NOT 提供“全部类型”筛选、类型下拉、查询、重置或关键字搜索。

#### Scenario: 打开数据字典页面

- **WHEN** 持有 `data-dictionary.read` 的管理员点击账号管理下的数据字典菜单
- **THEN** 侧栏 MUST 高亮账号管理与数据字典菜单
- **AND** 页面 MUST 默认选中“用户”Tab 并请求 `page`、`size` 与 `type=USER`
- **AND** Tab 工具栏 MUST 显示“当前：用户字典 · 共 N 条”与“新增字典”操作
- **AND** 表格 MUST 展示字典编码、名称、值类型、大小限制、加密标记、默认值、备注、创建时间、修改时间与操作列，且 MUST NOT 展示类型列

#### Scenario: 切换类型 Tab 与分页

- **WHEN** 管理员切换到“部门”Tab
- **THEN** 请求 MUST 携带 `type=DEPT` 且页码 MUST 回到第一页
- **AND** 列表 MUST 只展示 DEPT 类型定义且分页总数同步更新
- **WHEN** 管理员修改每页条数
- **THEN** 列表 MUST 按新条数查询并回到第一页，且保留当前 Tab 的类型

#### Scenario: 新增定义固定跟随当前 Tab

- **WHEN** 管理员在“用户”Tab 点击新增字典并选择 TEXT、NUMBER、LIST 或 BOOLEAN
- **THEN** 弹窗标题 MUST 为“新增用户字典”且 MUST NOT 提供字典类型选择控件
- **AND** 表单 MUST 按值类型条件化展示最大明文长度、最大十进制值、有序选项编辑器或三态布尔默认值
- **AND** 编码、名称与当前类型必填配置 MUST 校验
- **AND** 请求体 `type` MUST 固定取打开弹窗时的当前 Tab 类型，成功后关闭弹窗并刷新当前 Tab 列表

#### Scenario: 编辑定义保持不可变字段只读

- **WHEN** 管理员打开已有定义的编辑弹窗
- **THEN** 类型、字典编码、值类型与加密标记 MUST 只读展示且不可修改
- **AND** 允许修改名称、备注、大小限制、LIST 选项与默认值
- **AND** 清空备注或默认值 MUST 以空值显式提交，成功后刷新列表并保留当前页与当前 Tab

#### Scenario: 删除定义二次确认并提示级联清理

- **WHEN** 管理员点击删除并在确认框确认
- **THEN** 确认框 MUST 明确提示会同时清空所有对象上该定义已填的值
- **AND** 删除成功后 MUST 刷新列表并保留当前分页与当前 Tab
- **WHEN** 管理员取消删除
- **THEN** MUST NOT 发送删除请求

#### Scenario: 后端拒绝时保留输入与错误原因

- **WHEN** 新增、编辑或删除因重复编码、非法配置或默认值失效被后端拒绝
- **THEN** 页面 MUST 展示后端业务错误原因
- **AND** 弹窗输入或当前列表与分页状态 MUST 保持不变

#### Scenario: 操作按钮按权限显隐

- **WHEN** 用户只持有 `data-dictionary.read` 而没有新增、编辑或删除操作
- **THEN** 页面 MUST 可查看定义列表
- **AND** 新增、编辑与删除按钮 MUST NOT 呈现

### Requirement: 组织对象弹窗必须接入动态字典字段

用户、部门抽屉与权限系统角色弹窗 SHALL 按对象类型（USER / DEPT / ROLE）加载字典定义并渲染扩展字段；角色编辑 MUST 先读取角色详情中的 `dicts`。定义加载中 MUST 显示加载状态，加载失败 MUST 显示失败与重试入口且不阻塞基础资料保存；加载中、加载失败或当前类型无定义时提交 MUST 不携带 `dicts` 字段以保留后端原值。

#### Scenario: 打开用户或部门弹窗加载对应定义

- **WHEN** 管理员打开用户新增或编辑抽屉
- **THEN** 页面 MUST 请求 `type=USER` 的字典定义并渲染扩展字段区
- **WHEN** 管理员打开部门新增或编辑抽屉
- **THEN** 页面 MUST 请求 `type=DEPT` 的字典定义并渲染扩展字段区

#### Scenario: 编辑角色时加载角色详情与 ROLE 定义

- **WHEN** 管理员打开角色编辑弹窗
- **THEN** 页面 MUST 通过角色详情接口读取该角色的 `dicts`
- **AND** 请求 `type=ROLE` 的字典定义并渲染扩展字段区
- **AND** MUST NOT 向角色列表请求新增 `dicts` 字段

#### Scenario: 类型无定义时不渲染且不阻塞保存

- **WHEN** 当前对象类型没有任何字典定义且管理员保存基础资料修改
- **THEN** 弹窗 MUST 不渲染字典输入
- **AND** 提交请求 MUST 不包含 `dicts` 且基础资料 MUST 正常保存

#### Scenario: 定义加载失败不误清空已有值

- **WHEN** 编辑对象时字典定义加载失败，管理员仍提交基础资料修改
- **THEN** 扩展字段区 MUST 显示失败与重试入口
- **AND** 提交请求 MUST 不包含 `dicts`
- **AND** 该对象已有字典值 MUST 保持不变

#### Scenario: 加密字段明文展示

- **WHEN** 弹窗展示 `encrypted=true` 定义对应的有效字典值
- **THEN** 字段 MUST 按普通字段明文回填或展示
- **AND** MUST NOT 显示掩码或密文

### Requirement: 动态字典字段必须按类型校验并全量提交

动态字段 SHALL 按定义值类型渲染：TEXT 为文本输入且最大长度取 `maxLength`，NUMBER 接受负数与小数并按 `maxValue` 校验，LIST 显示选项 `label`、提交选项 `value` 且可清空，BOOLEAN 提供“未设置 / 是 / 否”三态。默认值 MUST 仅作占位提示，有效值等于当前默认值时 MUST 按未覆盖回填为空或未设置；编辑提交 MUST 携带该类型全部定义编码的完整 `dicts` 映射，清空、未填或视为未覆盖的字段 MUST 提交空字符串。

#### Scenario: 默认值按未覆盖回填

- **WHEN** 编辑对象时某字段的有效值等于当前定义默认值
- **THEN** 字段控件 MUST 显示为空或“未设置”状态
- **AND** 默认值 MUST 以占位提示或说明文案展示，不作为已填值回填

#### Scenario: 显式值回填并全量提交

- **WHEN** 编辑对象时某字段的有效值不等于当前默认值，管理员修改其它字段后保存
- **THEN** 该字段 MUST 以显式值回填
- **AND** 请求体 `dicts` MUST 包含该类型全部定义编码，显式值提交原值，清空或未覆盖字段提交空字符串

#### Scenario: 清空 LIST 或 BOOLEAN 字段回退默认值

- **WHEN** 管理员清空 LIST 下拉或把 BOOLEAN 控件切回“未设置”后保存
- **THEN** 请求体对应编码的值 MUST 为空字符串
- **AND** 保存成功后字段 MUST 展示定义默认值或占位符

#### Scenario: 按类型校验阻止非法提交

- **WHEN** 用户在 TEXT 字段输入超过 `maxLength` 的字符、在 NUMBER 字段输入非法十进制或超过 `maxValue`，或填写已失效的 LIST 选项
- **THEN** 页面 MUST 阻止提交并在对应字段提示错误
- **AND** MUST NOT 发送保存请求

#### Scenario: 后端校验失败保留输入

- **WHEN** 后端因字典编码、值格式、选项或其它业务校验拒绝保存
- **THEN** 页面 MUST 展示后端错误原因
- **AND** 弹窗 MUST 保留当前已填内容
