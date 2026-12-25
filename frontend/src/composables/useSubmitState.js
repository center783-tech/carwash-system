// 送出按鈕（SubmitButton）的狀態。動畫跟著真正的 API 結果走：task 成功才打勾、丟錯就變紅
import { ref, computed } from 'vue'

/** 成功後要換頁或關視窗時，讓打勾畫完再走 */
export const SUCCESS_HOLD_MS = 600
/** 打勾或變紅之後多久變回原樣 */
export const RESET_MS = 1800

export function useSubmitState() {
  const state = ref('idle') // idle | loading | success | error
  /** 送出中或剛成功：不能再按 */
  const busy = computed(() => state.value === 'loading' || state.value === 'success')
  let timer = null

  function set(next) {
    clearTimeout(timer)
    state.value = next
  }
  function settle() {
    timer = setTimeout(() => { state.value = 'idle' }, RESET_MS)
  }

  /** keep：成功後停在打勾（接著要換頁，不能讓人再按一次）。失敗會照樣丟出錯誤 */
  async function run(task, { keep = false } = {}) {
    set('loading')
    try {
      const value = await task()
      set('success')
      if (!keep) settle()
      return value
    } catch (error) {
      set('error')
      settle()
      throw error
    }
  }

  return {
    state,
    busy,
    run,
    // 設定了減少動態效果就不停留
    hold: () => (globalThis.matchMedia?.('(prefers-reduced-motion: reduce)').matches
      ? Promise.resolve()
      : new Promise((resolve) => setTimeout(resolve, SUCCESS_HOLD_MS))),
    loading: () => set('loading'),
    reset: () => set('idle')
  }
}
