<template>
  <div class="page" v-loading="loading">
    <div v-if="isOther && data" class="page-head">
      <div>
        <h1 class="page-title">{{ data.nickname }} 的信用档案</h1>
        <p class="page-desc">来自交易的信用记录，仅用于展示与排序</p>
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

        <el-alert type="info" :closable="false" show-icon class="rule-tip"
                  title="信用分只用于展示与排序，不影响下单" />
      </aside>

      <!-- 右：流水与评价 -->
      <div class="main">
        <div class="card">
          <div class="c-head">
            <h2 class="section-title">信用变动</h2>
            <span class="muted">完成交易 +3 · 五星 +5 · 四星 +2 · 差评 / 取消 -2 ~ -3</span>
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
import { api } from '../api'

const route = useRoute()
const data = ref(null)
const loading = ref(false)
const isOther = computed(() => !!route.params.id)

const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')
const sourceText = (s) =>
  ({ ORDER: '交易', REVIEW: '评价', TICKET: '工单', ADMIN: '管理员' }[s] || '系统')

async function load() {
  loading.value = true
  data.value = null
  try {
    const res = route.params.id ? await api.userCredit(route.params.id) : await api.myCredit()
    data.value = res.data
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => route.params.id, load)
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
