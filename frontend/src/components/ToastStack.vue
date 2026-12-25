<template>
  <Teleport to="body">
    <!-- 朗讀區要一直存在，內容是後來加進去的，螢幕報讀器才會唸 -->
    <div class="toast-sr" aria-live="polite">
      <p v-for="t in toasts.filter((x) => x.type !== 'error')" :key="t.id">{{ spoken(t) }}</p>
    </div>
    <div class="toast-sr" aria-live="assertive">
      <p v-for="t in toasts.filter((x) => x.type === 'error')" :key="t.id">{{ spoken(t) }}</p>
    </div>

    <TransitionGroup tag="div" name="toast" class="toast-stack" role="region" aria-label="通知">
      <div
        v-for="t in toasts"
        :key="t.id"
        class="toast"
        :class="[`toast--${t.type}`, { 'toast--paused': t.paused }]"
        @pointerenter="pauseToast(t.id, 'pointer')"
        @pointerleave="resumeToast(t.id, 'pointer')"
        @pointercancel="resumeToast(t.id, 'pointer')"
        @focusin="pauseToast(t.id, 'focus')"
        @focusout="resumeToast(t.id, 'focus')"
        @keydown.esc="dismissToast(t.id)"
      >
        <span class="toast__icon" aria-hidden="true">{{ ICONS[t.type] }}</span>
        <component :is="t.onClick ? 'button' : 'div'" class="toast__text" :type="t.onClick ? 'button' : undefined" @click="activate(t)">
          <strong v-if="t.title">{{ t.title }}</strong>
          <span>{{ t.message }}</span>
        </component>
        <button type="button" class="toast__close" aria-label="關閉通知" @click="dismissToast(t.id)">×</button>
        <i v-if="t.duration > 0" class="toast__life" :style="{ animationDuration: `${t.duration}ms` }" aria-hidden="true" />
      </div>
    </TransitionGroup>
  </Teleport>
</template>

<script setup>
import { toasts, pauseToast, resumeToast, dismissToast } from '@/utils/toast'

const ICONS = { success: '✓', error: '!', warning: '!', info: 'i' }
const LABELS = { success: '成功', error: '錯誤', warning: '注意', info: '通知' }

const spoken = (t) => [LABELS[t.type], t.title, t.message].filter(Boolean).join('：')

function activate(t) {
  if (!t.onClick) return
  dismissToast(t.id)
  t.onClick()
}
</script>

<style scoped>
.toast-sr {
  position: fixed;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

/* 要蓋在 Element Plus 的彈窗之上（它的 z-index 從 2000 起跳） */
.toast-stack {
  position: fixed;
  top: 84px;
  right: 20px;
  z-index: 10000;
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: min(360px, calc(100vw - 24px));
  pointer-events: none;
}

.toast {
  position: relative;
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 12px;
  overflow: hidden;
  padding: 12px 6px 14px 14px;
  border-radius: var(--radius-md);
  border: 1px solid var(--toast-border, transparent);
  background: var(--toast-bg);
  color: var(--toast-text);
  box-shadow: var(--shadow-pop);
  pointer-events: auto;
  /* 手機按住通知時不要變成捲動或選字，按住才停得住 */
  touch-action: none;
  -webkit-user-select: none;
  user-select: none;
  -webkit-touch-callout: none;
}

.toast--success { --toast-accent: var(--toast-success); }
.toast--error { --toast-accent: var(--toast-error); }
.toast--warning { --toast-accent: var(--toast-warning); }
.toast--info { --toast-accent: var(--toast-info); }

.toast__icon {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--toast-accent);
  color: var(--toast-bg);
  font-weight: 700;
}

.toast__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 0;
  border: 0;
  background: none;
  color: inherit;
  font: inherit;
  font-size: 15px;
  line-height: 1.5;
  text-align: left;
  word-break: break-word;
}
button.toast__text {
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.toast__close {
  width: 44px;
  height: 44px;
  border: 0;
  background: none;
  color: inherit;
  font-size: 22px;
  cursor: pointer;
}
.toast__close:focus-visible,
button.toast__text:focus-visible {
  outline: 2px solid var(--toast-text);
  outline-offset: -2px;
}

.toast__life {
  position: absolute;
  left: 0;
  bottom: 0;
  width: 100%;
  height: 4px;
  background: var(--toast-accent);
  transform-origin: left;
  animation: toast-life linear forwards;
}
.toast--paused .toast__life {
  animation-play-state: paused;
}
@keyframes toast-life {
  to { transform: scaleX(0); }
}

.toast-enter-active {
  transition: transform 0.35s cubic-bezier(0.2, 1.2, 0.4, 1), opacity 0.2s;
}
.toast-leave-active {
  transition: transform 0.25s ease, opacity 0.25s ease;
}
.toast-move {
  transition: transform 0.25s ease;
}
.toast-enter-from {
  transform: translateX(120%);
  opacity: 0;
}
.toast-leave-to {
  transform: translateX(60%);
  opacity: 0;
}

@media (max-width: 768px) {
  .toast-stack {
    top: calc(72px + env(safe-area-inset-top));
    right: 12px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .toast-enter-active,
  .toast-leave-active,
  .toast-move {
    transition: none;
  }
  .toast__life {
    display: none;
  }
}
</style>
