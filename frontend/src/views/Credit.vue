<template>
  <div class="page" v-loading="loading">
    <div v-if="isOther && data" class="page-head">
      <div>
        <h1 class="page-title">{{ data.nickname }} 的信用档案</h1>
        <p class="page-desc">交易、评价与签到都会影响信用分；低于 60 分将限制发布与下单</p>
      </div>
      <el-button @click="$router.back()">返回</el-button>
    </div>

    <div v-if="data" class="layout">
      <!-- 左：分数卡 -->
      <aside class="side card">
        <div class="side-head">
          <el-avatar :size="52">{{ data.nickname?.[0] }}</el-avatar>
          <div>
            <div class="s-name">{{ data.nickname }}</div>
            <div class="s-level">{{ data.levelText }}信用</div>
          </div>
        </div>

        <div class="score-ring">
          <el-progress
            type="dashboard"
            :percentage="Math.min(100, Math.round((data.creditScore / 150) * 100))"
            :width="150"
            :stroke-width="10"
            color="#1b3a2f"
          >
            <template #default>
              <div class="score-num">{{ data.creditScore }}</div>
              <div class="score-cap muted">信用分</div>
            </template>
          </el-progress>
        </div>

        <p v-if="data.nextLevelScore" class="next">
          再得 <b>{{ data.nextLevelScore - data.creditScore }}</b> 分可升至下一等级
        </p>
        <p v-else class="next">已是最优等级，继续保持</p>

        <!-- 每日签到：每天 +1 分，连签满 7 天额外 +1 分，达到 100 分后不再加分（仅本人可见） -->
        <div v-if="!isOther && data.checkin" class="checkin-box">
          <div class="ci-head">
            <span class="ci-title">每日签到</span>
            <span v-if="data.checkin.streak > 0" class="ci-streak">已连续 {{ data.checkin.streak }} 天</span>
          </div>
          <p class="ci-tip">
            签到 +{{ data.checkin.dailyDelta }} 分，连续满 {{ data.checkin.bonusDays }} 天当天额外 +{{ data.checkin.bonus }} 分；
            信用分达到 {{ data.checkin.capScore }} 分后签到不再加分，仅保留连续签到记录
          </p>
          <el-button
            class="ci-btn"
            :type="data.checkin.checkedToday ? 'info' : 'primary'"
            :plain="data.checkin.checkedToday"
            :loading="checking"
            :disabled="data.checkin.checkedToday"
            @click="doCheckin"
          >
            {{ data.checkin.checkedToday ? '今日已签到，明天再来'
              : (data.checkin.atCap ? '立即签到（已达加分上限，仅记录签到）' : `立即签到 +${data.checkin.dailyDelta} 分`) }}
          </el-button>
          <p v-if="data.checkin.atCap" class="ci-cap">
            当前 {{ data.creditScore }} 分，已达签到加分上限（{{ data.checkin.capScore }} 分）：继续签到不再加分，信用分需通过按时履约与好评积累
          </p>
          <p v-if="data.restricted" class="ci-recover">
            还需 <b>{{ data.checkin.needScore }}</b> 分恢复交易权限，约 {{ data.checkin.daysToRecover }} 天
          </p>
        </div>

        <div class="stats">
          <div class="st">
            <b>{{ data.stats.finishedAsBuyer }}</b>
            <span>买入成交</span>
          </div>
          <div class="st">
            <b>{{ data.stats.finishedAsSeller }}</b>
            <span>卖出成交</span>
          </div>
          <div class="st">
            <b>{{ data.stats.avgScore || '-' }}</b>
            <span>平均评分</span>
          </div>
          <div class="st">
            <b>{{ data.stats.goodRate ?? '-' }}<i v-if="data.stats.goodRate !== null">%</i></b>
            <span>好评率</span>
          </div>
        </div>

        <el-alert v-if="data.restricted" type="error" :closable="false" show-icon class="rule-tip"
                  :title="`信用分低于 ${data.restrictScore} 分，已限制发布闲置与下单购买`"
                  :description="`在售物品已暂时下架；每天签到 +${data.checkin.dailyDelta} 分，恢复到 ${data.restrictScore} 分后可重新上架并下单。`" />
        <el-alert v-else type="info" :closable="false" show-icon class="rule-tip"
                  :title="`信用分低于 ${data.restrictScore} 分将限制发布闲置与下单购买，可通过每日签到恢复`" />
      </aside>

      <!-- 右：流水与评价 -->
      <div class="main">
        <div class="card">
          <div class="c-head">
            <h2 class="section-title">信用变动</h2>
            <span class="muted">完成交易 +3 · 五星 +5 · 四星 +2 · 差评 / 取消 -2 ~ -3 · 签到 +{{ data.checkin?.dailyDelta ?? 1 }}</span>
          </div>
          <div v-if="data.records?.length" class="timeline">
            <div v-for="r in data.records" :key="r.recordId" class="tl-row">
              <span class="tl-dot" :class="r.delta > 0 ? 'up' : 'down'" />
              <div class="tl-body">
                <div class="tl-title">
                  {{ r.reason }}
                  <span class="tl-src muted">{{ sourceText(r.sourceType) }}</span>
                </div>
                <div class="tl-time muted">{{ fmt(r.createdAt) }}</div>
              </div>
              <div class="tl-delta" :class="r.delta > 0 ? 'up' : 'down'">
                {{ r.delta > 0 ? '+' : '' }}{{ r.delta }}
                <span class="after muted">→ {{ r.scoreAfter }}</span>
              </div>
            </div>
          </div>
          <div v-else class="empty">还没有信用变动记录，完成第一笔交易就会有了</div>
        </div>

        <div class="card reviews">
          <div class="c-head">
            <h2 class="section-title">收到的评价</h2>
            <span class="muted">共 {{ data.stats.reviewCount }} 条</span>
          </div>
          <div v-if="data.reviews?.length" class="rv-list">
            <div v-for="r in data.reviews" :key="r.reviewId" class="rv">
              <div class="rv-head">
                <span class="rv-from">{{ r.fromNickname }}</span>
                <el-rate :model-value="r.score" disabled size="small" />
                <span class="rv-time muted">{{ fmt(r.createdAt) }}</span>
              </div>
              <p class="rv-content">{{ r.content || '默认好评' }}</p>
            </div>
          </div>
          <div v-else class="empty">还没有收到评价</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const route = useRoute()
