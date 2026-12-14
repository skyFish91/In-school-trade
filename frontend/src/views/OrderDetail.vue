<template>
  <div class="page" v-loading="loading">
    <div class="back">
      <el-button text :icon="ArrowLeft" @click="$router.back()">返回</el-button>
    </div>

    <div v-if="order" class="layout">
      <!-- 主区 -->
      <div class="main-col">
        <!-- 状态头 -->
        <div class="status-head card" :class="`st-${order.status}`">
          <div class="sh-left">
            <div class="sh-icon">
              <el-icon v-if="order.status === 3"><CircleCheckFilled /></el-icon>
              <el-icon v-else-if="order.status === 4"><CircleCloseFilled /></el-icon>
              <el-icon v-else-if="order.status === 2"><Box /></el-icon>
              <el-icon v-else><Clock /></el-icon>
            </div>
            <div>
              <h1 class="sh-title">{{ order.statusText }}</h1>
              <p class="sh-desc">{{ statusDesc }}</p>
            </div>
          </div>
          <div class="sh-no">
            <div class="muted">订单号</div>
            <div class="mono">{{ order.orderNo }}</div>
          </div>
        </div>

        <!-- 取件码（买家 + 已投放） -->
        <div v-if="isBuyer && order.status === 2" class="code-card">
          <div class="code-label">你的取件码</div>
          <div class="code-digits">
            <span v-for="(d, i) in (order.pickupCode || '').split('')" :key="i" class="digit">{{ d }}</span>
          </div>
          <div class="code-meta">
            <span>自提点：<strong>{{ order.pointName }}</strong></span>
            <span>有效期至：{{ formatTime(order.codeExpireAt) }}</span>
          </div>
          <div class="code-tip">到自提点后按货架编号找到物品，向管理员出示此码即可取走</div>

          <el-divider />
          <div class="pickup-form">
            <el-input
              v-model="inputCode"
              placeholder="输入取件码完成核销"
              maxlength="6"
              class="code-input"
              @keyup.enter="doPickup"
            />
            <el-button type="primary" :loading="acting" @click="doPickup">确认取件</el-button>
          </div>
        </div>

        <!-- 卖家投放 -->
        <div v-if="isSeller && order.status === 1" class="card publish-box">
          <h2 class="section-title">登记投放</h2>
          <p class="section-sub">把物品放到约定的自提点，拍照留证后系统会生成取件码发送给买家</p>

          <el-form label-position="top" size="default">
            <el-form-item label="投放自提点">
              <el-select v-model="deliverForm.pointId" placeholder="选择自提点" style="width: 100%">
                <el-option v-for="p in points" :key="p.pointId" :value="p.pointId" :label="p.name">
                  <span>{{ p.name }}</span>
                  <span class="opt-sub">{{ p.building }} · {{ p.openSlots }}</span>
                </el-option>
              </el-select>
            </el-form-item>

            <el-form-item label="现场照片">
              <el-upload
                :show-file-list="false"
                :before-upload="beforeUpload"
                :http-request="doUpload"
                accept="image/*"
                class="uploader"
              >
                <div v-if="deliverForm.photoUrl" class="uploaded">
                  <img :src="deliverForm.photoUrl" alt="投放照片" />
                  <span class="re-upload">重新上传</span>
                </div>
                <div v-else class="upload-trigger">
                  <el-icon><Plus /></el-icon>
                  <span>上传照片</span>
                </div>
              </el-upload>
            </el-form-item>

            <el-button
              type="primary"
              size="large"
              class="deliver-btn"
              :loading="acting"
              @click="doDeliver"
            >
              确认投放并生成取件码
            </el-button>
          </el-form>
        </div>

        <!-- 卖家：已投放显示码 -->
        <div v-if="isSeller && order.status === 2" class="card info-card">
          <h2 class="section-title">已投放，等待买家取件</h2>
          <p class="section-sub">
            自提点：{{ order.pointName }} ｜ 投放时间：{{ formatTime(order.deliveredAt) }}
          </p>
          <el-alert
            type="success"
            :closable="false"
            show-icon
            title="取件码已下发给买家，物品被取走且核销后订单自动完成"
          />
          <div v-if="order.deliveryPhoto" class="proof">
            <div class="muted proof-label">投放凭证</div>
            <img :src="order.deliveryPhoto" alt="投放凭证" />
          </div>
        </div>

        <!-- 待卖家确认：买家可取消 -->
        <div v-if="isBuyer && order.status === 0" class="card info-card">
          <el-alert type="info" :closable="false" show-icon title="已通知卖家，等待确认中" />
          <el-button class="mt" @click="doCancel">取消预定</el-button>
        </div>

        <!-- 卖家：待确认时操作 -->
        <div v-if="isSeller && order.status === 0" class="card info-card">
          <p class="section-sub">买家已提交预定，请确认是否接受</p>
          <div class="btn-row">
            <el-button type="primary" :loading="acting" @click="doConfirm">确认预定</el-button>
            <el-button @click="doCancel">拒绝</el-button>
          </div>
        </div>

        <!-- 已完成：评价 -->
        <div v-if="order.status === 3" class="card info-card">
          <template v-if="!order.myScore">
            <h2 class="section-title">评价这次交易</h2>
            <p class="section-sub">你的评价会计入对方信用分</p>
            <el-rate v-model="reviewScore" show-text :texts="['很差', '较差', '一般', '满意', '非常好']" />
            <el-input
              v-model="reviewContent"
              type="textarea"
              :rows="3"
              maxlength="300"
              show-word-limit
              placeholder="说说这次交易体验（选填）"
              class="mt"
            />
            <el-button type="primary" class="mt" :loading="acting" @click="doReview">提交评价</el-button>
          </template>
          <template v-else>
            <el-result icon="success" title="交易已完成" :sub-title="`你已给出 ${order.myScore} 星评价`" />
          </template>
        </div>

        <!-- 流转记录 -->
        <div class="card">
          <h2 class="section-title">订单流转</h2>
          <el-timeline class="timeline">
            <el-timeline-item
              v-for="(l, i) in order.logs || []"
              :key="i"
              :timestamp="formatTime(l.createdAt)"
              placement="top"
              :color="i === (order.logs?.length || 0) - 1 ? '#1b3a2f' : '#cfdcd3'"
            >
              <div class="log-text">{{ l.remark }}</div>
            </el-timeline-item>
          </el-timeline>
        </div>
      </div>

      <!-- 侧栏 -->
      <div class="side-col">
        <div class="card item-summary">
          <img v-if="order.itemCover" :src="order.itemCover" class="sum-cover" :alt="order.itemTitle" />
          <div class="sum-title">{{ order.itemTitle }}</div>

          <div v-if="order.giveItemTitle" class="swap-line">
            <span class="swap-badge">换物</span>
            <span class="muted">你拿出的物品</span>
            <b>{{ order.giveItemTitle }}</b>
          </div>

          <div class="sum-row">
            <span class="muted">{{ order.tradeType === 3 ? '差价金额' : '成交金额' }}</span>
            <span class="price">{{ Number(order.amount).toFixed(2) }}</span>
          </div>
          <div class="sum-row">
            <span class="muted">交易方式</span>
            <span>{{ order.tradeTypeText }}</span>
          </div>
          <div v-if="order.pointName" class="sum-row">
            <span class="muted">约定自提点</span>
            <span>{{ order.pointName }}</span>
          </div>
          <div v-if="order.slotText" class="sum-row">
            <span class="muted">约定时段</span>
            <span>{{ order.slotText }}</span>
          </div>
          <div class="sum-row">
            <span class="muted">下单时间</span>
            <span>{{ formatTime(order.createdAt) }}</span>
          </div>
          <div v-if="order.confirmedAt" class="sum-row">
            <span class="muted">确认时间</span>
            <span>{{ formatTime(order.confirmedAt) }}</span>
          </div>
          <div v-if="order.finishedAt" class="sum-row">
            <span class="muted">完成时间</span>
            <span>{{ formatTime(order.finishedAt) }}</span>
          </div>
          <el-divider />
          <div class="party">
            <el-avatar :size="28">{{ order.buyerNickname?.[0] }}</el-avatar>
            <span>买家 {{ order.buyerNickname }}</span>
            <el-tag v-if="isBuyer" size="small" effect="plain">你</el-tag>
          </div>
          <div class="party">
            <el-avatar :size="28">{{ order.sellerNickname?.[0] }}</el-avatar>
            <span>卖家 {{ order.sellerNickname }}</span>
            <el-tag v-if="isSeller" size="small" effect="plain">你</el-tag>
          </div>
        </div>

        <!-- 订单操作 -->
        <div class="card ops">
          <h3 class="ops-title">订单操作</h3>
          <el-button class="op" :icon="ChatDotRound" @click="goChat">联系{{ isBuyer ? '卖家' : '买家' }}</el-button>

          <el-button
            v-if="(order.status === 0 || order.status === 1)"
            class="op"
            :icon="Calendar"
            @click="openSlot"
          >
            改约自提时段
          </el-button>

          <el-button
            v-if="isSeller && order.status === 2"
            class="op"
            :icon="Bell"
            @click="doUrge"
          >
            催买家取件
          </el-button>

          <el-button
            v-if="order.tradeType === 3 && order.payStatus !== 1"
            class="op"
            type="primary"
            plain
            @click="doSettle"
          >
            结算差价 ¥{{ Number(order.amount).toFixed(2) }}
          </el-button>

          <el-button
            v-if="[2, 3, 5].includes(order.status)"
            class="op"
            :icon="Warning"
            @click="$router.push('/tickets')"
          >
            提交异常反馈
          </el-button>

          <el-button class="op" text @click="$router.push(`/credit/${isBuyer ? order.sellerId : order.buyerId}`)">
            查看对方信用
          </el-button>
        </div>
      </div>
    </div>

    <!-- 改约时段 -->
    <el-dialog v-model="slotVisible" title="改约自提时段" width="420px">
      <el-select v-model="newSlotId" placeholder="选择一个有余额的时段" style="width: 100%">
        <el-option
          v-for="s in slotOptions"
          :key="s.slotId"
          :label="`${s.date} ${s.start.slice(0, 5)}-${s.end.slice(0, 5)}（余 ${s.available}）`"
          :value="s.slotId"
          :disabled="s.available === 0"
        />
      </el-select>
      <p class="muted slot-tip">改约后原时段名额会释放，双方都会收到通知</p>
      <template #footer>
        <el-button @click="slotVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!newSlotId" @click="submitSlot">确认改约</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft, CircleCheckFilled, CircleCloseFilled, Box, Clock, Plus,
  ChatDotRound, Calendar, Bell, Warning
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'
import { uploadImage } from '../utils/img'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const acting = ref(false)
const order = ref(null)
const points = ref([])
const inputCode = ref('')

