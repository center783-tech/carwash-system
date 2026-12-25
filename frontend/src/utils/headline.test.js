import { it, expect } from 'vitest'
import { HEADLINE_WORDS, headlineIndex } from './headline'

it('依捲動位置換詞，不會超出清單；往回捲會換回來', () => {
  expect([0, 59, 60, 169, 170, 5000, -20].map(headlineIndex)).toEqual([0, 0, 1, 1, 2, 2, 0])
  expect(headlineIndex(1e6)).toBeLessThan(HEADLINE_WORDS.length)
})

it('每個詞字數相同', () => {
  expect(new Set(HEADLINE_WORDS.map((w) => w.length)).size).toBe(1)
})
