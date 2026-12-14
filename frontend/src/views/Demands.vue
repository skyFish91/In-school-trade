<template>
  <div class="page">
    <div class="head-row page-head">
      <div>
        <h1 class="page-title">求购广场</h1>
        <p class="page-desc">想要什么先说出来，手上有闲置的同学会来找你</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openPublish">发布求购</el-button>
    </div>

    <div class="toolbar">
      <el-radio-group v-model="tab" size="small" @change="onTab">
        <el-radio-button value="all">全部求购</el-radio-button>
        <el-radio-button value="mine">我的求购</el-radio-button>
      </el-radio-group>
      <el-input
        v-if="tab === 'all'"
        v-model="keyword"
        placeholder="搜想要的东西，如「考研英语真题」"
        clearable
        size="small"
        class="search"
        @keyup.enter="load"
        @clear="load"
      >
        <template #append><el-button :icon="Search" @click="load" /></template>
      </el-input>
    </div>

    <div class="grid" v-loading="loading">
      <div v-for="d in list" :key="d.demandId" class="d-card card">
        <div class="d-top">
          <span class="d-budget">¥{{ budgetText(d) }}</span>
          <el-tag size="small" effect="plain" :type="d.status === 0 ? 'success' : 'info'">{{ d.statusText }}</el-tag>
        </div>
        <h3 class="d-title" :title="d.title">{{ d.title }}</h3>
        <p class="d-desc">{{ d.description || '没写额外要求' }}</p>
        <div class="d-foot">
          <div class="d-user">
            <el-avatar :size="22">{{ d.buyerNickname?.[0] }}</el-avatar>
            <span>{{ d.buyerNickname }}</span>
            <span class="muted">信用 {{ d.buyerCredit ?? '-' }}</span>
          </div>
          <span class="muted d-time">{{ fmt(d.createdAt) }}</span>
        </div>

        <div class="d-actions">
          <template v-if="tab === 'all' && d.buyerId !== myId && d.status === 0">
            <el-button size="small" type="primary" plain @click="openRespond(d)">我有货</el-button>
          </template>
          <template v-if="tab === 'mine' && d.status === 0">
            <el-button size="small" text @click="close(d)">关闭求购</el-button>
          </template>
        </div>
      </div>

      <div v-if="!loading && list.length === 0" class="empty card">
        {{ tab === 'mine' ? '你还没有发布求购' : '暂时没有匹配的求购需求' }}
      </div>
    </div>

    <!-- 发布 -->
    <el-dialog v-model="publishVisible" title="发布求购" width="480px">
      <el-form label-position="top">
        <el-form-item label="想要什么">
          <el-input v-model="form.title" maxlength="40" show-word-limit placeholder="例如：求一本《数据库系统概论》第 6 版" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.categoryId" placeholder="选个分类，方便同学找到" clearable style="width: 100%">
            <el-option v-for="c in categories" :key="c.categoryId" :label="c.name" :value="c.categoryId" />
          </el-select>
        </el-form-item>
        <el-form-item label="预算区间">
          <div class="budget-row">
            <el-input-number v-model="form.budgetMin" :min="0" :precision="0" placeholder="最低" />
            <span class="muted">—</span>
            <el-input-number v-model="form.budgetMax" :min="0" :precision="0" placeholder="最高" />
            <span class="muted unit">元</span>
          </div>
        </el-form-item>
        <el-form-item label="补充说明">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="300" show-word-limit
                    placeholder="成色要求、期望交易时间等" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="publishVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitPublish">发布</el-button>
      </template>
    </el-dialog>

    <!-- 应答 -->
    <el-dialog v-model="respondVisible" title="推荐我的物品" width="460px">
      <p class="muted r-tip">对方求购：{{ respondTarget?.title }}</p>
      <el-select v-model="pickItemId" placeholder="选择一件在售物品" style="width: 100%">
        <el-option v-for="i in myItems" :key="i.itemId" :label="`${i.title} · ¥${i.price}`" :value="i.itemId" />
      </el-select>
      <el-input v-model="respondMsg" class="r-msg" placeholder="附一句话（选填）" maxlength="60" />
      <template #footer>
        <el-button @click="respondVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!pickItemId" @click="submitRespond">发送推荐</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { useUserStore } from '../stores/user'

