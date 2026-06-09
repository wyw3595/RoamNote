<template>
  <div class="detail-page" v-if="note">
    <!-- Author -->
    <div class="detail-header">
      <div class="detail-author" @click="$router.push('/user/' + note.userId)">
        <span class="avatar-md" :style="{ background: avatarBg }">{{ note.userName?.[0] }}</span>
        <div>
          <div class="author-name">{{ note.userName }}</div>
          <div class="author-meta">{{ note.location || '发布笔记' }} · {{ timeAgo }}</div>
        </div>
      </div>
      <div class="detail-actions" v-if="note.userId === myUserId">
        <button class="btn-secondary btn-sm" @click="$router.push('/note/' + note.id + '/edit')">编辑</button>
        <button class="btn-secondary btn-sm" @click="deleteNote">删除</button>
      </div>
    </div>

    <!-- Content -->
    <h1 class="detail-title">{{ note.title }}</h1>
    <div class="detail-content" v-html="renderContent"></div>

    <!-- Images -->
    <div class="detail-images" v-if="images.length > 0">
      <img v-for="(img, i) in images" :key="i" :src="img" class="detail-img" />
    </div>

    <!-- Topics -->
    <div class="detail-topics" v-if="topics.length > 0">
      <span v-for="t in topics" :key="t" class="tag tag-topic" @click="searchTopic(t)"># {{ t }}</span>
    </div>

    <!-- Actions -->
    <div class="detail-actions">
      <button class="btn-secondary action-btn" :class="{ active: note.isLike }" @click="toggleLike">
        ❤️ {{ note.liked || 0 }}
      </button>
      <div class="bookmark-wrapper">
        <button class="btn-secondary action-btn" :class="{ active: note.isBookmarked }" @click="togglePicker">
          🔖 {{ note.isBookmarked ? '已收藏' : '收藏' }}
        </button>
        <!-- 收藏夹选择弹窗 -->
        <div class="picker-popover" v-if="showPicker" @click.self="showPicker = false">
          <div class="picker-panel" @click.stop>
            <div class="picker-header">
              <span>选择收藏夹</span>
              <button class="btn-ghost" @click="showPicker = false">✕</button>
            </div>
            <div class="picker-list" v-if="collections.length > 0">
              <div v-for="c in collections" :key="c.id" class="picker-item"
                   :class="{ checked: c.hasNote }" @click="toggleCollection(c)">
                <span class="picker-check">{{ c.hasNote ? '✓' : '○' }}</span>
                <span class="picker-name">{{ c.name }}</span>
                <span class="picker-count">{{ c.noteCount || 0 }}篇</span>
              </div>
            </div>
            <div class="picker-empty" v-else>暂无收藏夹，去创建 →</div>
            <div class="picker-footer">
              <button class="btn-primary btn-sm" @click="quickBookmark">
                {{ note.isBookmarked ? '取消全部收藏' : '一键收藏' }}
              </button>
            </div>
          </div>
        </div>
      </div>
      <span class="action-btn text">💬 {{ note.comments || 0 }}</span>
      <span class="action-btn text">👁 {{ note.views || 0 }}</span>
    </div>

    <!-- Comments -->
    <div class="comments-section">
      <h3>评论 ({{ totalComments }})</h3>

      <!-- Comment Input -->
      <div class="comment-input-box" v-if="isLoggedIn">
        <div class="reply-indicator" v-if="replyingTo">
          <span>回复 @{{ replyingTo.userName }}</span>
          <button class="btn-ghost" @click="cancelReply">✕ 取消</button>
        </div>
        <div class="input-row">
          <textarea v-model="commentText" :placeholder="replyingTo ? '写下回复…' : '写下你的评论…'" rows="3" maxlength="255"></textarea>
          <button class="btn-primary btn-sm" :disabled="!commentText.trim()" @click="submitComment">发布</button>
        </div>
      </div>
      <div v-else class="comment-login-hint" @click="$router.push('/login')">登录后发表评论 →</div>

      <!-- Comment List -->
      <div class="comment-list">
        <div v-for="c in comments" :key="c.id" class="comment-item">
          <div class="comment-avatar avatar-sm" :style="{ background: avatarCol(c.userId) }">{{ c.userName?.[0] }}</div>
          <div class="comment-body">
            <div class="comment-header">
              <span class="comment-name">{{ c.userName }}</span>
              <span class="comment-time">{{ fmtTime(c.createTime) }}</span>
            </div>
            <div class="comment-content">
              <span v-if="c.targetUserName" class="reply-to">回复 @{{ c.targetUserName }}：</span>
              {{ c.content }}
            </div>
            <div class="comment-footer">
              <span class="comment-like" :class="{ liked: c.isLike }" @click="likeComment(c)">❤️ {{ c.liked || 0 }}</span>
              <span class="comment-reply-btn" @click="replyTo(c)">回复</span>
            </div>
            <!-- Replies -->
            <div class="replies" v-if="c.replies && c.replies.length > 0">
              <div v-for="r in c.replies" :key="r.id" class="reply-item">
                <span class="reply-name">{{ r.userName }}</span>
                <span v-if="r.targetUserName" class="reply-to">回复 @{{ r.targetUserName }}：</span>
                <span class="reply-content">{{ r.content }}</span>
                <span class="reply-like" :class="{ liked: r.isLike }" @click="likeComment(r)">❤️ {{ r.liked || 0 }}</span>
              </div>
              <span class="more-replies" v-if="c.replyCount > (c.replies?.length || 0)" @click="loadReplies(c)">展开全部 {{ c.replyCount }} 条回复</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- Back -->
    <div class="back-link">
      <button class="btn-ghost" @click="$router.back()">← 返回</button>
    </div>
  </div>

  <div class="loading-spin" v-else>
    <div class="loading-dot"></div><div class="loading-dot"></div><div class="loading-dot"></div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import request from '../utils/request'
