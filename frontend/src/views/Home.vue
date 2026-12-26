<template>
  <div class="home">
    <!-- ===== Hero ===== -->
    <section ref="heroEl" class="hero" :class="{ 'hero--paused': heroPaused }">
      <div class="hero__photo" ref="photoEl" :style="{ backgroundImage: `url(${heroImg})` }" aria-hidden="true" />
      <div class="hero__shade" aria-hidden="true" />

      <div class="hero__text">
        <span class="hero__en hero__in" style="--d: 0.2s">CAR WASH &amp; CARE</span>
        <h1 class="hero__headline">
          <!-- 報讀器只讀這一句完整標題；畫面上換字的部分不讀 -->
          <span class="sr-only">洗去塵囂，讓愛車重新發亮。</span>
          <span class="hero__line hero__in" style="--d: 0.5s" aria-hidden="true">洗去塵囂，</span>
          <span class="hero__line hero__in" style="--d: 0.9s" aria-hidden="true">
            讓愛車<span class="swap"><span
              v-for="(word, i) in HEADLINE_WORDS"
              :key="word"
              class="swap__word"
              :class="{ 'is-on': i === wordIndex, 'is-past': i < wordIndex }"
            >{{ word }}</span></span>。
          </span>
        </h1>
        <p class="hero__sub hero__in" style="--d: 1.3s">
          線上預約洗車、打蠟、鍍膜與保養，選好時段直接開車過來，不用現場排隊等候。
        </p>
        <div class="hero__actions hero__in" style="--d: 1.6s">
          <router-link to="/services" class="btn btn--lime">瀏覽服務項目</router-link>
          <router-link to="/register" class="btn btn--line">會員註冊</router-link>
        </div>
      </div>

      <a href="#services" class="hero__scroll" aria-label="往下捲動">
        <span>SCROLL</span>
        <i />
      </a>
    </section>

    <!-- ===== 數字亮點 ===== -->
    <section class="stats">
      <div class="stat reveal">
        <span class="stat__value">{{ stats.count }}</span>
        <span class="stat__label">種服務項目</span>
      </div>
      <div class="stat reveal" style="transition-delay: 100ms">
        <span class="stat__value">{{ stats.fastest }}</span>
        <span class="stat__label">最快完工時長</span>
      </div>
      <div class="stat reveal" style="transition-delay: 200ms">
        <span class="stat__value">線上付款</span>
        <span class="stat__label">免現場等候結帳</span>
      </div>
      <div class="stat reveal" style="transition-delay: 300ms">
        <span class="stat__value">會員優惠券</span>
        <span class="stat__label">老客戶回訪更划算</span>
      </div>
    </section>

    <!-- ===== 天氣（Open-Meteo） ===== -->
    <WeatherStrip />

    <!-- ===== 熱門服務 ===== -->
    <section id="services" class="section">
      <div class="section__head reveal">
        <span class="eyebrow">SERVICE</span>
        <h2>服務項目</h2>
        <p>不管是日常洗去灰塵，還是想讓車漆重回新車亮度，都能找到適合的項目。</p>
      </div>

      <ServiceAccordion class="section__accordion" />

      <div v-if="loadingServices || featured.length" class="svc-grid">
        <template v-if="loadingServices">
          <div v-for="n in 3" :key="n" class="svc svc--skeleton" />
        </template>
        <!-- 淡入的 is-visible 是用 classList 加的，要掛在不會重畫 class 的外層，翻面時才不會被洗掉 -->
        <div
          v-for="(item, i) in featured"
          :key="item.id"
          class="reveal"
          :style="{ transitionDelay: (i % 3) * 120 + 'ms' }"
        >
          <ServiceFlipCard :item="item" class="svc-grid__card" />
        </div>
      </div>

      <p v-if="!loadingServices && !featured.length" class="svc-empty">
        服務項目整理中，暫時沒有可顯示的內容。可以按下方按鈕查看全部服務。
      </p>

      <div class="section__more reveal">
        <MagneticLink to="/services">查看全部服務</MagneticLink>
      </div>
    </section>

    <!-- ===== 預約流程 ===== -->
    <section id="about" class="section section--tint">
      <div class="section__head reveal">
        <span class="eyebrow">PROCESS</span>
        <h2>預約流程</h2>
        <p>把傳統洗車場常見的現場排隊、打電話問時段，整個搬到線上。</p>
      </div>

      <ol ref="stepsEl" class="steps">
        <li
          v-for="(s, i) in steps"
          :key="s.title"
          class="step"
          :class="stepDelays && (stepDelays[i] === undefined ? 'step--wait' : 'step--play')"
          :style="{ '--delay': `${stepDelays?.[i] ?? 0}ms` }"
        >
          <div class="step__num">{{ i + 1 }}</div>
          <h3>{{ s.title }}</h3>
          <p>{{ s.text }}</p>
        </li>
      </ol>
    </section>

    <!-- ===== 為什麼選擇我們 ===== -->
    <section class="section">
      <div class="section__head reveal">
        <span class="eyebrow">WHY US</span>
        <h2>為什麼選擇洗享快</h2>
      </div>

      <div class="why-grid">
        <div v-for="(w, i) in reasons" :key="w.title" class="why reveal" :style="{ transitionDelay: i * 100 + 'ms' }">
          <div class="why__icon">
            <svg viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path v-for="p in w.paths" :key="p" :d="p" />
            </svg>
          </div>
          <h3>{{ w.title }}</h3>
          <p>{{ w.text }}</p>
        </div>
      </div>
    </section>

    <!-- ===== CTA ===== -->
    <section class="cta reveal">
      <div class="cta__photo" :style="{ backgroundImage: `url(${ctaImg})` }" aria-hidden="true" />
      <div class="cta__body">
        <span class="eyebrow eyebrow--light">RESERVE</span>
        <h2>今天就讓愛車煥然一新</h2>
        <p>註冊會員、新增愛車，三分鐘完成第一筆預約。</p>
        <div class="cta__actions">
          <router-link to="/services" class="btn btn--lime">立即預約</router-link>
          <router-link v-if="!authStore.isLoggedIn" to="/register" class="btn btn--line">免費註冊</router-link>
        </div>
      </div>
    </section>

    <footer class="footer">
      <div class="footer__brand">
        <strong>洗享快</strong>
        <span>洗車場預約管理系統</span>
      </div>
      <nav class="footer__links">
        <router-link to="/services">服務項目</router-link>
        <router-link to="/reservations">我的預約</router-link>
        <router-link to="/coupons">優惠券</router-link>
      </nav>
      <span class="footer__copy">© {{ year }} 洗享快</span>
      <div class="footer__credit">
        <p>圖片來源（美容）：Copyright © 2010-2026 Magnific AI, S.L.U. 版權所有.</p>
        <p>
          圖片來源（保養）：
          <a href="https://www.car1.hk/news/renault-nissan-engines-to-power-future-mercedes-smart-m/" target="_blank" rel="noopener noreferrer">car1.hk</a>
        </p>
      </div>
    </footer>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import heroImg from '@/assets/images/hero-car-front.jpg'
