import { describe, it, expect } from 'vitest'
import { isSolid, nextHeaderState } from './useSmartHeader'

const at = (last, hidden = false) => ({ last, hidden, small: false })

describe('首頁導覽列捲動', () => {
  it('往下捲超過門檻才收起，往上捲出現', () => {
    expect(nextHeaderState(at(0), 100, false)).toMatchObject({ small: true, hidden: false })
    expect(nextHeaderState(at(300), 400, false).hidden).toBe(true)
    expect(nextHeaderState(at(400, true), 380, false).hidden).toBe(false)
    expect(nextHeaderState(at(100, false), 0, false)).toMatchObject({ small: false, hidden: false })
  })

  it('微小抖動不改變狀態', () => {
    expect(nextHeaderState(at(500, true), 497, false)).toMatchObject({ hidden: true, last: 500 })
  })

  it('選單開著、滑鼠或焦點在導覽列上時不收起', () => {
    expect(nextHeaderState(at(300), 600, true).hidden).toBe(false)
    expect(nextHeaderState(at(600, true), 601, true).hidden).toBe(false)
  })

  it('只有在最頂端才透明，拉過頭或極小的捲動不算離開', () => {
    expect([-30, 0, 8].map(isSolid)).toEqual([false, false, false])
    expect([9, 60, 900].map(isSolid)).toEqual([true, true, true])
  })
})
