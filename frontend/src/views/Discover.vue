<template>
  <div class="discover-page">
    <!-- Tabs -->
    <div class="discover-tabs">
      <button v-for="t in tabs" :key="t.key" :class="{ active: tab === t.key }" @click="switchTab(t.key)">
        {{ t.label }}
      </button>
    </div>

    <!-- Topic Bar -->
    <div class="topic-bar hide-scrollbar" v-if="topics.length > 0">
      <span v-for="t in topics" :key="t.id" class="tag tag-topic" @click="$router.push('/topic/' + t.id)">
        # {{ t.name }}
      </span>
    </div>

    <!-- Category Bar -->
    <div class="category-bar hide-scrollbar" v-if="categories.length > 0">
      <span v-for="c in categories" :key="c.id" class="tag tag-category"
        :class="{ active: activeCategory === c.id }" @click="filterCategory(c.id)">
        {{ c.icon }} {{ c.name }}
      </span>
    </div>

    <!-- Waterfall Grid -->
    <div v-if="!loading && notes.length > 0" class="note-grid">
      <div class="note-col">
        <div v-for="n in leftNotes" :key="n.id" class="note-card card" @click="goDetail(n.id)">
          <div class="note-cover" v-if="getImages(n).length > 0">
            <img :src="getImages(n)[0]" :style="{ aspectRatio: getImages(n).length > 1 ? '1' : '4/3' }" />
            <span class="note-type-badge" v-if="n.type === 1">▶</span>
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <p class="note-excerpt">{{ truncate(n.content) }}</p>
            <div class="note-meta">
              <span class="note-author" @click.stop="goUser(n.userId)">
                <span class="avatar-sm" :style="{ background: avatarBg(n.userId) }">{{ n.userName?.[0] }}</span>
                {{ n.userName }}
              </span>
              <span class="note-stats">❤️ {{ n.liked || 0 }}</span>
            </div>
          </div>
        </div>
      </div>
      <div class="note-col">
        <div v-for="n in rightNotes" :key="n.id" class="note-card card" @click="goDetail(n.id)">
          <div class="note-cover" v-if="getImages(n).length > 0">
            <img :src="getImages(n)[0]" :style="{ aspectRatio: getImages(n).length > 1 ? '1' : '3/4' }" />
            <span class="note-type-badge" v-if="n.type === 1">▶</span>
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <p class="note-excerpt">{{ truncate(n.content) }}</p>
            <div class="note-meta">
              <span class="note-author" @click.stop="goUser(n.userId)">
                <span class="avatar-sm" :style="{ background: avatarBg(n.userId) }">{{ n.userName?.[0] }}</span>
                {{ n.userName }}
              </span>
              <span class="note-stats">❤️ {{ n.liked || 0 }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Loading -->
    <div class="loading-spin" v-if="loading">
      <div class="loading-dot"></div><div class="loading-dot"></div><div class="loading-dot"></div>
    </div>

    <!-- Empty -->
    <div class="empty-state" v-if="!loading && notes.length === 0">
      <span class="empty-icon">📝</span>
      <p>暂无笔记</p>
    </div>

    <!-- Load More -->
    <div class="load-more" v-if="hasMore && !loading">
      <button class="btn-secondary" @click="loadMore">加载更多</button>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import request from '../utils/request'
import { getImages, truncate } from '../utils/helpers'

const router = useRouter()
const route = useRoute()

const tabs = [
  { key: 'hot', label: '🔥 热门' },
  { key: 'recommend', label: '✨ 推荐' },
  { key: 'follow', label: '👥 关注' },
]
const tab = ref('hot')
const notes = ref([])
const topics = ref([])
const categories = ref([])
const activeCategory = ref(null)
const loading = ref(false)
const page = ref(1)
const hasMore = ref(true)
// follow/recommend 用游标分页
const scrollLastId = ref(null)
const scrollOffset = ref(0)

const colors = ['#e74c3c','#e67e22','#2ecc71','#3498db','#9b59b6','#1abc9c','#e84393','#00b894','#6c5ce7','#fd79a8']
function avatarBg(id) {
  return colors[(id || 0) % colors.length]
}

const leftNotes = computed(() => notes.value.filter((_, i) => i % 2 === 0))
const rightNotes = computed(() => notes.value.filter((_, i) => i % 2 === 1))


function switchTab(t) {
  tab.value = t
  page.value = 1
  scrollLastId.value = null
  scrollOffset.value = 0
  notes.value = []
  hasMore.value = true
  loadNotes()
}

function filterCategory(cid) {
  activeCategory.value = activeCategory.value === cid ? null : cid
  page.value = 1
  notes.value = []
  hasMore.value = true
  loadNotes()
}

async function loadNotes() {
  loading.value = true
  try {
    const params = { type: tab.value }
    if (activeCategory.value) params.categoryId = activeCategory.value

    // follow / recommend 用游标分页，hot 用页码分页
    if (tab.value === 'follow' || tab.value === 'recommend') {
      if (scrollLastId.value) params.lastId = scrollLastId.value
      if (scrollOffset.value) params.offset = scrollOffset.value
    } else {
      params.current = page.value
    }

    const res = await request.get('/note/page', { params })
    if (res?.data) {
      // follow/recommend 返回 { list, minTime, offset }
      const list = Array.isArray(res.data) ? res.data : (res.data.records || res.data.list || [])
      if (page.value === 1 && scrollLastId.value === null) {
        notes.value = list
      } else {
        notes.value.push(...list)
      }
      // 游标分页：记录下一页位置
      if (res.data.minTime !== undefined) scrollLastId.value = res.data.minTime
      if (res.data.offset !== undefined) scrollOffset.value = res.data.offset
      hasMore.value = list.length > 0
    }
  } catch (err) {
    console.error('加载笔记失败:', err)
  } finally { loading.value = false }
}

async function loadMore() {
  if (tab.value === 'follow' || tab.value === 'recommend') {
    // 游标分页：不增 page，靠 lastId/offset
    await loadNotes()
  } else {
    page.value++
    await loadNotes()
  }
}

async function loadTopics() {
  try {
    const res = await request.get('/topic/hot')
    if (res?.data) topics.value = res.data.slice(0, 8)
  } catch {}
}

async function loadCategories() {
  try {
    const res = await request.get('/category')
    if (res?.data) categories.value = res.data
  } catch {}
}

function goDetail(id) { router.push('/note/' + id) }
function goUser(uid) { router.push('/user/' + uid) }

onMounted(() => {
  if (route.query.tab) tab.value = route.query.tab
  loadNotes()
  loadTopics()
  loadCategories()
})
watch(() => route.query.tab, (v) => { if (v) { tab.value = v; loadNotes() } })
</script>

<style scoped>
.discover-tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 20px;
  background: var(--bg-secondary);
  border-radius: var(--radius-full);
  padding: 4px;
  width: fit-content;
  border: 1px solid var(--border);
}

