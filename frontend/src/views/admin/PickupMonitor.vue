<template>
  <div class="monitor">
    <div class="stats">
      <div class="stat">
        <span class="s-label">待取件总量</span>
        <b class="s-value">{{ overview.totalPending || 0 }}</b>
      </div>
      <div class="stat watch">
        <span class="s-label">超过 24h</span>
        <b class="s-value">{{ overview.watch || 0 }}</b>
      </div>
      <div class="stat urgent">
        <span class="s-label">超过 48h</span>
        <b class="s-value">{{ overview.urgent || 0 }}</b>
      </div>
      <div class="stat critical">
        <span class="s-label">超过 72h</span>
        <b class="s-value">{{ overview.critical || 0 }}</b>
      </div>
      <div class="stat">
        <span class="s-label">最长滞留</span>
        <b class="s-value">{{ overview.maxHours || 0 }}<i>h</i></b>
      </div>
    </div>

    <div class="card">
      <div class="block-head">
        <h3>各点位滞留分布</h3>
        <el-button size="small" text :icon="Refresh" @click="loadOverview">刷新</el-button>
      </div>
      <el-table :data="overview.points || []" size="small" v-loading="loadingOverview">
        <el-table-column prop="pointName" label="自提点" min-width="140" />
        <el-table-column prop="building" label="区域" width="120" />
        <el-table-column prop="pending" label="待取件" width="90" align="center" />
        <el-table-column label="滞留分级" width="240">
          <template #default="{ row }">
            <div class="level-bar">
              <span class="lb watch" :style="{ width: barW(row.watch, row) }" />
              <span class="lb urgent" :style="{ width: barW(row.urgent, row) }" />
              <span class="lb critical" :style="{ width: barW(row.critical, row) }" />
            </div>
            <div class="level-text muted">
              关注 {{ row.watch }} · 催办 {{ row.urgent }} · 严重 {{ row.critical }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="最长滞留" width="110" align="center">
          <template #default="{ row }">
            <span :class="hoursClass(row.maxHours)">{{ row.maxHours }} h</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="right">
          <template #default="{ row }">
            <el-button size="small" text type="primary" @click="filterPoint(row.pointId)">
              查看明细
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card">
      <div class="block-head">
        <h3>滞留明细</h3>
        <div class="filters">
          <el-select v-model="pointId" placeholder="全部点位" clearable size="small" style="width: 150px"
                     @change="loadPending">
            <el-option v-for="p in overview.points || []" :key="p.pointId" :label="p.pointName" :value="p.pointId" />
          </el-select>
          <el-select v-model="minLevel" placeholder="全部级别" clearable size="small" style="width: 130px"
                     @change="loadPending">
            <el-option label="> 24h 关注" :value="1" />
            <el-option label="> 48h 催办" :value="2" />
            <el-option label="> 72h 严重" :value="3" />
          </el-select>
          <el-input v-model="keyword" placeholder="订单号 / 物品 / 买家" clearable size="small" style="width: 200px"
                    @keyup.enter="loadPending" @clear="loadPending" />
        </div>
      </div>

      <el-table :data="pending" size="small" v-loading="loadingPending" empty-text="暂无滞留包裹">
        <el-table-column prop="itemTitle" label="物品" min-width="160" show-overflow-tooltip />
        <el-table-column prop="orderNo" label="订单号" width="170" />
        <el-table-column label="自提点" width="130">
          <template #default="{ row }">{{ row.pointName }}</template>
        </el-table-column>
        <el-table-column label="买卖双方" width="160">
          <template #default="{ row }">
            <span class="muted">{{ row.buyerNickname }} / {{ row.sellerNickname }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="code" label="取件码" width="90" align="center" />
        <el-table-column label="已滞留" width="110" align="center">
          <template #default="{ row }">
            <span :class="hoursClass(row.hours)">{{ row.hours }} h</span>
          </template>
        </el-table-column>
        <el-table-column label="级别" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="levelType(row.level)" effect="light">{{ row.levelText }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="right">
          <template #default="{ row }">
            <el-button size="small" text type="primary" @click="remind(row)">催取</el-button>
            <el-button size="small" text type="warning" @click="dispose(row, 'freeze')">冻结</el-button>
            <el-button size="small" text type="danger" @click="dispose(row, 'return')">清退</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const overview = ref({})
const pending = ref([])
const pointId = ref(null)
const minLevel = ref(null)
const keyword = ref('')
const loadingOverview = ref(false)
const loadingPending = ref(false)

const levelType = (l) => ({ 0: 'info', 1: 'warning', 2: 'danger', 3: 'danger' }[l] || 'info')
const hoursClass = (h) => (h >= 72 ? 'h-critical' : h >= 48 ? 'h-urgent' : h >= 24 ? 'h-watch' : '')

function barW(n, row) {
  const total = row.pending || 1
  return `${Math.min(100, (n / total) * 100)}%`
}

async function loadOverview() {
  loadingOverview.value = true
  try {
    const res = await api.pickupOverview()
    overview.value = res.data
  } finally {
    loadingOverview.value = false
  }
}

async function loadPending() {
  loadingPending.value = true
  try {
    const res = await api.pickupPending({
      pointId: pointId.value || undefined,
      minLevel: minLevel.value || undefined,
      keyword: keyword.value || undefined
    })
    pending.value = res.data || []
  } finally {
    loadingPending.value = false
  }
}

function filterPoint(id) {
  pointId.value = id
  loadPending()
}

async function remind(row) {
  await api.adminRemind(row.orderId)
  ElMessage.success('已向买家发送取件提醒')
}

async function dispose(row, action) {
  const label = action === 'freeze' ? '转异常冻结' : '退回卖家重新上架'
  const { value } = await ElMessageBox.prompt(
    `将订单 ${row.orderNo} ${label}，请填写处置说明（选填）`,
    '清退处置',
    { confirmButtonText: '确认处置', cancelButtonText: '取消', inputPlaceholder: '如：联系不上买家，已电话确认' }
  )
  await api.adminDispose(row.orderId, { action, remark: value })
  ElMessage.success('已处置')
  await Promise.all([loadOverview(), loadPending()])
}

onMounted(() => {
  loadOverview()
  loadPending()
})
</script>

<style scoped>
.monitor {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
}

.stat {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 14px;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-left: 3px solid var(--glaze);
}

.stat.watch {
  border-left-color: #c9a86a;
}

.stat.urgent {
  border-left-color: #b8865a;
}

.stat.critical {
  border-left-color: #a2564a;
}

.s-label {
  font-size: 11.5px;
  color: var(--ink-3);
  letter-spacing: 0.4px;
}

.s-value {
  font-size: 26px;
  font-weight: 700;
  color: var(--ink);
  line-height: 1.1;
}

.s-value i {
  font-size: 12px;
  font-style: normal;
  font-weight: 400;
  margin-left: 2px;
  color: var(--ink-3);
}

.card {
  padding: 18px 20px;
}

.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.block-head h3 {
  margin: 0;
  font-size: 15px;
}

.filters {
  display: flex;
  gap: 8px;
}

.level-bar {
  display: flex;
  height: 6px;
  border-radius: 3px;
  overflow: hidden;
  background: var(--porcelain-2);
}

.lb {
  height: 100%;
}

.lb.watch {
  background: #d9bd8a;
}

.lb.urgent {
  background: #b8865a;
}

.lb.critical {
  background: #a2564a;
}

.level-text {
  font-size: 10.5px;
  margin-top: 4px;
}

.h-watch {
  color: #a8802f;
  font-weight: 600;
}

.h-urgent {
  color: #b06a3a;
  font-weight: 600;
}

.h-critical {
  color: #a2564a;
  font-weight: 700;
}

@media (max-width: 1100px) {
  .stats {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
