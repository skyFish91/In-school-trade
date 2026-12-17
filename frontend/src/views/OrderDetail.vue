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

        <!-- 租借中：等待买家归还 -->
        <div v-if="order.tradeType === 4 && order.status === 6" class="card info-card rent-card">
          <h2 class="section-title">租借中</h2>
          <p class="section-sub">
            租期 {{ order.rentDays }} 天（¥{{ money(order.rentPrice) }}/天） ｜ 起租日 {{ dateOnly(order.acceptedAt) }} ｜ 应还日期
            <b>{{ order.rentDueDate }}</b>
          </p>
          <el-alert
            v-if="isOverdue"
            type="error"
            :closable="false"
            show-icon
            :title="`已逾期 ${overdueDays} 天，归还时将按日租金从押金中扣除逾期费（封顶押金 ¥${money(order.depositAmount)}）`"
          />
          <el-alert
            v-else
            type="info"
            :closable="false"
            show-icon
            :title="`请于 ${order.rentDueDate} 前归还物品，归还并经卖家确认后押金 ¥${money(order.depositAmount)} 退回你的钱包余额`"
          />
          <div v-if="isBuyer" class="btn-row mt">
            <el-button type="primary" :loading="acting" @click="doApplyReturn">申请归还</el-button>
          </div>
          <p v-else class="muted mt">等待买家归还物品，归还时请当面验收后再确认收回</p>
        </div>

        <!-- 待归还确认 -->
        <div v-if="order.tradeType === 4 && order.status === 7" class="card info-card rent-card">
          <h2 class="section-title">买家申请归还</h2>
          <p class="section-sub">
            申请时间 {{ formatTime(order.returnAppliedAt) }} ｜ 应还日期 {{ order.rentDueDate }}
          </p>
          <el-alert
            v-if="isOverdue"
            type="warning"
            :closable="false"
            show-icon
            :title="`当前已逾期 ${overdueDays} 天，确认收回时将按日租金扣除逾期费（封顶押金 ¥${money(order.depositAmount)}）`"
          />
          <div v-if="isSeller" class="btn-row mt">
            <el-button type="primary" :loading="acting" @click="doConfirmReturn">确认收回并结算押金</el-button>
          </div>
          <p v-else class="muted mt">已通知卖家，请与卖家碰头归还物品并等待确认</p>
        </div>

        <!-- 面对面验货（买家 + 卖家已交付）：买家验货登记结论，卖家输码完成 -->
        <div v-if="isBuyer && order.status === 2" class="code-card">
          <div class="code-label">取件码（碰头凭证，请把码告知卖家，由卖家在平台输入完成交易）</div>
          <div class="code-digits">
            <span v-for="(d, i) in (order.pickupCode || '').split('')" :key="i" class="digit">{{ d }}</span>
          </div>
          <div class="code-meta">
            <span>约定碰头地点：<strong>{{ meetText }}</strong></span>
            <span v-if="order.meetTime">约定碰头时间：<strong>{{ formatTime(order.meetTime) }}</strong></span>
            <span>有效期至：{{ formatTime(order.codeExpireAt) }}</span>
          </div>
          <div class="code-tip">
            和卖家碰头后当面检查物品，选择验货结论。物品完好请选「完好」并把上方取件码告诉卖家，
            {{ order.tradeType === 4 ? '卖家输码确认后即起租' : '卖家输码确认后交易完成' }}。
          </div>

          <!-- 买家已登记验货完好：等待卖家输码 -->
          <div v-if="order.acceptStatus === 1" class="wait-seller">
            <el-alert type="success" :closable="false" show-icon
              title="你已登记验货完好，请把取件码告诉卖家，等待卖家在平台输入取件码完成交易" />
          </div>
          <template v-else>
            <el-divider />
            <div class="sign-actions">
              <el-button type="success" :loading="acting" @click="doPickup">
                物品完好，确认{{ order.tradeType === 4 ? '验货起租' : '验货完好' }}
              </el-button>
              <el-button type="warning" plain :loading="acting" @click="openRefuse(2)">质量问题，拒收</el-button>
              <el-button type="danger" plain :loading="acting" @click="openRefuse(3)">不想要了，拒收</el-button>
            </div>
            <div class="sign-hint">质量问题拒收对你无任何影响；单纯不想要而拒收，卖家可在事后给你一次差评</div>
          </template>
        </div>

        <!-- 拒收说明弹窗 -->
        <el-dialog v-model="refuseDialog" :title="refuseType === 2 ? '质量问题拒收' : '不想要了拒收'" width="90%">
          <p class="dialog-tip">
            {{ refuseType === 2
              ? '物品与描述不符或有破损，可直接拒收。本次拒收不会影响你的信用，物品将退回卖家。'
              : '确认要拒收吗？物品将退回卖家，卖家可以在事后对你评价一次差评（信用 -3）。' }}
          </p>
          <el-input v-model="refuseRemark" type="textarea" :rows="3" maxlength="255"
            show-word-limit placeholder="填写原因（选填）" />
          <template #footer>
            <el-button @click="refuseDialog = false">取消</el-button>
            <el-button type="primary" :loading="acting" @click="confirmRefuse">确认拒收</el-button>
          </template>
        </el-dialog>

        <!-- 卖家：买家拒收后可评价差评 -->
        <div v-if="isSeller && order.status === 4 && order.acceptStatus === 3" class="card info-card">
          <h2 class="section-title">买家拒收了这件物品</h2>
          <p class="section-sub">买家当面验货后表示不想要而拒收，物品已退回。你可以对买家评价一次差评。</p>
          <template v-if="order.reviewedBySeller !== 1">
            <el-rate v-model="refuseScore" :max="2" show-text :texts="['很差', '较差']" />
            <el-input v-model="refuseContent" type="textarea" :rows="2" maxlength="300"
              placeholder="评价说明（选填）" class="mt" />
            <el-button type="danger" class="mt" :loading="acting" @click="doRefuseReview">提交差评</el-button>
          </template>
          <el-result v-else icon="success" title="已评价" sub-title="你已对该买家评价过，信用已扣减" />
        </div>

        <!-- 卖家登记当面交付 -->
        <div v-if="isSeller && order.status === 1" class="card publish-box">
          <h2 class="section-title">登记当面交付</h2>
          <p class="section-sub">与买家约定地点和时间碰头，当面交付并拍一张现场照片留证，系统会生成取件码（碰头凭证）发送给买家</p>

          <el-form label-position="top" size="default">
            <el-form-item label="约定碰头地点（选填，交付前可补充或修改）">
              <el-input
                v-model="deliverForm.meetPlace"
                maxlength="100"
                placeholder="例如：图书馆门口 / 东区食堂一楼"
              />
            </el-form-item>

            <el-form-item label="约定碰头时间（选填，交付前可补充或修改）">
              <el-date-picker
                v-model="deliverForm.meetTime"
                type="datetime"
                value-format="YYYY-MM-DD HH:mm:ss"
                format="YYYY-MM-DD HH:mm"
                placeholder="选择大致碰头时间"
                style="width: 100%"
              />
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
                  <img :src="deliverForm.photoUrl" alt="交付照片" />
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
              确认交付并生成取件码
            </el-button>
          </el-form>
        </div>

        <!-- 卖家：已交付，等待买家验货 / 买家已验货完好后输码完成 -->
        <div v-if="isSeller && order.status === 2" class="card info-card">
          <h2 class="section-title">已交付，等待买家{{ order.tradeType === 4 ? '验货起租' : '验货签收' }}</h2>
          <p class="section-sub">
            约定碰头地点：{{ meetText }} ｜ 交付时间：{{ formatTime(order.deliveredAt) }}
          </p>
          <div class="seller-confirm-box">
            <el-alert
              v-if="order.acceptStatus === 1"
              type="success"
              :closable="false"
              show-icon
              title="买家已当面验货完好，请输入买家告知的取件码确认完成交易"
            />
            <el-alert
              v-else
              type="info"
              :closable="false"
              show-icon
              title="取件码已下发给买家，请与买家碰头。买家当面验货并确认「完好」后，在下方输入买家告知的取件码即可完成交易。"
            />
            <div class="seller-code-preview">
              <span class="muted">本次取件码（可与买家告知的核对）：</span>
              <strong>{{ order.pickupCode }}</strong>
            </div>
            <div class="pickup-form">
              <el-input
                v-model="inputCode"
                placeholder="输入 6 位取件码"
                maxlength="6"
                class="code-input"
                :disabled="order.acceptStatus !== 1"
              />
            </div>
            <el-button
              type="primary"
              :loading="acting"
              class="mt"
              :disabled="order.acceptStatus !== 1"
              @click="doSellerConfirm"
            >
              输入取件码，确认{{ order.tradeType === 4 ? '起租' : '完成交易' }}
            </el-button>
            <p v-if="order.acceptStatus !== 1" class="muted confirm-hint">
              买家尚未确认验货完好：买家在验货并选择「完好」后，此处即可输入取件码完成交易。
            </p>
          </div>
          <div v-if="order.deliveryPhoto" class="proof">
            <div class="muted proof-label">交付凭证</div>
            <img :src="order.deliveryPhoto" alt="交付凭证" />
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
            <span class="muted">{{ order.tradeType === 3 ? '差价金额' : order.tradeType === 4 ? '租金合计' : '成交金额' }}</span>
            <span class="price">{{ Number(order.amount).toFixed(2) }}</span>
          </div>
          <template v-if="order.tradeType === 4">
            <div class="sum-row">
              <span class="muted">租期</span>
              <span>{{ order.rentDays }} 天（¥{{ money(order.rentPrice) }}/天）</span>
            </div>
            <div class="sum-row">
              <span class="muted">押金</span>
              <span>¥ {{ money(order.depositAmount) }}</span>
            </div>
            <div v-if="order.payStatus === 1 || order.payStatus === 2" class="sum-row">
              <span class="muted">在线支付</span>
              <span>
                ¥ {{ money(Number(order.amount || 0) + Number(order.depositAmount || 0)) }}（余额支付）
                <em v-if="order.payStatus === 2" class="paid-back">已退回余额</em>
                <em v-else-if="order.status === 3" class="paid-back">已结算</em>
              </span>
            </div>
            <div v-if="order.rentDueDate" class="sum-row">
              <span class="muted">应归还日期</span>
              <span :class="{ 'overdue-text': isOverdue }">{{ order.rentDueDate }}{{ isOverdue ? `（已逾期 ${overdueDays} 天）` : '' }}</span>
            </div>
            <div v-if="order.overdueDays != null && order.status === 3" class="sum-row">
              <span class="muted">逾期费</span>
              <span>¥ {{ money(order.overdueFee) }}（{{ order.overdueDays > 0 ? `逾期 ${order.overdueDays} 天` : '按期归还' }}）</span>
            </div>
            <div v-if="order.depositRefund != null" class="sum-row">
              <span class="muted">退还押金</span>
              <span>¥ {{ money(order.depositRefund) }}<em v-if="order.status === 3" class="paid-back">已退回余额</em></span>
            </div>
          </template>
          <template v-if="isSeller && order.status === 3">
            <div class="sum-row">
              <span class="muted">平台服务费</span>
              <span>¥ {{ Number(order.commissionAmount || 0).toFixed(2) }}</span>
            </div>
            <div class="sum-row">
              <span class="muted">卖家实收</span>
              <span>¥ {{ Number(order.sellerIncome || 0).toFixed(2) }}</span>
            </div>
          </template>
          <div class="sum-row">
            <span class="muted">交易方式</span>
            <span>{{ order.tradeTypeText }}</span>
          </div>
          <div class="sum-row">
            <span class="muted">约定碰头地点</span>
            <span>{{ meetText }}</span>
          </div>
          <div v-if="order.meetTime" class="sum-row">
            <span class="muted">约定碰头时间</span>
            <span>{{ formatTime(order.meetTime) }}</span>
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
            v-if="isSeller && order.status === 2"
            class="op"
            :icon="Bell"
            @click="doUrge"
          >
            催买家签收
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
            v-if="[2, 3, 5, 6, 7].includes(order.status)"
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

  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft, CircleCheckFilled, CircleCloseFilled, Box, Clock, Plus,
  ChatDotRound, Bell, Warning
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
const inputCode = ref('')

