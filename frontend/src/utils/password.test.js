import { describe, it, expect } from 'vitest'
import { isValidPassword, PASSWORD_RULES } from './password'

describe('密碼規則', () => {
  it('英文＋數字且 8 碼以上才通過（大小寫不拘）', () => {
    expect(isValidPassword('Abcdefg1')).toBe(true)
    expect(isValidPassword('abcdefg1')).toBe(true)
    expect(isValidPassword('ABCDEFG1')).toBe(true)
    expect(isValidPassword('Abcdefgh')).toBe(false)
    expect(isValidPassword('Abc1')).toBe(false)
  })

  it('允許指定符號，不允許空白與中文', () => {
    expect(isValidPassword('Abcdef1@')).toBe(true)
    expect(isValidPassword('Abcdef1 x')).toBe(false)
    expect(isValidPassword('Abcdef1密')).toBe(false)
  })

  it('空值不通過，逐條規則可用', () => {
    expect(isValidPassword('')).toBe(false)
    expect(isValidPassword(undefined)).toBe(false)
    expect(PASSWORD_RULES.every((r) => r.test('Abcdefg1'))).toBe(true)
  })
})
