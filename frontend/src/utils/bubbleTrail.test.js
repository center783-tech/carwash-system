import { describe, expect, it, vi } from 'vitest'
import { createBubbleTrailController, isBubbleTrailRoute, MAX_BUBBLES } from './bubbleTrail.js'

function setup(random = () => 0.5) {
  const children = []
  const layer = {
    get childElementCount() { return children.length },
    append(node) { children.push(node) },
    replaceChildren() { children.splice(0) }
  }
  const windowRef = {
    matchMedia: vi.fn((query) => ({ matches: query !== '(prefers-reduced-motion: reduce)' })),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn()
  }
  const documentRef = {
    hidden: false,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    createElement: vi.fn(() => ({ style: {}, animate: vi.fn(() => ({})), remove: vi.fn() }))
  }
  let time = 111
  const controller = createBubbleTrailController({ layer, windowRef, documentRef, now: () => time, random })
  return { children, controller, documentRef, layer, setTime: (value) => { time = value }, windowRef }
}

describe('bubble trail', () => {
  it.each(['/','/services','/login','/register','/reservations','/reservations/new','/coupons','/member/profile'])('is enabled on public and member route %s', (path) => {
    expect(isBubbleTrailRoute(path)).toBe(true)
  })

  it.each(['/admin','/admin/','/admin/login','/admin/dashboard','/ADMIN/login'])('is disabled on admin route %s', (path) => {
    expect(isBubbleTrailRoute(path)).toBe(false)
  })

  it('stays disabled before the initial route has matched', () => {
    expect(isBubbleTrailRoute('/', 0)).toBe(false)
    expect(isBubbleTrailRoute('/', 1)).toBe(true)
  })

  it('creates two separated bubbles for each eligible pointer move', () => {
    const { children, controller, layer } = setup()
    controller.onMove({ pointerType: 'mouse', clientX: 100, clientY: 100 })
    expect(children).toHaveLength(2)
    expect(Number.parseFloat(children[0].style.left)).not.toBe(Number.parseFloat(children[1].style.left))
    expect(layer.childElementCount).toBe(2)
  })

  it.each([0, 0.5, 1])('keeps the two bubbles from overlapping when random is %s', (value) => {
    const { children, controller } = setup(() => value)
    controller.onMove({ pointerType: 'mouse', clientX: 100, clientY: 100 })
    const [left, right] = children.map(({ style }) => ({ x: Number.parseFloat(style.left), size: Number.parseFloat(style.width) }))
    expect(left.size).toBe(8 + value * 16)
    expect(right.size).toBe(left.size)
    expect(left.x + left.size).toBeLessThanOrEqual(right.x)
  })

  it('caps the number of bubbles at twelve', () => {
    const { children, controller, setTime } = setup()
    for (let index = 0; index < 8; index += 1) {
      setTime(111 + index * 110)
      controller.onMove({ pointerType: 'mouse', clientX: 100 + index * 40, clientY: 100 })
    }
    expect(MAX_BUBBLES).toBe(12)
    expect(children).toHaveLength(12)
  })

  it('removes listeners and clears bubbles on stop', () => {
    const { children, controller, documentRef, windowRef } = setup()
    expect(controller.start()).toBe(true)
    controller.onMove({ pointerType: 'mouse', clientX: 100, clientY: 100 })
    controller.stop()
    expect(children).toHaveLength(0)
    expect(windowRef.removeEventListener).toHaveBeenCalledWith('pointermove', expect.any(Function))
    expect(documentRef.removeEventListener).toHaveBeenCalledWith('visibilitychange', expect.any(Function))
  })

  it('does not attach listeners when reduced motion is requested', () => {
    const { controller, windowRef, documentRef } = setup()
    windowRef.matchMedia.mockReturnValueOnce({ matches: true }).mockReturnValueOnce({ matches: true })
    expect(controller.start()).toBe(false)
    expect(windowRef.addEventListener).not.toHaveBeenCalled()
    expect(documentRef.addEventListener).not.toHaveBeenCalled()
  })
})
