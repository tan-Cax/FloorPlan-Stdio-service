import { createRouter, createWebHashHistory } from 'vue-router'
import { useAdminAuthStore } from '../stores/auth'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('../views/LoginView.vue'),
    },
    {
      path: '/',
      component: () => import('../components/AdminLayout.vue'),
      meta: { requiresAdmin: true },
      children: [
        { path: '', redirect: '/dashboard' },
        {
          path: 'dashboard',
          name: 'dashboard',
          component: () => import('../views/DashboardView.vue'),
          meta: { title: '概览' },
        },
        {
          path: 'users',
          name: 'users',
          component: () => import('../views/UsersView.vue'),
          meta: { title: '用户管理' },
        },
        {
          path: 'sessions',
          name: 'sessions',
          component: () => import('../views/SessionsView.vue'),
          meta: { title: '会话管理' },
        },
        {
          path: 'versions',
          name: 'versions',
          component: () => import('../views/VersionView.vue'),
          meta: { title: '版本管理' },
        },
        {
          path: 'system',
          name: 'system',
          component: () => import('../views/SystemView.vue'),
          meta: { title: '系统信息' },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAdminAuthStore()
  if (!auth.initialized) {
    await auth.restore()
  }
  if (to.meta.requiresAdmin && !auth.isAdmin) {
    return { name: 'login' }
  }
  if (to.name === 'login' && auth.isAdmin) {
    return { name: 'dashboard' }
  }
  return true
})

export default router
