<template>
  <!-- 電腦版會員選單：三個按鈕共用一塊面板，面板滑到哪一組就變成那一組的大小 -->
  <nav ref="root" class="mm" aria-label="會員選單" @pointerenter="cancelClose" @pointerleave="onLeave" @focusout="onFocusOut" @keydown.esc="closeAndFocus">
    <div class="mm__bar">
      <!-- 外層不能定位：面板要以整個選單為基準。每組的連結緊接在按鈕後面，Tab 順序才對 -->
      <div v-for="(group, i) in groups" :key="group.title">
        <button
            :ref="(el) => (buttons[i] = el)"
            type="button"
            class="mm__tab"
            :class="{ 'mm__tab--on': openIndex === i, 'mm__tab--current': openIndex < 0 && isCurrent(group) }"
            :aria-expanded="openIndex === i"
            :aria-controls="`mm-panel-${i}`"
            @pointerenter="onHover($event, i)"
            @click="onClick($event, i)"
            @keydown.down.prevent="openAndFocus(i)"
        >
          {{ group.title }}
        </button>
        <ul :id="`mm-panel-${i}`" :ref="(el) => (panels[i] = el)" class="mm__panel" :class="{ 'mm__panel--on': openIndex === i }"
            :style="{ left: `${box.left}px` }">
          <li v-for="item in group.items" :key="item.to">
            <router-link :to="item.to" @click="close">
              <span class="mm__name">
                {{ item.label }}<template v-if="item.count">（<span class="mm__count">{{ item.count }}</span>）</template>
              </span>
              <small>{{ item.note }}</small>
            </router-link>
          </li>
        </ul>
      </div>
    </div>
    <div class="mm__box" :class="{ 'mm__box--on': openIndex >= 0, 'mm__box--moving': moving }" aria-hidden="true"
         :style="{ width: `${box.width}px`, height: `${box.height}px`, transform: `translateX(${box.left}px)` }" />
  </nav>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'

const props = defineProps({ couponCount: { type: Number, default: 0 } })
const route = useRoute()

const groups = computed(() => [
  {
    title: '服務',
    items: [
      { to: '/services', label: '服務項目', note: '看價格與服務時間' },
      { to: '/customer-reviews', label: '顧客評價', note: '看其他車主的心得' },
      { to: '/#about', label: '關於我們', note: '認識洗享快' }
    ]
  },
  {
    title: '預約',
    items: [
      { to: '/reservations/create', label: '建立預約', note: '選服務、日期與時段' },
      { to: '/reservations', label: '我的預約', note: '查看、付款或取消' }
    ]
  },
  {
    title: '會員',
    items: [
      { to: '/vehicles', label: '我的車輛', note: '新增與管理車牌' },
      { to: '/coupons', label: '優惠券', note: '查看與使用優惠券', count: props.couponCount },
      { to: '/reviews', label: '我的評價', note: '看自己給過的評價' },
      { to: '/profile', label: '個人資料', note: '聯絡資料與密碼' }
    ]
  }
])

const isCurrent = (group) => group.items.some((item) => item.to === route.path)

const root = ref(null)
const buttons = []
const panels = []
const openIndex = ref(-1)
const moving = ref(false) // 第一次打開直接出現，切換時才滑動
const box = reactive({ left: 0, width: 0, height: 0 })
let closeTimer = null

function open(i) {
  cancelClose()
  const panel = panels[i]
  const button = buttons[i]
  if (!panel || !button) return
  moving.value = openIndex.value >= 0
  const origin = root.value.getBoundingClientRect().left
  // 靠按鈕左緣對齊，但不能超出畫面
  const maxLeft = document.documentElement.clientWidth - 12 - panel.offsetWidth - origin
  box.left = Math.max(12 - origin, Math.min(button.offsetLeft, maxLeft))
  box.width = panel.offsetWidth
  box.height = panel.offsetHeight
  openIndex.value = i
}

