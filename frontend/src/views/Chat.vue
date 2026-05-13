<template>
  <div class="chat-page">
    <div class="page-header">
      <h2>🤖 AI 智能助手</h2>
      <p>基于 DeepSeek 大模型，用对话完成一切操作</p>
    </div>

    <div class="chat-container">
      <div class="chat-messages" ref="messagesRef">
        <div v-if="messages.length === 0" class="chat-welcome">
          <div class="welcome-icon">🤖</div>
          <h3>你好！我是智能客服小马</h3>
          <p>我可以帮你：</p>
          <div class="welcome-tags">
            <span @click="sendQuick('附近有什么好吃的？')">🍜 附近有什么好吃的？</span>
            <span @click="sendQuick('有没有优惠券可以领？')">🎫 有没有优惠券可以领？</span>
            <span @click="sendQuick('帮我搜索 SPA 店铺')">💆 帮我搜索 SPA 店铺</span>
            <span @click="sendQuick('正在秒杀的商品有哪些？')">⚡ 正在秒杀的商品有哪些？</span>
          </div>
        </div>

        <div
          v-for="(msg, i) in messages"
          :key="i"
          :class="['message', msg.role]"
        >
          <div class="message-avatar">
            {{ msg.role === 'user' ? '👤' : '🤖' }}
          </div>
          <div class="message-body">
            <div class="message-content" v-html="renderMarkdown(msg.content)"></div>
            <div class="message-time">{{ msg.time }}</div>
          </div>
        </div>

        <div v-if="isStreaming" class="message assistant streaming">
          <div class="message-avatar">🤖</div>
          <div class="message-body">
            <div class="message-content" v-html="renderMarkdown(streamBuffer)"></div>
            <span class="typing-dot">●</span>
          </div>
        </div>
      </div>

      <div class="chat-input-area">
        <div class="chat-input-box">
          <input
            v-model="question"
            @keydown.enter="send"
            :disabled="isStreaming"
            placeholder="输入您的问题，按 Enter 发送..."
            ref="inputRef"
          />
          <button
            class="btn-primary send-btn"
            @click="send"
            :disabled="isStreaming || !question.trim()"
          >
            <span v-if="!isStreaming">发送</span>
            <span v-else>思考中...</span>
          </button>
        </div>
        <div class="input-hint">
          AI 可自动调用店铺搜索、优惠券查询等工具 · 流式实时响应
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { marked } from 'marked'

marked.setOptions({ breaks: true, gfm: true })

const messages = reactive([])
const question = ref('')
const isStreaming = ref(false)
const streamBuffer = ref('')
const messagesRef = ref(null)
const inputRef = ref(null)

let abortController = null

function getTime() {
  return new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

function renderMarkdown(text) {
  if (!text) return ''
  return marked.parse(text)
}

function scrollToBottom() {
  nextTick(() => {
    if (messagesRef.value) {
      messagesRef.value.scrollTop = messagesRef.value.scrollHeight
    }
  })
}

function sendQuick(txt) {
  question.value = txt
  send()
}

async function send() {
  const q = question.value.trim()
  if (!q || isStreaming.value) return

  messages.push({ role: 'user', content: q, time: getTime() })
  question.value = ''
  scrollToBottom()

  isStreaming.value = true
  streamBuffer.value = ''
  abortController = new AbortController()

  try {
    const response = await fetch(`/api/ai/chat/stream?question=${encodeURIComponent(q)}`, {
      signal: abortController.signal,
    })

    const reader = response.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split('\n')
      buffer = lines.pop() || ''
      for (const line of lines) {
        if (line.startsWith('data:')) {
          streamBuffer.value += line.slice(5).replace(/^\s/, '')
        } else if (line.trim()) {
          streamBuffer.value += line
        }
      }
      scrollToBottom()
    }

    messages.push({ role: 'assistant', content: streamBuffer.value, time: getTime() })
  } catch (err) {
    if (err.name !== 'AbortError') {
      messages.push({ role: 'assistant', content: '抱歉，发生了错误，请稍后重试。', time: getTime() })
    }
  } finally {
    isStreaming.value = false
    streamBuffer.value = ''
    abortController = null
    scrollToBottom()
    nextTick(() => inputRef.value?.focus())
  }
}

onMounted(() => {
  inputRef.value?.focus()
})

onBeforeUnmount(() => {
  if (abortController) abortController.abort()
})
</script>

<style scoped>
.chat-container {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 160px);
  background: var(--bg-card);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  overflow: hidden;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.chat-welcome {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 100%;
  text-align: center;
  padding: 40px;
}

.welcome-icon { font-size: 64px; margin-bottom: 16px; }
.chat-welcome h3 { font-size: 22px; margin-bottom: 8px; }
.chat-welcome p { color: var(--text-secondary); margin-bottom: 20px; }

.welcome-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
  max-width: 500px;
}

.welcome-tags span {
  padding: 10px 18px;
  border-radius: 24px;
  background: var(--bg-elevated);
  border: 1px solid var(--border);
  font-size: 14px;
  cursor: pointer;
  color: var(--text-secondary);
  transition: var(--transition);
}

.welcome-tags span:hover {
  border-color: var(--accent);
  color: var(--accent-light);
  transform: translateY(-2px);
}

.message {
  display: flex;
  gap: 12px;
  max-width: 85%;
}

.message.user {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.message.assistant {
  align-self: flex-start;
}

.message-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--bg-elevated);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex-shrink: 0;
}

.message.user .message-avatar {
  background: var(--accent);
  color: #fff;
}

.message-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.message-content {
  padding: 12px 18px;
  border-radius: var(--radius);
  font-size: 14px;
  line-height: 1.7;
}

.message.user .message-content {
  background: var(--gradient-1);
  color: #fff;
  border-radius: var(--radius) 4px var(--radius) var(--radius);
}

.message.assistant .message-content {
  background: var(--bg-elevated);
  border-radius: 4px var(--radius) var(--radius) var(--radius);
}

.message-content :deep(strong) { color: var(--accent-light); }
.message-content :deep(code) {
  background: var(--bg-secondary);
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 13px;
}

.message-time {
  font-size: 11px;
  color: var(--text-muted);
  padding: 0 6px;
}

.message.user .message-time { text-align: right; }

.streaming .message-content {
  position: relative;
}

.typing-dot {
  display: inline-block;
  animation: typing-blink 1s infinite;
  color: var(--accent-light);
  font-size: 18px;
  margin-left: 4px;
}

@keyframes typing-blink {
  0%, 50% { opacity: 1; }
  51%, 100% { opacity: 0; }
}

.chat-input-area {
  border-top: 1px solid var(--border);
  padding: 16px 24px;
  background: var(--bg-secondary);
}

.chat-input-box {
  display: flex;
  gap: 12px;
}

.chat-input-box input {
  flex: 1;
  padding: 14px 18px;
  border-radius: var(--radius);
  border: 1px solid var(--border);
  background: var(--bg-primary);
  color: var(--text-primary);
  font-size: 15px;
  outline: none;
  transition: var(--transition);
}

.chat-input-box input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-glow);
}

.chat-input-box input::placeholder {
  color: var(--text-muted);
}

.send-btn {
  padding: 14px 28px;
  font-size: 15px;
  white-space: nowrap;
}

.send-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  transform: none;
}

.input-hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-muted);
  text-align: center;
}

@media (max-width: 768px) {
  .message { max-width: 95%; }
  .chat-container { height: calc(100vh - 120px); }
  .chat-messages { padding: 16px; }
  .chat-input-area { padding: 12px 16px; }
}
</style>