import ctaImg from '@/assets/images/cta-foam-car.jpg'
import MagneticLink from '@/components/home/MagneticLink.vue'
import ServiceFlipCard from '@/components/home/ServiceFlipCard.vue'
import { HEADLINE_WORDS, headlineIndex } from '@/utils/headline'
import { watchSteps } from '@/utils/entrance'
import ServiceAccordion from '@/components/ServiceAccordion.vue'
import WeatherStrip from '@/components/WeatherStrip.vue'
import { listServices } from '@/api/service'
import { useAuthStore } from '@/store/auth'

const year = new Date().getFullYear()
const authStore = useAuthStore()

const services = ref([])
const loadingServices = ref(true)
const photoEl = ref(null)

// Hero 的循環動畫：捲出畫面或分頁隱藏時暫停
const heroEl = ref(null)
const heroOnScreen = ref(true)
const tabHidden = ref(false)
const heroPaused = computed(() => !heroOnScreen.value || tabHidden.value)
const onVisibility = () => { tabHidden.value = document.hidden }
let heroObserver = null

const featured = computed(() => services.value.slice(0, 6))

// 數字從實際的服務資料算出來，後台新增或下架項目後首頁會跟著變
const stats = computed(() => {
  if (!services.value.length) return { count: '多種', fastest: '30 分鐘起' }
  const fastest = Math.min(...services.value.map((s) => s.durationMinutes))
  return { count: services.value.length, fastest: `${fastest} 分鐘起` }
})

