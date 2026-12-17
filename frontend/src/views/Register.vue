<template>
  <div class="reg-wrap">
    <div class="reg-card">
      <div class="head">
        <span class="mark">闲</span>
        <div>
          <h2>注册账号</h2>
          <p class="muted">加入校园闲置，让东西流动起来</p>
        </div>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large">
        <el-form-item label="学号" prop="studentNo">
          <el-input v-model="form.studentNo" placeholder="8-12 位数字学号" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="同学们看到的名字" maxlength="32" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="11 位手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="6-32 位" />
        </el-form-item>
        <div class="realname-block">
          <div class="rn-title">
            实名认证
            <span class="rn-badge">AI 实时审核</span>
          </div>
          <p class="hint">注册时同步完成实名核验：AI 通过即可直接发布与下单，疑似信息转人工复核，不通过将无法注册</p>
          <el-form-item label="真实姓名" prop="realName">
            <el-input v-model="form.realName" placeholder="与学生证一致的姓名" maxlength="32" />
          </el-form-item>
          <el-form-item label="证件照（学生证 / 校园卡）" prop="cardImageUrl">
            <el-upload
              :show-file-list="false"
              :http-request="uploadCard"
              :before-upload="beforeUpload"
              accept="image/*"
            >
              <div v-if="form.cardImageUrl" class="card-preview">
                <img :src="form.cardImageUrl" alt="证件照" />
                <span>重新上传</span>
              </div>
              <div v-else class="upload-trigger">
                <el-icon><Plus /></el-icon>
                <span>{{ uploadingCard ? '上传中…' : '上传证件照' }}</span>
              </div>
            </el-upload>
          </el-form-item>
        </div>

        <el-button type="primary" class="submit" :loading="loading" @click="submit">注册并登录</el-button>
      </el-form>

      <div class="alt">
        已有账号？<router-link to="/login" class="link">返回登录</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { api } from '../api'
import { compressImage } from '../utils/img'
import { useUserStore } from '../stores/user'

const router = useRouter()
const userStore = useUserStore()
const formRef = ref()
const loading = ref(false)
const uploadingCard = ref(false)

const form = reactive({
  studentNo: '',
  nickname: '',
  phone: '',
  password: '',
  realName: '',
  cardImageUrl: ''
})

const rules = {
  studentNo: [
    { required: true, message: '请输入学号', trigger: 'blur' },
    { pattern: /^\d{8,12}$/, message: '学号须为 8-12 位数字', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1(?:3\d|4[5-9]|5[0-35-9]|6[2567]|7[0-8]|8\d|9[0-35-9])\d{8}$/, message: '手机号格式不正确（需为有效的国内手机号段）', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  cardImageUrl: [{ required: true, message: '请上传证件照', trigger: 'change' }]
}

function beforeUpload(file) {
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片不能超过 5MB')
    return false
  }
  return true
}

async function uploadCard({ file }) {
  uploadingCard.value = true
  try {
    const packed = await compressImage(file)
    const res = await api.uploadCard(packed)
    form.cardImageUrl = res.data.url || res.data
    formRef.value?.validateField('cardImageUrl')
  } finally {
    uploadingCard.value = false
  }
}

function submit() {
  formRef.value.validate(async (ok) => {
    if (!ok) return
    loading.value = true
    try {
      const u = await userStore.register({ ...form })
      if (u.authStatus === 2) {
        ElMessage.success('注册成功，AI 实名审核已通过')
      } else {
        ElMessage.warning('注册成功，实名信息已转人工复核')
      }
      router.push('/profile')
    } catch (err) {
      if (err?.message && err.message.includes('实名认证未通过')) {
        ElMessageBox.alert(err.message, 'AI 实名审核未通过', {
          type: 'error',
          confirmButtonText: '我知道了'
        })
      }
      /* 其余错误已由请求拦截器提示 */
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
.reg-wrap {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
  background: linear-gradient(140deg, #faf7f0 0%, #f6f3ec 60%);
}

.reg-card {
  width: 100%;
  max-width: 460px;
  background: #fff;
  border-radius: 18px;
  box-shadow: var(--shadow-lg);
  padding: 34px 34px 28px;
}

.head {
  display: flex;
  gap: 14px;
  align-items: flex-start;
  margin-bottom: 26px;
}

.mark {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  background: radial-gradient(120% 120% at 30% 20%, #33604d 0%, #1d4233 62%, #16342a 100%);
  border: 1px solid rgba(255, 253, 248, 0.18);
  color: #f7f4ea;
  font-weight: 600;
  font-size: 19px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: 0 3px 10px rgba(22, 52, 42, 0.18);
}

h2 {
  margin: 0 0 4px;
  font-size: 22px;
}

.head p {
  margin: 0;
  font-size: 13px;
}

.hint {
  font-size: 12px;
  color: var(--ink-3);
  margin-top: 4px;
}

.realname-block {
  margin: 4px 0 6px;
  padding: 14px 14px 2px;
  border-radius: 12px;
  background: #faf8f2;
  border: 1px solid #efe9dc;
}

.rn-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.rn-badge {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 8px;
  border-radius: 999px;
  color: #1d4233;
  background: #e2f0e8;
}

.realname-block .hint {
  margin: 4px 0 12px;
  line-height: 1.6;
}

.card-preview {
  position: relative;
  width: 200px;
  height: 128px;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid #e7e0d2;
}

.card-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.card-preview span {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  padding: 4px 0;
  text-align: center;
  font-size: 11px;
  color: #fff;
  background: rgba(0, 0, 0, 0.45);
}

.upload-trigger {
  width: 200px;
  height: 100px;
  border-radius: 10px;
  border: 1px dashed #d9d1c0;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 12px;
  color: var(--ink-3);
}

.submit {
  width: 100%;
  height: 44px;
  margin-top: 8px;
  font-size: 15px;
}

.alt {
  margin-top: 18px;
  text-align: center;
  font-size: 13px;
  color: var(--ink-3);
}

.link {
  color: var(--brand);
  font-weight: 600;
}
</style>
