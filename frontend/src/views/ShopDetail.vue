<template>
  <div class="shop-detail" v-if="shop">
    <div class="back-btn" @click="$router.back()">← 返回列表</div>

    <div class="shop-hero" :style="{ background: heroBg }">
      <div class="shop-hero-bg-images" v-if="shop.images">
        <img
          v-for="(img, i) in shopImages"
          :key="i"
          :src="img"
          class="hero-bg-img"
          :class="{ active: i === currentImg }"
        />
      </div>
      <div class="shop-hero-icon" v-else>{{ getTypeIcon(shop.typeId) }}</div>
      <div class="shop-hero-content">
        <h2>{{ shop.name }}</h2>
        <div class="hero-meta">
          <span class="shop-score-badge">⭐ {{ (shop.score || 0).toFixed(1) }}</span>
          <span>📍 {{ shop.area }}</span>
          <span>📞 {{ shop.phone || '暂无' }}</span>
        </div>
        <div class="shop-tags-hero">
          <span class="tag tag-hot" v-if="shop.score > 4.5">热门商家</span>
          <span class="tag tag-common">{{ getTypeName(shop.typeId) }}</span>
        </div>
      </div>
    </div>

    <div class="img-dots" v-if="shopImages.length > 1">
      <span
        v-for="(_, i) in shopImages"
        :key="i"
        :class="['dot', { active: i === currentImg }]"
        @click="currentImg = i"
      ></span>
    </div>

    <div class="detail-grid">
      <div class="card detail-main">
        <h3>📝 商家介绍</h3>
        <p class="shop-desc">{{ shop.description || '暂无介绍' }}</p>
        <div class="shop-hours" v-if="shop.openHours">
          <strong>营业时间：</strong>{{ shop.openHours }}
        </div>
      </div>

      <div class="card voucher-section">
        <h3>🎫 可用优惠券</h3>
        <div v-if="vouchers.length === 0" class="empty-mini">
          <p>暂无可用优惠券</p>
        </div>
        <div v-else class="voucher-mini-list">
          <div v-for="v in vouchers" :key="v.id" class="voucher-mini-item">
            <div class="voucher-mini-left">
              <span class="voucher-value">{{ v.payValue ? (v.payValue / 100).toFixed(0) : 0 }}元</span>
              <span class="voucher-label">{{ v.title }}</span>
            </div>
            <span class="btn-secondary" style="font-size:12px;padding:6px 14px;">立即抢购</span>
          </div>
        </div>
      </div>
    </div>
  </div>
  <div v-else class="loading">加载中...</div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute } from 'vue-router'
import request from '../utils/request'

const route = useRoute()
const shop = ref(null)
const vouchers = reactive([])

const types = ['美食', 'KTV', '美发', '健身', '足疗', 'SPA']
function getTypeName(typeId) { return types[(typeId || 1) - 1] || '其他' }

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

const currentImg = ref(0)
const shopImages = computed(() => {
  if (!shop.value?.images) return []
  return shop.value.images.split(',')
})
const heroBg = computed(() => {
  if (shopImages.value.length) return '#1a1f2e'
  return getTypeBg(shop.value?.typeId || 1)
})

let imgTimer = null

onMounted(async () => {
  try {
    const res = await request.get(`/shop/${route.params.id}`)
    if (res?.data) {
      shop.value = res.data
      if (shopImages.value.length > 1) {
        imgTimer = setInterval(() => {
          currentImg.value = (currentImg.value + 1) % shopImages.value.length
        }, 3000)
      }
      const vRes = await request.get(`/voucher/list/${route.params.id}`)
      if (vRes?.data) vouchers.push(...vRes.data)
    }
  } catch (err) {
    console.error('加载失败:', err)
  }
})

onBeforeUnmount(() => {
  if (imgTimer) clearInterval(imgTimer)
})
</script>

<style scoped>
.back-btn {
  display: inline-block;
  padding: 8px 16px;
  border-radius: var(--radius-sm);
  background: var(--bg-card);
  border: 1px solid var(--border);
  color: var(--text-secondary);
  cursor: pointer;
  font-size: 14px;
  margin-bottom: 20px;
  transition: var(--transition);
}

.back-btn:hover { color: var(--text-primary); border-color: var(--text-muted); }

.shop-hero {
  height: 220px;
  border-radius: var(--radius-lg);
  overflow: hidden;
  position: relative;
  margin-bottom: 24px;
}

.shop-hero-icon {
  font-size: 100px;
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  opacity: 0.2;
  pointer-events: none;
}

.shop-hero-bg-images {
  position: absolute;
  inset: 0;
}

.hero-bg-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  opacity: 0;
  transition: opacity 0.8s ease;
}

.hero-bg-img.active {
  opacity: 1;
}

.img-dots {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-top: -14px;
  margin-bottom: 24px;
  position: relative;
  z-index: 1;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--border);
  cursor: pointer;
  transition: var(--transition);
}

.dot.active {
  background: var(--accent);
  width: 24px;
  border-radius: 4px;
}

.shop-hero-content {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  padding: 30px;
  background: linear-gradient(transparent, rgba(0,0,0,0.7));
  color: #fff;
}

.shop-hero-content h2 {
  font-size: 28px;
  margin-bottom: 10px;
}

.hero-meta {
  display: flex;
  gap: 20px;
  font-size: 14px;
  opacity: 0.9;
  flex-wrap: wrap;
}

.shop-score-badge {
  color: var(--warning);
  font-weight: 600;
}

.shop-tags-hero {
  margin-top: 10px;
  display: flex;
  gap: 8px;
}

.detail-grid {
  display: grid;
  grid-template-columns: 1fr 400px;
  gap: 20px;
}

.detail-main h3, .voucher-section h3 {
  font-size: 18px;
  margin-bottom: 16px;
}

.shop-desc {
  color: var(--text-secondary);
  line-height: 1.8;
  font-size: 14px;
}

.shop-hours {
  margin-top: 16px;
  font-size: 13px;
  color: var(--text-muted);
}

.voucher-mini-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.voucher-mini-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px;
  background: var(--bg-elevated);
  border-radius: var(--radius-sm);
}

.voucher-mini-left { display: flex; align-items: center; gap: 12px; }

.voucher-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--danger);
}

.voucher-label { font-size: 14px; }

.empty-mini { text-align: center; color: var(--text-muted); padding: 20px; }

.loading { text-align: center; padding: 60px; color: var(--text-secondary); }

@media (max-width: 900px) {
  .detail-grid { grid-template-columns: 1fr; }
}
</style>
