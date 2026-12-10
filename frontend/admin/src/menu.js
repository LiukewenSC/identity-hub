import { Document, Grid, Key, Lock, Setting, User } from '@element-plus/icons-vue'

/**
 * 管理端 5A 侧栏菜单：ready 为已实现页面，planned 为占位页面。
 * 菜单顺序固定为账号、认证、授权、应用、审计、设置。
 */
export const menuGroups = [
  {
    key: 'accounts',
    title: '账号管理',
    icon: User,
    children: [
      {
        key: 'accounts-org-users',
        title: '组织与人员',
        path: '/accounts/org-users',
        status: 'ready'
      },
      {
        key: 'accounts-policy',
        title: '账号策略',
        path: '/accounts/policy',
        status: 'planned',
        description: '密码策略、锁定策略和会话策略将在后续版本提供。',
        plannedFeatures: ['密码强度与过期策略', '登录失败锁定策略', '会话有效期与并发控制']
      }
    ]
  },
  {
    key: 'authentication',
    title: '认证管理',
    icon: Key,
    children: [
      {
        key: 'authentication-sources',
        title: '认证源',
        path: '/authentication/sources',
        status: 'ready'
      },
      {
        key: 'authentication-policy',
        title: '登录策略',
        path: '/authentication/policy',
        status: 'planned',
        description: '认证链、多因素认证和风险控制将在后续版本提供。',
        plannedFeatures: ['认证源编排与优先级', '多因素认证', '基于风险的登录拦截']
      }
    ]
  },
  {
    key: 'authorization',
    title: '授权管理',
    icon: Lock,
    children: [
      {
        key: 'authorization-roles',
        title: '角色与权限',
        path: '/authorization/roles',
        status: 'planned',
        description: '角色、权限点和授权关系将在后续版本提供。',
        plannedFeatures: ['角色管理', '权限点管理', '管理员授权']
      },
      {
        key: 'authorization-apps',
        title: '应用授权',
        path: '/authorization/apps',
        status: 'planned',
        description: '用户、部门与应用之间的访问授权将在后续版本提供。',
        plannedFeatures: ['应用访问策略', '用户与部门授权', '授权审计']
      }
    ]
  },
  {
    key: 'applications',
    title: '应用管理',
    icon: Grid,
    children: [
      {
        key: 'application-instances',
        title: '应用实例',
        path: '/applications/instances',
        status: 'ready'
      }
    ]
  },
  {
    key: 'audit',
    title: '审计管理',
    icon: Document,
    children: [
      {
        key: 'audit-logins',
        title: '登录审计',
        path: '/audit/logins',
        status: 'planned',
        description: '登录轨迹、失败原因和会话记录将在后续版本提供。',
        plannedFeatures: ['登录成功与失败记录', '认证轨迹查询', '会话管理']
      },
      {
        key: 'audit-operations',
        title: '操作日志',
        path: '/audit/operations',
        status: 'planned',
        description: '管理端操作日志和变更记录将在后续版本提供。',
        plannedFeatures: ['管理操作记录', '变更前后对比', '日志导出']
      }
    ]
  },
  {
    key: 'settings',
    title: '设置',
    icon: Setting,
    children: [
      {
        key: 'settings-notifications',
        title: '通知源',
        path: '/settings/notifications',
        status: 'ready'
      },
      {
        key: 'settings-keys',
        title: '密钥管理',
        path: '/settings/keys',
        status: 'ready'
      },
      {
        key: 'settings-system',
        title: '系统设置',
        path: '/settings/system',
        status: 'planned',
        description: '管理员令牌、安全设置和租户设置将在后续版本提供。',
        plannedFeatures: ['管理员令牌轮换', '安全设置', '租户管理']
      }
    ]
  }
]

/**
 * 根据路由路径查找所属分组和菜单项。
 *
 * @param {string} path 路由路径
 * @returns {{group: object, item: object}|null} 匹配结果
 */
export function findMenuByPath(path) {
  for (const group of menuGroups) {
    const item = group.children.find((child) => child.path === path)
    if (item) {
      return { group, item }
    }
  }
  return null
}

/** 所有菜单路径，用于占位页与路由校验。 */
export const allMenuPaths = menuGroups.flatMap((group) => group.children.map((item) => item.path))
