<template>
  <div class="site">
    <header class="topbar">
      <div class="topbar-inner">
        <router-link to="/" class="logo">
          <span class="logo-mark">闲</span>
          <span class="logo-text">校园闲置</span>
        </router-link>

        <div v-if="route.path !== '/'" class="search">
          <el-input
            v-model="keyword"
            placeholder="搜教材、数码、生活用品…"
            clearable
            @keyup.enter="doSearch"
            @clear="doSearch"
          >
            <template #append>
              <el-button :icon="Search" @click="doSearch" />
            </template>
          </el-input>
        </div>

        <nav class="nav">
          <router-link to="/" class="nav-item">首页</router-link>
          <router-link to="/demands" class="nav-item">求购</router-link>
          <router-link v-if="userStore.isLogin" to="/orders" class="nav-item">我的订单</router-link>
          <router-link v-if="userStore.isLogin" to="/swap" class="nav-item">换物</router-link>
          <router-link v-if="userStore.isLogin && userStore.isSeller" to="/seller/items" class="nav-item">
            卖家中心
          </router-link>
          <router-link v-if="userStore.isAdmin" to="/admin" class="nav-item nav-admin">管理后台</router-link>
        </nav>

        <div class="actions">
          <router-link v-if="userStore.isLogin" to="/notifications" class="msg-entry" title="消息通知">
            <el-badge :value="unread" :hidden="unread === 0" :max="99" class="msg-badge">
              <el-icon :size="19"><Bell /></el-icon>
            </el-badge>
          </router-link>

          <el-button type="primary" @click="$router.push('/seller/publish')">发布闲置</el-button>

          <template v-if="userStore.isLogin">
            <el-dropdown @command="onCommand">
              <div class="avatar-wrap">
                <el-avatar :size="34" :src="userStore.user?.avatarUrl">
                  {{ userStore.nickname?.[0] || 'U' }}
                </el-avatar>
                <span class="uname">{{ userStore.nickname }}</span>
                <el-icon class="arrow"><ArrowDown /></el-icon>
              </div>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                  <el-dropdown-item command="chat">我的消息</el-dropdown-item>
                  <el-dropdown-item command="orders">我的订单</el-dropdown-item>
                  <el-dropdown-item command="swap">换物中心</el-dropdown-item>
                  <el-dropdown-item command="credit">我的信用</el-dropdown-item>
                  <el-dropdown-item command="tickets">异常反馈</el-dropdown-item>
                  <el-dropdown-item v-if="userStore.isSeller" command="seller">卖家中心</el-dropdown-item>
                  <el-dropdown-item v-if="userStore.isAdmin" command="admin">管理后台</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <el-button text @click="$router.push('/login')">登录</el-button>
          </template>
        </div>
      </div>
    </header>

    <main class="main">
      <router-view v-slot="{ Component }">
        <transition name="fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>

    <footer class="footer">
      <div class="footer-inner">
        <div>
          <strong>校园闲置交易平台</strong>
          <p class="muted">广东工业大学 · 信息管理与信息系统 · 专业综合设计</p>
        </div>
        <div class="footer-links">
          <span>自提交付</span>
          <span>取件码核销</span>
          <span>信用互评</span>
        </div>
      </div>
    </footer>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search, ArrowDown, Bell } from '@element-plus/icons-vue'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '../stores/user'
import { api } from '../api'
import { connectWs, disconnectWs } from '../utils/ws'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const keyword = ref(route.query.keyword || '')
const unread = ref(0)
let pollTimer = null

function doSearch() {
  router.push({ path: '/', query: keyword.value ? { keyword: keyword.value } : {} })
}

async function refreshUnread() {
  if (!userStore.isLogin) {
    unread.value = 0
    return
  }
  try {
    const [chat, notif] = await Promise.all([api.chatUnread(), api.unreadNotifs()])
    unread.value = (chat.data.count || 0) + (notif.data.count || 0)
  } catch {
    /* 忽略轮询失败 */
  }
}

function onUnreadChanged() {
  refreshUnread()
}

async function onCommand(cmd) {
  if (cmd === 'logout') {
    try {
      await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
    } catch {
      return
    }
    userStore.logout()
    disconnectWs()
    router.push('/login')
    return
  }
  const map = {
    profile: '/profile',
    orders: '/orders',
    seller: '/seller/items',
    admin: '/admin',
    chat: '/chat',
    swap: '/swap',
    credit: '/credit',
    tickets: '/tickets'
  }
  if (map[cmd]) router.push(map[cmd])
}

watch(
  () => userStore.token,
  (t) => {
    if (t) {
      connectWs(t)
      refreshUnread()
    } else {
      disconnectWs()
      unread.value = 0
    }
  }
)

onMounted(() => {
  if (userStore.token) {
    connectWs(userStore.token)
    refreshUnread()
  }
  pollTimer = setInterval(refreshUnread, 30000)
  window.addEventListener('ct-unread-changed', onUnreadChanged)
})

