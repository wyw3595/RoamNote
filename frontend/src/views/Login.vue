<template>
  <div class="login-page">
    <div class="login-card card">
      <div class="login-header">
        <h1>漫记</h1>
        <p>RoamNote · 发现美好生活</p>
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
              placeholder="6位验证码"
              maxlength="6"
              @keydown.enter="login"
            />
            <button
              class="btn-secondary code-btn"
              :disabled="countdown > 0 || !phoneValid"
              @click="sendCode"
            >
              {{ countdown > 0 ? `${countdown}s` : '获取验证码' }}
            </button>
          </div>
        </div>

        <button class="btn-primary login-btn" @click="login" :disabled="!canLogin">
          登录
        </button>

        <div class="login-tip">
          未注册手机号自动创建账号 · 演示环境验证码打印在服务端控制台
        </div>
      </div>

      <div v-else class="logged-in">
        <div class="avatar" :style="{ background: avatarBg }">{{ userInfo.nickName?.charAt(0) || '👤' }}</div>
        <h3>{{ userInfo.nickName || '已登录' }}</h3>
        <button class="btn-secondary logout-btn" @click="doLogout" style="width:100%;">退出登录</button>
        <button class="btn-primary" style="margin-top:12px;width:100%;" @click="$router.push('/')">
          进入首页 →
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
const colors = ['#e74c3c','#e67e22','#2ecc71','#3498db','#9b59b6','#1abc9c']
const avatarBg = computed(() => colors[(userInfo.value?.nickName?.length || 0) % colors.length])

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
    ElMessage.success('验证码已发送')
  } catch {
    ElMessage.error('发送失败')
  }
}

async function login() {
  if (!canLogin.value) return
  try {
    const res = await request.post('/user/login', { phone: phone.value, code: code.value })
    if (res?.data) {
      localStorage.setItem('token', res.data)
      localStorage.setItem('token_time', Date.now())
      token.value = res.data
      ElMessage.success('登录成功')
    } else {
      ElMessage.error(res?.errorMsg || '登录失败')
    }
  } catch {
    ElMessage.error('登录失败')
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
    userInfo.value = { nickName: '已登录用户' }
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
  width: 400px;
  max-width: 100%;
  padding: 48px 40px;
}

.login-header {
  text-align: center;
  margin-bottom: 36px;
}

.login-header h1 {
  font-size: 28px;
  font-weight: 700;
  color: var(--accent);
  letter-spacing: -0.5px;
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
  font-weight: 600;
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
.code-row input { flex: 1; }
.code-btn { white-space: nowrap; font-size: 13px; padding: 10px 14px; height: 48px; }

.login-btn { width: 100%; padding: 14px; font-size: 16px; margin-top: 8px; }

.login-tip {
  margin-top: 16px;
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
  line-height: 1.6;
}

.logged-in { text-align: center; }

.avatar {
  width: 72px; height: 72px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  color: #fff;
  margin: 0 auto 16px;
}

.logged-in h3 { font-size: 18px; margin-bottom: 20px; }
</style>
