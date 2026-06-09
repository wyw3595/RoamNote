/**
 * 将后端返回的图片字段转为数组（兼容字符串和数组两种格式）
 */
export function getImages(note) {
  if (!note || !note.images) return []
  if (Array.isArray(note.images)) return note.images
  if (typeof note.images === 'string') return note.images.split(',').filter(Boolean)
  return []
}

/**
 * 将后端返回的话题字段转为数组
 */
export function getTopics(note) {
  if (!note || !note.topics) return []
  if (Array.isArray(note.topics)) return note.topics
  if (typeof note.topics === 'string') return note.topics.split(',').filter(Boolean)
  return []
}

/**
 * 截断文本
 */
export function truncate(text, len = 80) {
  if (!text) return ''
  const t = text.replace(/<[^>]+>/g, '').replace(/#/g, '')
  return t.length > len ? t.slice(0, len) + '…' : t
}

/**
 * 格式化相对时间
 */
export function fmtTime(t) {
  if (!t) return ''
  const diff = Date.now() - new Date(t).getTime()
  if (diff < 6e4) return '刚刚'
  if (diff < 36e5) return Math.floor(diff / 6e4) + '分钟前'
  if (diff < 864e5) return Math.floor(diff / 36e5) + '小时前'
  const d = new Date(t)
  return (d.getMonth() + 1) + '-' + d.getDate()
}

/**
 * 头像颜色
 */
const avatarColors = ['#e74c3c','#e67e22','#2ecc71','#3498db','#9b59b6','#1abc9c','#e84393','#00b894','#6c5ce7','#fd79a8']
export function avatarColor(id) {
  return avatarColors[(id || 0) % avatarColors.length]
}
