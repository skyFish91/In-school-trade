<template>
  <div class="page">
    <div class="head">
      <div>
        <h1 class="page-title">我的闲置</h1>
        <p class="page-desc">管理你发布的闲置，处理待确认的订单</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="$router.push('/seller/publish')">发布闲置</el-button>
    </div>

    <div class="stats">
      <div class="stat-card" :class="'tone-' + s.tone" v-for="s in statCards" :key="s.key" @click="pickStatus(s.value)">
        <div class="stat-num">{{ s.count }}</div>
        <div class="stat-label">{{ s.label }}</div>
      </div>
    </div>

    <el-tabs v-model="statusTab" @tab-change="reload">
      <el-tab-pane label="全部" name="all" />
      <el-tab-pane label="在售" name="2" />
      <el-tab-pane label="待审核" name="1" />
      <el-tab-pane label="已预定" name="3" />
      <el-tab-pane label="已售出" name="5" />
      <el-tab-pane label="已下架" name="4" />
      <el-tab-pane label="审核未通过" name="6" />
    </el-tabs>

    <div v-loading="loading">
      <div v-if="items.length" class="list">
        <div v-for="it in items" :key="it.itemId" class="row">
          <img v-if="it.coverUrl" :src="it.coverUrl" class="cover" :alt="it.title" />
          <div v-else class="cover no-img">{{ it.title?.[0] }}</div>

          <div class="row-main">
            <div class="row-title" @click="$router.push(`/item/${it.itemId}`)">{{ it.title }}</div>
            <div class="row-meta">
              <el-tag :type="statusTag(it.status)" size="small" effect="light">{{ statusText(it.status) }}</el-tag>
              <span class="muted">{{ condText(it.conditionLevel) }}</span>
              <span class="muted">浏览 {{ it.viewCount }}</span>
              <span class="muted">{{ formatTime(it.createdAt) }}</span>
            </div>
            <div v-if="it.aiAuditStatus" class="ai-line">
              <span class="ai-chip" :class="'ai-' + it.aiAuditStatus">
                AI 审核：{{ aiText(it.aiAuditStatus) }}<template v-if="it.aiRiskScore != null"> · 风险分 {{ it.aiRiskScore }}</template>
              </span>
              <span v-if="it.aiAuditReason" class="ai-reason">{{ it.aiAuditReason }}</span>
            </div>
          </div>

          <div class="row-price price">{{ Number(it.price).toFixed(2) }}</div>

          <div class="row-actions">
            <el-button size="small" @click="$router.push(`/seller/edit/${it.itemId}`)">编辑</el-button>
            <el-button
              v-if="it.status === 2"
              size="small"
              @click="changeStatus(it, 4)"
            >下架</el-button>
            <el-button
              v-if="it.status === 4 || it.status === 6"
              size="small"
              type="primary"
              @click="changeStatus(it, 2)"
            >重新上架</el-button>
            <el-button
              v-if="it.status !== 3 && it.status !== 5"
              size="small"
              type="danger"
              text
              @click="remove(it)"
            >删除</el-button>
          </div>
        </div>
      </div>
      <div v-else-if="!loading" class="empty">
        <el-empty description="还没有发布过物品">
          <el-button type="primary" @click="$router.push('/seller/publish')">发布第一件</el-button>
        </el-empty>
      </div>
    </div>

    <div v-if="total > size" class="pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const loading = ref(false)
const items = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const statusTab = ref('all')
const allCounts = ref({})

const statCards = computed(() => [
  { key: 'onSale', label: '在售', count: allCounts.value[2] || 0, value: '2', tone: 'glaze' },
  { key: 'reserved', label: '已预定', count: allCounts.value[3] || 0, value: '3', tone: 'lake' },
  { key: 'sold', label: '已售出', count: allCounts.value[5] || 0, value: '5', tone: 'ink' },
  { key: 'pending', label: '待审核', count: allCounts.value[1] || 0, value: '1', tone: 'gold' }
])

const statusMap = {
  0: '草稿', 1: '待审核', 2: '在售', 3: '已预定', 4: '已下架', 5: '已售出', 6: '审核未通过', 7: '租借中'
}
const condMap = { 1: '全新', 2: '九成新', 3: '八成新', 4: '七成新及以下' }

