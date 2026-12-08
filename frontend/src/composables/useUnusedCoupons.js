import { ref, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { listMyCoupons } from '@/api/coupon'
import { useAuthStore } from '@/store/auth'

const REFETCH_MS = 30 * 1000

function localToday() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

// 登入會員「還沒使用、還沒過期」的優惠券張數；導覽列選單用來在「優惠券」旁顯示數量
// 沒使用、沒過期、也不是正在現場出示中（出示中的倒數結束就會變已使用）
export function useUnusedCoupons() {
  const route = useRoute()
  const authStore = useAuthStore()
  const coupons = ref([])
  let lastFetch = 0

  const count = computed(() => {
    if (!authStore.isLoggedIn) return 0
    const today = localToday()
    return coupons.value.filter(
      (c) => c.isUsed === 0 && c.redeemRemainingSeconds == null && (!c.endDate || c.endDate >= today)
    ).length
  })

  async function load(force = false) {
    if (!authStore.isLoggedIn || !authStore.userId) {
      coupons.value = []
      return
    }
    if (!force && Date.now() - lastFetch < REFETCH_MS) return
    lastFetch = Date.now()
    try {
      coupons.value = await listMyCoupons(authStore.userId)
    } catch {
      // 數量只是提示，取不到就不顯示
      coupons.value = []
    }
  }

  // 登入、登出或換帳號：立刻重抓
  watch(() => [authStore.userId, authStore.token], () => load(true), { immediate: true })
  // 換頁時（例如在優惠券頁用完回來）最多每 30 秒更新一次
  watch(() => route.path, () => load())

  return { count }
}
