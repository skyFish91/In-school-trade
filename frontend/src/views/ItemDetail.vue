<template>
  <div class="page" v-loading="loading">
    <el-breadcrumb separator="/" class="crumb">
      <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
      <el-breadcrumb-item>{{ item?.categoryName || '物品' }}</el-breadcrumb-item>
      <el-breadcrumb-item>{{ item?.title }}</el-breadcrumb-item>
    </el-breadcrumb>

    <div v-if="item" class="detail">
      <!-- 图片区 -->
      <div class="gallery">
        <div class="main-img">
          <img v-if="activeImg" :src="activeImg" :alt="item.title" />
          <div v-else class="no-img">{{ item.title?.[0] }}</div>
          <span v-if="item.status !== 2" class="badge">{{ statusText }}</span>
        </div>
        <div v-if="item.images?.length > 1" class="thumbs">
          <div
            v-for="(img, i) in item.images"
            :key="i"
            class="thumb"
            :class="{ on: activeImg === img }"
            @click="activeImg = img"
          >
            <img :src="img" :alt="`图 ${i + 1}`" />
          </div>
        </div>
      </div>

      <!-- 信息区 -->
      <div class="info">
        <h1 class="title">{{ item.title }}</h1>

        <div class="meta-row">
          <span class="cond">{{ conditionText }}</span>
          <span class="avail" :class="{ off: item.status !== 2 }">
            {{ item.status === 2 ? '在售 · 可直接预定' : statusText }}
          </span>
        </div>

        <div class="price-box" :class="{ 'bargain-box': item.bargainId }">
          <template v-if="item.bargainId">
            <span class="big-price bargain-price">{{ Number(item.bargainPrice).toFixed(2) }}</span>
            <span class="muted unit">元</span>
            <span class="price-hint bargain-hint">
              已谈拢 · 原价 <s>¥{{ Number(item.price).toFixed(2) }}</s>
            </span>
          </template>
          <template v-else>
            <span class="big-price">{{ Number(item.price).toFixed(2) }}</span>
            <span class="muted unit">元</span>
            <span v-if="item.status === 2" class="price-hint">校内当面交易，无需快递费</span>
          </template>
        </div>

        <div v-if="item.rentEnabled" class="rent-box">
          <div class="rent-head">
            <span class="rent-tag">可租借</span>
            <span class="rent-price">¥{{ Number(item.rentPrice).toFixed(2) }}<em>/天</em></span>
            <span class="rent-deposit muted">押金 ¥{{ Number(item.depositAmount || 0).toFixed(2) }}</span>
          </div>
          <div class="rent-note muted">下单时在线支付租金和押金；当面验货后起租，归还确认后押金退回余额（逾期从押金扣除）</div>
        </div>

        <div class="spec">
          <div class="spec-item">
            <span>成色</span>
            <strong>{{ conditionText }}</strong>
          </div>
          <div class="spec-item">
            <span>分类</span>
            <strong>{{ item.categoryName || '—' }}</strong>
          </div>
          <div class="spec-item">
            <span>浏览</span>
            <strong>{{ item.viewCount }} 次</strong>
          </div>
          <div class="spec-item">
            <span>发布</span>
            <strong>{{ formatTime(item.publishedAt || item.createdAt) }}</strong>
          </div>
        </div>

        <div v-if="item.tags?.length" class="tags">
          <span v-for="t in item.tags" :key="t" class="tag-chip">{{ t }}</span>
        </div>

        <!-- 卖家卡片 -->
        <div class="seller-box" @click="showSeller">
          <el-avatar :size="42">{{ item.sellerNickname?.[0] }}</el-avatar>
          <div class="seller-info">
            <div class="seller-name">
              {{ item.sellerNickname }}
              <el-tag v-if="item.sellerCredit >= 90" size="small" type="success" effect="light">信用优秀</el-tag>
            </div>
            <div class="seller-sub muted">
              信用分 {{ item.sellerCredit }} · 已成交 {{ item.sellerDealCount }} 单
            </div>
          </div>
          <el-icon class="arrow"><ArrowRight /></el-icon>
        </div>

        <!-- 操作 -->
        <div class="actions">
          <template v-if="item.mine">
            <el-alert type="info" :closable="false" show-icon title="这是你发布的物品" class="own-tip" />
            <el-button @click="$router.push(`/seller/edit/${item.itemId}`)">编辑</el-button>
            <el-button @click="$router.push('/seller/items')">管理我的物品</el-button>
          </template>
          <template v-else>
            <el-alert
              v-if="userStore.isGraduated"
              type="warning"
              :closable="false"
              show-icon
              title="你已毕业，账号仅支持浏览，无法预定、租借或换物"
              class="own-tip"
            />
            <el-button
              size="large"
              class="buy-btn"
              type="primary"
              :disabled="item.status !== 2"
              @click="openOrder"
            >
              {{ item.status !== 2 ? statusText : item.bargainId ? `按议价 ¥${Number(item.bargainPrice).toFixed(2)} 预定` : '立即预定' }}
            </el-button>
            <el-button size="large" :icon="ChatDotRound" @click="openChat">
              咨询
            </el-button>
            <el-button
              v-if="item.rentEnabled && item.status === 2"
              size="large"
              class="rent-btn"
              @click="openRent"
            >
              租借
            </el-button>
            <el-button v-if="item.status === 2" size="large" :icon="Sort" @click="openSwap">
              换物
            </el-button>
            <el-button size="large" :icon="item.favorited ? StarFilled : Star" @click="toggleFav">
              {{ item.favorited ? '已收藏' : '收藏' }}
            </el-button>
          </template>
        </div>

        <div v-if="!item.mine" class="report-line">
          <el-button text size="small" @click="report">举报该物品</el-button>
        </div>

        <div class="flow-tip">
          <div class="flow-step"><span>1</span>提交预定</div>
          <div class="flow-arrow">→</div>
          <div class="flow-step"><span>2</span>卖家确认</div>
          <div class="flow-arrow">→</div>
          <div class="flow-step"><span>3</span>约地面交</div>
          <div class="flow-arrow">→</div>
          <div class="flow-step"><span>4</span>验货签收</div>
        </div>
      </div>
    </div>

    <div v-if="item" class="desc card">
      <h2 class="section-title">物品描述</h2>
      <p class="desc-text">{{ item.description || '卖家没有填写详细描述' }}</p>
    </div>

    <!-- 预定弹窗 -->
    <el-dialog v-model="orderVisible" title="确认预定" width="440px">
      <div class="dialog-item">
        <img v-if="item?.coverUrl" :src="item.coverUrl" alt="" />
        <div>
          <div class="d-title">{{ item?.title }}</div>
          <div class="price">{{ Number(item?.bargainId ? item?.bargainPrice : item?.price).toFixed(2) }}</div>
          <div v-if="item?.bargainId" class="d-bargain muted">
            已按议价成交 · 原价 ¥{{ Number(item?.price).toFixed(2) }}
          </div>
        </div>
      </div>
      <el-form label-position="top">
        <el-form-item label="约定碰头地点（选填）">
          <el-input
            v-model="form.meetPlace"
            maxlength="100"
            placeholder="例如：图书馆门口 / 东区食堂一楼，也可以聊好再定"
          />
        </el-form-item>
        <el-form-item label="约定碰头时间（选填）">
          <el-date-picker
            v-model="form.meetTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="选择大致碰头时间，也可以聊好再定"
            :disabled-date="disabledPastDate"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="给卖家留言（选填）">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="200"
            show-word-limit
            placeholder="例如：明天下午方便，麻烦确认一下"
          />
        </el-form-item>
      </el-form>
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="预定后物品将为你锁定，卖家确认后请与对方协商碰头地点和时间，当面验货签收。"
      />
      <template #footer>
        <el-button @click="orderVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitOrder">提交预定</el-button>
      </template>
    </el-dialog>

    <!-- 租借弹窗 -->
    <el-dialog v-model="rentVisible" title="租借物品" width="460px">
      <div class="dialog-item">
        <img v-if="item?.coverUrl" :src="item.coverUrl" alt="" />
        <div>
          <div class="d-title">{{ item?.title }}</div>
          <div class="price">¥{{ Number(item?.rentPrice || 0).toFixed(2) }}<span class="unit">/天</span></div>
          <div class="d-bargain muted">押金 ¥{{ Number(item?.depositAmount || 0).toFixed(2) }} · 归还确认后退回余额</div>
        </div>
      </div>
      <el-form label-position="top">
        <el-form-item label="租期（天）">
          <el-input-number v-model="rentForm.days" :min="1" :max="30" style="width: 100%" />
        </el-form-item>
        <el-form-item label="约定碰头地点（选填）">
          <el-input
            v-model="rentForm.meetPlace"
            maxlength="100"
            placeholder="例如：图书馆门口 / 东区食堂一楼，也可以聊好再定"
          />
        </el-form-item>
        <el-form-item label="约定碰头时间（选填）">
          <el-date-picker
            v-model="rentForm.meetTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="选择大致碰头时间，也可以聊好再定"
            :disabled-date="disabledPastDate"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="给卖家留言（选填）">
          <el-input
            v-model="rentForm.remark"
            type="textarea"
            :rows="2"
            maxlength="200"
            show-word-limit
            placeholder="例如：这周末要用，周六下午碰头可以吗"
          />
        </el-form-item>
      </el-form>
      <div class="rent-sum">
        <div class="rs-row">
          <span class="muted">租金（¥{{ Number(item?.rentPrice || 0).toFixed(2) }}/天 × {{ rentForm.days }} 天）</span>
          <b>¥{{ rentTotal }}</b>
        </div>
        <div class="rs-row">
          <span class="muted">押金（归还确认后退回余额）</span>
          <b>¥{{ depositTotal }}</b>
        </div>
        <div class="rs-row rs-total">
          <span>下单时在线支付合计</span>
          <b>¥{{ grandTotal }}</b>
        </div>
        <div class="rs-row">
          <span class="muted">我的钱包余额</span>
          <span :class="balanceEnough ? 'bal-ok' : 'bal-low'">
            ¥{{ walletBalance == null ? '--' : Number(walletBalance).toFixed(2) }}
            <template v-if="!balanceEnough">
              （还差 ¥{{ (Number(grandTotal) - Number(walletBalance)).toFixed(2) }}，
              <a class="bal-link" @click="goWallet">去充值</a>）
            </template>
          </span>
        </div>
      </div>
      <el-alert
        v-if="balanceEnough"
        type="info"
        :closable="false"
        show-icon
        title="提交后将从钱包余额在线支付租金和押金；取消订单或当面拒收时全额原路退回余额。到期请及时归还，逾期费按日租金从押金中扣除（封顶押金）。"
      />
      <el-alert
        v-else
        type="error"
        :closable="false"
        show-icon
        title="钱包余额不足，请先到「我的钱包」充值后再提交租借申请。"
      />
      <template #footer>
        <el-button @click="rentVisible = false">取消</el-button>
        <el-button v-if="!balanceEnough" type="warning" @click="goWallet">去充值</el-button>
        <el-button type="primary" :loading="renting" :disabled="!balanceEnough" @click="submitRent">
          支付 ¥{{ grandTotal }} 并提交
        </el-button>
      </template>
    </el-dialog>

    <!-- 换物弹窗 -->
    <el-dialog v-model="swapVisible" title="以物换物" width="520px">
      <div class="swap-head">
        <span class="muted">想换到</span>
        <b>{{ item?.title }}</b>
        <span class="swap-price">¥{{ Number(item?.price).toFixed(2) }}</span>
      </div>
      <div v-if="candidates.length" class="cand-list">
        <div
          v-for="c in candidates"
          :key="c.itemId"
          class="cand"
          :class="{ on: swapForm.giveItemId === c.itemId }"
          @click="pickCandidate(c)"
        >
          <div class="cand-main">
            <span class="cand-title">{{ c.title }}</span>
            <el-tag v-if="c.sameCategory" size="small" effect="plain" type="success">同类更易成交</el-tag>
          </div>
          <span class="cand-price">¥{{ Number(c.price).toFixed(2) }}</span>
        </div>
      </div>
      <el-empty v-else description="你还没有在售物品可以参与交换" :image-size="80" />

      <div v-if="swapForm.giveItemId" class="diff-row">
        <span class="muted">建议差价</span>
        <el-input-number v-model="swapForm.priceDiff" :precision="2" :step="10" style="width: 160px" />
        <span class="muted diff-tip">正数表示你补给对方，负数表示对方补给你</span>
      </div>

      <template #footer>
        <el-button @click="swapVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!swapForm.giveItemId" @click="submitSwap">发出换物请求</el-button>
      </template>
    </el-dialog>

    <!-- 卖家主页 -->
    <el-dialog v-model="sellerVisible" title="卖家主页" width="520px">
      <div v-if="seller" class="seller-page">
        <div class="sp-head">
          <el-avatar :size="54">{{ seller.nickname?.[0] }}</el-avatar>
          <div>
            <div class="sp-name">{{ seller.nickname }}</div>
            <div class="sp-sub muted">
              信用分 {{ seller.creditScore }} · 在售 {{ seller.onSaleCount }} 件 · 已成交 {{ seller.dealCount }} 单
            </div>
          </div>
        </div>
        <div class="sp-rating">
          <el-rate :model-value="seller.reviewAvg" disabled show-score score-template="{value} 分" />
          <span class="muted">{{ seller.reviewCount }} 条评价</span>
        </div>
        <div v-if="seller.reviews?.length" class="sp-reviews">
          <div v-for="(r, i) in seller.reviews" :key="i" class="sp-review">
            <div class="rv-head">
              <span>{{ r.fromNickname }}</span>
              <el-rate :model-value="r.score" disabled size="small" />
            </div>
            <p>{{ r.content || '默认好评' }}</p>
          </div>
        </div>
        <div v-else class="empty">还没有评价</div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Star, StarFilled, ArrowRight, ChatDotRound, Sort } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const item = ref(null)
