// 會員選單的展開方式。秒數寫在 MemberMenu.vue 的樣式，收起時間兩邊要一致
export const CLOSE_MS = 250

/**
 * fresh：從關著打開，等按鈕的模糊底先走一段再往下展開；
 * switch：已經開著、換到另一組，面板直接滑過去，不重播展開；
 * reopen：正在收起時又移回來，從目前的位置接著展開，不重等
 */
export function openMode(openIndex, closedAt, now) {
  if (openIndex >= 0) return 'switch'
  return now - closedAt < CLOSE_MS ? 'reopen' : 'fresh'
}

/**
 * 面板的左邊位置：第一組切齊按鈕左邊、最後一組切齊按鈕右邊、中間的以按鈕置中；最後夾在 min～max 之間不超出畫面。
 * 直接算成數值，不用 translateX(-50%)，才不會和底塊滑動的 transform 互相蓋掉
 */
export function panelLeft(index, count, button, panelWidth, { min, max }) {
  const spare = button.width - panelWidth
  const ratio = index === 0 ? 0 : index === count - 1 ? 1 : 0.5
  return Math.max(min, Math.min(button.left + spare * ratio, max - panelWidth))
}
