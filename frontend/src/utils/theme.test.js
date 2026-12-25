import { describe, it, expect } from 'vitest'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { THEME_KEY, readDark, setDark, isDark } from './theme'

function fake() {
  const data = new Map()
  const storage = { getItem: (k) => data.get(k) ?? null, setItem: (k, v) => data.set(k, v) }
  const classes = new Set()
  const root = { classList: { toggle: (c, on) => (on ? classes.add(c) : classes.delete(c)) } }
  return { storage: () => storage, root, classes }
}

describe('深淺色', () => {
  it('沒選過就是淺色，不看系統設定', () => {
    expect(readDark(fake().storage)).toBe(false)
  })
  it('切換後套用到 html 並記住', () => {
    const f = fake()
    setDark(true, f)
    expect([isDark.value, f.classes.has('dark'), readDark(f.storage)]).toEqual([true, true, true])
    setDark(false, f)
    expect([isDark.value, f.classes.has('dark'), readDark(f.storage)]).toEqual([false, false, false])
  })
  it('localStorage 被禁用時照常切換', () => {
    const storage = () => { throw new Error('SecurityError') }
    const f = fake()
    expect(readDark(storage)).toBe(false)
    expect(() => setDark(true, { root: f.root, storage })).not.toThrow()
    expect(f.classes.has('dark')).toBe(true)
  })
  it('index.html 在畫面出現前用同一個鍵套用深色', () => {
    const html = readFileSync(fileURLToPath(new URL('../../index.html', import.meta.url)), 'utf8')
    expect(html).toContain(`localStorage.getItem('${THEME_KEY}') === 'dark'`)
    expect(html.indexOf('localStorage.getItem')).toBeLessThan(html.indexOf('<body>'))
  })
})