const activeImg = ref('')
const orderVisible = ref(false)
const submitting = ref(false)
const sellerVisible = ref(false)
const seller = ref(null)

const form = ref({ meetPlace: '', meetTime: '', remark: '' })

const swapVisible = ref(false)
const candidates = ref([])
const swapForm = ref({ giveItemId: null, priceDiff: 0 })

const rentVisible = ref(false)
const renting = ref(false)
const rentForm = ref({ days: 3, meetPlace: '', meetTime: '', remark: '' })
const walletBalance = ref(null)
const rentTotal = computed(() => (Number(item.value?.rentPrice || 0) * (rentForm.value.days || 0)).toFixed(2))
const depositTotal = computed(() => Number(item.value?.depositAmount || 0).toFixed(2))
const grandTotal = computed(() => (Number(rentTotal.value) + Number(depositTotal.value)).toFixed(2))
const balanceEnough = computed(
  () => walletBalance.value != null && Number(walletBalance.value) >= Number(grandTotal.value)
)

async function loadWalletBalance() {
  try {
    const res = await api.wallet()
    walletBalance.value = Number(res.data.balance || 0)
  } catch {
    walletBalance.value = null
  }
}

function goWallet() {
  rentVisible.value = false
  router.push('/wallet')
}

const condMap = { 1: '全新', 2: '九成新', 3: '八成新', 4: '七成新及以下' }
const conditionText = computed(() => condMap[item.value?.conditionLevel] || '')

