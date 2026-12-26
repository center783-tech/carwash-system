import { readFileSync } from 'node:fs'
import { describe, it, expect } from 'vitest'
import { CLOSE_MS, openMode, panelLeft } from './memberMenu'

const read = (path) => readFileSync(new URL(path, import.meta.url), 'utf8')

describe('會員選單展開方式', () => {
  it('關著打開才重播完整展開', () => {
    expect(openMode(-1, -Infinity, 0)).toBe('fresh')
    expect(openMode(-1, 1000, 1000 + CLOSE_MS)).toBe('fresh')
  })
  it('開著換組直接滑過去，收到一半移回來就接著展開', () => {
    expect(openMode(0, -Infinity, 0)).toBe('switch')
    expect(openMode(-1, 1000, 1000 + CLOSE_MS - 1)).toBe('reopen')
  })
  it('樣式的收起時間和程式一致', () => {
    expect(read('../components/MemberMenu.vue')).toContain(`--close: ${CLOSE_MS / 1000}s;`)
  })
})

describe('面板對齊', () => {
  const screen = { min: 0, max: 1000 }
  const left = (i, buttonLeft, range = screen) => panelLeft(i, 3, { left: buttonLeft, width: 60 }, 200, range)

  it('左邊切齊左、中間置中、右邊切齊右', () => {
    expect(left(0, 300)).toBe(300)
    expect(left(1, 360) + 100).toBe(360 + 30)
    expect(left(2, 420) + 200).toBe(420 + 60)
  })
  it('視窗較窄時留在畫面內', () => {
    expect(left(0, 900)).toBe(800)
    expect(left(1, 20)).toBe(0)
    expect(left(2, 50, { min: -30, max: 1000 })).toBe(-30)
  })
})

describe('導覽列', () => {
  it('手機抽屜有自己的字色，不跟著主圖上的白字', () => {
    expect(read('../components/NavBar.vue')).toMatch(/\n\.menu \{[^}]*color: var\(--ink\);/)
  })
  it('有導覽列的頁面 #app 會跟著內容長高，捲再遠導覽列都在', () => {
    expect(read('../assets/styles/theme.css')).toMatch(/#app:has\(> \.nav\) \{\s*height: auto;\s*min-height: 100%;/)
  })
})
