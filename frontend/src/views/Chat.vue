<template>
  <div class="chat-page">
    <!-- 左：会话列表 -->
    <aside class="sessions">
      <div class="s-head">
        <h2>消息</h2>
        <el-button text :icon="Refresh" size="small" @click="loadSessions" />
      </div>
      <el-input v-model="kw" placeholder="搜索同学或物品" clearable size="small" class="s-search">
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>

      <div class="s-list" v-loading="loadingSessions">
        <div
          v-for="s in filteredSessions"
          :key="s.sessionId"
          class="s-item"
          :class="{ on: s.sessionId === currentId }"
          @click="selectSession(s.sessionId)"
        >
          <el-avatar :size="40" :src="s.peerAvatar">{{ s.peerNickname?.[0] }}</el-avatar>
          <div class="s-body">
            <div class="s-top">
              <span class="s-name">{{ s.peerNickname }}</span>
              <span class="s-time">{{ shortTime(s.lastMsgAt) }}</span>
            </div>
            <div class="s-bottom">
              <span class="s-msg">{{ s.lastMsg || '开始聊聊吧' }}</span>
              <span v-if="s.unread > 0" class="s-badge">{{ s.unread > 99 ? '99+' : s.unread }}</span>
            </div>
          </div>
        </div>
        <div v-if="!loadingSessions && filteredSessions.length === 0" class="empty">
          还没有会话<br /><span class="muted">在物品详情页点「咨询卖家」即可开始</span>
        </div>
      </div>
    </aside>

    <!-- 右：消息区 -->
    <section class="panel">
      <template v-if="current">
        <header class="p-head">
          <div class="p-peer">
            <el-avatar :size="36" :src="current.peerAvatar">{{ current.peerNickname?.[0] }}</el-avatar>
            <div>
              <div class="p-name">
                {{ current.peerNickname }}
                <span class="p-role">{{ current.peerRole }}</span>
              </div>
              <div class="p-sub muted">信用分 {{ current.peerCredit ?? '-' }}</div>
            </div>
          </div>
          <router-link v-if="current.itemId" :to="`/item/${current.itemId}`" class="p-item">
            <span class="pi-title">{{ current.itemTitle }}</span>
            <span class="pi-price">¥{{ Number(current.itemPrice || 0).toFixed(2) }}</span>
          </router-link>
        </header>

        <div ref="scrollBox" class="msgs" v-loading="loadingMsgs" @scroll="onScroll">
          <div v-if="hasMore" class="more" @click="loadMore">查看更早的消息</div>
          <div v-for="m in messages" :key="m.msgId" class="msg" :class="{ mine: m.mine, sys: m.msgType === 5 }">
            <template v-if="m.msgType === 5">
              <div class="sys-line">{{ m.content }}</div>
            </template>
            <template v-else>
              <el-avatar v-if="!m.mine" :size="34" :src="m.senderAvatar" class="m-avatar">
                {{ m.senderName?.[0] }}
              </el-avatar>
              <div class="bubble-wrap">
                <div v-if="m.msgType === 4" class="bubble card-bubble">
                  <div class="cb-title">订单卡片</div>
                  <div class="cb-body">{{ m.content }}</div>
                </div>
                <div v-else-if="m.msgType === 3" class="bubble bargain" :class="'st-' + bargainOf(m).status">
                  <div class="bg-head">
                    <span class="bg-label">议价</span>
                    <span class="bg-status">{{ bargainStatusText(bargainOf(m).status) }}</span>
                  </div>
                  <div class="bg-price">
                    <span class="cur">¥</span>{{ Number(bargainOf(m).price || 0).toFixed(2) }}
                  </div>
                  <div class="bg-meta muted">
                    {{ bargainOf(m).proposerId === myId ? '我发起' : '对方发起' }} · 物品原价 ¥{{
                      Number(current.itemPrice || 0).toFixed(2)
                    }}
                  </div>
                  <div
                    v-if="!m.mine && bargainOf(m).status === 0"
                    class="bg-actions"
                  >
                    <el-button size="small" type="primary" @click="respond(m, 'accept')">接受</el-button>
                    <el-button size="small" @click="respond(m, 'reject')">拒绝</el-button>
                    <el-button size="small" text @click="openCounter(m)">还价</el-button>
                  </div>
                  <div
                    v-if="m.mine && bargainOf(m).status === 1 && !current.iAmBuyer === false"
                    class="bg-actions"
                  >
                    <el-button size="small" type="primary" @click="orderByBargain(bargainOf(m))">
                      按此价下单
                    </el-button>
                  </div>
                </div>
                <div v-else-if="m.msgType === 2" class="bubble img-bubble">
                  <el-image
                    :src="m.content"
                    :preview-src-list="[m.content]"
                    fit="cover"
                    preview-teleported
                    style="width: 180px; height: 180px; border-radius: 8px"
                  />
                </div>
                <div v-else class="bubble">{{ m.content }}</div>
                <div class="m-time">{{ shortTime(m.sentAt) }}</div>
              </div>
            </template>
          </div>
        </div>

        <footer class="composer">
          <div class="tools">
            <el-upload
              :show-file-list="false"
              :before-upload="onPickImage"
              accept="image/*"
              class="tool-btn"
            >
              <el-button text :icon="Picture" :loading="uploading">图片</el-button>
            </el-upload>
            <el-button
              v-if="current.itemStatus === 2 || current.itemStatus === 3"
              text
              :icon="PriceTag"
              @click="quoteVisible = true"
            >
              报价
            </el-button>
            <span class="tip muted">按 Enter 发送，Shift + Enter 换行</span>
          </div>
          <el-input
            v-model="draft"
            type="textarea"
            :rows="2"
            resize="none"
            maxlength="500"
            placeholder="问点什么吧，比如「还在吗？能便宜点吗？」"
            @keydown.enter.exact.prevent="sendText"
          />
          <div class="send-row">
            <el-button type="primary" :loading="sending" :disabled="!draft.trim()" @click="sendText">
              发送
            </el-button>
          </div>
        </footer>
      </template>
      <div v-else class="panel-empty">
        <div class="pe-mark">闲</div>
        <p>选择一个会话开始聊天</p>
      </div>
    </section>

    <!-- 报价弹窗 -->
    <el-dialog v-model="quoteVisible" title="发起议价" width="380px">
      <div class="q-item muted">{{ current?.itemTitle }} · 原价 ¥{{ Number(current?.itemPrice || 0).toFixed(2) }}</div>
      <el-input-number v-model="quotePrice" :min="0.01" :precision="2" :step="5" style="width: 100%" />
      <p class="q-tip muted">报价 24 小时内有效；对方接受后可按此价直接下单。</p>
      <template #footer>
        <el-button @click="quoteVisible = false">取消</el-button>
        <el-button type="primary" @click="submitQuote">发送报价</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="counterVisible" title="还价" width="380px">
      <el-input-number v-model="counterPrice" :min="0.01" :precision="2" :step="5" style="width: 100%" />
      <template #footer>
        <el-button @click="counterVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCounter">发出还价</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search, Picture, PriceTag, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'
