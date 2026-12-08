<template>
  <!-- 圖片手風琴：滑鼠移到哪一張就展開哪一張；觸控裝置點一下展開 -->
  <div class="accordion" @mouseleave="current = null">
    <article
      v-for="(item, i) in items"
      :key="item.category"
      class="panel"
      :class="{ 'panel--active': current === i }"
      tabindex="0"
      @mouseenter="current = i"
      @focusin="current = i"
      @click="current = i"
    >
      <!-- 直式照片用「高度剛好」顯示（不放大填滿），兩側用同一張圖模糊墊底 -->
      <div
        v-if="item.img && item.fit === 'height'"
        class="panel__bg panel__bg--blur"
        :style="{ backgroundImage: `url(${item.img})` }"
        aria-hidden="true"
      />
      <div
        class="panel__bg"
        :class="{ 'panel__bg--empty': !item.img, 'panel__bg--fit': item.fit === 'height' }"
        :style="item.img ? { backgroundImage: `url(${item.img})`, backgroundPosition: item.position } : null"
        aria-hidden="true"
      />
      <span class="panel__side" aria-hidden="true">{{ item.en }}<b>＋</b></span>
      <div class="panel__body">
        <span class="panel__no">{{ String(i + 1).padStart(2, '0') }}.</span>
        <h3>{{ item.category }}</h3>
        <p>{{ item.text }}</p>
        <router-link class="panel__more" :to="{ path: '/services', query: { category: item.category } }">
          VIEW MORE <b>→</b>
        </router-link>
      </div>
      <span class="panel__label" aria-hidden="true">{{ item.category }}</span>
    </article>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import washImg from '@/assets/images/cta-foam-car.jpg'
import beautyImg from '@/assets/images/beauty-car.jpg'
import maintenanceImg from '@/assets/images/maintenance-engine.jpg'

// category 要和服務頁的分類名稱一致；img 為 null 時用漸層底
const items = [
  { category: '洗車', en: 'WASH', img: washImg, position: '60% 50%', text: '泡沫沖洗、車身清潔，日常的灰塵與油垢一次帶走。' },
  { category: '美容', en: 'DETAILING', img: beautyImg, fit: 'height', position: '50% 50%', text: '打蠟、鍍膜與細部整理，讓車漆重回新車亮度。' },
  { category: '保養', en: 'MAINTENANCE', img: maintenanceImg, position: '50% 50%', text: '引擎清潔與保養項目，看不到的地方也一起照顧。' }
]

const current = ref(null)
</script>

<style scoped>
.accordion {
  display: flex;
  height: 560px;
}
.panel {
  position: relative;
  flex: 1 1 0;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  color: #fff;
  cursor: pointer;
  transition: flex-grow 0.8s ease;
}
.panel:focus-visible {
  outline: 3px solid var(--g-lime, #9ac504);
  outline-offset: -3px;
}
.panel--active {
  flex-grow: 5;
  cursor: default;
}
.panel__bg {
  position: absolute;
  inset: 0;
  background-size: cover;
  transition: transform 0.8s ease;
}
/* 高度剛好、不重複；左右空出來的地方由 --blur 墊底 */
.panel__bg--fit {
  background-size: auto 100%;
  background-repeat: no-repeat;
}
.panel__bg--blur {
  background-position: center;
  filter: blur(28px) brightness(0.8);
  transform: scale(1.15);
}
.panel--active .panel__bg--blur {
  transform: scale(1.15);
}
.panel__bg--empty {
  background: linear-gradient(160deg, #11507a 0%, var(--g-deep, #10454f) 100%);
}
.panel--active .panel__bg {
  transform: scale(1.05);
}
/* 深色遮罩讓白字看得清楚 */
.panel::after {
  content: '';
  position: absolute;
  inset: 0;
  background: rgba(10, 30, 36, 0.55);
  transition: background 0.8s ease;
}
.panel--active::after {
  background: linear-gradient(90deg, rgba(10, 30, 36, 0.82) 0%, rgba(10, 30, 36, 0.45) 60%, rgba(10, 30, 36, 0.2) 100%);
}

/* 收合時右下角的直排英文 */
.panel__side {
  position: absolute;
  right: 24px;
  bottom: 32px;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 16px;
  writing-mode: vertical-rl;
  transform: rotate(180deg);
  font-size: 13px;
  letter-spacing: 0.3em;
  transition: opacity 0.3s ease;
}
.panel__side b {
  font-weight: 400;
  color: var(--g-lime, #9ac504);
}
.panel--active .panel__side {
  opacity: 0;
}

/* 展開後浮現的內容；固定寬度，避免展開過程中文字一直重新換行 */
.panel__body {
  position: absolute;
  left: 48px;
  bottom: 48px;
  z-index: 1;
  width: min(420px, 40vw);
  opacity: 0;
  visibility: hidden;
  transform: translateY(16px);
  transition: opacity 0.2s ease, transform 0.2s ease, visibility 0s linear 0.2s;
}
.panel--active .panel__body {
  opacity: 1;
  visibility: visible;
  transform: none;
  transition: opacity 0.4s ease 0.4s, transform 0.4s ease 0.4s, visibility 0s linear 0.4s;
}
.panel__no {
  font-family: 'Noto Serif TC', serif;
  font-size: 44px;
  line-height: 1;
}
.panel__body h3 {
  margin: 16px 0 12px;
  font-size: 28px;
  letter-spacing: 0.3em;
  color: #fff;
}
.panel__body p {
  margin: 0 0 28px;
  font-size: 14px;
  line-height: 2;
  letter-spacing: 0.06em;
}
.panel__more {
  display: inline-block;
  padding: 8px 0;
  font-size: 12px;
  letter-spacing: 0.3em;
  color: #fff;
  text-decoration: none;
  border-bottom: 1px solid var(--g-lime, #9ac504);
}
.panel__more b {
  display: inline-block;
  margin-left: 32px;
  font-weight: 400;
  transition: transform 0.3s ease;
}
.panel__more:hover b {
  transform: translateX(8px);
}

/* 收合時的中文分類名稱 */
.panel__label {
  position: absolute;
  top: 50%;
  left: 50%;
  z-index: 1;
  transform: translate(-50%, -50%);
  white-space: nowrap;
  font-family: 'Noto Serif TC', serif;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: 0.4em;
  text-indent: 0.4em;
  pointer-events: none;
  transition: opacity 0.3s ease;
}
.panel--active .panel__label {
  opacity: 0;
}

/* 手機與直向平板：改成上下排列，點一下展開 */
@media (max-width: 860px) {
  /* 手機是上下排列，面板扁長，改回填滿裁切 */
  .panel__bg--fit {
    background-size: cover;
  }
  .panel__bg--blur {
    display: none;
  }
  .accordion {
    flex-direction: column;
    height: 600px;
  }
  .panel--active {
    flex-grow: 3.5;
  }
  .panel__side {
    display: none;
  }
  .panel__body {
    left: 24px;
    right: 24px;
    bottom: 24px;
    width: auto;
  }
  .panel__no {
    font-size: 32px;
  }
  .panel__body h3 {
    margin: 8px 0;
    font-size: 22px;
  }
  .panel__body p {
    margin-bottom: 12px;
    line-height: 1.8;
  }
}

@media (prefers-reduced-motion: reduce) {
  .panel,
  .panel::after,
  .panel__bg,
  .panel__side,
  .panel__label,
  .panel__body,
  .panel--active .panel__body {
    transition: none;
  }
}
</style>
