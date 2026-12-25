import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import {
  DEFAULT_FILTERS, canPay, dayParts, groupReservations, loadFilters, money, paymentSummary, refundText, saveFilters,
  statusesOf, timeRange
} from './reservationView'

function memoryStorage() {
  const data = {}
  return { getItem: (k) => data[k] ?? null, setItem: (k, v) => { data[k] = String(v) } }
}

describe('篩選', () => {
  beforeEach(() => vi.stubGlobal('sessionStorage', memoryStorage()))
  afterEach(() => vi.unstubAllGlobals())

  it('第一次打開同時顯示待確認與已確認（含服務中）', () => {
    expect(loadFilters('1')).toEqual(DEFAULT_FILTERS)
    expect(statusesOf(loadFilters('1'))).toEqual(['PENDING', 'CONFIRMED', 'IN_PROGRESS'])
  })

  it('改過的篩選在同一次瀏覽中保留，包含全部取消勾選', () => {
    saveFilters('1', ['COMPLETED', 'CANCELLED'])
    expect(loadFilters('1')).toEqual(['COMPLETED', 'CANCELLED'])
    saveFilters('1', [])
    expect(loadFilters('1')).toEqual([])
  })

  it('換一個會員登入不會沿用前一位的篩選', () => {
    saveFilters('1', ['CANCELLED'])
    expect(loadFilters('2')).toEqual(DEFAULT_FILTERS)
  })

  it.each(['壞掉的資料', '{}', 'null', '["不存在的分類"]'])('存的內容無法使用（%s）時用預設', (raw) => {
    saveFilters('1', ['CANCELLED'])
    const broken = { getItem: () => raw, setItem: () => {} }
    vi.stubGlobal('sessionStorage', broken)
    expect(loadFilters('1')).toEqual(DEFAULT_FILTERS)
  })

  it('瀏覽器禁用儲存時不影響使用', () => {
    const deny = () => { throw new Error('denied') }
    vi.stubGlobal('sessionStorage', { getItem: deny, setItem: deny })
    expect(() => saveFilters('1', ['CANCELLED'])).not.toThrow()
    expect(loadFilters('1')).toEqual(DEFAULT_FILTERS)
  })
})

describe('分組', () => {
  it('照下一步分組：等你付款在最上面，服務中歸在已確認，組內維持後端給的順序', () => {
    const rows = [[1, 'COMPLETED'], [2, 'IN_PROGRESS'], [3, 'PENDING'], [4, 'CANCELLED'], [5, 'CONFIRMED'], [6, 'PENDING']]
      .map(([id, status]) => ({ id, status }))
    expect(groupReservations(rows).map((g) => [g.title, g.rows.map((r) => r.id)])).toEqual([
      ['等你付款', [3, 6]], ['已確認', [2, 5]], ['已完成', [1]], ['已取消', [4]]
    ])
  })

  it('沒有資料的組不顯示', () => {
    expect(groupReservations([{ id: 1, status: 'CONFIRMED' }]).map((g) => g.title)).toEqual(['已確認'])
    expect(groupReservations([])).toEqual([])
  })
})

describe('顯示文字', () => {
  it('金額有千分位；折扣後的小數照實顯示', () => {
    expect(money(128500)).toBe('NT$ 128,500')
    expect(money(254.5)).toBe('NT$ 254.5')
  })

  it('日期拆成月日與星期；不是今年才寫年份', () => {
    const now = new Date(2026, 11, 24)
    expect(dayParts('2026-12-05', now)).toEqual({ year: '', day: '12/5', week: '週六' })
    expect(dayParts('2027-01-03', now)).toEqual({ year: '2027 年', day: '1/3', week: '週日' })
  })

  it('時段', () => {
    expect(timeRange({ timeSlotStart: '10:00:00', timeSlotEnd: '11:15:00' })).toBe('10:00～11:15')
    expect(timeRange({ timeSlotStart: '10:00:00', timeSlotEnd: null })).toBe('10:00')
  })

  it.each([
    [{ status: 'PENDING', paymentStatus: 'UNPAID' }, ['還沒付款']],
    [{ status: 'PENDING', paymentStatus: 'UNPAID', paymentMethod: 'CASH' }, ['已選現場付現，到店再付款']],
    [{ status: 'CONFIRMED', paymentStatus: 'UNPAID', paymentMethod: 'CASH' }, ['到店時付現']],
    [{ status: 'CONFIRMED', paymentStatus: 'UNPAID' }, ['未付款']],
    [{ status: 'CONFIRMED', paymentStatus: 'PAID', paymentMethod: 'LINE_PAY' }, ['已付款（LINE Pay）']],
    [{ status: 'IN_PROGRESS', paymentStatus: 'PAID', paymentMethod: 'CREDIT_CARD' }, ['正在服務中', '已付款（信用卡）']],
    [{ status: 'COMPLETED', paymentStatus: 'PAID', paymentMethod: null }, ['已付款']],
    [{ status: 'CANCELLED', paymentStatus: 'REFUNDED' }, ['已退款']],
    [{ status: 'CANCELLED', paymentStatus: 'UNPAID', paymentMethod: 'CASH' }, ['未付款']]
  ])('付款說明 %o → %o', (row, lines) => {
    expect(paymentSummary(row)).toEqual(lines)
  })

  it('只有待確認而且還沒收到款的可以付款', () => {
    expect(canPay({ status: 'PENDING', paymentStatus: 'UNPAID' })).toBe(true)
    expect(canPay({ status: 'PENDING', paymentStatus: 'PAID' })).toBe(false)
    for (const status of ['CONFIRMED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED']) {
      expect(canPay({ status, paymentStatus: 'UNPAID' })).toBe(false)
    }
  })
})

describe('取消視窗的退款說明（金額以後端算的為準）', () => {
  it.each([
    [{ autoRefundAmount: 0, manualRefundAmount: 0 }, '還沒付款，不需要退款'],
    [{ autoRefundAmount: 1800, manualRefundAmount: 0, paymentMethod: 'CREDIT_CARD' }, 'NT$ 1,800 自動退回原信用卡'],
    [{ autoRefundAmount: 600, manualRefundAmount: 0, paymentMethod: 'LINE_PAY' }, 'NT$ 600 自動退回 LINE Pay'],
    [{ autoRefundAmount: 0, manualRefundAmount: 500, paymentMethod: 'CASH' }, 'NT$ 500 無法線上退款，請聯絡店家退款'],
    [{ autoRefundAmount: 300, manualRefundAmount: 500, paymentMethod: 'LINE_PAY' },
      'NT$ 300 自動退回 LINE Pay；NT$ 500 無法線上退款，請聯絡店家退款']
  ])('%o → %s', (row, text) => expect(refundText(row)).toBe(text))
})