const statusMap = { 1: '待审核', 3: '已预定', 4: '已下架', 5: '已售出', 6: '审核未通过', 7: '租借中' }
const statusText = computed(() => statusMap[item.value?.status] || '')

function formatTime(t) {
  if (!t) return ''
  return String(t).replace('T', ' ').slice(0, 16)
}

async function load() {
  loading.value = true
  try {
    const res = await api.item(route.params.id)
    item.value = res.data
    activeImg.value = res.data.images?.[0] || ''
  } finally {
    loading.value = false
  }
}

async function toggleFav() {
  if (!userStore.isLogin) {
    router.push('/login')
    return
  }
  if (item.value.favorited) {
    await api.removeFavorite(item.value.itemId)
    item.value.favorited = false
  } else {
    await api.addFavorite(item.value.itemId)
    item.value.favorited = true
    ElMessage.success('已收藏')
  }
}

function openOrder() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法预定购买')
    return
  }
  if (userStore.user?.authStatus !== 2) {
    ElMessageBox.confirm('预定前需完成实名认证，是否现在去认证？', '需要实名认证', {
      confirmButtonText: '去认证',
      cancelButtonText: '稍后'
    })
      .then(() => router.push('/profile'))
      .catch(() => {})
    return
  }
  form.value = { meetPlace: '', meetTime: '', remark: '' }
  orderVisible.value = true
}

