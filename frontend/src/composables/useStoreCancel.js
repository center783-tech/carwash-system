import { ref, h } from 'vue'
import { cancelReservation, getReservation } from '@/api/reservation'

// 後台（店家）取消預約。能不能取消、會不會自動退款都以後端為準：
// 退款金額由後端依付款單算好（autoRefundAmount、manualRefundAmount），這裡只負責文字與流程

const CANCEL_ROLES = ['ADMIN', 'MANAGER', 'STAFF']
const CANCELLABLE_STATUSES = ['PENDING', 'CONFIRMED', 'IN_PROGRESS']

/** 後端允許的角色與狀態；店家取消不受會員自行取消的期限限制 */
export const canStoreCancel = (role, row) =>
  CANCEL_ROLES.includes(role) && CANCELLABLE_STATUSES.includes(row.status)

/** 取消後款項怎麼處理；沒收過款回傳空陣列 */
export function refundNotes(r) {
  const notes = []
  if (r.autoRefundAmount > 0) notes.push(`已線上付款 NT$ ${r.autoRefundAmount}，取消後會自動退款給客人。`)
  if (r.manualRefundAmount > 0) notes.push(`已收款 NT$ ${r.manualRefundAmount}，系統不會自動退款，需由店家自行退款給客人。`)
  return notes
}

export function cancelDialogLines(r) {
  const time = [r.timeSlotStart, r.timeSlotEnd].filter(Boolean).map((t) => t.slice(0, 5)).join('～')
  return [
    `客人：${r.memberName}`,
    `時段：${r.reservationDate} ${time}`,
    `車牌：${r.plateNumber}`,
    `金額：NT$ ${r.totalAmount}`,
    ...refundNotes(r),
    '取消後會寄信通知客人（客人沒有留 Email 就不會寄），且無法復原。'
  ]
}

/** 取消失敗時給店員看的說明；fresh 是失敗後重新讀到的預約，讀不到為 null */
export function failureLines(error, before, fresh) {
  const reason = error.response?.data?.message
  const lines = [reason || '沒有收到伺服器的處理結果，可能還在處理中。']
  lines.push(fresh ? '這筆預約目前沒有取消。' : '無法確認這筆預約目前的狀態，請重新整理頁面查看。')
  if (before.autoRefundAmount > 0) {
    lines.push('退款可能沒有成功：請先到金流後台確認這筆款項是否已退款，再決定要不要重試，避免漏退或重複退款。')
  }
  return lines
}

const toMessage = (lines) => h('div', lines.map((line) => h('p', { style: 'margin: 0 0 6px' }, line)))

/**
 * onCancelled：取消成功後更新列表；onRowReloaded(fresh)：失敗或狀態已改變時，用最新資料換掉那一筆。
 * 從按下按鈕到處理完為止 cancellingId 都有值，期間再按不會有作用
 */
export function useStoreCancel({ onCancelled, onRowReloaded }) {
  const cancellingId = ref(null)

  async function storeCancel(row) {
    if (cancellingId.value != null) return
    cancellingId.value = row.id
    try {
      await run(row.id)
    } finally {
      cancellingId.value = null
    }
  }

  async function run(id) {
    let current
    try {
      current = await getReservation(id) // 列表可能是舊的，客人也許剛付款；確認視窗要顯示最新狀態
    } catch {
      return // 原因已由 request 攔截器顯示
    }
    if (!CANCELLABLE_STATUSES.includes(current.status)) {
      onRowReloaded(current)
      ElMessage.warning('這筆預約的狀態已改變，無法取消')
      return
    }
    try {
      await ElMessageBox.confirm(toMessage(cancelDialogLines(current)), '取消預約', {
        type: 'warning', confirmButtonText: '確定取消預約', cancelButtonText: '返回'
      })
    } catch {
      onRowReloaded(current)
      return
    }
    try {
      await cancelReservation(id)
    } catch (error) {
      await handleFailure(error, current)
      return
    }
    ElMessage.success(current.autoRefundAmount > 0 ? '已取消預約，並已辦理線上退款' : '已取消預約')
    onCancelled()
  }

  async function handleFailure(error, before) {
    const fresh = await getReservation(before.id).catch(() => null)
    if (fresh) onRowReloaded(fresh)
    if (fresh?.status === 'CANCELLED') {
      // 例如回應逾時，但後端其實已經處理完
      ElMessage.success('這筆預約已取消')
      return
    }
    // 用要手動關閉的視窗，退款失敗才不會一閃而過
    await ElMessageBox.alert(toMessage(failureLines(error, before, fresh)), '取消失敗', {
      type: 'error', confirmButtonText: '我知道了'
    }).catch(() => {})
  }

  return { cancellingId, storeCancel }
}
