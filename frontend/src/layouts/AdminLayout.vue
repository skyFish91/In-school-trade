<template>
  <div class="admin">
    <aside class="aside">
      <div class="brand">
        <span class="brand-mark">闲</span>
        <div>
          <div class="brand-name">校园闲置</div>
          <div class="brand-sub">运营管理后台</div>
        </div>
      </div>

      <el-menu :default-active="activeMenu" router class="menu" background-color="transparent">
        <el-menu-item index="/admin/dashboard">
          <el-icon><DataLine /></el-icon><span>数据看板</span>
        </el-menu-item>
        <el-menu-item index="/admin/items">
          <el-icon><Goods /></el-icon><span>物品审核</span>
        </el-menu-item>
        <el-menu-item index="/admin/auths">
          <el-icon><Postcard /></el-icon><span>实名审核</span>
        </el-menu-item>
        <el-menu-item index="/admin/users">
          <el-icon><User /></el-icon><span>用户管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/orders">
          <el-icon><Tickets /></el-icon><span>订单监控</span>
        </el-menu-item>
        <el-menu-item index="/admin/pickup">
          <el-icon><CircleCheck /></el-icon><span>取件核销</span>
        </el-menu-item>
        <el-menu-item index="/admin/pickup-monitor">
          <el-icon><Timer /></el-icon><span>滞留监控</span>
        </el-menu-item>
        <el-menu-item index="/admin/tickets">
          <el-icon><ChatDotSquare /></el-icon><span>工单与举报</span>
        </el-menu-item>
        <el-menu-item index="/admin/dictionary">
          <el-icon><Collection /></el-icon><span>分类与自提点</span>
        </el-menu-item>
        <el-menu-item index="/admin/credit-rules">
          <el-icon><Medal /></el-icon><span>信用规则</span>
        </el-menu-item>
        <el-menu-item index="/admin/announcements">
          <el-icon><Bell /></el-icon><span>公告管理</span>
        </el-menu-item>
      </el-menu>

      <div class="aside-foot">
        <el-button text :icon="Back" @click="$router.push('/')">返回前台</el-button>
      </div>
    </aside>

    <div class="content">
      <header class="admin-top">
        <h1 class="title">{{ pageTitle }}</h1>
        <div class="right">
          <el-tag type="success" effect="light" size="small">管理员</el-tag>
          <span class="who">{{ userStore.nickname }}</span>
          <el-button text @click="logout">退出</el-button>
        </div>
      </header>
      <div class="body">
        <router-view />
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { DataLine, Goods, Postcard, User, Tickets, Bell, Back, CircleCheck, Timer, ChatDotSquare, Collection, Medal } from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const activeMenu = computed(() => route.path)

const titles = {
  '/admin/dashboard': '数据看板',
  '/admin/items': '物品审核',
  '/admin/auths': '实名审核',
  '/admin/users': '用户管理',
  '/admin/orders': '订单监控',
  '/admin/pickup': '取件核销',
  '/admin/pickup-monitor': '自提点滞留监控',
  '/admin/tickets': '工单与举报',
  '/admin/dictionary': '分类与自提点',
  '/admin/credit-rules': '信用规则',
  '/admin/announcements': '公告管理'
}
const pageTitle = computed(() => titles[route.path] || '管理后台')

function logout() {
  userStore.logout()
  router.push('/login')
}
</script>

<style scoped>
.admin {
  display: flex;
  min-height: 100vh;
  background: var(--bg);
}

.aside {
  width: 216px;
  flex-shrink: 0;
  background: linear-gradient(180deg, #12271f 0%, #0e1f19 60%, #0b1813 100%);
  color: #fff;
  display: flex;
  flex-direction: column;
  position: sticky;
  top: 0;
  height: 100vh;
  box-shadow: 1px 0 0 rgba(201, 168, 106, 0.16);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.brand-mark {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: linear-gradient(140deg, rgba(201, 168, 106, 0.24), rgba(201, 168, 106, 0.1));
  border: 1px solid rgba(201, 168, 106, 0.5);
  color: #f0dfbc;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
}

.brand-name {
  font-weight: 700;
  font-size: 15px;
}

.brand-sub {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.5);
}

.menu {
  flex: 1;
  border-right: none;
  padding: 10px 8px;
}

.menu :deep(.el-menu-item) {
  color: rgba(255, 255, 255, 0.72);
  border-radius: 8px;
  margin-bottom: 4px;
  height: 44px;
}

.menu :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.08);
  color: #fff;
}

.menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(90deg, rgba(47, 91, 74, 0.95) 0%, rgba(31, 70, 53, 0.72) 100%);
  color: #f7efdd;
  font-weight: 600;
  box-shadow: inset 2px 0 0 #c9a86a;
}

.aside-foot {
  padding: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.aside-foot :deep(.el-button) {
  color: rgba(255, 255, 255, 0.7);
}

.content {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.admin-top {
  height: 62px;
  background: #fff;
  border-bottom: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  position: sticky;
  top: 0;
  z-index: 20;
}

.title {
  font-size: 17px;
  margin: 0;
  font-weight: 700;
}

.right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.who {
  font-size: 13px;
  color: var(--ink-2);
}

.body {
  padding: 22px 24px 50px;
}
</style>
