// 「預約流程」步驟的進場：每一步各自捲進畫面才播一次，延遲由當下的版面決定。
// arm()＝先把步驟藏起來；play(第幾步, 延遲毫秒)＝開始播。兩個都沒呼叫＝內容照常顯示。
// 使用者偏好減少動態、或瀏覽器沒有 IntersectionObserver 時什麼都不做。回傳清除函式。
const SIDE_BY_SIDE_GAP = 1000 // 同時進畫面的並排步驟，一個一個隔 1 秒
const STACKED_GAP = 80 // 單欄時捲到就播；同時出現多步只錯開一點，最後一個也等不到 0.3 秒

export function watchSteps(items, { arm, play }, win = window) {
  if (!items.length || !('IntersectionObserver' in win) || win.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    return () => {}
  }
  // 不用「露出幾成」當門檻：放大、轉向後區塊可能遠高於畫面而永遠達不到。
  // 只要這一步進到畫面下緣往上 15% 就播，任何尺寸下捲到都一定看得到
  const observer = new win.IntersectionObserver(
    (entries) => {
      const entered = entries
        .filter((e) => e.isIntersecting)
        .map((e) => items.indexOf(e.target))
        .sort((a, b) => a - b)
      const stacked = items.length > 1 && items[0].offsetTop !== items[1].offsetTop
      entered.forEach((index, order) => {
        play(index, order * (stacked ? STACKED_GAP : SIDE_BY_SIDE_GAP))
        observer.unobserve(items[index])
      })
    },
    { rootMargin: '0px 0px -15% 0px' }
  )
  arm()
  items.forEach((el) => observer.observe(el))
  return () => observer.disconnect()
}
