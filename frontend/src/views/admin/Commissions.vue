<template>
  <div v-loading="loading">
    <!-- 抽成概览 -->
    <div class="cards">
      <div class="stat feature">
        <div class="stat-body">
          <div class="stat-label">累计平台服务费收入</div>
          <div class="stat-value">¥ {{ money(summary.commissionTotal) }}</div>
          <div class="stat-sub muted">按成交额 {{ ratePct }}% 结算，仅计入已完成订单</div>
        </div>
      </div>
      <div class="stat">
        <div class="stat-body">
          <div class="stat-label">今日抽成</div>
          <div class="stat-value">¥ {{ money(summary.todayCommission) }}</div>
          <div class="stat-sub muted">今日完成订单产生</div>
        </div>
      </div>
      <div class="stat">
        <div class="stat-body">
          <div class="stat-label">累计成交额</div>
          <div class="stat-value">¥ {{ money(summary.gmv) }}</div>
          <div class="stat-sub muted">已完成订单成交金额合计</div>
        </div>
      </div>
      <div class="stat">
        <div class="stat-body">
          <div class="stat-label">卖家实收合计</div>
          <div class="stat-value">¥ {{ money(summary.sellerIncomeTotal) }}</div>
          <div class="stat-sub muted">成交额扣除服务费后</div>
        </div>
      </div>
      <div class="stat">
        <div class="stat-body">
          <div class="stat-label">已结算订单</div>
          <div class="stat-value">{{ summary.settledOrders || 0 }}<span class="unit">笔</span></div>
          <div class="stat-sub muted">当前费率 {{ ratePct }}%</div>
        </div>
      </div>
    </div>

    <!-- 抽成明细 -->
    <div class="panel">
      <div class="panel-head">
        <div>
          <h2>抽成明细</h2>
          <span class="muted sub">每笔已完成订单的服务费与卖家实收</span>
        </div>
        <div class="search">
          <el-input
            v-model="keyword"
            placeholder="订单号 / 物品名称"
            clearable
            style="width: 220px"
            @keyup.enter="reload"
            @clear="reload"
          />
          <el-button type="primary" @click="reload">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </div>
      </div>

      <el-table :data="list" stripe>
        <el-table-column label="订单号" width="180">
          <template #default="{ row }"><span class="mono">{{ row.orderNo }}</span></template>
        </el-table-column>
        <el-table-column label="物品" prop="itemTitle" min-width="180" show-overflow-tooltip />
        <el-table-column label="卖家" prop="sellerNickname" width="100" />
        <el-table-column label="买家" prop="buyerNickname" width="100" />
        <el-table-column label="成交金额" width="110" align="right">
          <template #default="{ row }">
            <span class="price">{{ money(row.amount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="平台服务费" width="110" align="right">
          <template #default="{ row }">
            <span class="fee">¥ {{ money(row.commissionAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="卖家实收" width="110" align="right">
          <template #default="{ row }">{{ money(row.sellerIncome) }}</template>
        </el-table-column>
        <el-table-column label="成交时间" width="160">
          <template #default="{ row }">{{ formatTime(row.finishedAt) }}</template>
        </el-table-column>
        <template #empty>
          <div class="empty muted">还没有已成交订单，暂无抽成记录</div>
        </template>
      </el-table>

      <div class="pager">
        <span class="muted">共 {{ total }} 笔</span>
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
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { api } from '../../api'

const loading = ref(false)
const summary = ref({})
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const keyword = ref('')

const ratePct = computed(() => ((Number(summary.value.commissionRate) || 0) * 100).toFixed(
  (Number(summary.value.commissionRate) || 0) * 100 % 1 === 0 ? 0 : 2
))

function money(v) {
  return Number(v || 0).toFixed(2)
}

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  loading.value = true
  try {
    const [sumRes, listRes] = await Promise.all([
      api.adminCommissionSummary(),
      api.adminCommissions({ keyword: keyword.value || undefined, page: page.value, size })
    ])
    summary.value = sumRes.data || {}
    list.value = listRes.data.list || []
    total.value = listRes.data.total || 0
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

function reset() {
  keyword.value = ''
  reload()
}

onMounted(load)
</script>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: 1.4fr repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 18px;
}

.stat {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 16px 18px;
  display: flex;
  align-items: center;
  gap: 14px;
  box-shadow: 0 1px 2px rgba(16, 40, 30, 0.04);
}

.stat.feature {
  background: linear-gradient(135deg, #1b3a2f 0%, #24483a 100%);
  border-color: transparent;
  color: #f6f1e4;
}

.stat.feature .stat-label,
.stat.feature .stat-sub {
  color: rgba(246, 241, 228, 0.72);
}

.stat-label {
  font-size: 12.5px;
  color: var(--ink-2);
  margin-bottom: 6px;
}

.stat-value {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: 0.2px;
}

.stat .unit {
  font-size: 12px;
  font-weight: 500;
  margin-left: 4px;
  color: var(--ink-2);
}

.stat-sub {
  font-size: 12px;
  margin-top: 6px;
}

.panel {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 18px 20px;
  box-shadow: 0 1px 2px rgba(16, 40, 30, 0.04);
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.panel-head h2 {
  font-size: 15px;
  margin: 0;
}

.sub {
  font-size: 12px;
  margin-left: 8px;
}

.search {
  display: flex;
  align-items: center;
  gap: 8px;
}

.mono {
  font-family: ui-monospace, Menlo, monospace;
  font-size: 12.5px;
  color: var(--ink-2);
}

.fee {
  color: #b0803a;
  font-weight: 600;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16px;
  font-size: 12.5px;
}

.empty {
  padding: 28px 0;
  font-size: 13px;
}

@media (max-width: 1180px) {
  .cards {
    grid-template-columns: repeat(2, 1fr);
  }
  .stat.feature {
    grid-column: span 2;
  }
}
</style>
