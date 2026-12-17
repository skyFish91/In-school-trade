<template>
  <div class="dict">
    <el-tabs v-model="tab">
      <!-- 分类 -->
      <el-tab-pane label="物品分类" name="cat">
        <div class="bar">
          <span class="muted">分类是发布与搜索的统一标准，停用后不再出现在发布页</span>
          <el-button type="primary" size="small" :icon="Plus" @click="openCat()">新增分类</el-button>
        </div>
        <el-table :data="categories" size="small" v-loading="loadingCat">
          <el-table-column prop="categoryId" label="ID" width="70" />
          <el-table-column prop="name" label="分类名称" min-width="160" />
          <el-table-column prop="parentName" label="上级" width="120" />
          <el-table-column prop="sortNo" label="排序" width="80" align="center" />
          <el-table-column label="物品数" width="90" align="center">
            <template #default="{ row }">{{ row.itemCount }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.enabled === 1 ? 'success' : 'info'">
                {{ row.enabled === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" align="right">
            <template #default="{ row }">
              <el-button size="small" text type="primary" @click="openCat(row)">编辑</el-button>
              <el-button size="small" text type="danger" @click="delCat(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 分类编辑 -->
    <el-dialog v-model="catVisible" :title="catForm.categoryId ? '编辑分类' : '新增分类'" width="420px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="catForm.name" maxlength="16" />
        </el-form-item>
        <el-form-item label="上级分类">
          <el-select v-model="catForm.parentId" style="width: 100%" placeholder="顶级分类">
            <el-option label="顶级分类" :value="0" />
            <el-option v-for="c in topCategories" :key="c.categoryId" :label="c.name" :value="c.categoryId" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序（越小越前）">
          <el-input-number v-model="catForm.sortNo" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="catForm.enabled" :active-value="1" :inactive-value="0" active-text="启用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="catVisible = false">取消</el-button>
        <el-button type="primary" @click="saveCat">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const tab = ref('cat')
const categories = ref([])
const loadingCat = ref(false)

const catVisible = ref(false)
const catForm = ref({})

const topCategories = computed(() => categories.value.filter((c) => !c.parentId || c.parentId === 0))

async function loadCats() {
  loadingCat.value = true
  try {
    const res = await api.adminCategories()
    categories.value = res.data || []
  } finally {
    loadingCat.value = false
  }
}

function openCat(row) {
  catForm.value = row
    ? { ...row }
    : { name: '', parentId: 0, sortNo: 99, enabled: 1 }
  catVisible.value = true
}

async function saveCat() {
  if (!catForm.value.name?.trim()) {
    ElMessage.warning('请填写分类名称')
    return
  }
  await api.saveCategory(catForm.value)
  catVisible.value = false
  ElMessage.success('已保存')
  await loadCats()
}

async function delCat(row) {
  await ElMessageBox.confirm(`确认删除分类「${row.name}」？`, '删除分类', { type: 'warning' })
  await api.deleteCategory(row.categoryId)
  ElMessage.success('已删除')
  await loadCats()
}

onMounted(loadCats)
</script>

<style scoped>
.bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.bar .muted {
  font-size: 12px;
}
</style>
