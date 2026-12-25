import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { useSubmitState, RESET_MS } from './useSubmitState'

describe('送出按鈕狀態', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  it('跟著 task 走：送出中 → 打勾 → 一段時間後復原', async () => {
    const submit = useSubmitState()
    let finish
    const running = submit.run(() => new Promise((resolve) => { finish = resolve }))
    vi.advanceTimersByTime(60000)
    expect(submit.state.value).toBe('loading')
    expect(submit.busy.value).toBe(true)
    finish('ok')
    await expect(running).resolves.toBe('ok')
    expect(submit.state.value).toBe('success')
    expect(submit.busy.value).toBe(true)
    vi.advanceTimersByTime(RESET_MS)
    expect(submit.state.value).toBe('idle')
  })

  it('失敗變紅、可以重按，錯誤照樣丟出來', async () => {
    const submit = useSubmitState()
    await expect(submit.run(() => Promise.reject(new Error('x')))).rejects.toThrow('x')
    expect(submit.state.value).toBe('error')
    expect(submit.busy.value).toBe(false)
    vi.advanceTimersByTime(RESET_MS)
    expect(submit.state.value).toBe('idle')
  })

  it('打勾後停 600ms；減少動態效果時不停', async () => {
    const done = vi.fn()
    useSubmitState().hold().then(done)
    await vi.advanceTimersByTimeAsync(599)
    expect(done).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(1)
    expect(done).toHaveBeenCalled()
    vi.stubGlobal('matchMedia', () => ({ matches: true }))
    await expect(useSubmitState().hold()).resolves.toBeUndefined()
    vi.unstubAllGlobals()
  })

  it('keep：成功後一直鎖住', async () => {
    const submit = useSubmitState()
    await submit.run(async () => {}, { keep: true })
    vi.advanceTimersByTime(60000)
    expect(submit.state.value).toBe('success')
  })
})