function cancelClose() {
  clearTimeout(closeTimer)
}
function close() {
  cancelClose()
  openIndex.value = -1
}
function closeAndFocus() {
  const i = openIndex.value
  if (i < 0) return
  close()
  buttons[i]?.focus()
}
function openAndFocus(i) {
  open(i)
  // 面板剛從 visibility: hidden 變可見，下一個影格才能聚焦
  requestAnimationFrame(() => panels[i]?.querySelector('a')?.focus())
}

function onHover(event, i) {
  if (event.pointerType === 'mouse') open(i)
}
function onClick(event, i) {
  // 滑鼠移過去時已經打開，點下去不要又關掉；觸控與鍵盤（detail 為 0）按一下開、再按一下關
  const byMouse = event.pointerType === 'mouse' && event.detail > 0
  if (openIndex.value === i && !byMouse) close()
  else open(i)
}
// 滑出去稍等一下再關，斜著移到面板時不會中途消失
function onLeave(event) {
  if (event.pointerType !== 'mouse') return
  cancelClose()
  closeTimer = setTimeout(close, 200)
}
function onFocusOut(event) {
  if (event.relatedTarget && !root.value.contains(event.relatedTarget)) close()
}
function onOutside(event) {
  if (openIndex.value >= 0 && !root.value.contains(event.target)) close()
}

watch(() => route.fullPath, close)
onMounted(() => document.addEventListener('pointerdown', onOutside))
onBeforeUnmount(() => {
  cancelClose()
  document.removeEventListener('pointerdown', onOutside)
})
</script>

<style scoped>
.mm {
  position: relative;
}
.mm__bar {
  display: flex;
  gap: 2px;
  padding: 4px;
  border-radius: var(--radius-md);
  background: var(--menu-bar-bg);
}
.mm__tab {
  min-height: 40px;
  padding: 0 26px;
  border: 0;
  border-radius: 8px;
  background: none;
  color: var(--menu-bar-text);
  font: inherit;
  font-size: 15px;
  font-weight: 700;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 0.2s;
}
.mm__tab--on,
.mm__tab--current {
  background: var(--menu-bar-on-bg);
  color: var(--menu-bar-on-text);
}
.mm__tab:focus-visible {
  outline: 2px solid var(--menu-bar-focus);
  outline-offset: var(--menu-bar-focus-offset);
}
/* 補住按鈕列和面板之間的空隙，滑鼠移下去不會算離開 */
.mm::after {
  content: '';
  position: absolute;
  top: 100%;
  left: 0;
  right: 0;
  height: 10px;
}

.mm__box {
  position: absolute;
  left: 0;
  top: calc(100% + 10px);
  z-index: 1;
  border-radius: 12px;
  background: var(--surface);
  box-shadow: var(--shadow-pop);
  opacity: 0;
  visibility: hidden;
  transition: opacity 0.2s, visibility 0.2s;
}
.mm__box--on {
  opacity: 1;
  visibility: visible;
}
.mm__box--moving {
  transition: transform 0.35s cubic-bezier(0.2, 0.8, 0.2, 1), width 0.35s, height 0.35s, opacity 0.2s, visibility 0.2s;
}

.mm__panel {
  position: absolute;
  top: calc(100% + 10px);
  z-index: 2;
  width: max-content;
  margin: 0;
  padding: 12px;
  list-style: none;
  opacity: 0;
  visibility: hidden;
  transition: opacity 0.25s, visibility 0.25s;
}
.mm__panel--on {
  opacity: 1;
  visibility: visible;
}
.mm__panel a {
  display: block;
  min-width: 190px;
  padding: 8px 12px;
  border-radius: var(--radius-sm);
  color: var(--ink);
  text-decoration: none;
  white-space: nowrap;
}
.mm__panel a:hover,
.mm__panel a.router-link-exact-active {
  background: var(--el-color-primary-light-9);
}
.mm__panel a:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: -2px;
}
.mm__name {
  display: block;
  font-size: 15px;
  font-weight: 600;
}
.mm__panel small {
  display: block;
  color: var(--el-color-info);
  font-size: 13px;
}
.mm__count {
  color: var(--el-color-danger);
}

@media (prefers-reduced-motion: reduce) {
  .mm__tab,
  .mm__box,
  .mm__box--moving,
  .mm__panel {
    transition: none;
  }
}
</style>
