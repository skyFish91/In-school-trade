<template>
  <div class="page" v-loading="loading">
    <div class="page-head">
      <div>
        <h1 class="page-title">我的钱包</h1>
        <p class="page-desc">租借物品的租金与押金通过钱包余额在线结算，押金在归还确认后退回余额</p>
      </div>
    </div>

    <div class="layout">
      <!-- 左：余额卡 -->
      <aside class="side card">
        <div class="bal-cap">账户余额（元）</div>
        <div class="bal-num">¥ {{ money(balance) }}</div>
        <el-button type="primary" size="large" class="recharge-btn" @click="openRecharge">
          在线充值
        </el-button>
        <ul class="tips">
          <li>下单租借时，系统从余额一次性支付「租金 + 押金」；</li>
          <li>取消订单或当面拒收，已支付金额全额原路退回余额；</li>
          <li>归还并经卖家确认后，押金退回余额，租金结算给卖家；</li>
          <li>逾期费按日租金从押金中扣除（封顶押金），支付给卖家。</li>
        </ul>
        <p class="muted sim-note">说明：本系统为课程设计，在线充值为模拟支付通道，即时到账。</p>
      </aside>

      <!-- 右：流水 -->
      <div class="main card">
        <div class="c-head">
          <h2 class="section-title">收支明细</h2>
          <span class="muted">共 {{ total }} 条</span>
        </div>

        <div v-if="records.length" class="timeline">
          <div v-for="r in records" :key="r.recordId" class="tl-row">
            <span class="tl-dot" :class="r.amount > 0 ? 'up' : 'down'" />
            <div class="tl-body">
              <div class="tl-title">
                <span class="type-tag" :class="r.amount > 0 ? 'in' : 'out'">{{ typeText(r.type) }}</span>
                {{ r.remark || typeText(r.type) }}
              </div>
              <div class="tl-time muted">{{ fmt(r.createdAt) }} · 关联订单 {{ r.bizId ? '#' + r.bizId : '-' }}</div>
            </div>
            <div class="tl-amount" :class="r.amount > 0 ? 'up' : 'down'">
              {{ r.amount > 0 ? '+' : '' }}{{ money(r.amount) }}
              <span class="after muted">余额 {{ money(r.balanceAfter) }}</span>
            </div>
          </div>
        </div>
        <div v-else class="empty">还没有钱包流水，充值后就可以在线租借物品了</div>

        <div v-if="total > size" class="pager">
          <el-pagination
            background
            layout="prev, pager, next"
            :total="total"
            :page-size="size"
            :current-page="page"
            @current-change="onPage"
          />
        </div>
      </div>
    </div>

    <!-- 充值弹窗 -->
    <el-dialog v-model="rechargeVisible" title="在线充值" width="420px">
      <div class="chg-quick">
        <el-button
          v-for="v in quickAmounts"
          :key="v"
          :type="rechargeAmount === v ? 'primary' : 'default'"
          round
          @click="rechargeAmount = v"
        >
          ¥{{ v }}
        </el-button>
      </div>
      <el-form label-position="top">
        <el-form-item label="充值金额（元）">
          <el-input-number
            v-model="rechargeAmount"
            :min="0.01"
            :max="50000"
            :precision="2"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="模拟在线支付通道：确认后即时到账并记入钱包流水，无需真实付款。"
      />
      <template #footer>
        <el-button @click="rechargeVisible = false">取消</el-button>
        <el-button type="primary" :loading="recharging" @click="doRecharge">
          确认支付 ¥{{ money(rechargeAmount) }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const balance = ref(0)
const records = ref([])
const total = ref(0)
const page = ref(1)
const size = 20
const loading = ref(false)

const rechargeVisible = ref(false)
const recharging = ref(false)
const rechargeAmount = ref(100)
const quickAmounts = [50, 100, 200, 500]

const money = (v) => Number(v || 0).toFixed(2)
const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')
const typeText = (t) =>
  ({
    RECHARGE: '充值',
    RENT_PAY: '租借支付',
    RENT_REFUND: '预付款退回',
    DEPOSIT_REFUND: '押金退回',
    RENT_INCOME: '租金收入',
    OVERDUE_INCOME: '逾期费收入'
  }[t] || '余额变动')

async function loadBalance() {
  const res = await api.wallet()
  balance.value = Number(res.data.balance || 0)
}

async function loadRecords() {
  const res = await api.walletRecords({ page: page.value, size })
  records.value = res.data.list || []
  total.value = res.data.total || 0
}

async function load() {
  loading.value = true
  try {
    await Promise.all([loadBalance(), loadRecords()])
  } finally {
    loading.value = false
  }
}

function onPage(p) {
  page.value = p
  loadRecords()
}

function openRecharge() {
  rechargeAmount.value = 100
  rechargeVisible.value = true
}

async function doRecharge() {
  if (!rechargeAmount.value || rechargeAmount.value < 0.01) {
    ElMessage.warning('请输入充值金额')
    return
  }
  recharging.value = true
  try {
    const res = await api.rechargeWallet(Number(rechargeAmount.value))
    rechargeVisible.value = false
    ElMessage.success(`充值成功，当前余额 ¥${money(res.data.balance)}`)
    page.value = 1
    await load()
  } finally {
    recharging.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.side {
  padding: 26px 24px;
  text-align: center;
}

.bal-cap {
  font-size: 13px;
  color: var(--ink-3);
  letter-spacing: 0.5px;
}

.bal-num {
  font-size: 38px;
  font-weight: 700;
  color: #1f4635;
  margin: 8px 0 18px;
  letter-spacing: 0.5px;
}

.recharge-btn {
  width: 100%;
  height: 44px;
  border-radius: 999px;
  background: #1f4635;
  border-color: #1f4635;
  font-size: 15px;
}

.recharge-btn:hover,
.recharge-btn:focus {
  background: #17392b;
  border-color: #17392b;
}

.tips {
  margin: 20px 0 10px;
  padding: 14px 0 0 18px;
  border-top: 1px dashed var(--line);
  text-align: left;
  font-size: 12.5px;
  color: var(--ink-2);
  line-height: 1.9;
}

.sim-note {
  font-size: 11.5px;
  text-align: left;
  margin: 4px 0 0;
}

.main {
  padding: 20px 22px;
}

.c-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.c-head .section-title {
  margin: 0;
  font-size: 17px;
}

.c-head .muted {
  font-size: 11.5px;
}

.timeline {
  display: flex;
  flex-direction: column;
}

.tl-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 12px 0;
  border-bottom: 1px dashed var(--line);
}

.tl-row:last-child {
  border-bottom: none;
}

.tl-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-top: 6px;
  flex-shrink: 0;
}

.tl-dot.up {
  background: var(--glaze);
}

.tl-dot.down {
  background: #b06a5a;
}

.tl-body {
  flex: 1;
  min-width: 0;
}

.tl-title {
  font-size: 13.5px;
  color: var(--ink);
  line-height: 1.6;
  word-break: break-all;
}

.type-tag {
  display: inline-block;
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 999px;
  margin-right: 6px;
  vertical-align: 1px;
}

.type-tag.in {
  color: #1f4635;
  background: rgba(47, 107, 76, 0.12);
}

.type-tag.out {
  color: #8a4a3c;
  background: rgba(176, 106, 90, 0.14);
}

.tl-time {
  font-size: 11px;
  margin-top: 3px;
}

.tl-amount {
  font-size: 15px;
  font-weight: 700;
  flex-shrink: 0;
  text-align: right;
  white-space: nowrap;
}

.tl-amount.up {
  color: #1f4635;
}

.tl-amount.down {
  color: #b06a5a;
}

.tl-amount .after {
  display: block;
  font-size: 11px;
  font-weight: 400;
  margin-top: 2px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}

.chg-quick {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.chg-quick .el-button {
  margin-left: 0;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
