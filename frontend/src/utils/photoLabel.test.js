import { describe, it, expect } from 'vitest'
import { photoLabel } from './photoLabel'

describe('photoLabel', () => {
  it('依索引產生圖號', () => {
    expect(photoLabel(0)).toBe('圖1')
    expect(photoLabel(4)).toBe('圖5')
  })
})
