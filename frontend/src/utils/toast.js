// 全站共用的角落通知。畫面在 components/ToastStack.vue（掛在 App.vue，只有一份）。
// 用法：import { toast } from '@/utils/toast'；toast.success('已儲存')
// 既有的 ElMessage.success / error / warning / info 由 main.js 的 routeElMessage 導到這裡，頁面不用改
import { reactive } from 'vue'

export const DEFAULT_DURATION = 4000
const MAX_TOASTS = 5
const TYPES = ['success', 'error', 'warning', 'info']

export const toasts = reactive([])
const timers = new Map()
let seq = 0

function start(timer, id) {
  if (!(timer.remaining > 0)) return
  timer.startedAt = Date.now()
  timer.handle = setTimeout(() => dismissToast(id), timer.remaining)
}

export function dismissToast(id) {
  clearTimeout(timers.get(id)?.handle)
  timers.delete(id)
  const i = toasts.findIndex((t) => t.id === id)
  if (i >= 0) toasts.splice(i, 1)
}

/** 暫停倒數；reason 分開記（滑鼠或手指、鍵盤焦點），全部放開才繼續 */
export function pauseToast(id, reason) {
  const timer = timers.get(id)
  if (!timer) return
  if (timer.handle) {
    clearTimeout(timer.handle)
    timer.handle = null
    timer.remaining -= Date.now() - timer.startedAt
  }
  timer.holds.add(reason)
  const item = toasts.find((t) => t.id === id)
  if (item) item.paused = true
}

export function resumeToast(id, reason) {
  const timer = timers.get(id)
  if (!timer || !timer.holds.delete(reason) || timer.holds.size) return
  const item = toasts.find((t) => t.id === id)
  if (item) item.paused = false
  start(timer, id)
}

/** duration 為 0 代表不自動消失 */
export function showToast({ type = 'info', message, title = '', duration = DEFAULT_DURATION, onClick } = {}) {
  const id = ++seq
  toasts.push({ id, type: TYPES.includes(type) ? type : 'info', message: String(message ?? ''), title, duration, onClick, paused: false })
  while (toasts.length > MAX_TOASTS) dismissToast(toasts[0].id)
  const timer = { remaining: duration, holds: new Set(), handle: null }
  timers.set(id, timer)
  start(timer, id)
  return { close: () => dismissToast(id) }
}

const normalize = (input) => (typeof input === 'object' && input !== null ? input : { message: input })
const typed = (type) => (input, options) => showToast({ ...normalize(input), ...options, type })

export const toast = Object.fromEntries(TYPES.map((type) => [type, typed(type)]))

export function clearToasts() {
  while (toasts.length) dismissToast(toasts[0].id)
}

/** 把 Element Plus 的 ElMessage.xxx 導到角落通知（同一個物件，全站的呼叫一起生效） */
export function routeElMessage(elMessage) {
  for (const type of TYPES) elMessage[type] = toast[type]
  elMessage.closeAll = clearToasts
}
