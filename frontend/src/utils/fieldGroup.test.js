import { describe, it, expect, vi } from 'vitest'

vi.mock('@/router', () => ({ default: { push: vi.fn() } }))
vi.mock('@/api/member', () => ({ getMember: vi.fn() }))

const { createFieldGroup, usernameRule, passwordRule, emailRule, phoneRule, optionalPhoneRule, codeRule, required } =
  await import('./fieldGroup')

describe('欄位檢查（沿用網站與後端現有規則）', () => {
  it.each([
    [usernameRule, 'abc', false], [usernameRule, 'abcd', true], [usernameRule, 'a'.repeat(51), false],
    [passwordRule, 'abcdefgh', false], [passwordRule, 'abcd1234', true],
    [emailRule, '', false], [emailRule, 'a b@c', false], [emailRule, 'a@b', true],
    [phoneRule, '0912-345 678', true], [phoneRule, '12345', false],
    [optionalPhoneRule, '', true], [optionalPhoneRule, '09', false],
    [codeRule, '12345', false], [codeRule, '123456', true],
    [required('請輸入'), '   ', false]
  ])('%o %j', (rule, value, ok) => {
    expect(rule(value) === '').toBe(ok)
  })
})

describe('欄位群組', () => {
  const field = (ok) => ({ validate: vi.fn(() => ok), focus: vi.fn(), reset: vi.fn() })

  it('每一欄都檢查，焦點只移到第一個錯的', () => {
    const group = createFieldGroup()
    const [a, b, c] = [field(true), field(false), field(false)]
    ;[a, b, c].forEach(group.add)
    expect(group.validate()).toBe(false)
    expect(c.validate).toHaveBeenCalled()
    expect(b.focus).toHaveBeenCalled()
    expect(c.focus).not.toHaveBeenCalled()
  })

  it('取消登記的欄位不再檢查', () => {
    const group = createFieldGroup()
    const remove = group.add(field(false))
    remove()
    expect(group.validate()).toBe(true)
  })
})
