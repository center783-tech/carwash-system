import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'

const { request, confirm } = vi.hoisted(() => ({
  request: { get: vi.fn(), post: vi.fn() },
  confirm: vi.fn()
}))
vi.mock('./request', () => ({ default: request }))
vi.mock('@/api/request', () => ({ default: request }))
vi.mock('@/utils/liff', () => ({ isInLineApp: () => false }))
vi.mock('element-plus/es', () => ({ ElMessageBox: { confirm } }))
vi.mock('element-plus/es/components/base/style/css', () => ({}))
vi.mock('element-plus/es/components/message-box/style/css', () => ({}))

import { payByNewebPay, payByLinePay, chooseCashPayment } from './payment'

// 會員的三個付款入口，與建立付款單的網址
const ENTRIES = [
  ['藍新', () => payByNewebPay(7), '/payments/reservations/7/newebpay/form'],
  ['LINE Pay', () => payByLinePay(7), '/payments/reservations/7/linepay/request'],
  ['現場付現', () => chooseCashPayment(7), '/payments/reservations/7/cash']
]

let submit
let location

function reservation(selfCancelClosed, status = 'PENDING') {
  request.get.mockResolvedValue({ id: 7, status, selfCancelClosed, selfCancelHours: 2 })
}

beforeEach(() => {
  vi.clearAllMocks()
  submit = vi.fn()
  location = { href: '' }
  vi.stubGlobal('window', { location })
  vi.stubGlobal('navigator', { userAgent: 'Windows', maxTouchPoints: 0 })
  vi.stubGlobal('document', {
    createElement: () => ({ appendChild: vi.fn(), submit }),
    body: { appendChild: vi.fn() }
  })
  request.post.mockResolvedValue({ gatewayUrl: 'https://pay.invalid', paymentUrl: 'https://line.invalid' })
})
afterEach(() => vi.unstubAllGlobals())

describe.each(ENTRIES)('%s：超過自行取消期限的付款前提醒', (name, pay, url) => {
  it('後端回報已超過期限（不到 2 小時）會跳提醒，確認後正常付款，且只提醒一次', async () => {
    reservation(true)
    confirm.mockResolvedValue('confirm')

    expect(await pay()).toBeTruthy()

    expect(confirm).toHaveBeenCalledTimes(1)
    const [message, , options] = confirm.mock.calls[0]
    expect(message).toBe('此預約將在 2 小時內開始，已無法自行取消預約。如需協助請聯絡店家。')
    expect(options).toMatchObject({ confirmButtonText: '我知道了，繼續付款', cancelButtonText: '返回' })
    expect(request.post).toHaveBeenCalledTimes(1)
    expect(request.post.mock.calls[0][0]).toBe(url)
    // 提醒一定在建立付款單之前
    expect(confirm.mock.invocationCallOrder[0]).toBeLessThan(request.post.mock.invocationCallOrder[0])
  })

  it('還沒超過期限（含剛好 2 小時）不跳提醒，直接付款', async () => {
    reservation(false)

    expect(await pay()).toBeTruthy()

    expect(confirm).not.toHaveBeenCalled()
    expect(request.post).toHaveBeenCalledTimes(1)
  })

  it.each(['cancel', 'close'])('在提醒視窗按返回或關閉（%s）：不建立付款單，也不導向付款頁', async (action) => {
    reservation(true)
    confirm.mockRejectedValue(action)

    expect(await pay()).toBe(false)

    expect(request.post).not.toHaveBeenCalled()
    expect(submit).not.toHaveBeenCalled()
    expect(location.href).toBe('')
  })

  it('每次按付款都重新向後端查詢，不用頁面上的舊資料', async () => {
    reservation(false)
    await pay()
    expect(request.get).toHaveBeenCalledWith('/reservations/7')
  })
})

it('確認提醒後真的導向付款頁', async () => {
  reservation(true)
  confirm.mockResolvedValue('confirm')
  await payByNewebPay(7)
  expect(submit).toHaveBeenCalledTimes(1)
  await payByLinePay(7)
  expect(location.href).toBe('https://line.invalid')
})