const data = ref(null)
const loading = ref(false)
const checking = ref(false)
const isOther = computed(() => !!route.params.id)

const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')
const sourceText = (s) =>
  ({ ORDER: '交易', REVIEW: '评价', TICKET: '工单', ADMIN: '管理员', CHECKIN: '签到' }[s] || '系统')

async function load(silent = false) {
  loading.value = true
  if (!silent) data.value = null
  try {
    const res = route.params.id ? await api.userCredit(route.params.id) : await api.myCredit()
    data.value = res.data
  } finally {
    loading.value = false
  }
}

async function doCheckin() {
  if (checking.value || data.value?.checkin?.checkedToday) return
  checking.value = true
  try {
    const res = await api.checkin()
    const d = res.data || {}
    const parts = []
    if (d.delta > 0) {
      parts.push(`签到成功，信用分 +${d.delta}`)
      if (d.bonus) parts.push(`连续签到 ${d.streak} 天额外 +${d.bonus}`)
    } else {
      parts.push(`签到成功，已达签到加分上限（${d.capScore ?? 100} 分），本次不再加分`)
    }
    if (d.restricted) parts.push(`还差 ${d.needScore} 分恢复交易权限`)
    else parts.push('发布与下单权限正常')
    ElMessage.success(parts.join('，'))
    await load(true)
  } finally {
    checking.value = false
  }
}

onMounted(() => load())
watch(() => route.params.id, () => load())
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.side {
  padding: 22px;
  text-align: center;
}

.side-head {
  display: flex;
  align-items: center;
  gap: 12px;
  text-align: left;
  margin-bottom: 6px;
}

.s-name {
  font-size: 16px;
  font-weight: 700;
}

.s-level {
  font-size: 12px;
  color: var(--gold-deep);
  margin-top: 2px;
}

.score-ring {
  display: flex;
  justify-content: center;
  margin: 10px 0 2px;
}

.score-num {
  font-size: 30px;
  font-weight: 700;
  color: var(--ink);
  line-height: 1.1;
}

.score-cap {
  font-size: 11px;
  letter-spacing: 1px;
}

.next {
  font-size: 12px;
  color: var(--ink-2);
  margin: 0 0 14px;
}

.next b {
  color: var(--gold-deep);
}

.stats {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  padding: 14px 0;
  border-top: 1px solid var(--line);
}

.st {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.st b {
  font-size: 18px;
  color: var(--ink);
}

.st b i {
  font-size: 11px;
  font-style: normal;
}

.st span {
  font-size: 11.5px;
  color: var(--ink-3);
}

.rule-tip {
  margin-top: 6px;
  text-align: left;
}

.checkin-box {
  margin: 0 0 14px;
  padding: 12px 12px 10px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  text-align: left;
  background: rgba(161, 134, 79, 0.04);
}

.ci-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.ci-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ink);
}

.ci-streak {
  font-size: 11.5px;
  color: var(--gold-deep);
}

.ci-tip {
  margin: 6px 0 8px;
  font-size: 11.5px;
  color: var(--ink-3);
  line-height: 1.5;
}

.ci-btn {
  width: 100%;
}

.ci-cap {
  margin: 8px 0 0;
  font-size: 11.5px;
  color: var(--ink-3);
  line-height: 1.5;
}

.ci-recover {
  margin: 8px 0 0;
  font-size: 11.5px;
  color: #b06a5a;
}

.ci-recover b {
  font-size: 13px;
}

.main {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.main .card {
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
  padding: 10px 0;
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
}

.tl-title {
  font-size: 13.5px;
  color: var(--ink);
}

.tl-src {
  font-size: 11px;
  margin-left: 6px;
}

.tl-time {
  font-size: 11px;
  margin-top: 2px;
}

.tl-delta {
  font-size: 15px;
  font-weight: 700;
  flex-shrink: 0;
}

.tl-delta.up {
  color: var(--glaze);
}

.tl-delta.down {
  color: #b06a5a;
}

.tl-delta .after {
  font-size: 11px;
  font-weight: 400;
}

.rv-list {
  display: flex;
  flex-direction: column;
}

.rv {
  padding: 12px 0;
  border-bottom: 1px dashed var(--line);
}

.rv:last-child {
  border-bottom: none;
}

.rv-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.rv-from {
  font-size: 13px;
  font-weight: 600;
}

.rv-time {
  margin-left: auto;
  font-size: 11px;
}

.rv-content {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.7;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
