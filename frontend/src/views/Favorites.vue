<template>
  <div class="page">
    <h1 class="page-title">我的收藏</h1>
    <p class="page-desc">收藏的物品降价或状态变化时，会在这里第一时间看到</p>

    <div v-loading="loading">
      <div v-if="items.length" class="grid-items">
        <ItemCard v-for="it in items" :key="it.itemId" :item="it" @fav-change="onFavChange" />
      </div>
      <div v-else-if="!loading" class="empty">
        <el-empty description="还没有收藏任何物品">
          <el-button type="primary" @click="$router.push('/')">去逛逛</el-button>
        </el-empty>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { api } from '../api'
import ItemCard from './ItemCard.vue'

const loading = ref(false)
const items = ref([])

async function load() {
  loading.value = true
  try {
    const res = await api.favorites({ page: 1, size: 50 })
    items.value = res.data.list
  } finally {
    loading.value = false
  }
}

function onFavChange(item) {
  if (!item.favorited) {
    items.value = items.value.filter((i) => i.itemId !== item.itemId)
  }
}

onMounted(load)
</script>
