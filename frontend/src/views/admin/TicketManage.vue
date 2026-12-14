<template>
  <div class="tk-manage">
    <el-tabs v-model="tab" @tab-change="onTab">
      <el-tab-pane label="异常工单" name="ticket">
        <div class="filters">
          <el-select v-model="status" placeholder="全部状态" clearable size="small" style="width: 140px"
                     @change="loadTickets">
            <el-option label="待受理" :value="0" />
            <el-option label="处理中" :value="1" />
            <el-option label="已解决" :value="2" />
            <el-option label="已驳回" :value="3" />
          </el-select>
          <el-input v-model="keyword" placeholder="搜索标题" clearable size="small" style="width: 200px"
                    @keyup.enter="loadTickets" @clear="loadTickets" />
        </div>

        <el-table :data="tickets" size="small" v-loading="loadingTickets" empty-text="暂无工单">
          <el-table-column prop="ticketNo" label="工单号" width="160" />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.ticketTypeText }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="问题" min-width="180" show-overflow-tooltip />
          <el-table-column label="关联订单" min-width="160">
            <template #default="{ row }">
              <div class="ord-cell">
                <span>{{ row.itemTitle }}</span>
                <span class="muted">{{ row.orderNo }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="双方" width="150">
            <template #default="{ row }">
              <span class="muted">{{ row.buyerNickname }} / {{ row.sellerNickname }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="stType(row.status)">{{ row.statusText }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="提交时间" width="140">
            <template #default="{ row }"><span class="muted">{{ fmt(row.createdAt) }}</span></template>
          </el-table-column>
          <el-table-column label="操作" width="100" align="right">
            <template #default="{ row }">
              <el-button size="small" text type="primary" @click="openHandle(row)">处理</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="举报" name="report">
        <div class="filters">
          <el-select v-model="rStatus" placeholder="全部状态" clearable size="small" style="width: 140px"
                     @change="loadReports">
            <el-option label="待处理" :value="0" />
            <el-option label="已受理" :value="1" />
            <el-option label="已驳回" :value="2" />
          </el-select>
        </div>
        <el-table :data="reports" size="small" v-loading="loadingReports" empty-text="暂无举报">
          <el-table-column prop="reporterNickname" label="举报人" width="120" />
          <el-table-column label="对象" width="90">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.targetType }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="targetTitle" label="被举报内容" min-width="200" show-overflow-tooltip />
          <el-table-column prop="reason" label="理由" min-width="180" show-overflow-tooltip />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 0 ? 'warning' : row.status === 1 ? 'success' : 'info'">
                {{ row.statusText }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="时间" width="140">
            <template #default="{ row }"><span class="muted">{{ fmt(row.createdAt) }}</span></template>
          </el-table-column>
          <el-table-column label="操作" width="140" align="right">
            <template #default="{ row }">
              <template v-if="row.status === 0">
                <el-button size="small" text type="primary" @click="handleReport(row, 'accept')">受理</el-button>
                <el-button size="small" text @click="handleReport(row, 'reject')">驳回</el-button>
              </template>
              <span v-else class="muted">已处理</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="handleVisible" title="处理工单" width="520px">
      <div v-if="target" class="h-info">
        <div class="h-row"><span class="muted">工单</span>{{ target.title }}</div>
        <div class="h-row"><span class="muted">描述</span>{{ target.content || '（未填写）' }}</div>
        <div class="h-row"><span class="muted">订单</span>{{ target.itemTitle }} · {{ target.orderNo }}</div>
      </div>
      <el-form label-position="top">
        <el-form-item label="处理动作">
          <el-radio-group v-model="form.action">
            <el-radio value="process">受理</el-radio>
            <el-radio value="resolve">解决</el-radio>
            <el-radio value="reject">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="处理说明">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="100"
                    placeholder="给申请人的说明，会推送到其通知中心" />
        </el-form-item>
        <el-form-item label="信用分调整（选填，用于纠纷定责）">
          <div class="credit-row">
            <el-select v-model="form.blameUserId" placeholder="责任方" clearable style="width: 150px">
              <el-option label="买家" :value="target?.buyerId" />
              <el-option label="卖家" :value="target?.sellerId" />
            </el-select>
            <el-input-number v-model="form.creditDelta" :min="-20" :max="20" />
            <span class="muted">分</span>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" @click="submitHandle">提交处理</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const tab = ref('ticket')
const tickets = ref([])
const reports = ref([])
const status = ref(null)
const rStatus = ref(null)
const keyword = ref('')
const loadingTickets = ref(false)
const loadingReports = ref(false)

const handleVisible = ref(false)
const target = ref(null)
const form = ref({ action: 'resolve', remark: '', blameUserId: null, creditDelta: 0 })

const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')
const stType = (s) => ({ 0: 'warning', 1: 'primary', 2: 'success', 3: 'info', 4: 'info' }[s] || 'info')

async function loadTickets() {
  loadingTickets.value = true
  try {
    const res = await api.adminTickets({ status: status.value ?? undefined, keyword: keyword.value || undefined, page: 1, size: 30 })
    tickets.value = res.data.list || []
  } finally {
    loadingTickets.value = false
  }
}

async function loadReports() {
  loadingReports.value = true
  try {
    const res = await api.adminReports({ status: rStatus.value ?? undefined, page: 1, size: 30 })
    reports.value = res.data.list || []
  } finally {
    loadingReports.value = false
  }
}

function onTab() {
  if (tab.value === 'ticket') loadTickets()
  else loadReports()
}

async function openHandle(row) {
  const detail = await api.adminTicketDetail(row.ticketId)
  target.value = { ...row, ...detail.data }
  form.value = { action: 'resolve', remark: '', blameUserId: null, creditDelta: 0 }
  handleVisible.value = true
}

async function submitHandle() {
  const payload = {
    action: form.value.action,
    remark: form.value.remark
  }
  if (form.value.blameUserId && form.value.creditDelta) {
    payload.blameUserId = form.value.blameUserId
    payload.creditDelta = form.value.creditDelta
  }
  await api.handleTicket(target.value.ticketId, payload)
  handleVisible.value = false
  ElMessage.success('已处理')
  await loadTickets()
}

async function handleReport(row, action) {
  if (action === 'accept' && row.targetType === 'ITEM') {
    await ElMessageBox.confirm('受理后该物品将被下架，确认？', '受理举报', { type: 'warning' })
  }
  await api.handleReport(row.reportId, { action, remark: action === 'accept' ? '管理员受理' : '证据不足，驳回' })
  ElMessage.success('已处理')
  await loadReports()
}

onMounted(loadTickets)
</script>

<style scoped>
.filters {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

.ord-cell {
  display: flex;
  flex-direction: column;
  font-size: 12.5px;
}

.ord-cell .muted {
  font-size: 11px;
}

.h-info {
  background: var(--porcelain-3);
  border-radius: 10px;
  padding: 12px 14px;
  margin-bottom: 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.h-row {
  font-size: 13px;
  display: flex;
  gap: 10px;
  line-height: 1.6;
}

.h-row .muted {
  width: 34px;
  flex-shrink: 0;
  font-size: 12px;
}

.credit-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
</style>
