<template>
  <div class="rules">
    <el-alert type="info" :closable="false" show-icon class="tip"
              title="信用规则决定各类行为的分值变动上限。修改后立即生效，历史流水不回算。" />

    <el-table :data="rules" size="small" v-loading="loading">
      <el-table-column prop="scene" label="场景标识" width="180" />
      <el-table-column label="场景说明" min-width="160">
        <template #default="{ row }">{{ sceneText(row.scene) }}</template>
      </el-table-column>
      <el-table-column label="权重系数" width="120" align="center">
        <template #default="{ row }">{{ row.weight }}</template>
      </el-table-column>
      <el-table-column label="单次最大变动" width="140" align="center">
        <template #default="{ row }">{{ row.maxDelta }}</template>
      </el-table-column>
      <el-table-column label="等级阈值" min-width="250">
        <template #default="{ row }">
          <span v-for="lv in levelTags(row.levelJson)" :key="lv.key" class="lv-chip">
            {{ lv.name }} ≥ {{ lv.value }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="启用" width="90" align="center">
        <template #default="{ row }">
          <el-switch
            :model-value="row.enabled === 1"
            @change="(v) => toggle(row, v)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" align="right">
        <template #default="{ row }">
          <el-button size="small" text type="primary" @click="openEdit(row)">调整</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="card note">
      <h3>等级划分</h3>
      <div class="levels">
        <div class="lv"><b>90 - 150</b><span>优秀</span></div>
        <div class="lv"><b>75 - 89</b><span>良好</span></div>
        <div class="lv"><b>60 - 74</b><span>一般</span></div>
        <div class="lv"><b>0 - 59</b><span>受限</span></div>
      </div>
      <p class="muted foot">
        信用分低于 60 分（受限）时，暂停发布闲置 / 编辑上架 / 发布求购 / 发起换物 / 下单购买与租借，在售物品自动下架；
        用户可通过每日签到恢复（每天 +1 分，连续签到满 7 天当天额外 +1 分），回到 60 分及以上后解除限制。
        签到加分封顶 100 分：达到 100 分后签到只保留连续记录、不再加分，信用分需通过完成交易与获得好评积累。
      </p>
    </div>

    <el-dialog v-model="editVisible" title="调整信用规则" width="420px">
      <el-form label-position="top">
        <el-form-item :label="`${editRow?.scene} · ${sceneText(editRow?.scene)}`">
          <div class="edit-row">
            <span class="muted">权重</span>
            <el-input-number v-model="form.weight" :min="0" :max="10" :step="0.1" :precision="2" />
          </div>
          <div class="edit-row">
            <span class="muted">单次上限</span>
            <el-input-number v-model="form.maxDelta" :min="0" :max="100" />
          </div>
        </el-form-item>
        <el-form-item label="等级阈值 JSON">
          <el-input v-model="form.levelJson" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../../api'

const rules = ref([])
const loading = ref(false)
const editVisible = ref(false)
const editRow = ref(null)
const form = ref({ weight: 1, maxDelta: 5, levelJson: '' })

const SCENES = {
  ORDER_FINISH: '订单完成',
  REVIEW_FIVE_STAR: '五星好评',
  REVIEW_FOUR_STAR: '四星评价',
  ORDER_CANCEL: '主动取消',
  PICKUP_TIMEOUT: '超时未取'
}

const sceneText = (s) => SCENES[s] || '自定义场景'

// 等级阈值在库里存的是 JSON（{"excellent":90,...}），直接显示会挤成一坨，这里拆成标签
const LEVEL_NAMES = { excellent: '优秀', good: '良好', normal: '一般', limited: '受限' }

function levelTags(json) {
  try {
    const o = typeof json === 'string' ? JSON.parse(json) : json || {}
    return Object.keys(LEVEL_NAMES)
      .filter((k) => o[k] !== undefined && o[k] !== null)
      .map((k) => ({ key: k, name: LEVEL_NAMES[k], value: o[k] }))
  } catch {
    return []
  }
}

async function load() {
  loading.value = true
  try {
    const res = await api.creditRules()
    rules.value = res.data || []
  } finally {
    loading.value = false
  }
}

function openEdit(row) {
  editRow.value = row
  form.value = { weight: Number(row.weight), maxDelta: row.maxDelta, levelJson: row.levelJson }
  editVisible.value = true
}

async function save() {
  await api.saveCreditRule(editRow.value.ruleId, form.value)
  editVisible.value = false
  ElMessage.success('已保存，规则立即生效')
  await load()
}

async function toggle(row, v) {
  await api.saveCreditRule(row.ruleId, { enabled: v ? 1 : 0 })
  row.enabled = v ? 1 : 0
  ElMessage.success(v ? '已启用' : '已停用')
}

onMounted(load)
</script>

<style scoped>
.rules {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.tip {
  margin-bottom: 2px;
}

.note {
  padding: 18px 20px;
}

.note h3 {
  margin: 0 0 12px;
  font-size: 15px;
}

.levels {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}

.lv {
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  background: var(--porcelain-3);
}

.lv b {
  font-size: 15px;
  color: var(--ink);
}

.lv span {
  font-size: 12px;
  color: var(--ink-3);
}

.foot {
  font-size: 12px;
  margin: 14px 0 0;
}

.lv-chip {
  display: inline-block;
  margin: 2px 6px 2px 0;
  padding: 0 8px;
  border-radius: 5px;
  border: 1px solid var(--line);
  background: var(--porcelain-3);
  color: var(--ink-2);
  font-size: 12px;
  line-height: 20px;
  white-space: nowrap;
}

.edit-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.edit-row .muted {
  width: 64px;
  font-size: 12.5px;
}
</style>
