// 優惠券的折扣文字與狀態：優惠券頁、預約流程、後台優惠券管理共用，寫法才會一致。
// 日期都是後端給的 'YYYY-MM-DD' 字串，直接比字串；「今天」一律用台北時間，不看客人裝置的時區。
// 這裡只決定畫面怎麼顯示，能不能使用仍以後端檢查為準。

const TAIPEI_OFFSET_MS = 8 * 60 * 60 * 1000 // 台灣沒有日光節約時間
const SOON_DAYS = 7

/** 台北時間的今天 'YYYY-MM-DD' */
export function taipeiToday(now = Date.now()) {
  return new Date(now + TAIPEI_OFFSET_MS).toISOString().slice(0, 10)
}

export const formatMoney = (n) => `NT$${Number(n).toLocaleString('en-US')}`
export const formatDate = (s) => (s ? s.slice(0, 10).replaceAll('-', '/') : '')

// discountValue 以 100 為基準：85 → 85 折、90 → 9 折、87.5 → 8.75 折
function percentText(value) {
  const n = Number(value)
  if (n >= 100) return '不打折'
  const twoDigits = Number.isInteger(n) && n > 10 && n % 10 !== 0
  return `${twoDigits ? n : Number((n / 10).toFixed(3))} 折`
}

export const discountText = (c) =>
  c.discountType === 'FIXED' ? `折 ${formatMoney(c.discountValue)}` : percentText(c.discountValue)

export const minAmountText = (c) => (Number(c.minAmount) > 0 ? `滿 ${formatMoney(c.minAmount)} 可用` : '沒有最低消費')

/** 距離到期日還有幾天；到期日當天是 0，已過期是負數 */
export const daysLeft = (c, today) => Math.round((Date.parse(c.endDate) - Date.parse(today)) / 86400000)

/**
 * used 已使用、redeeming 出示中、expired 已過期、upcoming 尚未開始、soon 7 天內到期、ok 可使用。
 * startDate 是後來才加的欄位，舊版後端沒有回傳時視為已開始
 */
export function couponState(c, today) {
  if (c.isUsed === 1) return 'used'
  if (c.redeemRemainingSeconds != null) return 'redeeming'
  if (c.endDate && c.endDate < today) return 'expired'
  if (c.startDate && c.startDate > today) return 'upcoming'
  return c.endDate && daysLeft(c, today) <= SOON_DAYS ? 'soon' : 'ok'
}

export const isUsable = (c, today) => ['redeeming', 'soon', 'ok'].includes(couponState(c, today))

export function expiryText(c, today) {
  if (couponState(c, today) !== 'soon') return `到 ${formatDate(c.endDate)}`
  const days = daysLeft(c, today)
  return days === 0 ? '今天到期' : `剩 ${days} 天`
}

export const compareByExpiry = (a, b) => String(a.endDate).localeCompare(String(b.endDate)) || a.id - b.id

/** 預約流程中這張券不能選的原因；可以選就回傳空字串 */
export function bookingBlockReason(c, price, today) {
  if (couponState(c, today) === 'upcoming') return `${formatDate(c.startDate)} 起可用`
  const shortfall = Number(c.minAmount || 0) - price
  return shortfall > 0 ? `還差 ${formatMoney(shortfall)}` : ''
}
