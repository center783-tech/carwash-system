<template>
  <section
    v-if="days.length"
    ref="rootEl"
    class="weather"
    :class="[sky && `weather--${sky}`, { 'weather--night': night }]"
  >
    <WeatherScene v-if="sky" :sky="sky" :night="night" :paused="paused" />
    <div class="weather__now">
      <span class="weather__icon" aria-hidden="true">{{ days[0].icon }}</span>
      <div>
        <div class="weather__place">{{ location.name }} · 現在</div>
        <div class="weather__temp">{{ currentTemp }}°C <small>{{ days[0].text }}</small></div>
      </div>
    </div>

    <p class="weather__tip" :class="`weather__tip--${tip.level}`">{{ tip.text }}</p>

    <ul class="weather__days">
      <li v-for="(d, i) in days" :key="d.date">
        <span class="weather__day">{{ i === 0 ? '今天' : d.label }}</span>
        <span class="weather__icon-sm" aria-hidden="true">{{ d.icon }}</span>
        <span class="weather__range">{{ d.min }}–{{ d.max }}°</span>
        <span class="weather__rain">☂ {{ d.rain }}%</span>
      </li>
    </ul>
  </section>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { getWeatherSetting } from '@/api/settings'
import WeatherScene from '@/components/home/WeatherScene.vue'
import { describeWeather, weatherSky, isDaytime, taipeiNow } from '@/utils/weather'

// 洗車場所在縣市：由後台「管理總覽」設定；讀不到設定時退回台北市
const DEFAULT_LOCATION = { name: '台北市', latitude: 25.033, longitude: 121.565 }
const location = ref(DEFAULT_LOCATION)

const WEEKDAY = ['日', '一', '二', '三', '四', '五', '六']

const currentTemp = ref(null)
const days = ref([])
const sky = ref(null)
const night = ref(false)

// 捲出畫面或分頁切走時暫停背景動畫
const rootEl = ref(null)
const onScreen = ref(true)
const tabHidden = ref(false)
const paused = computed(() => !onScreen.value || tabHidden.value)
const onVisibility = () => { tabHidden.value = document.hidden }
let observer = null
watch(rootEl, (el) => {
  observer?.disconnect()
  if (!el || !('IntersectionObserver' in window)) return
  observer = new IntersectionObserver(([entry]) => { onScreen.value = entry.isIntersecting })
  observer.observe(el)
})
onMounted(() => {
  onVisibility()
  document.addEventListener('visibilitychange', onVisibility)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  document.removeEventListener('visibilitychange', onVisibility)
})

const tip = computed(() => {
  const rain = days.value[0]?.rain ?? 0
  if (rain >= 60) return { level: 'bad', text: '今天降雨機率偏高，不適合外部洗車，很適合來做內部清潔、引擎清潔或保養類服務！' }
  if (rain >= 30) return { level: 'mid', text: '今天可能有雨，外部洗車、打蠟或鍍膜建議挑晴天，也可以考慮內部清潔、引擎清潔或保養類服務。' }
  return { level: 'good', text: '今天降雨機率低，很適合洗車！' }
})

onMounted(async () => {
  try {
    try {
      const s = await getWeatherSetting()
      location.value = { name: s.name, latitude: s.latitude, longitude: s.longitude }
    } catch {
      // 取不到設定就用預設縣市，天氣照常顯示
    }
    const params = new URLSearchParams({
      latitude: location.value.latitude,
      longitude: location.value.longitude,
      current: 'temperature_2m,weather_code,is_day',
      daily: 'weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset',
      timezone: 'Asia/Taipei',
      forecast_days: 4
    })
    const res = await fetch(`https://api.open-meteo.com/v1/forecast?${params}`)
    if (!res.ok) throw new Error(String(res.status))
    const data = await res.json()

    currentTemp.value = Math.round(data.current.temperature_2m)
    night.value = !isDaytime(data.current.is_day, data.current.time || taipeiNow(), data.daily.sunrise?.[0], data.daily.sunset?.[0])
    sky.value = weatherSky(data.current.weather_code)
    days.value = data.daily.time.map((date, i) => ({
      date,
      label: `週${WEEKDAY[new Date(`${date}T00:00:00`).getDay()]}`,
      ...(i === 0
        ? describeWeather(data.current.weather_code, !night.value)
        : describeWeather(data.daily.weather_code[i])),
      min: Math.round(data.daily.temperature_2m_min[i]),
      max: Math.round(data.daily.temperature_2m_max[i]),
      rain: data.daily.precipitation_probability_max[i] ?? 0
    }))
  } catch {
    // 天氣只是輔助資訊，取不到就整塊不顯示，不影響首頁
    days.value = []
  }
})
</script>

