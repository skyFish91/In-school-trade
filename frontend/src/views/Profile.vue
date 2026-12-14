<template>
  <div class="page">
    <div class="profile">
      <!-- 左卡 -->
      <div class="side card">
        <el-avatar :size="76" :src="me?.avatarUrl" class="avatar">
          {{ me?.nickname?.[0] || 'U' }}
        </el-avatar>
        <h2 class="nick">{{ me?.nickname }}</h2>
        <p class="muted no">学号 {{ me?.studentNo }}</p>

        <div class="badges">
          <el-tag :type="authType" effect="light" size="small">{{ authText }}</el-tag>
          <el-tag type="info" effect="plain" size="small">{{ roleText }}</el-tag>
        </div>

        <div class="credit">
          <div class="credit-num">{{ me?.creditScore }}</div>
          <div class="credit-label">信用分 · {{ levelText }}</div>
          <el-progress
            :percentage="Math.min(100, ((me?.creditScore || 0) / 150) * 100)"
            :show-text="false"
            :stroke-width="6"
            color="#1b3a2f"
            class="credit-bar"
          />
        </div>

        <el-divider />

        <div class="quick">
          <div class="q-item" @click="$router.push('/orders')">
            <el-icon><Tickets /></el-icon><span>我的订单</span>
          </div>
          <div class="q-item" @click="$router.push('/favorites')">
            <el-icon><Star /></el-icon><span>我的收藏</span>
          </div>
          <div class="q-item" @click="$router.push('/seller/items')">
            <el-icon><Goods /></el-icon><span>我发布的</span>
          </div>
          <div v-if="userStore.isAdmin" class="q-item" @click="$router.push('/admin')">
            <el-icon><Setting /></el-icon><span>管理后台</span>
          </div>
        </div>
      </div>

      <!-- 右区 -->
      <div class="content">
        <el-tabs v-model="tab">
          <!-- 基本资料 -->
          <el-tab-pane label="基本资料" name="info">
            <div class="panel">
              <el-form label-width="90px" label-position="left">
                <el-form-item label="昵称">
                  <el-input v-model="editForm.nickname" maxlength="32" style="max-width: 300px" />
                </el-form-item>
                <el-form-item label="学号">
                  <el-input :model-value="me?.studentNo" disabled style="max-width: 300px" />
                </el-form-item>
                <el-form-item label="手机号">
                  <el-input :model-value="me?.phone" disabled style="max-width: 300px" />
                </el-form-item>
                <el-form-item label="注册时间">
                  <span class="muted">{{ formatTime(me?.createdAt) }}</span>
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" :loading="saving" @click="saveProfile">保存修改</el-button>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- 实名认证 -->
          <el-tab-pane label="实名认证" name="auth">
            <div class="panel">
              <el-alert
                v-if="me?.authStatus === 2"
                type="success"
                :closable="false"
                show-icon
                title="已完成实名认证"
                description="你可以正常发布物品和提交预定"
              />
              <el-alert
                v-else-if="me?.authStatus === 1"
                type="warning"
                :closable="false"
                show-icon
                title="认证审核中"
                description="管理员审核通过后即可发布物品和下单，通常在 1 个工作日内完成"
              />
              <el-alert
                v-else-if="me?.authStatus === 3"
                type="error"
                :closable="false"
                show-icon
                title="认证未通过"
                description="请核对信息后重新提交"
              />

              <div v-if="me?.authStatus !== 2" class="auth-form">
                <el-form label-width="90px" label-position="left">
                  <el-form-item label="真实姓名">
                    <el-input v-model="authForm.realName" maxlength="32" style="max-width: 300px" />
                  </el-form-item>
                  <el-form-item label="学号">
                    <el-input v-model="authForm.studentNo" style="max-width: 300px" />
                  </el-form-item>
                  <el-form-item label="证件照">
                    <el-upload
                      :show-file-list="false"
                      :http-request="uploadCard"
                      :before-upload="beforeUpload"
                      accept="image/*"
                    >
                      <div v-if="authForm.cardImageUrl" class="card-preview">
                        <img :src="authForm.cardImageUrl" alt="证件照" />
                        <span>重新上传</span>
                      </div>
                      <div v-else class="upload-trigger">
                        <el-icon><Plus /></el-icon>
                        <span>上传学生证 / 校园卡照片</span>
                      </div>
                    </el-upload>
                  </el-form-item>
                  <el-form-item>
                    <el-button
                      type="primary"
                      :loading="submitting"
                      :disabled="me?.authStatus === 1"
                      @click="submitAuth"
                    >
                      {{ me?.authStatus === 3 ? '重新提交' : '提交认证' }}
                    </el-button>
                  </el-form-item>
                </el-form>
                <p class="muted tip">
                  认证信息仅用于校内身份核验，不会公开展示。未认证账号无法发布物品和提交预定。
                </p>
              </div>
            </div>
          </el-tab-pane>

          <!-- 修改密码 -->
          <el-tab-pane label="修改密码" name="pwd">
            <div class="panel">
              <el-form label-width="90px" label-position="left">
                <el-form-item label="原密码">
                  <el-input
                    v-model="pwdForm.oldPassword"
                    type="password"
                    show-password
                    style="max-width: 300px"
                  />
                </el-form-item>
                <el-form-item label="新密码">
                  <el-input
                    v-model="pwdForm.newPassword"
                    type="password"
                    show-password
                    style="max-width: 300px"
                  />
                </el-form-item>
                <el-form-item label="确认密码">
                  <el-input
                    v-model="pwdForm.confirm"
                    type="password"
                    show-password
                    style="max-width: 300px"
                  />
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" :loading="saving" @click="changePwd">确认修改</el-button>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>
        </el-tabs>

        <div v-if="tab === 'info'" class="overview">
          <p class="ov-title">账户概览</p>
          <div class="ov-grid">
            <div class="ov-item">
              <span class="ov-label">信用分</span>
              <span class="ov-value">{{ me?.creditScore ?? '—' }}<em>{{ levelText }}</em></span>
            </div>
            <div class="ov-item">
              <span class="ov-label">实名认证</span>
              <span class="ov-value">{{ authText }}</span>
            </div>
            <div class="ov-item">
              <span class="ov-label">账号角色</span>
              <span class="ov-value">{{ roleText }}</span>
            </div>
            <div class="ov-item">
              <span class="ov-label">注册时间</span>
              <span class="ov-value">{{ (me?.createdAt || '').slice(0, 10) || '—' }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { Tickets, Star, Goods, Setting, Plus } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { useUserStore } from '../stores/user'

const userStore = useUserStore()
const me = ref(null)
const tab = ref('info')
const saving = ref(false)
const submitting = ref(false)

const editForm = reactive({ nickname: '' })
const authForm = reactive({ realName: '', studentNo: '', cardImageUrl: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirm: '' })

const authText = computed(() => {
  return { 0: '未实名', 1: '审核中', 2: '已实名', 3: '认证被驳回' }[me.value?.authStatus] ?? '未实名'
})
const authType = computed(() => {
  return { 0: 'info', 1: 'warning', 2: 'success', 3: 'danger' }[me.value?.authStatus] || 'info'
})
const roleText = computed(() => {
  return { 1: '买家', 2: '卖家', 9: '管理员' }[me.value?.role] || '买家'
})
const levelText = computed(() => {
  const s = me.value?.creditScore || 0
  if (s >= 90) return '优秀'
  if (s >= 75) return '良好'
  if (s >= 60) return '一般'
  return '受限'
})

function formatTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}

