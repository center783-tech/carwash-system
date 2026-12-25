<template>
  <!-- 深淺色開關：role=switch，報讀器會讀「深色模式，開啟／關閉」 -->
  <button
    ref="btnEl"
    type="button"
    class="tt"
    role="switch"
    :aria-checked="isDark"
    aria-label="深色模式"
    :title="isDark ? '切換成淺色' : '切換成深色'"
    @click="toggle"
  >
    <span class="tt__track" aria-hidden="true"><i class="tt__knob" /></span>
  </button>
</template>

<script setup>
import { ref, nextTick } from 'vue'
import { isDark, setDark } from '@/utils/theme'

const btnEl = ref(null)

// 支援的瀏覽器從開關位置畫圓展開；舊瀏覽器或偏好減少動態就直接換
async function toggle() {
  const swap = async () => {
    setDark(!isDark.value)
    await nextTick()
  }
  if (!document.startViewTransition || window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    return swap()
  }
  const r = btnEl.value.getBoundingClientRect()
  const x = r.x + r.width / 2
  const y = r.y + r.height / 2
  const radius = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y))
  try {
    await document.startViewTransition(swap).ready
    document.documentElement.animate(
      { clipPath: [`circle(0 at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`] },
      { duration: 500, easing: 'ease-in-out', pseudoElement: '::view-transition-new(root)' }
    )
  } catch {
    // 分頁在背景時轉場會被瀏覽器略過，顏色已經換好
  }
}
</script>

<style scoped>
.tt {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 44px;
  padding: 0;
  background: none;
  border: 0;
  border-radius: 999px;
  cursor: pointer;
}
.tt__track {
  position: relative;
  box-sizing: border-box;
  width: 48px;
  height: 28px;
  border: 1px solid var(--toggle-edge);
  border-radius: 999px;
  background: var(--toggle-track);
}
.tt__knob {
  position: absolute;
  top: 3px;
  left: 3px;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--toggle-sun);
  transition: transform 0.3s cubic-bezier(0.3, 1.4, 0.5, 1);
}
.tt[aria-checked='true'] .tt__knob {
  transform: translateX(20px);
  background: transparent;
  box-shadow: inset -7px -2px 0 var(--toggle-moon);
}
.tt:focus-visible {
  outline: 3px solid var(--toggle-focus);
  outline-offset: 1px;
}
@media (prefers-reduced-motion: reduce) {
  .tt__knob {
    transition: none;
  }
}
</style>
