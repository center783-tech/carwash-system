import { it, expect, vi, beforeEach } from 'vitest'

const m = vi.hoisted(() => ({ cancel: vi.fn(), confirm: vi.fn(), success: vi.fn() }))
vi.mock('@/api/reservation', () => ({ cancelReservation: m.cancel, getReservation: vi.fn(), getSelfCancelPolicy: vi.fn() }))
vi.mock('element-plus/es', () => ({ ElMessageBox: { confirm: m.confirm }, ElMessage: { success: m.success } }))
vi.mock('element-plus/es/components/base/style/css', () => ({}))
vi.mock('element-plus/es/components/message/style/css', () => ({}))
vi.mock('element-plus/es/components/message-box/style/css', () => ({}))

import { renderText } from '@/components/reservation/renderText.testutil'
import { useReservationCancel } from './useReservationCancel'

const row = {
  id: 7, status: 'CONFIRMED', reservationDate: '2026-12-25', timeSlotStart: '13:00:00', timeSlotEnd: '14:30:00',
  serviceName: '美容保養', plateNumber: 'ABC-1027', selfCancelHours: 5,
  paymentStatus: 'PAID', paymentMethod: 'CREDIT_CARD', autoRefundAmount: 1800, manualRefundAmount: 0
}
let onDone, flow
beforeEach(() => {
  vi.resetAllMocks()
  m.confirm.mockResolvedValue('confirm')
  m.cancel.mockResolvedValue({})
  onDone = vi.fn()
  flow = useReservationCancel({ onDone })
})

it('視窗寫明是哪一筆、怎麼退款，時數由後端帶出，按鈕不會混淆', async () => {
  await flow.cancel(row)
  const [message, title, options] = m.confirm.mock.calls[0]
  const text = await renderText(message)
  for (const part of ['12/25', '13:00～14:30', '美容保養', 'ABC-1027', 'NT$ 1,800 自動退回原信用卡', '開始前 5 小時內']) {
    expect(text).toContain(part)
  }
  expect(title).toBe('要取消這筆預約嗎？')
  expect(options).toMatchObject({ confirmButtonText: '確定取消預約', cancelButtonText: '保留預約', confirmButtonType: 'danger' })
  expect(options.autofocus).toBe(false) // 視窗一打開就按 Enter 不可以變成取消預約
})

it.each([
  [{}, '已取消預約，款項將退回原信用卡'],
  [{ paymentMethod: 'LINE_PAY' }, '已取消預約，款項將退回 LINE Pay'],
  [{ paymentMethod: 'CASH', autoRefundAmount: 0, manualRefundAmount: 500 }, '已取消預約，請聯絡店家處理退款'],
  [{ paymentStatus: 'UNPAID', paymentMethod: null, autoRefundAmount: 0 }, '已取消預約']
])('取消成功的提示 %o → %s', async (extra, text) => {
  await flow.cancel({ ...row, ...extra })
  expect(m.cancel).toHaveBeenCalledWith(7)
  expect(m.success).toHaveBeenCalledWith(text)
  expect(onDone).toHaveBeenCalledTimes(1)
})

it.each(['cancel', 'close'])('按保留預約或關閉視窗（%s）不會取消', async (action) => {
  m.confirm.mockRejectedValue(action)
  await flow.cancel(row)
  expect(m.cancel).not.toHaveBeenCalled()
  expect(onDone).not.toHaveBeenCalled()
  expect(flow.cancellingId.value).toBe(null)
})

it('確認視窗開著時按鈕不進入處理中，關閉後鍵盤焦點才回得去', async () => {
  let answer
  m.confirm.mockReturnValue(new Promise((resolve, reject) => { answer = reject }))
  const first = flow.cancel(row)
  expect(flow.cancellingId.value).toBe(null)
  await flow.cancel(row)
  expect(m.confirm).toHaveBeenCalledTimes(1)
  answer('cancel')
  await first
  m.confirm.mockResolvedValue('confirm')
  await flow.cancel(row)
  expect(m.cancel).toHaveBeenCalledTimes(1)
})

it('處理中再按不會送出第二次', async () => {
  let finish
  m.cancel.mockReturnValue(new Promise((resolve) => { finish = resolve }))
  const first = flow.cancel(row)
  await vi.waitFor(() => expect(m.cancel).toHaveBeenCalled())
  await flow.cancel(row)
  expect(flow.cancellingId.value).toBe(7)
  finish({})
  await first
  expect(m.confirm).toHaveBeenCalledTimes(1)
  expect(m.cancel).toHaveBeenCalledTimes(1)
})

it('取消失敗（例如剛好超過期限）：不顯示成功，重新載入', async () => {
  m.cancel.mockRejectedValue(new Error('x'))
  await flow.cancel(row)
  expect(m.success).not.toHaveBeenCalled()
  expect(onDone).toHaveBeenCalledTimes(1)
  expect(flow.cancellingId.value).toBe(null)
})
