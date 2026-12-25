import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'

const m = vi.hoisted(() => ({ card: vi.fn(), line: vi.fn(), cash: vi.fn(), success: vi.fn() }))
vi.mock('@/api/payment', () => ({ payByNewebPay: m.card, payByLinePay: m.line, chooseCashPayment: m.cash }))
vi.mock('element-plus/es', () => ({ ElMessage: { success: m.success } }))
vi.mock('element-plus/es/components/base/style/css', () => ({}))
vi.mock('element-plus/es/components/message/style/css', () => ({}))

import { payWays, useReservationPay } from './useReservationPay'

const row = { id: 7, status: 'PENDING', paymentStatus: 'UNPAID' }
let onCashChosen, onLineApp, onFailed, flow, pageshow

beforeEach(() => {
  vi.resetAllMocks()
  vi.stubGlobal('window', {
    addEventListener: (name, fn) => { pageshow = fn },
    removeEventListener: vi.fn()
  })
  onCashChosen = vi.fn()
  onLineApp = vi.fn()
  onFailed = vi.fn()
  flow = useReservationPay({ onCashChosen, onLineApp, onFailed })
})
afterEach(() => vi.unstubAllGlobals())

it('可以選的方式：三種；已選現場付現的只剩線上付款', () => {
  expect(payWays(row).map((w) => w.method)).toEqual(['CREDIT_CARD', 'LINE_PAY', 'CASH'])
  expect(payWays({ ...row, paymentMethod: 'CASH' }).map((w) => w.method)).toEqual(['CREDIT_CARD', 'LINE_PAY'])
})

it('按立即付款只打開選擇視窗，不建立付款單', () => {
  flow.openPay(row)
  expect(flow.payVisible.value).toBe(true)
  expect(flow.payTarget.value).toEqual(row)
  for (const pay of [m.card, m.line, m.cash]) expect(pay).not.toHaveBeenCalled()
})

describe.each([['CREDIT_CARD', 'card', true], ['LINE_PAY', 'line', 'web'], ['LINE_PAY', 'line', 'app'], ['CASH', 'cash', true]])(
  '%s（%s，結果 %s）', (method, api, result) => {
    it('連按多次、或處理中改按別種，都只建立一筆付款單', async () => {
      let finish
      m[api].mockReturnValue(new Promise((resolve) => { finish = resolve }))
      flow.openPay(row)
      const first = flow.choosePay(method)
      flow.choosePay(method)
      flow.choosePay(method === 'CASH' ? 'CREDIT_CARD' : 'CASH')
      flow.openPay({ ...row, id: 8 })
      expect(flow.payingId.value).toBe(7)
      expect(flow.payVisible.value).toBe(false)
      finish(result)
      await first
      expect(m.card.mock.calls.length + m.line.mock.calls.length + m.cash.mock.calls.length).toBe(1)
      expect(m[api].mock.calls[0][0]).toBe(7)
    })
  })

it.each([['CREDIT_CARD', 'card', true], ['LINE_PAY', 'line', 'web']])(
  '%s 正在跳到付款頁時維持鎖住；按上一頁回來才解除', async (method, api, result) => {
    m[api].mockResolvedValue(result)
    flow.openPay(row)
    await flow.choosePay(method)
    flow.openPay(row)
    await flow.choosePay(method)
    expect(m[api]).toHaveBeenCalledTimes(1)
    expect(flow.payingId.value).toBe(7)
    pageshow({ persisted: true })
    expect(flow.payingId.value).toBe(null)
  })

it('手機開 LINE App：顯示等待視窗並解除鎖定', async () => {
  m.line.mockResolvedValue('app')
  flow.openPay(row)
  await flow.choosePay('LINE_PAY')
  expect(onLineApp).toHaveBeenCalledTimes(1)
  expect(flow.payingId.value).toBe(null)
})

it('現場付現：提示並更新列表', async () => {
  m.cash.mockResolvedValue(true)
  flow.openPay(row)
  await flow.choosePay('CASH')
  expect(m.success).toHaveBeenCalledWith('已選擇現場付現，請於到場時付款')
  expect(onCashChosen).toHaveBeenCalledTimes(1)
  expect(flow.payingId.value).toBe(null)
})

it('在付款前提醒按返回：回到選擇付款方式，可以再選', async () => {
  m.card.mockResolvedValue(false)
  flow.openPay(row)
  await flow.choosePay('CREDIT_CARD')
  expect(flow.payVisible.value).toBe(true)
  expect(flow.payingId.value).toBe(null)
  m.cash.mockResolvedValue(true)
  await flow.choosePay('CASH')
  expect(m.cash).toHaveBeenCalledTimes(1)
})

it('建立付款單失敗：解除鎖定並重新載入，不會卡住', async () => {
  m.line.mockRejectedValue(new Error('此預約已付款'))
  flow.openPay(row)
  await flow.choosePay('LINE_PAY')
  expect(flow.payingId.value).toBe(null)
  expect(flow.payVisible.value).toBe(false)
  expect(onFailed).toHaveBeenCalledTimes(1)
})
