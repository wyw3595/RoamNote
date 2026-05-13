<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-header">
        <h1 class="gradient-text">Convershop-AI</h1>
        <p>智能生活服务平台</p>
      </div>

      <div v-if="!token" class="login-form">
        <div class="form-group">
          <label>手机号</label>
          <input
            v-model="phone"
            placeholder="请输入手机号"
            maxlength="11"
            @keydown.enter="phoneValid ? sendCode() : null"
          />
        </div>

        <div class="form-group">
          <label>验证码</label>
          <div class="code-row">
            <input
              v-model="code"
              placeholder="请输入6位验证码"
              maxlength="6"
              @keydown.enter="login"
            />
            <button
              class="btn-secondary code-btn"
              :disabled="countdown > 0 || !phoneValid"
              @click="sendCode"
            >
              {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
            </button>
          </div>
        </div>

        <button class="btn-primary login-btn" @click="login" :disabled="!canLogin">
          登录
        </button>

        <div class="login-tip">
          未注册手机号将自动创建账号 · 演示环境：验证码打印在服务端控制台
        </div>
      </div>

      <div v-else class="logged-in">
        <div class="avatar">{{ userInfo.nickName?.charAt(0) || '👤' }}</div>
        <h3>{{ userInfo.nickName || userInfo.phone }}</h3>
        <p class="user-phone">{{ userInfo.phone }}</p>
        <button class="btn-secondary logout-btn" @click="doLogout">退出登录</button>
        <button class="btn-primary" style="margin-top:12px;width:100%;" @click="$router.push('/')">
          进入平台 →
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '../utils/request'

const router = useRouter()
const phone = ref('')
const code = ref('')
const countdown = ref(0)
const token = ref(localStorage.getItem('token') || '')
const userInfo = ref({})

const phoneValid = computed(() => /^1[3-9]\d{9}$/.test(phone.value))
const canLogin = computed(() => phoneValid.value && code.value.length === 6)

let timer = null

async function sendCode() {
  if (!phoneValid.value || countdown.value > 0) return
  try {
    await request.post(`/user/code?phone=${phone.value}`)
    countdown.value = 60
    timer = setInterval(() => {
      countdown.value--
      if (countdown.value <= 0) clearInterval(timer)
    }, 1000)
    ElMessage.success('验证码已发送，请查看控制台输出')
  } catch {
    ElMessage.error('发送失败')
  }
}

async function login() {
  if (!canLogin.value) return
  try {
    const res = await request.post('/user/login', { phone: phone.value, code: code.value })
    if (res?.data) {
      const t = res.data
      localStorage.setItem('token', t)
      localStorage.setItem('token_time', Date.now())
      token.value = t
      ElMessage.success('登录成功')
    } else {
      ElMessage.error(res?.errorMsg || '登录失败')
    }
  } catch {
    ElMessage.error('登录失败，请重试')
  }
}

function doLogout() {
  localStorage.removeItem('token')
  localStorage.removeItem('token_time')
  token.value = ''
  userInfo.value = {}
  ElMessage.info('已退出登录')
}

onMounted(() => {
  if (token.value) {
    // 简单解码一下token中的用户信息（后端存的是hash结构，这里做不了完整解析，仅展示）
    userInfo.value = { nickName: '已登录用户', phone: phone.value || '' }
  }
})
</script>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  padding: 20px;
}

.login-card {
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 48px 40px;
  width: 420px;
  max-width: 100%;
}

.login-header {
  text-align: center;
  margin-bottom: 36px;
}

.login-header h1 {
  font-size: 28px;
}

.login-header p {
  color: var(--text-secondary);
  margin-top: 6px;
  font-size: 14px;
}

.form-group {
  margin-bottom: 20px;
}

.form-group label {
  display: block;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.form-group input {
  width: 100%;
  padding: 14px 16px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: var(--bg-primary);
  color: var(--text-primary);
  font-size: 15px;
  outline: none;
  transition: var(--transition);
}

.form-group input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-glow);
}

.code-row {
  display: flex;
  gap: 12px;
}

.code-row input {
  flex: 1;
}

.code-btn {
  white-space: nowrap;
  font-size: 13px;
  padding: 10px 16px;
  height: 48px;
}

.code-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.login-btn {
  width: 100%;
  padding: 14px;
  font-size: 16px;
  margin-top: 8px;
}

.login-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.login-tip {
  margin-top: 16px;
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
  line-height: 1.6;
}

.logged-in {
  text-align: center;
}

.avatar {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  background: var(--gradient-1);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  color: #fff;
  margin: 0 auto 16px;
}

.logged-in h3 {
  font-size: 18px;
  margin-bottom: 4px;
}

.user-phone {
  color: var(--text-muted);
  font-size: 13px;
  margin-bottom: 20px;
}

.logout-btn {
  width: 100%;
}
</style>