const steps = [
  { title: '選擇服務', text: '瀏覽洗車、美容、保養項目，挑出愛車需要的那一項。' },
  { title: '挑時段與車位', text: '即時看到每個時段的空位，選好日期、時段與車位區。' },
  { title: '線上付款', text: '信用卡或轉帳線上結清，也可以到店現金付款。' },
  { title: '開車來、評價去', text: '準時到場直接交車，完成後留下評價，幫其他車主參考。' }
]

const reasons = [
  {
    title: '準時不用等',
    text: '預約制管理車位與人力，到場即可開始，不必現場排隊。',
    paths: ['M24 6 a18 18 0 1 0 0.01 0 Z', 'M24 14 v11 l7 4']
  },
  {
    title: '價格透明',
    text: '項目、時間、金額事先看得清楚，不會到場才加價。',
    paths: ['M9 14 h30 v22 h-30 z', 'M9 22 h30', 'M16 30 h6']
  },
  {
    title: '優惠回饋',
    text: '會員專屬優惠券，老客戶回訪更划算。',
    paths: ['M6 17 h36 v6 a4 4 0 0 0 0 8 v6 h-36 v-6 a4 4 0 0 0 0 -8 z', 'M18 17 v22']
  },
  {
    title: '真實評價',
    text: '完成服務後才能評價，讓下一位車主做更好的選擇。',
    paths: ['M24 6 l5.5 11.5 12.5 1.8 -9 8.8 2.1 12.4 -11.1 -5.9 -11.1 5.9 2.1 -12.4 -9 -8.8 12.5 -1.8 z']
  }
]

// 捲動到畫面時才淡入；使用者偏好減少動態時直接顯示
let observer = null
function setupReveal() {
  const targets = document.querySelectorAll('.home .reveal:not(.is-visible)')
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  if (reduce || !('IntersectionObserver' in window)) {
    targets.forEach((el) => el.classList.add('is-visible'))
    return
  }
  observer = observer || new IntersectionObserver(
    (entries) => {
      entries.forEach((e) => {
        if (e.isIntersecting) {
          e.target.classList.add('is-visible')
          observer.unobserve(e.target)
        }
      })
    },
    { threshold: 0.15 }
  )
  targets.forEach((el) => observer.observe(el))
}

// 預約流程的四步驟：捲進畫面才依序進場。null＝不做動畫；空物件＝全部等待中；有值的那步開始播
const stepsEl = ref(null)
const stepDelays = ref(null)
let stopStepsEntrance = null

// Hero 背景視差：捲動時照片比頁面慢一點往上移；標題的詞也跟著捲動位置換
const wordIndex = ref(0)
let ticking = false
function onScroll() {
  if (ticking) return
  ticking = true
  requestAnimationFrame(() => {
    const y = window.scrollY
    wordIndex.value = headlineIndex(y)
    if (photoEl.value && y < 900) photoEl.value.style.setProperty('--py', `${y * 0.25}px`)
    ticking = false
  })
}

onMounted(async () => {
  setupReveal()
  stopStepsEntrance = watchSteps([...stepsEl.value.children], {
    arm: () => { stepDelays.value = {} },
    play: (i, delay) => { stepDelays.value[i] = delay }
  })
  onVisibility()
  document.addEventListener('visibilitychange', onVisibility)
  if ('IntersectionObserver' in window) {
    heroObserver = new IntersectionObserver(([entry]) => { heroOnScreen.value = entry.isIntersecting })
    heroObserver.observe(heroEl.value)
  }
  if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    window.addEventListener('scroll', onScroll, { passive: true })
    onScroll() // 重新整理後停在中段時，詞與照片位置要對得上
  }
  try {
    services.value = await listServices()
  } catch {
    services.value = []
  } finally {
    loadingServices.value = false
  }
  // 服務卡片是資料回來後才出現，要再掛一次
  await nextTick()
  setupReveal()
})

onBeforeUnmount(() => {
  observer?.disconnect()
  stopStepsEntrance?.()
  heroObserver?.disconnect()
  document.removeEventListener('visibilitychange', onVisibility)
  window.removeEventListener('scroll', onScroll)
})
</script>

