import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('ct_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      ElMessage.error(body.message || '操作失败')
      if (body.code === 40101) {
        localStorage.removeItem('ct_token')
        localStorage.removeItem('ct_user')
        if (!location.hash.includes('/login')) {
          location.hash = '#/login'
        }
      }
      return Promise.reject(new Error(body.message))
    }
    return body
  },
  (err) => {
    const msg = err.response?.data?.message || err.message || '网络异常'
    ElMessage.error(msg)
    if (err.response?.status === 401) {
      localStorage.removeItem('ct_token')
      location.hash = '#/login'
    }
    return Promise.reject(err)
  }
)

export default http

/* ---------------- 接口封装 ---------------- */
export const api = {
  // 鉴权
  login: (data) => http.post('/auth/login', data),
  register: (data) => http.post('/auth/register', data),
  me: () => http.get('/auth/me'),
  updateProfile: (data) => http.put('/auth/profile', data),
  changePassword: (data) => http.put('/auth/password', data),
  realname: (data) => http.post('/auth/realname', data),

  // 公共
  categories: () => http.get('/categories'),
  pickupPoints: () => http.get('/pickup-points'),
  announcements: () => http.get('/announcements'),
  publicStats: () => http.get('/stats/public'),
  userProfile: (id) => http.get(`/users/${id}/profile`),
  upload: (file) => {
    const fd = new FormData()
    fd.append('file', file)
    return http.post('/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
  },

  // 物品
  items: (params) => http.get('/items', { params }),
  item: (id) => http.get(`/items/${id}`),
  createItem: (data) => http.post('/items', data),
  updateItem: (id, data) => http.put(`/items/${id}`, data),
  changeItemStatus: (id, status) => http.put(`/items/${id}/status`, { status }),
  deleteItem: (id) => http.delete(`/items/${id}`),
  myItems: (params) => http.get('/items/mine', { params }),

  // 收藏
  addFavorite: (id) => http.post(`/favorites/${id}`),
  removeFavorite: (id) => http.delete(`/favorites/${id}`),
  favorites: (params) => http.get('/favorites', { params }),

  // 订单
  createOrder: (data) => http.post('/orders', data),
  orders: (params) => http.get('/orders', { params }),
  order: (id) => http.get(`/orders/${id}`),
  confirmOrder: (id) => http.put(`/orders/${id}/confirm`),
  cancelOrder: (id, reason) => http.put(`/orders/${id}/cancel`, { reason }),
  deliverOrder: (id, data) => http.post(`/orders/${id}/deliver`, data),
  pickupOrder: (id, code) => http.post(`/orders/${id}/pickup`, { code }),
  reviewOrder: (id, data) => http.post(`/orders/${id}/review`, data),

  // 管理端
  adminStats: () => http.get('/admin/stats'),
  adminItems: (params) => http.get('/admin/items', { params }),
  auditItem: (id, data) => http.put(`/admin/items/${id}/audit`, data),
  adminAuths: (params) => http.get('/admin/auths', { params }),
  auditAuth: (id, data) => http.put(`/admin/auths/${id}/audit`, data),
  adminUsers: (params) => http.get('/admin/users', { params }),
  banUser: (id, data) => http.put(`/admin/users/${id}/status`, data),
  adminOrders: (params) => http.get('/admin/orders', { params }),
  pickupPreview: (code) => http.get('/admin/pickup/preview', { params: { code } }),
  pickupVerify: (code) => http.post('/admin/pickup/verify', { code }),
  adminAnnouncements: () => http.get('/admin/announcements'),
  saveAnnouncement: (data) => http.post('/admin/announcements', data),
  deleteAnnouncement: (id) => http.delete(`/admin/announcements/${id}`),

  // ---------------- 迭代 2：聊天与议价 ----------------
  openChat: (data) => http.post('/chat/sessions', data),
  chatSessions: () => http.get('/chat/sessions'),
  chatSession: (id) => http.get(`/chat/sessions/${id}`),
  chatMessages: (id, params) => http.get(`/chat/sessions/${id}/messages`, { params }),
  sendMessage: (id, data) => http.post(`/chat/sessions/${id}/messages`, data),
  readChat: (id) => http.post(`/chat/sessions/${id}/read`),
  chatUnread: () => http.get('/chat/unread'),
  quoteBargain: (id, price) => http.post(`/chat/sessions/${id}/bargains`, { price }),
  chatBargains: (id) => http.get(`/chat/sessions/${id}/bargains`),
  respondBargain: (bargainId, data) => http.put(`/chat/bargains/${bargainId}/respond`, data),

  // ---------------- 迭代 2：自提时段 ----------------
  pickupSlots: (pointId, days = 3) => http.get(`/pickup-points/${pointId}/slots`, { params: { days } }),
  changeOrderSlot: (id, slotId) => http.put(`/orders/${id}/slot`, { slotId }),
  urgeOrder: (id) => http.post(`/orders/${id}/urge`),
  orderTimeline: (id) => http.get(`/orders/${id}/timeline`),

  // ---------------- 迭代 2：通知 / 工单 / 举报 ----------------
  notifications: (params) => http.get('/notifications', { params }),
  unreadNotifs: () => http.get('/notifications/unread-count'),
  readNotifs: (ids) => http.post('/notifications/read', { ids }),
  readNotif: (id) => http.post(`/notifications/${id}/read`),
  createTicket: (data) => http.post('/tickets', data),
  myTickets: (params) => http.get('/tickets', { params }),
  ticketDetail: (id) => http.get(`/tickets/${id}`),
  reportTarget: (data) => http.post('/tickets/reports', data),

  // ---------------- 迭代 2：管理端治理 ----------------
  pickupOverview: () => http.get('/admin/pickup/overview'),
  pickupPending: (params) => http.get('/admin/pickup/pending', { params }),
  adminRemind: (orderId) => http.post(`/admin/pickup/${orderId}/remind`),
  adminDispose: (orderId, data) => http.post(`/admin/pickup/${orderId}/dispose`, data),
  expireScan: () => http.post('/admin/pickup/expire-scan'),
  adminTickets: (params) => http.get('/admin/tickets', { params }),
  adminTicketDetail: (id) => http.get(`/admin/tickets/${id}`),
  handleTicket: (id, data) => http.put(`/admin/tickets/${id}/handle`, data),
  adminReports: (params) => http.get('/admin/reports', { params }),
  handleReport: (id, data) => http.put(`/admin/reports/${id}/handle`, data),
  adminSlots: (params) => http.get('/admin/pickup-slots', { params }),
  genSlots: (data) => http.post('/admin/pickup-slots', data),
  deleteSlot: (id) => http.delete(`/admin/pickup-slots/${id}`),
  adminCategories: () => http.get('/admin/categories'),
  saveCategory: (data) => http.post('/admin/categories', data),
  deleteCategory: (id) => http.delete(`/admin/categories/${id}`),
  adminPoints: () => http.get('/admin/pickup-points'),
  savePoint: (data) => http.post('/admin/pickup-points', data),
  disablePoint: (id) => http.delete(`/admin/pickup-points/${id}`),
  creditRules: () => http.get('/admin/credit-rules'),
  saveCreditRule: (id, data) => http.put(`/admin/credit-rules/${id}`, data),

  // ---------------- 迭代 3：换物 / 求购 / 信用 ----------------
  createSwap: (data) => http.post('/swaps', data),
  mySwaps: (box) => http.get('/swaps', { params: { box } }),
  respondSwap: (id, data) => http.put(`/swaps/${id}/respond`, data),
  swapCandidates: (wantItemId) => http.get(`/swaps/candidates/${wantItemId}`),
  withdrawSwap: (id) => http.put(`/swaps/${id}/withdraw`),
  settleOrder: (id) => http.post(`/orders/${id}/settle`),
  createDemand: (data) => http.post('/demands', data),
  demands: (params) => http.get('/demands', { params }),
  myDemands: () => http.get('/demands/mine'),
  closeDemand: (id) => http.put(`/demands/${id}/close`),
  respondDemand: (id, data) => http.post(`/demands/${id}/respond`, data),
  myCredit: () => http.get('/credit/me'),
  userCredit: (userId) => http.get(`/credit/users/${userId}`)
}

/** 图片地址：/uploads/xx.svg -> 完整地址 */
export function imgUrl(url) {
  if (!url) return ''
  if (url.startsWith('http')) return url
  return url
}