const deliverForm = ref({ meetPlace: '', meetTime: '', photoUrl: '' })
const reviewScore = ref(5)
const reviewContent = ref('')

// 面对面验货签收
const refuseDialog = ref(false)
const refuseType = ref(2)          // 2 质量拒收 3 不想要拒收
const refuseRemark = ref('')
const refuseScore = ref(1)         // 卖家差评 1-2 星
const refuseContent = ref('')

const isBuyer = computed(() => order.value && userStore.user?.userId === order.value.buyerId)
const isSeller = computed(() => order.value && userStore.user?.userId === order.value.sellerId)
// 约定碰头地点：优先双方协商的新字段；历史订单回退到旧点位名
const meetText = computed(() => order.value?.meetPlace || order.value?.pointName || '双方当面协商')

const statusDesc = computed(() => {
  const o = order.value
  if (!o) return ''
  switch (o.status) {
    case 0:
      return isSeller.value ? '买家已提交预定，请尽快确认' : '已通知卖家，等待确认'
    case 1:
      return isSeller.value ? '请与买家约定地点和时间碰头，登记交付后生成取件码' : '卖家已确认，请与卖家协商碰头地点和时间'
    case 2:
      if (o.acceptStatus === 1) {
        return isSeller.value ? '买家已验货完好，请输码确认完成' : '你已验货完好，等待卖家输码完成交易'
      }
      return isSeller.value ? '已交付，等待买家当面验货' : '请与卖家碰头，当面验货后登记结论'
    case 3:
      if (o.tradeType === 4) {
        return isSeller.value
          ? '租借已完成，押金已退回买家余额，租金（扣除平台服务费）已结算到你的钱包'
          : '租借已完成，押金已退回你的钱包余额'
      }
      return '交易已完成，别忘了互相评价'
    case 5:
      return '订单异常，等待管理员仲裁处理'
    case 6:
      return isBuyer.value
        ? `租借中，请在 ${o.rentDueDate || '到期日'} 前归还物品`
        : '租借中，等待买家归还物品'
    case 7:
      return isSeller.value
        ? '买家已申请归还，请当面验收后确认收回'
        : '已申请归还，等待卖家确认收回'
    case 4: {
      let txt = '订单已取消'
      if (o.acceptStatus === 2) txt = '买家因质量问题拒收，物品已退回卖家（买家无影响）'
      if (o.acceptStatus === 3) txt = '买家不想要而拒收，物品已退回卖家'
      if (o.tradeType === 4 && o.payStatus === 2) txt += '；已在线支付的租金和押金已原路退回买家余额'
      return txt
    }
    default:
      return ''
  }
})