import { ElMessage } from 'element-plus'

const route = useRoute()
const router = useRouter()
const note = ref(null)
const comments = ref([])
const totalComments = ref(0)
const commentText = ref('')
const isLoggedIn = computed(() => !!localStorage.getItem('token'))
const myUserId = ref(null)
const colors = ['#e74c3c','#e67e22','#2ecc71','#3498db','#9b59b6','#1abc9c','#e84393','#00b894','#6c5ce7','#fd79a8']
const avatarBg = computed(() => colors[(note.value?.userId || 0) % colors.length])
function avatarCol(id) { return colors[(id || 0) % colors.length] }

const images = computed(() => {
  if (!note.value?.images) return []
  if (Array.isArray(note.value.images)) return note.value.images
  return note.value.images.split(',')
})

const topics = computed(() => {
  if (!note.value?.topics) return []
  if (Array.isArray(note.value.topics)) return note.value.topics
  return note.value.topics.split(',').filter(Boolean)
})

const timeAgo = computed(() => fmtTime(note.value?.createTime))
const renderContent = computed(() => {
  if (!note.value?.content) return ''
  return note.value.content
    .replace(/#([^#]+?)#/g, '<span class="topic-link">#$1#</span>')
    .replace(/\n/g, '<br/>')
})

function fmtTime(t) {
  if (!t) return ''
  const diff = Date.now() - new Date(t).getTime()
  if (diff < 6e4) return '刚刚'
  if (diff < 36e5) return Math.floor(diff/6e4) + '分钟前'
  if (diff < 864e5) return Math.floor(diff/36e5) + '小时前'
  const d = new Date(t)
  return (d.getMonth()+1) + '-' + d.getDate()
}

async function loadNote() {
  try {
    const res = await request.get('/note/' + route.params.id)
    if (res?.data) note.value = res.data
  } catch (err) { console.error(err) }
}

async function loadComments() {
  try {
    const res = await request.get('/comment/note/' + route.params.id, { params: { page: 1, size: 20 } })
    if (res?.data) { comments.value = res.data; totalComments.value = res.total || 0 }
  } catch { /* 未登录时静默 */ }
}

async function toggleLike() {
  try {
    await request.put('/note/like/' + note.value.id)
    note.value.isLike = !note.value.isLike
    note.value.liked += note.value.isLike ? 1 : -1
  } catch { ElMessage.error('操作失败，请先登录') }
}

// --- 收藏夹选择器 ---
const showPicker = ref(false)
const collections = ref([])

async function togglePicker() {
  if (!showPicker.value) {
    // 打开选择器时加载收藏夹状态
    await loadCollectionsStatus()
  }
  showPicker.value = !showPicker.value
}

async function loadCollectionsStatus() {
  try {
    const res = await request.get('/collection/note/' + note.value.id)
    if (res?.data) collections.value = res.data
  } catch { /* 未登录则加载失败 */ }
}

async function toggleCollection(c) {
  if (c.hasNote) {
    // 从此收藏夹移除
    try {
      await request.delete('/collection/' + c.id + '/note/' + note.value.id)
      c.hasNote = false
      c.noteCount = Math.max(0, (c.noteCount || 1) - 1)
      updateBookmarkState()
      ElMessage.success('已从「' + c.name + '」移除')
    } catch { ElMessage.error('移除失败') }
  } else {
    // 加入此收藏夹
    try {
      const res = await request.post('/collection/' + c.id + '/note', { noteId: note.value.id })
      if (res?.success) {
        c.hasNote = true
        c.noteCount = (c.noteCount || 0) + 1
        updateBookmarkState()
        ElMessage.success('已收藏到「' + c.name + '」')
      } else {
        ElMessage.warning(res?.errorMsg || '收藏失败')
      }
    } catch { ElMessage.error('收藏失败') }
  }
}

async function quickBookmark() {
  // 一键收藏/取消：走原有逻辑（默认收藏夹）
  try {
    await request.put('/note/bookmark/' + note.value.id)
    note.value.isBookmarked = !note.value.isBookmarked
    if (note.value.isBookmarked) {
      ElMessage.success('已收藏到「默认收藏夹」')
    } else {
      ElMessage.info('已取消收藏')
    }
    // 刷新选择器状态
    if (showPicker.value) await loadCollectionsStatus()
  } catch { ElMessage.error('操作失败，请先登录') }
}

function updateBookmarkState() {
  note.value.isBookmarked = collections.value.some(c => c.hasNote)
}

const replyingTo = ref(null)

async function submitComment() {
  if (!commentText.value.trim()) return
  const text = commentText.value.trim()
  try {
    const body = { noteId: note.value.id, content: text }
    if (replyingTo.value) {
      body.parentId = replyingTo.value.parentId || replyingTo.value.id
      body.answerId = replyingTo.value.id
      body.targetUserId = replyingTo.value.userId
    } else {
      body.parentId = 0
    }
    const res = await request.post('/comment', body)
    // 后端返回 commentId 表示成功
    if (res?.success || res?.data) {
      commentText.value = ''
      replyingTo.value = null
      note.value.comments = (note.value.comments || 0) + 1
      ElMessage.success('评论发布成功')
      await loadComments()
    } else {
      ElMessage.warning(res?.errorMsg || '发布失败')
    }
  } catch (e) {
    if (e?.response?.status === 401) {
      ElMessage.error('请先登录')
    } else {
      ElMessage.error('发布失败，请重试')
    }
  }
}

function replyTo(c) {
  replyingTo.value = c
  commentText.value = ''
  const el = document.querySelector('textarea')
  if (el) el.focus()
}

function cancelReply() {
  replyingTo.value = null
  commentText.value = ''
}

async function likeComment(c) {
  try {
    await request.put('/comment/like/' + c.id)
    c.isLike = !c.isLike
    c.liked += c.isLike ? 1 : -1
  } catch { ElMessage.error('操作失败') }
}

async function loadReplies(c) {
  try {
    const res = await request.get('/comment/' + c.id + '/replies')
    if (res?.data) {
      c.replies = res.data
    }
  } catch { ElMessage.error('加载回复失败') }
}

async function deleteNote() {
  if (!confirm('确认删除这篇笔记？')) return
  try {
    await request.delete('/note/' + note.value.id)
    router.push('/')
  } catch {}
}

function searchTopic(t) { router.push('/search?keyword=' + encodeURIComponent(t)) }

onMounted(async () => {
  try {
    const me = await request.get('/user/me')
    if (me?.data) myUserId.value = me.data.id
  } catch {}
  await loadNote()
  await loadComments()
})
</script>

<style scoped>
.detail-page { max-width: 680px; }

.detail-actions { display: flex; gap: 8px; }

.detail-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.detail-author {
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
}

.author-name { font-size: 15px; font-weight: 600; }
.author-meta { font-size: 12px; color: var(--text-muted); }

.detail-title {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.35;
  margin-bottom: 16px;
  letter-spacing: -0.3px;
}

.detail-content {
  font-size: 15px;
  line-height: 1.8;
  color: var(--text-primary);
  margin-bottom: 20px;
  word-break: break-word;
}

.detail-content :deep(.topic-link) {
  color: var(--accent);
  font-weight: 500;
}

.detail-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}

