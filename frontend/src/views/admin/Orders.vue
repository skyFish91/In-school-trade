<template>
  <div>
    <div class="toolbar">
      <el-radio-group v-model="status" @change="reload">
        <el-radio-button :value="undefined">全部</el-radio-button>
        <el-radio-button :value="0">待确认</el-radio-button>
        <el-radio-button :value="1">已预定</el-radio-button>
        <el-radio-button :value="2">待收货</el-radio-button>
        <el-radio-button :value="3">已完成</el-radio-button>
        <el-radio-button :value="6">租借中</el-radio-button>
        <el-radio-button :value="7">待归还确认</el-radio-button>
        <el-radio-button :value="4">已取消</el-radio-button>
      </el-radio-group>
      <span class="muted hint">共 {{ total }} 条订单</span>
    </div>

    <el-table :data="list" v-loading="loading" stripe>
      <el-table-column label="订单号" width="180">
        <template #default="{ row }">
          <span class="mono">{{ row.orderNo }}</span>
        </template>
      </el-table-column>
      <el-table-column label="物品" prop="itemTitle" min-width="200" show-overflow-tooltip />
      <el-table-column label="买家" prop="buyerNickname" width="110" />
      <el-table-column label="卖家" prop="sellerNickname" width="110" />
      <el-table-column label="金额" width="100">
        <template #default="{ row }">
          <span class="price">{{ Number(row.amount).toFixed(2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="平台服务费" width="110">
        <template #default="{ row }">
          <span>{{ Number(row.commissionAmount || 0).toFixed(2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status)" size="small" effect="light">{{ row.statusText }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="160">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        background
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../../api'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const status = ref(undefined)

function statusTag(s) {
  return { 0: 'warning', 1: 'info', 2: 'primary', 3: 'success', 4: 'info', 5: 'danger', 6: 'primary', 7: 'warning' }[s] || 'info'
}

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  loading.value = true
  try {
    const res = await api.adminOrders({ status: status.value, page: page.value, size })
    list.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function reload() {
  page.value = 1
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.hint {
  font-size: 12.5px;
}

.mono {
  font-family: ui-monospace, Menlo, monospace;
  font-size: 12.5px;
  color: var(--ink-2);
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