onUnmounted(() => {
  if (pollTimer) clearInterval(pollTimer)
  window.removeEventListener('ct-unread-changed', onUnreadChanged)
})
</script>

<style scoped>
.site {
  min-height: 100%;
  display: flex;
  flex-direction: column;
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 100;
  background: rgba(246, 243, 236, 0.92);
  backdrop-filter: blur(12px);
  border-bottom: 0;
  box-shadow: none;
}

.topbar-inner {
  max-width: 1240px;
  margin: 0 auto;
  padding: 12px 24px;
  display: flex;
  align-items: center;
  gap: 26px;
}

.logo {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-shrink: 0;
}

.logo-mark {
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: radial-gradient(120% 120% at 30% 20%, #33604d 0%, #1d4233 62%, #16342a 100%);
  border: 1px solid rgba(255, 253, 248, 0.18);
  color: #f7f4ea;
  font-size: 17px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 3px 10px rgba(22, 52, 42, 0.18);
}

.logo-text {
  font-weight: 700;
  font-size: 17px;
  letter-spacing: -0.3px;
}

.search {
  flex: 1;
  max-width: 320px;
}

/* 顶部搜索弱化成幽灵样式，把视觉重点让给首页 Hero 搜索 */
.search :deep(.el-input__wrapper) {
  background: transparent;
  box-shadow: inset 0 0 0 1px transparent;
  border-radius: 20px;
  padding-left: 14px;
  transition: all 0.18s;
}

.search :deep(.el-input__wrapper:hover) {
  box-shadow: inset 0 0 0 1px var(--line);
}

.search :deep(.el-input__wrapper.is-focus) {
  background: #fff;
  box-shadow: inset 0 0 0 1px var(--glaze-mist);
}

.search :deep(.el-input-group__append) {
  background: transparent;
  border: none;
  box-shadow: none;
  padding: 0 4px 0 0;
}

.search :deep(.el-input-group__append .el-button) {
  border: none;
  background: transparent;
  color: var(--ink-3);
}

.search :deep(.el-input-group__append .el-button:hover) {
  color: var(--glaze);
  background: transparent;
}

.nav {
  display: flex;
  gap: 22px;
  flex-shrink: 0;
  margin-left: auto;
}

.nav-item {
  font-size: 14.5px;
  color: #3d5346;
  padding: 9px 0;
  border-bottom: 0;
  transition: color 0.16s var(--ease);
}

.nav-item:hover {
  color: #16342a;
}

.nav-item.router-link-exact-active {
  color: #16342a;
  font-weight: 600;
  border-bottom-color: transparent;
}

.nav-admin {
  color: var(--gold-deep);
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  margin-left: auto;
}

/* 发布闲置：墨绿胶囊（对齐首页效果图） */
.actions :deep(.el-button--primary) {
  height: 42px;
  padding: 0 26px;
  border-radius: 999px;
  border-color: #1f4635;
  background: #1f4635;
  font-size: 14.5px;
  font-weight: 500;
  letter-spacing: 0.4px;
  box-shadow: 0 6px 16px rgba(24, 56, 42, 0.16);
}

.actions :deep(.el-button--primary:hover),
.actions :deep(.el-button--primary:focus) {
  border-color: #17392b;
  background: #17392b;
}

.actions :deep(.el-button.is-text) {
  color: #3d5346;
}

.actions :deep(.el-button.is-text:hover) {
  color: #16342a;
  background: rgba(31, 70, 53, 0.07);
}

.msg-entry {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 9px;
  color: var(--ink-2);
  transition: all 0.15s;
}

.msg-entry:hover {
  background: rgba(31, 70, 53, 0.08);
  color: #16342a;
}

.msg-badge :deep(.el-badge__content) {
  background: var(--gold);
  border: none;
  font-size: 10px;
  height: 15px;
  line-height: 15px;
  padding: 0 4px;
}

.avatar-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}

.uname {
  font-size: 13.5px;
  max-width: 90px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #2b4235;
}

.arrow {
  font-size: 12px;
  color: var(--ink-3);
}

.main {
  flex: 1;
}

.footer {
  border-top: 0;
  background: var(--porcelain-3);
  margin-top: 40px;
  position: relative;
}

/* 页脚收口的一道金线 */
.footer::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 1px;
  background: linear-gradient(
    90deg,
    rgba(201, 168, 106, 0) 0%,
    rgba(201, 168, 106, 0.55) 24%,
    rgba(176, 141, 87, 0.75) 50%,
    rgba(201, 168, 106, 0.55) 76%,
    rgba(201, 168, 106, 0) 100%
  );
}

.footer-inner {
  max-width: 1240px;
  margin: 0 auto;
  padding: 26px 24px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.footer p {
  margin: 4px 0 0;
  font-size: 12px;
}

.footer-links {
  display: flex;
  gap: 18px;
  font-size: 12px;
  color: var(--ink-3);
}

@media (max-width: 900px) {
  .nav,
  .search {
    display: none;
  }
}
</style>
