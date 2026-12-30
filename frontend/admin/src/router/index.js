import { createRouter, createWebHashHistory } from 'vue-router'
import AdminPlaceholder from '../components/layout/AdminPlaceholder.vue'
import OrgUserWorkspace from '../components/org/OrgUserWorkspace.vue'
import ApplicationInstancesPage from '../views/ApplicationInstancesPage.vue'
import AuthenticationSourcesPage from '../views/AuthenticationSourcesPage.vue'
import AuthenticationSourceDetailPage from '../views/AuthenticationSourceDetailPage.vue'
import ApplicationInstanceDetailPage from '../views/ApplicationInstanceDetailPage.vue'
import NotificationSourceDetailPage from '../views/NotificationSourceDetailPage.vue'
import NotificationSourcesPage from '../views/NotificationSourcesPage.vue'
import SigningKeysPage from '../views/settings/SigningKeysPage.vue'
import PermissionSystemDetailPage from '../views/PermissionSystemDetailPage.vue'
import ApplicationAuthorizationPage from '../views/ApplicationAuthorizationPage.vue'
import SystemApplicationAuthorizationPage from '../views/SystemApplicationAuthorizationPage.vue'
import PermissionSystemsPage from '../views/PermissionSystemsPage.vue'
import AccountPolicyView from '../views/AccountPolicyView.vue'
import DataDictionaryPage from '../views/DataDictionaryPage.vue'
import AuditEventsPage from '../views/AuditEventsPage.vue'
import OidcCallbackPage from '../views/OidcCallbackPage.vue'
import NoAccessPage from '../views/NoAccessPage.vue'
import { firstVisibleMenuPath, isPathVisible, permissionState } from '../permissions.js'

/**
 * 管理端路由：hash 模式避免静态部署时需要 SPA fallback；
 * 所有业务页面挂在 5A 菜单路径下。
 */