const overdueDays = computed(() => {
  const o = order.value
  if (!o || o.tradeType !== 4 || !o.rentDueDate) return 0
  if (![6, 7].includes(o.status)) return o.overdueDays || 0
  const due = new Date(String(o.rentDueDate) + 'T00:00:00')
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const diff = Math.floor((today - due) / 86400000)
  return diff > 0 ? diff : 0
})

const isOverdue = computed(() => overdueDays.value > 0)

function money(v) {
  return Number(v || 0).toFixed(2)
}

function dateOnly(t) {
  return t ? String(t).slice(0, 10) : '-'
}

async function doApplyReturn() {
  await ElMessageBox.confirm(
    `确认申请归还吗？请与卖家碰头归还物品，卖家确认收回后押金 ¥${money(order.value.depositAmount)} 退还（如有逾期将扣除逾期费）。`,
    '申请归还',
    { confirmButtonText: '确认归还', cancelButtonText: '再想想' }
  ).catch(() => 'cancel').then(async (r) => {
    if (r === 'cancel') return
    acting.value = true
    try {
      await api.applyReturn(order.value.orderId)
      ElMessage.success('已申请归还，等待卖家确认收回')
      await load()
    } finally {
      acting.value = false
    }
  })
}

async function doConfirmReturn() {
  await ElMessageBox.confirm(
    `确认已收回物品并完成租借吗？将按 ${order.value.rentDueDate} 计算是否逾期：租金 ¥${money(order.value.amount)} 扣除平台服务费后结算到你的钱包余额，押金 ¥${money(order.value.depositAmount)} 扣除逾期费后退回买家余额。`,
    '确认收回',
    { confirmButtonText: '确认收回', cancelButtonText: '取消' }
  ).catch(() => 'cancel').then(async (r) => {
    if (r === 'cancel') return
    acting.value = true
    try {
      await api.confirmReturn(order.value.orderId)
      ElMessage.success('已确认收回，租借完成')
      await load()
    } finally {
      acting.value = false
    }
  })
}

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

