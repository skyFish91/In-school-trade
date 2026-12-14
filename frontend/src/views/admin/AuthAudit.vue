<template>
  <div>
    <div class="toolbar">
      <el-radio-group v-model="status" @change="reload">
        <el-radio-button :value="0">待审核</el-radio-button>
        <el-radio-button :value="1">已通过</el-radio-button>
        <el-radio-button :value="2">已驳回</el-radio-button>
        <el-radio-button :value="undefined">全部</el-radio-button>
      </el-radio-group>
      <span class="muted hint">未通过实名的账号无法发布物品和提交预定</span>
    </div>

    <el-table :data="list" v-loading="loading" stripe>
      <el-table-column label="用户" width="180">
        <template #default="{ row }">
          <div class="cell-user">
            <el-avatar :size="32" :src="row.avatarUrl">{{ row.nickname?.[0] }}</el-avatar>
            <div>
              <div class="u-name">{{ row.nickname }}</div>
              <div class="u-sub muted">{{ row.phone }}</div>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="真实姓名" prop="realName" width="120" />
      <el-table-column label="学号" prop="studentNo" width="130" />
      <el-table-column label="证件照" width="110">
        <template #default="{ row }">
          <el-image
            :src="row.cardImageUrl"
            :preview-src-list="[row.cardImageUrl]"
            preview-teleported
            fit="cover"
            class="idcard"
          />
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="['warning', 'success', 'danger'][row.status]" size="small" effect="light">
            {{ ['待审核', '已通过', '已驳回'][row.status] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="驳回原因" min-width="150">
        <template #default="{ row }">
          <span class="muted">{{ row.rejectReason || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="提交时间" width="150">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 0">
            <el-button size="small" type="success" @click="doAudit(row, 1)">通过</el-button>
            <el-button size="small" type="danger" plain @click="doAudit(row, 2)">驳回</el-button>
          </template>
          <span v-else class="muted">已处理</span>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const status = ref(0)

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  loading.value = true
  try {
    const res = await api.adminAuths({ status: status.value, page: page.value, size })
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

async function doAudit(row, target) {
  let reason = ''
  if (target === 2) {
    const { value } = await ElMessageBox.prompt('请填写驳回原因', '驳回实名申请', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputValidator: (v) => (v && v.trim() ? true : '请填写驳回原因')
    }).catch(() => ({ value: null }))
    if (value === null) return
    reason = value
  } else {
    try {
      await ElMessageBox.confirm(
        `确认通过 ${row.nickname}（${row.realName} / ${row.studentNo}）的实名认证？`,
        '审核通过',
        { type: 'success' }
      )
    } catch {
      return
    }
  }
  await api.auditAuth(row.authId, { status: target, reason })
  ElMessage.success(target === 1 ? '已通过' : '已驳回')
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
}

.hint {
  font-size: 12.5px;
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

.idcard {
  width: 64px;
  height: 42px;
  border-radius: 5px;
  border: 1px solid var(--line);
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