const slotVisible = ref(false)
const slotOptions = ref([])
const newSlotId = ref(null)

const deliverForm = ref({ pointId: null, photoUrl: '' })
const reviewScore = ref(5)
const reviewContent = ref('')

const isBuyer = computed(() => order.value && userStore.user?.userId === order.value.buyerId)
const isSeller = computed(() => order.value && userStore.user?.userId === order.value.sellerId)

const statusDesc = computed(() => {
  const o = order.value
  if (!o) return ''
  switch (o.status) {
    case 0:
      return isSeller.value ? '买家已提交预定，请尽快确认' : '已通知卖家，等待确认'
    case 1:
      return isSeller.value ? '请把物品投放到自提点，系统将生成取件码' : '卖家已确认，等待卖家投放'
    case 2:
      return isSeller.value ? '已投放，等待买家凭码取件' : '物品已投放，请凭取件码到自提点自取'
    case 3:
      return '交易已完成，别忘了互相评价'
    case 4:
      return '订单已取消'
    default:
      return ''
  }
})

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  loading.value = true
  try {
    const res = await api.order(route.params.id)
    order.value = res.data
  } finally {
    loading.value = false
  }
}

async function doConfirm() {
  acting.value = true
  try {
    await api.confirmOrder(order.value.orderId)
    ElMessage.success('已确认预定')
    await load()
  } finally {
    acting.value = false
  }
}

