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

      <!-- 自提点 -->
      <el-tab-pane label="自提点" name="point">
        <div class="bar">
          <span class="muted">停用后前端不再展示该点位，已投放的订单不受影响</span>
          <el-button type="primary" size="small" :icon="Plus" @click="openPoint()">新增自提点</el-button>
        </div>
        <el-table :data="points" size="small" v-loading="loadingPoint">
          <el-table-column prop="name" label="名称" min-width="150" />
          <el-table-column prop="building" label="区域" width="150" />
          <el-table-column label="坐标" width="180">
            <template #default="{ row }">
              <span class="muted">{{ row.longitude }}, {{ row.latitude }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="openSlots" label="开放时段" width="130" />
          <el-table-column prop="priority" label="推荐权重" width="90" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="170" align="right">
            <template #default="{ row }">
              <el-button size="small" text type="primary" @click="openPoint(row)">编辑</el-button>
              <el-button size="small" text type="warning" :disabled="row.status === 0" @click="disablePoint(row)">
                停用
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- 时段 -->
      <el-tab-pane label="自提时段" name="slot">
        <div class="bar">
          <div class="slot-form">
            <el-select v-model="slotQuery.pointId" placeholder="选择自提点" size="small" style="width: 160px"
                       @change="loadSlots">
              <el-option v-for="p in points" :key="p.pointId" :label="p.name" :value="p.pointId" />
            </el-select>
            <el-button size="small" :icon="Refresh" @click="loadSlots">刷新</el-button>
          </div>
          <el-button type="primary" size="small" :icon="Plus" @click="genVisible = true">批量生成</el-button>
        </div>
        <el-table :data="slots" size="small" v-loading="loadingSlot" empty-text="该点位暂无时段">
          <el-table-column prop="slotDate" label="日期" width="120" />
          <el-table-column label="时段" width="150">
            <template #default="{ row }">{{ row.startTime }} - {{ row.endTime }}</template>
          </el-table-column>
          <el-table-column label="容量/已约" width="140">
            <template #default="{ row }">
              <el-progress
                :percentage="Math.round(((row.usedCount || 0) / (row.capacity || 1)) * 100)"
                :stroke-width="6"
                :show-text="false"
                :color="row.usedCount >= row.capacity ? '#a2564a' : '#1b3a2f'"
              />
              <span class="muted cap">{{ row.usedCount }} / {{ row.capacity }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="version" label="版本" width="80" align="center" />
          <el-table-column label="操作" width="90" align="right">
            <template #default="{ row }">
              <el-button size="small" text type="danger" @click="delSlot(row)">删除</el-button>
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

    <!-- 自提点编辑 -->
    <el-dialog v-model="pointVisible" :title="pointForm.pointId ? '编辑自提点' : '新增自提点'" width="460px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="pointForm.name" maxlength="20" placeholder="如：东区 1 号柜" />
        </el-form-item>
        <el-form-item label="所在区域">
          <el-input v-model="pointForm.building" maxlength="20" placeholder="如：东区宿舍 3 栋一楼" />
        </el-form-item>
        <el-form-item label="开放时段摘要">
          <el-input v-model="pointForm.openSlots" maxlength="30" placeholder="如：10:00-20:00" />
        </el-form-item>
        <el-form-item label="推荐权重（越小越靠前）">
          <el-input-number v-model="pointForm.priority" :min="0" :max="999" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pointVisible = false">取消</el-button>
        <el-button type="primary" @click="savePoint">保存</el-button>
      </template>
    </el-dialog>

    <!-- 批量生成时段 -->
    <el-dialog v-model="genVisible" title="批量生成自提时段" width="420px">
      <el-form label-position="top">
        <el-form-item label="自提点">
          <el-select v-model="genForm.pointId" style="width: 100%">
            <el-option v-for="p in points" :key="p.pointId" :label="p.name" :value="p.pointId" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期区间">
          <el-date-picker
            v-model="genRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始"
            end-placeholder="结束"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="每个时段容量">
          <el-input-number v-model="genForm.capacity" :min="1" :max="50" />
        </el-form-item>
      </el-form>
      <p class="muted gen-tip">每天生成 10-12 / 14-16 / 18-20 三个时段，已存在的会自动跳过。</p>
      <template #footer>
        <el-button @click="genVisible = false">取消</el-button>
        <el-button type="primary" @click="genSlots">生成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'

const tab = ref('cat')
const categories = ref([])
const points = ref([])
const slots = ref([])
const loadingCat = ref(false)
const loadingPoint = ref(false)
const loadingSlot = ref(false)

const catVisible = ref(false)
const catForm = ref({})
const pointVisible = ref(false)
const pointForm = ref({})
const genVisible = ref(false)
const genForm = ref({ pointId: null, capacity: 8 })
const genRange = ref([])
const slotQuery = ref({ pointId: null })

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

async function loadPoints() {
  loadingPoint.value = true
  try {
    const res = await api.adminPoints()
    points.value = res.data || []
    if (!slotQuery.value.pointId && points.value.length) slotQuery.value.pointId = points.value[0].pointId
  } finally {
    loadingPoint.value = false
  }
}

async function loadSlots() {
  if (!slotQuery.value.pointId) return
  loadingSlot.value = true
  try {
    const res = await api.adminSlots({ pointId: slotQuery.value.pointId })
    slots.value = res.data || []
  } finally {
    loadingSlot.value = false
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

function openPoint(row) {
  pointForm.value = row ? { ...row } : { name: '', building: '', openSlots: '10:00-20:00', priority: 99 }
  pointVisible.value = true
}

async function savePoint() {
  if (!pointForm.value.name?.trim() || !pointForm.value.building?.trim()) {
    ElMessage.warning('请填写名称与区域')
    return
  }
  await api.savePoint(pointForm.value)
  pointVisible.value = false
  ElMessage.success('已保存')
  await loadPoints()
}

async function disablePoint(row) {
  await ElMessageBox.confirm(`停用「${row.name}」后前端不再展示，确认？`, '停用自提点', { type: 'warning' })
  await api.disablePoint(row.pointId)
  ElMessage.success('已停用')
  await loadPoints()
}

async function deleteSlot(row) {
  await ElMessageBox.confirm(`删除 ${row.slotDate} ${row.startTime} 时段？`, '删除时段', { type: 'warning' })
  await api.deleteSlot(row.slotId)
  await loadSlots()
}

async function genSlots() {
  if (!genForm.value.pointId || !genRange.value?.length) {
    ElMessage.warning('请选择点位与日期区间')
    return
  }
  const res = await api.genSlots({
    pointId: genForm.value.pointId,
    from: genRange.value[0],
    to: genRange.value[1],
    capacity: genForm.value.capacity
  })
  genVisible.value = false
  ElMessage.success(`已生成 ${res.data.created} 个时段`)
  await loadSlots()
}

onMounted(async () => {
  await Promise.all([loadCats(), loadPoints()])
  await loadSlots()
})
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

.slot-form {
  display: flex;
  gap: 8px;
  align-items: center;
}

.cap {
  font-size: 11px;
}

.gen-tip {
  font-size: 12px;
  margin: 0;
}
</style>
