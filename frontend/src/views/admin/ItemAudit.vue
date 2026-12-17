<template>
  <div>
    <div class="toolbar">
      <el-radio-group v-model="status" @change="reload">
        <el-radio-button :value="1">待审核</el-radio-button>
        <el-radio-button :value="2">已通过</el-radio-button>
        <el-radio-button :value="6">已驳回</el-radio-button>
        <el-radio-button :value="undefined">全部</el-radio-button>
      </el-radio-group>
      <el-input
        v-model="keyword"
        placeholder="搜索标题"
        clearable
        style="width: 220px"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #append><el-button :icon="Search" @click="reload" /></template>
      </el-input>
    </div>

    <el-table :data="list" v-loading="loading" stripe style="width: 100%">
      <el-table-column label="物品" min-width="280">
        <template #default="{ row }">
          <div class="cell-item">
            <img v-if="row.coverUrl" :src="row.coverUrl" class="thumb" alt="" />
            <div v-else class="thumb no-img">{{ row.title?.[0] }}</div>
            <div>
              <div class="t-title">{{ row.title }}</div>
              <div class="t-sub muted">{{ row.categoryName }} · {{ row.description?.slice(0, 26) || '无描述' }}</div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="卖家" width="120" prop="sellerNickname" />
      <el-table-column label="价格" width="100">
        <template #default="{ row }">
          <span class="price">{{ Number(row.price).toFixed(2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)" size="small" effect="light">
            {{ statusText(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="AI 初筛" width="140">
        <template #default="{ row }">
          <template v-if="row.aiAuditStatus">
            <el-tag :type="aiTag(row.aiAuditStatus)" size="small" effect="plain">{{ aiText(row.aiAuditStatus) }}</el-tag>
            <span class="ai-score muted">{{ row.aiRiskScore ?? 0 }} 分</span>
          </template>
          <span v-else class="muted">未审</span>
        </template>
      </el-table-column>
      <el-table-column label="提交时间" width="150">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button size="small" text @click="view(row)">查看</el-button>
          <template v-if="row.status === 1">
            <el-button size="small" type="success" @click="doAudit(row, 2)">通过</el-button>
            <el-button size="small" type="danger" plain @click="doAudit(row, 6)">驳回</el-button>
          </template>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :description="status === 1 ? '没有待审核的物品' : '暂无数据'" :image-size="72" />
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        background
        @current-change="load"
      />
    </div>

    <!-- 详情 -->
    <el-drawer v-model="drawer" title="物品详情" size="440px">
      <div v-if="current" class="dw">
        <img v-if="current.coverUrl" :src="current.coverUrl" class="dw-img" alt="" />
        <h3 class="dw-title">{{ current.title }}</h3>
        <div class="dw-price price">{{ Number(current.price).toFixed(2) }}</div>
        <el-descriptions :column="1" border size="small" class="dw-desc">
          <el-descriptions-item label="卖家">{{ current.sellerNickname }}</el-descriptions-item>
          <el-descriptions-item label="信用分">{{ current.sellerCredit }}</el-descriptions-item>
          <el-descriptions-item label="分类">{{ current.categoryName }}</el-descriptions-item>
          <el-descriptions-item label="成色">{{ condText(current.conditionLevel) }}</el-descriptions-item>
          <el-descriptions-item label="标签">{{ (current.tags || []).join('、') || '无' }}</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ formatTime(current.createdAt) }}</el-descriptions-item>
        </el-descriptions>
        <div class="dw-block">
          <div class="dw-label">物品描述</div>
          <p class="dw-text">{{ current.description || '无' }}</p>
        </div>
        <div v-if="current.aiAuditStatus" class="dw-block">
          <div class="dw-label">AI 合规审核（风险分 {{ current.aiRiskScore ?? 0 }}）</div>
          <p class="dw-text">
            <b>{{ aiText(current.aiAuditStatus) }}</b><br />
            {{ current.aiAuditReason || '-' }}
          </p>
        </div>
        <div v-if="current.status === 1" class="dw-actions">
          <el-button type="success" @click="doAudit(current, 2)">审核通过</el-button>
          <el-button type="danger" plain @click="doAudit(current, 6)">驳回</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const status = ref(1)
const keyword = ref('')
const drawer = ref(false)
const current = ref(null)

const statusMap = { 1: '待审核', 2: '在售', 3: '已预定', 4: '已下架', 5: '已售出', 6: '已驳回' }
const condMap = { 1: '全新', 2: '九成新', 3: '八成新', 4: '七成新及以下' }

function statusText(s) {
  return statusMap[s] || '-'
}
function statusTag(s) {
  return { 1: 'warning', 2: 'success', 3: 'primary', 4: 'info', 6: 'danger' }[s] || 'info'
}
function condText(c) {
  return condMap[c] || '-'
}
function aiText(s) {
  return { 1: 'AI 通过', 2: 'AI 驳回', 3: '转人工复核' }[s] || '未审'
}
function aiTag(s) {
  return { 1: 'success', 2: 'danger', 3: 'warning' }[s] || 'info'
}
function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  loading.value = true
  try {
    const res = await api.adminItems({
      status: status.value,
      keyword: keyword.value || undefined,
      page: page.value,
      size
    })
    list.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

function view(row) {
  current.value = row
  drawer.value = true
}

async function doAudit(row, target) {
  let reason = ''
  if (target === 6) {
    const { value } = await ElMessageBox.prompt('请填写驳回原因，会展示给卖家', '驳回物品', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputPlaceholder: '例如：图片不清晰 / 描述与实际不符 / 疑似违禁品',
      inputValidator: (v) => (v && v.trim() ? true : '请填写驳回原因')
    }).catch(() => ({ value: null }))
    if (value === null) return
    reason = value
  } else {
    try {
      await ElMessageBox.confirm(`确认通过「${row.title}」的审核？通过后立即上架。`, '审核通过', {
        type: 'success'
      })
    } catch {
      return
    }
  }
  await api.auditItem(row.itemId, { status: target, reason })
  ElMessage.success(target === 2 ? '已通过并上架' : '已驳回')
  drawer.value = false
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.cell-item {
  display: flex;
  align-items: center;
  gap: 10px;
}

.thumb {
  width: 46px;
  height: 46px;
  border-radius: 8px;
  object-fit: cover;
  background: #edf1f0;
  flex-shrink: 0;
}

.no-img {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  color: #cfdcd3;
  font-weight: 700;
}

.t-title {
  font-size: 13.5px;
  font-weight: 600;
}

.t-sub {
  font-size: 12px;
  margin-top: 3px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.dw-img {
  width: 100%;
  aspect-ratio: 4 / 3;
  object-fit: cover;
  border-radius: 10px;
  margin-bottom: 14px;
}

.dw-title {
  font-size: 16px;
  margin: 0 0 6px;
}

.dw-price {
  font-size: 20px;
  margin-bottom: 14px;
}

.dw-desc {
  margin-bottom: 14px;
}

.dw-label {
  font-size: 12px;
  color: var(--ink-3);
  margin-bottom: 5px;
}

.dw-text {
  font-size: 13px;
  line-height: 1.8;
  color: var(--ink-2);
  margin: 0;
}

.dw-block {
  margin-bottom: 18px;
}

.dw-actions {
  display: flex;
  gap: 10px;
}

.ai-score {
  margin-left: 6px;
  font-size: 12px;
}
</style>
