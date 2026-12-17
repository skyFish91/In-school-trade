<template>
  <div class="home">
    <!-- ============ Hero ============ -->
    <section class="hero">
      <div class="hero-canvas">
        <img class="hero-bg" src="/img/hero-books.jpg" alt="" />
        <div class="hero-veil"></div>

        <div class="hero-inner">
          <h1 class="hero-title">闲置<br />也值得被认真对待</h1>
          <p class="hero-sub">— 让闲置在校园里焕发新生，连接每一次心动 —</p>

          <div class="hero-search">
            <input
              v-model="heroKeyword"
              class="hs-input"
              placeholder="搜教材、数码、生活用品…"
              @keyup.enter="doHeroSearch"
            />
            <button class="hs-btn" aria-label="搜索" @click="doHeroSearch">
              <el-icon><Search /></el-icon>
            </button>
          </div>
        </div>
      </div>

      <div class="hero-stats">
        <div v-for="s in statCards" :key="s.label" class="stat">
          <div class="stat-value">
            {{ s.value }}<span class="stat-unit">{{ s.suffix }}</span>
          </div>
          <div class="stat-label">{{ s.label }}</div>
        </div>
      </div>
    </section>

    <!-- ============ 公告 ============ -->
    <div v-if="announcements.length" class="notice">
      <span class="dot"></span>
      <span class="notice-text">{{ announcements[0].title }}：{{ announcements[0].content }}</span>
    </div>

    <!-- ============ 交易流程 ============ -->
    <section v-if="!query.keyword" class="flow">
      <header class="sec-head">
        <div class="sh-left">
          <p class="eyebrow">HOW IT WORKS</p>
          <h2 class="h2">四步走完一次校园交易</h2>
        </div>
        <p class="sec-note">全流程线上留痕，不用加陌生人微信，也不用当面点钱。</p>
      </header>

      <ol class="flow-steps">
        <li v-for="(s, i) in flowSteps" :key="s.title" class="flow-step">
          <span class="fs-no">{{ String(i + 1).padStart(2, '0') }}</span>
          <h3 class="fs-title">{{ s.title }}</h3>
          <p class="fs-desc">{{ s.desc }}</p>
        </li>
      </ol>
    </section>

    <!-- ============ 浏览区 ============ -->
    <section class="browse">
      <header class="browse-head">
        <div class="bh-left">
          <p class="eyebrow">{{ query.keyword ? 'SEARCH RESULT' : 'BROWSE ALL' }}</p>
          <h2 class="h2">
            {{
              query.rentOnly
                ? '可租借的闲置，按天用更划算'
                : query.keyword
                  ? `「${query.keyword}」的搜索结果`
                  : '今天有什么好东西'
            }}
          </h2>
          <p class="bh-sub">
            {{
              query.rentOnly
                ? `找到 ${total} 件可租借闲置`
                : query.keyword
                  ? `找到 ${total} 件相关闲置`
                  : `${total} 件闲置正在等待新主人`
            }}
          </p>
        </div>
        <div class="sort">
          <button
            v-for="s in sorts"
            :key="s.value"
            class="sort-btn"
            :class="{ on: query.sort === s.value }"
            @click="pickSort(s.value)"
          >
            {{ s.label }}
          </button>
        </div>
      </header>

      <div class="cats">
        <button class="cat" :class="{ on: !query.categoryId }" @click="pickCategory(null)">全部</button>
        <button
          v-for="c in categories"
          :key="c.categoryId"
          class="cat"
          :class="{ on: query.categoryId === c.categoryId }"
          @click="pickCategory(c.categoryId)"
        >
          {{ c.name }}
        </button>
        <button class="cat cat-rent" :class="{ on: query.rentOnly }" @click="toggleRent">
          <el-icon><Timer /></el-icon> 可租借
        </button>
      </div>

      <div v-if="subCategories.length" class="subcats">
        <button
          v-for="s in subCategories"
          :key="s.categoryId"
          class="subcat"
          :class="{ on: query.categoryId === s.categoryId }"
          @click="pickCategory(s.categoryId)"
        >
          {{ s.name }}
        </button>
      </div>

      <div v-loading="loading" class="items-wrap">
        <div v-if="items.length" class="grid-items">
          <ItemCard v-for="it in items" :key="it.itemId" :item="it" />
        </div>
        <div v-else-if="!loading" class="empty">
          <el-empty description="这里还没有闲置，换个分类看看？" />
        </div>
      </div>

      <div v-if="total > query.size" class="pager">
        <el-pagination
          v-model:current-page="query.page"
          :page-size="query.size"
          :total="total"
          layout="prev, pager, next"
          background
          @current-change="load"
        />
      </div>
    </section>

    <!-- ============ 求购广场精选 ============ -->
    <section v-if="demands.length" class="wanted">
      <header class="sec-head">
        <div class="sh-left">
          <p class="eyebrow">WANTED</p>
          <h2 class="h2">找不到想要的？大家正在求这些</h2>
        </div>
        <router-link to="/demands" class="sec-more">去求购广场 →</router-link>
      </header>

      <div class="wanted-grid">
        <router-link
          v-for="d in demands"
          :key="d.demandId"
          to="/demands"
          class="wanted-card"
        >
          <div class="wc-top">
            <span class="wc-budget">¥{{ money(d.budgetMin) }} – {{ money(d.budgetMax) }}</span>
            <span class="wc-status">{{ d.statusText }}</span>
          </div>
          <h3 class="wc-title">{{ d.title }}</h3>
          <p class="wc-desc">{{ d.description || '暂时没有补充说明' }}</p>
          <div class="wc-foot">
            <span class="wc-buyer">{{ d.buyerNickname }}</span>
            <span class="wc-credit">信用 {{ d.buyerCredit }}</span>
          </div>
        </router-link>

        <router-link to="/demands" class="wanted-card wanted-post">
          <span class="wp-plus">＋</span>
          <span class="wp-text">我也要求一个</span>
          <span class="wp-sub">写下想要的东西，让卖家来找你</span>
        </router-link>
      </div>
    </section>

    <!-- ============ 碰头约定 & 平台保障 ============ -->
    <section class="network">
      <header class="sec-head">
        <div class="sh-left">
          <p class="eyebrow">MEETUP &amp; GUARANTEE</p>
          <h2 class="h2">碰头地点你们定，当面验货更放心</h2>
        </div>
        <p class="sec-note">碰头地点由双方自行约定：校内任意地点都可以，当面验货、当面签收，全程留痕。</p>
      </header>

      <div class="net-body">
        <div class="net-points">
          <div class="point-row">
            <span class="pr-badge">约</span>
            <div class="pr-main">
              <div class="pr-name">地点双方协商</div>
              <div class="pr-meta">下单时可填约定碰头地点，也可以直接在聊天里商量</div>
            </div>
            <span class="pr-tag">自由</span>
          </div>
          <div class="point-row">
            <span class="pr-badge">验</span>
            <div class="pr-main">
              <div class="pr-name">碰头先验货</div>
              <div class="pr-meta">拿到物品当面检查，满意再签收，不符合可当场拒收</div>
            </div>
            <span class="pr-tag">当面</span>
          </div>
          <div class="point-row">
            <span class="pr-badge">码</span>
            <div class="pr-main">
              <div class="pr-name">凭码确认交付</div>
              <div class="pr-meta">取件码只作碰头凭证，买家输入并验货签收后订单才完成</div>
            </div>
            <span class="pr-tag">留痕</span>
          </div>
        </div>

        <ul class="net-guards">
          <li v-for="g in guards" :key="g.title" class="guard">
            <el-icon class="guard-ico"><component :is="g.icon" /></el-icon>
            <div>
              <h4>{{ g.title }}</h4>
              <p>{{ g.desc }}</p>
            </div>
          </li>
        </ul>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search, Lock, CircleCheck, ChatLineRound, Clock, Timer } from '@element-plus/icons-vue'
