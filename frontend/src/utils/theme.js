// 深淺色：預設淺色、不跟系統，只有使用者按過開關才記住。
// 頁面載入時的第一次套用寫在 index.html（要在畫面出現前完成，才不會閃一下淺色），鍵名兩邊要一致。
import { ref } from 'vue'

export const THEME_KEY = 'theme'

export function readDark(storage = () => window.localStorage) {
  try {
    return storage().getItem(THEME_KEY) === 'dark'
  } catch {
    return false
  }
}

export const isDark = ref(typeof document !== 'undefined' && document.documentElement.classList.contains('dark'))

export function setDark(dark, { root = document.documentElement, storage = () => window.localStorage } = {}) {
  isDark.value = dark
  // Element Plus 的深色變數也是看 html.dark
  root.classList.toggle('dark', dark)
  try {
    storage().setItem(THEME_KEY, dark ? 'dark' : 'light')
  } catch {
    // 瀏覽器禁用儲存時略過，只在這次開啟期間有效
  }
}
