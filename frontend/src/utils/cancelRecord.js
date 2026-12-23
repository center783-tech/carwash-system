// 後台「預約管理」已取消預約的取消紀錄；舊資料沒有紀錄，一律顯示「無紀錄」
const NONE = '無紀錄'
const SOURCES = { MEMBER: '客人取消', STORE: '店家取消', UNPAID_TIMEOUT: '逾時未付款' }

export function cancelRecord(row) {
  if (row.status !== 'CANCELLED') return []
  return [
    { label: '來源', value: SOURCES[row.cancelSource] || row.cancelSource || NONE },
    { label: '時間', value: row.cancelledAt?.slice(0, 16).replace('T', ' ') || NONE },
    { label: '帳號', value: row.cancelledByAccountName || NONE },
    { label: '員工', value: row.cancelledByEmployeeName || NONE }
  ]
}
