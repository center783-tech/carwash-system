import { describe, it, expect } from 'vitest'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const theme = readFileSync(fileURLToPath(new URL('./theme.css', import.meta.url)), 'utf8')
const darkBlock = theme.slice(theme.indexOf('\nhtml.dark {'), theme.indexOf('\n}', theme.indexOf('\nhtml.dark {')))

function token(name) {
  const value = darkBlock.match(new RegExp(`\\n  ${name}:\\s*([^;]+);`))?.[1].trim()
  const ref = value?.match(/^var\((--[\w-]+)\)$/)?.[1]
  return ref ? token(ref) : value
}
const channel = (v) => (v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4)
function luminance(hex) {
  const [r, g, b] = [1, 3, 5].map((i) => channel(parseInt(hex.slice(i, i + 2), 16) / 255))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
function contrast(a, b) {
  const [x, y] = [luminance(a), luminance(b)].sort((m, n) => n - m)
  return (x + 0.05) / (y + 0.05)
}

describe('深色配色對比', () => {
  it.each(['--ink', '--ink-text-secondary', '--rinse-deep', '--danger', '--wax-deep', '--price-accent', '--warn-accent', '--text-muted'])(
    '%s 在頁面底與卡片底上至少 4.5', (name) => {
      for (const bg of ['--paper', '--surface']) expect(contrast(token(name), token(bg))).toBeGreaterThanOrEqual(4.5)
    })
  it('實心按鈕的底色配白字至少 4.5', () => {
    for (const bg of [token('--brand-fill'), '#1d7585', '#2b6e49', '#317c53', '#a93a32', '#b8463d']) {
      expect(contrast('#ffffff', bg)).toBeGreaterThanOrEqual(4.5)
    }
  })
  it.each(['primary', 'success', 'warning', 'danger', 'info'])('%s 標籤與外框按鈕的字至少 4.5', (type) => {
    const color = token(`--el-color-${type}`)
    for (const bg of [token(`--el-color-${type}-light-9`), token('--surface')]) expect(contrast(color, bg)).toBeGreaterThanOrEqual(4.5)
  })
  it('輸入框邊框至少 3', () => {
    for (const bg of ['--paper', '--surface']) expect(contrast(token('--field-border'), token(bg))).toBeGreaterThanOrEqual(3)
  })
})
