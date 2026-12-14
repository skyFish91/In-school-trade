<template>
  <div class="pickup-page">
    <div class="page-head">
      <h2>取件核销</h2>
      <p class="sub">自提点管理员凭买家出示的取件码核销，核销后订单立即完成</p>
    </div>

    <div class="verify-card">
      <div class="input-row">
        <el-input
          v-model="code"
          class="code-input"
          placeholder="输入 6 位取件码"
          size="large"
          maxlength="6"
          :disabled="busy"
          @keyup.enter="preview"
          clearable
        >
          <template #prefix><el-icon><CircleCheck /></el-icon></template>
        </el-input>
        <el-button type="primary" size="large" :loading="previewing" :disabled="code.length !== 6" @click="preview">
          查询
        </el-button>
      </div>
      <p class="hint">买家在「我的订单」中查看取件码；查询不会消耗取件码</p>
    </div>

    <!-- 预览结果 -->
    <div v-if="info" class="order-card">
      <div class="order-head">
        <span class="order-no">订单号 {{ info.orderNo }}</span>
        <el-tag type="warning" effect="light">待取件</el-tag>
      </div>

      <div class="order-body">
        <div class="goods">
          <div class="goods-title">{{ info.itemTitle }}</div>
          <div class="goods-meta">
            <span v-if="info.tradeType === 1">现金交易</span>
            <span v-else>以物换物</span>
            <span class="dot">·</span>
            <span class="amount">¥ {{ info.amount }}</span>
          </div>
        </div>

        <div class="parties">
          <div class="party">
            <span class="label">卖家</span>
            <span class="name">{{ info.sellerNickname }}</span>
            <span class="no">{{ info.sellerStudentNo }}</span>
          </div>
          <el-icon class="swap"><Right /></el-icon>
          <div class="party">
            <span class="label">买家</span>
            <span class="name">{{ info.buyerNickname }}</span>
            <span class="no">{{ info.buyerStudentNo }}</span>
          </div>
        </div>

        <div class="expire" v-if="info.expireAt">
          <span class="label">取件码有效期至</span>
          <span>{{ formatTime(info.expireAt) }}</span>
        </div>
      </div>

      <div class="confirm-row">
        <el-button size="large" @click="reset" :disabled="busy">取消</el-button>
        <el-button type="primary" size="large" :loading="verifying" @click="verify">
          确认核销，完成交易
        </el-button>
      </div>
    </div>

    <!-- 核销成功 -->
    <el-result
      v-if="done"
      icon="success"
      title="核销成功"
      :sub-title="`订单 ${done.orderNo} 已完成 · ${done.itemTitle}`"
    >
      <template #extra>
        <el-button type="primary" @click="reset">继续核销下一单</el-button>
        <el-button @click="$router.push('/admin/orders')">查看订单监控</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CircleCheck, Right } from '@element-plus/icons-vue'
import { api } from '../../api'

const code = ref('')
const info = ref(null)
const done = ref(null)
const previewing = ref(false)
const verifying = ref(false)
const busy = ref(false)

async function preview() {
  if (code.value.length !== 6) return
  previewing.value = true
  done.value = null
  try {
    const res = await api.pickupPreview(code.value.trim())
    info.value = res.data
  } catch (e) {
    info.value = null
  } finally {
    previewing.value = false
  }
}

async function verify() {
  verifying.value = true
  busy.value = true
  try {
    const res = await api.pickupVerify(code.value.trim())
    done.value = res.data
    info.value = null
    code.value = ''
  } catch (e) {
    /* 错误信息已由拦截器提示 */
  } finally {
    verifying.value = false
    busy.value = false
  }
}

function reset() {
  info.value = null
  done.value = null
  code.value = ''
}

function formatTime(t) {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 16)
}
</script>

<style scoped>
.pickup-page {
  max-width: 640px;
}

.page-head h2 {
  margin: 0 0 4px;
  font-size: 20px;
}

.sub {
  margin: 0 0 18px;
  color: var(--ink-3);
  font-size: 13px;
}

.verify-card {
  background: #fff;
  border-radius: 16px;
  padding: 22px;
  box-shadow: var(--shadow);
}

.input-row {
  display: flex;
  gap: 12px;
}

.code-input :deep(.el-input__inner) {
  font-size: 22px;
  letter-spacing: 6px;
  font-weight: 600;
}

.hint {
  margin: 10px 0 0;
  font-size: 12.5px;
  color: var(--ink-3);
}

.order-card {
  margin-top: 16px;
  background: #fff;
  border-radius: 16px;
  overflow: hidden;
  box-shadow: var(--shadow);
}

.order-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  border-bottom: 1px solid var(--line);
}

.order-no {
  font-size: 13px;
  color: var(--ink-2);
  font-family: Consolas, monospace;
}

.order-body {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.goods-title {
  font-size: 16px;
  font-weight: 600;
}

.goods-meta {
  margin-top: 6px;
  font-size: 13px;
  color: var(--ink-2);
}

.dot {
  margin: 0 6px;
}

.amount {
  color: var(--gold);
  font-weight: 700;
  font-size: 15px;
}

.parties {
  display: flex;
  align-items: center;
  gap: 18px;
  background: var(--porcelain-3);
  border-radius: 10px;
  padding: 12px 16px;
}

.party {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex: 1;
}

.party .label {
  font-size: 12px;
  color: var(--ink-3);
}

.party .name {
  font-weight: 600;
  font-size: 14px;
}

.party .no {
  font-size: 12px;
  color: var(--ink-3);
}

.swap {
  color: var(--brand);
}

.expire {
  font-size: 12.5px;
  color: var(--ink-3);
}

.expire .label {
  margin-right: 8px;
}

.confirm-row {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 20px;
  border-top: 1px solid var(--line);
}
</style>
