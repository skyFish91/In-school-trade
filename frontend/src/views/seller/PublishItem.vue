<template>
  <div class="page">
    <div class="head">
      <el-button text :icon="ArrowLeft" @click="$router.back()">返回</el-button>
      <h1 class="page-title">{{ isEdit ? '编辑物品' : '发布闲置' }}</h1>
      <p class="page-desc">
        {{ isEdit ? '修改后由 AI 重新合规审核，审核通过前不会在首页展示' : '填写物品信息，提交后由 AI 实时合规审核，通过即自动上架' }}
      </p>
    </div>

    <div class="publish-body">
    <div class="form-wrap">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="default">
        <div class="card">
          <h2 class="block-title">基本信息</h2>

          <el-form-item label="标题" prop="title">
            <el-input v-model="form.title" maxlength="64" show-word-limit placeholder="例如：高等数学（第七版）上下册" />
          </el-form-item>

          <div class="row-2">
            <el-form-item label="一级分类" prop="rootId">
              <el-select v-model="form.rootId" placeholder="请选择" style="width: 100%" @change="onRootChange">
                <el-option v-for="c in categories" :key="c.categoryId" :value="c.categoryId" :label="c.name" />
              </el-select>
            </el-form-item>
            <el-form-item label="二级分类">
              <el-select v-model="form.categoryId" placeholder="可不选" style="width: 100%" clearable>
                <el-option v-for="c in subOptions" :key="c.categoryId" :value="c.categoryId" :label="c.name" />
              </el-select>
            </el-form-item>
          </div>

          <div class="row-2">
            <el-form-item label="价格（元）" prop="price">
              <el-input-number v-model="form.price" :min="0.01" :precision="2" :step="1" style="width: 100%" />
            </el-form-item>
            <el-form-item label="成色" prop="conditionLevel">
              <el-select v-model="form.conditionLevel" style="width: 100%">
                <el-option :value="1" label="全新" />
                <el-option :value="2" label="九成新" />
                <el-option :value="3" label="八成新" />
                <el-option :value="4" label="七成新及以下" />
              </el-select>
            </el-form-item>
          </div>

          <el-form-item label="物品描述">
            <el-input
              v-model="form.description"
              type="textarea"
              :rows="5"
              maxlength="1000"
              show-word-limit
              placeholder="说明使用情况、有无瑕疵、附件、交易方式等。写详细一点更容易成交。"
            />
          </el-form-item>
        </div>

        <div class="card mt">
          <h2 class="block-title">出租设置（选填）</h2>
          <p class="muted hint">开启后同学可按天租借你的物品，物品同时保留售价，可买也可租</p>
          <div class="rent-switch">
            <el-switch v-model="form.rentEnabled" active-text="支持租借" />
          </div>
          <div v-if="form.rentEnabled" class="row-2 mt">
            <el-form-item label="日租金（元/天）">
              <el-input-number v-model="form.rentPrice" :min="0.01" :precision="2" :step="1" style="width: 100%" />
            </el-form-item>
            <el-form-item label="押金（元，可不收）">
              <el-input-number v-model="form.depositAmount" :min="0" :precision="2" :step="10" style="width: 100%" />
            </el-form-item>
          </div>
        </div>

        <div class="card mt">
          <h2 class="block-title">照片</h2>
          <p class="muted hint">第一张作为封面，最多 5 张，单张不超过 5MB</p>
          <div class="imgs">
            <div v-for="(img, i) in form.images" :key="i" class="img-box">
              <img :src="img" alt="" />
              <span class="cover-tag" v-if="i === 0">封面</span>
              <button class="del" @click="removeImg(i)">×</button>
            </div>
            <el-upload
              v-if="form.images.length < 5"
              :show-file-list="false"
              :http-request="doUpload"
              :before-upload="beforeUpload"
              accept="image/*"
              class="up"
            >
              <div class="upload-trigger">
                <el-icon><Plus /></el-icon>
                <span>{{ uploading ? '上传中…' : '添加照片' }}</span>
              </div>
            </el-upload>
          </div>
        </div>

        <div class="card mt">
          <h2 class="block-title">标签</h2>
          <p class="muted hint">最多 5 个，帮助同学搜到你</p>
          <div class="tags-input">
            <el-tag
              v-for="(t, i) in form.tags"
              :key="t"
              closable
              class="tag"
              @close="form.tags.splice(i, 1)"
            >{{ t }}</el-tag>
            <el-input
              v-if="form.tags.length < 5"
              v-model="tagInput"
              size="small"
              placeholder="输入后回车"
              class="tag-input"
              @keyup.enter="addTag"
            />
          </div>
        </div>

        <div class="submit-bar">
          <el-button size="large" @click="$router.back()">取消</el-button>
          <el-button type="primary" size="large" :loading="submitting" @click="submit">
            {{ isEdit ? '保存并提交 AI 审核' : '提交 AI 审核' }}
          </el-button>
        </div>
      </el-form>
    </div>

    <aside class="aside">
      <div class="card tip-card">
        <h2 class="block-title">发布须知</h2>
        <ol class="tips">
          <li><b>标题写清型号</b><span>「高等数学 第七版 上下册」比「一本教材」更容易被搜到</span></li>
          <li><b>拍清楚实物</b><span>第一张作封面，最多 5 张，尽量避免逆光与杂物</span></li>
          <li><b>如实标成色</b><span>瑕疵提前说明，能减少后续纠纷和差评</span></li>
          <li><b>遵守发布规范</b><span>违禁品、代考作弊、账号买卖等会被 AI 直接拦截</span></li>
          <li><b>定价参考同款</b><span>教材一般按原价 3-5 折，数码按成色折 20%-40%</span></li>
        </ol>
      </div>

      <div class="card flow-card">
        <h2 class="block-title">发布之后</h2>
        <div class="flow">
          <div class="flow-step"><span>1</span>AI 实时合规审核（秒级）</div>
          <div class="flow-step"><span>2</span>通过自动上架，疑点转人工复核</div>
          <div class="flow-step"><span>3</span>买家预定后确认订单</div>
          <div class="flow-step"><span>4</span>双方约定地点碰头，当面验货签收</div>
        </div>
      </div>
    </aside>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../../api'
