import { createRouter, createWebHashHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue'),
    meta: { noSidebar: true },
  },
  // === 内容社区（主流程）===
  {
    path: '/',
    name: 'Discover',
    component: () => import('../views/Discover.vue'),
  },
  {
    path: '/note/create',
    name: 'NoteCreate',
    component: () => import('../views/NoteCreate.vue'),
  },
  {
    path: '/note/:id/edit',
    name: 'NoteEdit',
    component: () => import('../views/NoteEdit.vue'),
  },
  {
    path: '/note/:id',
    name: 'NoteDetail',
    component: () => import('../views/NoteDetail.vue'),
  },
  {
    path: '/search',
    name: 'Search',
    component: () => import('../views/SearchPage.vue'),
  },
  {
    path: '/topic/:id',
    name: 'TopicPage',
    component: () => import('../views/TopicPage.vue'),
  },
  {
    path: '/notification',
    name: 'Notification',
    component: () => import('../views/NotificationPage.vue'),
  },
  {
    path: '/collections',
    name: 'Collections',
    component: () => import('../views/Collections.vue'),
  },
  {
    path: '/user/:id',
    name: 'UserProfile',
    component: () => import('../views/UserProfile.vue'),
  },
  // === 兼容旧路由 ===
  {
    path: '/shops',
    name: 'ShopList',
    component: () => import('../views/ShopList.vue'),
  },
  {
    path: '/shop/:id',
    name: 'ShopDetail',
    component: () => import('../views/ShopDetail.vue'),
  },
  {
    path: '/vouchers',
    name: 'VoucherList',
    component: () => import('../views/VoucherList.vue'),
  },
  {
    path: '/seckill',
    name: 'Seckill',
    component: () => import('../views/Seckill.vue'),
  },
  {
    path: '/chat',
    name: 'Chat',
    component: () => import('../views/Chat.vue'),
  },
  {
    path: '/blogs',
    name: 'BlogList',
    component: () => import('../views/BlogList.vue'),
  },
  {
    path: '/user/center',
    name: 'UserCenter',
    component: () => import('../views/UserCenter.vue'),
  },
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
})

export default router
