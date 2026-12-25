import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { toast, toasts, showToast, pauseToast, resumeToast, clearToasts, routeElMessage } from './toast'

describe('角落通知', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => {
    clearToasts()
    vi.useRealTimers()
  })

  it('約 4 秒後自動消失', () => {
    toast.success('已儲存')
    vi.advanceTimersByTime(3999)
    expect(toasts).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(toasts).toHaveLength(0)
  })

  it('停住時不倒數，全部放開才接著算剩下的時間', () => {
    toast.info('hi')
    const { id } = toasts[0]
    vi.advanceTimersByTime(1000)
    pauseToast(id, 'pointer')
    pauseToast(id, 'focus')
    vi.advanceTimersByTime(60000)
    resumeToast(id, 'pointer')
    vi.advanceTimersByTime(60000)
    expect(toasts).toHaveLength(1)
    resumeToast(id, 'focus')
    vi.advanceTimersByTime(2999)
    expect(toasts).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(toasts).toHaveLength(0)
  })

  it('可手動關閉、多則堆疊，超過上限丟掉最舊的', () => {
    const first = toast.error('1')
    for (let i = 2; i <= 3; i++) toast.warning(String(i))
    first.close()
    expect(toasts.map((t) => t.message)).toEqual(['2', '3'])
    for (let i = 4; i <= 8; i++) toast.info(String(i))
    expect(toasts.map((t) => t.message)).toEqual(['4', '5', '6', '7', '8'])
  })

  it('duration 0 不自動消失', () => {
    showToast({ message: '留著', duration: 0 })
    vi.advanceTimersByTime(60000)
    expect(toasts).toHaveLength(1)
  })

  it('ElMessage 的呼叫導到角落通知（字串與物件寫法）', () => {
    const el = {}
    routeElMessage(el)
    el.success('好了')
    el.error({ message: '壞了', duration: 0 })
    expect(toasts.map((t) => [t.type, t.message])).toEqual([['success', '好了'], ['error', '壞了']])
    el.closeAll()
    expect(toasts).toHaveLength(0)
  })
})