import { useUserStore } from '../stores/user'
import { onWs } from '../utils/ws'
import { uploadImage } from '../utils/img'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const myId = computed(() => userStore.user?.userId)

const sessions = ref([])
const current = ref(null)
const messages = ref([])
const currentId = ref(null)
const kw = ref('')
const draft = ref('')
const loadingSessions = ref(false)
const loadingMsgs = ref(false)
const sending = ref(false)
const uploading = ref(false)
const hasMore = ref(false)
const scrollBox = ref(null)
const quoteVisible = ref(false)
const quotePrice = ref(0)
const counterVisible = ref(false)
const counterPrice = ref(0)
const counterTarget = ref(null)
let offWs = null

const filteredSessions = computed(() => {
  const k = kw.value.trim()
  if (!k) return sessions.value
  return sessions.value.filter(
    (s) => (s.peerNickname || '').includes(k) || (s.itemTitle || '').includes(k)
  )
})

function shortTime(t) {
  if (!t) return ''
  const s = String(t).replace('T', ' ')
  const today = new Date().toISOString().slice(0, 10)
  if (s.slice(0, 10) === today) return s.slice(11, 16)
  return s.slice(5, 16)
}

function bargainOf(m) {
  try {
    return JSON.parse(m.content)
  } catch {
    return { price: 0, status: 0, proposerId: 0 }
  }
}

