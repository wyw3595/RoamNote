<template>
  <div class="topic-page">
    <div class="topic-header card" v-if="topic">
      <h2># {{ topic.name }}</h2>
      <p>{{ topic.description || '发现更多有趣内容' }}</p>
      <div class="topic-stats">
        <span>{{ topic.noteCount || 0 }} 篇笔记</span>
        <span>{{ topic.viewCount || 0 }} 次浏览</span>
      </div>
    </div>

    <div class="note-grid" v-if="notes.length > 0">
      <div class="note-col">
        <div v-for="n in leftNotes" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <p class="note-excerpt">{{ truncate(n.content) }}</p>
            <div class="note-meta">
              <span class="note-author">{{ n.name }}</span>
              <span>❤️ {{ n.liked || 0 }}</span>
            </div>
          </div>
        </div>
      </div>
      <div class="note-col">
        <div v-for="n in rightNotes" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <p class="note-excerpt">{{ truncate(n.content) }}</p>
            <div class="note-meta">
              <span class="note-author">{{ n.name }}</span>
              <span>❤️ {{ n.liked || 0 }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="empty-state" v-if="!loading && notes.length === 0">
      <span class="empty-icon">🏷️</span>
      <p>该话题下暂无笔记</p>
    </div>

    <div class="loading-spin" v-if="loading">
      <div class="loading-dot"></div><div class="loading-dot"></div><div class="loading-dot"></div>
    </div>

    <div class="load-more" v-if="hasMore && !loading">
      <button class="btn-secondary" @click="loadMore">加载更多</button>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import request from '../utils/request'

const route = useRoute()
const topic = ref(null)
const notes = ref([])
const loading = ref(false)
const lastId = ref(null)
const hasMore = ref(true)

const leftNotes = computed(() => notes.value.filter((_, i) => i % 2 === 0))
const rightNotes = computed(() => notes.value.filter((_, i) => i % 2 === 1))

function truncate(text) {
  if (!text) return ''
  const t = text.replace(/<[^>]+>/g, '').replace(/#/g, '')
  return t.length > 60 ? t.slice(0, 60) + '…' : t
}

async function loadNotes() {
  loading.value = true
  try {
    const params = { offset: 0 }
    if (lastId.value) { params.lastId = lastId.value; params.offset = 1 }
    const res = await request.get('/topic/' + route.params.id + '/notes', { params })
    if (res?.data) {
      const list = res.data.list || res.data.records || (Array.isArray(res.data) ? res.data : [])
      notes.value.push(...list)
      hasMore.value = list.length >= 10
      if (res.data.minTime) lastId.value = res.data.minTime
    }
  } catch {} finally { loading.value = false }
}

function loadMore() { loadNotes() }

onMounted(async () => {
  try {
    const res = await request.get('/topic/' + route.params.id)
    if (res?.data) topic.value = res.data
  } catch {}
  await loadNotes()
})
</script>

<style scoped>
.topic-header {
  margin-bottom: 24px;
  text-align: center;
  padding: 32px;
}

.topic-header h2 {
  font-size: 28px;
  font-weight: 700;
  color: var(--accent);
  margin-bottom: 8px;
}

.topic-header p {
  color: var(--text-secondary);
  font-size: 14px;
}

.topic-stats {
  display: flex;
  justify-content: center;
  gap: 24px;
  margin-top: 12px;
  font-size: 13px;
  color: var(--text-muted);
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

.load-more { text-align: center; padding: 32px 0; }

@media (max-width: 600px) { .note-grid { grid-template-columns: 1fr; } }
</style>