// 约定碰头时间不允许选今天以前的日期
function disabledPastDate(date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() < today.getTime()
}

async function submitOrder() {
  submitting.value = true
  try {
    const res = await api.createOrder({
      itemId: item.value.itemId,
      meetPlace: form.value.meetPlace?.trim() || undefined,
      meetTime: form.value.meetTime || undefined,
      bargainId: item.value.bargainId || undefined,
      remark: form.value.bargainId ? '按议价成交' : form.value.remark
    })
    orderVisible.value = false
    ElMessage.success('预定已提交，等待卖家确认')
    router.push(`/order/${res.data.orderId}`)
  } finally {
    submitting.value = false
  }
}

function openRent() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法租借')
    return
  }
  if (userStore.user?.authStatus !== 2) {
    ElMessageBox.confirm('租借前需完成实名认证，是否现在去认证？', '需要实名认证', {
      confirmButtonText: '去认证',
      cancelButtonText: '稍后'
    })
      .then(() => router.push('/profile'))
      .catch(() => {})
    return
  }
  rentForm.value = { days: 3, meetPlace: '', meetTime: '', remark: '' }
  loadWalletBalance()
  rentVisible.value = true
}

async function submitRent() {
  if (!rentForm.value.days || rentForm.value.days < 1) {
    ElMessage.warning('请选择租期')
    return
  }
  if (!balanceEnough.value) {
    ElMessage.warning('钱包余额不足，请先充值')
    return
  }
  renting.value = true
  try {
    const res = await api.rentOrder({
      itemId: item.value.itemId,
      days: rentForm.value.days,
      meetPlace: rentForm.value.meetPlace?.trim() || undefined,
      meetTime: rentForm.value.meetTime || undefined,
      remark: rentForm.value.remark
    })
    rentVisible.value = false
    ElMessage.success(`已在线支付 ¥${grandTotal.value}（租金 + 押金），等待卖家确认`)
    router.push(`/order/${res.data.orderId}`)
  } finally {
    renting.value = false
  }
}

