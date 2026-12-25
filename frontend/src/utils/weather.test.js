import { describe, it, expect } from 'vitest'
import { describeWeather, weatherSky, isDaytime, taipeiNow } from './weather'

describe('天氣背景', () => {
  it.each([
    [0, 'sunny'], [1, 'sunny'], [2, 'cloudy'], [3, 'cloudy'], [45, 'cloudy'], [71, 'cloudy'], [86, 'cloudy'],
    [51, 'rain'], [63, 'rain'], [82, 'rain'], [95, 'thunder'], [99, 'thunder']
  ])('代碼 %i 是 %s', (code, sky) => {
    expect(weatherSky(code)).toBe(sky)
  })
  it('沒有代碼就不做特效', () => {
    expect(weatherSky(undefined)).toBeNull()
  })
})

it('夜晚的晴天改用月亮，雨天圖示不變', () => {
  expect(describeWeather(0, false).icon).toBe('🌙')
  expect(describeWeather(0).icon).toBe('☀️')
  expect(describeWeather(63, false)).toEqual(describeWeather(63, true))
})

it('陣雪有文字與景色；沒對到的代碼不留空白、也不當成晴天', () => {
  for (const code of [85, 86]) {
    expect(describeWeather(code).text).toBe('陣雪')
    expect(weatherSky(code)).toBe('cloudy')
  }
  for (const code of [4, 30, 50, 90, -1, 999999]) {
    expect(describeWeather(code).text).not.toMatch(/^(—|晴.*)?$/)
    expect(weatherSky(code)).not.toBe('sunny')
  }
  expect(describeWeather(undefined).text).toBe('天氣狀況不明')
})

describe('白天或夜晚', () => {
  const rise = '2026-12-26T06:38'
  const set = '2026-12-26T17:14'
  it('API 有給 is_day 就照它', () => {
    expect(isDaytime(0, '2026-12-26T12:00', rise, set)).toBe(false)
    expect(isDaytime(1, '2026-12-26T23:00', rise, set)).toBe(true)
  })
  it('沒給時看日出日落', () => {
    expect(['06:37', '06:38', '17:13', '17:14', '23:00'].map((h) => isDaytime(undefined, `2026-12-26T${h}`, rise, set)))
      .toEqual([false, true, true, false, false])
  })
  it('連日出日落都沒有就看時間', () => {
    expect(['05:59', '06:00', '17:59', '18:00'].map((h) => isDaytime(null, `2026-12-26T${h}`))).toEqual([false, true, true, false])
  })
  it('台北時間比 UTC 多 8 小時', () => {
    expect(taipeiNow(Date.parse('2026-12-26T20:30:00Z'))).toBe('2026-12-27T04:30')
  })
})
