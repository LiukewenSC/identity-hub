/**
 * 组织机构树的前端工具：查找、路径、后代和带 disabled 的克隆。
 */

/**
 * 深度优先查找部门节点。
 *
 * @param {Array} nodes 部门树
 * @param {string|number} id 部门 ID
 * @returns {object|null} 命中节点
 */
export function findDepartmentNode(nodes, id) {
  if (id === null || id === undefined || id === '') return null
  const target = String(id)
  for (const node of nodes || []) {
    if (String(node.id) === target) return node
    const found = findDepartmentNode(node.children || [], target)
    if (found) return found
  }
  return null
}

/**
 * 返回从根到目标部门的节点路径。
 *
 * @param {Array} nodes 部门树
 * @param {string|number} id 部门 ID
 * @returns {Array} 路径节点
 */
export function findDepartmentPath(nodes, id) {
  if (id === null || id === undefined || id === '') return []
  const target = String(id)
  for (const node of nodes || []) {
    if (String(node.id) === target) return [node]
    const childPath = findDepartmentPath(node.children || [], target)
    if (childPath.length) return [node, ...childPath]
  }
  return []
}

/**
 * 收集节点自身及全部后代的 ID。
 *
 * @param {object|null} node 部门节点
 * @returns {Set<string>} ID 集合
 */
export function collectDepartmentIds(node) {
  const ids = new Set()
  if (!node) return ids
  ids.add(String(node.id))
  for (const child of node.children || []) {
    for (const id of collectDepartmentIds(child)) {
      ids.add(id)
    }
  }
  return ids
}

/**
 * 克隆部门树，并按规则写入 disabled 标记，供 el-tree-select 使用。
 *
 * @param {Array} nodes 部门树
 * @param {(node: object) => boolean} isDisabled 判断节点是否禁用
 * @returns {Array} 克隆后的树
 */
export function cloneDepartmentTree(nodes, isDisabled) {
  return (nodes || []).map((node) => ({
    ...node,
    disabled: isDisabled(node),
    children: cloneDepartmentTree(node.children || [], isDisabled)
  }))
}

/**
 * 扁平化部门树。
 *
 * @param {Array} nodes 部门树
 * @returns {Array} 扁平节点列表
 */
export function flattenDepartmentTree(nodes) {
  const result = []
  for (const node of nodes || []) {
    result.push(node)
    result.push(...flattenDepartmentTree(node.children || []))
  }
  return result
}