async function load() {
  const res = await api.me()
  me.value = res.data
  editForm.nickname = res.data.nickname
  authForm.studentNo = res.data.studentNo
}

async function saveProfile() {
  saving.value = true
  try {
    await api.updateProfile({ nickname: editForm.nickname })
    ElMessage.success('已保存')
    await load()
    await userStore.refresh()
  } finally {
    saving.value = false
  }
}

function beforeUpload(file) {
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片不能超过 5MB')
    return false
  }
  return true
}

async function uploadCard({ file }) {
  const res = await api.upload(file)
  authForm.cardImageUrl = res.data.url
  ElMessage.success('证件照已上传')
}

async function submitAuth() {
  if (!authForm.realName) {
    ElMessage.warning('请填写真实姓名')
    return
  }
  if (!authForm.studentNo) {
    ElMessage.warning('请填写学号')
    return
  }
  if (!authForm.cardImageUrl) {
    ElMessage.warning('请上传证件照')
    return
  }
  submitting.value = true
  try {
    await api.realname(authForm)
    ElMessage.success('已提交，等待管理员审核')
    await load()
    await userStore.refresh()
  } finally {
    submitting.value = false
  }
}

async function changePwd() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    ElMessage.warning('请填写完整')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirm) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  saving.value = true
  try {
    await api.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码已修改')
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirm = ''
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.profile {
  display: grid;
  grid-template-columns: 270px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.side {
  text-align: center;
  padding: 0 20px 20px;
  overflow: hidden;
  position: sticky;
  top: 84px;
}

/* 顶部一段墨青渐变作卡片头，头像压在上面，避免整张卡一片白 */
.side::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 92px;
  background:
    radial-gradient(220px 120px at 16% 0%, rgba(201, 168, 106, 0.35), rgba(201, 168, 106, 0) 70%),
    linear-gradient(135deg, #12271f 0%, #1f4635 52%, #2f5b4a 100%);
}

.side::after {
  content: '';
  position: absolute;
  top: 92px;
  left: 0;
  right: 0;
  height: 1px;
  background: linear-gradient(90deg, rgba(201, 168, 106, 0), rgba(201, 168, 106, 0.55), rgba(201, 168, 106, 0));
}

.avatar {
  position: relative;
  z-index: 1;
  margin-top: 30px;
  background: var(--brand-light);
  color: var(--brand-dark);
  font-size: 28px;
  font-weight: 700;
  box-shadow: 0 0 0 4px #fff, 0 10px 24px rgba(20, 40, 36, 0.16);
}

.nick {
  font-size: 18px;
  margin: 12px 0 4px;
  position: relative;
}

.no {
  font-size: 12.5px;
  margin: 0 0 12px;
}

.badges {
  display: flex;
  gap: 6px;
  justify-content: center;
  margin-bottom: 18px;
}

.credit {
  background: #fffdf8;
  border-radius: 12px;
  padding: 16px;
}

.credit-num {
  font-size: 30px;
  font-weight: 700;
  color: var(--brand);
  line-height: 1;
}

.credit-label {
  font-size: 12px;
  color: var(--ink-3);
  margin: 6px 0 10px;
}

.credit-bar {
  margin-top: 4px;
}

.quick {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(66px, 1fr));
  gap: 6px;
}

.q-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  padding: 12px 6px;
  border-radius: 10px;
  font-size: 12px;
  color: var(--ink-2);
  cursor: pointer;
  transition: all 0.15s;
}