<style scoped>
/* 首頁專用配色：深青綠＋萊姆綠＋淺灰（參考承園景觀官網） */
.home {
  --g-deep: #10454f;
  --g-head: var(--g-deep);
  --g-mid: #9fb5b9;
  --g-pale: #cfdadc;
  --g-pale-text: #cfdadc;
  --g-num: #7c8f93;
  --g-lime: #9ac504;
  --g-lime-soft: #e1eeb4;
  --g-bg: #f4f4f4;
  --g-text: #333;
  --g-sub: #666;
  --serif: 'Noto Serif TC', serif;

  background: var(--surface);
  color: var(--g-text);
  overflow-x: hidden;
}

/* 深色模式：深青綠區塊（hero、數字、CTA）本來就是深底，只換淺底區塊與其上的字 */
html.dark .home {
  --g-head: #b9e2e9;
  --g-mid: #9fb5b9;
  --g-pale: #2f4858;
  --g-pale-text: #cfdadc;
  --g-num: #6b8799;
  --g-bg: #15222d;
  --g-text: #dbe6ea;
  --g-sub: #a9bac3;
  --g-lime-text: #b5db2e;
}

/* ---------- 按鈕 ---------- */
.btn {
  display: inline-block;
  padding: 13px 34px;
  font-size: 15px;
  letter-spacing: 0.2em;
  text-decoration: none;
  border: 1px solid transparent;
  transition: 0.3s all ease-in;
}
.btn--lime {
  background: var(--g-lime);
  color: #14202b;
}
.hero .btn--lime {
  animation: btn-pulse 2.4s ease-out 3s infinite;
}
@keyframes btn-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(154, 197, 4, 0.55);
  }
  70%,
  100% {
    box-shadow: 0 0 0 16px rgba(154, 197, 4, 0);
  }
}
.btn--lime:hover {
  background: #fff;
  color: var(--g-deep);
  transform: translateX(5px);
}
.btn--line {
  color: #fff;
  border-color: rgba(255, 255, 255, 0.7);
}
.btn--line:hover {
  background: #fff;
  color: var(--g-deep);
  transform: translateX(5px);
}
/* ---------- Hero ---------- */
.hero {
  position: relative;
  display: flex;
  align-items: center;
  min-height: 100vh;
  min-height: 100svh;
  padding: 120px 8vw 100px;
  color: #fff;
  overflow: hidden;
  background: var(--g-deep);
}
.hero__photo {
  --py: 0px;
  position: absolute;
  inset: -40px 0;
  background-size: cover;
  background-position: 70% 40%;
  background-repeat: no-repeat;
  transform: translateY(var(--py));
  /* 照片緩慢放大縮小並微微飄移，來回不停 */
  animation: slow-zoom 16s ease-in-out infinite alternate;
}
@keyframes slow-zoom {
  from {
    scale: 1;
    translate: 0 0;
  }
  to {
    scale: 1.14;
    translate: -2% -1.5%;
  }
}
.hero__shade {
  position: absolute;
  inset: 0;
  background:
    linear-gradient(90deg, rgba(16, 69, 79, 0.88) 0%, rgba(16, 69, 79, 0.62) 45%, rgba(16, 69, 79, 0.2) 100%),
    linear-gradient(0deg, rgba(10, 40, 46, 0.55) 0%, transparent 40%);
}
/* 導覽列浮在主圖上（白字、沒有底色），最上面要夠暗 */
.hero__shade::before {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(180deg, rgba(8, 26, 32, 0.78) 0, rgba(8, 26, 32, 0.66) 80px, transparent 220px);
}
/* 深色模式整張再暗一點 */
html.dark .hero__shade::after {
  content: '';
  position: absolute;
  inset: 0;
  background: rgba(5, 13, 18, 0.45);
}

