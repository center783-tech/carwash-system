import { describe, it, expect, vi } from 'vitest'
import { watchSteps } from './entrance'

// 依欄數排出四步的 offsetTop
const layout = (columns) => [0, 1, 2, 3].map((i) => ({ offsetTop: Math.floor(i / columns) * 200 }))

function fakeWindow({ reduce = false } = {}) {
  const win = { matchMedia: () => ({ matches: reduce }), observer: null }
  win.IntersectionObserver = class {
    constructor(callback) {
      this.callback = callback
      this.observe = vi.fn()
      this.unobserve = vi.fn()
      this.disconnect = vi.fn()
      win.observer = this
    }
  }
  return win
}

function start(columns) {
  const win = fakeWindow()
  const items = layout(columns)
  const handlers = { arm: vi.fn(), play: vi.fn() }
  const stop = watchSteps(items, handlers, win)
  const enter = (...indexes) => win.observer.callback(indexes.map((i) => ({ target: items[i], isIntersecting: true })))
  return { win, items, stop, enter, ...handlers }
}

describe('watchSteps', () => {
  it('先藏起來並觀察每一步；還沒進畫面不播', () => {
    const { win, items, arm, play } = start(4)
    expect(arm).toHaveBeenCalledOnce()
    expect(win.observer.observe).toHaveBeenCalledTimes(4)
    win.observer.callback(items.map((target) => ({ target, isIntersecting: false })))
    expect(play).not.toHaveBeenCalled()
  })

  it('四欄一起進畫面：依序隔 1 秒，每步只播一次', () => {
    const { win, items, enter, play } = start(4)
    enter(2, 0, 3, 1) // 回報順序不保證
    expect(play.mock.calls).toEqual([[0, 0], [1, 1000], [2, 2000], [3, 3000]])
    for (const el of items) expect(win.observer.unobserve).toHaveBeenCalledWith(el)
  })

  it('兩欄：同一排左右隔 1 秒，下一排進畫面時不用等上一排', () => {
    const { enter, play } = start(2)
    enter(0, 1)
    enter(2, 3)
    expect(play.mock.calls).toEqual([[0, 0], [1, 1000], [2, 0], [3, 1000]])
  })

  it('單欄：捲到哪步就播哪步；快速捲過最多等不到 0.3 秒', () => {
    const { enter, play } = start(1)
    enter(0)
    enter(1, 2, 3)
    expect(play.mock.calls).toEqual([[0, 0], [1, 0], [2, 80], [3, 160]])
  })

  it('離開頁面時清掉 observer', () => {
    const { win, stop } = start(4)
    stop()
    expect(win.observer.disconnect).toHaveBeenCalled()
  })

  it.each([
    ['減少動態', fakeWindow({ reduce: true })],
    ['沒有 IntersectionObserver', { matchMedia: () => ({ matches: false }) }]
  ])('%s：不藏內容', (_, win) => {
    const arm = vi.fn()
    watchSteps(layout(4), { arm, play: vi.fn() }, win)()
    expect(arm).not.toHaveBeenCalled()
  })
})
