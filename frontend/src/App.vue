<template>
  <div class="app-layout">
    <aside class="sidebar" v-if="!$route.meta.noSidebar">
      <div class="sidebar-logo" @click="$router.push('/')">
        <h1>漫记</h1>
        <span>RoamNote</span>
      </div>
      <nav class="sidebar-nav">
        <router-link to="/" class="nav-item" exact-active-class="active">
          <span class="icon">🏠</span> 发现
        </router-link>
        <router-link to="/search" class="nav-item" active-class="active">
          <span class="icon">🔍</span> 搜索
        </router-link>
        <div class="nav-divider"></div>
        <div class="nav-section-label">内容</div>
        <router-link to="/?tab=follow" class="nav-item" active-class="active">
          <span class="icon">👥</span> 关注
        </router-link>
        <router-link to="/?tab=recommend" class="nav-item" active-class="active">
          <span class="icon">✨</span> 推荐
        </router-link>
        <div class="nav-divider"></div>
        <button class="nav-item" @click="goCreate">
          <span class="icon">✏️</span> 写笔记
        </button>
        <router-link to="/collections" class="nav-item" active-class="active">
          <span class="icon">📁</span> 收藏
        </router-link>
        <router-link to="/notification" class="nav-item" active-class="active">
          <span class="icon">🔔</span> 通知
          <span class="badge" v-if="unreadCount > 0">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
        </router-link>
        <div class="nav-divider"></div>
        <div class="nav-section-label">更多</div>
        <router-link to="/shops" class="nav-item" active-class="active">
          <span class="icon">🏪</span> 店铺
        </router-link>
        <router-link to="/vouchers" class="nav-item" active-class="active">
          <span class="icon">🎫</span> 优惠券
        </router-link>
        <router-link to="/chat" class="nav-item" active-class="active">
          <span class="icon">🤖</span> AI 助手
        </router-link>
      </nav>
      <div class="sidebar-footer">
        <div v-if="isLoggedIn" class="user-info" @click="$router.push('/user/' + userId)">
          <div class="user-avatar">{{ userInitial }}</div>
          <div class="user-detail">
            <span class="user-name">{{ userName }}</span>
            <span class="logout-link" @click.stop="logout">退出</span>
          </div>
        </div>
        <div v-else class="login-entry" @click="$router.push('/login')">
          <span class="login-icon">👤</span>
          <span>登录</span>
        </div>
      </div>
    </aside>
    <main class="main-content" :class="{ full: $route.meta.noSidebar }">
      <router-view v-slot="{ Component }">
        <transition name="fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import request from './utils/request'

const router = useRouter()
const route = useRoute()
const isLoggedIn = ref(false)
const userName = ref('')
const userId = ref(null)
const unreadCount = ref(0)
const userInitial = computed(() => userName.value?.charAt(0)?.toUpperCase() || '?')

async function checkLogin() {
  const t = localStorage.getItem('token')
  isLoggedIn.value = !!t
  if (t) {
    try {
      const res = await request.get('/user/me')
      if (res?.data) {
        userName.value = res.data.nickName || '用户'
        userId.value = res.data.id
      }
      const nres = await request.get('/notification/unread-count')
      if (nres?.data !== undefined) unreadCount.value = nres.data
    } catch {}
  }
}

async function logout() {
  try { await request.post('/user/logout') } catch {}
  localStorage.removeItem('token')
  localStorage.removeItem('token_time')
  isLoggedIn.value = false
  userName.value = ''
  userId.value = null
  router.push('/login')
}

function goCreate() {
  if (!isLoggedIn.value) { router.push('/login'); return }
  router.push('/note/create')
}

onMounted(checkLogin)
watch(() => route.path, () => { if (isLoggedIn.value) checkLogin() })
</script>
