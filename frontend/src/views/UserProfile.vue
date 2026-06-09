<template>
  <div class="profile-page" v-if="profile">
    <!-- Profile Header -->
    <div class="profile-header card">
      <div class="profile-top">
        <span class="avatar-lg" style="display:flex;align-items:center;justify-content:center;color:#fff;font-weight:600;font-size:24px;" :style="{ background: avatarCol }">
          {{ profile.nickName?.[0] }}
        </span>
        <div class="profile-info">
          <h1>{{ profile.nickName }}</h1>
          <p class="profile-bio">{{ profile.introduce || '这个人很懒，什么都没写…' }}</p>
          <div class="profile-meta">
            <span v-if="profile.city">📍 {{ profile.city }}</span>
            <span v-if="profile.gender !== null">{{ profile.gender === 1 ? '♀' : '♂' }}</span>
          </div>
        </div>
      </div>
      <div class="profile-actions" v-if="!isSelf">
        <button class="btn-primary" v-if="!profile.isFollow" @click="doFollow">+ 关注</button>
        <button class="btn-secondary" v-else @click="doUnfollow">已关注</button>
      </div>
      <div class="profile-stats">
        <div class="stat" @click="tab = 'notes'"><span class="num">{{ profile.noteCount || 0 }}</span><span class="lbl">笔记</span></div>
        <div class="stat" @click="tab = 'liked'"><span class="num">{{ profile.likedCount || 0 }}</span><span class="lbl">获赞</span></div>
        <div class="stat"><span class="num">{{ profile.fans || 0 }}</span><span class="lbl">粉丝</span></div>
        <div class="stat"><span class="num">{{ profile.followee || 0 }}</span><span class="lbl">关注</span></div>
      </div>
    </div>

    <!-- Tabs -->
    <div class="profile-tabs">
      <button :class="{ active: tab === 'notes' }" @click="tab = 'notes'; loadNotes()">笔记</button>
      <button :class="{ active: tab === 'liked' }" @click="tab = 'liked'; loadLiked()">赞过</button>
    </div>

    <!-- Notes Grid -->
    <div v-if="tab === 'notes'" class="note-grid">
      <div class="note-col">
        <div v-for="n in leftNotes" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <div class="note-meta"><span>❤️ {{ n.liked || 0 }}</span><span>💬 {{ n.comments || 0 }}</span></div>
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
            <div class="note-meta"><span>❤️ {{ n.liked || 0 }}</span><span>💬 {{ n.comments || 0 }}</span></div>
          </div>
        </div>
      </div>
    </div>

    <!-- Liked Grid -->
    <div v-if="tab === 'liked'" class="note-grid">
      <div class="note-col">
        <div v-for="n in leftLiked" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <div class="note-meta"><span>{{ n.name }}</span><span>❤️ {{ n.liked || 0 }}</span></div>
          </div>
        </div>
      </div>
      <div class="note-col">
        <div v-for="n in rightLiked" :key="n.id" class="note-card card" @click="$router.push('/note/' + n.id)">
          <div class="note-cover" v-if="n.images && n.images.length > 0">
            <img :src="n.images[0]" />
          </div>
          <div class="note-body">
            <h3>{{ n.title }}</h3>
            <div class="note-meta"><span>{{ n.name }}</span><span>❤️ {{ n.liked || 0 }}</span></div>
          </div>
        </div>
      </div>
    </div>

    <div class="loading-spin" v-if="loading">
      <div class="loading-dot"></div><div class="loading-dot"></div><div class="loading-dot"></div>
    </div>

    <div class="empty-state" v-if="!loading && tabItems.length === 0">
      <span class="empty-icon">📝</span>
      <p>{{ tab === 'notes' ? '还没有发布笔记' : '还没有赞过笔记' }}</p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import request from '../utils/request'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()
