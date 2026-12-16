# Spec Delta

## ADDED Requirements

### Requirement: 缓存损坏值的读取不得无条件删除条目

读取到无法解码的缓存值时，实现 MUST NOT 无条件删除该 key。实现只能二选一：立即以失败关闭向上抛出缓存异常，或仅当 key 的当前值仍是本次读到的损坏原值时才精确删除。并发下另一写入方刚写入的新值 MUST NOT 被读方删除。

#### Scenario: 损坏值失败关闭且不删 key

- **WHEN** 某权威条目（如会话、登录态）的值无法解码（内容损坏或类型变更）
- **THEN** 读取 MUST 以失败关闭方式报错（或返回未命中），且 MUST NOT 无条件删除该 key

#### Scenario: 并发新写入的值不被误删

- **WHEN** 一方读到损坏旧值期间，另一方已把该 key 覆盖为合法新值
- **THEN** 先读方的损坏处理 MUST NOT 删除该合法新值，后续读取 MUST 能得到新值
