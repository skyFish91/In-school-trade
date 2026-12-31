import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { api } from '../api'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('ct_token') || '')
  const user = ref(JSON.parse(localStorage.getItem('ct_user') || 'null'))

  const isLogin = computed(() => !!token.value)
  const isAdmin = computed(() => user.value?.role === 9)
  const isGraduated = computed(() => !!user.value?.graduated)
  const nickname = computed(() => user.value?.nickname || '')

  function persist(t, u) {
    token.value = t
    user.value = u
    localStorage.setItem('ct_token', t)
    localStorage.setItem('ct_user', JSON.stringify(u))
  }

  async function login(form) {
    const res = await api.login(form)
    const { token: t, ...u } = res.data
    persist(t, u)
    return u
  }

  async function register(form) {
    const res = await api.register(form)
    const { token: t, ...u } = res.data
    persist(t, u)
    return u
  }

  async function refresh() {
    if (!token.value) return null
    const res = await api.me()
    const u = {
      userId: res.data.userId,
      nickname: res.data.nickname,
      studentNo: res.data.studentNo,
      role: res.data.role,
      avatarUrl: res.data.avatarUrl,
      authStatus: res.data.authStatus,
      creditScore: res.data.creditScore,
      graduated: !!res.data.graduated
    }
    user.value = u
    localStorage.setItem('ct_user', JSON.stringify(u))
    return res.data
  }

  function logout() {
    token.value = ''
    user.value = null
    localStorage.removeItem('ct_token')
    localStorage.removeItem('ct_user')
  }

  return { token, user, isLogin, isAdmin, isGraduated, nickname, login, register, refresh, logout }
})