.detail-img {
  width: calc(33.33% - 6px);
  border-radius: var(--radius-sm);
  object-fit: cover;
  cursor: pointer;
  transition: var(--transition);
}
.detail-img:hover { opacity: 0.9; }

.detail-topics {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}

.detail-actions {
  display: flex;
  gap: 10px;
  margin-bottom: 32px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--border);
}

.action-btn {
  font-size: 13px;
  padding: 8px 16px;
}

.action-btn.active {
  background: var(--red-soft);
  border-color: var(--accent);
  color: var(--accent);
}

.action-btn.text {
  background: none; border: none; cursor: default;
  font-size: 13px; color: var(--text-muted);
  padding: 8px 4px;
}

.btn-sm { font-size: 13px; padding: 7px 16px; }

.comments-section h3 {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 20px;
}

.comment-input-box {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 24px;
}

.reply-indicator {
  display: flex; justify-content: space-between; align-items: center;
  background: var(--bg-elevated); border-radius: 8px; padding: 6px 12px;
  font-size: 13px; color: var(--text-secondary);
}

.input-row {
  display: flex; gap: 12px; align-items: flex-end;
}

.input-row textarea {
  flex: 1;
  padding: 12px 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--bg-secondary);
  color: var(--text-primary);
  font-size: 14px;
  resize: vertical;
  outline: none;
  font-family: inherit;
}