import { api } from '../api'
import ItemCard from './ItemCard.vue'

/* 森林绿主题已是全站默认（见 main.css :root），无需再挂换肤类 */

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const items = ref([])
const total = ref(0)
const categories = ref([])
const announcements = ref([])
const stats = ref({})
const demands = ref([])
const heroKeyword = ref(route.query.keyword || '')

const flowSteps = [
  { title: '浏览与议价', desc: '按分类逛，或在站内直接砍价，价格谈拢再下单。' },
  { title: '下单预锁', desc: '下单即锁定物品，卖家无法再卖给别人，避免一物二卖。' },
  { title: '当面交付', desc: '买卖双方约定时间地点碰头，卖家当面交付物品，拍一张现场照留证。' },
  { title: '验货签收', desc: '买家当面验货，凭 6 位取件码确认签收，互评后信用分同步更新。' }
]

const guards = [
  { icon: Lock, title: '平台内成交流转', desc: '订单、取件码、互评全部留痕，纠纷可查。' },
  { icon: CircleCheck, title: '实名与信用双约束', desc: '实名通过才能发布，信用分低于阈值会受限。' },
  { icon: ChatLineRound, title: '工单与举报兜底', desc: '物品与描述不符、超时未交付，都可提工单。' },
  { icon: Clock, title: '超时自动提醒', desc: '超过约定时间未签收，系统提醒双方并进入待处理。' }
]

