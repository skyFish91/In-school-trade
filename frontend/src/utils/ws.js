/**
 * 聊天 WebSocket 客户端（单例）
 * - 用 JWT 握手，断线 3s 后自动重连
 * - 30s 心跳保活
 * - 订阅式：on(type, handler) 返回取消函数
 */
import { ElNotification } from 'element-plus'

let socket = null
let token = ''
let heartbeat = null
let retryTimer = null
let manualClose = false
const handlers = new Map()

function url(t) {
  const proto = location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${proto}//${location.host}/ws/chat?token=${encodeURIComponent(t)}`
}

function emit(type, data) {
  const set = handlers.get(type)
  if (set) {
    set.forEach((fn) => {
      try {
        fn(data)
      } catch (e) {
        console.error('[ws] handler error', e)
      }
    })
  }
  const all = handlers.get('*')
  if (all) all.forEach((fn) => fn({ type, data }))
}

export function connectWs(t) {
  if (!t) return
  token = t
  if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) {
    return
  }
  manualClose = false
  try {
    socket = new WebSocket(url(t))
  } catch (e) {
    scheduleRetry()
    return
  }

  socket.onopen = () => {
    if (heartbeat) clearInterval(heartbeat)
    heartbeat = setInterval(() => {
      if (socket && socket.readyState === WebSocket.OPEN) socket.send('ping')
    }, 30000)
  }

  socket.onmessage = (ev) => {
    let msg
    try {
      msg = JSON.parse(ev.data)
    } catch {
      return
    }
    if (msg.type === 'pong' || msg.type === 'ready') return
    if (msg.type === 'notify') {
      const d = msg.data || {}
      ElNotification({
        title: d.title || '新通知',
        message: d.content || '',
        position: 'bottom-right',
        duration: 4000,
        onClick: () => {
          if (d.link) location.hash = '#' + d.link
        }
      })
    }
    emit(msg.type, msg.data)
  }

  socket.onclose = () => {
    if (heartbeat) clearInterval(heartbeat)
    if (!manualClose) scheduleRetry()
  }

  socket.onerror = () => {
    if (socket) socket.close()
  }
}

function scheduleRetry() {
  if (retryTimer || manualClose) return
  retryTimer = setTimeout(() => {
    retryTimer = null
    if (token) connectWs(token)
  }, 3000)
}

export function disconnectWs() {
  manualClose = true
  if (retryTimer) {
    clearTimeout(retryTimer)
    retryTimer = null
  }
  if (heartbeat) clearInterval(heartbeat)
  if (socket) {
    socket.close()
    socket = null
  }
}

export function onWs(type, fn) {
  if (!handlers.has(type)) handlers.set(type, new Set())
  handlers.get(type).add(fn)
  return () => handlers.get(type)?.delete(fn)
}
