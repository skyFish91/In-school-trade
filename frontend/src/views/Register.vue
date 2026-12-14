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
        <el-form-item label="主要身份">
          <el-radio-group v-model="form.role">
            <el-radio-button :value="1">我想买</el-radio-button>
            <el-radio-button :value="2">我想卖</el-radio-button>
          </el-radio-group>
          <div class="hint">注册后可在个人中心切换使用场景</div>
        </el-form-item>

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
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'

const router = useRouter()
const userStore = useUserStore()
const formRef = ref()
const loading = ref(false)

const form = reactive({
  studentNo: '',
  nickname: '',
  phone: '',
  password: '',
  role: 1
})

const rules = {
  studentNo: [
    { required: true, message: '请输入学号', trigger: 'blur' },
    { pattern: /^\d{8,12}$/, message: '学号须为 8-12 位数字', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' }
  ]
}

function submit() {
  formRef.value.validate(async (ok) => {
    if (!ok) return
    loading.value = true
    try {
      await userStore.register(form)
      ElMessage.success('注册成功，请先完成实名认证')
      router.push('/profile')
    } catch {
      /* 已提示 */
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
