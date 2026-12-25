// 「我的預約」的分組、篩選與文字；不含畫面，方便測試

/** 篩選分類 → 後端狀態；「服務中」併入「已確認」，避免有預約在分類裡找不到 */
export const FILTERS = [
  { key: 'PENDING', label: '待確認', statuses: ['PENDING'] },
  { key: 'CONFIRMED', label: '已確認', statuses: ['CONFIRMED', 'IN_PROGRESS'] },
  { key: 'COMPLETED', label: '已完成', statuses: ['COMPLETED'] },
  { key: 'CANCELLED', label: '已取消', statuses: ['CANCELLED'] }
]
export const DEFAULT_FILTERS = ['PENDING', 'CONFIRMED']

export const statusesOf = (keys) => FILTERS.filter((f) => keys.includes(f.key)).flatMap((f) => f.statuses)

// 存在 sessionStorage：同一次瀏覽（含付款跳出去再回來）都保留，關掉分頁就回到預設。依會員分開存
const filterKey = (userId) => `reservation_filters_${userId}`

export function saveFilters(userId, keys) {
  try {
    sessionStorage.setItem(filterKey(userId), JSON.stringify(keys))
  } catch {
    // 瀏覽器禁用儲存時略過，只影響下次打開的預設值
  }
}

export function loadFilters(userId) {
  try {
    const saved = JSON.parse(sessionStorage.getItem(filterKey(userId)))
    if (Array.isArray(saved) && saved.every((k) => FILTERS.some((f) => f.key === k))) return saved
  } catch {
    // 讀不到或內容壞掉就用預設
  }
  return [...DEFAULT_FILTERS]
}

/** 照客人的下一步分組。跨頁的順序由後端排好（ReservationRepository.findForMember），這裡的組別順序要和它一致 */
const GROUPS = [
  { key: 'pay', title: '等你付款', hint: '待確認的預約，付款後就會確認。', statuses: ['PENDING'] },
  { key: 'confirmed', title: '已確認', hint: '時間到了直接過來就好。', statuses: ['CONFIRMED', 'IN_PROGRESS'] },
  { key: 'completed', title: '已完成', hint: '', statuses: ['COMPLETED'] },
  { key: 'cancelled', title: '已取消', hint: '', statuses: ['CANCELLED'] }
]

export const groupReservations = (list) => GROUPS
  .map((g) => ({ ...g, rows: list.filter((r) => g.statuses.includes(r.status)) }))
  .filter((g) => g.rows.length)

export const money = (n) => `NT$ ${Number(n ?? 0).toLocaleString('en-US', { maximumFractionDigits: 2 })}`

/** 時段顯示成「開始～結束」，例如 10:00～11:30 */
export function timeRange(r) {
  const start = r.timeSlotStart?.slice(0, 5) || ''
  const end = r.timeSlotEnd?.slice(0, 5)
  return end ? `${start}～${end}` : start
}

/** 'YYYY-MM-DD' → 月日與星期；不是今年才有 year，避免跨年時看錯 */
export function dayParts(date, now = new Date()) {
  const [y, m, d] = date.split('-').map(Number)
  return {
    year: y === now.getFullYear() ? '' : `${y} 年`,
    day: `${m}/${d}`,
    week: `週${'日一二三四五六'[new Date(y, m - 1, d).getDay()]}`
  }
}

export function dayText(date) {
  const p = dayParts(date)
  return [p.year, p.day, p.week].filter(Boolean).join(' ')
}

const METHOD_TEXT = { CREDIT_CARD: '信用卡', ATM: 'ATM 轉帳', CASH: '現金', NEWEBPAY: '藍新', LINE_PAY: 'LINE Pay' }

/** 未付款但選了現場付現 */
export const choseCash = (r) => r.paymentStatus === 'UNPAID' && r.paymentMethod === 'CASH'

export const canPay = (r) => r.status === 'PENDING' && r.paymentStatus !== 'PAID'

function paymentText(r) {
  if (r.paymentStatus === 'PAID') {
    const method = METHOD_TEXT[r.paymentMethod] || r.paymentMethod
    return method ? `已付款（${method}）` : '已付款'
  }
  if (r.paymentStatus === 'REFUNDED') return '已退款'
  if (r.status === 'PENDING') return choseCash(r) ? '已選現場付現，到店再付款' : '還沒付款'
  return ['CONFIRMED', 'IN_PROGRESS'].includes(r.status) && choseCash(r) ? '到店時付現' : '未付款'
}

/** 金額下方的說明，一個元素一行 */
export const paymentSummary = (r) => (r.status === 'IN_PROGRESS' ? ['正在服務中', paymentText(r)] : [paymentText(r)])

export const autoRefundTarget = (r) => (r.paymentMethod === 'LINE_PAY' ? ' LINE Pay' : '原信用卡')

/** 取消後款項怎麼處理；金額由後端依付款單算好 */
export function refundText(r) {
  const notes = []
  if (r.autoRefundAmount > 0) notes.push(`${money(r.autoRefundAmount)} 自動退回${autoRefundTarget(r)}`)
  if (r.manualRefundAmount > 0) notes.push(`${money(r.manualRefundAmount)} 無法線上退款，請聯絡店家退款`)
  return notes.join('；') || '還沒付款，不需要退款'
}
