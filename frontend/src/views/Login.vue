<template>
  <div class="auth">
    <div class="auth-art">
      <div class="art-inner">
        <div class="art-logo">
          <span class="mark">闲</span>
          <span>校园闲置 · 交易平台</span>
        </div>
        <h1 class="art-title">让闲置<br />遇见下一个主人</h1>
        <p class="art-desc">
          面向校园的闲置交易与以物换物平台。<br />
          卖家投放留证，系统发一次性取件码，买家凭码自取 ——<br />
          把两个时间不确定的动作桥接起来。
        </p>
        <div class="art-points">
          <div class="point">
            <span class="dot">1</span>
            <div>
              <strong>自提交付</strong>
              <p>不用约时间地点，各自方便时完成交接</p>
            </div>
          </div>
          <div class="point">
            <span class="dot">2</span>
            <div>
              <strong>取件码核销</strong>
              <p>72 小时有效，一单一码，用完即失效</p>
            </div>
          </div>
          <div class="point">
            <span class="dot">3</span>
            <div>
              <strong>信用互评</strong>
              <p>交易完成双向评价，累计信用分</p>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="auth-form-wrap">
      <div class="auth-form">
        <h2>欢迎回来</h2>
        <p class="muted sub">登录后即可浏览、预定和发布闲置</p>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large">
          <el-form-item label="学号 / 手机号" prop="account">
            <el-input v-model="form.account" placeholder="请输入学号或手机号" :prefix-icon="User" />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请输入密码"
              :prefix-icon="Lock"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" class="submit" :loading="loading" @click="submit">登录</el-button>
        </el-form>

        <div class="alt">
          还没有账号？<router-link to="/register" class="link">立即注册</router-link>
        </div>

        <el-divider>演示账号</el-divider>
        <div class="demo">
          <div v-for="d in demos" :key="d.account" class="demo-row" @click="fill(d)">
            <el-tag size="small" :type="d.type" effect="light">{{ d.label }}</el-tag>
            <span class="demo-acc">{{ d.account }} / 123456</span>
            <span class="demo-fill">填入</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { User, Lock } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)
const form = reactive({ account: '', password: '' })

const rules = {
  account: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const demos = [
  { label: '买家', account: '20210003', type: 'primary' },
  { label: '卖家', account: '20210001', type: 'success' },
  { label: '管理员', account: 'admin', type: 'warning' }
]

function fill(d) {
  form.account = d.account
  form.password = '123456'
}

async function submit() {
  await formRef.value.validate(async (ok) => {
    if (!ok) return
    loading.value = true
    try {
      const u = await userStore.login(form)
      ElMessage.success(`欢迎回来，${u.nickname}`)
      const redirect = route.query.redirect
      if (u.role === 9) {
        router.push('/admin')
      } else if (redirect) {
        router.push(redirect)
      } else {
        router.push('/')
      }
    } catch {
      /* 拦截器已提示 */
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
.auth {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.05fr 1fr;
}

.auth-art {
  /* 深墨青打底，只在右下透一层金釉光，别处一律压暗 */
  background:
    radial-gradient(680px 500px at 94% 106%, rgba(201, 168, 106, 0.15) 0%, rgba(201, 168, 106, 0) 64%),
    linear-gradient(158deg, #0e1f19 0%, #142b22 48%, #1d4032 100%);
  color: #fff;
  display: flex;
  align-items: center;
  padding: 60px;
  position: relative;
  overflow: hidden;
}

.auth-art::before {
  content: '';
  position: absolute;
  inset: 0;
  background:
    radial-gradient(540px 320px at 6% -10%, rgba(224, 233, 226, 0.18) 0%, rgba(224, 233, 226, 0) 70%),
    linear-gradient(180deg, rgba(255, 255, 255, 0.06) 0%, rgba(255, 255, 255, 0) 42%);
  pointer-events: none;
}

.auth-art::after {
  content: '';
  position: absolute;
  width: 560px;
  height: 560px;
  border-radius: 50%;
  background: radial-gradient(
    circle,
    rgba(201, 168, 106, 0.2) 0%,
    rgba(201, 168, 106, 0.07) 46%,
    rgba(201, 168, 106, 0) 68%
  );
  right: -170px;
  bottom: -200px;
}

.art-inner {
  position: relative;
  z-index: 1;
  max-width: 460px;
}

.art-logo {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
  font-size: 15px;
  margin-bottom: 48px;
}

.mark {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: radial-gradient(120% 120% at 30% 20%, #33604d 0%, #1d4233 62%, #16342a 100%);
  border: 1px solid rgba(255, 253, 248, 0.22);
  color: #f7f4ea;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 17px;
  box-shadow: 0 3px 10px rgba(10, 26, 20, 0.24);
}

.art-title {
  font-size: 42px;
  line-height: 1.24;
  margin: 0 0 20px;
  letter-spacing: -1px;
  font-weight: 700;
}

.art-desc {
  font-size: 14px;
  line-height: 1.85;
  opacity: 0.86;
  margin: 0 0 44px;
}

.art-points {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.point {
  display: flex;
  gap: 14px;
  align-items: flex-start;
}

.dot {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.2);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  flex-shrink: 0;
  margin-top: 2px;
}

.point strong {
  font-size: 14px;
}

.point p {
  margin: 3px 0 0;
  font-size: 12.5px;
  opacity: 0.75;
}

.auth-form-wrap {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
  background: #fff;
}

.auth-form {
  width: 100%;
  max-width: 360px;
}

.auth-form h2 {
  font-size: 26px;
  margin: 0 0 6px;
  letter-spacing: -0.5px;
}

.sub {
  font-size: 13px;
  margin: 0 0 28px;
}

.submit {
  width: 100%;
  margin-top: 6px;
  height: 44px;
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

.demo {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.demo-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #fffdf8;
  cursor: pointer;
  transition: background 0.15s;
}

.demo-row:hover {
  background: var(--brand-light);
}

.demo-acc {
  font-size: 12.5px;
  color: var(--ink-2);
  font-family: ui-monospace, Menlo, monospace;
}

.demo-fill {
  margin-left: auto;
  font-size: 12px;
  color: var(--brand);
}

@media (max-width: 900px) {
  .auth {
    grid-template-columns: 1fr;
  }
  .auth-art {
    display: none;
  }
}
</style>
