<template>
  <div class="create-page">
    <div class="page-header">
      <h2>✏️ 写笔记</h2>
      <p>分享你的生活 · 美食 · 穿搭 · 旅行</p>
    </div>

    <div class="create-form card">
      <div class="form-group">
        <label>标题</label>
        <input v-model="form.title" placeholder="给你的笔记起个标题…" maxlength="100" />
      </div>

      <div class="form-group">
        <label>内容 <span class="hint">用 #话题# 添加标签</span></label>
        <textarea v-model="form.content" placeholder="写下你想分享的一切…&#10;&#10;试试用 #美食推荐# 这样的格式添加话题标签" rows="8" maxlength="2048"></textarea>
      </div>

      <div class="form-group">
        <label>图片（最多 9 张，点击上传）</label>
        <div class="image-upload-area">
          <!-- 已选图片预览 -->
          <div v-for="(img, i) in imageList" :key="i" class="image-thumb">
            <img :src="img" />
            <button class="thumb-remove" @click="removeImage(i)">✕</button>
          </div>
          <!-- 上传按钮 -->
          <label class="image-add-btn" v-if="imageList.length < 9">
            <input type="file" accept="image/*" multiple hidden @change="onFileSelect" />
            <span>+</span>
          </label>
        </div>
        <div class="upload-hint" v-if="uploading">上传中…</div>
      </div>

      <div class="form-row">
        <div class="form-group">
          <label>位置</label>
          <input v-model="form.location" placeholder="如：杭州·西湖" maxlength="100" />
        </div>
        <div class="form-group">
          <label>分类</label>
          <select v-model="form.categoryId">
            <option :value="null">不选择</option>
            <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.icon }} {{ c.name }}</option>
          </select>
        </div>
      </div>

      <button class="btn-primary btn-lg" :disabled="!form.title.trim() || !form.content.trim() || submitting" @click="publish">
        {{ submitting ? '发布中…' : '发布笔记' }}
      </button>
    </div>

    <!-- Preview -->
    <div class="preview-section" v-if="form.title || form.content">
      <h3>预览</h3>
      <div class="card preview-card">
        <h4>{{ form.title || '（标题）' }}</h4>
        <div class="preview-content" v-html="previewContent"></div>
        <div class="preview-images" v-if="imageList.length > 0">
          <img v-for="(img, i) in imageList.slice(0,9)" :key="i" :src="img" @error="$event.target.style.display='none'" />
        </div>
        <div class="preview-topics" v-if="extractedTopics.length > 0">
          <span v-for="t in extractedTopics" :key="t" class="tag tag-topic"># {{ t }}</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '../utils/request'
import { ElMessage } from 'element-plus'

const router = useRouter()
const form = ref({ title: '', content: '', cover: '', location: '', categoryId: null })
const imageList = ref([])
const uploading = ref(false)
const submitting = ref(false)
const categories = ref([])

/** 选择文件后上传到后端 */
async function onFileSelect(e) {
  const files = Array.from(e.target.files)
  if (files.length === 0) return
  if (imageList.value.length + files.length > 9) {
    ElMessage.warning('最多上传 9 张图片')
    return
  }

  uploading.value = true
  try {
    const formData = new FormData()
    files.forEach(f => formData.append('files', f))
    const token = localStorage.getItem('token')
    // 用原生 fetch，因为 axios 对 FormData + 文件上传处理可能有问题
    const res = await fetch('/api/upload', {
      method: 'POST',
      headers: token ? { 'Authorization': token } : {},
      body: formData
    })
    const data = await res.json()
    if (data.success && data.data) {
      data.data.forEach(url => imageList.value.push(url))
      ElMessage.success(`已上传 ${data.data.length} 张图片`)
    } else {
      ElMessage.error(data.errorMsg || '上传失败')
    }
  } catch (e) {
    ElMessage.error('上传失败，请重试')
  } finally {
    uploading.value = false
    e.target.value = '' // 清除 input，允许重复选同一文件
  }
}

