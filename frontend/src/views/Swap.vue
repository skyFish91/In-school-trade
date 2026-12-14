<template>
  <div class="page">
    <div class="head-row page-head">
      <div>
        <h1 class="page-title">以物换物</h1>
        <p class="page-desc">不花钱也能换到想要的东西：用你的闲置去换同学的闲置</p>
      </div>
      <el-radio-group v-model="box" size="default" @change="load">
        <el-radio-button value="in">收到的请求</el-radio-button>
        <el-radio-button value="out">我发起的</el-radio-button>
      </el-radio-group>
    </div>

    <div v-loading="loading">
      <div v-for="s in list" :key="s.intentId" class="swap-card card">
        <div class="sc-head">
          <span class="sc-time">{{ fmt(s.createdAt) }}</span>
          <el-tag :type="tagType(s.status)" effect="light" size="small">{{ s.statusText }}</el-tag>
        </div>

        <div class="swap-body">
          <div class="side">
            <div class="side-label">{{ s.incoming ? '对方拿出' : '我拿出' }}</div>
            <div class="item-box">
              <div class="ib-title">{{ s.giveTitle }}</div>
              <div class="ib-price">¥{{ Number(s.givePrice || 0).toFixed(2) }}</div>
            </div>
            <div class="owner muted">{{ s.proposerNickname }}</div>
          </div>

          <div class="middle">
            <div class="swap-icon">⇄</div>
            <template v-if="Number(s.priceDiff) !== 0">
              <div class="diff">
                <span>差价</span>
                <b>¥{{ Math.abs(Number(s.priceDiff)).toFixed(2) }}</b>
              </div>
              <div class="diff-note">{{ Number(s.priceDiff) > 0 ? '发起方补' : '物主补' }}</div>
            </template>
            <div v-else class="diff-note">等价互换</div>
          </div>

          <div class="side">
            <div class="side-label">{{ s.incoming ? '我拿出' : '想换' }}</div>
            <div class="item-box want">
              <div class="ib-title">{{ s.wantTitle }}</div>
              <div class="ib-price">¥{{ Number(s.wantPrice || 0).toFixed(2) }}</div>
            </div>
            <div class="owner muted">{{ s.wantOwnerNickname }}</div>
          </div>
        </div>

        <div v-if="s.incoming && s.status === 0" class="sc-actions">
          <el-button type="primary" @click="respond(s, 'accept')">接受并成单</el-button>
          <el-button @click="openCounter(s)">还差价</el-button>
          <el-button text @click="respond(s, 'reject')">拒绝</el-button>
        </div>
        <div v-else-if="s.status === 3" class="sc-actions">
          <span class="muted">已生成换物订单，可在「我的订单」查看</span>
          <el-button text type="primary" @click="$router.push('/orders')">去查看</el-button>
        </div>
        <div v-else-if="!s.incoming && s.status === 0" class="sc-actions">
          <span class="muted">等待对方回应</span>
          <el-button text type="danger" @click="withdraw(s)">撤回请求</el-button>
        </div>
      </div>

      <div v-if="!loading && list.length === 0" class="empty card">
        <p>{{ box === 'in' ? '还没有人向你发起换物' : '你还没有发起过换物' }}</p>
        <el-button type="primary" plain @click="$router.push('/')">去逛逛别人的闲置</el-button>
      </div>
    </div>

    <el-dialog v-model="counterVisible" title="调整换物差价" width="400px">
      <p class="muted c-tip">
        正数表示发起方补给你，负数表示你补给对方。当前差价 ¥{{ Number(target?.priceDiff || 0).toFixed(2) }}
      </p>
      <el-input-number v-model="counterDiff" :precision="2" :step="10" style="width: 100%" />
      <template #footer>
        <el-button @click="counterVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCounter">发出</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'

const box = ref('in')
const list = ref([])
const loading = ref(false)
const counterVisible = ref(false)
const counterDiff = ref(0)
const target = ref(null)

function fmt(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : ''
}

function tagType(s) {
  return { 0: 'warning', 1: 'success', 2: 'info', 3: 'success', 4: 'info' }[s] || 'info'
}

async function load() {
  loading.value = true
  try {
    const res = await api.mySwaps(box.value)
    list.value = res.data || []
  } finally {
    loading.value = false
  }
}

async function respond(s, action) {
  if (action === 'accept') {
    await ElMessageBox.confirm(
      '接受后双方物品会被锁定并生成订单，确认接受？',
      '确认换物',
      { type: 'warning' }
    )
  }
  const res = await api.respondSwap(s.intentId, { action })
  if (action === 'accept' && res.data?.orderId) {
    ElMessage.success('换物订单已生成')
  } else {
    ElMessage.success('已处理')
  }
  await load()
}

async function withdraw(s) {
  try {
    await ElMessageBox.confirm('撤回后对方将看不到这条换物请求，确认撤回？', '撤回请求', { type: 'warning' })
  } catch {
    return
  }
  await api.withdrawSwap(s.intentId)
  ElMessage.success('已撤回')
  await load()
}

function openCounter(s) {  target.value = s
  counterDiff.value = Number(s.priceDiff || 0)
  counterVisible.value = true
}

async function submitCounter() {
  await api.respondSwap(target.value.intentId, { action: 'counter', priceDiff: counterDiff.value })
  counterVisible.value = false
  ElMessage.success('已提出新的差价方案')
  await load()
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

.swap-card {
  margin-bottom: 14px;
  padding: 16px 18px;
}

.sc-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.sc-time {
  font-size: 12px;
  color: var(--ink-3);
}

.swap-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 124px minmax(0, 1fr);
  gap: 14px;
  align-items: center;
}

.side-label {
  font-size: 11px;
  color: var(--ink-3);
  letter-spacing: 0.5px;
  margin-bottom: 6px;
}

.item-box {
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 12px 14px;
  background: var(--porcelain-3);
  min-width: 0;
}

.item-box.want {
  border-color: var(--gold-line);
  background: linear-gradient(150deg, #fbf7ec, #fffdf8);
}

.ib-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ib-price {
  font-size: 12.5px;
  color: var(--gold-deep);
  margin-top: 4px;
}

.owner {
  font-size: 11.5px;
  margin-top: 5px;
}

.middle {
  text-align: center;
  padding: 0 4px;
}

.swap-icon {
  font-size: 22px;
  color: var(--glaze);
  line-height: 1;
  opacity: 0.85;
}

.diff {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 1px;
}

.diff span {
  font-size: 10.5px;
  letter-spacing: 1.4px;
  color: var(--ink-3);
}

.diff b {
  font-size: 14px;
  color: var(--gold-deep);
  letter-spacing: -0.2px;
}

.diff-note {
  font-size: 11px;
  color: var(--ink-3);
  margin-top: 4px;
}

.sc-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px dashed var(--line);
}

.c-tip {
  font-size: 12.5px;
  margin: 0 0 12px;
  line-height: 1.7;
}

@media (max-width: 760px) {
  .swap-body {
    grid-template-columns: 1fr;
  }
  .middle {
    padding: 4px 0;
  }
}
</style>
