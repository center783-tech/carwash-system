import { ref, getCurrentInstance, onBeforeUnmount } from 'vue'
import { payByNewebPay, payByLinePay, chooseCashPayment } from '@/api/payment'
import { choseCash } from '@/utils/reservationView'

const WAYS = [
  { method: 'CREDIT_CARD', title: '信用卡付款', hint: '前往刷卡頁面' },
  { method: 'LINE_PAY', title: 'LINE Pay 付款', hint: '用 LINE 完成付款' },
  { method: 'CASH', title: '現場付現', hint: '到店時再付款' }
]

/** 已經選了現場付現的，只再列出線上付款 */
export const payWays = (r) => WAYS.filter((w) => w.method !== 'CASH' || !choseCash(r))

/**
 * 會員付款：立即付款 → 選方式 →（超過自行取消期限時先提醒，在 api/payment.js）→ 建立付款單。
 * 從選好方式到處理完，payingId 都有值，期間再按任何付款按鈕都不會有作用，所以一次操作只會建立一筆付款單。
 */
export function useReservationPay({ onCashChosen, onLineApp, onFailed }) {
  const payTarget = ref(null)
  const payVisible = ref(false)
  const payingId = ref(null)

  function openPay(row) {
    if (payingId.value != null) return
    payTarget.value = row
    payVisible.value = true
  }

  async function choosePay(method) {
    if (payingId.value != null || !payTarget.value) return
    const id = payTarget.value.id
    payingId.value = id
    payVisible.value = false
    let leaving = false // 整頁正在跳到付款頁：離開前都維持鎖住
    try {
      leaving = await pay(id, method)
    } catch {
      onFailed() // 原因已由 request 攔截器顯示；重新載入，讓狀態是最新的
    } finally {
      if (!leaving) payingId.value = null
    }
  }

  async function pay(id, method) {
    if (method === 'CASH') {
      if (!(await chooseCashPayment(id))) return backToWays()
      ElMessage.success('已選擇現場付現，請於到場時付款')
      onCashChosen()
      return false
    }
    const result = method === 'LINE_PAY' ? await payByLinePay(id) : await payByNewebPay(id, method)
    if (!result) return backToWays()
    if (result === 'app') {
      onLineApp()
      return false
    }
    return true
  }

  // 在付款前提醒按了返回：回到選擇付款方式
  function backToWays() {
    payVisible.value = true
    return false
  }

  // 在付款頁按上一頁，瀏覽器可能直接還原這一頁（bfcache），要把鎖解開才能重新付款
  const onPageShow = (e) => { if (e.persisted) payingId.value = null }
  window.addEventListener('pageshow', onPageShow)
  if (getCurrentInstance()) onBeforeUnmount(() => window.removeEventListener('pageshow', onPageShow))

  return { payTarget, payVisible, payingId, openPay, choosePay }
}
