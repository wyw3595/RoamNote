<template>
  <div class="shop-list">
    <div class="page-header">
      <h2>🏪 探索店铺</h2>
      <p>发现身边的优质商家</p>
    </div>

    <div class="search-bar">
      <div class="search-input-wrapper">
        <span class="search-icon">🔍</span>
        <input v-model="keyword" @keydown.enter="search" placeholder="搜索店铺名称..." />
      </div>
      <div class="filter-group">
        <button
          v-for="t in types"
          :key="t.id"
          :class="['btn-secondary', 'filter-btn', { active: activeType === t.name }]"
          @click="filterByType(t)"
        >
          {{ t.name }}
        </button>
        <button
          :class="['btn-secondary', 'filter-btn', { active: !activeType }]"
          @click="activeType = ''; search()"
        >
          全部
        </button>
      </div>
    </div>

    <div v-if="loading" class="loading">加载中...</div>

    <div v-else class="shop-grid">
      <div v-for="shop in shops" :key="shop.id" class="card shop-card" @click="$router.push(`/shop/${shop.id}`)">
        <div class="shop-card-img" :style="{ background: shopImg(shop) ? '' : getTypeBg(shop.typeId) }">
          <img v-if="shopImg(shop)" :src="shopImg(shop)" class="shop-thumb" />
          <span v-else class="shop-icon">{{ getTypeIcon(shop.typeId) }}</span>
          <span class="shop-type-tag">{{ getTypeName(shop.typeId) }}</span>
        </div>
        <div class="shop-card-body">
          <h4 class="shop-name">{{ shop.name }}</h4>
          <div class="shop-meta">
            <span class="shop-score">⭐ {{ (shop.score || 0).toFixed(1) }}</span>
            <span class="shop-sold">月销 {{ shop.sold || 0 }}</span>
          </div>
          <div class="shop-address">📍 {{ shop.area || '未知区域' }}</div>
        </div>
        <div class="shop-card-tags" v-if="shop.tags">
          <span class="tag tag-hot" v-if="shop.score > 4.5">热门</span>
          <span class="tag tag-new" v-if="shop.isNew">新店</span>
        </div>
      </div>
    </div>

    <div v-if="!loading && shops.length === 0" class="empty-state">
      <span>😕</span>
      <p>没有找到相关店铺</p>
    </div>

    <div class="pagination" v-if="total > pageSize">
      <button class="btn-secondary" :disabled="page === 1" @click="page--; search()">上一页</button>
      <span class="page-info">{{ page }} / {{ Math.ceil(total / pageSize) }}</span>
      <button class="btn-secondary" :disabled="page * pageSize >= total" @click="page++; search()">下一页</button>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import request from '../utils/request'

const shops = reactive([])
const keyword = ref('')
const activeType = ref('')
const loading = ref(false)
const page = ref(1)
const total = ref(0)
const pageSize = 10

const types = [
  { id: 1, name: '美食' },
  { id: 2, name: 'KTV' },
  { id: 3, name: '美发' },
  { id: 4, name: '健身' },
  { id: 5, name: '足疗' },
  { id: 6, name: 'SPA' },
]

const typeNameMap = Object.fromEntries(types.map(t => [t.id, t.name]))

function getTypeName(typeId) {
  return typeNameMap[typeId] || '其他'
}

const typeIconMap = { 1: '🍜', 2: '🎤', 3: '💇', 4: '💪', 5: '🦶', 6: '💆' }
const typeBgMap = {
  1: 'linear-gradient(135deg, #fd79a8, #e84393)',
  2: 'linear-gradient(135deg, #6c5ce7, #a29bfe)',
  3: 'linear-gradient(135deg, #00cec9, #0984e3)',
  4: 'linear-gradient(135deg, #00b894, #55efc4)',
  5: 'linear-gradient(135deg, #fdcb6e, #e17055)',
  6: 'linear-gradient(135deg, #e17055, #d63031)',
}

function getTypeIcon(typeId) { return typeIconMap[typeId] || '🏪' }
function getTypeBg(typeId) { return typeBgMap[typeId] || 'linear-gradient(135deg, #636e72, #2d3436)' }
function shopImg(shop) {
  if (!shop.images) return ''
  return shop.images.split(',')[0]
}

function filterByType(t) {
  if (activeType.value === t.name) {
    activeType.value = ''
  } else {
    activeType.value = t.name
  }
  search()
}

async function search() {
  loading.value = true
  try {
    const params = { current: page.value }
    shops.length = 0
    if (keyword.value.trim()) {
      params.name = keyword.value.trim()
      const res = await request.get('/shop/of/name', { params })
      if (res?.data && Array.isArray(res.data)) {
        shops.push(...res.data)
        total.value = res.total || res.data.length
      }
    } else {
      if (activeType.value) {
        params.typeId = types.find(t => t.name === activeType.value)?.id
      }
      const res = await request.get('/shop/of/type', { params })
      if (res?.data && Array.isArray(res.data)) {
        shops.push(...res.data)
        total.value = res.total || res.data.length
      }
    }
  } catch (err) {
    console.error('搜索失败:', err)
  } finally {
    loading.value = false
  }
}

onMounted(() => search())
</script>

<style scoped>
.search-bar {
  margin-bottom: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.search-input-wrapper {
  position: relative;
  max-width: 400px;
}

.search-icon {
  position: absolute;
  left: 16px;
  top: 50%;
  transform: translateY(-50%);
  font-size: 18px;
}

.search-input-wrapper input {
  width: 100%;
  padding: 14px 16px 14px 48px;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  background: var(--bg-card);
  color: var(--text-primary);
  font-size: 15px;
  outline: none;
  transition: var(--transition);
}

.search-input-wrapper input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-glow);
}

.filter-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.filter-btn {
  padding: 8px 18px;
  font-size: 13px;
}

.filter-btn.active {
  background: var(--accent);
  border-color: var(--accent);
  color: #fff;
}

.shop-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 20px;
}

.shop-card {
  cursor: pointer;
  padding: 0;
  overflow: hidden;
  position: relative;
}

.shop-card-img {
  height: 160px;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  overflow: hidden;
}

.shop-thumb {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.shop-icon {
  font-size: 56px;
  filter: drop-shadow(0 4px 6px rgba(0,0,0,0.3));
}

.img-placeholder {
  font-size: 48px;
  color: rgba(255,255,255,0.8);
  font-weight: 700;
}

.shop-type-tag {
  position: absolute;
  top: 12px;
  right: 12px;
  padding: 4px 12px;
  border-radius: 20px;
  background: rgba(0,0,0,0.5);
  color: #fff;
  font-size: 12px;
  backdrop-filter: blur(10px);
}

.shop-card-body {
  padding: 16px;
}

.shop-name {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 8px;
}

.shop-meta {
  display: flex;
  gap: 16px;
  margin-bottom: 6px;
  font-size: 13px;
  color: var(--text-secondary);
}

.shop-score { color: var(--warning); }

.shop-address {
  font-size: 12px;
  color: var(--text-muted);
}

.shop-card-tags {
  position: absolute;
  top: 12px;
  left: 12px;
  display: flex;
  gap: 6px;
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-top: 32px;
}

.page-info {
  font-size: 14px;
  color: var(--text-secondary);
}

.loading, .empty-state {
  text-align: center;
  padding: 60px;
  color: var(--text-secondary);
}

.empty-state span { font-size: 48px; display: block; margin-bottom: 12px; }
</style>