const bargainStatusText = (s) => ({ 0: '待回应', 1: '已接受', 2: '已拒绝', 3: '已失效' }[s] || '')

async function loadSessions() {
  loadingSessions.value = true
  try {
    const res = await api.chatSessions()
    sessions.value = res.data || []
    if (!currentId.value && sessions.value.length) {
      selectSession(sessions.value[0].sessionId)
    }
  } finally {
    loadingSessions.value = false
  }
}

async function selectSession(id) {
  if (!id) return
  currentId.value = Number(id)
  if (String(route.params.id || '') !== String(id)) {
    router.replace(`/chat/${id}`)
  }
  current.value = null
  messages.value = []
  loadingMsgs.value = true
  try {
    const [detail, list] = await Promise.all([
      api.chatSession(id),
      api.chatMessages(id, { size: 40 })
    ])
    current.value = detail.data
    messages.value = list.data.list || []
    hasMore.value = messages.value.length >= 40
    await api.readChat(id)
    const s = sessions.value.find((x) => x.sessionId === Number(id))
    if (s) s.unread = 0
    await scrollBottom()
  } finally {
    loadingMsgs.value = false
  }
}

async function loadMore() {
  if (!messages.value.length) return
  const before = messages.value[0].msgId
  const res = await api.chatMessages(currentId.value, { before, size: 40 })
  const rows = res.data.list || []
  messages.value = [...rows, ...messages.value]
  hasMore.value = rows.length >= 40
}

async function scrollBottom() {
  await nextTick()
  if (scrollBox.value) scrollBox.value.scrollTop = scrollBox.value.scrollHeight
}

async function onScroll() {
  if (!scrollBox.value) return
  if (scrollBox.value.scrollTop < 30 && hasMore.value) {
    const h = scrollBox.value.scrollHeight
    await loadMore()
    await nextTick()
    scrollBox.value.scrollTop = scrollBox.value.scrollHeight - h
  }
}

async function sendText() {
  const text = draft.value.trim()
  if (!text || !currentId.value) return
  sending.value = true
  try {
    const res = await api.sendMessage(currentId.value, { msgType: 1, content: text })
    appendMsg(res.data)
    draft.value = ''
    await scrollBottom()
  } finally {
    sending.value = false
  }
}

async function onPickImage(file) {
  uploading.value = true
  try {
    const url = await uploadImage(api, file)
    const res = await api.sendMessage(currentId.value, { msgType: 2, content: url })
    appendMsg(res.data)
    await scrollBottom()
  } finally {
    uploading.value = false
  }
  return false
}

function appendMsg(m) {
  if (!m) return
  if (messages.value.some((x) => x.msgId === m.msgId)) return
  // 服务端推送的 mine 是按发送者视角计算的，接收方须按「是否自己发出」重新判定
  messages.value.push({ ...m, mine: Number(m.senderId) === Number(myId.value) })
  const s = sessions.value.find((x) => x.sessionId === Number(m.sessionId))
  if (s) {
    s.lastMsg = m.msgType === 2 ? '[图片]' : m.msgType === 3 ? '[议价]' : m.content
    s.lastMsgAt = m.sentAt
  }
}

async function submitQuote() {
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法参与议价')
    return
  }
  if (!quotePrice.value || quotePrice.value <= 0) {
    ElMessage.warning('请输入报价金额')
    return
  }
  await api.quoteBargain(currentId.value, quotePrice.value)
  quoteVisible.value = false
  await loadMsgsOnly()
}

async function respond(m, action) {
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法参与议价')
    return
  }
  const b = bargainOf(m)
  if (action === 'reject') {
    await ElMessageBox.confirm('确认拒绝这个报价？', '提示', { type: 'warning' })
  }
  await api.respondBargain(b.bargainId, { action })
  ElMessage.success(action === 'accept' ? '已接受报价' : '已拒绝报价')
  await loadMsgsOnly()
}

