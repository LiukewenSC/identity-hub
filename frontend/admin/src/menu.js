/**
 * 规划中页面说明：侧栏结构与可见性改由服务端菜单树驱动（见 permissions.js），
 * 本文件只保留两个尚未实装页面的占位文案，按前端路由路径索引。
 */
export const plannedPageInfo = {
  '/authentication/policy': {
    description: '认证链、多因素认证和风险控制将在后续版本提供。',
    plannedFeatures: ['认证源编排与优先级', '多因素认证', '基于风险的登录拦截']
  },
  '/settings/system': {
    description: '管理员令牌、安全设置和租户设置将在后续版本提供。',
    plannedFeatures: ['管理员令牌轮换', '安全设置', '租户管理']
  }
}

/** 按路由路径取规划页面说明，未登记页面返回空对象。 */
export function plannedInfoByPath(path) {
  return plannedPageInfo[path] || {}
}