<style scoped>
/* 顏色都收在這些變數裡，之後做深色只要換值 */
.weather {
  --weather-bg: var(--surface, #fff);
  --weather-text: var(--ink);
  --weather-strong: var(--rinse-deep);
  --weather-sub: #46545d;
  --weather-panel: rgba(255, 255, 255, 0.82);
  --weather-sun: rgba(255, 196, 64, 0.75);
  --weather-moon: #f3f1dc;
  --weather-cloud: rgba(255, 255, 255, 0.92);
  --weather-rain: rgba(61, 105, 122, 0.55);
  --weather-drop: rgba(72, 112, 128, 0.3);
  --weather-glint: rgba(255, 255, 255, 0.95);
  --weather-flash: #fff;

  position: relative;
  isolation: isolate;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 28px;
  flex-wrap: wrap;
  margin: 0 56px 8px;
  padding: 18px 24px;
  color: var(--weather-text);
  background: var(--weather-bg);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}
.weather--sunny {
  --weather-bg: linear-gradient(115deg, #fff3d1 0%, #fdf9ec 45%, #e6f3f4 100%);
}
.weather--cloudy {
  --weather-bg: linear-gradient(180deg, #c5d3d9 0%, #e3eaec 100%);
}
.weather--rain {
  --weather-bg: linear-gradient(180deg, #aebfc7 0%, #d5dfe2 100%);
}
.weather--thunder {
  --weather-bg: linear-gradient(180deg, #8e9fac 0%, #bcc8cf 100%);
}
.weather--night {
  --weather-bg: linear-gradient(160deg, #0a1030 0%, #1d2a5a 100%);
  --weather-text: #fff;
  --weather-strong: #9fe0ea;
  --weather-sub: #d0d8ea;
  --weather-panel: rgba(10, 16, 48, 0.72);
  --weather-cloud: rgba(120, 138, 190, 0.35);
  --weather-rain: rgba(200, 220, 255, 0.5);
  --weather-drop: rgba(150, 180, 230, 0.3);
  --weather-glint: rgba(235, 242, 255, 0.85);
  --weather-flash: #9fb0ff;
}
/* 深色模式：白天的景色整組調暗，仍分得出晴、雲、雨、雷 */
html.dark .weather {
  --weather-sub: #c3d0d8;
  --weather-panel: rgba(12, 22, 32, 0.76);
  --weather-sun: rgba(240, 178, 84, 0.45);
  --weather-cloud: rgba(150, 172, 188, 0.3);
  --weather-rain: rgba(170, 215, 230, 0.45);
  --weather-drop: rgba(160, 205, 222, 0.28);
  --weather-glint: rgba(225, 242, 248, 0.8);
  --weather-good-bg: #183826;
  --weather-good-text: #8ee3ae;
  --weather-good-line: #4f9e72;
  --weather-mid-bg: #3a2b14;
  --weather-mid-text: #f5c26b;
  --weather-mid-line: #a98236;
  --weather-bad-bg: #3b1d1d;
  --weather-bad-text: #ffaba3;
  --weather-bad-line: #b9635a;
}
html.dark .weather--sunny {
  --weather-bg: linear-gradient(115deg, #4a3a16 0%, #2a2c24 45%, #16303a 100%);
}
html.dark .weather--cloudy {
  --weather-bg: linear-gradient(180deg, #32424f 0%, #1e2c38 100%);
}
html.dark .weather--rain {
  --weather-bg: linear-gradient(180deg, #1f3a4a 0%, #152630 100%);
}
html.dark .weather--thunder {
  --weather-bg: linear-gradient(180deg, #2b2d4a 0%, #171a2b 100%);
}
html.dark .weather--night {
  --weather-bg: linear-gradient(160deg, #070b22 0%, #141d42 100%);
}
/* 文字浮在特效上面，各自墊一層半透明底，特效不影響閱讀 */
.weather__now,
.weather__tip,
.weather__days {
  position: relative;
  z-index: 1;
}
.weather__now,
.weather__days {
  padding: 8px 12px;
  background: var(--weather-panel);
  border-radius: var(--radius-md);
}
.weather__now {
  display: flex;
  align-items: center;
  gap: 12px;
}
.weather__icon {
  font-size: 40px;
  line-height: 1;
}
.weather__place {
  font-size: 12px;
  color: var(--weather-sub);
}
.weather__temp {
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 700;
  color: var(--weather-strong);
}
.weather__temp small {
  font-size: 14px;
  font-weight: 400;
  color: var(--weather-sub);
}
.weather__tip {
  flex: 1;
  min-width: 220px;
  margin: 0;
  padding: 10px 14px;
  font-size: 15px;
  font-weight: 600;
  border: 1.5px solid;
  border-radius: 10px;
}
.weather__tip--good {
  background: var(--weather-good-bg, #e8f5ee);
  border-color: var(--weather-good-line, #4f8f6c);
  color: var(--weather-good-text, #1e6b45);
}
.weather__tip--mid {
  background: var(--weather-mid-bg, #fdf3df);
  border-color: var(--weather-mid-line, #a97f36);
  color: var(--weather-mid-text, #8a5a12);
}
.weather__tip--bad {
  background: var(--weather-bad-bg, #fbe9e7);
  border-color: var(--weather-bad-line, #c0685c);
  color: var(--weather-bad-text, #a43a2c);
}
.weather__days {
  display: flex;
  gap: 18px;
  list-style: none;
  margin: 0;
}
.weather__days li {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  font-size: 12px;
  color: var(--weather-sub);
}
.weather__day {
  font-weight: 600;
  color: var(--weather-text);
}
.weather__icon-sm {
  font-size: 22px;
}
.weather__rain {
  color: var(--weather-strong);
}

@media (max-width: 860px) {
  .weather {
    margin: 0 24px 8px;
    gap: 16px;
    padding: 14px;
  }
  .weather__days {
    width: 100%;
    justify-content: space-between;
  }
}
</style>