function removeImage(i) {
  imageList.value.splice(i, 1)
}
const extractedTopics = computed(() => {
  const matches = (form.value.title + ' ' + form.value.content).match(/#([^#]+?)#/g)
  return matches ? [...new Set(matches.map(m => m.replace(/#/g, '')))] : []
})

const previewContent = computed(() => {
  return form.value.content
    .replace(/#([^#]+?)#/g, '<span style="color:#c0392b;font-weight:500;">#$1#</span>')
    .replace(/\n/g, '<br/>')
})

async function publish() {
  if (!form.value.title.trim() || !form.value.content.trim()) return
  submitting.value = true
  try {
    const payload = {
      title: form.value.title,
      content: form.value.content,
      images: imageList.value.length > 0 ? imageList.value : null,
      cover: imageList.value.length > 0 ? imageList.value[0] : null,
      location: form.value.location || null,
      categoryId: form.value.categoryId || null,
      type: 0,
    }
    const res = await request.post('/note', payload)
    if (res?.success || res?.data) {
      ElMessage.success('发布成功！')
      router.push('/note/' + (res.data || ''))
    } else {
      ElMessage.error(res?.errorMsg || '发布失败')
    }
  } catch (err) {
    ElMessage.error('发布失败，请重试')
  } finally { submitting.value = false }
}

onMounted(async () => {
  try {
    const res = await request.get('/category')
    if (res?.data) categories.value = res.data
  } catch {}
})
</script>

<style scoped>
.create-page { max-width: 680px; }

.create-form {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.form-group label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.form-group .hint {
  font-weight: 400;
  color: var(--text-muted);
  margin-left: 6px;
}

.form-group input, .form-group textarea, .form-group select {
  padding: 12px 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--bg-primary);
  color: var(--text-primary);
  font-size: 14px;
  outline: none;
  font-family: inherit;
  transition: var(--transition);
  resize: vertical;
}

.form-group input:focus, .form-group textarea:focus, .form-group select:focus {
  border-color: var(--accent);
}

.form-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.btn-lg { padding: 14px 28px; font-size: 16px; width: 100%; margin-top: 8px; }

.preview-section { margin-top: 32px; }
.preview-section h3 { font-size: 17px; font-weight: 600; margin-bottom: 12px; }

.preview-card {
  padding: 20px;
}

.preview-card h4 {
  font-size: 20px;
  font-weight: 700;
  margin-bottom: 12px;
}

.preview-content {
  font-size: 14px;
  line-height: 1.8;
  color: var(--text-secondary);
  margin-bottom: 12px;
}

.preview-images {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.preview-images img {
  width: calc(33.33% - 6px);
  aspect-ratio: 1;
  object-fit: cover;
  border-radius: var(--radius-sm);
}

.preview-topics {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

/* 图片上传 */
.image-upload-area {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.image-thumb {
  width: 100px; height: 100px;
  border-radius: var(--radius-sm);
  overflow: hidden;
  position: relative;
  border: 1px solid var(--border);
}

.image-thumb img {
  width: 100%; height: 100%;
  object-fit: cover;
}

.thumb-remove {
  position: absolute;
  top: 2px; right: 2px;
  width: 22px; height: 22px;
  border-radius: 50%;
  background: rgba(0,0,0,0.55);
  color: #fff;
  border: none;
  font-size: 12px;
  cursor: pointer;
  display: flex; align-items: center; justify-content: center;
  padding: 0;
  line-height: 1;
}

.thumb-remove:hover { background: rgba(231,76,60,0.85); }

.image-add-btn {
  width: 100px; height: 100px;
  border: 2px dashed var(--border);
  border-radius: var(--radius-sm);
  display: flex; align-items: center; justify-content: center;
  cursor: pointer;
  transition: var(--transition);
  font-size: 32px;
  color: var(--text-muted);
}

.image-add-btn:hover {
  border-color: var(--accent);
  color: var(--accent);
  background: var(--bg-elevated);
}

.upload-hint {
  font-size: 12px; color: var(--text-muted); margin-top: 6px;
}
</style>
