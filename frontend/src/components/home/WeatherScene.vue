<template>
  <!-- 純裝飾：依天空狀態放幾個用 CSS 動畫的元素，動畫只動 transform 與 opacity -->
  <div class="scene" :class="{ 'scene--paused': paused }" aria-hidden="true">
    <template v-if="night">
      <i v-for="n in 14" v-show="sky === 'sunny'" :key="'s' + n" class="star" :style="scatter(n, 7)" />
      <i class="moon" />
    </template>
    <i v-else-if="sky === 'sunny'" class="sun" />
    <template v-if="sky !== 'sunny'">
      <i v-for="n in 3" :key="'c' + n" class="cloud" :class="`cloud--${n}`" />
    </template>
    <template v-if="sky === 'rain' || sky === 'thunder'">
      <i v-for="n in 14" :key="'r' + n" class="streak" :style="scatter(n, 3)" />
      <i v-for="n in 12" :key="'d' + n" class="drop" :class="{ 'drop--slide': n % 5 === 0 }" :style="scatter(n, 11)" />
    </template>
    <i v-if="sky === 'thunder'" class="flash" />
  </div>
</template>

<script setup>
defineProps({
  sky: { type: String, required: true },
  night: { type: Boolean, default: false },
  paused: { type: Boolean, default: false }
})

// 固定算出來的位置與節奏，重新繪製時不會跳動
const scatter = (n, seed) => ({
  '--x': `${(n * 37 + seed * 13) % 100}%`,
  '--y': `${(n * 53 + seed * 29) % 88}%`,
  '--s': `${5 + ((n * seed) % 6)}px`,
  '--delay': `${-((n * 0.37 + seed * 0.11) % 3).toFixed(2)}s`,
  '--speed': `${(1.3 + ((n * seed) % 5) * 0.14).toFixed(2)}s`
})
</script>

<style scoped>
.scene {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}
.scene i {
  position: absolute;
  display: block;
}
.scene--paused i {
  animation-play-state: paused !important;
}
.sun {
  top: -90px;
  left: -60px;
  width: 280px;
  height: 280px;
  border-radius: 50%;
  background: radial-gradient(circle, var(--weather-sun) 0%, transparent 68%);
  animation: halo 9s ease-in-out infinite;
}
@keyframes halo {
  50% {
    transform: scale(1.18);
    opacity: 0.7;
  }
}
.moon {
  top: 8px;
  left: 28%;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  box-shadow: inset -8px 4px 0 var(--weather-moon);
}
.star {
  top: var(--y);
  left: var(--x);
  width: 3px;
  height: 3px;
  border-radius: 50%;
  background: var(--weather-moon);
  animation: twinkle 4s ease-in-out var(--delay) infinite;
}
@keyframes twinkle {
  50% {
    opacity: 0.25;
  }
}
.cloud {
  width: 220px;
  height: 58px;
  border-radius: 60px;
  background: var(--weather-cloud);
  filter: blur(9px);
  animation: drift 60s linear infinite;
}
.cloud::before {
  content: '';
  position: absolute;
  left: 46px;
  bottom: 16px;
  width: 96px;
  height: 78px;
  border-radius: 50%;
  background: inherit;
}
.cloud--1 {
  top: 8%;
  animation-delay: -12s;
}
.cloud--2 {
  top: 48%;
  animation-duration: 84s;
  animation-delay: -50s;
}
.cloud--3 {
  top: 68%;
  animation-duration: 72s;
  animation-delay: -31s;
}
/* left 從卡片左外走到右外；長度固定不受卡片寬度影響 */
@keyframes drift {
  from {
    left: -240px;
  }
  to {
    left: 100%;
  }
}
.streak {
  top: -30px;
  left: var(--x);
  width: 1.5px;
  height: 22px;
  background: linear-gradient(transparent, var(--weather-rain));
  animation: fall var(--speed) linear var(--delay) infinite;
}
@keyframes fall {
  from {
    top: -30px;
  }
  to {
    top: 110%;
  }
}
.drop {
  top: var(--y);
  left: var(--x);
  width: var(--s);
  height: calc(var(--s) * 1.2);
  border-radius: 50% 50% 50% 50% / 45% 45% 55% 55%;
  background: radial-gradient(circle at 35% 28%, var(--weather-glint) 0 16%, transparent 28%), var(--weather-drop);
  box-shadow: 0 1px 2px var(--weather-drop);
}
.drop--slide {
  animation: slide 9s ease-in var(--delay) infinite;
}
@keyframes slide {
  0%,
  55% {
    transform: translateY(0);
    opacity: 1;
  }
  100% {
    transform: translateY(46px);
    opacity: 0;
  }
}
/* 雷雨的亮光：很淡、每 11 秒一次、慢慢亮起再退掉 */
.flash {
  inset: 0;
  background: var(--weather-flash);
  opacity: 0;
  animation: flash 11s ease-in-out infinite;
}
@keyframes flash {
  0%,
  80%,
  100% {
    opacity: 0;
  }
  87% {
    opacity: 0.22;
  }
}
@media (max-width: 860px) {
  .moon {
    top: 16px;
    left: auto;
    right: 24px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .scene i {
    animation: none !important;
  }
  .streak,
  .flash {
    display: none !important;
  }
  .cloud--1 {
    left: 8%;
  }
  .cloud--2 {
    left: 46%;
  }
  .cloud--3 {
    left: 76%;
  }
}
</style>
