import { describe, it, expect, vi, beforeEach } from 'vitest'

const m = vi.hoisted(() => ({
  get: vi.fn(), cancel: vi.fn(), confirm: vi.fn(), alert: vi.fn(), success: vi.fn(), warning: vi.fn()
}))
vi.mock('@/api/reservation', () => ({ getReservation: m.get, cancelReservation: m.cancel }))
vi.mock('element-plus/es', () => ({
  ElMessageBox: { confirm: m.confirm, alert: m.alert },
  ElMessage: { success: m.success, warning: m.warning }
}))
vi.mock('element-plus/es/components/base/style/css', () => ({}))
vi.mock('element-plus/es/components/message/style/css', () => ({}))
vi.mock('element-plus/es/components/message-box/style/css', () => ({}))

import { canStoreCancel, cancelDialogLines, refundNotes, useStoreCancel } from './useStoreCancel'

const row = (extra = {}) => ({
  id: 7, status: 'CONFIRMED', memberName: '王小明', reservationDate: '2026-12-30',
  timeSlotStart: '10:00:00', timeSlotEnd: '11:00:00', plateNumber: 'ABC-1234', totalAmount: 500,
  autoRefundAmount: 0, manualRefundAmount: 0, ...extra
})
const textOf = (vnode) => vnode.children.map((p) => p.children).join('\n')

let onCancelled, onRowReloaded, flow
beforeEach(() => {
  vi.resetAllMocks()
  onCancelled = vi.fn()
  onRowReloaded = vi.fn()
  flow = useStoreCancel({ onCancelled, onRowReloaded })
  m.get.mockResolvedValue(row())
  m.confirm.mockResolvedValue('confirm')
  m.alert.mockResolvedValue('confirm')
  m.cancel.mockResolvedValue({})
})

describe('按鈕顯示條件', () => {
  it.each(['ADMIN', 'MANAGER', 'STAFF'])('%s 可取消未結束的預約，已超過會員期限也可以', (role) => {
    for (const status of ['PENDING', 'CONFIRMED', 'IN_PROGRESS']) {
      expect(canStoreCancel(role, { status, selfCancelClosed: true })).toBe(true)
    }
    for (const status of ['COMPLETED', 'CANCELLED']) expect(canStoreCancel(role, { status })).toBe(false)
  })

  it.each(['EMPLOYEE', 'MEMBER', '', null])('%s 看不到按鈕', (role) => {
    expect(canStoreCancel(role, { status: 'CONFIRMED' })).toBe(false)
  })
})

describe('確認視窗文字', () => {
  it('顯示客人、時段、車牌、金額與寄信說明', () => {
    const text = cancelDialogLines(row()).join('\n')
    for (const s of ['王小明', '2026-12-30 10:00～11:00', 'ABC-1234', 'NT$ 500', '寄信通知客人']) expect(text).toContain(s)
    expect(text).not.toContain('退款')
  })

  it('金額加千分位', () => {
    const text = cancelDialogLines(row({ totalAmount: 12500, autoRefundAmount: 1200 })).join('\n')
    expect(text).toContain('NT$ 12,500')
    expect(text).toContain('NT$ 1,200')
  })

  it('依後端回傳的金額說明退款方式', () => {
    expect(refundNotes(row())).toEqual([])
    expect(refundNotes(row({ autoRefundAmount: 500 }))).toEqual([expect.stringContaining('會自動退款')])
    expect(refundNotes(row({ manualRefundAmount: 500 }))).toEqual([expect.stringContaining('需由店家自行退款')])
    expect(refundNotes(row({ autoRefundAmount: 500, manualRefundAmount: 300 }))).toHaveLength(2)
  })
})

