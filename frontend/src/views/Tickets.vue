<template>
  <div class="page">
    <div class="head-row">
      <div>
        <h1 class="page-title">异常反馈</h1>
        <p class="page-desc">取件异常、物品不符或交易纠纷，都可以提交工单让平台介入</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">提交反馈</el-button>
    </div>

    <div class="card" v-loading="loading">
      <div v-for="t in list" :key="t.ticketId" class="tk">
        <div class="tk-head">
          <div class="tk-title">
            <el-tag size="small" effect="plain">{{ t.ticketTypeText }}</el-tag>
            <span>{{ t.title }}</span>
          </div>
          <el-tag size="small" :type="stType(t.status)">{{ t.statusText }}</el-tag>
        </div>
        <p v-if="t.content" class="tk-content">{{ t.content }}</p>
        <div class="tk-foot">
          <span class="muted">工单号 {{ t.ticketNo }}</span>
          <span class="muted">订单 #{{ t.orderId }}</span>
          <span class="muted">{{ fmt(t.createdAt) }}</span>
        </div>
      </div>

      <div v-if="!loading && list.length === 0" class="empty">
        还没有提交过反馈
      </div>
    </div>

    <el-dialog v-model="createVisible" title="提交异常反馈" width="500px">
      <el-form label-position="top">
        <el-form-item label="关联订单">
          <el-select v-model="form.orderId" filterable placeholder="选择要反馈的订单" style="width: 100%">
            <el-option
              v-for="o in orders"
              :key="o.orderId"
              :label="`${o.itemTitle} · ${o.orderNo} · ${o.statusText}`"
              :value="o.orderId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="问题类型">
          <el-radio-group v-model="form.ticketType">
            <el-radio :value="1">取件异常</el-radio>
            <el-radio :value="2">物品不符</el-radio>
            <el-radio :value="3">交易纠纷</el-radio>
            <el-radio :value="4">其他</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="64" show-word-limit placeholder="一句话说明问题" />
        </el-form-item>
        <el-form-item label="详细描述">
          <el-input v-model="form.content" type="textarea" :rows="4" maxlength="1000" show-word-limit
                    placeholder="发生了什么、希望平台怎么处理" />
        </el-form-item>
      </el-form>
      <el-alert type="warning" :closable="false" show-icon
                title="同一订单只允许存在一个处理中的工单，请勿重复提交" />
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const list = ref([])
const loading = ref(false)
const createVisible = ref(false)
const submitting = ref(false)
const orders = ref([])
const form = ref({ orderId: null, ticketType: 1, title: '', content: '' })

const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')
const stType = (s) => ({ 0: 'warning', 1: 'primary', 2: 'success', 3: 'info', 4: 'info' }[s] || 'info')

async function load() {
  loading.value = true
  try {
    const res = await api.myTickets({ page: 1, size: 20 })
    list.value = res.data.list || []
  } finally {
    loading.value = false
  }
}

async function openCreate() {
  form.value = { orderId: null, ticketType: 1, title: '', content: '' }
  const res = await api.orders({ page: 1, size: 50 })
  orders.value = res.data.list || []
  if (!orders.value.length) {
    ElMessage.info('你还没有订单，暂时不需要反馈')
    return
  }
  createVisible.value = true
}

async function submit() {
  if (!form.value.orderId) {
    ElMessage.warning('请选择关联订单')
    return
  }
  if (!form.value.title.trim()) {
    ElMessage.warning('请填写标题')
    return
  }
  submitting.value = true
  try {
    await api.createTicket(form.value)
    createVisible.value = false
    ElMessage.success('已提交，管理员会尽快受理')
    await load()
  } finally {
    submitting.value = false
  }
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

.card {
  padding: 8px 18px;
}

.tk {
  padding: 16px 0;
  border-bottom: 1px dashed var(--line);
}

.tk:last-child {
  border-bottom: none;
}

.tk-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.tk-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14.5px;
  font-weight: 600;
}

.tk-content {
  margin: 8px 0 0;
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.7;
}

.tk-foot {
  display: flex;
  gap: 16px;
  margin-top: 10px;
  font-size: 11.5px;
}
</style>