function money(v) {
  const n = Number(v)
  if (!Number.isFinite(n)) return '—'
  return Number.isInteger(n) ? n : n.toFixed(0)
}

const query = reactive({
  categoryId: null,
  keyword: '',
  sort: 'new',
  rentOnly: false,
  page: 1,
  size: 12
})

const statCards = computed(() => [
  { value: stats.value.onSale ?? 0, label: '在售闲置', suffix: '件' },
  { value: stats.value.dealCount ?? 0, label: '累计成交', suffix: '单' },
  { value: stats.value.userCount ?? 0, label: '注册同学', suffix: '位' },
  { value: stats.value.rentCount ?? 0, label: '可租借', suffix: '件' }
])

const subCategories = computed(() => {
  if (!query.categoryId) return []
  const root = categories.value.find(
    (c) => c.categoryId === query.categoryId || (c.children || []).some((s) => s.categoryId === query.categoryId)
  )
  if (!root) return []
  if (root.categoryId === query.categoryId) {
    return root.children || []
  }
  return []
})

async function load() {
  loading.value = true
  try {
    const res = await api.items({
      categoryId: query.categoryId,
      keyword: query.keyword || undefined,
      sort: query.sort,
      rentOnly: query.rentOnly || undefined,
      page: query.page,
      size: query.size
    })
    items.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

const sorts = [
  { value: 'new', label: '最新' },
  { value: 'hot', label: '最热' },
  { value: 'price_asc', label: '低价优先' },
  { value: 'price_desc', label: '高价优先' }
]

function pickSort(v) {
  query.sort = v
  query.page = 1
  load()
}

function pickCategory(id) {
  query.categoryId = id
  query.page = 1
  load()
}

function toggleRent() {
  query.rentOnly = !query.rentOnly
  query.categoryId = null
  query.page = 1
  load()
}

function doHeroSearch() {
  const kw = heroKeyword.value.trim()
  if (kw === (route.query.keyword || '')) {
    query.keyword = kw
    query.page = 1
    load()
  } else {
    router.push({ path: '/', query: kw ? { keyword: kw } : {} })
  }
}

function syncFromRoute() {
  const kw = route.query.keyword || ''
  heroKeyword.value = kw
  query.keyword = kw
  query.page = 1
  load()
}

watch(() => route.query.keyword, syncFromRoute)

onMounted(async () => {
  query.keyword = route.query.keyword || ''
  try {
    const [c, a, s] = await Promise.all([
      api.categories(),
      api.announcements(),
      api.publicStats().catch(() => ({ data: {} }))
    ])
    categories.value = c.data
    announcements.value = a.data
    stats.value = s.data || {}
  } catch {
    /* ignore */
  }
  // 首页的两块补充内容互不依赖，失败不影响主列表
  api.demands({ page: 1, size: 8 })
    .then((r) => {
      const list = (r.data && r.data.list) || []
      demands.value = list.filter((d) => d.status === 0).slice(0, 3)
    })
    .catch(() => {})
  load()
})
</script>

<style scoped>
.home {
  max-width: 1240px;
  margin: 0 auto;
  padding: 0 24px 72px;
}

/* ---------------- Hero（与效果图一致：通栏、方角、贴住顶栏） ---------------- */
.hero {
  position: relative;
  margin: 0 -24px 54px;
}

.hero-canvas {
  position: relative;
  height: 400px;
  overflow: hidden;
}

.hero-bg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center 42%;
  filter: saturate(1.04) contrast(1.02) brightness(1.02);
}

/* 森林绿罩：左侧压深托住白字，向右渐透露出暖光书堆，底部轻压一层收住画面 */
.hero-veil {
  position: absolute;
  inset: 0;
  background:
    linear-gradient(
      90deg,
      #16352a 0%,
      #1a3e30 22%,
      rgba(24, 60, 46, 0.9) 36%,
      rgba(22, 55, 42, 0.52) 50%,
      rgba(20, 50, 38, 0.14) 64%,
      rgba(18, 45, 34, 0) 78%,
      rgba(16, 41, 31, 0.06) 100%
    ),
    linear-gradient(180deg, rgba(14, 36, 28, 0.14) 0%, rgba(14, 36, 28, 0) 40%, rgba(10, 29, 22, 0.3) 100%);
}

.hero-inner {
  position: relative;
  z-index: 1;
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 0 60px 26px;
  max-width: 800px;
}

.hero-title {
  margin: 0 0 16px;
  font-size: 58px;
  line-height: 1.14;
  font-weight: 800;
  color: #fdfbf6;
  letter-spacing: -2px;
  text-shadow: 0 4px 34px rgba(6, 18, 14, 0.4);
}

.hero-sub {
  margin: 0 0 28px;
  font-size: 13.5px;
  letter-spacing: 0.4px;
  color: rgba(255, 253, 248, 0.74);
}

.hero-search {
  display: flex;
  align-items: center;
  width: 100%;
  max-width: 420px;
  height: 54px;
  background: #fffdf8;
  border-radius: 999px;
  padding: 0 6px 0 22px;
  box-shadow: 0 14px 34px rgba(6, 18, 14, 0.26);
  transition: box-shadow 0.22s var(--ease);
}

.hero-search:focus-within {
  box-shadow: 0 16px 38px rgba(6, 18, 14, 0.3), 0 0 0 3px rgba(255, 253, 248, 0.28);
}

.hs-icon {
  font-size: 17px;
  color: var(--ink-3);
  flex-shrink: 0;
}

.hs-input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14.5px;
  color: var(--ink);
  padding: 0 14px 0 2px;
  font-family: inherit;
}

