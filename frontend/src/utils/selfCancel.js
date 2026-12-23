import { getReservation, getSelfCancelPolicy } from '@/api/reservation'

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

/**
 * 付款前的提醒：重新向後端查這筆預約「現在」是否已超過自行取消期限，超過就先跳確認視窗。
 * 回傳是否繼續付款；按返回或關閉視窗回傳 false
 */
export async function confirmPayAfterDeadline(reservationId) {
  const r = await getReservation(reservationId)
  if (!isSelfCancelClosed(r)) return true
  try {
    await ElMessageBox.confirm(
      `此預約將在 ${r.selfCancelHours} 小時內開始，已無法自行取消預約。如需協助請聯絡店家。`,
      '付款前提醒',
      { type: 'warning', confirmButtonText: '我知道了，繼續付款', cancelButtonText: '返回' }
    )
    return true
  } catch {
    return false
  }
}