.hero__text {
  position: relative;
  z-index: 1;
  max-width: 620px;
}
.hero__en {
  display: block;
  font-size: 14px;
  letter-spacing: 0.5em;
  color: var(--g-lime-soft);
  margin-bottom: 26px;
}
.hero__headline {
  margin: 0 0 28px;
  font-family: var(--serif);
  font-size: 46px;
  font-weight: 700;
  line-height: 1.6;
  letter-spacing: 0.22em;
  color: #fff;
}
.hero__line {
  display: block;
}
.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
/* 三個詞疊在同一格，寬高固定，換字時版面不動 */
.swap {
  display: inline-grid;
  vertical-align: bottom;
  overflow: hidden;
}
/* 換上來的詞有一道亮光反覆掃過 */
.swap__word {
  grid-area: 1 / 1;
  background: linear-gradient(100deg, #fff 0%, #fff 35%, var(--g-lime-soft) 50%, #fff 65%, #fff 100%);
  background-size: 250% 100%;
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  opacity: 0;
  transform: translateY(100%);
  transition: opacity 0.35s ease, transform 0.45s cubic-bezier(0.2, 0.8, 0.2, 1);
  animation: text-sweep 5s ease-in-out 2.4s infinite;
}
.swap__word.is-past {
  transform: translateY(-100%);
}
.swap__word.is-on {
  opacity: 1;
  transform: none;
}
@keyframes text-sweep {
  0% {
    background-position: 100% 0;
  }
  60%,
  100% {
    background-position: -100% 0;
  }
}
.hero__sub {
  max-width: 34em;
  margin: 0 0 40px;
  font-size: 16px;
  line-height: 2;
  letter-spacing: 0.08em;
  color: rgba(255, 255, 255, 0.88);
}
.hero__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
}