.hs-input::placeholder {
  color: var(--ink-3);
}

.hs-btn {
  flex-shrink: 0;
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: var(--glaze-dark);
  color: #fffdf8;
  font-size: 17px;
  cursor: pointer;
  transition: background 0.16s var(--ease), transform 0.16s var(--ease);
}

.hs-btn:hover {
  background: var(--glaze-deep);
  transform: scale(1.04);
}

/* ---------------- 统计卡（压在 Hero 右下角的毛玻璃浮卡） ---------------- */
.hero-stats {
  position: absolute;
  z-index: 2;
  right: 36px;
  bottom: -32px;
  display: flex;
  gap: 12px;
}

.stat {
  min-width: 152px;
  padding: 15px 20px 13px;
  border-radius: 12px;
  background: rgba(16, 45, 34, 0.42);
  -webkit-backdrop-filter: blur(16px) saturate(130%);
  backdrop-filter: blur(16px) saturate(130%);
  border: 1px solid rgba(255, 253, 248, 0.24);
  box-shadow: 0 8px 24px rgba(6, 20, 14, 0.16);
  text-align: center;
  transition: transform 0.22s var(--ease), background 0.22s var(--ease);
}

.stat:hover {
  transform: translateY(-3px);
  background: rgba(16, 45, 34, 0.54);
}