import { uploadImage } from '../../utils/img'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref()
const categories = ref([])
const submitting = ref(false)
const uploading = ref(false)
const tagInput = ref('')

const isEdit = computed(() => !!route.params.id)

const form = reactive({
  title: '',
  description: '',
  price: 9.9,
  conditionLevel: 2,
  rootId: null,
  categoryId: null,
  images: [],
  tags: [],
  rentEnabled: false,
  rentPrice: 5,
  depositAmount: 20
})

const subOptions = computed(() => {
  const root = categories.value.find((c) => c.categoryId === form.rootId)
  return root?.children || []
})

const rules = {
  title: [{ required: true, message: '请填写标题', trigger: 'blur' }],
  rootId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  price: [{ required: true, message: '请填写价格', trigger: 'blur' }],
  conditionLevel: [{ required: true, message: '请选择成色', trigger: 'change' }]
}

function onRootChange() {
  form.categoryId = null
}

function beforeUpload(file) {
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片不能超过 5MB')
    return false
  }
  return true
}

async function doUpload({ file }) {
  uploading.value = true
  try {
    // 先本地压缩再上传，单张 3MB 原图通常可压到 200KB 以内
    const url = await uploadImage(api, file)
    form.images.push(url)
  } finally {
    uploading.value = false
  }
}

function removeImg(i) {
  form.images.splice(i, 1)
}

function addTag() {
  const t = tagInput.value.trim()
  if (!t) return
  if (form.tags.includes(t)) {
    tagInput.value = ''
    return
  }
  form.tags.push(t)
  tagInput.value = ''
}

async function submit() {
  await formRef.value.validate(async (ok) => {
    if (!ok) return
    if (form.images.length === 0) {
      ElMessage.warning('至少上传一张照片')
      return
    }
    if (userStore.user?.authStatus !== 2) {
      ElMessage.warning('发布前需完成实名认证')
      router.push('/profile')
      return
    }
    submitting.value = true
    const payload = {
      title: form.title,
      description: form.description,
      price: form.price,
      conditionLevel: form.conditionLevel,
      categoryId: form.categoryId || form.rootId,
      images: form.images,
      tags: form.tags,
      rentEnabled: form.rentEnabled,
      rentPrice: form.rentEnabled ? form.rentPrice : null,
      depositAmount: form.rentEnabled ? form.depositAmount : null
    }
    try {
      let res
      if (isEdit.value) {
        res = await api.updateItem(route.params.id, payload)
      } else {
        res = await api.createItem(payload)
      }
      showAuditResult(res.data?.aiAudit)
      router.push('/seller/items')
    } finally {
      submitting.value = false
    }
  })
}

