export const MAX_BUBBLES = 12
export const MIN_GAP_MS = 110
export const MIN_DISTANCE = 36
// 兩顆的中心各往左右偏這麼多；泡泡最大 24px，相距 26px 才不會重疊
export const SIDE_OFFSET = 13

export function isBubbleTrailRoute(path, matchedLength = 1) {
  return matchedLength > 0 && !/^\/admin(?:\/|$)/i.test(path)
}

export function createBubbleTrailController({ layer, windowRef = window, documentRef = document, now = () => performance.now(), random = Math.random }) {
  let last = { t: 0, x: 0, y: 0 }

  function clear() {
    layer?.replaceChildren()
  }

  function onVisibility() {
    if (documentRef.hidden) clear()
  }

  function onMove(event) {
    if (event.pointerType !== 'mouse' || !layer || layer.childElementCount >= MAX_BUBBLES) return
    const time = now()
    if (time - last.t < MIN_GAP_MS || Math.hypot(event.clientX - last.x, event.clientY - last.y) < MIN_DISTANCE) return
    last = { t: time, x: event.clientX, y: event.clientY }

    for (const direction of [-1, 1]) {
      if (layer.childElementCount >= MAX_BUBBLES) break
      const size = 8 + random() * 16
      const bubble = documentRef.createElement('span')
      bubble.className = 'trail__bubble'
      bubble.style.width = bubble.style.height = `${size}px`
      bubble.style.left = `${event.clientX - size / 2 + direction * SIDE_OFFSET}px`
      bubble.style.top = `${event.clientY - size / 2 + (random() * 6 - 3)}px`
      layer.append(bubble)
      bubble.animate(
        [
          { transform: 'translate(0, 0) scale(0.7)', opacity: 0.9 },
          { transform: `translate(${random() * 30 - 15}px, -${30 + random() * 30}px) scale(1.15)`, opacity: 0 }
        ],
        { duration: 900, easing: 'ease-out' }
      ).onfinish = () => bubble.remove()
    }
  }

  function start() {
    if (!windowRef.matchMedia('(hover: hover) and (pointer: fine)').matches) return false
    if (windowRef.matchMedia('(prefers-reduced-motion: reduce)').matches) return false
    windowRef.addEventListener('pointermove', onMove, { passive: true })
    documentRef.addEventListener('visibilitychange', onVisibility)
    return true
  }

  function stop() {
    windowRef.removeEventListener('pointermove', onMove)
    documentRef.removeEventListener('visibilitychange', onVisibility)
    clear()
  }

  return { start, stop, onMove, clear }
}