const profile = ref(null)
const tab = ref('notes')
const notes = ref([])
const liked = ref([])
const loading = ref(false)
const colors = ['#e74c3c','#e67e22','#2ecc71','#3498db','#9b59b6','#1abc9c']
const avatarCol = computed(() => colors[(profile.value?.id || 0) % colors.length])
const isSelf = ref(false)

const leftNotes = computed(() => notes.value.filter((_, i) => i % 2 === 0))
const rightNotes = computed(() => notes.value.filter((_, i) => i % 2 === 1))
const leftLiked = computed(() => liked.value.filter((_, i) => i % 2 === 0))
const rightLiked = computed(() => liked.value.filter((_, i) => i % 2 === 1))
const tabItems = computed(() => tab.value === 'notes' ? notes.value : liked.value)

async function loadProfile() {
  try {
    const uid = route.params.id
    const res = await request.get('/user/' + uid + '/profile')
    if (res?.data) profile.value = res.data
    try {
      const me = await request.get('/user/me')
      if (me?.data && me.data.id === uid) isSelf.value = true
    } catch {}
  } catch {}
}

async function loadNotes() {
  loading.value = true
  try {
    const res = await request.get('/note/page', { params: { type: 'me', userId: route.params.id, current: 1 } })
    if (res?.data) notes.value = Array.isArray(res.data) ? res.data : (res.data.records || [])
  } catch {} finally { loading.value = false }
}

async function loadLiked() {
  loading.value = true
  try {
    const res = await request.get('/user/' + route.params.id + '/liked', { params: { page: 1, size: 20 } })
    if (res?.data) liked.value = Array.isArray(res.data) ? res.data : (res.data.records || [])
  } catch {} finally { loading.value = false }
}

async function doFollow() {
  try {
    const res = await request.put('/follow/' + profile.value.id + '/true')
    if (res?.success) {
      profile.value.isFollow = true
      ElMessage.success('已关注')
    } else {
      ElMessage.warning(res?.errorMsg || '关注失败')
    }
  } catch { ElMessage.error('操作失败，请先登录') }
}

async function doUnfollow() {
  try {
    const res = await request.put('/follow/' + profile.value.id + '/false')
    if (res?.success) {
      profile.value.isFollow = false
      ElMessage.info('已取消关注')
    }
  } catch { ElMessage.error('操作失败') }
}

onMounted(async () => {
  await loadProfile()
  await loadNotes()
})
watch(() => route.params.id, async () => {
  await loadProfile()
  await loadNotes()
})
</script>

<style scoped>
.profile-header {
  padding: 32px;
  margin-bottom: 24px;
}

.profile-top {
  display: flex;
  gap: 20px;
  margin-bottom: 20px;
}

.profile-info h1 {
  font-size: 24px;
  font-weight: 700;
  margin-bottom: 6px;
}

.profile-bio {
  font-size: 14px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.profile-meta {
  display: flex;
  gap: 16px;
  font-size: 13px;
  color: var(--text-muted);
}

.profile-actions {
  margin-bottom: 20px;
}

.profile-stats {
  display: flex;
  justify-content: space-around;
  padding-top: 20px;
  border-top: 1px solid var(--border);
}

.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  cursor: pointer;
}

.stat .num { font-size: 22px; font-weight: 700; }
.stat .lbl { font-size: 12px; color: var(--text-muted); }

.profile-tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 20px;
}

.profile-tabs button {
  padding: 10px 28px;
  border-radius: var(--radius-full);
  border: 1px solid var(--border);
  background: var(--bg-secondary);
  color: var(--text-secondary);
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: var(--transition);
}

.profile-tabs button.active {
  background: var(--accent);
  color: #fff;
  border-color: var(--accent);
}

.note-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.note-col { display: flex; flex-direction: column; gap: 16px; }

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
.note-body h3 { font-size: 14px; font-weight: 600; margin-bottom: 6px; }
.note-meta { display: flex; justify-content: space-between; font-size: 12px; color: var(--text-muted); }

@media (max-width: 600px) {
  .note-grid { grid-template-columns: 1fr; }
}
</style>