function showAuditResult(audit) {
  if (!audit) return
  const detail = (audit.hits || [])
    .map((h) => `· ${h.name}${h.detail ? '：' + h.detail : ''}`)
    .join('\n')
  if (audit.result === 1) {
    ElMessage.success('AI 审核通过，物品已上架')
  } else if (audit.result === 3) {
    ElMessageBox.alert(
      `AI 初筛发现疑点，已转人工复核，管理员处理后会通知你。\n\n${detail}`,
      'AI 审核：转人工复核',
      { type: 'warning', confirmButtonText: '我知道了' }
    )
  } else {
    ElMessageBox.alert(
      `物品未通过 AI 合规审核，未上架。\n\n${detail}\n\n修改后可重新提交。`,
      'AI 审核未通过',
      { type: 'error', confirmButtonText: '我知道了' }
    )
  }
}

onMounted(async () => {
  if (userStore.isGraduated) {
    ElMessage.warning('你已毕业，账号仅支持浏览，无法发布闲置')
    router.replace('/')
    return
  }
  const res = await api.categories()
  categories.value = res.data

  if (isEdit.value) {
    const r = await api.item(route.params.id)
    const d = r.data
    form.title = d.title
    form.description = d.description
    form.price = Number(d.price)
    form.conditionLevel = d.conditionLevel
    form.images = d.images || []
    form.tags = d.tags || []
    form.rentEnabled = d.rentEnabled === 1
    form.rentPrice = d.rentPrice != null ? Number(d.rentPrice) : 5
    form.depositAmount = d.depositAmount != null ? Number(d.depositAmount) : 20
    if (isEdit.value) assignCategory(d.categoryId)
  }
})

function assignCategory(catId) {
  const root = categories.value.find(
    (c) => c.categoryId === catId || (c.children || []).some((s) => s.categoryId === catId)
  )
  if (root) {
    form.rootId = root.categoryId
    form.categoryId = root.categoryId === catId ? null : catId
  }
}
</script>

<style scoped>
.head {
  margin-bottom: 16px;
}

.publish-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 292px;
  gap: 20px;
  align-items: start;
}

.aside {
  display: flex;
  flex-direction: column;
  gap: 16px;
  position: sticky;
  top: 84px;
}

.tip-card,
.flow-card {
  padding: 18px 20px 20px;
}

.tips {
  margin: 0;
  padding: 0;
  list-style: none;
  counter-reset: tip;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.tips li {
  counter-increment: tip;
  position: relative;
  padding-left: 26px;
}

.tips li::before {
  content: counter(tip);
  position: absolute;
  left: 0;
  top: 1px;
  width: 17px;
  height: 17px;
  border-radius: 50%;
  background: var(--glaze-soft);
  color: var(--glaze-dark);
  font-size: 10.5px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.tips b {
  display: block;
  font-size: 12.5px;
  color: var(--ink);
  font-weight: 600;
}

.tips span {
  display: block;
  font-size: 11.5px;
  line-height: 1.65;
  color: var(--ink-3);
  margin-top: 3px;
}

.flow {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.flow-step {
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 12px;
  color: var(--ink-2);
}

.flow-step span {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  border: 1px solid var(--glaze-mist);
  color: var(--glaze);
  font-size: 10.5px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

@media (max-width: 1080px) {
  .publish-body {
    grid-template-columns: minmax(0, 1fr);
  }
  .aside {
    position: static;
  }
}

.mt {
  margin-top: 16px;
}

.block-title {
  font-size: 15px;
  margin: 0 0 16px;
  font-weight: 700;
}

.row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.hint {
  font-size: 12px;
  margin: -8px 0 14px;
}

.rent-switch {
  display: flex;
  align-items: center;
}

.imgs {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.img-box {
  position: relative;
  width: 118px;
  height: 118px;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--line);
}

.img-box img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cover-tag {
  position: absolute;
  left: 0;
  bottom: 0;
  background: rgba(27, 58, 47, 0.92);
  color: #fff;
  font-size: 11px;
  padding: 2px 8px;
  border-top-right-radius: 6px;
}

.del {
  position: absolute;
  right: 3px;
  top: 3px;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  border: none;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  cursor: pointer;
  line-height: 1;
  font-size: 14px;
}

.upload-trigger {
  width: 118px;
  height: 118px;
  border: 1.5px dashed #d6d2c6;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 7px;
  color: var(--ink-3);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.15s;
}

.upload-trigger:hover {
  border-color: var(--brand);
  color: var(--brand);
}

.tags-input {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.tag {
  height: 26px;
}

.tag-input {
  width: 120px;
}

.submit-bar {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 22px;
}

@media (max-width: 700px) {
  .row-2 {
    grid-template-columns: 1fr;
  }
}
</style>