.input-row textarea:focus { border-color: var(--accent); }

.comment-login-hint {
  text-align: center;
  padding: 20px;
  color: var(--accent);
  cursor: pointer;
  font-size: 14px;
}

.comment-list { display: flex; flex-direction: column; }

.comment-item {
  display: flex;
  gap: 12px;
  padding: 16px 0;
  border-bottom: 1px solid var(--border);
}

.comment-avatar {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #fff;
  font-weight: 600;
}

.comment-body { flex: 1; min-width: 0; }

.comment-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 4px;
}

.comment-name { font-size: 13px; font-weight: 600; }
.comment-time { font-size: 11px; color: var(--text-muted); }

.comment-content { font-size: 14px; line-height: 1.5; word-break: break-word; }

.reply-to { color: var(--accent); }

.comment-footer {
  display: flex;
  gap: 16px;
  margin-top: 8px;
}

.comment-like, .comment-reply-btn {
  font-size: 12px;
  color: var(--text-muted);
  cursor: pointer;
  transition: var(--transition);
}

.comment-like:hover, .comment-reply-btn:hover { color: var(--text-secondary); }
.comment-like.liked { color: var(--accent); }

.replies {
  margin-top: 10px;
  padding-left: 12px;
  border-left: 2px solid var(--border);
}

.reply-item {
  padding: 6px 0;
  font-size: 13px;
  line-height: 1.5;
}

.reply-name { font-weight: 600; margin-right: 4px; }
.reply-content { color: var(--text-secondary); }
.reply-like {
  font-size: 11px; color: var(--text-muted); cursor: pointer;
  margin-left: 8px;
}
.reply-like.liked { color: var(--accent); }

.more-replies {
  display: block;
  font-size: 12px;
  color: var(--accent);
  cursor: pointer;
  padding: 6px 0;
}

.back-link { margin-top: 40px; }

/* 收藏夹选择器 */
.bookmark-wrapper { position: relative; }

.picker-popover {
  position: fixed; inset: 0;
  background: rgba(0,0,0,0.3);
  z-index: 100;
  display: flex; align-items: center; justify-content: center;
}
.picker-panel {
  background: var(--bg-primary);
  border-radius: 12px;
  width: 340px; max-height: 60vh;
  display: flex; flex-direction: column;
  box-shadow: 0 8px 32px rgba(0,0,0,0.18);
  overflow: hidden;
}
.picker-header {
  display: flex; justify-content: space-between; align-items: center;
  padding: 16px 20px 12px;
  border-bottom: 1px solid var(--border);
  font-size: 14px; font-weight: 600;
}
.picker-list { flex: 1; overflow-y: auto; padding: 8px; }
.picker-item {
  display: flex; align-items: center; gap: 10px;
  padding: 10px 12px; border-radius: 8px;
  cursor: pointer; transition: var(--transition);
}
.picker-item:hover { background: var(--bg-secondary); }
.picker-item.checked { background: var(--red-soft); }
.picker-check { font-size: 16px; width: 20px; text-align: center; }
.picker-item.checked .picker-check { color: var(--accent); }
.picker-name { flex: 1; font-size: 14px; font-weight: 500; }
.picker-count { font-size: 12px; color: var(--text-muted); }
.picker-empty { padding: 32px 20px; text-align: center; color: var(--text-muted); font-size: 13px; }
.picker-footer {
  padding: 12px 20px; border-top: 1px solid var(--border);
  display: flex; justify-content: center;
}
</style>
