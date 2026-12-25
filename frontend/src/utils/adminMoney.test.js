import { it, expect } from 'vitest'
import { formatAmount } from './adminMoney'

it('加千分位，保留小數；空值與非數字不變成 NaN', () => {
  expect(formatAmount(1200)).toBe('1,200')
  expect(formatAmount('1234567.5')).toBe('1,234,567.5')
  expect(formatAmount(0)).toBe('0')
  expect(formatAmount(null)).toBe('')
  expect(formatAmount('abc')).toBe('abc')
})
