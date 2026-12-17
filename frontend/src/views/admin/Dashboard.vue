<template>
  <div v-loading="loading">
    <!-- 统计卡 -->
    <div class="cards">
      <div class="stat" v-for="s in stats" :key="s.label">
        <div class="stat-icon" :style="{ background: s.bg, color: s.color }">
          <el-icon><component :is="s.icon" /></el-icon>
        </div>
        <div class="stat-body">
          <div class="stat-value">{{ s.value }}<span v-if="s.unit" class="unit">{{ s.unit }}</span></div>
          <div class="stat-label">{{ s.label }}</div>
        </div>
        <div v-if="s.extra" class="stat-extra">{{ s.extra }}</div>
      </div>
    </div>

    <div class="row">
      <!-- 趋势 -->
      <div class="panel">
        <div class="panel-head">
          <h2>近 7 天成交</h2>
          <span class="muted">按订单完成时间统计</span>
        </div>
        <div class="chart">
          <div v-for="t in trend" :key="t.date" class="bar-col">
            <div class="bar-wrap">
              <div class="bar" :style="{ height: barHeight(t.count) }">
                <span v-if="t.count" class="bar-val">{{ t.count }}</span>
              </div>
            </div>
            <div class="bar-label">{{ t.date }}</div>
          </div>
        </div>
        <div v-if="maxTrend === 0" class="chart-empty muted">近 7 天还没有成交订单</div>
      </div>

      <!-- 订单分布 -->
      <div class="panel">
        <div class="panel-head">
          <h2>订单状态分布</h2>
        </div>
        <div class="dist">
          <div v-for="d in orderDist" :key="d.status" class="dist-row">
            <span class="dist-name">{{ d.name }}</span>
            <div class="dist-track">
              <div
                class="dist-fill"
                :style="{ width: distWidth(d.count), background: distColor(d.status) }"
              />
            </div>
            <span class="dist-num">{{ d.count }}</span>
          </div>
        </div>
      </div>
    </div>

    <div class="row">
      <!-- 待办 -->
      <div class="panel">
        <div class="panel-head">
          <h2>待办事项</h2>
        </div>
        <div class="todos">
          <div class="todo" @click="$router.push('/admin/items')">
            <div class="todo-left">
              <el-icon class="todo-icon goods"><Goods /></el-icon>
              <div>
                <div class="todo-title">待审核物品</div>
                <div class="todo-sub muted">发布后需审核才能在首页展示</div>
              </div>
            </div>
            <div class="todo-num" :class="{ hot: data.pendingAudit > 0 }">{{ data.pendingAudit || 0 }}</div>
          </div>
          <div class="todo" @click="$router.push('/admin/ai-audits?result=3')">
            <div class="todo-left">
              <el-icon class="todo-icon auth"><Postcard /></el-icon>
              <div>
                <div class="todo-title">待审核实名</div>
                <div class="todo-sub muted">未通过实名的账号无法发布与下单</div>
              </div>
            </div>
            <div class="todo-num" :class="{ hot: data.pendingAuth > 0 }">{{ data.pendingAuth || 0 }}</div>
          </div>
          <div class="todo" @click="$router.push('/admin/orders')">
            <div class="todo-left">
              <el-icon class="todo-icon auth"><Timer /></el-icon>
              <div>
                <div class="todo-title">待收货订单</div>
                <div class="todo-sub muted">双方当面验货签收前，可在此查看订单状态</div>
              </div>
            </div>
            <div class="todo-num" :class="{ hot: data.pendingPickup > 0 }">{{ data.pendingPickup || 0 }}</div>
          </div>
          <div class="todo" @click="$router.push('/admin/tickets')">
            <div class="todo-left">
              <el-icon class="todo-icon goods"><Warning /></el-icon>
              <div>
                <div class="todo-title">待受理工单</div>
                <div class="todo-sub muted">异常反馈与纠纷，需在 24 小时内响应</div>
              </div>
            </div>
            <div class="todo-num" :class="{ hot: data.openTickets > 0 }">{{ data.openTickets || 0 }}</div>
          </div>
          <div class="todo" @click="$router.push('/admin/tickets')">
            <div class="todo-left">
              <el-icon class="todo-icon goods"><Flag /></el-icon>
              <div>
                <div class="todo-title">待处理举报</div>
                <div class="todo-sub muted">受理后违规物品会被自动下架</div>
              </div>
            </div>
            <div class="todo-num" :class="{ hot: data.openReports > 0 }">{{ data.openReports || 0 }}</div>
          </div>
        </div>
      </div>

      <!-- 概览 -->
      <div class="panel">
        <div class="panel-head">
          <h2>运营概览</h2>
        </div>
        <div class="overview">
          <div class="ov-row">
            <span class="muted">累计成交额</span>
            <strong class="gmv">¥ {{ Number(data.gmv || 0).toFixed(2) }}</strong>
          </div>
          <div class="ov-row clickable" @click="$router.push('/admin/commissions')">
            <span class="muted">平台服务费收入（按成交额 {{ commissionRatePct }}%）</span>
            <strong>¥ {{ Number(data.commissionTotal || 0).toFixed(2) }} <span class="ov-more">明细 ›</span></strong>
          </div>
          <div class="ov-row">
            <span class="muted">订单完成率</span>
            <strong>{{ data.finishRate || 0 }}%</strong>
          </div>
          <div class="ov-row">
            <span class="muted">今日新增用户</span>
            <strong>{{ data.todayUsers || 0 }}</strong>
          </div>
          <div class="ov-row">
            <span class="muted">今日新增订单</span>
            <strong>{{ data.todayOrders || 0 }}</strong>
          </div>
          <div class="ov-row">
            <span class="muted">卖家账号数</span>
            <strong>{{ data.sellerCount || 0 }}</strong>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { User, Goods, Tickets, Money, ShoppingCart, Postcard, Timer, Warning, Flag } from '@element-plus/icons-vue'
