<template>
  <div class="search-page">
    <div class="search-bar">
      <input v-model="keyword" placeholder="搜索笔记、话题、用户…" @keydown.enter="onEnter" autofocus />
      <button class="btn-primary" @click="search">搜索</button>
    </div>

    <!-- Tabs -->
    <div class="search-tabs" v-if="keyword">
      <button :class="{ active: st === 'notes' }" @click="st = 'notes'; search()">笔记</button>
      <button :class="{ active: st === 'topics' }" @click="st = 'topics'; search()">话题</button>
      <button :class="{ active: st === 'users' }" @click="st = 'users'; search()">用户</button>
    </div>

    <!-- Notes Results -->
    <div v-if="st === 'notes'" class="note-grid">
      <div class="note-col">
        <div v-for="n in leftResults" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <p class="note-excerpt">{{ truncate(n.content) }}</p>
            <div class="note-meta">
              <span class="note-author">{{ n.userName }}</span>
              <span class="note-stats">❤️ {{ n.liked || 0 }}</span>
            </div>
          </div>
        </div>
      </div>
      <div class="note-col">
        <div v-for="n in rightResults" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <p class="note-excerpt">{{ truncate(n.content) }}</p>
            <div class="note-meta">
              <span class="note-author">{{ n.userName }}</span>
              <span class="note-stats">❤️ {{ n.liked || 0 }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Topic Results -->
    <div class="topic-results" v-if="st === 'topics' && keyword">
      <div v-for="t in topicResults" :key="t.id" class="card topic-card" @click="$router.push('/topic/' + t.id)">
        <div class="topic-info">
          <h4># {{ t.name }}</h4>
          <p>{{ t.description || '' }}</p>
        </div>
        <span class="topic-count">{{ t.noteCount || 0 }} 篇笔记</span>
      </div>
    </div>

    <!-- User Results -->
    <div class="user-results" v-if="st === 'users' && keyword">
      <div v-for="u in userResults" :key="u.id" class="card user-card" @click="$router.push('/user/' + u.id)">
        <span class="avatar-md" style="background:var(--accent);display:flex;align-items:center;justify-content:center;color:#fff;font-weight:600;">{{ u.nickName?.[0] }}</span>
        <h4>{{ u.nickName }}</h4>
      </div>
    </div>

    <!-- Empty -->
    <div class="empty-state" v-if="keyword && !loading && noResults">
      <span class="empty-icon">🔍</span>
      <p>没有找到相关内容</p>
    </div>

    <!-- Load More (notes only) -->
    <div class="load-more" v-if="st === 'notes' && hasMore && !loading && noteResults.length > 0">
      <button class="btn-secondary" @click="loadMore" :disabled="loadingMore">
        {{ loadingMore ? '加载中...' : '加载更多' }}
      </button>
    </div>

    <div class="loading-spin" v-if="loading">
      <div class="loading-dot"></div><div class="loading-dot"></div><div class="loading-dot"></div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import request from '../utils/request'

const route = useRoute()
const keyword = ref('')
const st = ref('notes')
const noteResults = ref([])
const topicResults = ref([])
const userResults = ref([])
const loading = ref(false)
const loadingMore = ref(false)

// ── 分页状态（仅 notes）──
const page = ref(1)
const hasMore = ref(false)

// ── 防抖 ──
let debounceTimer = null
watch(keyword, (val) => {
  if (!val || !val.trim()) return
  if (debounceTimer) clearTimeout(debounceTimer)
  debounceTimer = setTimeout(() => {
    search()
  }, 300)
})

onUnmounted(() => {
  if (debounceTimer) clearTimeout(debounceTimer)
})

const leftResults = computed(() => noteResults.value.filter((_, i) => i % 2 === 0))
const rightResults = computed(() => noteResults.value.filter((_, i) => i % 2 === 1))
const noResults = computed(() => noteResults.value.length === 0 && topicResults.value.length === 0 && userResults.value.length === 0)

function truncate(text) {
  if (!text) return ''
  const t = text.replace(/<[^>]+>/g, '').replace(/#/g, '')
  return t.length > 60 ? t.slice(0, 60) + '…' : t
}

async function search() {
  if (!keyword.value.trim()) return
  if (debounceTimer) clearTimeout(debounceTimer)
  loading.value = true
  page.value = 1
  try {
    if (st.value === 'notes') {
      const res = await request.get('/search/notes', { params: { keyword: keyword.value, page: 1, size: 20 } })
      noteResults.value = res?.data || []
      hasMore.value = res?.total ? res.total > 20 : (noteResults.value.length >= 20)
    } else if (st.value === 'topics') {
      const res = await request.get('/search/topics', { params: { keyword: keyword.value } })
      topicResults.value = res?.data || []
    } else if (st.value === 'users') {
      const res = await request.get('/search/users', { params: { keyword: keyword.value } })
      userResults.value = res?.data || []
    }
  } catch (err) { console.error(err) }
  finally { loading.value = false }
}

async function loadMore() {
  if (loadingMore.value || !hasMore.value) return
  loadingMore.value = true
  page.value++
  try {
    const res = await request.get('/search/notes', {
      params: { keyword: keyword.value, page: page.value, size: 20 }
    })
    const newNotes = res?.data || []
    noteResults.value.push(...newNotes)
    hasMore.value = newNotes.length >= 20
  } catch (err) { console.error(err) }
  finally { loadingMore.value = false }
}

// Enter 键立即搜索（绕过防抖）
function onEnter() {
  if (debounceTimer) clearTimeout(debounceTimer)
  search()
}

onMounted(() => {
  if (route.query.keyword) {
    keyword.value = route.query.keyword
    search()
  }
})
</script>

<style scoped>
.search-bar {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}

.search-bar input {
  flex: 1;
  padding: 14px 20px;
  border: 1px solid var(--border);
  border-radius: var(--radius-full);
  background: var(--bg-secondary);
  color: var(--text-primary);
  font-size: 15px;
  outline: none;
  transition: var(--transition);
}

.search-bar input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-glow); }

.search-tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 24px;
}

.search-tabs button {
  padding: 8px 20px;
  border-radius: var(--radius-full);
  border: 1px solid var(--border);
  background: var(--bg-secondary);
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: var(--transition);
}

.search-tabs button.active {
  background: var(--accent);
  color: #fff;
  border-color: var(--accent);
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
}

.note-cover img {
  width: 100%;
  aspect-ratio: 4/3;
  object-fit: cover;
}

.note-body { padding: 12px 14px; }
.note-body h3 { font-size: 14px; font-weight: 600; margin-bottom: 4px; }
.note-excerpt { font-size: 12px; color: var(--text-muted); margin-bottom: 8px; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.note-meta { display: flex; justify-content: space-between; font-size: 12px; color: var(--text-muted); }

.topic-results, .user-results {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.topic-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  cursor: pointer;
  padding: 18px 24px;
}

.topic-card h4 { font-size: 16px; font-weight: 600; }
.topic-card p { font-size: 13px; color: var(--text-muted); margin-top: 2px; }
.topic-count { font-size: 13px; color: var(--text-muted); flex-shrink: 0; }

.user-card {
  display: flex;
  align-items: center;
  gap: 14px;
  cursor: pointer;
  padding: 16px 24px;
}

.user-card h4 { font-size: 15px; font-weight: 600; }

.load-more {
  text-align: center;
  padding: 32px 0;
}

.load-more button {
  min-width: 140px;
}

.load-more button:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

@media (max-width: 600px) {
  .note-grid { grid-template-columns: 1fr; }
}
</style>
