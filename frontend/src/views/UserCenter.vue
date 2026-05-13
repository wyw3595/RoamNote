<template>
  <div class="user-center">
    <div class="page-header">
      <h2>👤 个人中心</h2>
      <p>管理你的账号和签到</p>
    </div>

    <div class="user-grid">
      <div class="card user-card">
        <div class="user-card-header">
          <img class="user-card-avatar" :src="userInfo.icon || defaultAvatar" />
          <div class="user-card-info">
            <h3>{{ userInfo.nickName || '未登录' }}</h3>
            <p>Convershop-AI 用户</p>
          </div>
        </div>
        <div class="user-card-stats">
          <div class="stat-item">
            <span class="stat-val">{{ userInfo.blogs || 0 }}</span>
            <span class="stat-lbl">笔记</span>
          </div>
          <div class="stat-item">
            <span class="stat-val">{{ signCount }}</span>
            <span class="stat-lbl">累计签到</span>
          </div>
          <div class="stat-item">
            <span class="stat-val">--</span>
            <span class="stat-lbl">优惠券</span>
          </div>
        </div>
        <button class="btn-primary sign-btn" :disabled="signing" @click="doSign">
          {{ signed ? '✅ 今日已签到' : signing ? '签到中...' : '📅 每日签到' }}
        </button>
      </div>

      <div class="card recent-blogs">
        <h3>📋 最近笔记</h3>
        <div v-if="myBlogs.length === 0 && !loading" class="no-data">
          <span>📝</span>
          <p>还没有发表过笔记</p>
        </div>
        <div v-for="blog in myBlogs" :key="blog.id" class="my-blog-item">
          <div class="my-blog-info">
            <h4>{{ blog.title }}</h4>
            <p>{{ formatTime(blog.createTime) }}</p>
          </div>
          <div class="my-blog-stats">
            <span>❤️ {{ blog.liked || 0 }}</span>
            <span>💬 {{ blog.comments || 0 }}</span>
          </div>
        </div>
        <div v-if="loading" class="loading">加载中...</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import request from '../utils/request'

const userInfo = reactive({ nickName: '', icon: '' })
const signed = ref(false)
const signing = ref(false)
const signCount = ref(0)
const myBlogs = reactive([])
const loading = ref(false)
const defaultAvatar = 'data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><circle cx="50" cy="40" r="20" fill="%23666"/><ellipse cx="50" cy="85" rx="30" ry="18" fill="%23666"/></svg>'

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  const m = d.getMonth() + 1
  const day = d.getDate()
  return m + '-' + day + ' ' + d.getHours().toString().padStart(2, '0') + ':' + d.getMinutes().toString().padStart(2, '0')
}

async function doSign() {
  if (signing.value) return
  signing.value = true
  try {
    const res = await request.post('/user/sign')
    if (res?.success) {
      signed.value = true
      loadSignCount()
    }
  } catch {} finally {
    signing.value = false
  }
}

async function loadSignCount() {
  try {
    const res = await request.get('/user/sign/count')
    if (res?.data !== undefined) signCount.value = res.data
  } catch {}
}

async function loadMyBlogs() {
  loading.value = true
  try {
    const res = await request.get('/blog/of/me', { params: { current: 1 } })
    myBlogs.length = 0
    if (res?.data && Array.isArray(res.data)) {
      myBlogs.push(...res.data.slice(0, 5))
      userInfo.blogs = res.data.length
    }
  } catch {} finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    const res = await request.get('/user/me')
    if (res?.data) {
      userInfo.nickName = res.data.nickName || ''
      userInfo.icon = res.data.icon || ''
    }
  } catch {}
  loadSignCount()
  loadMyBlogs()
})
</script>

<style scoped>
.user-grid {
  display: grid;
  grid-template-columns: 380px 1fr;
  gap: 24px;
}

.user-card {
  padding: 28px;
  display: flex;
  flex-direction: column;
  gap: 20px;
  align-self: start;
}

.user-card-header {
  display: flex;
  align-items: center;
  gap: 16px;
}

.user-card-avatar {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  object-fit: cover;
  border: 3px solid var(--accent);
  background: var(--border);
}

.user-card-info h3 {
  font-size: 20px;
  font-weight: 700;
  margin-bottom: 4px;
}

.user-card-info p {
  font-size: 13px;
  color: var(--text-muted);
}

.user-card-stats {
  display: flex;
  justify-content: space-around;
  padding: 16px 0;
  border-top: 1px solid var(--border);
  border-bottom: 1px solid var(--border);
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.stat-val {
  font-size: 24px;
  font-weight: 700;
  color: var(--accent);
}

.stat-lbl {
  font-size: 12px;
  color: var(--text-muted);
}

.sign-btn {
  width: 100%;
  padding: 13px;
  font-size: 15px;
}

.sign-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.recent-blogs {
  padding: 24px;
}

.recent-blogs h3 {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 16px;
}

.my-blog-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 0;
  border-bottom: 1px solid var(--border);
}

.my-blog-item:last-child {
  border-bottom: none;
}

.my-blog-info h4 {
  font-size: 15px;
  font-weight: 500;
  margin-bottom: 4px;
}

.my-blog-info p {
  font-size: 12px;
  color: var(--text-muted);
}

.my-blog-stats {
  display: flex;
  gap: 14px;
  font-size: 13px;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.no-data {
  text-align: center;
  padding: 40px;
  color: var(--text-secondary);
}

.no-data span {
  font-size: 36px;
  display: block;
  margin-bottom: 8px;
}

.loading {
  text-align: center;
  padding: 20px;
  color: var(--text-secondary);
}

@media (max-width: 768px) {
  .user-grid {
    grid-template-columns: 1fr;
  }
}
</style>
