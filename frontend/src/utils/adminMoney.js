/** 後台畫面上的金額數字加千分位。只用在顯示：輸入框、送出的資料與匯出仍用原本的數字 */
export function formatAmount(value) {
  if (value == null || value === '') return ''
  const n = Number(value)
  return Number.isFinite(n) ? n.toLocaleString('en-US') : String(value)
}