async function openChat() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const res = await api.openChat({ itemId: item.value.itemId })
  router.push(`/chat/${res.data.sessionId}`)
}

async function openSwap() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法参与换物')
    return
  }
  const res = await api.swapCandidates(item.value.itemId)
  candidates.value = res.data.candidates || []
  swapForm.value = { giveItemId: null, priceDiff: 0 }
  swapVisible.value = true
  if (!candidates.value.length) {
    ElMessage.info('先发布一件闲置，才能参与以物换物')
  }
}

function pickCandidate(c) {
  swapForm.value.giveItemId = c.itemId
  swapForm.value.priceDiff = Number(c.suggestDiff || 0)
}

async function submitSwap() {
  await api.createSwap({
    wantItemId: item.value.itemId,
    giveItemId: swapForm.value.giveItemId,
    priceDiff: swapForm.value.priceDiff
  })
  swapVisible.value = false
  ElMessage.success('换物请求已发出，等待卖家回应')
}

async function report() {
  if (!userStore.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const { value } = await ElMessageBox.prompt('请简要说明举报理由', '举报物品', {
    confirmButtonText: '提交',
    cancelButtonText: '取消'
  })
  await api.reportTarget({ targetType: 'ITEM', targetId: item.value.itemId, reason: value })
  ElMessage.success('已提交，管理员会尽快核实')
}

async function showSeller() {
  sellerVisible.value = true
  const res = await api.userProfile(item.value.sellerId)
  seller.value = res.data
}

onMounted(load)
</script>

<style scoped>
.crumb {
  margin-bottom: 18px;
}

.detail {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 34px;
  align-items: start;
}

.main-img {
  position: relative;
  aspect-ratio: 4 / 3;
  border-radius: var(--radius);
  overflow: hidden;
  background: #edf1f0;
  box-shadow: var(--shadow);
}

.main-img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.no-img {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 64px;
  color: #cfdcd3;
  font-weight: 700;
}

.badge {
  position: absolute;
  left: 14px;
  top: 14px;
  background: rgba(90, 102, 115, 0.88);
  color: #fff;
  font-size: 12px;
  padding: 3px 12px;
  border-radius: 20px;
}

.thumbs {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}

.thumb {
  width: 74px;
  height: 74px;
  border-radius: 8px;
  overflow: hidden;
  border: 2px solid transparent;
  cursor: pointer;
  background: #edf1f0;
}

.thumb.on {
  border-color: var(--brand);
}

.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.info {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.title {
  font-size: 22px;
  line-height: 1.42;
  margin: 0;
  letter-spacing: -0.5px;
  font-weight: 700;
}

.meta-row {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12.5px;
  margin-top: -3px;
}

.cond {
  background: #edf1f0;
  padding: 2px 9px;
  border-radius: 4px;
  color: var(--ink-2);
  font-size: 12px;
}

.avail {
  font-size: 12.5px;
  color: #3f7d6e;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.avail::before {
  content: '';
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #3f7d6e;
  box-shadow: 0 0 0 3px rgba(63, 125, 110, 0.14);
}

.avail.off {
  color: var(--ink-3);
}

.avail.off::before {
  background: var(--ink-3);
  box-shadow: 0 0 0 3px rgba(138, 156, 153, 0.12);
}

/* 规格表：补上信息密度，避免右栏下半截空着 */
.spec {
  display: grid;
  grid-template-columns: 1fr 1fr;
  border: 1px solid var(--line);
  border-radius: 12px;
  overflow: hidden;
  background: #fbfdfc;
}

.spec-item {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 14px;
  font-size: 12.5px;
}

.spec-item:nth-child(odd) {
  border-right: 1px solid var(--line);
}

.spec-item:nth-child(-n + 2) {
  border-bottom: 1px solid var(--line);
}

.spec-item span {
  color: var(--ink-3);
  flex-shrink: 0;
}

.spec-item strong {
  font-weight: 600;
  color: var(--ink-2);
  text-align: right;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.price-box {
  background: linear-gradient(122deg, #f8f3e6, #fdfaf2 62%);
  border: 1px solid var(--gold-line);
  border-radius: 14px;
  padding: 15px 20px;
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.big-price {
  font-size: 33px;
  font-weight: 700;
  color: var(--gold-deep);
  line-height: 1;
  letter-spacing: -1px;
}

.big-price::before {
  content: '¥';
  font-size: 17px;
  margin-right: 3px;
  font-weight: 600;
}

.unit {
  font-size: 12.5px;
  color: var(--gold);
  margin-left: -2px;
}

.price-hint {
  margin-left: auto;
  font-size: 11.5px;
  color: #9a8250;
  background: rgba(255, 255, 255, 0.7);
  border-radius: 20px;
  padding: 3px 10px;
  align-self: center;
}

/* 议价成交：价格用森林绿，原价划掉 */
.bargain-box {
  background: linear-gradient(122deg, #eef4ef, #fbfaf4 62%);
  border-color: var(--glaze-mist);
}

.bargain-price {
  color: var(--glaze-dark);
}

.bargain-hint {
  color: var(--glaze-dark);
  background: var(--glaze-soft);
}

.bargain-hint s {
  color: var(--ink-3);
  text-decoration-thickness: 1px;
}

.d-bargain {
  margin-top: 3px;
  font-size: 11.5px;
}

.tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.seller-box {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 12px;
  cursor: pointer;
  transition: border-color 0.15s;
}

.seller-box:hover {
  border-color: var(--brand);
}

.seller-info {
  flex: 1;
}

.seller-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 14px;
}

.seller-sub {
  font-size: 12px;
  margin-top: 3px;
}

.arrow {
  color: var(--ink-3);
}

.actions {
  display: flex;
  gap: 10px;
}

.buy-btn {
  flex: 1;
  height: 46px;
  font-size: 16px;
  font-weight: 600;
}

.buy-btn.is-disabled,
.buy-btn.is-disabled:hover {
  background: #e6ebe9 !important;
  border-color: #e6ebe9 !important;
  color: #97a5a2 !important;
  box-shadow: none !important;
}

.own-tip {
  margin-bottom: 4px;
}

.report-line {
  text-align: right;
  margin-top: -6px;
}

.report-line :deep(.el-button) {
  font-size: 12px;
  color: var(--ink-3);
}

.swap-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 13px;
  padding-bottom: 12px;
  border-bottom: 1px dashed var(--line);
  margin-bottom: 12px;
}

.swap-head b {
  font-size: 14px;
}

.swap-price {
  margin-left: auto;
  color: var(--gold-deep);
  font-weight: 700;
}

.cand-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 260px;
  overflow-y: auto;
}

.cand {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 11px 13px;
  border: 1px solid var(--line);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.15s;
}

.cand:hover {
  border-color: var(--lake);
}

.cand.on {
  border-color: var(--brand);
  background: var(--glaze-soft);
}

.cand-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.cand-title {
  font-size: 13.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cand-price {
  font-size: 13px;
  color: var(--gold-deep);
  font-weight: 600;
  flex-shrink: 0;
}

.diff-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
  font-size: 12.5px;
}

.diff-tip {
  font-size: 11px;
}

.flow-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  color: var(--ink-3);
  flex-wrap: wrap;
  padding-top: 4px;
  border-top: 1px dashed var(--line);
  margin-top: 4px;
}

.flow-step {
  display: flex;
  align-items: center;
  gap: 4px;
}

.flow-step span {
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: var(--brand-light);
  color: var(--brand-dark);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
}

.flow-arrow {
  color: #d6d2c6;
}

.desc {
  margin-top: 32px;
}

.desc-text {
  margin: 0;
  line-height: 1.9;
  color: var(--ink-2);
  white-space: pre-wrap;
}

.dialog-item {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 12px;
  background: #fffdf8;
  border-radius: 10px;
  margin-bottom: 16px;
}

.dialog-item img {
  width: 62px;
  height: 62px;
  border-radius: 8px;
  object-fit: cover;
}

.d-title {
  font-weight: 600;
  margin-bottom: 4px;
}

.seller-page {
  padding: 4px 0;
}

.sp-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 14px;
}

.sp-name {
  font-size: 17px;
  font-weight: 700;
}

.sp-sub {
  font-size: 12.5px;
  margin-top: 3px;
}

.sp-rating {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
  font-size: 12.5px;
}

.sp-reviews {
  max-height: 320px;
  overflow-y: auto;
  margin-top: 10px;
}

.sp-review {
  padding: 10px 0;
  border-bottom: 1px dashed var(--line);
}

.rv-head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
}