.stat-value {
  font-size: 30px;
  font-weight: 700;
  color: #fdfbf6;
  line-height: 1.1;
  letter-spacing: -0.6px;
  font-variant-numeric: tabular-nums;
}

.stat-unit {
  font-size: 12.5px;
  font-weight: 500;
  color: rgba(255, 253, 248, 0.62);
  margin-left: 3px;
  letter-spacing: 0;
}

.stat-label {
  margin-top: 5px;
  font-size: 12px;
  letter-spacing: 0.3px;
  color: rgba(255, 253, 248, 0.66);
}

/* ---------------- 公告 ---------------- */
.notice {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 26px 0 0;
  padding: 11px 18px;
  border-radius: 12px;
  background: #faf6ec;
  font-size: 13px;
  color: #7a5c28;
}

.dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--gold);
  flex-shrink: 0;
}

.notice-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------------- 浏览区 ---------------- */
.browse {
  margin-top: 54px;
}

.browse-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  flex-wrap: wrap;
  margin-bottom: 22px;
}

.eyebrow {
  margin: 0 0 8px;
  font-size: 11px;
  letter-spacing: 2.2px;
  color: var(--gold);
  font-weight: 600;
}

.h2 {
  margin: 0 0 6px;
  font-size: 30px;
  font-weight: 700;
  letter-spacing: -0.6px;
  color: var(--ink-green);
  line-height: 1.24;
}

.bh-sub {
  margin: 0;
  font-size: 13px;
  color: var(--ink-3);
}

.sort {
  display: flex;
  gap: 18px;
  padding-bottom: 4px;
}

.sort-btn {
  border: none;
  background: none;
  padding: 0;
  font-size: 13px;
  color: var(--ink-3);
  cursor: pointer;
  transition: color 0.15s;
  font-family: inherit;
}

.sort-btn:hover {
  color: var(--ink-2);
}

.sort-btn.on {
  color: var(--ink-green);
  font-weight: 600;
}

/* 分类：胶囊 chips，选中态实心深森林绿 */
.cats {
  display: flex;
  gap: 9px;
  flex-wrap: wrap;
  margin-bottom: 26px;
}

.cat {
  border: 1px solid var(--shell);
  background: transparent;
  padding: 7px 17px;
  border-radius: 999px;
  font-size: 13px;
  color: var(--ink-2);
  cursor: pointer;
  transition: background 0.18s var(--ease), color 0.18s var(--ease),
    border-color 0.18s var(--ease);
  font-family: inherit;
}

.cat::after {
  display: none;
}

.cat:hover {
  color: var(--glaze-dark);
  border-color: var(--glaze-mist);
  background: rgba(255, 253, 248, 0.75);
}

.cat.on {
  background: var(--glaze-dark);
  border-color: var(--glaze-dark);
  color: #fffdf8;
  font-weight: 600;
}

.cat-rent {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border-color: var(--gold);
  color: var(--gold-deep);
  background: var(--gold-soft);
  font-weight: 600;
}

.cat-rent:hover {
  color: #fffdf8;
  border-color: var(--gold-deep);
  background: var(--gold-deep);
}

.cat-rent.on {
  background: var(--gold-deep);
  border-color: var(--gold-deep);
  color: #fffdf8;
}

.subcats {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin: 14px 0 24px;
}

.subcat {
  border: 1px solid var(--line);
  background: var(--card);
  color: var(--ink-2);
  padding: 5px 14px;
  border-radius: 20px;
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.15s;
  font-family: inherit;
}

.subcat:hover {
  border-color: var(--glaze-mist);
  color: var(--glaze);
}

.subcat.on {
  background: var(--glaze-soft);
  border-color: var(--glaze-mist);
  color: var(--glaze-dark);
  font-weight: 600;
}

