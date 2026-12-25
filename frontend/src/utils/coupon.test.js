import { describe, it, expect } from 'vitest'
import {
  taipeiToday, discountText, minAmountText, couponState, isUsable, daysLeft, expiryText, compareByExpiry, bookingBlockReason
} from './coupon'

const TODAY = '2026-12-24'
const coupon = (x = {}) => ({
  id: 1, couponCode: 'XMAS100', discountType: 'FIXED', discountValue: 100, minAmount: 600,
  startDate: '2026-12-01', endDate: '2027-02-28', isUsed: 0, redeemRemainingSeconds: null, ...x
})

describe('taipeiToday', () => {
  it('依台北時間換日，不受裝置時區影響', () => {
    expect(taipeiToday(Date.UTC(2026, 11, 24, 15, 59, 59))).toBe('2026-12-24')
    expect(taipeiToday(Date.UTC(2026, 11, 24, 16, 0, 0))).toBe('2026-12-25')
  })
})

describe('discountText', () => {
  it.each([
    ['PERCENTAGE', 85, '85 折'],
    ['PERCENTAGE', 90, '9 折'],
    ['PERCENTAGE', '80.00', '8 折'],
    ['PERCENTAGE', 87.5, '8.75 折'],
    ['PERCENTAGE', 5, '0.5 折'],
    ['PERCENTAGE', 100, '不打折'],
    ['FIXED', 100, '折 NT$100'],
    ['FIXED', '12000.00', '折 NT$12,000']
  ])('%s %s 顯示 %s', (discountType, discountValue, text) => {
    expect(discountText({ discountType, discountValue })).toBe(text)
  })
})

it('minAmountText：沒有門檻時說清楚', () => {
  expect(minAmountText(coupon({ minAmount: 2500 }))).toBe('滿 NT$2,500 可用')
  expect(minAmountText(coupon({ minAmount: 0 }))).toBe('沒有最低消費')
  expect(minAmountText(coupon({ minAmount: null }))).toBe('沒有最低消費')
})

describe('couponState', () => {
  it.each([
    ['一般可使用', {}, 'ok'],
    ['剩 8 天還不算即將到期', { endDate: '2027-01-01' }, 'ok'],
    ['剩 7 天算即將到期', { endDate: '2026-12-31' }, 'soon'],
    ['到期日當天還能用', { endDate: TODAY }, 'soon'],
    ['到期日隔天就過期', { endDate: '2026-12-23' }, 'expired'],
    ['開始日當天就能用', { startDate: TODAY }, 'ok'],
    ['開始日還沒到', { startDate: '2026-12-25' }, 'upcoming'],
    ['舊版後端沒有回傳開始日，視為已開始', { startDate: undefined }, 'ok'],
    ['已使用優先於已過期', { isUsed: 1, endDate: '2026-01-01' }, 'used'],
    ['出示中即使剛過期，仍要能回到出示畫面', { redeemRemainingSeconds: 30, endDate: '2026-12-23' }, 'redeeming']
  ])('%s', (_name, x, state) => {
    expect(couponState(coupon(x), TODAY)).toBe(state)
  })

  it('只有可使用、即將到期、出示中算可以使用', () => {
    expect(isUsable(coupon(), TODAY)).toBe(true)
    expect(isUsable(coupon({ endDate: TODAY }), TODAY)).toBe(true)
    expect(isUsable(coupon({ redeemRemainingSeconds: 1 }), TODAY)).toBe(true)
    expect(isUsable(coupon({ startDate: '2027-01-02' }), TODAY)).toBe(false)
    expect(isUsable(coupon({ endDate: '2026-12-01' }), TODAY)).toBe(false)
  })
})

it('daysLeft、expiryText：跨年與當天', () => {
  expect(daysLeft(coupon({ endDate: '2027-01-02' }), TODAY)).toBe(9)
  expect(expiryText(coupon({ endDate: TODAY }), TODAY)).toBe('今天到期')
  expect(expiryText(coupon({ endDate: '2026-12-31' }), TODAY)).toBe('剩 7 天')
  expect(expiryText(coupon({ endDate: '2027-02-28' }), TODAY)).toBe('到 2027/02/28')
})

it('compareByExpiry：最快到期的排前面，同一天的先領先用', () => {
  const list = [coupon({ id: 3, endDate: '2027-01-01' }), coupon({ id: 2, endDate: '2026-12-31' }), coupon({ id: 1, endDate: '2026-12-31' })]
  expect(list.sort(compareByExpiry).map((c) => c.id)).toEqual([1, 2, 3])
})

describe('bookingBlockReason：預約流程中不能選的原因', () => {
  it('可以用就回傳空字串', () => {
    expect(bookingBlockReason(coupon(), 600, TODAY)).toBe('')
    expect(bookingBlockReason(coupon({ minAmount: null }), 0, TODAY)).toBe('')
  })
  it('未達最低消費、尚未開始', () => {
    expect(bookingBlockReason(coupon(), 450, TODAY)).toBe('還差 NT$150')
    expect(bookingBlockReason(coupon({ startDate: '2027-01-02' }), 900, TODAY)).toBe('2027/01/02 起可用')
  })
})
