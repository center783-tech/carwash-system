import { describe, it, expect } from 'vitest'
import { cancelRecord } from './cancelRecord'

const row = (extra) => ({ status: 'CANCELLED', ...extra })

describe('取消紀錄', () => {
  it('店家取消：來源、時間、帳號、員工', () => {
    expect(cancelRecord(row({
      cancelSource: 'STORE', cancelledAt: '2026-12-24T10:05:33.123',
      cancelledByAccountName: 'staff1', cancelledByEmployeeName: '小王'
    }))).toEqual([
      { label: '來源', value: '店家取消' },
      { label: '時間', value: '2026-12-24 10:05' },
      { label: '帳號', value: 'staff1' },
      { label: '員工', value: '小王' }
    ])
  })

  it.each([['MEMBER', '客人取消'], ['UNPAID_TIMEOUT', '逾時未付款'], ['OTHER', 'OTHER']])('來源 %s 顯示 %s', (cancelSource, text) => {
    expect(cancelRecord(row({ cancelSource }))[0].value).toBe(text)
  })

  it('沒有資料（舊預約是 null，舊後端沒有欄位）都顯示無紀錄', () => {
    const none = ['無紀錄', '無紀錄', '無紀錄', '無紀錄']
    expect(cancelRecord(row({})).map((x) => x.value)).toEqual(none)
    expect(cancelRecord(row({
      cancelSource: null, cancelledAt: null, cancelledByAccountName: null, cancelledByEmployeeName: ''
    })).map((x) => x.value)).toEqual(none)
  })

  it('沒取消的預約不顯示', () => {
    expect(cancelRecord({ status: 'CONFIRMED' })).toEqual([])
  })
})
