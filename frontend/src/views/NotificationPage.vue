<template>
  <div class="noti-page">
    <div class="page-header">
      <h2>🔔 通知</h2>
      <p>
        <span v-if="unread > 0">{{ unread }} 条未读</span>
        <span v-else>全部已读</span>
        <button class="btn-ghost" v-if="unread > 0" @click="markAllRead" style="margin-left:12px;">全部已读</button>
      </p>
    </div>

    <div class="noti-list" v-if="notifications.length > 0">
      <div v-for="n in notifications" :key="n.id" class="card noti-card" :class="{ unread: !n.isRead }" @click="goTarget(n)">
        <span class="noti-avatar avatar-sm" style="display:flex;align-items:center;justify-content:center;color:#fff;font-weight:600;flex-shrink:0;" :style="{ background: avatarCol(n.fromId || 0) }">
          {{ n.fromName?.[0] || '?' }}
        </span>
        <div class="noti-body">
          <div class="noti-text">
            <strong>{{ n.fromName || '用户' }}</strong>
            {{ n.content }}
          </div>
          <span class="noti-time">{{ fmtTime(n.createTime) }}</span>
        </div>
        <div class="noti-actions">
          <span class="noti-dot" v-if="!n.isRead"></span>
          <button class="btn-ghost" @click.stop="delNoti(n)">✕</button>
        </div>
      </div>
    </div>

    <div class="empty-state" v-if="!loading && notifications.length === 0">
      <span class="empty-icon">🔔</span>
      <p>暂无通知</p>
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

const router = useRouter()
const notifications = ref([])
const unread = ref(0)
const loading = ref(false)
const colors = ['#e74c3c','#e67e22','#2ecc71','#3498db','#9b59b6','#1abc9c']
function avatarCol(id) { return colors[(id || 0) % colors.length] }

function fmtTime(t) {
  if (!t) return ''
  const diff = Date.now() - new Date(t).getTime()
  if (diff < 6e4) return '刚刚'
  if (diff < 36e5) return Math.floor(diff/6e4) + '分钟前'
  if (diff < 864e5) return Math.floor(diff/36e5) + '小时前'
  const d = new Date(t)
  return (d.getMonth()+1) + '-' + d.getDate()
}

function goTarget(n) {
  if (!n.isRead) markRead(n)
  if (n.targetId) {
    if (n.type === 2) router.push('/note/' + n.targetId)
    else router.push('/note/' + n.targetId)
  }
}

async function markRead(n) {
  try {
    await request.put('/notification/' + n.id + '/read')
    n.isRead = true
    unread.value = Math.max(0, unread.value - 1)
  } catch {}
}

async function markAllRead() {
  try {
    await request.put('/notification/read-all')
    notifications.value.forEach(n => n.isRead = true)
    unread.value = 0
  } catch {}
}

async function delNoti(n) {
  try {
    await request.delete('/notification/' + n.id)
    if (!n.isRead) unread.value = Math.max(0, unread.value - 1)
    notifications.value = notifications.value.filter(x => x.id !== n.id)
  } catch {}
}

onMounted(async () => {
  loading.value = true
  try {
    const [listRes, countRes] = await Promise.all([
      request.get('/notification', { params: { page: 1, size: 50 } }),
      request.get('/notification/unread-count'),
    ])
    if (listRes?.data) notifications.value = listRes.data
    if (countRes?.data !== undefined) unread.value = countRes.data
  } catch {} finally { loading.value = false }
})
</script>

<style scoped>
.noti-list { display: flex; flex-direction: column; gap: 8px; }

.noti-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 20px;
  cursor: pointer;
}

.noti-card.unread { background: var(--red-soft); border-color: transparent; }

.noti-body { flex: 1; min-width: 0; }

.noti-text { font-size: 14px; line-height: 1.5; }
.noti-text strong { font-weight: 600; margin-right: 4px; }

.noti-time { font-size: 12px; color: var(--text-muted); display: block; margin-top: 2px; }

.noti-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }

.noti-dot {
  width: 8px; height: 8px;
  border-radius: 50%;
  background: var(--accent);
}
</style>
