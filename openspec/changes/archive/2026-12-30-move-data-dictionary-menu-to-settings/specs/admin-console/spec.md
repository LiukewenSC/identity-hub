# admin-console Spec Delta

## MODIFIED Requirements

### Requirement: 数据字典页面必须具备定义管理能力

管理端 SHALL 在设置下提供数据字典正式页面（`/settings/dictionary`），在卡片顶部以横向 Tab 展示“用户 / 部门 / 角色”三个类型（分别对应 `USER` / `DEPT` / `ROLE`，默认选中“用户”），分页展示当前类型定义并支持新增、编辑与删除；操作按钮 MUST 按 `data-dictionary` 操作显隐，页面 MUST 提供加载态、空态与后端业务错误提示，且 MUST NOT 提供“全部类型”筛选、类型下拉、查询、重置或关键字搜索。

#### Scenario: 打开数据字典页面

- **WHEN** 持有 `data-dictionary.read` 的管理员点击设置下的数据字典菜单
- **THEN** 侧栏 MUST 高亮设置与数据字典菜单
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
