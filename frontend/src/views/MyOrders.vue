<template>
  <div class="page">
    <div class="head">
      <div>
        <h1 class="page-title">我的订单</h1>
        <p class="page-desc">从预定、约地面交到验货签收，每一笔交易的进度都在这里</p>
      </div>
      <el-radio-group v-model="side" @change="reload">
        <el-radio-button value="buyer">我买到的</el-radio-button>
        <el-radio-button value="seller">我卖出的</el-radio-button>
      </el-radio-group>
    </div>

    <el-tabs v-model="statusTab" class="tabs" @tab-change="reload">
      <el-tab-pane label="全部" name="all" />
      <el-tab-pane label="待确认" name="0" />
      <el-tab-pane label="已预定" name="1" />
      <el-tab-pane label="待收货" name="2" />
      <el-tab-pane label="租借中" name="6" />
      <el-tab-pane label="待归还确认" name="7" />
      <el-tab-pane label="已完成" name="3" />
      <el-tab-pane label="已取消" name="4" />
    </el-tabs>

    <div v-loading="loading">
      <div v-if="orders.length" class="orders">
        <div v-for="o in orders" :key="o.orderId" class="order-card" @click="$router.push(`/order/${o.orderId}`)">
          <div class="oc-body">
            <img v-if="o.itemCover" :src="o.itemCover" class="cover" :alt="o.itemTitle" />
            <div v-else class="cover no-img">{{ o.itemTitle?.[0] }}</div>
            <div class="oc-info">
              <div class="oc-title-row">
                <span class="oc-title">{{ o.itemTitle }}</span>
                <el-tag :type="tagType(o.status)" effect="light" size="small" class="status">
                  {{ o.statusText }}
                </el-tag>
              </div>
              <div class="oc-sub">
                {{ side === 'buyer' ? '卖家' : '买家' }}：{{ o.counterpartNickname }}
                <span v-if="o.counterpartCredit" class="dot-sep">·</span>
                <span v-if="o.counterpartCredit">信用 {{ o.counterpartCredit }}</span>
                <span v-if="o.meetPlace || o.pointName" class="dot-sep">·</span>
                <span v-if="o.meetPlace || o.pointName">{{ o.meetPlace || o.pointName }}</span>
              </div>
            </div>
            <div class="oc-amount">
              <div class="price">{{ Number(o.amount).toFixed(2) }}</div>
            </div>
          </div>

          <div class="oc-foot">
            <span class="order-meta">
              <span class="order-no">{{ o.orderNo }}</span>
              <span class="time">{{ formatTime(o.createdAt) }}</span>
            </span>
            <div class="oc-actions" @click.stop>
              <!-- 卖家 -->
              <template v-if="side === 'seller'">
                <el-button v-if="o.status === 0" size="small" type="primary" @click="confirm(o)">确认预定</el-button>
                <el-button v-if="o.status === 0" size="small" @click="cancel(o)">拒绝</el-button>
                <el-button v-if="o.status === 1" size="small" type="primary" @click="$router.push(`/order/${o.orderId}`)">
                  登记交付
                </el-button>
              </template>
              <!-- 买家 -->
              <template v-else>
                <el-button v-if="o.status === 0 || o.status === 1" size="small" @click="cancel(o)">取消预定</el-button>
                <el-button v-if="o.status === 2" size="small" type="primary" @click="$router.push(`/order/${o.orderId}`)">
                  查看取件码
                </el-button>
                <el-button v-if="o.status === 6" size="small" type="primary" @click="$router.push(`/order/${o.orderId}`)">
                  去归还
                </el-button>
                <el-button v-if="o.status === 7" size="small" @click="$router.push(`/order/${o.orderId}`)">
                  等待卖家确认归还
                </el-button>
              </template>

              <el-button v-if="side === 'seller' && o.status === 7" size="small" type="primary" @click="$router.push(`/order/${o.orderId}`)">
                确认收回
              </el-button>

              <el-button v-if="o.status === 3 && !o.myScore" size="small" type="success" @click="openReview(o)">
                评价
              </el-button>
              <span v-if="o.status === 3 && o.myScore" class="rated muted">
                已评 {{ o.myScore }} 星
              </span>
              <el-button size="small" text @click="$router.push(`/order/${o.orderId}`)">详情</el-button>
            </div>
          </div>
        </div>
      </div>
      <div v-else-if="!loading" class="empty">
        <el-empty :description="side === 'buyer' ? '还没有买过东西' : '还没有卖出东西'" />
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

    <!-- 评价弹窗 -->
    <el-dialog v-model="reviewVisible" title="评价这次交易" width="420px">
      <div class="rv-target">
        评价对象：<strong>{{ current?.counterpartNickname }}</strong>
      </div>
      <el-form label-position="top">
        <el-form-item label="评分">
          <el-rate v-model="reviewScore" show-text :texts="['很差', '较差', '一般', '满意', '非常好']" />
        </el-form-item>
        <el-form-item label="评价内容">
          <el-input
            v-model="reviewContent"
            type="textarea"
            :rows="3"
            maxlength="300"
            show-word-limit
            placeholder="说说这次交易体验，帮助其他同学判断"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReview">提交评价</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'

