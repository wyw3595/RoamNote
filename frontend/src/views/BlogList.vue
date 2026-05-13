<template>
  <div class="blog-page">
    <div class="page-header">
      <h2>📝 探店笔记</h2>
      <p>发现身边的美食与生活分享</p>
    </div>

    <div class="blog-tabs">
      <button :class="['btn-secondary', { active: tab === 'hot' }]" @click="switchTab('hot')">🔥 热门</button>
      <button :class="['btn-secondary', { active: tab === 'follow' }]" @click="switchTab('follow')">👥 关注</button>
      <button :class="['btn-secondary', { active: tab === 'mine' }]" @click="switchTab('mine')">📋 我的</button>
    </div>

    <div v-if="loading" class="loading">加载中...</div>

    <div v-else class="blog-list">
      <div v-for="blog in blogs" :key="blog.id" class="card blog-card">
        <div class="blog-author">
          <img class="author-avatar" :src="blog.icon || defaultAvatar" />
          <div class="author-info">
            <span class="author-name">{{ blog.name || '匿名用户' }}</span>
            <span class="blog-time">{{ formatTime(blog.createTime) }}</span>
          </div>
        </div>
        <h3 class="blog-title">{{ blog.title }}</h3>
        <p class="blog-content">{{ blog.content }}</p>
        <div class="blog-images" v-if="blog.images">
          <img
            v-for="(img, i) in blog.images.split(',').slice(0, 4)"
            :key="i"
            :src="img"
            class="blog-image"
          />
          <div v-if="blog.images.split(',').length > 4" class="blog-image-more">
            +{{ blog.images.split(',').length - 4 }}
          </div>
        </div>
        <div class="blog-actions">
          <button :class="['btn-secondary', 'action-btn', { liked: blog.isLike }]" @click="toggleLike(blog)">
            ❤️ {{ blog.liked || 0 }}
          </button>
          <span class="action-btn">💬 {{ blog.comments || 0 }}</span>
        </div>
      </div>
    </div>

    <div v-if="!loading && blogs.length === 0" class="empty-state">
      <span>📝</span>
      <p>暂无笔记，快去写一篇吧</p>
    </div>

    <div class="pagination" v-if="hasMore">
      <button class="btn-primary" :disabled="loadingMore" @click="loadMore">
        {{ loadingMore ? '加载中...' : '加载更多' }}
      </button>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import request from '../utils/request'

const tab = ref('hot')
const blogs = reactive([])
const loading = ref(false)
const loadingMore = ref(false)
const page = ref(1)
const hasMore = ref(true)
const defaultAvatar = 'data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><circle cx="50" cy="40" r="20" fill="%23666"/><ellipse cx="50" cy="85" rx="30" ry="18" fill="%23666"/></svg>'

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  const now = new Date()
  const diff = now - d
  if (diff < 60000) return '刚刚'
  if (diff < 3600000) return Math.floor(diff / 60000) + '分钟前'
  if (diff < 86400000) return Math.floor(diff / 3600000) + '小时前'
  const m = d.getMonth() + 1
  const day = d.getDate()
  return m + '-' + day + ' ' + d.getHours().toString().padStart(2, '0') + ':' + d.getMinutes().toString().padStart(2, '0')
}

function switchTab(t) {
  tab.value = t
  page.value = 1
  blogs.length = 0
  hasMore.value = true
  loadBlogs()
}

async function loadBlogs() {
  loading.value = true
  try {
    let url = '/blog/hot'
    const params = { current: page.value }
    if (tab.value === 'follow') url = '/blog/of/follow'
    if (tab.value === 'mine') url = '/blog/of/me'

    const res = await request.get(url, { params })
    blogs.length = 0
    if (res?.data && Array.isArray(res.data)) {
      blogs.push(...res.data)
      hasMore.value = res.data.length >= 5
    }
  } catch (err) {
    console.error('加载笔记失败:', err)
  } finally {
    loading.value = false
  }
}

async function loadMore() {
  if (loadingMore.value) return
  loadingMore.value = true
  try {
    page.value++
    let url = '/blog/hot'
    const params = { current: page.value }
    if (tab.value === 'follow') url = '/blog/of/follow'
    if (tab.value === 'mine') url = '/blog/of/me'
    const res = await request.get(url, { params })
    if (res?.data && Array.isArray(res.data)) {
      blogs.push(...res.data)
      hasMore.value = res.data.length >= 5
    }
  } catch (err) {
    console.error('加载更多失败:', err)
  } finally {
    loadingMore.value = false
  }
}

async function toggleLike(blog) {
  try {
    await request.put('/blog/like/' + blog.id)
    blog.isLike = !blog.isLike
    blog.liked = (blog.liked || 0) + (blog.isLike ? 1 : -1)
  } catch {}
}

onMounted(() => loadBlogs())
</script>

<style scoped>
.blog-tabs {
  display: flex;
  gap: 10px;
  margin-bottom: 24px;
}

.blog-tabs .btn-secondary {
  padding: 8px 20px;
  font-size: 14px;
}

.blog-tabs .btn-secondary.active {
  background: var(--accent);
  border-color: var(--accent);
  color: #fff;
}

.blog-list {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.blog-card {
  padding: 24px;
}

.blog-author {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.author-avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  object-fit: cover;
  background: var(--border);
}

.author-info {
  display: flex;
  flex-direction: column;
}

.author-name {
  font-size: 14px;
  font-weight: 600;
}

.blog-time {
  font-size: 12px;
  color: var(--text-muted);
}

.blog-title {
  font-size: 18px;
  font-weight: 700;
  margin-bottom: 10px;
}

.blog-content {
  font-size: 14px;
  color: var(--text-secondary);
  line-height: 1.8;
  margin-bottom: 14px;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.blog-images {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-bottom: 14px;
}

.blog-image {
  width: 100%;
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: 8px;
  cursor: pointer;
}

.blog-image-more {
  aspect-ratio: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-secondary);
  border-radius: 8px;
  color: var(--text-secondary);
  font-size: 18px;
  font-weight: 600;
}

.blog-actions {
  display: flex;
  gap: 20px;
  padding-top: 14px;
  border-top: 1px solid var(--border);
}

.action-btn {
  font-size: 13px;
  padding: 6px 12px;
  border: none;
  background: transparent;
  color: var(--text-secondary);
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 4px;
  border-radius: var(--radius);
}

.action-btn:hover {
  background: var(--bg-secondary);
}

.action-btn.liked {
  color: var(--danger);
}

.pagination {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

.empty-state {
  text-align: center;
  padding: 60px;
  color: var(--text-secondary);
}

.empty-state span {
  font-size: 48px;
  display: block;
  margin-bottom: 12px;
}

.loading {
  text-align: center;
  padding: 60px;
  color: var(--text-secondary);
}
</style>