async function doCancel() {
  const { value } = await ElMessageBox.prompt('请填写取消原因（选填）', '取消订单', {
    confirmButtonText: '确定',
    cancelButtonText: '返回',
    inputPlaceholder: '例如：物品临时不出了'
  }).catch(() => ({ value: null }))
  if (value === null) return
  acting.value = true
  try {
    await api.cancelOrder(order.value.orderId, value || '')
    ElMessage.success('订单已取消')
    await load()
  } finally {
    acting.value = false
  }
}

function beforeUpload(file) {
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片不能超过 5MB')
    return false
  }
  return true
}

async function doUpload({ file }) {
  const res = await api.upload(file)
  deliverForm.value.photoUrl = res.data.url
  ElMessage.success('照片已上传')
}

async function doDeliver() {
  if (!deliverForm.value.pointId) {
    ElMessage.warning('请选择自提点')
    return
  }
  if (!deliverForm.value.photoUrl) {
    ElMessage.warning('请上传现场照片')
    return
  }
  acting.value = true
  try {
    const res = await api.deliverOrder(order.value.orderId, {
      pointId: deliverForm.value.pointId,
      photoUrl: deliverForm.value.photoUrl
    })
    ElMessage.success(`投放成功，取件码 ${res.data.pickupCode} 已下发给买家`)
    await load()
  } finally {
    acting.value = false
  }
}

