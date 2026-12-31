import { createRouter, createWebHashHistory } from 'vue-router'
import { ElMessage } from 'element-plus'

const routes = [
  { path: '/login', name: 'login', component: () => import('../views/Login.vue'), meta: { plain: true } },
  { path: '/register', name: 'register', component: () => import('../views/Register.vue'), meta: { plain: true } },

  {
    path: '/',
    component: () => import('../layouts/SiteLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('../views/Home.vue') },
      { path: 'item/:id', name: 'item', component: () => import('../views/ItemDetail.vue') },
      { path: 'orders', name: 'orders', component: () => import('../views/MyOrders.vue'), meta: { auth: true } },
      { path: 'order/:id', name: 'order', component: () => import('../views/OrderDetail.vue'), meta: { auth: true } },
      { path: 'favorites', name: 'favorites', component: () => import('../views/Favorites.vue'), meta: { auth: true } },
      { path: 'profile', name: 'profile', component: () => import('../views/Profile.vue'), meta: { auth: true } },
      { path: 'seller/items', name: 'myItems', component: () => import('../views/seller/MyItems.vue'), meta: { auth: true } },
      { path: 'seller/publish', name: 'publish', component: () => import('../views/seller/PublishItem.vue'), meta: { auth: true, forbidGraduated: true } },
      { path: 'seller/edit/:id', name: 'editItem', component: () => import('../views/seller/PublishItem.vue'), meta: { auth: true, forbidGraduated: true } },
      { path: 'chat', name: 'chat', component: () => import('../views/Chat.vue'), meta: { auth: true } },
      { path: 'chat/:id', name: 'chatSession', component: () => import('../views/Chat.vue'), meta: { auth: true } },
      { path: 'notifications', name: 'notifications', component: () => import('../views/Notifications.vue'), meta: { auth: true } },
      { path: 'swap', name: 'swap', component: () => import('../views/Swap.vue'), meta: { auth: true } },
      { path: 'demands', name: 'demands', component: () => import('../views/Demands.vue') },
      { path: 'credit', name: 'credit', component: () => import('../views/Credit.vue'), meta: { auth: true } },
      { path: 'credit/:id', name: 'userCredit', component: () => import('../views/Credit.vue'), meta: { auth: true } },
      { path: 'wallet', name: 'wallet', component: () => import('../views/Wallet.vue'), meta: { auth: true } },
      { path: 'tickets', name: 'tickets', component: () => import('../views/Tickets.vue'), meta: { auth: true } }
    ]
  },

  {
    path: '/admin',
    component: () => import('../layouts/AdminLayout.vue'),
    meta: { admin: true },
    children: [
      { path: '', redirect: '/admin/dashboard' },
      { path: 'dashboard', name: 'adminDashboard', component: () => import('../views/admin/Dashboard.vue') },
      { path: 'items', name: 'adminItems', component: () => import('../views/admin/ItemAudit.vue') },
      { path: 'ai-audits', name: 'adminAiAudits', component: () => import('../views/admin/AiAuditLog.vue') },
      { path: 'users', name: 'adminUsers', component: () => import('../views/admin/Users.vue') },
      { path: 'orders', name: 'adminOrders', component: () => import('../views/admin/Orders.vue') },
      { path: 'commissions', name: 'adminCommissions', component: () => import('../views/admin/Commissions.vue') },
      { path: 'tickets', name: 'adminTickets', component: () => import('../views/admin/TicketManage.vue') },
      { path: 'dictionary', name: 'adminDictionary', component: () => import('../views/admin/Dictionary.vue') },
      { path: 'credit-rules', name: 'adminCreditRules', component: () => import('../views/admin/CreditRules.vue') },
      { path: 'announcements', name: 'adminAnn', component: () => import('../views/admin/Announcements.vue') }
    ]
  },

  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach((to) => {
  const token = localStorage.getItem('ct_token')
  const user = JSON.parse(localStorage.getItem('ct_user') || 'null')

  if (to.meta.auth && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.admin) {
    if (!token) return { path: '/login', query: { redirect: to.fullPath } }
    if (user?.role !== 9) return { path: '/' }
  }
  if (to.meta.forbidGraduated && user?.graduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法发布或编辑闲置')
    return { path: '/' }
  }
  return true
})

export default router