.q-item:hover {
  background: var(--brand-light);
  color: var(--brand-dark);
}

.q-item .el-icon {
  font-size: 19px;
}

.panel {
  padding: 18px 4px;
}

.auth-form {
  margin-top: 20px;
}

.card-preview {
  position: relative;
  width: 200px;
  height: 130px;
  border-radius: 10px;
  overflow: hidden;
}

.card-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.card-preview span {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 12px;
  text-align: center;
  padding: 4px 0;
}

.upload-trigger {
  width: 200px;
  height: 130px;
  border: 1.5px dashed #d6d2c6;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--ink-3);
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.15s;
}

.upload-trigger:hover {
  border-color: var(--brand);
  color: var(--brand);
}

.tip {
  font-size: 12px;
  line-height: 1.7;
}

@media (max-width: 860px) {
  .profile {
    grid-template-columns: 1fr;
  }
}

/* 账户概览 */
.overview {
  margin-top: 30px;
  padding-top: 24px;
  border-top: 1px solid var(--line);
}

.ov-title {
  font-size: 11px;
  letter-spacing: 1.8px;
  color: var(--ink-3);
  margin: 0 0 14px;
}

.ov-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}

.ov-item {
  background: var(--porcelain-3);
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 14px 16px;
}

.ov-label {
  display: block;
  font-size: 11.5px;
  color: var(--ink-3);
  margin-bottom: 7px;
}

.ov-value {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink-green);
}

.ov-value em {
  font-style: normal;
  font-size: 12px;
  color: var(--gold);
  margin-left: 6px;
  font-weight: 500;
}

@media (max-width: 900px) {
  .ov-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