async function doPickup() {
  if (!inputCode.value || inputCode.value.length !== 6) {
    ElMessage.warning('请输入 6 位取件码')
    return
  }
  acting.value = true
  try {
    await api.pickupOrder(order.value.orderId, inputCode.value)
    ElMessage.success('取件成功，交易完成')
    inputCode.value = ''
    await load()
  } finally {
    acting.value = false
  }
}

async function doReview() {
  acting.value = true
  try {
    await api.reviewOrder(order.value.orderId, {
      score: reviewScore.value,
      content: reviewContent.value
    })
    ElMessage.success('评价已提交')
    await load()
  } finally {
    acting.value = false
  }
}

async function goChat() {
  const peerId = isBuyer.value ? order.value.buyerId : order.value.sellerId
  const res = await api.openChat({ itemId: order.value.itemId, buyerId: peerId })
  router.push(`/chat/${res.data.sessionId}`)
}

async function doUrge() {
  await api.urgeOrder(order.value.orderId)
  ElMessage.success('已提醒买家尽快取件')
  await load()
}

async function doSettle() {
  await ElMessageBox.confirm('差价按线下扫码或现金结算，确认已收到/已支付？', '结算差价', {
    type: 'warning'
  })
  await api.settleOrder(order.value.orderId)
  ElMessage.success('差价已标记结算')
  await load()
}

async function openSlot() {
  const pointId = order.value.pointId
  if (!pointId) {
    ElMessage.info('该订单未约定自提点，请先与对方沟通')
    return
  }
  const res = await api.pickupSlots(pointId, 7)
  slotOptions.value = res.data.slots || []
  newSlotId.value = null
  slotVisible.value = true
}

async function submitSlot() {
  await api.changeOrderSlot(order.value.orderId, newSlotId.value)
  slotVisible.value = false
  ElMessage.success('已改约时段')
  await load()
}

onMounted(async () => {
  await load()
  try {
    const res = await api.pickupPoints()
    points.value = res.data
  } catch {
    /* ignore */
  }
})
</script>

<style scoped>
.back {
  margin-bottom: 10px;
}

.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 20px;
  align-items: start;
}

.main-col,
.side-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* 状态头 */
.status-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.sh-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.sh-icon {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: var(--brand-light);
  color: var(--brand);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
}

.st-4 .sh-icon {
  background: #edf1f0;
  color: #7a8a88;
}

.sh-title {
  font-size: 20px;
  margin: 0 0 3px;
}