function openCounter(m) {
  counterTarget.value = bargainOf(m)
  counterPrice.value = counterTarget.value.price
  counterVisible.value = true
}

async function submitCounter() {
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法参与议价')
    return
  }
  await api.respondBargain(counterTarget.value.bargainId, {
    action: 'counter',
    price: counterPrice.value
  })
  counterVisible.value = false
  ElMessage.success('已发出还价')
  await loadMsgsOnly()
}

async function orderByBargain(b) {
  try {
    const res = await api.createOrder({
      itemId: current.value.itemId,
      bargainId: b.bargainId,
      remark: '按议价成交'
    })
    ElMessage.success('已按议价生成订单')
    router.push(`/order/${res.data.orderId}`)
  } catch (e) {
    if (String(e.message || '').includes('实名')) {
      ElMessageBox.confirm('下单前需完成实名认证，是否前往？', '需要实名认证')
        .then(() => router.push('/profile'))
        .catch(() => {})
    }
  }
}

async function loadMsgsOnly() {
  const res = await api.chatMessages(currentId.value, { size: 40 })
  messages.value = res.data.list || []
  await scrollBottom()
}

watch(
  () => route.params.id,
  (id) => {
    if (id && Number(id) !== currentId.value) selectSession(id)
  }
)

onMounted(async () => {
  attachWs()
  await loadSessions()
  if (route.params.id) {
    await selectSession(route.params.id)
  }
})

function attachWs() {
  offWs = onWs('message', async (raw) => {
    if (!raw) return
    // 推送体是发送者视角，统一改成当前用户视角再分支处理
    const m = { ...raw, mine: Number(raw.senderId) === Number(myId.value) }
    if (Number(m.sessionId) === currentId.value) {
      appendMsg(m)
      if (!m.mine) {
        await api.readChat(currentId.value)
      }
      if (scrollBox.value) {
        const nearBottom =
          scrollBox.value.scrollHeight - scrollBox.value.scrollTop - scrollBox.value.clientHeight < 160
        if (nearBottom) await scrollBottom()
      }
    } else {
      const s = sessions.value.find((x) => x.sessionId === Number(m.sessionId))
      if (s) {
        s.unread = (s.unread || 0) + (m.mine ? 0 : 1)
        s.lastMsg = m.msgType === 2 ? '[图片]' : m.msgType === 3 ? '[议价]' : m.content
        s.lastMsgAt = m.sentAt
      } else {
        await loadSessions()
      }
    }
  })
}

onUnmounted(() => {
  if (offWs) offWs()
})
</script>

<style scoped>
.chat-page {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 18px;
  height: calc(100vh - 168px);
  min-height: 520px;
}

.sessions {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.s-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 16px 8px;
}

.s-head h2 {
  margin: 0;
  font-size: 17px;
  letter-spacing: -0.2px;
}

.s-search {
  padding: 0 16px 10px;
}

.s-list {
  flex: 1;
  overflow-y: auto;
  padding: 4px 8px 12px;
}

.s-item {
  display: flex;
  gap: 10px;
  padding: 10px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.15s;
}

.s-item:hover {
  background: var(--porcelain-3);
}

.s-item.on {
  background: var(--glaze-soft);
}

.s-body {
  flex: 1;
  min-width: 0;
}

.s-top,
.s-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.s-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.s-time {
  font-size: 11px;
  color: var(--ink-3);
  flex-shrink: 0;
}

.s-msg {
  font-size: 12px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.s-bottom {
  margin-top: 3px;
}

.s-badge {
  background: var(--gold);
  color: #fff;
  font-size: 10px;
  min-width: 16px;
  height: 16px;
  line-height: 16px;
  text-align: center;
  border-radius: 8px;
  padding: 0 5px;
  flex-shrink: 0;
}

.panel {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.p-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 18px;
  border-bottom: 1px solid var(--line);
}

.p-peer {
  display: flex;
  align-items: center;
  gap: 10px;
}

.p-name {
  font-size: 14.5px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 8px;
}

.p-role {
  font-size: 10.5px;
  color: var(--glaze-dark);
  background: var(--glaze-soft);
  padding: 1px 7px;
  border-radius: 8px;
  font-weight: 400;
}

.p-sub {
  font-size: 11.5px;
  margin-top: 2px;
}

.p-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
  text-decoration: none;
  max-width: 46%;
  transition: border-color 0.15s;
}

