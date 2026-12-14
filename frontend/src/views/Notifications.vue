<template>
  <div class="page">
    <div class="head-row">
      <div>
        <h1 class="page-title">消息通知</h1>
        <p class="page-desc">聊天、议价、换物、自提与工单的动态都汇总在这里</p>
      </div>
      <div class="head-actions">
        <el-radio-group v-model="onlyUnread" size="small" @change="load">
          <el-radio-button :value="false">全部</el-radio-button>
          <el-radio-button :value="true">未读</el-radio-button>
        </el-radio-group>
        <el-button size="small" :disabled="unread === 0" @click="readAll">全部已读</el-button>
      </div>
    </div>

    <div class="card list" v-loading="loading">
      <div
        v-for="n in items"
        :key="n.notifId"
        class="row"
        :class="{ unread: n.readFlag === 0 }"
        @click="open(n)"
      >
        <div class="icon" :class="'t-' + n.type">{{ typeIcon(n.type) }}</div>
        <div class="body">
          <div class="r-top">
            <span class="r-title">{{ n.title }}</span>
            <span class="r-time">{{ fmt(n.createdAt) }}</span>
          </div>
          <div class="r-content">{{ n.content }}</div>
        </div>
        <span v-if="n.readFlag === 0" class="dot" />
      </div>

      <div v-if="!loading && items.length === 0" class="empty">
        还没有通知
      </div>
    </div>

    <div v-if="total > items.length" class="load-more">
      <el-button text @click="loadMore">加载更多</el-button>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'

const router = useRouter()
const items = ref([])
const loading = ref(false)
const onlyUnread = ref(false)
const page = ref(1)
const total = ref(0)
const unread = ref(0)

const ICONS = {
  CHAT: '聊',
  BARGAIN: '价',
  SWAP: '换',
  TICKET: '单',
  PICKUP: '取',
  ORDER: '订',
  SYSTEM: '告'
}

const typeIcon = (t) => ICONS[t] || '告'

function fmt(t) {
  if (!t) return ''
  return String(t).replace('T', ' ').slice(5, 16)
}

async function load() {
  loading.value = true
  page.value = 1
  try {
    const [res, u] = await Promise.all([
      api.notifications({ unreadOnly: onlyUnread.value, page: 1, size: 20 }),
      api.unreadNotifs()
    ])
    items.value = res.data.list || []
    total.value = res.data.total || 0
    unread.value = u.data.count || 0
  } finally {
    loading.value = false
  }
}

async function loadMore() {
  page.value += 1
  const res = await api.notifications({ unreadOnly: onlyUnread.value, page: page.value, size: 20 })
  items.value = [...items.value, ...(res.data.list || [])]
}

async function readAll() {
  await api.readNotifs(null)
  await load()
  window.dispatchEvent(new Event('ct-unread-changed'))
}

async function open(n) {
  if (n.readFlag === 0) {
    await api.readNotif(n.notifId)
    n.readFlag = 1
    unread.value = Math.max(0, unread.value - 1)
    window.dispatchEvent(new Event('ct-unread-changed'))
  }
  if (n.link) router.push(n.link)
}

onMounted(load)
</script>

<style scoped>
.head-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.list {
  padding: 8px;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(452px, 1fr));
  gap: 2px 12px;
  align-items: start;
}

@media (max-width: 1000px) {
  .list {
    grid-template-columns: minmax(0, 1fr);
  }
}

.row {
  display: flex;
  gap: 12px;
  padding: 14px;
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.15s;
  position: relative;
}

.row:hover {
  background: var(--porcelain-3);
}

.row.unread {
  background: #fbfaf4;
}

.row.unread::before {
  content: '';
  position: absolute;
  left: 0;
  top: 14px;
  bottom: 14px;
  width: 2px;
  border-radius: 2px;
  background: var(--gold);
}

.icon {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: 600;
  flex-shrink: 0;
  background: var(--glaze-soft);
  color: var(--glaze-dark);
}

.t-BARGAIN,
.t-SWAP {
  background: var(--gold-soft);
  color: var(--gold-deep);
}

.t-PICKUP {
  background: #eef3f9;
  color: #4a6b8a;
}

.t-TICKET {
  background: #fbf0ee;
  color: #a2564a;
}

.body {
  flex: 1;
  min-width: 0;
}

.r-top {
  display: flex;
  align-items: baseline;
  gap: 9px;
  flex-wrap: wrap;
}

.r-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.r-time {
  font-size: 11.5px;
  color: var(--ink-3);
}

.r-content {
  font-size: 12.5px;
  color: var(--ink-2);
  margin-top: 4px;
  line-height: 1.65;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--gold);
  position: absolute;
  right: 14px;
  bottom: 16px;
}

.load-more {
  text-align: center;
  margin-top: 12px;
}
</style>