.discover-tabs button {
  padding: 8px 20px;
  border-radius: var(--radius-full);
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: var(--transition);
}

.discover-tabs button.active {
  background: var(--accent);
  color: #fff;
  font-weight: 600;
}

.topic-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.category-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 20px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.category-bar .tag-category.active {
  background: var(--bg-elevated);
  color: var(--accent);
  font-weight: 600;
}

.note-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.note-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.note-card {
  padding: 0;
  overflow: hidden;
  cursor: pointer;
  border-radius: var(--radius);
}

.note-cover {
  width: 100%;
  overflow: hidden;
  background: var(--bg-elevated);
  position: relative;
}

.note-cover img {
  width: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.4s ease;
}

.note-card:hover .note-cover img { transform: scale(1.03); }

.note-type-badge {
  position: absolute;
  top: 10px; right: 10px;
  width: 32px; height: 32px;
  border-radius: 50%;
  background: rgba(0,0,0,0.5);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
}

.note-body {
  padding: 14px 16px;
}

.note-body h3 {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  margin-bottom: 6px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.note-excerpt {
  font-size: 12px;
  color: var(--text-muted);
  line-height: 1.5;
  margin-bottom: 10px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.note-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.note-author {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary);
  font-weight: 500;
}

.note-stats {
  font-size: 12px;
  color: var(--text-muted);
}

.load-more {
  text-align: center;
  padding: 32px 0;
}

@media (max-width: 600px) {
  .note-grid { grid-template-columns: 1fr; }
}
</style>
