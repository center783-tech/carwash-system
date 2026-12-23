import { describe, it, expect, vi } from 'vitest'

vi.mock('@/api/reservation', () => ({ getReservation: vi.fn(), getSelfCancelPolicy: vi.fn() }))
vi.mock('element-plus/es', () => ({ ElMessageBox: {} }))
vi.mock('element-plus/es/components/base/style/css', () => ({}))
vi.mock('element-plus/es/components/message-box/style/css', () => ({}))

import { getSelfCancelPolicy } from '@/api/reservation'
import { canSelfCancel, isSelfCancelClosed, loadSelfCancelRuleText, selfCancelRuleText } from './selfCancel'

describe('自行取消的按鈕與說明', () => {
  it.each(['PENDING', 'CONFIRMED'])('%s：期限內顯示按鈕，超過期限改顯示說明', (status) => {
    expect(canSelfCancel({ status, selfCancelClosed: false })).toBe(true)
    expect(isSelfCancelClosed({ status, selfCancelClosed: false })).toBe(false)
    expect(canSelfCancel({ status, selfCancelClosed: true })).toBe(false)
    expect(isSelfCancelClosed({ status, selfCancelClosed: true })).toBe(true)
  })

  it.each(['IN_PROGRESS', 'COMPLETED', 'CANCELLED'])('%s：按鈕與說明都不顯示', (status) => {
    expect(canSelfCancel({ status, selfCancelClosed: true })).toBe(false)
    expect(isSelfCancelClosed({ status, selfCancelClosed: true })).toBe(false)
  })

  it('時數由後端帶出；查不到就不顯示說明', async () => {
    getSelfCancelPolicy.mockResolvedValueOnce({ hours: 5 })
    expect(await loadSelfCancelRuleText()).toBe(selfCancelRuleText(5))
    expect(selfCancelRuleText(5)).toContain('5 小時')
    getSelfCancelPolicy.mockRejectedValueOnce(new Error('offline'))
    expect(await loadSelfCancelRuleText()).toBe('')
  })
})
