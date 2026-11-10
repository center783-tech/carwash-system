// LIFF：在 LINE App 裡開啟網站時，直接用 LINE 身分自動登入（不用跳授權頁）。
// 一般瀏覽器不載入 LIFF SDK，維持原本登入頁的「使用 LINE 登入」按鈕。
import { liffLogin } from '@/api/member'
import { remindMissingPhone } from '@/utils/phone'

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api'

// LINE 內建瀏覽器的 User-Agent 會帶 "Line/版本號"
export function isInLineApp() {
  return /\bLine\//i.test(navigator.userAgent)
}

// 直接用 fetch 查設定：失敗時安靜略過，不要跳出 axios 攔截器的錯誤訊息
async function fetchLiffId() {
  const res = await fetch(`${API_BASE}/members/line/liff-config`)
  const body = await res.json()
  return body?.data || null
}

/**
 * 沒跑 liff.init()（在一般瀏覽器開 LIFF 連結，或 LIFF 初始化失敗）時，
 * 自己把 ?liff.state=/xxx 換成對應頁面，不然會停在首頁。必須在 app.use(router) 之前呼叫
 */
export function applyLiffState() {
  const state = new URLSearchParams(window.location.search).get('liff.state')
  if (!state || !state.startsWith('/')) return
  window.history.replaceState(null, '', import.meta.env.BASE_URL.replace(/\/$/, '') + state)
}

/**
 * 必須在 app.use(router) 之前呼叫：
 * liff.init() 會處理 https://liff.line.me/{id}/xxx 帶來的 liff.state，把網址換成要去的頁面，
 * 之後 router 才依正確的網址做第一次導頁。
 * LINE 帳號直接當會員帳號（第一次登入自動建立），成功就寫入登入狀態
 */
export async function liffAutoLogin(authStore) {
  if (!isInLineApp()) return
  try {
    const liffId = await fetchLiffId()
    if (!liffId) return

    const { default: liff } = await import('@line/liff')
    await liff.init({ liffId })
    if (authStore.isLoggedIn) return
    if (!liff.isLoggedIn()) {
      liff.login({ redirectUri: window.location.href })
      return
    }
    const idToken = liff.getIDToken()
    if (!idToken) return

    authStore.setAuth(await liffLogin(idToken))
    remindMissingPhone(authStore.userId) // 不等它，不拖慢開站
  } catch (e) {
    // LIFF 自動登入失敗不影響一般使用，使用者仍可手動登入
    console.warn('LIFF 自動登入失敗', e)
  }
}
