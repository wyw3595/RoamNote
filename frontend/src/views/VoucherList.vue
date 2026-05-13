<template>
  <div class="voucher-page">
    <div class="page-header">
      <h2>🎫 优惠券</h2>
      <p>精选超值优惠，尽享折扣</p>
    </div>

    <div class="voucher-grid">
      <div v-for="v in vouchers" :key="v.id" class="voucher-card">
        <div class="voucher-card-left">
          <div class="voucher-price">
            <span class="price-symbol">¥</span>
            <span class="price-value">{{ ((v.payValue || 0) / 100).toFixed(0) }}</span>
          </div>
          <div class="voucher-info">
            <h4>{{ v.title }}</h4>
            <p class="voucher-sub">{{ v.subTitle }}</p>
            <p class="voucher-shop">🏪 {{ v.shopName || '平台通用' }}</p>
          </div>
        </div>
        <div class="voucher-card-right">
          <div class="voucher-discount">
            <span class="discount-label">抵扣</span>
            <span class="discount-value">¥{{ ((v.actualValue || 0) / 100).toFixed(0) }}</span>
          </div>
          <button class="btn-primary voucher-btn">立即抢购</button>
          <span class="voucher-stock" v-if="v.stock">库存: {{ v.stock }}</span>
          <span class="voucher-rules" :title="v.rules">📋 查看规则</span>
        </div>
        <div class="voucher-ribbon" v-if="v.stock && v.stock < 20">🔥 即将售罄</div>
      </div>
    </div>

    <div v-if="vouchers.length === 0 && !loading" class="empty-state">
      <span>🎫</span>
      <p>暂无可领取的优惠券</p>
    </div>

    <div v-if="loading" class="loading">加载中...</div>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import request from '../utils/request'

const vouchers = reactive([])
const loading = ref(false)

onMounted(async () => {
  loading.value = true
  try {
    const res = await request.get('/voucher/list')
    if (res?.data) {
      vouchers.push(...res.data)
    }
  } catch (err) {
    console.error('加载优惠券失败:', err)
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.voucher-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(420px, 1fr));
  gap: 20px;
}

.voucher-card {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 24px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  position: relative;
  overflow: hidden;
  transition: var(--transition);
}

.voucher-card:hover {
  border-color: var(--accent);
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
}

.voucher-card::before {
  content: '';
  position: absolute;
  top: -20px;
  left: -20px;
  width: 100px;
  height: 100px;
  border-radius: 50%;
  background: var(--gradient-1);
  opacity: 0.06;
}

.voucher-card-left {
  display: flex;
  gap: 20px;
  align-items: center;
}

.voucher-price {
  display: flex;
  align-items: baseline;
  gap: 2px;
}

.price-symbol {
  font-size: 18px;
  font-weight: 600;
  color: var(--danger);
}

.price-value {
  font-size: 42px;
  font-weight: 800;
  color: var(--danger);
  line-height: 1;
}

.voucher-info h4 {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 4px;
}

.voucher-sub {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}

.voucher-shop {
  font-size: 12px;
  color: var(--text-muted);
}

.voucher-card-right {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.voucher-discount {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.discount-label {
  font-size: 12px;
  color: var(--text-muted);
}

.discount-value {
  font-size: 20px;
  font-weight: 700;
  color: var(--success);
}

.voucher-btn {
  font-size: 13px;
  padding: 8px 20px;
  white-space: nowrap;
}

.voucher-stock {
  font-size: 11px;
  color: var(--text-muted);
}

.voucher-rules {
  font-size: 11px;
  color: var(--text-secondary);
  cursor: pointer;
}

.voucher-ribbon {
  position: absolute;
  top: 14px;
  right: -30px;
  transform: rotate(45deg);
  background: var(--danger);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  padding: 4px 40px;
}

.empty-state { text-align: center; padding: 60px; color: var(--text-secondary); }
.empty-state span { font-size: 48px; display: block; margin-bottom: 12px; }
.loading { text-align: center; padding: 60px; color: var(--text-secondary); }

@media (max-width: 768px) {
  .voucher-grid { grid-template-columns: 1fr; }
  .voucher-card { flex-direction: column; text-align: center; gap: 16px; }
  .voucher-card-left { flex-direction: column; }
}
</style>