.p-item:hover {
  border-color: var(--brand);
}

.pi-title {
  font-size: 12.5px;
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pi-price {
  font-size: 13px;
  font-weight: 700;
  color: var(--gold-deep);
  flex-shrink: 0;
}

.msgs {
  flex: 1;
  overflow-y: auto;
  padding: 18px;
  background: #fafcfb;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.more {
  text-align: center;
  font-size: 12px;
  color: var(--ink-3);
  cursor: pointer;
  padding: 4px 0 8px;
}

.msg {
  display: flex;
  gap: 8px;
  align-items: flex-start;
}

.msg.mine {
  flex-direction: row-reverse;
}

.msg.sys {
  justify-content: center;
}

.sys-line {
  font-size: 11.5px;
  color: var(--ink-3);
  background: var(--porcelain);
  padding: 4px 12px;
  border-radius: 10px;
  max-width: 80%;
  text-align: center;
}

.bubble-wrap {
  max-width: 62%;
  display: flex;
  flex-direction: column;
}

.msg.mine .bubble-wrap {
  align-items: flex-end;
}

.bubble {
  background: #fff;
  border: 1px solid var(--line);
  padding: 9px 13px;
  border-radius: 12px 12px 12px 4px;
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--ink);
  word-break: break-word;
  white-space: pre-wrap;
}

.msg.mine .bubble {
  background: var(--glaze);
  border-color: var(--glaze);
  color: #fff;
  border-radius: 12px 12px 4px 12px;
}

.img-bubble {
  padding: 0 !important;
  background: transparent !important;
  border: none !important;
  overflow: hidden;
  line-height: 0;
}

.m-time {
  font-size: 10.5px;
  color: var(--ink-3);
  margin-top: 3px;
}

.bargain {
  min-width: 200px;
  background: linear-gradient(150deg, #fbf7ec, #fffdf8) !important;
  border: 1px solid var(--gold-line) !important;
  color: var(--ink) !important;
}

.msg.mine .bargain {
  color: var(--ink) !important;
}

.bg-head {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  letter-spacing: 0.5px;
}

.bg-label {
  color: var(--gold-deep);
  font-weight: 600;
}

.bg-status {
  color: var(--ink-3);
}

.bg-price {
  font-size: 24px;
  font-weight: 700;
  color: var(--gold-deep);
  margin: 4px 0 2px;
  line-height: 1.2;
}

.bg-price .cur {
  font-size: 14px;
  margin-right: 1px;
}

.bg-meta {
  font-size: 11px;
}

.bg-actions {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}

.card-bubble {
  min-width: 180px;
}

.cb-title {
  font-size: 11px;
  color: var(--ink-3);
  letter-spacing: 0.5px;
}

.cb-body {
  font-size: 13px;
  margin-top: 3px;
}

.composer {
  border-top: 1px solid var(--line);
  padding: 10px 16px 14px;
}

.tools {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}

.tool-btn {
  display: inline-flex;
}

.tip {
  font-size: 11px;
  margin-left: auto;
}

.send-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}

.panel-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--ink-3);
  gap: 10px;
}

.pe-mark {
  width: 64px;
  height: 64px;
  border-radius: 20px;
  background: var(--glaze-soft);
  color: var(--glaze);
  font-size: 28px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.q-item {
  font-size: 13px;
  margin-bottom: 12px;
}

.q-tip {
  font-size: 11.5px;
  margin: 10px 0 0;
}

@media (max-width: 900px) {
  .chat-page {
    grid-template-columns: 1fr;
    height: auto;
  }
  .sessions {
    max-height: 260px;
  }
  .msgs {
    min-height: 380px;
  }
}
</style>
