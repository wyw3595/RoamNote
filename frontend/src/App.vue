<template>
  <div class="app-layout">
    <aside class="sidebar" v-if="!$route.meta.noSidebar">
      <div class="sidebar-logo">
        <h1>Convershop-AI</h1>
        <span>智能生活服务平台</span>
      </div>
      <nav class="sidebar-nav">
        <router-link to="/" class="nav-item" exact-active-class="active">
          <span class="icon">🏠</span> 首页
        </router-link>
        <router-link to="/chat" class="nav-item" active-class="active">
          <span class="icon">🤖</span> AI 助手
        </router-link>
        <router-link to="/shops" class="nav-item" active-class="active">
          <span class="icon">🏪</span> 探索店铺
        </router-link>
        <router-link to="/vouchers" class="nav-item" active-class="active">
          <span class="icon">🎫</span> 优惠券
        </router-link>
        <router-link to="/seckill" class="nav-item" active-class="active">
          <span class="icon">⚡</span> 限时秒杀
        </router-link>
        <router-link to="/blogs" class="nav-item" active-class="active">
          <span class="icon">📝</span> 探店笔记
        </router-link>
      </nav>
      <div class="sidebar-footer">
        <div v-if="isLoggedIn" class="user-info" @click="$router.push('/user/center')">
          <div class="user-avatar">{{ userInitial }}</div>
          <div class="user-detail">
            <span class="user-name">{{ userName }}</span>
            <span class="logout-link" @click.stop="logout">退出</span>
          </div>
        </div>
        <div v-else class="login-entry" @click="$router.push('/login')">
          <span class="login-icon">👤</span>
          <span>登录 / 注册</span>
        </div>
        <div class="status">
          <span class="status-dot"></span>
          DeepSeek AI · 运行中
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
const userInitial = computed(() => userName.value?.charAt(0)?.toUpperCase() || '?')

async function checkLogin() {
  const t = localStorage.getItem('token')
  isLoggedIn.value = !!t
  if (t) {
    try {
      const res = await request.get('/user/me')
      if (res?.data?.nickName) {
        userName.value = res.data.nickName
      } else {
        userName.value = '用户'
      }
    } catch {
      userName.value = '用户'
    }
  }
}

function logout() {
  localStorage.removeItem('token')
  localStorage.removeItem('token_time')
  isLoggedIn.value = false
  userName.value = ''
  router.push('/')
}

onMounted(checkLogin)
watch(() => route.path, checkLogin)
</script>
