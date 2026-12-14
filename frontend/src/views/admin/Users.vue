<template>
  <div>
    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索昵称 / 学号 / 手机号"
        clearable
        style="width: 260px"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #append><el-button :icon="Search" @click="reload" /></template>
      </el-input>
      <el-radio-group v-model="status" @change="reload">
        <el-radio-button :value="undefined">全部</el-radio-button>
        <el-radio-button :value="0">正常</el-radio-button>
        <el-radio-button :value="1">已封禁</el-radio-button>
      </el-radio-group>
    </div>

    <el-table :data="list" v-loading="loading" stripe>
      <el-table-column label="用户" min-width="180">
        <template #default="{ row }">
          <div class="cell-user">
            <el-avatar :size="32" :src="row.avatarUrl">{{ row.nickname?.[0] }}</el-avatar>
            <div>
              <div class="u-name">{{ row.nickname }}</div>
              <div class="u-sub muted">#{{ row.userId }}</div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="学号" prop="studentNo" width="120" />
      <el-table-column label="手机号" prop="phone" width="130" />
      <el-table-column label="角色" width="90">
        <template #default="{ row }">
          <el-tag :type="row.role === 9 ? 'danger' : row.role === 2 ? 'success' : 'primary'" size="small" effect="light">
            {{ { 1: '买家', 2: '卖家', 9: '管理员' }[row.role] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="信用分" width="100">
        <template #default="{ row }">
          <span class="credit">{{ row.creditScore }}</span>
          <span class="muted lvl">{{ ['', '优秀', '良好', '一般', '受限'][row.creditLevel] }}</span>
        </template>
      </el-table-column>
      <el-table-column label="实名" width="90">
        <template #default="{ row }">
          <el-tag :type="row.authStatus === 2 ? 'success' : row.authStatus === 1 ? 'warning' : 'info'" size="small" effect="plain">
            {{ { 0: '未认证', 1: '审核中', 2: '已认证', 3: '被驳回' }[row.authStatus] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发布数" width="80" prop="itemCount" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'danger' : 'success'" size="small" effect="light">
            {{ row.status === 1 ? '已封禁' : '正常' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="注册时间" width="140">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.role !== 9"
            size="small"
            :type="row.status === 1 ? 'success' : 'danger'"
            :plain="row.status !== 1"
            @click="toggleBan(row)"
          >
            {{ row.status === 1 ? '解封' : '封禁' }}
          </el-button>
          <span v-else class="muted">—</span>
        </template>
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
import { Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const keyword = ref('')
const status = ref(undefined)

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 10) : '-'
}

async function load() {
  loading.value = true
  try {
    const res = await api.adminUsers({
      keyword: keyword.value || undefined,
      status: status.value,
      page: page.value,
      size
    })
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

async function toggleBan(row) {
  const banning = row.status !== 1
  let reason = ''
  if (banning) {
    const { value } = await ElMessageBox.prompt(
      `确认封禁「${row.nickname}」？封禁后无法发布和下单。`,
      '封禁用户',
      {
        confirmButtonText: '确认封禁',
        cancelButtonText: '取消',
        inputPlaceholder: '封禁原因（选填）',
        type: 'warning'
      }
    ).catch(() => ({ value: null }))
    if (value === null) return
    reason = value || '管理员封禁'
  } else {
    try {
      await ElMessageBox.confirm(`确认解除「${row.nickname}」的封禁？`, '解除封禁', { type: 'success' })
    } catch {
      return
    }
  }
  await api.banUser(row.userId, { status: banning ? 1 : 0, reason })
  ElMessage.success(banning ? '已封禁' : '已解封')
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

.cell-user {
  display: flex;
  align-items: center;
  gap: 9px;
}

.u-name {
  font-size: 13.5px;
  font-weight: 600;
}

.u-sub {
  font-size: 12px;
}

.credit {
  font-weight: 600;
  color: var(--brand);
}

.lvl {
  font-size: 11.5px;
  margin-left: 4px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
