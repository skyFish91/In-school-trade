<template>
  <div>
    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-num">{{ stats.total ?? 0 }}</div>
        <div class="stat-label">累计审核</div>
      </div>
      <div class="stat-card">
        <div class="stat-num">{{ stats.autoPassRate ?? 0 }}%</div>
        <div class="stat-label">自动通过率</div>
      </div>
      <div class="stat-card">
        <div class="stat-num danger">{{ stats.rejected ?? 0 }}</div>
        <div class="stat-label">AI 拦截</div>
      </div>
      <div class="stat-card">
        <div class="stat-num warn">{{ stats.review ?? 0 }}</div>
        <div class="stat-label">转人工复核</div>
      </div>
      <div class="stat-card">
        <div class="stat-num">{{ stats.avgCostMs ?? 0 }}<small> ms</small></div>
        <div class="stat-label">平均耗时</div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-radio-group v-model="bizType" @change="reload">
          <el-radio-button value="">全部业务</el-radio-button>
          <el-radio-button value="ITEM">物品合规</el-radio-button>
          <el-radio-button value="REALNAME">实名审核</el-radio-button>
        </el-radio-group>
        <el-radio-group v-model="result" @change="reload">
          <el-radio-button value="">全部结论</el-radio-button>
          <el-radio-button :value="1">通过</el-radio-button>
          <el-radio-button :value="2">驳回</el-radio-button>
          <el-radio-button :value="3">转人工</el-radio-button>
        </el-radio-group>
      </div>
      <el-button text :icon="Refresh" @click="refresh">刷新</el-button>
    </div>

    <el-table :data="list" v-loading="loading" stripe>
      <el-table-column label="审核时间" width="150">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="业务" width="100">
        <template #default="{ row }">
          <el-tag :type="row.bizType === 'ITEM' ? 'primary' : 'info'" size="small" effect="light">
            {{ row.bizType === 'ITEM' ? '物品合规' : '实名审核' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="对象" width="160">
        <template #default="{ row }">
          <div class="cell-obj">
            <span class="obj-name">{{ row.nickname || '-' }}</span>
            <span class="obj-sub muted">{{ row.bizType === 'ITEM' ? '物品' : '认证' }} #{{ row.bizId ?? '-' }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="结论" width="110">
        <template #default="{ row }">
          <el-tag :type="resultTag(row.result)" size="small" effect="light">{{ resultText(row.result) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险分" width="90">
        <template #default="{ row }">
          <span :class="['score', levelClass(row.riskLevel)]">{{ row.riskScore }}</span>
        </template>
      </el-table-column>
      <el-table-column label="审核引擎" width="150">
        <template #default="{ row }">
          <span class="engine">{{ row.engine }}</span>
        </template>
      </el-table-column>
      <el-table-column label="耗时" width="80">
        <template #default="{ row }">{{ row.costMs }} ms</template>
      </el-table-column>
      <el-table-column label="结论摘要" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">{{ row.summary }}</template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button size="small" text @click="openDetail(row)">详情</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无审核记录" :image-size="72" />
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

    <el-dialog v-model="dialog" title="AI 审核详情" width="620px">
      <template v-if="current">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="业务类型">
            {{ current.bizType === 'ITEM' ? '物品合规审核' : '实名审核' }}
          </el-descriptions-item>
          <el-descriptions-item label="业务编号">#{{ current.bizId ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="被审核用户">{{ current.nickname || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审核时间">{{ formatTime(current.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="结论">
            <el-tag :type="resultTag(current.result)" size="small" effect="light">{{ resultText(current.result) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="风险分 / 等级">{{ current.riskScore }} / {{ current.riskLevel }}</el-descriptions-item>
          <el-descriptions-item label="审核引擎">{{ current.engine }}</el-descriptions-item>
          <el-descriptions-item label="耗时">{{ current.costMs }} ms</el-descriptions-item>
          <el-descriptions-item label="内容快照" :span="2">{{ current.snapshot || '-' }}</el-descriptions-item>
          <el-descriptions-item label="结论摘要" :span="2">{{ current.summary }}</el-descriptions-item>
        </el-descriptions>

        <div class="hit-title">命中规则（{{ (current.hits || []).length }}）</div>
        <el-table v-if="(current.hits || []).length" :data="current.hits" size="small" border>
          <el-table-column label="规则" width="80" prop="code" />
          <el-table-column label="风险项" width="170" prop="name" />
          <el-table-column label="等级" width="80">
            <template #default="{ row }">
              <el-tag :type="levelTag(row.level)" size="small" effect="plain">{{ row.level }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="判定依据" prop="detail" min-width="200" />
        </el-table>
        <p v-else class="muted no-hit">未命中任何风险规则</p>

        <div v-if="canReview(current)" class="manual-review">
          <div class="review-tip">该实名认证由 AI 转人工复核，请核对证件后处理：</div>
          <div class="review-actions">
            <el-button type="success" size="small" :loading="reviewing" @click="doReview(current, 1)">人工通过</el-button>
            <el-button type="danger" size="small" plain :loading="reviewing" @click="doReview(current, 2)">驳回</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { api } from '../../api'

const route = useRoute()

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const bizType = ref('')
const result = ref('')
const stats = ref({})
const dialog = ref(false)
const current = ref(null)
const reviewing = ref(false)

// 实名审核且 AI 转人工的记录，才允许人工复核
function canReview(row) {
  return !!row && row.bizType === 'REALNAME' && row.result === 3
}

async function doReview(row, status) {
  let reason = ''
  if (status === 2) {
    try {
      const { value } = await ElMessageBox.prompt('请填写驳回原因', '驳回实名认证', {
        inputType: 'textarea', inputPlaceholder: '例如：证件照片模糊，姓名与学号不符',
        confirmButtonText: '确认驳回', cancelButtonText: '取消'
      })
      reason = value || ''
    } catch { return }
  }
  reviewing.value = true
  try {
    await api.auditAuth(row.bizId, { status, reason })
    ElMessage.success(status === 1 ? '已人工通过实名认证' : '已驳回实名认证')
    dialog.value = false
    refresh()
  } finally {
    reviewing.value = false
  }
}

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 19) : '-'
}
function resultText(s) {
  return { 1: '通过', 2: '驳回', 3: '转人工' }[s] || '-'
}
function resultTag(s) {
  return { 1: 'success', 2: 'danger', 3: 'warning' }[s] || 'info'
}
function levelTag(l) {
  return { HIGH: 'danger', MID: 'warning', LOW: 'info' }[l] || 'info'
}
function levelClass(l) {
  return { HIGH: 'hi', MID: 'mid', LOW: 'lo' }[l] || ''
}
function openDetail(row) {
  current.value = row
  dialog.value = true
}

async function load() {
  loading.value = true
  try {
    const res = await api.adminAiAudits({
      bizType: bizType.value || undefined,
      result: result.value === '' ? undefined : result.value,
      page: page.value,
      size
    })
    list.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const res = await api.adminAiAuditStats()
  stats.value = res.data || {}
}

function reload() {
  page.value = 1
  load()
}

function refresh() {
  loadStats()
  load()
}

onMounted(() => {
  // 看板「待审核实名」入口带 result=3，直接筛出转人工记录
  if (route.query.result !== undefined) {
    result.value = Number(route.query.result)
  }
  refresh()
})
</script>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 14px 16px;
}

.stat-num {
  font-size: 22px;
  font-weight: 700;
  color: var(--ink);
}

.stat-num small {
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-3);
}

.stat-num.danger {
  color: #a2362c;
}

.stat-num.warn {
  color: #8a6414;
}

.stat-label {
  font-size: 12px;
  color: var(--ink-3);
  margin-top: 4px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.filters {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.cell-obj {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.obj-name {
  font-size: 13px;
  font-weight: 600;
}

.obj-sub {
  font-size: 11.5px;
}

.score {
  font-weight: 700;
  font-size: 13.5px;
}

.score.hi {
  color: #a2362c;
}

.score.mid {
  color: #8a6414;
}

.score.lo {
  color: var(--ink-2);
}

.engine {
  font-size: 12px;
  color: var(--ink-2);
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.hit-title {
  margin: 18px 0 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.no-hit {
  font-size: 12.5px;
  margin: 4px 0 0;
}

.manual-review {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed var(--line);
}

.review-tip {
  font-size: 12.5px;
  color: var(--ink-2);
  margin-bottom: 10px;
}

.review-actions {
  display: flex;
  gap: 10px;
}

@media (max-width: 1100px) {
  .stat-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
</style>