const loading = ref(false)
const side = ref('buyer')
const statusTab = ref('all')
const orders = ref([])
const total = ref(0)
const page = ref(1)
const size = 10

const reviewVisible = ref(false)
const current = ref(null)
const reviewScore = ref(5)
const reviewContent = ref('')

function tagType(s) {
  return { 0: 'warning', 1: 'info', 2: 'primary', 3: 'success', 4: 'info', 5: 'danger', 6: 'primary', 7: 'warning' }[s] || 'info'
}

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : ''
}

async function load() {
  loading.value = true
  try {
    const res = await api.orders({
      side: side.value,
      status: statusTab.value === 'all' ? undefined : statusTab.value,
      page: page.value,
      size
    })
    orders.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

async function confirm(o) {
  await api.confirmOrder(o.orderId)
  ElMessage.success('已确认预定，请与买家约定地点碰头交付')
  load()
}

async function cancel(o) {
  const { value } = await ElMessageBox.prompt('请填写取消原因（选填）', '取消订单', {
    confirmButtonText: '确定取消',
    cancelButtonText: '返回',
    inputPlaceholder: '例如：临时改变主意'
  }).catch(() => ({ value: null }))
  if (value === null) return
  await api.cancelOrder(o.orderId, value || '')
  ElMessage.success('订单已取消')
  load()
}

function openReview(o) {
  current.value = o
  reviewScore.value = 5
  reviewContent.value = ''
  reviewVisible.value = true
}

async function submitReview() {
  await api.reviewOrder(current.value.orderId, {
    score: reviewScore.value,
    content: reviewContent.value
  })
  reviewVisible.value = false
  ElMessage.success('评价已提交，感谢反馈')
  load()
}

onMounted(load)
</script>

<style scoped>
.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 8px;
}

.tabs {
  margin-bottom: 6px;
}

.orders {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.order-card {
  background: #fff;
  border-radius: var(--radius);
  border: 1px solid var(--line);
  box-shadow: var(--shadow-sm);
  padding: 14px 18px 0;
  cursor: pointer;
  transition: box-shadow 0.18s var(--ease), border-color 0.18s var(--ease), transform 0.18s var(--ease);
}

.order-card:hover {
  box-shadow: var(--shadow-md);
  border-color: var(--glaze-mist);
  transform: translateY(-1px);
}

.oc-body {
  display: flex;
  gap: 14px;
  align-items: center;
  padding-bottom: 13px;
}

.cover {
  width: 62px;
  height: 62px;
  border-radius: 11px;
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

.oc-info {
  flex: 1;
  min-width: 0;
}

.oc-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.oc-title {
  font-weight: 600;
  font-size: 14.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status {
  flex-shrink: 0;
}

.oc-sub {
  font-size: 12.5px;
  color: var(--ink-3);
  margin-top: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dot-sep {
  margin: 0 5px;
  color: var(--shell);
}

.oc-amount {
  text-align: right;
  flex-shrink: 0;
  min-width: 88px;
}

.oc-amount .price {
  font-size: 19px;
  letter-spacing: -0.4px;
}

.oc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 9px 0 10px;
  border-top: 1px solid var(--line);
}

.order-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 11.5px;
  color: var(--ink-3);
  min-width: 0;
}

.order-no {
  font-family: ui-monospace, Menlo, monospace;
  letter-spacing: 0.2px;
  color: #98a7a4;
}

.time {
  position: relative;
  padding-left: 11px;
}

.time::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 1px;
  height: 9px;
  background: var(--shell);
}

.oc-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.rated {
  font-size: 12.5px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 26px;
}

.rv-target {
  margin-bottom: 16px;
  font-size: 13.5px;
  color: var(--ink-2);
}
</style>
