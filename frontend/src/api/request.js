import axios from 'axios'
import { useAuthStore, useAdminAuthStore, isAdminPath } from '@/store/auth'
import router from '@/router'
import { getAdminBranchId, getMemberBranchId } from '@/utils/branchContext'

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 10000
})

// 後台頁面帶後台的 token，其他頁面帶會員的 token
function onAdminPage() {
  return isAdminPath(router.currentRoute.value.path)
}

function currentAuthStore() {
  return onAdminPage() ? useAdminAuthStore() : useAuthStore()
}

// 建立資料時，這些端點的 body 要帶分店（後端 DTO 有 branchId 欄位；其他 DTO 不認識這個欄位會被拒絕，所以只限這幾個）
const BODY_BRANCH_URLS = [
  /^\/services$/,
  /^\/employees$/,
  /^\/coupons$/,
  /^\/admin\/zones$/,
  /^\/admin\/closed-dates(\/batch)?$/,
  /^\/admin\/session-overrides\/batch$/,
  /^\/admin\/settings\/weather$/
]

// 會員端：註冊、登入、忘記帳號／密碼、LIFF 登入的 body 要帶選的分店（會員帳號每間分店各自獨立）
const MEMBER_BODY_BRANCH_URLS = [
  /^\/members\/(register|login|forgot-username|forgot-password)$/,
  /^\/members\/line\/liff-login$/
]

// 每個請求自動帶上 Authorization header 與目前的分店
request.interceptors.request.use((config) => {
  const authStore = currentAuthStore()
  if (authStore.token) {
    config.headers.Authorization = `Bearer ${authStore.token}`
  }

  // 分店：後台只有總部會選（店長與店員後端固定成自己的分店）；會員端用登入／註冊時選的分店。
  // 用 query 帶，後端不需要的端點會直接忽略；明確指定 branchId 的請求不覆蓋
  const url = config.url || ''
  const admin = onAdminPage()
  const branchId = admin ? (authStore.role === 'ADMIN' ? getAdminBranchId() : null) : getMemberBranchId()
  if (branchId != null && !/^\/admin\/(login|branches)/.test(url)) {
    config.params = { branchId, ...(config.params || {}) }
    const method = (config.method || '').toLowerCase()
    const body = config.data
    const urls = admin ? BODY_BRANCH_URLS : MEMBER_BODY_BRANCH_URLS
    if ((method === 'post' || method === 'put') && body && typeof body === 'object'
        && !(body instanceof FormData) && body.branchId === undefined
        && urls.some((re) => re.test(url))) {
      config.data = { ...body, branchId }
    }
  }
  return config
})

// 統一處理後端的 ApiResponse { code, message, data } 格式，以及 401/403
request.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res.code !== 200) {
      ElMessage.error(res.message || '發生錯誤')
      return Promise.reject(new Error(res.message || 'Error'))
    }
    return res.data
  },
  (error) => {
    const status = error.response?.status
    const message = error.response?.data?.message || error.message

    if (status === 401) {
      ElMessage.error('請先登入或登入已過期')
      // 只登出目前這一邊，並回到對應的登入頁
      const admin = onAdminPage()
      currentAuthStore().logout()
      router.push(admin ? '/admin/login' : '/login')
    } else if (status === 403 && message.includes('兩步驟驗證設定')) {
      // 政策要求先啟用兩步驟驗證：其他後台功能在設定完成前都會被擋，帶去設定頁
      ElMessage.warning(message)
      if (router.currentRoute.value.path !== '/admin/security') router.push('/admin/security')
    } else if (status === 403) {
      ElMessage.error('權限不足，無法存取此功能')
    } else {
      ElMessage.error(message || '連線發生錯誤')
    }
    return Promise.reject(error)
  }
)

export default request
