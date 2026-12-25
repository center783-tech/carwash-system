<template>
  <span ref="areaEl" class="magnet" @pointermove="onMove" @pointerleave="release">
    <router-link ref="linkEl" :to="to" class="magnet__link">
      <span ref="labelEl" class="magnet__label"><slot /></span>
    </router-link>
  </span>
</template>

<script setup>
import { ref, onBeforeUnmount } from 'vue'

defineProps({ to: { type: [String, Object], required: true } })

const areaEl = ref(null)
const linkEl = ref(null)
const labelEl = ref(null)

const canMove = () =>
  window.matchMedia('(hover: hover) and (pointer: fine)').matches &&
  !window.matchMedia('(prefers-reduced-motion: reduce)').matches

// 彈簧：往滑鼠靠過去，離開時晃一下再停；停下來就不再排下一格
let tx = 0, ty = 0, x = 0, y = 0, vx = 0, vy = 0
let frame = 0

function tick() {
  vx = (vx + (tx - x) * 0.12) * 0.78
  vy = (vy + (ty - y) * 0.12) * 0.78
  x += vx
  y += vy
  const settled = Math.abs(tx - x) + Math.abs(ty - y) + Math.abs(vx) + Math.abs(vy) < 0.1
  if (settled) { x = tx; y = ty }
  linkEl.value.$el.style.transform = `translate(${x}px, ${y}px)`
  labelEl.value.style.transform = `translate(${x * 0.35}px, ${y * 0.35}px)`
  frame = settled ? 0 : requestAnimationFrame(tick)
}

const start = () => { if (!frame) frame = requestAnimationFrame(tick) }

function onMove(e) {
  if (!canMove()) return
  const r = areaEl.value.getBoundingClientRect()
  tx = (e.clientX - r.x - r.width / 2) * 0.3
  ty = (e.clientY - r.y - r.height / 2) * 0.3
  start()
}

function release() {
  tx = 0
  ty = 0
  if (x || y) start()
}

onBeforeUnmount(() => cancelAnimationFrame(frame))
</script>

<style scoped>
.magnet {
  display: inline-block;
  padding: 24px 40px;
}
.magnet__link {
  display: inline-block;
  padding: 15px 40px;
  font-size: 15px;
  letter-spacing: 0.2em;
  color: var(--g-head, #10454f);
  text-decoration: none;
  border: 1px solid var(--g-head, #10454f);
  border-radius: 60px;
  transition: background-color 0.3s ease, color 0.3s ease;
}
.magnet__link:hover {
  color: var(--surface, #fff);
  background: var(--g-head, #10454f);
}
.magnet__link:focus-visible {
  outline: 3px solid var(--g-head, #10454f);
  outline-offset: 3px;
}
.magnet__label {
  display: inline-block;
}
@media (prefers-reduced-motion: reduce) {
  .magnet__link {
    transition: none;
  }
}
</style>