.items-wrap {
  min-height: 240px;
}

.grid-items {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(248px, 1fr));
  gap: 22px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 40px;
}

/* ---------------- 区块通用头 ---------------- */
.sec-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 28px;
  margin-bottom: 26px;
}

.sec-note {
  max-width: 350px;
  padding-bottom: 3px;
  font-size: 13px;
  line-height: 1.75;
  color: var(--ink-3);
  text-align: right;
}

.sec-more {
  padding-bottom: 5px;
  font-size: 13px;
  color: var(--glaze-dark);
  text-decoration: none;
  border-bottom: 1px solid transparent;
  transition: color 0.2s var(--ease), border-color 0.2s var(--ease);
}

.sec-more:hover {
  color: var(--glaze);
  border-color: var(--glaze);
}

/* ---------------- 交易流程 ---------------- */
.flow {
  margin-top: 58px;
}

.flow-steps {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 18px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.flow-step {
  position: relative;
  padding: 22px 22px 24px;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 18px;
  transition: transform 0.22s var(--ease), box-shadow 0.22s var(--ease),
    border-color 0.22s var(--ease);
}

.flow-step::before {
  content: '';
  position: absolute;
  top: 26px;
  left: 22px;
  width: 20px;
  height: 2px;
  border-radius: 2px;
  background: var(--gold-bright);
}

.flow-step:not(:last-child)::after {
  content: '';
  position: absolute;
  top: 38px;
  right: -12px;
  width: 7px;
  height: 7px;
  border-top: 1px solid var(--shell);
  border-right: 1px solid var(--shell);
  transform: rotate(45deg);
}

.flow-step:hover {
  transform: translateY(-3px);
  border-color: var(--glaze-mist);
  box-shadow: var(--shadow-md);
}

.fs-no {
  display: block;
  margin-top: 14px;
  font-size: 26px;
  font-weight: 300;
  line-height: 1;
  letter-spacing: -0.5px;
  color: var(--glaze-deep);
  font-variant-numeric: tabular-nums;
}

.fs-title {
  margin: 12px 0 7px;
  font-size: 14.5px;
  font-weight: 600;
  color: var(--ink-green);
}

.fs-desc {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.72;
  color: var(--ink-3);
}

/* ---------------- 求购精选 ---------------- */
.wanted {
  margin-top: 64px;
}

.wanted-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.wanted-card {
  display: flex;
  flex-direction: column;
  min-height: 156px;
  padding: 17px 19px 15px;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 16px;
  color: inherit;
  text-decoration: none;
  transition: transform 0.22s var(--ease), box-shadow 0.22s var(--ease),
    border-color 0.22s var(--ease);
}

.wanted-card:hover {
  transform: translateY(-2px);
  border-color: var(--glaze-mist);
  box-shadow: var(--shadow-md);
}

.wc-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.wc-budget {
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.2px;
  color: var(--gold-deep);
  font-variant-numeric: tabular-nums;
}

.wc-status {
  flex-shrink: 0;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--glaze-soft);
  font-size: 11px;
  color: var(--glaze-dark);
}

.wc-title {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin: 0 0 6px;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.5;
  color: var(--ink-green);
}

.wc-desc {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin: 0;
  font-size: 12.5px;
  line-height: 1.62;
  color: var(--ink-3);
}

.wc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  font-size: 12px;
}

.wc-buyer {
  color: var(--ink-2);
}

.wc-credit {
  color: var(--gold);
  font-variant-numeric: tabular-nums;
}

.wanted-post {
  align-items: center;
  justify-content: center;
  gap: 5px;
  background: rgba(255, 253, 248, 0.5);
  border: 1px dashed var(--shell);
  text-align: center;
}

.wanted-post:hover {
  background: var(--glaze-soft);
  border-color: var(--glaze-mist);
  border-style: solid;
  transform: translateY(-2px);
}

.wp-plus {
  font-size: 22px;
  font-weight: 300;
  line-height: 1;
  color: var(--glaze);
}

