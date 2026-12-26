import { describe, expect, it } from 'vitest'
import { bookableSlots, defaultHour, earliestBookable, groupSlots } from './slotPicker'

const slot = (time, available = 1) => ({ time, available })

describe('groupSlots', () => {
  it('依上午、下午、晚上分組，每組照小時收好，沒有時段的組不出現', () => {
    const groups = groupSlots([slot('08:00'), slot('08:10', 0), slot('11:50'), slot('13:00', 0), slot('19:20')])
    expect(groups.map((g) => [g.label, g.hours.map((h) => [h.hour, h.slots.length, h.open])])).toEqual([
      ['上午', [['08', 2, 1], ['11', 1, 1]]],
      ['下午', [['13', 1, 0]]],
      ['晚上', [['19', 1, 1]]]
    ])
    expect(groupSlots([slot('13:00')]).map((g) => g.label)).toEqual(['下午'])
    expect(groupSlots([])).toEqual([])
  })

  it('每個時段都剛好出現一次', () => {
    const all = Array.from({ length: 66 }, (_, i) => slot(`${String(8 + Math.floor(i / 6)).padStart(2, '0')}:${i % 6}0`))
    expect(groupSlots(all).flatMap((g) => g.hours.flatMap((h) => h.slots))).toEqual(all)
  })
})

describe('defaultHour', () => {
  const slots = [slot('08:00', 0), slot('09:10'), slot('10:00')]
  it('已選的時段優先，否則第一個有空位的小時，全滿就不展開', () => {
    expect(defaultHour(slots, '10:00')).toBe('10')
    expect(defaultHour(slots, null)).toBe('09')
    expect(defaultHour(slots, '15:00')).toBe('09')
    expect(defaultHour([slot('08:00', 0)], null)).toBeNull()
  })
})

describe('12 小時前預約', () => {
  it('剛好整分不進位，有秒數就進到下一分', () => {
    expect(earliestBookable(new Date(2026, 11, 26, 2, 10, 0)).time).toBe('14:10')
    expect(earliestBookable(new Date(2026, 11, 26, 2, 10, 1)).time).toBe('14:11')
  })
  it('進位可以跨日、跨年', () => {
    expect(earliestBookable(new Date(2026, 11, 31, 11, 59, 30))).toEqual({ date: '2027-01-01', time: '00:00', label: '1/1 00:00' })
  })
  it('門檻當天只留來得及的，之後的日期全部保留，更早的日期都不行', () => {
    const slots = [slot('14:00'), slot('14:10'), slot('14:20')]
    const earliest = earliestBookable(new Date(2026, 11, 26, 2, 5, 0))
    expect(bookableSlots(slots, '2026-12-26', earliest).map((s) => s.time)).toEqual(['14:10', '14:20'])
    expect(bookableSlots(slots, '2026-12-27', earliest)).toEqual(slots)
    expect(bookableSlots(slots, '2026-12-25', earliest)).toEqual([])
    expect(bookableSlots(slots, null, earliest)).toEqual([])
  })
})
