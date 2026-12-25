import { ref } from 'vue'
import { cancelReservation } from '@/api/reservation'
import { autoRefundTarget } from '@/utils/reservationView'
import { confirmSelfCancel } from '@/utils/selfCancel'

function doneText(r) {
  if (r.autoRefundAmount > 0) return `已取消預約，款項將退回${autoRefundTarget(r)}`
  return r.manualRefundAmount > 0 ? '已取消預約，請聯絡店家處理退款' : '已取消預約'
}

/**
 * 會員自行取消。從按下按鈕到處理完，再按都不會有作用；
 * cancellingId 只在送出後才有值（線上退款可能要等一下）：確認視窗開著時若停用按鈕，關閉後鍵盤焦點會回不去
 */
export function useReservationCancel({ onDone }) {
  const cancellingId = ref(null)
  let busy = false

  async function cancel(row) {
    if (busy) return
    busy = true
    try {
      if (!(await confirmSelfCancel(row))) return
      cancellingId.value = row.id
      try {
        await cancelReservation(row.id)
        ElMessage.success(doneText(row))
      } catch {
        // 原因已由 request 攔截器顯示（例如停在頁面上直到超過期限）；一樣重新載入，讓按鈕與狀態更新
      }
      onDone()
    } finally {
      cancellingId.value = null
      busy = false
    }
  }

  return { cancellingId, cancel }
}
