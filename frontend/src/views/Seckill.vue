<template>
  <div class="seckill-page">
    <div class="page-header">
      <h2>⚡ 限时秒杀</h2>
      <p>手慢无！超值低价限量抢购</p>
    </div>

    <div class="seckill-timer-bar">
      <div class="timer-label">🔥 本轮秒杀进行中</div>
      <div class="countdown">
        <div class="time-block">{{ hours }}</div><span>:</span>
        <div class="time-block">{{ mins }}</div><span>:</span>
        <div class="time-block">{{ secs }}</div>
      </div>
      <div class="timer-tip">倒计时结束后本轮商品将恢复原价</div>
    </div>

    <div class="seckill-grid">
      <div v-for="item in seckillItems" :key="item.id" class="seckill-card">
        <div class="seckill-card-img">
          <div class="img-placeholder">🎁</div>
          <span class="stock-progress">
            <span class="progress-bar" :style="{ width: stockPercent(item) + '%' }"></span>
          </span>
          <span class="stock-text">已抢 {{ stockPercent(item) }}%</span>
        </div>
        <div class="seckill-card-body">
          <h4>{{ item.title || '秒杀商品' }}</h4>
          <div class="seckill-prices">
            <span class="seckill-price">¥{{ ((item.payValue || 0) / 100).toFixed(0) }}</span>
            <span class="origin-price">¥{{ ((item.actualValue || 0) / 100).toFixed(0) }}</span>
            <span class="discount-badge">{{ discountPercent(item) }}折</span>
          </div>
          <div class="seckill-shop">{{ item.shopName || '精选商家' }}</div>
          <button class="btn-primary seckill-btn" @click="rushBuy(item)">
            ⚡ 立即抢购
          </button>
        </div>
        <div class="seckill-badge" v-if="item.stock < 20">即将售罄</div>
      </div>
    </div>

    <div v-if="seckillItems.length === 0 && !loading" class="empty-state">
      <span>⚡</span>
      <p>当前没有正在秒杀的商品</p>
    </div>

    <div v-if="loading" class="loading">加载中...</div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import request from '../utils/request'

const seckillItems = reactive([])
const loading = ref(false)

const hours = ref('00')
const mins = ref('30')
const secs = ref('00')

let timer = null

function stockPercent(item) {
  const total = (item.total || 100)
  const stock = (item.stock || 0)
  return Math.round((total - stock) / total * 100)
}

function discountPercent(item) {
  if (!item.payValue || !item.actualValue) return 0
  return Math.round((item.payValue / item.actualValue) * 10)
}

function rushBuy(item) {
  request.post(`/voucher-order/seckill/${item.id}`)
    .then(res => {
      if (res?.code === 200 || res?.success) {
        ElMessage.success('抢购成功！')
      } else {
        ElMessage.warning(res?.msg || '抢购失败，请重试')
      }
    })
    .catch(() => ElMessage.error('网络错误，请重试'))
}

function tick() {
  let totalSecs = parseInt(hours.value) * 3600 + parseInt(mins.value) * 60 + parseInt(secs.value)
  if (totalSecs <= 0) {
    totalSecs = 30 * 60
  }
  totalSecs--
  hours.value = String(Math.floor(totalSecs / 3600)).padStart(2, '0')
  mins.value = String(Math.floor((totalSecs % 3600) / 60)).padStart(2, '0')
  secs.value = String(totalSecs % 60).padStart(2, '0')
}

onMounted(async () => {
  timer = setInterval(tick, 1000)
  loading.value = true
  try {
    const res = await request.get('/voucher/list')
    if (res?.data) {
      seckillItems.push(...res.data)
    }
  } catch (err) {
    console.error('加载秒杀列表失败:', err)
  } finally {
    loading.value = false
  }
})

onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.seckill-timer-bar {
  background: var(--gradient-1);
  border-radius: var(--radius);
  padding: 28px 32px;
  margin-bottom: 28px;
  color: #fff;
  text-align: center;
}

.timer-label {
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 14px;
}

.countdown {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 20px;
  font-weight: 700;
  margin-bottom: 10px;
}

.time-block {
  background: rgba(0,0,0,0.3);
  padding: 10px 16px;
  border-radius: var(--radius-sm);
  font-size: 28px;
  font-family: 'Courier New', monospace;
  min-width: 56px;
}

.timer-tip {
  font-size: 12px;
  opacity: 0.8;
}

.seckill-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 20px;
}

.seckill-card {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  overflow: hidden;
  position: relative;
  transition: var(--transition);
}

.seckill-card:hover {
  border-color: var(--danger);
  transform: translateY(-3px);
  box-shadow: 0 8px 25px rgba(255, 118, 117, 0.15);
}

.seckill-card-img {
  height: 180px;
  background: var(--bg-elevated);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 10px;
  position: relative;
}

.img-placeholder { font-size: 56px; }

.stock-progress {
  width: 80%;
  height: 6px;
  background: var(--bg-primary);
  border-radius: 3px;
  overflow: hidden;
}

.progress-bar {
  display: block;
  height: 100%;
  background: var(--gradient-2);
  border-radius: 3px;
  transition: width 0.5s ease;
}

.stock-text {
  font-size: 12px;
  color: var(--text-muted);
}

.seckill-card-body {
  padding: 16px;
}

.seckill-card-body h4 {
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 10px;
}

.seckill-prices {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}

.seckill-price {
  font-size: 26px;
  font-weight: 800;
  color: var(--danger);
}

.origin-price {
  font-size: 14px;
  color: var(--text-muted);
  text-decoration: line-through;
}

.discount-badge {
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 4px;
  background: rgba(255, 118, 117, 0.15);
  color: var(--danger);
  font-weight: 600;
}

.seckill-shop {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 12px;
}

.seckill-btn {
  width: 100%;
  padding: 12px;
  font-size: 15px;
  background: var(--danger);
}

.seckill-btn:hover {
  box-shadow: 0 6px 20px rgba(255, 118, 117, 0.4);
}

.seckill-badge {
  position: absolute;
  top: 10px;
  left: 10px;
  padding: 4px 12px;
  border-radius: 20px;
  background: var(--danger);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
}

.empty-state { text-align: center; padding: 60px; color: var(--text-secondary); }
.empty-state span { font-size: 48px; display: block; margin-bottom: 12px; }
.loading { text-align: center; padding: 60px; color: var(--text-secondary); }
</style>