// 把后端 ISO 时间（2026-12-17T13:00:00）规整为 el-date-picker 的 value-format（yyyy-MM-dd HH:mm:ss），
// 避免用户不改动时间时把带 T 的字符串原样提交，导致后端 LocalDateTime 反序列化失败。
function normalizeTime(t) {
  if (!t) return ''
  const s = String(t).replace('T', ' ')
  return s.length > 19 ? s.slice(0, 19) : s
}

async function load() {
  loading.value = true
  try {
    const res = await api.order(route.params.id)
    order.value = res.data
    deliverForm.value.meetPlace = res.data.meetPlace || ''
    deliverForm.value.meetTime = normalizeTime(res.data.meetTime)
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
  if (!deliverForm.value.photoUrl) {
    ElMessage.warning('请上传现场照片')
    return
  }
  acting.value = true
  try {
    const res = await api.deliverOrder(order.value.orderId, {
      meetPlace: deliverForm.value.meetPlace?.trim() || undefined,
      meetTime: normalizeTime(deliverForm.value.meetTime) || undefined,
      photoUrl: deliverForm.value.photoUrl
    })
    ElMessage.success(`交付已登记，取件码 ${res.data.pickupCode} 已下发给买家`)
    await load()
  } finally {
    acting.value = false
  }
}

// 当面验货结论：1 完好签收 / 2 质量拒收 / 3 不想要拒收
// 买家验货不再输码；卖家输码由 doSellerConfirm 完成
async function submitPickup(result, remark) {
  acting.value = true
  try {
    await api.pickupOrder(order.value.orderId, {
      acceptResult: result,
      remark: remark || ''
    })
    if (result === 1) {
      ElMessage.success('已登记验货完好，请把取件码告诉卖家，由卖家输码完成交易')
    } else {
      ElMessage.success(result === 2 ? '已登记质量拒收，物品退回卖家，不影响你的信用' : '已登记拒收，物品退回卖家')
    }
    refuseDialog.value = false
    await load()
  } finally {
    acting.value = false
  }
}

function doPickup() {
  submitPickup(1, '')
}

function openRefuse(type) {
  refuseType.value = type
  refuseRemark.value = ''
  refuseDialog.value = true
}

function confirmRefuse() {
  submitPickup(refuseType.value, refuseRemark.value)
}

// 卖家输入买家告知的取件码，确认完成交易
function checkCode() {
  if (!inputCode.value || inputCode.value.length !== 6) {
    ElMessage.warning('请输入 6 位取件码')
    return false
  }
  return true
}

async function doSellerConfirm() {
  if (!checkCode()) return
  acting.value = true
  try {
    await api.sellerConfirm(order.value.orderId, { code: inputCode.value })
    ElMessage.success(order.value.tradeType === 4 ? '取件码确认成功，租借已开始' : '取件码确认成功，交易已完成')
    inputCode.value = ''
    await load()
  } finally {
    acting.value = false
  }
}

async function doRefuseReview() {
  acting.value = true
  try {
    await api.refuseReview(order.value.orderId, {
      score: refuseScore.value,
      content: refuseContent.value
    })
    ElMessage.success('差评已提交，买家信用 -3')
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
  // 后端 openSessionFor 的 buyerId 参数表示「会话中的买家是谁」，不是「我要联系的人」。
  // 因此无论当前登录者是买家还是卖家，都必须传订单的买家；
  // 卖家身份由后端根据 token(uid) 与物品 sellerId 自行判定。
  const res = await api.openChat({ itemId: order.value.itemId, buyerId: order.value.buyerId })
  router.push(`/chat/${res.data.sessionId}`)
}

async function doUrge() {
  await api.urgeOrder(order.value.orderId)
  ElMessage.success('已提醒买家尽快碰头签收')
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

onMounted(async () => {
  await load()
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
.wait-seller {
  margin-top: 12px;
}

.seller-confirm-box {
  margin-top: 14px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--card, #fff);
}

.seller-code-preview {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 12px 0 4px;
  font-size: 13px;
}

.seller-code-preview strong {
  font-size: 18px;
  letter-spacing: 2px;
  color: var(--ink);
}

.confirm-hint {
  margin: 10px 0 0;
  font-size: 12.5px;
  line-height: 1.6;
}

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

.sign-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 14px;
}

.sign-hint {
  margin-top: 12px;
  font-size: 12px;
  opacity: 0.78;
  line-height: 1.6;
}

.dialog-tip {
  margin: 0 0 14px;
  font-size: 13.5px;
  line-height: 1.7;
  color: #4a5a52;
}

.code-card :deep(.el-divider) {
  border-color: rgba(255, 255, 255, 0.2);
  margin: 18px 0;
}

/* 交付 */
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

.overdue-text {
  color: #c45656;
  font-weight: 600;
}

.paid-back {
  font-style: normal;
  font-size: 11px;
  color: #1f4635;
  background: rgba(47, 107, 76, 0.12);
  border-radius: 999px;
  padding: 1px 6px;
  margin-left: 4px;
}
</style>