const routes = [
  {
    path: '/',
    redirect: '/accounts/org-users'
  },
  {
    path: '/no-access',
    name: 'no-access',
    component: NoAccessPage,
    meta: { title: '暂无可用菜单' }
  },
  {
    path: '/oidc/callback',
    name: 'oidc-callback',
    component: OidcCallbackPage
  },
  {
    path: '/accounts/org-users',
    name: 'accounts-org-users',
    component: OrgUserWorkspace,
    meta: {
      title: '组织与人员',
      group: '账号管理',
      description: '以组织树为上下文管理人员账号'
    }
  },
  {
    path: '/accounts/policy',
    name: 'accounts-policy',
    component: AccountPolicyView,
    meta: {
      title: '账号策略',
      group: '账号管理',
      description: '全局密码强度、有效期与登录失败锁定策略'
    }
  },
  {
    path: '/accounts/dictionary',
    name: 'accounts-dictionary',
    component: DataDictionaryPage,
    meta: {
      title: '数据字典',
      group: '账号管理',
      description: '维护用户、部门、角色的扩展字段定义'
    }
  },
  {
    path: '/authentication/sources',
    name: 'authentication-sources',
    component: AuthenticationSourcesPage,
    meta: {
      title: '认证源',
      group: '认证管理',
      description: '管理密码、OIDC、SAML、邮箱和短信认证源'
    }
  },
  {
    path: '/authentication/sources/new',
    name: 'authentication-source-new',
    component: AuthenticationSourceDetailPage,
    meta: {
      title: '新建认证源',
      group: '认证管理',
      description: '新建密码、OIDC、SAML、邮箱和短信认证源'
    }
  },
  {
    path: '/authentication/sources/:instanceId',
    name: 'authentication-source-detail',
    component: AuthenticationSourceDetailPage,
    meta: {
      title: '认证源',
      group: '认证管理',
      description: '管理密码、OIDC、SAML、邮箱和短信认证源'
    }
  },
  {
    path: '/authentication/policy',
    name: 'authentication-policy',
    component: AdminPlaceholder,
    meta: { title: '登录策略', group: '认证管理' }
  },
  {
    path: '/authorization/permission-systems',
    name: 'authorization-permission-systems',
    component: PermissionSystemsPage,
    meta: {
      title: '权限系统',
      group: '授权管理',
      description: '权限系统是角色、功能资源和菜单的顶层授权域'
    }
  },
  {
    path: '/authorization/permission-systems/:systemId',
    name: 'authorization-permission-system',
    component: PermissionSystemDetailPage,
    meta: {
      title: '权限系统管理',
      group: '授权管理',
      description: '管理单个权限系统下的角色、功能资源、菜单和授权'
    }
  },
  {
    path: '/authorization/apps',
    name: 'authorization-apps',
    component: ApplicationAuthorizationPage,
    meta: {
      title: '应用授权',
      group: '授权管理',
      description: '按用户、机构与角色配置每个应用的准入主体'
    }
  },
  {
    path: '/authorization/system-apps',
    name: 'authorization-system-apps',
    component: SystemApplicationAuthorizationPage,
    meta: {
      title: '系统应用授权',
      group: '授权管理',
      description: '管理端准入角色集合与用户端固定准入规则'
    }
  },
  {
    path: '/applications/instances',
    name: 'application-instances',
    component: ApplicationInstancesPage,
    meta: {
      title: '应用实例',
      group: '应用管理',
      description: '管理 OAuth2、OIDC 和 SAML 应用接入实例'
    }
  },
  {
    path: '/applications/instances/new',
    name: 'application-instance-new',
    component: ApplicationInstanceDetailPage,
    meta: {
      title: '新建应用',
      group: '应用管理',
      description: '新建 OAuth2、OIDC 和 SAML 应用接入实例'
    }
  },
  {
    path: '/applications/instances/:instanceId',
    name: 'application-instance-detail',
    component: ApplicationInstanceDetailPage,
    meta: {
      title: '应用实例',
      group: '应用管理',
      description: '管理 OAuth2、OIDC 和 SAML 应用接入实例'
    }
  },
  {
    path: '/audit/logins',
    name: 'audit-logins',
    component: AuditEventsPage,
    props: {
      categories: ['AUTHN', 'SESSION', 'APP_ACCESS'],
      title: '登录审计',
      description: '登录成功与失败、账号拒绝、会话建立与复用、应用准入与授权放行。'
    },
    meta: { title: '登录审计', group: '审计管理' }
  },
  {
    path: '/audit/operations',
    name: 'audit-operations',
    component: AuditEventsPage,
    props: {
      categories: ['ADMIN_OP'],
      title: '操作日志',
      description: '管理端用户、部门、认证源、通知源、应用实例、权限授权与签名密钥操作。'
    },
    meta: { title: '操作日志', group: '审计管理' }
  },
  {
    path: '/settings/notifications',
    name: 'settings-notifications',
    component: NotificationSourcesPage,
    meta: {
      title: '通知源',
      group: '设置',
      description: '管理邮件、短信通知源和默认通知配置'
    }
  },
  {
    path: '/settings/notifications/new',
    name: 'settings-notification-new',
    component: NotificationSourceDetailPage,
    meta: {
      title: '新建通知源配置',
      group: '设置',
      description: '新建邮件、短信通知源配置'
    }
  },
  {
    path: '/settings/notifications/:instanceId',
    name: 'settings-notification-detail',
    component: NotificationSourceDetailPage,
    meta: {
      title: '通知源',
      group: '设置',
      description: '管理邮件、短信通知源和默认通知配置'
    }
  },
  {
    path: '/settings/keys',
    name: 'settings-keys',
    component: SigningKeysPage,
    meta: {
      title: '密钥管理',
      group: '设置',
      description: '管理 OIDC 与 SAML 全局签名密钥'
    }
  },
  {
    path: '/settings/system',
    name: 'settings-system',
    component: AdminPlaceholder,
    meta: { title: '系统设置', group: '设置' }
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

// 路由守卫：权限未加载完成前由外壳的登录校验接管（业务页只在壳层内渲染）；
// 加载完成后不可见路径重定向到首个可见菜单，无任何可见菜单时落到空状态页。
router.beforeEach((to) => {
  if (to.path === '/oidc/callback' || !permissionState.loaded) {
    return true
  }
  const first = firstVisibleMenuPath()
  if (!first) {
    return to.path === '/no-access' ? true : '/no-access'
  }
  if (to.path === '/no-access' || to.path === '/') {
    return first
  }
  return isPathVisible(to.path) ? true : first
})

export default router
