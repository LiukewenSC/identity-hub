import { reactive } from 'vue'

/**
 * 当前登录人在内置权限系统下的授权视图：操作集与过滤后的菜单树。
 * 由外壳在会话确认后加载一次，供侧栏渲染、路由守卫与按钮显隐共用；
 * 后端接口判定仍是最终边界，前端不以此状态代替校验。
 */
export const permissionState = reactive({
  loaded: false,
  operations: [],
  menus: []
})

const operationSet = () => new Set(permissionState.operations.map((op) => `${op.functionCode}.${op.operationCode}`))

/** 写入当前用户权限视图（登出或加载失败时传 null 清空）。 */
export function setMyPermissions(payload) {
  permissionState.operations = payload?.operations || []
  permissionState.menus = payload?.menus || []
  permissionState.loaded = true
}

/** 是否持有指定功能操作（`*` 展开在服务端完成，前端按具体操作精确匹配）。 */
export function hasOperation(functionCode, operationCode) {
  return operationSet().has(`${functionCode}.${operationCode}`)
}

/** 深度优先展开菜单树全部节点。 */
export function flattenMenus(nodes = permissionState.menus, out = []) {
  for (const node of nodes) {
    out.push(node)
    flattenMenus(node.children || [], out)
  }
  return out
}

/** 侧栏可见页面路径（未隐藏 MENU 节点，按树序）。 */
export function visibleMenuPaths() {
  return flattenMenus()
    .filter((node) => node.type === 'MENU' && !node.hidden && node.path)
    .map((node) => node.path)
}

/** 首个可见页面路径（动态默认落地）。 */
export function firstVisibleMenuPath() {
  return visibleMenuPaths()[0] || null
}

/** 目标路径是否落在可见菜单内（含其子路径如权限系统详情）。 */
export function isPathVisible(path) {
  return visibleMenuPaths().some((menuPath) => path === menuPath || path.startsWith(`${menuPath}/`))
}

/** 按路由路径在当前菜单树中定位节点（取最长匹配的菜单项）。 */
export function findMenuByPath(path) {
  const items = flattenMenus().filter((node) => node.type === 'MENU' && node.path)
  const exact = items.find((item) => item.path === path)
  if (exact) {
    return exact
  }
  return items
    .filter((item) => path.startsWith(`${item.path}/`))
    .sort((left, right) => right.path.length - left.path.length)[0] || null
}

/** 解析菜单 meta JSON（规划中标记等），解析失败按空对象处理。 */
export function parseMenuMeta(node) {
  if (!node?.meta) {
    return {}
  }
  try {
    return JSON.parse(node.meta) || {}
  } catch {
    return {}
  }
}
