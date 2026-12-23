import request from './request'
import { isInLineApp } from '@/utils/liff'
import { confirmPayAfterDeadline } from '@/utils/selfCancel'

export function createPayment(reservationId, method) {
  return request.post('/payments', null, { params: { reservationId, method } })
}

export function listPaymentsByReservation(reservationId) {
  return request.get(`/payments/reservation/${reservationId}`)
}

/** 建立藍新信用卡付款單，回傳 MPG 表單欄位 { gatewayUrl, merchantId, version, tradeInfo, tradeSha } */
export function createNewebPayForm(reservationId, method = 'CREDIT_CARD') {
  return request.post(`/payments/reservations/${reservationId}/newebpay/form`, null, { params: { method } })
}

/** 補查會員逾時未付款的藍新交易（沒收到 NotifyURL 時的備援） */
export function queryPendingNewebPayTrades() {
  return request.get('/payments/newebpay/query-pending')
}

// 會員付款的三個入口（藍新、LINE Pay、現場付現）都在建立付款單之前先提醒「已無法自行取消」，
// 放在這裡而不是頁面上，每次付款只會提醒一次，也不會有頁面漏掉

/**
 * 建立並送出隱藏表單到藍新付款頁（信用卡，整頁跳轉）；會員在提醒視窗按返回時回傳 false，不建立付款單
 */
export async function payByNewebPay(reservationId, method = 'CREDIT_CARD') {
  if (!(await confirmPayAfterDeadline(reservationId))) return false
  const f = await createNewebPayForm(reservationId, method)
  const form = document.createElement('form')
  form.method = 'POST'
  form.action = f.gatewayUrl
  const fields = { MerchantID: f.merchantId, TradeInfo: f.tradeInfo, TradeSha: f.tradeSha, Version: f.version }
  Object.entries(fields).forEach(([name, value]) => {
    const input = document.createElement('input')
    input.type = 'hidden'
    input.name = name
    input.value = value
    form.appendChild(input)
  })
  document.body.appendChild(form)
  form.submit()
  return true
}

/** 建立 LINE Pay 付款，回傳 { paymentId, orderId, transactionId, paymentUrl, appPaymentUrl } */
export function requestLinePay(reservationId) {
  return request.post(`/payments/reservations/${reservationId}/linepay/request`)
}

/** 向 LINE Pay 查詢付款結果並同步（已授權但還沒扣款的會補扣） */
export function queryLinePay(paymentId) {
  return request.get(`/payments/linepay/query/${paymentId}`)
}

const LINE_PAY_PENDING_KEY = 'linepay_pending'

// 手機（含 LINE 內建瀏覽器）才開 LINE App；iPadOS 的 User-Agent 會偽裝成 Mac，用觸控點數判斷
function isMobile() {
  const ua = navigator.userAgent
  return isInLineApp() || /Android|iPhone|iPad|iPod/i.test(ua)
    || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1)
}

/** 開 LINE App 付款後、還在等結果的付款單 { paymentId, paymentUrl }；沒有回 null */
export function getPendingLinePay() {
  try {
    return JSON.parse(sessionStorage.getItem(LINE_PAY_PENDING_KEY)) || null
  } catch {
    return null
  }
}

export function clearPendingLinePay() {
  try {
    sessionStorage.removeItem(LINE_PAY_PENDING_KEY)
  } catch {
    // 無痕模式等狀況存不了，不影響付款
  }
}

/**
 * 建立 LINE Pay 付款：
 * 手機直接開 LINE App 付款，記下付款單讓「我的預約」顯示等待視窗、切回來時查結果，回傳 'app'；
 * 電腦整頁跳到 LINE Pay 網頁（QR Code），回傳 'web'；
 * 會員在提醒視窗按返回時回傳 false，不建立付款單。
 * 付款完成或取消後，LINE Pay 會導回 /reservations?payment=linepay&result=...
 * beforeOpen：開 App 前要先做的事（例如先切到「我的預約」頁），因為開 App 時目前頁面不會離開
 */
export async function payByLinePay(reservationId, beforeOpen) {
  if (!(await confirmPayAfterDeadline(reservationId))) return false
  const res = await requestLinePay(reservationId)
  if (!isMobile() || !res.appPaymentUrl) {
    window.location.href = res.paymentUrl
    return 'web'
  }
  try {
    sessionStorage.setItem(LINE_PAY_PENDING_KEY,
      JSON.stringify({ paymentId: res.paymentId, paymentUrl: res.paymentUrl }))
  } catch {
    // 存不了只是少了等待視窗，付款結果仍會由 LINE Pay 導回頁顯示
  }
  if (beforeOpen) await beforeOpen()
  window.location.href = res.appPaymentUrl
  return 'app'
}

/** 會員選擇現場付現：建立現金付款單（未收款）；在提醒視窗按返回時回傳 false，不建立付款單 */
export async function chooseCashPayment(reservationId) {
  if (!(await confirmPayAfterDeadline(reservationId))) return false
  await request.post(`/payments/reservations/${reservationId}/cash`)
  return true
}

/** 後台現場收到現金：標記已付款並確認預約 */
export function collectCashPayment(reservationId) {
  return request.post(`/payments/reservations/${reservationId}/cash/collect`)
}
