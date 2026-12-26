<template>
  <!-- 電腦版會員選單：三個按鈕共用一塊面板，面板滑到哪一組就變成那一組的大小 -->
  <nav ref="root" class="mm" :class="[`mm--${mode}`, { 'mm--open': openIndex >= 0 }]" aria-label="會員選單" @pointerenter="cancelClose" @pointerleave="onLeave" @focusout="onFocusOut" @keydown.esc="closeAndFocus">
    <div class="mm__bar">
      <!-- 外層不能定位：面板要以整個選單為基準。每組的連結緊接在按鈕後面，Tab 順序才對 -->
      <div v-for="(group, i) in groups" :key="group.title">
        <button
            :ref="(el) => (buttons[i] = el)"
            type="button"
            class="mm__tab nav-wash"
            :class="{ 'nav-wash--on': openIndex === i }"
            :aria-expanded="openIndex === i"
            :aria-controls="`mm-panel-${i}`"
            @pointerenter="onHover($event, i)"
            @click="onClick($event, i)"
            @keydown.down.prevent="openAndFocus(i)"
        >
          {{ group.title }}
        </button>
        <ul :id="`mm-panel-${i}`" :ref="(el) => (panels[i] = el)" class="mm__panel" :class="{ 'mm__panel--on': openIndex === i }"
            :style="{ left: `${lefts[i]}px` }">
          <li v-for="(item, n) in group.items" :key="item.to" :style="{ '--n': n }">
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
    <div class="mm__box" :class="{ 'mm__box--on': openIndex >= 0 }" aria-hidden="true"
         :style="{ width: `${box.width}px`, height: `${box.height}px`, transform: `translateX(${box.left}px)` }" />
  </nav>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { openMode, panelLeft } from '@/utils/memberMenu'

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

const root = ref(null)
const buttons = []
const panels = []
const openIndex = ref(-1)
const mode = ref('fresh')
let closedAt = -Infinity
const box = reactive({ left: 0, width: 0, height: 0 })
const lefts = reactive([0, 0, 0]) // 各面板自己的位置：換組時舊面板在原地淡掉，不會跟著底塊移動
let closeTimer = null

function open(i) {
  cancelClose()
  const panel = panels[i]
  const button = buttons[i]
  if (!panel || !button) return
  if (openIndex.value !== i) mode.value = openMode(openIndex.value, closedAt, performance.now())
  const origin = root.value.getBoundingClientRect().left
  // 左右各留 12px，不超出畫面
  box.left = panelLeft(i, groups.value.length, { left: button.offsetLeft, width: button.offsetWidth }, panel.offsetWidth, {
    min: 12 - origin,
    max: document.documentElement.clientWidth - 12 - origin
  })
  lefts[i] = box.left
  box.width = panel.offsetWidth
  box.height = panel.offsetHeight
  openIndex.value = i
}

function cancelClose() {
  clearTimeout(closeTimer)
}
function close() {
  cancelClose()
  if (openIndex.value >= 0) closedAt = performance.now()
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
/* 打開：按鈕的模糊底先走 --wait，面板再用 --open 往下展開，項目依序淡入；收起時整塊用 --close 往上收 */
.mm {
  --wait: 0.1s;
  --open: 0.35s;
  --close: 0.25s;
  --ease: cubic-bezier(0.2, 0.8, 0.2, 1);
  position: relative;
}
.mm--switch,
.mm--reopen {
  --wait: 0s;
}
/* 收到一半移回來：項目的字還在，底塊要趕快補上 */
.mm--reopen {
  --open: 0.15s;
}
.mm__bar {
  display: flex;
  /* 901 寬 4px，隨視窗變寬，1440 以上 20px；間隔仍在選單範圍內，滑鼠經過不會關 */
  gap: clamp(4px, calc(4px + (100vw - 901px) * 0.03), 20px);
}
/* 平常只有字；滑過、聚焦、打開時的模糊底在 NavBar 的 .nav-wash */
.mm__tab {
  min-height: 44px;
  padding: 0 18px;
  border: 0;
  border-radius: 0;
  background: none;
  color: inherit;
  font: inherit;
  font-size: 15px;
  font-weight: 400;
  white-space: nowrap;
  cursor: pointer;
}
.mm__tab:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: -2px;
}

/* 外層一打開就是完整大小：展開途中滑鼠先移到面板的位置，也算還在選單裡。看得到的底在 ::before */
.mm__box {
  position: absolute;
  left: 0;
  top: 100%;
  z-index: 1;
  visibility: hidden;
  transition: visibility 0s var(--close);
}
.mm__box::before {
  content: '';
  position: absolute;
  inset: 0;
  background: var(--surface);
  box-shadow: var(--shadow-pop);
  clip-path: inset(0 -60px 100% -60px);
  transition: clip-path var(--close) ease-in;
}
.mm__box--on {
  visibility: visible;
  transition: none;
}
.mm__box--on::before {
  clip-path: inset(0 -60px -70px -60px); /* 往外放寬，陰影才不會被切掉 */
  transition: clip-path var(--open) var(--ease) var(--wait);
}
.mm--switch .mm__box--on,
.mm--reopen .mm__box--on {
  transition: transform 0.35s var(--ease), width 0.35s var(--ease), height 0.35s var(--ease);
}

.mm__panel {
  position: absolute;
  top: 100%;
  z-index: 2;
  width: max-content;
  margin: 0;
  padding: 8px 0;
  list-style: none;
  visibility: hidden;
  clip-path: inset(0 0 100% 0);
  transition: clip-path var(--close) ease-in, visibility 0s var(--close);
}
.mm__panel li {
  opacity: 0;
  transform: translateY(-8px);
  transition: opacity 0s var(--close), transform 0s var(--close); /* 跟著整塊收起，收完才復位 */
}
/* 打開時面板本身不做過渡：展開途中就點得到連結，鍵盤也能馬上聚焦；動的是底塊和下面的項目 */
.mm__panel--on {
  visibility: visible;
  clip-path: inset(0);
  transition: none;
}
.mm__panel--on li {
  --at: calc(var(--wait) + 0.06s + var(--n) * 0.05s);
  opacity: 1;
  transform: none;
  transition: opacity 0.2s ease-out var(--at), transform 0.2s ease-out var(--at);
}
/* 換組：底塊滑過去，舊的項目很快淡掉，不重播收起 */
.mm--open .mm__panel:not(.mm__panel--on) {
  opacity: 0;
  clip-path: inset(0);
  transition: opacity 0.1s, visibility 0s 0.1s;
}
.mm--open .mm__panel:not(.mm__panel--on) li {
  transition: opacity 0s 0.1s, transform 0s 0.1s;
}
.mm__panel a {
  display: block;
  min-width: 178px;
  padding: 10px 18px;
  color: var(--ink);
  text-decoration: none;
  white-space: nowrap;
}
.mm__panel a:hover,
.mm__panel a.router-link-exact-active:not([href*='#']) {
  color: var(--rinse-deep);
}
.mm__panel a:hover .mm__name {
  text-decoration: underline;
  text-underline-offset: 3px;
}
.mm__panel a:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: -2px;
}
.mm__name {
  display: block;
  font-size: 16px;
  font-weight: 600;
}
.mm__panel small {
  display: block;
  color: var(--el-color-info);
  font-size: 14px;
}
.mm__count {
  color: var(--el-color-danger);
}

@media (prefers-reduced-motion: reduce) {
  .mm .mm__box.mm__box,
  .mm .mm__box.mm__box::before,
  .mm .mm__panel.mm__panel,
  .mm .mm__panel.mm__panel li {
    transition: none;
  }
}
</style>