.wp-text {
  font-size: 14px;
  font-weight: 600;
  color: var(--glaze-deep);
}

.wp-sub {
  font-size: 12px;
  line-height: 1.6;
  color: var(--ink-3);
}

/* ---------------- 面交网络 ---------------- */
.network {
  margin-top: 64px;
}

.net-body {
  display: grid;
  grid-template-columns: 1.12fr 1fr;
  gap: 18px;
  align-items: start;
}

.net-points {
  display: grid;
  gap: 10px;
}

.point-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 13px 18px;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 14px;
  transition: border-color 0.2s var(--ease);
}

.point-row:hover {
  border-color: var(--glaze-mist);
}

.pr-badge {
  flex-shrink: 0;
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: linear-gradient(140deg, #fff, var(--glaze-soft));
  border: 1px solid var(--glaze-mist);
  font-size: 14px;
  font-weight: 600;
  color: var(--glaze-deep);
}

.pr-main {
  flex: 1;
  min-width: 0;
}

.pr-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-green);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pr-meta {
  margin-top: 3px;
  font-size: 12px;
  color: var(--ink-3);
}

.pr-tag {
  flex-shrink: 0;
  padding: 3px 9px;
  border-radius: 999px;
  background: var(--glaze-soft);
  font-size: 11px;
  color: var(--glaze-dark);
}

.pr-tag.off {
  background: #f4f1e9;
  color: #8a7a5e;
}

.net-guards {
  display: grid;
  gap: 17px;
  margin: 0;
  padding: 22px 24px;
  list-style: none;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 18px;
}

.guard {
  display: flex;
  gap: 13px;
}

.guard-ico {
  flex-shrink: 0;
  width: 30px;
  height: 30px;
  border-radius: 9px;
  background: var(--gold-soft);
  color: var(--gold-deep);
  font-size: 15px;
}

.guard h4 {
  margin: 1px 0 4px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-green);
}

.guard p {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.68;
  color: var(--ink-3);
}

@media (max-width: 1120px) {
  /* 窄屏放不下右下角浮卡，改成压在 Hero 下方的整行 */
  .hero-stats {
    position: relative;
    z-index: 2;
    margin: -30px 40px 0;
    justify-content: center;
    flex-wrap: wrap;
  }

  .hero {
    margin-bottom: 46px;
  }
}

@media (max-width: 900px) {
  .hero {
    margin: 0 -16px 40px;
  }

  .hero-canvas {
    height: 372px;
  }

  .hero-inner {
    padding: 0 26px 18px;
    max-width: 100%;
  }

  .hero-title {
    font-size: 34px;
    letter-spacing: -1px;
  }

  .hero-sub {
    font-size: 12px;
    letter-spacing: 0;
  }

  .hero-search {
    max-width: 100%;
    height: 50px;
  }

  .hero-stats {
    position: relative;
    z-index: 2;
    display: grid;
    grid-template-columns: repeat(2, 1fr);
    gap: 10px;
    margin: -26px 16px 0;
  }

  /* 静态排列时卡片落在米白底上，毛玻璃会失去可读性，改为实底 */
  .stat {
    min-width: 0;
    background: var(--card);
    border: 1px solid var(--line);
    -webkit-backdrop-filter: none;
    backdrop-filter: none;
    box-shadow: var(--shadow-sm);
  }

  .stat-value {
    color: var(--ink-green);
  }

  .stat-unit {
    color: var(--gold);
  }

  .stat-label {
    color: var(--ink-3);
  }

  .home {
    padding: 0 16px 48px;
  }

  .sec-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 10px;
  }

  .sec-note {
    max-width: 100%;
    padding-bottom: 0;
    text-align: left;
  }

  .flow,
  .wanted,
  .network {
    margin-top: 44px;
  }

  .flow-steps {
    grid-template-columns: repeat(2, 1fr);
  }

  .flow-step:not(:last-child)::after {
    display: none;
  }

  .wanted-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .net-body {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .flow-steps,
  .wanted-grid {
    grid-template-columns: 1fr;
  }
}
</style>
