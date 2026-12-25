<template>
  <!-- 不用 disabled：按下後焦點要留在按鈕上；送出中與成功時在 onClick 擋掉 -->
  <button
      :type="type"
      class="sb"
      :class="[`sb--${state}`, { 'sb--block': block }]"
      :aria-disabled="locked"
      :aria-busy="state === 'loading'"
      @click="onClick"
  >
    <span class="sb__face" aria-hidden="true" />
    <span class="sb__label"><slot /></span>
    <svg class="sb__icon" viewBox="0 0 40 40" aria-hidden="true">
      <circle cx="20" cy="20" r="16" />
      <path pathLength="1" d="M10 21l7 7 14-15" />
    </svg>
    <span class="sb__sr" aria-live="polite">{{ state === 'loading' ? '處理中' : '' }}</span>
  </button>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  /** idle | loading | success | error，通常來自 useSubmitState */
  state: { type: String, default: 'idle' },
  type: { type: String, default: 'submit' },
  block: { type: Boolean, default: false }
})
const emit = defineEmits(['click'])

const locked = computed(() => props.state === 'loading' || props.state === 'success')

function onClick(event) {
  if (locked.value) {
    event.preventDefault()
    return
  }
  emit('click', event)
}
</script>

<style scoped>
.sb {
  position: relative;
  display: inline-grid;
  place-items: center;
  min-width: 96px;
  min-height: 44px;
  padding: 0 22px;
  border: 0;
  background: none;
  color: var(--on-primary);
  font: inherit;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
}
.sb--block {
  display: grid;
  width: 100%;
}

/* 底色獨立一層：縮成圓形時按鈕本身的大小不變，版面不會跳 */
.sb__face {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 50%;
  width: 100%;
  transform: translateX(-50%);
  border-radius: 999px;
  background: var(--el-color-primary);
  transition: width 0.4s cubic-bezier(0.3, 1.2, 0.5, 1), background-color 0.3s;
}
.sb:hover .sb__face {
  background: var(--el-color-primary-light-3);
}
.sb:focus-visible {
  outline: none;
}
.sb:focus-visible .sb__face {
  outline: 3px solid var(--el-color-primary);
  outline-offset: 2px;
}
.sb__label {
  position: relative;
  transition: opacity 0.2s;
}

.sb__icon {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 30px;
  height: 30px;
  translate: -50% -50%;
  fill: none;
  stroke: var(--on-primary);
  stroke-width: 4;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.sb__icon circle {
  stroke-dasharray: 30 100;
  opacity: 0;
  transform-origin: center;
}
.sb__icon path {
  stroke-dasharray: 1;
  stroke-dashoffset: 1;
  opacity: 0;
}

.sb--loading,
.sb--success {
  cursor: default;
}
.sb--loading .sb__face,
.sb--success .sb__face {
  width: 44px;
}
.sb--loading .sb__label,
.sb--success .sb__label {
  opacity: 0;
}
.sb--loading .sb__icon circle {
  opacity: 1;
  animation: sb-spin 0.8s linear infinite;
}
.sb--success .sb__face,
.sb--success:hover .sb__face {
  background: var(--el-color-success);
}
.sb--success .sb__icon path {
  opacity: 1;
  stroke-dashoffset: 0;
  transition: stroke-dashoffset 0.4s 0.1s;
}
.sb--error .sb__face,
.sb--error:hover .sb__face {
  background: var(--el-color-danger);
}
.sb--error {
  animation: sb-shake 0.4s;
}

.sb__sr {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

@keyframes sb-spin {
  to { transform: rotate(360deg); }
}
@keyframes sb-shake {
  20% { transform: translateX(-12px); }
  40% { transform: translateX(12px); }
  60% { transform: translateX(-8px); }
  80% { transform: translateX(8px); }
}

@media (prefers-reduced-motion: reduce) {
  .sb__face,
  .sb__label,
  .sb--success .sb__icon path {
    transition: none;
  }
  .sb--loading .sb__icon circle {
    animation: none;
    stroke-dasharray: 75 100;
  }
  .sb--error {
    animation: none;
  }
}
</style>