/* 進場：依序淡入並由上往下滑入（類似官網 fadeIn + pic_move） */
.hero__in {
  opacity: 0;
  animation: hero-in 1.2s ease forwards;
  animation-delay: var(--d, 0s);
}
@keyframes hero-in {
  from {
    opacity: 0;
    transform: translateY(-24px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

.hero__scroll {
  position: absolute;
  left: 8vw;
  bottom: 28px;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12px;
  letter-spacing: 0.4em;
  color: #fff;
  text-decoration: none;
}
.hero__scroll i {
  position: relative;
  display: block;
  width: 1px;
  height: 56px;
  background: rgba(255, 255, 255, 0.35);
  overflow: hidden;
}
.hero__scroll i::after {
  content: '';
  position: absolute;
  inset: 0;
  background: var(--g-lime);
  animation: scroll-line 2s ease-in-out infinite;
}
@keyframes scroll-line {
  0% {
    transform: translateY(-100%);
  }
  60%,
  100% {
    transform: translateY(100%);
  }
}

/* ---------- Stats ---------- */
.stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  background: var(--g-deep);
  color: #fff;
}
.stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 40px 16px;
  text-align: center;
  border-right: 1px solid rgba(255, 255, 255, 0.12);
}
.stat:last-child {
  border-right: 0;
}
.stat__value {
  font-family: var(--serif);
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 0.12em;
  color: var(--g-lime-soft);
}
.stat__label {
  font-size: 13px;
  letter-spacing: 0.2em;
  color: var(--g-mid);
}

/* ---------- 區塊共用 ---------- */
.section {
  padding: 110px 8vw;
}
.section--tint {
  background: var(--g-bg);
}
.section__head {
  position: relative;
  max-width: 640px;
  margin-bottom: 56px;
  padding-bottom: 28px;
}
.section__head::after {
  content: '';
  position: absolute;
  left: 0;
  bottom: 0;
  width: 56px;
  height: 3px;
  background: var(--g-lime);
}
.eyebrow {
  display: block;
  font-family: var(--serif);
  font-size: 15px;
  font-weight: 500;
  letter-spacing: 0.5em;
  color: var(--g-lime-text, #557000);
  margin-bottom: 12px;
}
.eyebrow--light {
  color: var(--g-lime-soft);
}
.section__head h2 {
  margin: 0 0 16px;
  font-size: 36px;
  letter-spacing: 0.32em;
  color: var(--g-head);
}
.section__head p {
  margin: 0;
  line-height: 2;
  letter-spacing: 0.06em;
  color: var(--g-sub);
}
.section__more {
  margin-top: 56px;
  text-align: center;
}

/* 手風琴左右貼齊畫面，抵銷區塊的內距 */
.section__accordion {
  margin: 0 -8vw 72px;
}

/* ---------- 服務卡 ---------- */
.svc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(300px, 100%), 1fr));
  gap: 28px;
}
.svc-grid__card {
  height: 100%;
}
.svc--skeleton {
  min-height: 280px;
  background: linear-gradient(100deg, var(--skeleton-a, #eef2f2) 30%, var(--skeleton-b, #f8fafa) 50%, var(--skeleton-a, #eef2f2) 70%);
  background-size: 200% 100%;
  animation: skeleton 1.4s linear infinite;
}
@keyframes skeleton {
  to {
    background-position: -200% 0;
  }
}
.svc-empty {
  margin: 0;
  padding: 32px 16px;
  text-align: center;
  line-height: 1.9;
  color: var(--g-sub);
  border: 1px dashed var(--g-pale);
  border-radius: var(--radius-md);
}

/* ---------- 流程 ---------- */
.steps {
  list-style: none;
  padding: 0;
  margin: 0;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 40px;
}
.step {
  position: relative;
  padding-top: 28px;
  border-top: 1px solid transparent; /* 細線改由 ::after 畫，才能由左往右長出來 */
}
.step::before,
.step::after {
  content: '';
  position: absolute;
  top: -1px;
  left: 0;
  transform-origin: left;
}
.step::before {
  z-index: 1;
  width: 56px;
  height: 3px;
  background: var(--g-lime);
}
.step::after {
  right: 0;
  height: 1px;
  background: var(--g-mid);
}
/* 進場：內容由左滑入淡入，上方的線同時畫出；延遲由 utils/entrance.js 給 */
.step--wait > * {
  opacity: 0;
}
.step--wait::before,
.step--wait::after {
  transform: scaleX(0);
}
.step--play > * {
  animation: step-in 0.8s ease-out var(--delay) both;
}
.step--play::before,
.step--play::after {
  animation: step-line 0.8s ease-out var(--delay) both;
}
@keyframes step-in {
  from {
    opacity: 0;
    transform: translateX(-32px);
  }
}
@keyframes step-line {
  from {
    transform: scaleX(0);
  }
}
.step__num {
  margin-bottom: 14px;
  font-family: var(--serif);
  font-size: 44px;
  line-height: 1;
  color: var(--g-num);
}
.step h3 {
  margin: 0 0 10px;
  font-size: 18px;
  letter-spacing: 0.2em;
  color: var(--g-head);
}
.step p {
  margin: 0;
  font-size: 14px;
  line-height: 1.9;
  letter-spacing: 0.04em;
  color: var(--g-sub);
}

/* ---------- 為什麼選擇 ---------- */
.why-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 0;
  border: 1px solid var(--g-pale);
}
.why {
  padding: 44px 28px;
  border-right: 1px solid var(--g-pale);
  transition: 0.4s all ease;
}
.why:last-child {
  border-right: 0;
}
.why:hover {
  background: var(--g-deep);
}
.why__icon {
  width: 44px;
  height: 44px;
  margin-bottom: 20px;
  color: var(--g-lime);
}
.why__icon svg {
  width: 100%;
  height: 100%;
}
.why h3 {
  margin: 0 0 12px;
  font-size: 18px;
  letter-spacing: 0.2em;
  color: var(--g-head);
  transition: color 0.4s ease;
}
.why p {
  margin: 0;
  font-size: 14px;
  line-height: 1.9;
  color: var(--g-sub);
  transition: color 0.4s ease;
}
.why:hover h3 {
  color: #fff;
}
.why:hover p {
  color: var(--g-pale-text);
}

/* ---------- CTA ---------- */
.cta {
  position: relative;
  display: flex;
  align-items: center;
  min-height: 380px;
  padding: 80px 8vw;
  color: #fff;
  background: var(--g-deep);
  overflow: hidden;
}
.cta__photo {
  position: absolute;
  top: 0;
  right: 0;
  bottom: 0;
  width: 55%;
  background-size: cover;
  background-position: 60% 50%;
  background-repeat: no-repeat;
  -webkit-mask-image: linear-gradient(90deg, transparent 0%, #000 55%);
  mask-image: linear-gradient(90deg, transparent 0%, #000 55%);
  transition: transform 1.2s ease;
}
.cta:hover .cta__photo {
  transform: scale(1.04);
}
.cta__body {
  position: relative;
  z-index: 1;
  max-width: 480px;
}
.cta h2 {
  margin: 0 0 14px;
  font-size: 34px;
  letter-spacing: 0.25em;
  color: #fff;
}
.cta p {
  margin: 0 0 32px;
  letter-spacing: 0.08em;
  color: var(--g-pale-text);
}
.cta__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
}

/* ---------- Footer ---------- */
.footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 32px 8vw;
  background: #0a2f36;
  color: var(--g-mid);
  font-size: 13px;
  letter-spacing: 0.1em;
}
.footer__brand {
  display: flex;
  align-items: baseline;
  gap: 12px;
}
.footer__brand strong {
  font-family: var(--serif);
  font-size: 18px;
  letter-spacing: 0.25em;
  color: #fff;
}
.footer__links {
  display: flex;
  gap: 28px;
}
.footer__links a {
  color: var(--g-mid);
  text-decoration: none;
  transition: color 0.3s ease-in;
}
.footer__links a:hover {
  color: var(--g-lime);
}
.footer__credit {
  flex-basis: 100%;
  margin: 0;
  padding-top: 16px;
  border-top: 1px solid rgba(159, 181, 185, 0.2);
  font-size: 12px;
  letter-spacing: 0.04em;
  opacity: 0.85;
}
.footer__credit p {
  margin: 0;
}
.footer__credit p + p {
  margin-top: 4px;
}
.footer__credit a {
  color: inherit;
  text-decoration: underline;
}
.footer__credit a:hover {
  color: var(--g-lime);
}

/* ---------- 捲動淡入 ---------- */
.reveal {
  opacity: 0;
  transform: translateY(32px);
  transition: opacity 0.9s ease, transform 0.9s ease;
}
.reveal.is-visible {
  opacity: 1;
  transform: none;
}
@media (max-width: 1000px) {
  .steps,
  .why-grid,
  .stats {
    grid-template-columns: repeat(2, 1fr);
  }
  .why:nth-child(2) {
    border-right: 0;
  }
  .why:nth-child(-n + 2) {
    border-bottom: 1px solid var(--g-pale);
  }
  .stat:nth-child(2) {
    border-right: 0;
  }
  .stat:nth-child(-n + 2) {
    border-bottom: 1px solid rgba(255, 255, 255, 0.12);
  }
}

@media (max-width: 860px) {
  .hero {
    padding: 110px 24px 100px;
  }
  .hero__shade {
    background: linear-gradient(180deg, rgba(16, 69, 79, 0.7) 0%, rgba(16, 69, 79, 0.9) 100%);
  }
  .hero__headline {
    font-size: 30px;
    letter-spacing: 0.14em;
  }
  .hero__scroll {
    left: 24px;
  }
  .section {
    padding: 72px 24px;
  }
  .section__accordion {
    margin: 0 -24px 48px;
  }
  .section__head h2,
  .cta h2 {
    font-size: 27px;
    letter-spacing: 0.2em;
  }
  .cta {
    padding: 220px 24px 56px;
    align-items: flex-end;
  }
  .cta__photo {
    right: 0;
    left: 0;
    bottom: auto;
    width: auto;
    height: 220px;
    -webkit-mask-image: linear-gradient(180deg, #000 40%, transparent 100%);
    mask-image: linear-gradient(180deg, #000 40%, transparent 100%);
  }
  .footer {
    padding: 28px 24px;
  }
}

@media (max-width: 560px) {
  .steps,
  .why-grid {
    grid-template-columns: 1fr;
  }
  .why {
    border-right: 0;
    border-bottom: 1px solid var(--g-pale);
  }
  .why:last-child {
    border-bottom: 0;
  }
  .stat {
    padding: 28px 8px;
  }
  .stat__value {
    font-size: 20px;
  }
}

.hero--paused,
.hero--paused * ,
.hero--paused *::after {
  animation-play-state: paused !important;
}

@media (prefers-reduced-motion: reduce) {
  .hero__photo,
  .hero__scroll i::after,
  .hero .btn--lime,
  .svc--skeleton {
    animation: none;
  }
  .swap__word {
    animation: none;
    transition: none;
    color: #fff;
    background: none;
  }
  .hero__in {
    opacity: 1;
    animation: none;
  }
  .reveal {
    opacity: 1;
    transform: none;
    transition: none;
  }
  /* 開著頁面才改系統設定時，也直接顯示 */
  .steps .step > *,
  .steps .step::before,
  .steps .step::after {
    opacity: 1;
    transform: none;
    animation: none;
  }
}
</style>
