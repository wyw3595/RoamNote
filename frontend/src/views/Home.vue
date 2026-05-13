<template>
  <div class="home">
    <div class="page-header">
      <h2>👋 欢迎回来</h2>
      <p>Convershop-AI · 智能生活服务平台</p>
    </div>

    <div class="stats-grid">
      <div class="stat-card glowing-card purple">
        <span class="label">入驻商家</span>
        <span class="value">{{ stats.shops }}</span>
        <span class="trend">↑ 12% 本月新增</span>
      </div>
      <div class="stat-card glowing-card green">
        <span class="label">可用优惠券</span>
        <span class="value">{{ stats.vouchers }}</span>
        <span class="trend">🔥 限时抢购中</span>
      </div>
      <div class="stat-card glowing-card orange">
        <span class="label">今日秒杀</span>
        <span class="value">{{ stats.seckills }}</span>
        <span class="trend">⏰ 进行中</span>
      </div>
      <div class="stat-card glowing-card blue">
        <span class="label">AI 对话</span>
        <span class="value">{{ stats.aiChats }}</span>
        <span class="trend">🤖 DeepSeek 驱动</span>
      </div>
    </div>

    <div class="home-grid">
      <div class="card ai-card" @click="$router.push('/chat')">
        <div class="ai-card-bg"></div>
        <div class="ai-card-content">
          <h3>🤖 AI 智能助手</h3>
          <p>用自然语言搜店铺、查优惠、抢秒杀</p>
          <div class="ai-prompts">
            <span class="ai-prompt-tag">附近有什么好吃的？</span>
            <span class="ai-prompt-tag">有没有优惠券可以领？</span>
            <span class="ai-prompt-tag">帮我推荐 SPA 店铺</span>
          </div>
          <button class="btn-primary ai-btn">开始对话 →</button>
        </div>
      </div>

      <div class="quick-actions">
        <div class="card action-card" @click="$router.push('/shops')">
          <span class="action-icon">🏪</span>
          <h4>探索店铺</h4>
          <p>发现身边好店</p>
        </div>
        <div class="card action-card" @click="$router.push('/vouchers')">
          <span class="action-icon">🎫</span>
          <h4>优惠券</h4>
          <p>超值折扣等你拿</p>
        </div>
        <div class="card action-card" @click="$router.push('/seckill')">
          <span class="action-icon">⚡</span>
          <h4>限时秒杀</h4>
          <p>手慢无</p>
        </div>
        <div class="card action-card" @click="$router.push('/shops?nearby=1')">
          <span class="action-icon">📍</span>
          <h4>附近好店</h4>
          <p>Geo 精准推荐</p>
        </div>
      </div>
    </div>

    <div class="card feature-section">
      <h3>✨ 智能体验</h3>
      <div class="feature-list">
        <div class="feature-item">
          <span class="feature-icon">💬</span>
          <div>
            <strong>AI 对话式交互</strong>
            <p>像和朋友聊天一样，用自然语言完成所有操作</p>
          </div>
        </div>
        <div class="feature-item">
          <span class="feature-icon">⚡</span>
          <div>
            <strong>毫秒级秒杀</strong>
            <p>Redis + Lua 原子操作，高并发下稳定可靠</p>
          </div>
        </div>
        <div class="feature-item">
          <span class="feature-icon">🔍</span>
          <div>
            <strong>智能搜索推荐</strong>
            <p>AI 理解你的偏好，精准匹配店铺和优惠</p>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, onMounted } from 'vue'
import request from '../utils/request'

const stats = reactive({ shops: 0, vouchers: 0, seckills: 0, aiChats: 0 })

onMounted(async () => {
  stats.shops = Math.floor(Math.random() * 500) + 100
  stats.vouchers = Math.floor(Math.random() * 50) + 10
  stats.seckills = Math.floor(Math.random() * 10) + 3
  stats.aiChats = Math.floor(Math.random() * 2000) + 500
  try {
    const res = await request.get('/shop-type/list')
    if (res?.data) stats.shops = res.data.length * 20 + 50
  } catch {}
})
</script>

<style scoped>
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
  margin-bottom: 28px;
}

.glowing-card {
  position: relative;
  overflow: hidden;
}
.glowing-card::before {
  content: '';
  position: absolute;
  top: -50%;
  right: -50%;
  width: 100%;
  height: 100%;
  border-radius: 50%;
  opacity: 0.12;
  transition: var(--transition);
}
.glowing-card:hover::before {
  transform: scale(1.5);
}
.glowing-card.purple::before { background: var(--accent); }
.glowing-card.green::before { background: var(--success); }
.glowing-card.orange::before { background: var(--warning); }
.glowing-card.blue::before { background: #0984e3; }

.home-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
  margin-bottom: 28px;
}

.ai-card {
  position: relative;
  overflow: hidden;
  cursor: pointer;
  min-height: 280px;
  display: flex;
  align-items: center;
  border-color: var(--accent);
  border-width: 1px;
}

.ai-card:hover {
  border-color: var(--accent-light);
  box-shadow: 0 0 40px var(--accent-glow);
}

.ai-card-bg {
  position: absolute;
  top: -60px;
  right: -60px;
  width: 200px;
  height: 200px;
  border-radius: 50%;
  background: var(--gradient-1);
  opacity: 0.08;
  filter: blur(40px);
}

.ai-card-content h3 {
  font-size: 22px;
  margin-bottom: 8px;
}

.ai-card-content p {
  color: var(--text-secondary);
  margin-bottom: 20px;
  font-size: 14px;
}

.ai-prompts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}

.ai-prompt-tag {
  display: inline-block;
  padding: 6px 14px;
  border-radius: 20px;
  background: var(--bg-elevated);
  border: 1px solid var(--border);
  font-size: 12px;
  color: var(--text-secondary);
  cursor: pointer;
  transition: var(--transition);
}

.ai-prompt-tag:hover {
  border-color: var(--accent);
  color: var(--accent-light);
}

.ai-btn {
  font-size: 15px;
  padding: 12px 28px;
}

.quick-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.action-card {
  cursor: pointer;
  text-align: center;
  padding: 28px 20px;
}

.action-icon {
  font-size: 36px;
  display: block;
  margin-bottom: 12px;
}

.action-card h4 {
  font-size: 16px;
  margin-bottom: 4px;
}

.action-card p {
  font-size: 13px;
  color: var(--text-secondary);
}

.feature-section h3 {
  font-size: 20px;
  margin-bottom: 20px;
}

.feature-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.feature-item {
  display: flex;
  align-items: flex-start;
  gap: 16px;
  padding: 16px;
  background: var(--bg-secondary);
  border-radius: var(--radius-sm);
}

.feature-icon {
  font-size: 28px;
  flex-shrink: 0;
}

.feature-item strong {
  display: block;
  margin-bottom: 4px;
  font-size: 15px;
}

.feature-item p {
  font-size: 13px;
  color: var(--text-secondary);
}

@media (max-width: 1200px) {
  .stats-grid { grid-template-columns: repeat(2, 1fr); }
  .home-grid { grid-template-columns: 1fr; }
}

@media (max-width: 768px) {
  .stats-grid { grid-template-columns: 1fr; }
}
</style>
