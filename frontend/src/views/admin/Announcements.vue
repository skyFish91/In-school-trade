<template>
  <div>
    <div class="toolbar">
      <span class="muted">公告会展示在买家首页顶部，最多显示 5 条</span>
      <el-button type="primary" :icon="Plus" @click="openEdit(null)">新建公告</el-button>
    </div>

    <el-table :data="list" v-loading="loading" stripe>
      <el-table-column label="标题" min-width="200">
        <template #default="{ row }">
          <div class="t-title">
            <el-tag v-if="row.topFlag === 1" type="danger" size="small" effect="plain">置顶</el-tag>
            {{ row.title }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="内容" prop="content" min-width="260" show-overflow-tooltip />
      <el-table-column label="范围" width="90">
        <template #default="{ row }">
          {{ { ALL: '全部', BUYER: '买家', SELLER: '卖家' }[row.scope] || row.scope }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small" effect="light">
            {{ { 0: '草稿', 1: '已发布', 2: '已下架' }[row.status] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发布时间" width="150">
        <template #default="{ row }">{{ formatTime(row.publishAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button size="small" text @click="openEdit(row)">编辑</el-button>
          <el-button size="small" type="danger" text @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="visible" :title="form.annId ? '编辑公告' : '新建公告'" width="520px">
      <el-form label-position="top">
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="64" show-word-limit />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="form.content" type="textarea" :rows="4" maxlength="1000" show-word-limit />
        </el-form-item>
        <div class="row2">
          <el-form-item label="投放范围">
            <el-select v-model="form.scope" style="width: 100%">
              <el-option value="ALL" label="全部用户" />
              <el-option value="BUYER" label="仅买家" />
              <el-option value="SELLER" label="仅卖家" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status" style="width: 100%">
              <el-option :value="1" label="发布" />
              <el-option :value="0" label="草稿" />
              <el-option :value="2" label="下架" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="置顶">
          <el-switch v-model="form.topFlag" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const loading = ref(false)
const list = ref([])
const visible = ref(false)

const form = reactive({
  annId: null,
  title: '',
  content: '',
  scope: 'ALL',
  status: 1,
  topFlag: 0
})

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  loading.value = true
  try {
    const res = await api.adminAnnouncements()
    list.value = res.data
  } finally {
    loading.value = false
  }
}

function openEdit(row) {
  if (row) {
    Object.assign(form, {
      annId: row.annId,
      title: row.title,
      content: row.content,
      scope: row.scope,
      status: row.status,
      topFlag: row.topFlag
    })
  } else {
    Object.assign(form, { annId: null, title: '', content: '', scope: 'ALL', status: 1, topFlag: 0 })
  }
  visible.value = true
}

async function save() {
  if (!form.title.trim()) {
    ElMessage.warning('请填写标题')
    return
  }
  await api.saveAnnouncement({ ...form })
  visible.value = false
  ElMessage.success('已保存')
  load()
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除公告「${row.title}」？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await api.deleteAnnouncement(row.annId)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.toolbar .muted {
  font-size: 12.5px;
}

.t-title {
  display: flex;
  align-items: center;
  gap: 7px;
  font-weight: 600;
  font-size: 13.5px;
}

.row2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}
</style>