import { api } from '../../api'

const loading = ref(false)
const data = ref({})
const commissionRatePct = computed(() => Math.round((Number(data.value.commissionRate) || 0) * 1000) / 10)

const stats = computed(() => [
  { label: '注册用户', value: data.value.userTotal || 0, icon: User, bg: '#e7efe9', color: '#2f5b4a' },
  { label: '物品总数', value: data.value.itemTotal || 0, icon: Goods, bg: '#e7efe9', color: '#3f6656' },
  { label: '在售物品', value: data.value.onSale || 0, icon: ShoppingCart, bg: '#f4eedf', color: '#7d6538' },
  { label: '订单总数', value: data.value.orderTotal || 0, icon: Tickets, bg: '#e7efe9', color: '#1b3a2f' },
  { label: '已完成订单', value: data.value.finishedOrders || 0, icon: Postcard, bg: '#e7efe9', color: '#2f5b4a' },
  { label: '累计成交额', value: Number(data.value.gmv || 0).toFixed(0), unit: ' 元', icon: Money, bg: '#f4ecdb', color: '#8c6b2f' }
])

const trend = computed(() => data.value.trend || [])
const maxTrend = computed(() => Math.max(...trend.value.map((t) => t.count), 0))
const orderDist = computed(() => data.value.orderDist || [])

function barHeight(c) {
  if (!maxTrend.value) return '3px'
  return Math.max(3, (c / maxTrend.value) * 100) + '%'
}

function distWidth(c) {
  const max = Math.max(...orderDist.value.map((d) => d.count), 1)
  if (!c) return '0%'
  return Math.max(4, (c / max) * 100) + '%'
}

function distColor(s) {
  return ['#d8c9a4', '#9cb3a4', '#2f5b4a', '#1b3a2f', '#b9c4bb', '#a8453e'][s] || '#b9c4bb'
}

onMounted(async () => {
  loading.value = true
  try {
    const res = await api.adminStats()
    data.value = res.data
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat {
  background: #fff;
  border-radius: 12px;
  box-shadow: var(--shadow);
  padding: 15px 14px;
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.stat-icon {
  width: 42px;
  height: 42px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}

.stat-value {
  font-size: 20px;
  font-weight: 700;
  line-height: 1.1;
  white-space: nowrap;
}

.unit {
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-3);
  margin-left: 2px;
}

.stat-label {
  font-size: 12px;
  color: var(--ink-3);
  margin-top: 4px;
}

.row {
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}

.panel {
  background: #fff;
  border-radius: 12px;
  box-shadow: var(--shadow);
  padding: 18px 20px;
}

.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 16px;
}

.panel-head h2 {
  font-size: 15px;
  margin: 0;
  font-weight: 700;
}

.panel-head .muted {
  font-size: 12px;
}

.chart {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  height: 168px;
  padding-top: 10px;
}

.bar-col {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
}

.bar-wrap {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.bar {
  width: 62%;
  min-height: 3px;
  background: linear-gradient(180deg, #3f6656, #1b3a2f);
  border-radius: 6px 6px 0 0;
  position: relative;
  transition: height 0.4s ease;
}

.bar-val {
  position: absolute;
  top: -18px;
  left: 50%;
  transform: translateX(-50%);
  font-size: 11px;
  color: var(--brand-dark);
  font-weight: 600;
}

.bar-label {
  font-size: 11px;
  color: var(--ink-3);
  margin-top: 8px;
}

.chart-empty {
  text-align: center;
  font-size: 12px;
  margin-top: -20px;
}

.dist {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.dist-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
}

.dist-name {
  width: 78px;
  color: var(--ink-2);
  flex-shrink: 0;
}

.dist-track {
  flex: 1;
  height: 8px;
  background: #edf1f0;
  border-radius: 4px;
  overflow: hidden;
}

.dist-fill {
  height: 100%;
  border-radius: 4px;
  transition: width 0.4s ease;
}

.dist-num {
  width: 30px;
  text-align: right;
  font-weight: 600;
}

.todos {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.todo {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-radius: 10px;
  background: #fffdf8;
  cursor: pointer;
  transition: background 0.15s;
}

.todo:hover {
  background: var(--brand-light);
}

.todo-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.todo-icon {
  font-size: 20px;
}

.todo-icon.goods {
  color: #4a7c96;
}

.todo-icon.auth {
  color: #5e7a96;
}

.todo-title {
  font-size: 13.5px;
  font-weight: 600;
}

.todo-sub {
  font-size: 11.5px;
  margin-top: 2px;
}

.todo-num {
  font-size: 20px;
  font-weight: 700;
  color: var(--ink-3);
}

.todo-num.hot {
  color: #8c6b2f;
}

.overview {
  display: flex;
  flex-direction: column;
  gap: 11px;
}

.ov-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}

.ov-row.clickable {
  cursor: pointer;
  border-radius: 6px;
  padding: 2px 4px;
  margin: 0 -4px;
  transition: background 0.15s;
}

.ov-row.clickable:hover {
  background: #eef4ef;
}

.ov-more {
  font-size: 11.5px;
  font-weight: 500;
  color: #6b8f7d;
  margin-left: 4px;
}

.gmv {
  color: #8c6b2f;
}

@media (max-width: 1400px) {
  .cards {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 1000px) {
  .row {
    grid-template-columns: 1fr;
  }
  .cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
