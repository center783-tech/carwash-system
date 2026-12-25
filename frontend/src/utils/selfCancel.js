import { h } from 'vue'
import { getReservation, getSelfCancelPolicy } from '@/api/reservation'
import ReservationSummary from '@/components/reservation/ReservationSummary.vue'
import { money, refundText } from '@/utils/reservationView'

// 會員自行取消預約的期限。時數與「是否已超過期限」都由後端回傳（後端 SelfCancelPolicy），
// 前端不自己計算，才不會受客人裝置的時間或時區影響；這裡只負責文字與提醒視窗

const CANCELLABLE_STATUSES = ['PENDING', 'CONFIRMED']

export const selfCancelRuleText = (hours) => `預約開始前 ${hours} 小時內無法自行取消，如需協助請聯絡店家。`

/** 狀態還能取消，且還沒超過期限 */
export const canSelfCancel = (r) => CANCELLABLE_STATUSES.includes(r.status) && !r.selfCancelClosed

/** 狀態還能取消，但已超過期限：要說明為什麼沒有取消按鈕 */
export const isSelfCancelClosed = (r) => CANCELLABLE_STATUSES.includes(r.status) && !!r.selfCancelClosed

/** 預約流程的說明文字；查不到就不顯示，不影響預約 */
export async function loadSelfCancelRuleText() {
  try {
    return selfCancelRuleText((await getSelfCancelPolicy()).hours)
  } catch {
    return ''
  }
}

// 確認視窗的樣式（按鈕至少 44px 高、手機不貼邊）在 ReservationSummary.vue
const BOX = { customClass: 'reservation-box', autofocus: false }

/** 會員自行取消前的確認；回傳是否確定取消 */
export async function confirmSelfCancel(r) {
  try {
    await ElMessageBox.confirm(
      h(ReservationSummary, {
        reservation: r, extra: [['退款', refundText(r)]], note: selfCancelRuleText(r.selfCancelHours)
      }),
      '要取消這筆預約嗎？',
      { ...BOX, confirmButtonText: '確定取消預約', confirmButtonType: 'danger', cancelButtonText: '保留預約' }
    )
    return true
  } catch {
    return false
  }
}

/**
 * 付款前的提醒：重新向後端查這筆預約「現在」是否已超過自行取消期限，超過就先跳確認視窗。
 * 回傳是否繼續付款；按返回或關閉視窗回傳 false
 */
export async function confirmPayAfterDeadline(reservationId) {
  const r = await getReservation(reservationId)
  if (!isSelfCancelClosed(r)) return true
  try {
    await ElMessageBox.confirm(
      h(ReservationSummary, {
        reservation: r, extra: [['金額', money(r.totalAmount)]],
        warning: '這筆預約已經不能自行取消', warningText: selfCancelRuleText(r.selfCancelHours)
      }),
      '付款前提醒',
      { ...BOX, confirmButtonText: '我知道了，繼續付款', cancelButtonText: '返回' }
    )
    return true
  } catch {
    return false
  }
}