.sh-desc {
  margin: 0;
  font-size: 13px;
  color: var(--ink-2);
}

.sh-no {
  text-align: right;
  font-size: 12px;
}

.mono {
  font-family: ui-monospace, Menlo, monospace;
  font-size: 12.5px;
  margin-top: 3px;
}

/* 取件码 */
.code-card {
  background:
    radial-gradient(420px 260px at 96% 108%, rgba(201, 168, 106, 0.18) 0%, rgba(201, 168, 106, 0) 66%),
    linear-gradient(140deg, #12271f 0%, #1f4635 54%, #2f5b4a 100%);
  border-radius: var(--radius);
  border: 1px solid rgba(201, 168, 106, 0.22);
  padding: 26px 24px;
  color: #fff;
  box-shadow: 0 12px 28px rgba(22, 48, 45, 0.3);
}

.code-label {
  font-size: 13px;
  opacity: 0.85;
  margin-bottom: 12px;
}

.code-digits {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}

.digit {
  width: 48px;
  height: 62px;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.28);
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30px;
  font-weight: 700;
  font-family: ui-monospace, Menlo, monospace;
}

.code-meta {
  display: flex;
  gap: 22px;
  font-size: 12.5px;
  opacity: 0.9;
  flex-wrap: wrap;
}

.code-tip {
  margin-top: 14px;
  font-size: 12px;
  opacity: 0.72;
  line-height: 1.6;
}

.pickup-form {
  display: flex;
  gap: 10px;
}

.code-input {
  max-width: 220px;
}

.code-card :deep(.el-divider) {
  border-color: rgba(255, 255, 255, 0.2);
  margin: 18px 0;
}

/* 投放 */
.publish-box .opt-sub {
  float: right;
  color: var(--ink-3);
  font-size: 12px;
}

.uploader :deep(.el-upload) {
  width: 140px;
}

.upload-trigger {
  width: 140px;
  height: 110px;
  border: 1.5px dashed #d6d2c6;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--ink-3);
  font-size: 12.5px;
  cursor: pointer;
  transition: border-color 0.15s;
}

.upload-trigger:hover {
  border-color: var(--brand);
  color: var(--brand);
}

.uploaded {
  position: relative;
  width: 140px;
  height: 110px;
  border-radius: 10px;
  overflow: hidden;
}

.uploaded img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.re-upload {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 12px;
  text-align: center;
  padding: 4px 0;
}

.deliver-btn {
  width: 100%;
  height: 44px;
}

.info-card .mt {
  margin-top: 14px;
}

.btn-row {
  display: flex;
  gap: 10px;
}

.proof {
  margin-top: 16px;
}

.proof-label {
  font-size: 12px;
  margin-bottom: 6px;
}

.proof img {
  width: 180px;
  border-radius: 10px;
  display: block;
}

/* 侧栏 */
.sum-cover {
  width: 100%;
  aspect-ratio: 4 / 3;
  object-fit: cover;
  border-radius: 10px;
  margin-bottom: 12px;
}

.sum-title {
  font-weight: 600;
  font-size: 14px;
  line-height: 1.5;
  margin-bottom: 12px;
}

.sum-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  padding: 5px 0;
}

.party {
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 13px;
  padding: 6px 0;
}

.timeline {
  padding-left: 4px;
  margin-top: 14px;
}

.log-text {
  font-size: 13px;
  color: var(--ink-2);
}

.swap-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 12.5px;
  padding: 8px 10px;
  background: var(--gold-soft);
  border-radius: 8px;
  margin: 8px 0 4px;
}

.swap-badge {
  background: var(--gold);
  color: #fff;
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 4px;
}

.ops {
  margin-top: 16px;
  padding: 16px 16px 18px;
}

.ops-title {
  margin: 0 0 12px;
  font-size: 14px;
  color: var(--ink);
}

.op {
  width: 100%;
  margin: 0 0 8px;
  justify-content: flex-start;
}

.op:last-child {
  margin-bottom: 0;
}

.slot-tip {
  font-size: 12px;
  margin: 10px 0 0;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
