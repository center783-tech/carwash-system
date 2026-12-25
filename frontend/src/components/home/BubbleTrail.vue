<template>
  <div ref="layerEl" class="trail" aria-hidden="true" />
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'

// 滑鼠拖尾泡泡：只給有滑鼠的裝置，同時最多 6 個，不擋點擊；離開首頁時整層跟著元件移除
const MAX = 6
const MIN_GAP_MS = 110
const MIN_DISTANCE = 36

const layerEl = ref(null)
let last = { t: 0, x: 0, y: 0 }

function onMove(e) {
  const layer = layerEl.value
  if (e.pointerType !== 'mouse' || !layer || layer.childElementCount >= MAX) return
  const t = performance.now()
  if (t - last.t < MIN_GAP_MS || Math.hypot(e.clientX - last.x, e.clientY - last.y) < MIN_DISTANCE) return
  last = { t, x: e.clientX, y: e.clientY }

  const size = 8 + Math.random() * 16
  const bubble = document.createElement('span')
  bubble.className = 'trail__bubble'
  bubble.style.width = bubble.style.height = `${size}px`
  bubble.style.left = `${e.clientX - size / 2 + (Math.random() * 16 - 8)}px`
  bubble.style.top = `${e.clientY - size / 2}px`
  layer.append(bubble)
  bubble.animate(
    [
      { transform: 'translate(0, 0) scale(0.7)', opacity: 0.9 },
      { transform: `translate(${Math.random() * 30 - 15}px, -${30 + Math.random() * 30}px) scale(1.15)`, opacity: 0 }
    ],
    { duration: 900, easing: 'ease-out' }
  ).onfinish = () => bubble.remove()
}

const clear = () => layerEl.value?.replaceChildren()
const onVisibility = () => { if (document.hidden) clear() }

onMounted(() => {
  if (!window.matchMedia('(hover: hover) and (pointer: fine)').matches) return
  if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
  window.addEventListener('pointermove', onMove, { passive: true })
  document.addEventListener('visibilitychange', onVisibility)
})

onBeforeUnmount(() => {
  window.removeEventListener('pointermove', onMove)
  document.removeEventListener('visibilitychange', onVisibility)
  clear()
})
</script>

<style scoped>
.trail {
  position: fixed;
  inset: 0;
  z-index: 90;
  overflow: hidden;
  pointer-events: none;
}
/* 泡泡是程式產生的，拿不到 scoped 屬性，要用 :deep */
.trail :deep(.trail__bubble) {
  position: absolute;
  box-sizing: border-box;
  border: 1.5px solid var(--rinse);
  border-radius: 50%;
  background: radial-gradient(circle at 32% 30%, var(--surface, #fff) 0 12%, transparent 22%), var(--bubble-fill, rgba(255, 255, 255, 0.35));
}
</style>
