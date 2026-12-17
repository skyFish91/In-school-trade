<template>
  <div class="item-card" @click="$router.push(`/item/${item.itemId}`)">
    <div class="thumb">
      <img v-if="item.coverUrl" :src="item.coverUrl" :alt="item.title" loading="lazy" />
      <div v-else class="no-img">{{ item.title?.[0] || '物' }}</div>
      <span v-if="item.status !== 2" class="status-badge" :class="statusClass">
        {{ statusText }}
      </span>
      <span v-if="isRent" class="rent-badge">
        <el-icon><Timer /></el-icon> 可租 ¥{{ formatPrice(item.rentPrice) }}/天
      </span>
      <button class="fav" :class="{ on: item.favorited }" @click.stop="toggleFav">
        <el-icon><StarFilled v-if="item.favorited" /><Star v-else /></el-icon>
      </button>
    </div>
    <div class="info">
      <h3 class="title">{{ item.title }}</h3>
      <div class="bottom">
        <span class="price">{{ formatPrice(item.price) }}</span>
        <span class="seller">
          <el-icon><User /></el-icon>{{ item.sellerNickname }}
        </span>
      </div>
      <div class="tags">
        <span class="cond">{{ conditionText }}</span>
        <span v-for="t in (item.tags || []).slice(0, 2)" :key="t" class="tag-chip">{{ t }}</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { Star, StarFilled, User, Timer } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { useUserStore } from '../stores/user'

const props = defineProps({ item: { type: Object, required: true } })
const emit = defineEmits(['fav-change'])
const userStore = useUserStore()

const condMap = { 1: '全新', 2: '九成新', 3: '八成新', 4: '七成新及以下' }
const conditionText = computed(() => condMap[props.item.conditionLevel] || '')
const isRent = computed(() => Number(props.item.rentEnabled) === 1)

const statusMap = { 1: '待审核', 3: '已预定', 4: '已下架', 5: '已售出', 6: '审核未通过' }
const statusText = computed(() => statusMap[props.item.status] || '')
const statusClass = computed(() => {
  if (props.item.status === 3) return 'reserved'
  if (props.item.status === 5) return 'sold'
  if (props.item.status === 6) return 'rejected'
  return 'off'
})

function formatPrice(p) {
  const n = Number(p || 0)
  return n % 1 === 0 ? n.toFixed(0) : n.toFixed(2)
}

async function toggleFav() {
  if (!userStore.isLogin) {
    ElMessage.warning('请先登录')
    return
  }
  if (props.item.favorited) {
    await api.removeFavorite(props.item.itemId)
    props.item.favorited = false
  } else {
    await api.addFavorite(props.item.itemId)
    props.item.favorited = true
    ElMessage.success('已收藏')
  }
  emit('fav-change', props.item)
}
</script>

<style scoped>
.item-card {
  background: var(--card);
  border-radius: 18px;
  overflow: hidden;
  border: 1px solid var(--line);
  cursor: pointer;
  transition: transform 0.22s var(--ease), box-shadow 0.22s var(--ease), border-color 0.22s var(--ease);
  display: flex;
  flex-direction: column;
}

.item-card:hover {
  transform: translateY(-4px);
  border-color: transparent;
  box-shadow: 0 16px 36px rgba(27, 46, 38, 0.13);
}

.thumb {
  position: relative;
  aspect-ratio: 4 / 3;
  background: #edf1f0;
  overflow: hidden;
}

.thumb::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(180deg, rgba(10, 24, 22, 0.16) 0%, rgba(10, 24, 22, 0) 34%);
  pointer-events: none;
}

.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.45s var(--ease);
}

.item-card:hover .thumb img {
  transform: scale(1.045);
}

.no-img {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 40px;
  color: #cfdcd3;
  font-weight: 700;
}

.status-badge {
  position: absolute;
  z-index: 1;
  left: 10px;
  top: 10px;
  padding: 2px 9px;
  border-radius: 20px;
  font-size: 11px;
  letter-spacing: 0.3px;
  color: #fff;
  font-weight: 600;
  backdrop-filter: blur(6px);
}

.status-badge.off { background: rgba(70, 97, 94, 0.82); }
.status-badge.reserved { background: rgba(176, 141, 87, 0.92); }
.status-badge.sold { background: rgba(43, 71, 68, 0.88); }
.status-badge.rejected { background: rgba(168, 75, 68, 0.88); }

.rent-badge {
  position: absolute;
  z-index: 1;
  left: 10px;
  bottom: 10px;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px 9px;
  border-radius: 20px;
  font-size: 11px;
  letter-spacing: 0.2px;
  color: #fffdf8;
  font-weight: 600;
  background: linear-gradient(135deg, #b98b3f, #a5762f);
  box-shadow: 0 3px 10px rgba(120, 84, 30, 0.28);
}

.fav {
  position: absolute;
  z-index: 1;
  right: 9px;
  top: 9px;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  border: none;
  background: rgba(255, 255, 255, 0.86);
  color: #93a3a0;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  font-size: 14px;
  backdrop-filter: blur(6px);
  transition: all 0.18s var(--ease);
}

.fav:hover {
  background: #fff;
  color: var(--gold);
  transform: scale(1.08);
}

.fav.on {
  color: var(--gold);
}

.info {
  padding: 13px 14px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
}

.title {
  font-size: 14px;
  font-weight: 600;
  margin: 0;
  line-height: 1.45;
  color: var(--ink-green);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.tags {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  order: 3;
  margin-top: auto;
}

.cond {
  font-size: 11px;
  line-height: 1.6;
  color: var(--glaze-dark);
  background: var(--glaze-soft);
  padding: 0 7px;
  border-radius: 5px;
}

.bottom {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  order: 2;
}

.price {
  font-size: 19px;
  letter-spacing: -0.4px;
  line-height: 1.2;
}

.seller {
  display: flex;
  align-items: center;
  gap: 3px;
  font-size: 11.5px;
  color: var(--ink-3);
  max-width: 104px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex-shrink: 0;
}
</style>