function statusText(s) {
  return statusMap[s] || '-'
}
function condText(c) {
  return condMap[c] || ''
}
function statusTag(s) {
  return { 1: 'warning', 2: 'success', 3: 'primary', 4: 'info', 5: 'info', 6: 'danger', 7: 'warning' }[s] || 'info'
}
function aiText(s) {
  return { 1: '通过', 2: '驳回', 3: '转人工复核' }[s] || '未审'
}
function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 10) : ''
}

async function load() {
  loading.value = true
  try {
    const res = await api.myItems({
      status: statusTab.value === 'all' ? undefined : statusTab.value,
      page: page.value,
      size
    })
    items.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

async function loadCounts() {
  const res = await api.myItems({ page: 1, size: 50 })
  const map = {}
  res.data.list.forEach((i) => {
    map[i.status] = (map[i.status] || 0) + 1
  })
  allCounts.value = map
}

function reload() {
  page.value = 1
  load()
}

function pickStatus(v) {
  statusTab.value = v
  reload()
}

async function changeStatus(it, target) {
  const label = target === 4 ? '下架' : '重新上架'
  try {
    await ElMessageBox.confirm(`确定${label}「${it.title}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await api.changeItemStatus(it.itemId, target)
  ElMessage.success(
    target === 4 ? '已下架' : '已重新提交审核，审核通过后即可在售'
  )
  load()
  loadCounts()
}

async function remove(it) {
  try {
    await ElMessageBox.confirm(`确定删除「${it.title}」吗？此操作不可恢复。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
  } catch {
    return
  }
  await api.deleteItem(it.itemId)
  ElMessage.success('已删除')
  load()
  loadCounts()
}

onMounted(() => {
  load()
  loadCounts()
})
</script>

<style scoped>
.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 18px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 20px;
}

.stat-card {
  background: #fff;
  border-radius: 12px;
  box-shadow: var(--shadow);
  padding: 16px 18px;
  cursor: pointer;
  transition: all 0.15s;
  border: 1px solid transparent;
}

.stat-card:hover {
  border-color: var(--brand);
  transform: translateY(-2px);
}

.stat-num {
  font-size: 26px;
  font-weight: 700;
  color: var(--brand);
  line-height: 1;
}

.tone-lake .stat-num {
  color: #3f6656;
}

.tone-ink .stat-num {
  color: var(--ink-green);
}

.tone-gold .stat-num {
  color: var(--gold-deep);
}

.stat-card.tone-gold {
  border-color: var(--gold-line);
}

.stat-card.tone-gold .stat-label {
  color: var(--gold);
}

.stat-label {
  font-size: 12.5px;
  color: var(--ink-3);
  margin-top: 6px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.row {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #fff;
  border-radius: 12px;
  box-shadow: var(--shadow);
  padding: 12px 16px;
}

.cover {
  width: 64px;
  height: 64px;
  border-radius: 9px;
  object-fit: cover;
  background: #edf1f0;
  flex-shrink: 0;
}

.no-img {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  color: #cfdcd3;
  font-weight: 700;
}

.row-main {
  flex: 1;
  min-width: 0;
}

.row-title {
  font-weight: 600;
  font-size: 14px;
  margin-bottom: 7px;
  cursor: pointer;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-title:hover {
  color: var(--brand);
}

.row-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
}

.ai-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 12px;
}

.ai-chip {
  flex-shrink: 0;
  padding: 1px 7px;
  border-radius: 4px;
  font-size: 11.5px;
  font-weight: 600;
  background: #f1efe8;
  color: var(--ink-2);
}

.ai-chip.ai-1 {
  background: #e2f0e8;
  color: #1d4233;
}

.ai-chip.ai-2 {
  background: #fbe6e4;
  color: #a2362c;
}

.ai-chip.ai-3 {
  background: #fbf0d8;
  color: #8a6414;
}

.ai-reason {
  color: var(--ink-3);
  line-height: 1.5;
}

.row-price {
  font-size: 17px;
  min-width: 80px;
  text-align: right;
}

.row-actions {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

@media (max-width: 800px) {
  .stats {
    grid-template-columns: repeat(2, 1fr);
  }
  .row {
    flex-wrap: wrap;
  }
}
</style>
