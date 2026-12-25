import { describe, it, expect } from 'vitest'
import { readFileSync, readdirSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const read = (path) => readFileSync(fileURLToPath(new URL(path, import.meta.url)), 'utf8')
const theme = read('./theme.css')
const main = read('../../main.js')

function token(name) {
  const value = theme.match(new RegExp(`${name}:\\s*([^;]+);`))?.[1].trim()
  const ref = value?.match(/^var\((--[\w-]+)\)$/)?.[1]
  return ref ? token(ref) : value
}
function luminance(hex) {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
function contrast(a, b) {
  const [x, y] = [luminance(a), luminance(b)].sort((m, n) => n - m)
  return (x + 0.05) / (y + 0.05)
}

describe('品牌色不能被 Element Plus 預設值蓋掉', () => {
  it('main.js 先載入 Element Plus 的 base.css，再載入 theme.css', () => {
    const base = main.indexOf("import 'element-plus/theme-chalk/base.css'")
    expect(base).toBeGreaterThan(-1)
    expect(base).toBeLessThan(main.indexOf("import './assets/styles/theme.css'"))
    // 元件也會帶入 base.css，所以必須比任何會載入元件的檔案更早
    expect(base).toBeLessThan(main.indexOf("from './App.vue'"))
  })

  it('主要顏色是品牌青綠色', () => {
    expect(token('--el-color-primary')).toBe('#155f6c')
  })
})

it('沒有寫死 Element Plus 預設藍或舊的首頁卡片藍', () => {
  const src = fileURLToPath(new URL('../../', import.meta.url))
  const blue = /#(409eff|337ecc|66b1ff|79bbff|a0cfff|c6e2ff|d9ecff|ecf5ff|11507a|1a5fa0|e3f0fb|c3dcf0)\b|\b(64, ?158, ?255|26, ?95, ?160)\b/i
  const files = readdirSync(src, { recursive: true }).filter((f) => /\.(vue|css|js)$/.test(f) && !f.endsWith('.test.js'))
  expect(files.length).toBeGreaterThan(50)
  expect(files.filter((f) => blue.test(readFileSync(src + f, 'utf8')))).toEqual([])
})

it('選取或滑過的淺青綠底上，小灰字看得清楚', () => {
  expect(contrast(token('--el-color-info'), token('--el-color-primary-light-9'))).toBeGreaterThanOrEqual(4.5)
})

describe.each(['primary', 'success', 'warning', 'danger', 'info'])('%s 的文字對比', (type) => {
  const c = (suffix = '') => token(`--el-color-${type}${suffix}`)
  it('白字按鈕在一般、滑過、按下時都看得清楚', () => {
    for (const s of ['', '-light-3', '-dark-2']) expect(contrast('#ffffff', c(s))).toBeGreaterThanOrEqual(4.5)
  })
  it('停用的按鈕仍讀得到字', () => {
    expect(contrast(token('--el-button-disabled-text-color'), token('--el-button-disabled-bg-color'))).toBeGreaterThanOrEqual(4.5)
  })
  it('淺底按鈕、標籤與白底連結的字看得清楚', () => {
    expect(contrast(c(), c('-light-9'))).toBeGreaterThanOrEqual(4.5)
    expect(contrast(c(), '#f3f6f6')).toBeGreaterThanOrEqual(4.5)
  })
})
