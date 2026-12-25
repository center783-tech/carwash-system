// 首頁導覽列：往下捲時縮小並收起，往上捲時出現
import { onBeforeUnmount, onMounted, reactive, watch } from 'vue'

const SMALL_AFTER = 60
const HIDE_AFTER = 300
const JITTER = 6

/** 依捲動位置算出下一個狀態；blocked（選單開著、滑鼠或鍵盤焦點在導覽列上）時不收起 */
export function nextHeaderState(state, y, blocked) {
  const small = y > SMALL_AFTER
  if (Math.abs(y - state.last) < JITTER) return { small, hidden: state.hidden && !blocked, last: state.last }
  return { small, hidden: !blocked && y > state.last && y > HIDE_AFTER, last: y }
}

function isBlocked(nav) {
  const focused = document.activeElement
  return nav.matches(':hover')
    // 會員選單、分店下拉、手機選單打開時都會有 aria-expanded="true" 或抽屜
    || !!nav.querySelector('[aria-expanded="true"]')
    || (nav.contains(focused) && focused.matches(':focus-visible'))
}

export function useSmartHeader(navRef, enabled, menuOpen) {
  const header = reactive({ small: false, hidden: false, last: 0 })

  function onScroll() {
    const nav = navRef.value
    if (!nav || !enabled.value) return
    Object.assign(header, nextHeaderState(header, window.scrollY, menuOpen.value || isBlocked(nav)))
  }
  const show = () => { header.hidden = false }
  const reset = () => Object.assign(header, { small: false, hidden: false, last: window.scrollY })

  onMounted(() => {
    window.addEventListener('scroll', onScroll, { passive: true })
    navRef.value?.addEventListener('focusin', show)
  })
  onBeforeUnmount(() => {
    window.removeEventListener('scroll', onScroll)
    navRef.value?.removeEventListener('focusin', show)
  })
  watch([enabled, menuOpen], reset)

  return header
}
