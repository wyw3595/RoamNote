<template>
  <div class="collections-page">
    <div class="page-header">
      <h2>📁 我的收藏</h2>
      <p>{{ collections.length }} 个收藏夹</p>
    </div>

    <!-- 新建收藏夹 -->
    <div class="create-bar">
      <input v-model="newName" placeholder="新建收藏夹..." maxlength="20" @keydown.enter="create" />
      <button class="btn-primary btn-sm" @click="create">创建</button>
    </div>

    <!-- 收藏夹列表 -->
    <div class="collection-grid" v-if="collections.length > 0">
      <div v-for="c in collections" :key="c.id" class="card collection-card" @click="open(c)">
        <div class="collection-cover">
          <span>{{ c.name[0] }}</span>
        </div>
        <div class="collection-info">
          <h4>{{ c.name }}</h4>
          <p>{{ c.noteCount || 0 }} 条笔记</p>
        </div>
        <button class="btn-ghost del-btn" @click.stop="del(c)">✕</button>
      </div>
    </div>

    <div class="empty-state" v-if="!loading && collections.length === 0">
      <span class="empty-icon">📁</span>
      <p>还没有收藏夹，创建一个吧</p>
    </div>

    <!-- 收藏夹详情弹窗 -->
    <div class="modal-overlay" v-if="active" @click.self="active = null">
      <div class="modal card">
        <div class="modal-header">
          <h3>📁 {{ active.name }}</h3>
          <button class="btn-ghost" @click="active = null">✕</button>
        </div>
        <div class="modal-notes" v-if="notes.length > 0">
          <div v-for="n in notes" :key="n.id" class="modal-note" @click="goNote(n.id)">
            <div class="note-cover-sm" v-if="getImages(n).length > 0">
              <img :src="getImages(n)[0]" />
            </div>
            <div class="note-info">
              <span class="note-title">{{ n.title }}</span>
              <span class="note-meta">{{ n.name }} · ❤️ {{ n.liked || 0 }}</span>
            </div>
            <button class="btn-ghost" @click.stop="removeNote(n.id)">✕</button>
          </div>
        </div>
        <div class="empty-state" v-else>
          <p>收藏夹为空</p>
        </div>
      </div>
    </div>

    <div class="loading-spin" v-if="loading">
      <div class="loading-dot"></div><div class="loading-dot"></div><div class="loading-dot"></div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '../utils/request'
import { getImages } from '../utils/helpers'
import { ElMessage } from 'element-plus'

const router = useRouter()
const collections = ref([])
const active = ref(null)
const notes = ref([])
const newName = ref('')
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const res = await request.get('/collection')
    if (res?.data) collections.value = res.data
  } catch { ElMessage.error('加载收藏夹失败，请先登录') } finally { loading.value = false }
}

async function create() {
  if (!newName.value.trim()) {
    ElMessage.warning('请输入收藏夹名称')
    return
  }
  try {
    const res = await request.post('/collection', { name: newName.value.trim() })
    if (res?.success) {
      ElMessage.success('收藏夹创建成功')
      newName.value = ''
      load()
    } else {
      ElMessage.error(res?.errorMsg || '创建失败')
    }
  } catch { ElMessage.error('创建失败，请先登录') }
}

async function open(c) {
  active.value = c
  try {
    const res = await request.get('/collection/' + c.id)
    notes.value = res?.data || []
    if (!res?.data || res.data.length === 0) {
      // 可能是空收藏夹或请求失败
    }
  } catch { ElMessage.error('加载失败') }
}

async function del(c) {
  if (!confirm('删除"' + c.name + '"？')) return
  try {
    await request.delete('/collection/' + c.id)
    if (active.value?.id === c.id) { active.value = null; notes.value = [] }
    ElMessage.success('已删除')
    load()
  } catch { ElMessage.error('删除失败') }
}

async function removeNote(noteId) {
  try {
    await request.delete('/collection/' + active.value.id + '/note/' + noteId)
    notes.value = notes.value.filter(n => n.id !== noteId)
    if (active.value.noteCount > 0) active.value.noteCount--
    ElMessage.success('已移除')
  } catch { ElMessage.error('移除失败') }
}

function goNote(id) { router.push('/note/' + id) }

onMounted(load)
</script>

<style scoped>
.create-bar {
  display: flex; gap: 10px; margin-bottom: 24px;
}
.create-bar input {
  flex: 1; padding: 10px 16px; border: 1px solid var(--border);
  border-radius: var(--radius-full); background: var(--bg-secondary);
  color: var(--text-primary); font-size: 14px; outline: none;
  transition: var(--transition);
}
.create-bar input:focus { border-color: var(--accent); }
.btn-sm { padding: 8px 18px; font-size: 13px; }

.collection-grid {
  display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}
.collection-card {
  display: flex; align-items: center; gap: 16px; padding: 20px;
  cursor: pointer; position: relative;
}
.collection-cover {
  width: 48px; height: 48px; border-radius: var(--radius-sm);
  background: linear-gradient(135deg, var(--accent), var(--accent-light));
  display: flex; align-items: center; justify-content: center;
  color: #fff; font-size: 20px; font-weight: 700; flex-shrink: 0;
}
.collection-info { flex: 1; min-width: 0; }
.collection-info h4 { font-size: 15px; font-weight: 600; margin-bottom: 2px; }
.collection-info p { font-size: 12px; color: var(--text-muted); }
.del-btn { opacity: 0; transition: var(--transition); }
.collection-card:hover .del-btn { opacity: 1; }

/* modal */
.modal-overlay {
  position: fixed; inset: 0; background: rgba(0,0,0,0.4);
  display: flex; align-items: center; justify-content: center;
  z-index: 200; padding: 20px;
}
.modal {
  width: 560px; max-height: 80vh; overflow-y: auto;
  padding: 28px;
}
.modal-header {
  display: flex; justify-content: space-between; align-items: center;
  margin-bottom: 20px;
}
.modal-header h3 { font-size: 18px; font-weight: 700; }
.modal-note {
  display: flex; align-items: center; gap: 12px;
  padding: 10px 0; border-bottom: 1px solid var(--border);
  cursor: pointer;
}
.note-cover-sm { width: 48px; height: 48px; border-radius: 6px; overflow: hidden; flex-shrink: 0; background: var(--bg-elevated); }
.note-cover-sm img { width: 100%; height: 100%; object-fit: cover; }
.note-info { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.note-title { font-size: 14px; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.note-meta { font-size: 12px; color: var(--text-muted); }
</style>