describe('取消流程', () => {
  it('用最新資料顯示確認視窗（列表上還是未付款，其實剛付完）', async () => {
    m.get.mockResolvedValue(row({ autoRefundAmount: 500 }))
    await flow.storeCancel(row())
    expect(textOf(m.confirm.mock.calls[0][0])).toContain('會自動退款')
    expect(m.cancel).toHaveBeenCalledWith(7)
    expect(onCancelled).toHaveBeenCalledTimes(1)
    expect(flow.cancellingId.value).toBeNull()
  })

  it('按返回不取消', async () => {
    m.confirm.mockRejectedValue('cancel')
    await flow.storeCancel(row())
    expect(m.cancel).not.toHaveBeenCalled()
    expect(flow.cancellingId.value).toBeNull()
  })

  it('送出期間重複點擊只送一次', async () => {
    let done
    m.cancel.mockReturnValue(new Promise((resolve) => { done = resolve }))
    const first = flow.storeCancel(row())
    await flow.storeCancel(row())
    await vi.waitFor(() => expect(m.cancel).toHaveBeenCalled())
    expect(flow.cancellingId.value).toBe(7)
    await flow.storeCancel(row())
    done({})
    await first
    expect(m.confirm).toHaveBeenCalledTimes(1)
    expect(m.cancel).toHaveBeenCalledTimes(1)
  })

  it('已被別人取消或完成：不跳確認視窗，更新那一筆', async () => {
    const fresh = row({ status: 'COMPLETED' })
    m.get.mockResolvedValue(fresh)
    await flow.storeCancel(row())
    expect(m.confirm).not.toHaveBeenCalled()
    expect(onRowReloaded).toHaveBeenCalledWith(fresh)
  })

  it('退款失敗：顯示後端訊息並提醒確認退款，重新載入那一筆', async () => {
    const paid = row({ autoRefundAmount: 500 })
    m.get.mockResolvedValue(paid)
    m.cancel.mockRejectedValue({ response: { data: { message: '信用卡退款失敗' } } })
    await flow.storeCancel(row())
    const text = textOf(m.alert.mock.calls[0][0])
    for (const s of ['信用卡退款失敗', '目前沒有取消', '金流後台確認']) expect(text).toContain(s)
    expect(onRowReloaded).toHaveBeenCalledWith(paid)
    expect(onCancelled).not.toHaveBeenCalled()
    expect(m.success).not.toHaveBeenCalled()
    expect(flow.cancellingId.value).toBeNull()
  })

  it('沒有線上付款的失敗不提退款', async () => {
    m.cancel.mockRejectedValue({ response: { data: { message: '已完成的預約無法取消' } } })
    await flow.storeCancel(row())
    expect(textOf(m.alert.mock.calls[0][0])).not.toContain('退款')
  })

  it('回應逾時但後端已取消：如實顯示已取消，不當成失敗', async () => {
    m.get.mockResolvedValueOnce(row()).mockResolvedValueOnce(row({ status: 'CANCELLED' }))
    m.cancel.mockRejectedValue(new Error('timeout'))
    await flow.storeCancel(row())
    expect(m.alert).not.toHaveBeenCalled()
    expect(m.success).toHaveBeenCalledWith('這筆預約已取消')
  })

  it('確認視窗開著時剛收了現金：成功後用需手動關閉的視窗提醒退現金', async () => {
    m.cancel.mockResolvedValue(row({ status: 'CANCELLED', paymentStatus: 'PAID', manualRefundAmount: 500 }))
    await flow.storeCancel(row())
    expect(textOf(m.alert.mock.calls[0][0])).toContain('已收款 NT$ 500')
    expect(m.success).not.toHaveBeenCalled()
    expect(onCancelled).toHaveBeenCalledTimes(1)
  })

  it('確認視窗開著時客人剛線上付款：成功後說明已自動退款', async () => {
    m.cancel.mockResolvedValue(row({ status: 'CANCELLED', paymentStatus: 'REFUNDED' }))
    await flow.storeCancel(row())
    expect(textOf(m.alert.mock.calls[0][0])).toContain('系統已自動退款')
  })

  it('確認時已說明過的款項不重複跳視窗', async () => {
    m.get.mockResolvedValue(row({ autoRefundAmount: 500, manualRefundAmount: 300, paymentStatus: 'PAID' }))
    m.cancel.mockResolvedValue(row({ status: 'CANCELLED', paymentStatus: 'PAID', manualRefundAmount: 300 }))
    await flow.storeCancel(row())
    expect(m.alert).not.toHaveBeenCalled()
    expect(m.success).toHaveBeenCalledWith('已取消預約，並已辦理線上退款')
  })

  it('逾時後查到已取消，款項變動一樣要提醒', async () => {
    m.get.mockResolvedValueOnce(row()).mockResolvedValueOnce(row({ status: 'CANCELLED', manualRefundAmount: 500 }))
    m.cancel.mockRejectedValue(new Error('timeout'))
    await flow.storeCancel(row())
    expect(textOf(m.alert.mock.calls[0][0])).toContain('已收款 NT$ 500')
    expect(onCancelled).toHaveBeenCalledTimes(1)
  })

  it('逾時後仍未取消：說明可能還在處理，不說成確定沒取消', async () => {
    m.cancel.mockRejectedValue(new Error('timeout'))
    await flow.storeCancel(row())
    const text = textOf(m.alert.mock.calls[0][0])
    expect(text).toContain('系統目前仍顯示未取消，但可能還在處理中')
    expect(text).not.toContain('這筆預約目前沒有取消')
    expect(m.alert.mock.calls[0][1]).toBe('尚未確認取消結果')
  })

  it.each([
    [403, '權限不足', 'CONFIRMED'],
    [400, '已完成的預約無法取消', 'COMPLETED']
  ])('後端明確拒絕（%s %s）時不說退款可能沒成功', async (status, message, after) => {
    const paid = row({ autoRefundAmount: 500 })
    m.get.mockResolvedValueOnce(paid).mockResolvedValueOnce({ ...paid, status: after })
    m.cancel.mockRejectedValue({ response: { status, data: { message } } })
    await flow.storeCancel(row())
    const text = textOf(m.alert.mock.calls[0][0])
    expect(text).toContain(message)
    expect(text).not.toContain('退款')
  })

  it('401 已由共用攔截器提示並導回登入頁，不再重查也不跳視窗', async () => {
    m.cancel.mockRejectedValue({ response: { status: 401, data: { message: '請先登入' } } })
    await flow.storeCancel(row())
    expect(m.get).toHaveBeenCalledTimes(1)
    expect(m.alert).not.toHaveBeenCalled()
  })
})