.sp-review p {
  margin: 5px 0 0;
  font-size: 13px;
  color: var(--ink-2);
}

@media (max-width: 860px) {
  .detail {
    grid-template-columns: 1fr;
    gap: 22px;
  }
}

/* ---- 租借 ---- */
.rent-box {
  margin: 14px 0 16px;
  padding: 12px 14px;
  border-radius: 10px;
  background: #fdf7ea;
  border: 1px solid #efdcb6;
}

.rent-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
}

.rent-tag {
  font-size: 11.5px;
  font-weight: 600;
  color: #8c6b2f;
  background: #f4e3c1;
  border-radius: 4px;
  padding: 2px 7px;
}

.rent-price {
  font-size: 21px;
  font-weight: 700;
  color: #b0803a;
}

.rent-price em {
  font-style: normal;
  font-size: 12px;
  font-weight: 500;
  margin-left: 2px;
  color: var(--ink-2);
}

.rent-note {
  font-size: 12px;
  margin-top: 6px;
  line-height: 1.6;
}

.rent-btn {
  color: #8c6b2f;
  border-color: #d9bc82;
  background: #fdf7ea;
}

.rent-btn:hover {
  color: #6f5320;
  border-color: #b0803a;
  background: #f9eed8;
}

.rent-sum {
  margin: 4px 0 14px;
  padding: 12px 14px;
  border-radius: 8px;
  background: #f6f8f6;
  font-size: 13px;
}

.rs-row {
  display: flex;
  justify-content: space-between;
  padding: 3px 0;
}

.rs-total {
  border-top: 1px dashed #d8e0da;
  margin-top: 6px;
  padding-top: 8px;
  font-size: 14px;
  font-weight: 600;
}

.rs-total b {
  color: #b0803a;
  font-size: 17px;
}

.bal-ok {
  color: #2f6b4c;
  font-weight: 600;
}

.bal-low {
  color: #c0392b;
  font-weight: 600;
}

.bal-link {
  color: #b0803a;
  text-decoration: underline;
  cursor: pointer;
}
</style>