const userStore = useUserStore()
const myId = computed(() => userStore.user?.userId)

const tab = ref('all')
const list = ref([])
const loading = ref(false)
const keyword = ref('')
const categories = ref([])

const publishVisible = ref(false)
const submitting = ref(false)
const form = ref({ title: '', categoryId: null, budgetMin: 0, budgetMax: 0, description: '' })

const respondVisible = ref(false)
const respondTarget = ref(null)
const myItems = ref([])
const pickItemId = ref(null)
const respondMsg = ref('')

function budgetText(d) {
  const min = Number(d.budgetMin || 0)
  const max = Number(d.budgetMax || 0)
  if (!min && !max) return '面议'
  if (min && max) return `${min} - ${max}`
  return min ? `${min} 起` : `≤ ${max}`
}

const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 10) : '')

async function load() {
  loading.value = true
  try {
    if (tab.value === 'mine') {
      const res = await api.myDemands()
      list.value = res.data || []
    } else {
      const res = await api.demands({ keyword: keyword.value, page: 1, size: 24 })
      list.value = res.data.list || []
    }
  } finally {
    loading.value = false
  }
}

function onTab() {
  load()
}

function openPublish() {
  if (!userStore.isLogin) {
    location.hash = '#/login'
    return
  }
  form.value = { title: '', categoryId: null, budgetMin: 0, budgetMax: 0, description: '' }
  publishVisible.value = true
}

async function submitPublish() {
  if (!form.value.title.trim()) {
    ElMessage.warning('请填写想要求购的物品')
    return
  }
  submitting.value = true
  try {
    await api.createDemand(form.value)
    publishVisible.value = false
    ElMessage.success('已发布，等待同学应答')
    tab.value = 'mine'
    await load()
  } finally {
    submitting.value = false
  }
}

async function close(d) {
  await api.closeDemand(d.demandId)
  ElMessage.success('已关闭')
  await load()
}

async function openRespond(d) {
  if (!userStore.isLogin) {
    location.hash = '#/login'
    return
  }
  respondTarget.value = d
  pickItemId.value = null
  respondMsg.value = ''
  const res = await api.myItems({ status: 2, page: 1, size: 50 })
  myItems.value = res.data.list || []
  if (!myItems.value.length) {
    ElMessage.info('你还没有在售物品，先去发布一件吧')
    return
  }
  respondVisible.value = true
}

async function submitRespond() {
  await api.respondDemand(respondTarget.value.demandId, {
    itemId: pickItemId.value,
    message: respondMsg.value
  })
  respondVisible.value = false
  ElMessage.success('已把物品推荐给对方')
}

onMounted(async () => {
  const res = await api.categories()
  categories.value = (res.data || []).filter((c) => !c.parentId || c.parentId === 0)
  await load()
})
</script>

<style scoped>
.head-row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.search {
  max-width: 360px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.d-card {
  padding: 17px 18px 15px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  transition: box-shadow 0.18s var(--ease), border-color 0.18s var(--ease), transform 0.18s var(--ease);
}

.d-card:hover {
  box-shadow: var(--shadow-md);
  border-color: var(--glaze-mist);
  transform: translateY(-1px);
}

.d-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.d-budget {
  font-size: 17px;
  font-weight: 700;
  color: var(--gold-deep);
}

.d-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.5;
  letter-spacing: -0.2px;
  color: var(--ink);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 45px;
}

.d-desc {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--ink-2);
  min-height: 42px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.d-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
  font-size: 12px;
}

.d-user {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--ink-2);
}

.d-time {
  font-size: 11px;
}

.d-actions {
  display: flex;
  justify-content: flex-end;
}

.budget-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.unit {
  font-size: 12px;
}

.r-tip {
  font-size: 13px;
  margin: 0 0 12px;
}

.r-msg {
  margin-top: 10px;
}
</style>
