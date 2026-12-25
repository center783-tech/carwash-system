<template>
  <div class="page-container">
    <header class="lead">
      <h2>我的優惠券</h2>
      <p v-if="usable.length" class="lead__count">{{ usable.length }} 張可以使用</p>
    </header>

    <div v-if="loading && !coupons.length" v-loading="true" class="loading" />

    <!-- 讀取失敗要和「沒有優惠券」分開，不然客人會以為券不見了 -->
    <div v-else-if="loadFailed" class="empty">
      <strong>優惠券讀取失敗</strong>
      <p>請檢查網路後再試一次。</p>
      <button type="button" class="cbtn" @click="load">重新讀取</button>
    </div>

    <div v-else-if="!coupons.length" class="empty">
      <svg viewBox="0 0 96 72" fill="none" stroke="currentColor" stroke-width="3" stroke-linejoin="round" aria-hidden="true">
        <path d="M6 12h84v16a8 8 0 0 0 0 16v16H6V44a8 8 0 0 0 0-16z" fill="#fff" />
        <path d="M34 14v44" stroke-dasharray="5 6" />
      </svg>
      <strong>目前沒有優惠券</strong>
      <p>店家發給你的優惠券會出現在這裡。</p>
      <router-link class="cbtn" to="/reservations/create">現在預約</router-link>
    </div>

    <div v-else class="layout" :class="{ 'layout--two': usable.length }">
      <div v-if="usable.length">
        <!-- 出示畫面關掉了但倒數還在跑：放最上面，一打開就找得到 -->
        <section v-for="c in redeeming" :key="c.id" class="run">
          <div class="run__text">{{ c.couponCode }} 出示中，剩下<strong>{{ formatRemain(c) }}</strong></div>
          <button type="button" class="cbtn cbtn--white" @click="openShow(c.id)">回到畫面</button>
        </section>

        <section v-if="first" class="first">
          <div class="first__top">
            <span>最快到期，建議先用</span>
            <span class="first__left">{{ expiryText(first, today) }}</span>
          </div>
          <p class="first__value" :class="{ 'first__value--long': isLongValue(first) }">{{ discountText(first) }}</p>
          <p class="first__info">{{ first.couponCode }}<br>{{ minAmountText(first) }}，到 {{ formatDate(first.endDate) }}</p>
          <button type="button" class="cbtn cbtn--ink cbtn--big" :aria-label="`現場使用 ${first.couponCode}`" @click="ask(first)">現場使用</button>
        </section>
      </div>

      <div>
        <template v-if="others.length">
          <h3 class="section-title">其他可以使用的</h3>
          <ul class="rows">
            <li v-for="c in others" :key="c.id" class="row">
              <div class="row__main">
                <p class="row__value">{{ discountText(c) }}</p>
                <p class="row__code">{{ c.couponCode }}</p>
                <p class="row__note">
                  <span>{{ minAmountText(c) }}</span>
                  <span :class="{ 'row__soon': couponState(c, today) === 'soon' }">{{ expiryText(c, today) }}</span>
                </p>
              </div>
              <button type="button" class="cbtn" :aria-label="`使用 ${c.couponCode}`" @click="ask(c)">使用</button>
            </li>
          </ul>
        </template>

        <!-- 還有可用的券時先收起來，全部都不能用時直接展開 -->
        <details v-if="unusable.length" class="off" :open="!usable.length">
          <summary>不能使用的（{{ unusable.length }}）</summary>
          <ul class="rows rows--off">
            <li v-for="c in unusable" :key="c.id" class="row">
              <div class="row__main">
                <p class="row__value">{{ discountText(c) }}</p>
                <p class="row__code">{{ c.couponCode }}</p>
              </div>
              <p class="row__why">{{ OFF_TEXT[couponState(c, today)] }}<br>{{ offDate(c) }}</p>
            </li>
          </ul>
        </details>

        <div class="online">
          <p v-if="usable.length">線上預約也能用：在最後一步選擇優惠券。</p>
          <router-link class="cbtn cbtn--line" to="/reservations/create">現在預約</router-link>
        </div>
      </div>
    </div>

    <!-- 使用前的確認：手機從下方出現，電腦在畫面中間 -->
    <el-dialog v-model="askVisible" title="店員在你面前了嗎？" class="coupon-sheet el-dialog--sheet" :show-close="false">
      <template v-if="asking">
        <div class="sheet-coupon">
          <strong>{{ discountText(asking) }}</strong>{{ asking.couponCode }}，{{ minAmountText(asking) }}
        </div>
        <p class="sheet-text">按下後開始倒數 10 分鐘，時間到就算已使用，<b>不能復原</b>。</p>
        <SubmitButton type="button" block class="sheet-go" :state="submit.state.value" @click="startShow">開始出示給店員</SubmitButton>
        <button type="button" class="cbtn cbtn--plain" :disabled="submit.busy.value" @click="askVisible = false">先不要</button>
      </template>
    </el-dialog>

    <!-- 出示給店家看的畫面：全螢幕、大字、有倒數；時間到自動關閉並變成已使用 -->
    <el-dialog
        v-model="showVisible"
        title="出示優惠券"
        fullscreen
        :show-close="false"
        :close-on-click-modal="false"
        :close-on-press-escape="false"
        class="coupon-show"
    >
      <div v-if="showing" class="show">
        <div class="show__top">
          <p>請給店員看這個畫面</p>
          <strong :class="{ 'show__value--long': isLongValue(showing) }">{{ discountText(showing) }}</strong>
        </div>
        <div class="show__main">
          <p class="show__label">優惠券代碼</p>
          <p class="show__code" :class="codeSize(showing)">{{ showing.couponCode }}</p>
          <dl class="show__facts">
            <div><dt>最低消費</dt><dd>{{ Number(showing.minAmount) > 0 ? formatMoney(showing.minAmount) : '沒有' }}</dd></div>
            <div><dt>有效期限</dt><dd>{{ formatDate(showing.endDate) }}</dd></div>
            <div v-if="authStore.username"><dt>會員</dt><dd>{{ authStore.username }}</dd></div>
          </dl>
          <!-- 每秒變動的時鐘與跑動色塊，證明是即時畫面而不是截圖 -->
          <p class="show__live"><span class="show__pulse" />現在時間 {{ clock }}</p>
          <p class="show__timer">剩下 <strong>{{ formatRemain(showing) }}</strong></p>
          <p class="show__warn">時間到會自動變成已使用</p>
          <button type="button" class="cbtn cbtn--plain cbtn--big" @click="showVisible = false">關閉畫面，倒數會繼續</button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { listMyCoupons, redeemCoupon } from '@/api/coupon'
import { useAuthStore } from '@/store/auth'
import {
  compareByExpiry, couponState, discountText, expiryText, formatDate, formatMoney, isUsable, minAmountText, taipeiToday
} from '@/utils/coupon'
import SubmitButton from '@/components/SubmitButton.vue'
import { useSubmitState } from '@/composables/useSubmitState'

const OFF_TEXT = { used: '已使用', expired: '已過期', upcoming: '尚未開始' }

const authStore = useAuthStore()
const coupons = ref([])
const loading = ref(false)
const loadFailed = ref(false)
const asking = ref(null)
const askVisible = ref(false)
const submit = useSubmitState()
const showingId = ref(null)
const showVisible = ref(false)
const now = ref(Date.now())
const clock = ref('')
let ticker = null

const today = computed(() => taipeiToday(now.value))
const usable = computed(() => coupons.value.filter((c) => isUsable(c, today.value)).sort(compareByExpiry))
// 尚未開始的之後還能用，排在已使用、已過期前面
const unusable = computed(() => {
  const rank = (c) => (couponState(c, today.value) === 'upcoming' ? 0 : 1)
  return coupons.value.filter((c) => !isUsable(c, today.value)).sort((a, b) => rank(a) - rank(b))
})
const redeeming = computed(() => usable.value.filter((c) => c.redeemRemainingSeconds != null))
const ready = computed(() => usable.value.filter((c) => c.redeemRemainingSeconds == null))
// 有券正在出示時，最上面放倒數提醒，其他的都排在清單裡
const first = computed(() => (redeeming.value.length ? null : ready.value[0]))
const others = computed(() => (first.value ? ready.value.slice(1) : ready.value))
const showing = computed(() => coupons.value.find((c) => c.id === showingId.value))

function offDate(c) {
  const state = couponState(c, today.value)
  if (state === 'used') return formatDate(c.usedAt)
  return state === 'upcoming' ? `${formatDate(c.startDate)} 起可用` : formatDate(c.endDate)
}

// 代碼最長 30 字：短的放到最大讓店員好認，長的縮小並換行
const isLongValue = (c) => discountText(c).length > 9
function codeSize(c) {
  const n = c.couponCode.length
  return n <= 8 ? 'show__code--s' : n <= 10 ? '' : n <= 16 ? 'show__code--m' : 'show__code--l'
}

// 後端回傳的是「還剩幾秒」，收到當下換算成本機的到期時間，之後用本機時鐘倒數
function withDeadline(c) {
  return { ...c, deadline: c.redeemRemainingSeconds != null ? Date.now() + c.redeemRemainingSeconds * 1000 : null }
}

function formatRemain(c) {
  const s = c.deadline ? Math.max(Math.ceil((c.deadline - now.value) / 1000), 0) : 0
  return `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`
}

async function fetchCoupons() {
  coupons.value = (await listMyCoupons(authStore.userId)).map(withDeadline)
}

async function load() {
  loading.value = true
  loadFailed.value = false
  try {
    await fetchCoupons()
  } catch {
    loadFailed.value = true // 原因已由 request 攔截器顯示
  } finally {
    loading.value = false
  }
}

function ask(c) {
  asking.value = c
  submit.reset()
  askVisible.value = true
}

async function startShow() {
  // 失敗變紅的期間視窗正要關，也不能再按
  if (submit.state.value !== 'idle') return
  const { id } = asking.value
  try {
    const updated = withDeadline(await submit.run(() => redeemCoupon(id, authStore.userId)))
    coupons.value = coupons.value.map((c) => (c.id === id ? { ...c, ...updated } : c))
    // 倒數已經開始，成功就直接開出示畫面，不停下來播打勾
    openShow(id)
  } catch {
    // 原因已由 request 攔截器顯示（例如剛好過期、在另一支手機用掉了）；重新載入讓狀態更新
    fetchCoupons().catch(() => {})
    await submit.hold()
  }
  askVisible.value = false
}

function openShow(id) {
  showingId.value = id
  showVisible.value = true
}

function tick() {
  now.value = Date.now()
  clock.value = new Date().toLocaleTimeString('zh-TW', { hour12: false })
  const ended = coupons.value.filter((c) => c.isUsed === 0 && c.deadline != null && c.deadline <= now.value)
  if (!ended.length) return
  // 倒數結束：先在畫面上標成已使用，再向後端取得正式狀態；沒連上網路也不會每秒重打
  const ids = ended.map((c) => c.id)
  coupons.value = coupons.value.map((c) =>
    ids.includes(c.id) ? { ...c, isUsed: 1, usedAt: today.value, redeemRemainingSeconds: null, deadline: null } : c
  )
  if (showVisible.value && ids.includes(showingId.value)) {
    showVisible.value = false
    ElMessage.info('時間到，優惠券已變成已使用')
  }
  fetchCoupons().catch(() => {})
}

onMounted(async () => {
  tick()
  ticker = setInterval(tick, 1000)
  await load()
})

onBeforeUnmount(() => clearInterval(ticker))
</script>

<style scoped>
.page-container {
  max-width: 1000px;
  margin: 24px auto;
  padding: 0 16px;
  --text-2: var(--text-2-dark, #55616a);
}
p,
ul,
dl,
dd {
  margin: 0;
  padding: 0;
}
.lead {
  margin-bottom: 16px;
}
.lead h2 {
  margin: 0;
  font-size: 26px;
  line-height: 1.3;
}
.lead__count {
  font-size: 16px;
  color: var(--text-2);
}
.loading {
  min-height: 240px;
}

/* ---------- 按鈕：至少 44px 高 ---------- */
.cbtn {
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  min-height: 44px;
  padding: 0 18px;
  font: 500 16px/1.2 var(--font-body);
  color: #fff;
  background: var(--brand-fill);
  border: 1px solid var(--brand-fill);
  border-radius: var(--radius-sm);
  text-decoration: none;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}
.cbtn:hover {
  background: var(--brand-fill-hover);
  border-color: var(--brand-fill-hover);
}
.cbtn:focus-visible,
.off summary:focus-visible {
  outline: 3px solid var(--rinse);
  outline-offset: 2px;
}
.cbtn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
.cbtn--big {
  width: 100%;
  min-height: 52px;
  font-size: 18px;
}
.cbtn--ink {
  background: var(--wax-ink);
  border-color: var(--wax-ink);
}
.cbtn--ink:hover {
  background: var(--wax-ink-hover);
  border-color: var(--wax-ink-hover);
}
.cbtn--ink:focus-visible {
  outline-color: var(--wax-ink);
}
.cbtn--white {
  color: var(--wax-ink);
  background: #fff;
  border-color: #fff;
}
.cbtn--white:hover {
  background: #e4eaea;
  border-color: #e4eaea;
}
.cbtn--white:focus-visible {
  outline-color: #fff;
}
.cbtn--line {
  color: var(--rinse-deep);
  background: var(--surface);
  border-color: #7fa3aa;
}
.cbtn--plain {
  width: 100%;
  color: var(--ink);
  background: var(--surface);
  border-color: #aeb9bd;
}
.cbtn--line:hover,
.cbtn--plain:hover {
  background: var(--el-color-primary-light-9);
  border-color: var(--rinse-deep);
}

/* ---------- 最快到期的那張 ---------- */
.first {
  margin-bottom: 24px;
  padding: 18px 16px 16px;
  color: var(--wax-ink);
  background: var(--wax);
  border-radius: var(--radius-md);
}
.first__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 15px;
  font-weight: 500;
}
.first__left {
  padding: 5px 9px;
  line-height: 1.2;
  color: #fff;
  white-space: nowrap;
  background: var(--wax-ink);
  border-radius: var(--radius-sm);
}
.first__value {
  margin: 6px 0 2px;
  font: 700 44px/1.2 var(--font-display);
  overflow-wrap: anywhere;
}
.first__value--long {
  font-size: 34px;
}
.first__info {
  margin-bottom: 14px;
  font-size: 17px;
  font-weight: 500;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

/* ---------- 出示中先關掉畫面 ---------- */
.run {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 24px;
  padding: 14px;
  color: #fff;
  background: var(--panel-dark-bg);
  border-radius: var(--radius-md);
}
.run__text {
  flex: 1;
  min-width: 0;
  line-height: 1.45;
  overflow-wrap: anywhere;
}
.run__text strong {
  display: block;
  font-size: 26px;
  line-height: 1.2;
}

/* ---------- 清單 ---------- */
.section-title {
  margin: 0 0 8px;
  font: 700 17px/1.4 var(--font-body);
}
.rows {
  list-style: none;
  background: var(--surface);
  border: 1px solid var(--paper-dim);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}
.row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
}
.row + .row {
  border-top: 1px solid var(--paper-dim);
}
.row__main {
  flex: 1;
  min-width: 0;
}
.row__value {
  font: 700 24px/1.25 var(--font-display);
  overflow-wrap: anywhere;
}
.row__code {
  font-size: 15px;
  font-weight: 500;
  line-height: 1.45;
  overflow-wrap: anywhere;
}
.row__note {
  display: flex;
  flex-wrap: wrap;
  gap: 0 14px;
  font-size: 15px;
  line-height: 1.5;
  color: var(--text-2);
}
.row__note span {
  white-space: nowrap;
}
.row__soon {
  font-weight: 700;
  color: var(--el-color-warning);
}
.row .cbtn {
  flex: none;
  min-width: 76px;
}
.off {
  margin-top: 24px;
}
.off summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 48px;
  font-weight: 500;
  list-style: none;
  cursor: pointer;
}
.off summary::-webkit-details-marker {
  display: none;
}
.off summary::after {
  content: '';
  width: 9px;
  height: 9px;
  margin: 0 6px 4px;
  border: solid var(--ink);
  border-width: 0 2px 2px 0;
  transform: rotate(45deg);
}
.off[open] summary::after {
  margin-bottom: -4px;
  transform: rotate(-135deg);
}
.rows--off {
  background: transparent;
  box-shadow: none;
}
.rows--off .row__value {
  font-size: 20px;
  color: var(--text-2);
}
.rows--off .row__code {
  color: var(--text-2);
}
.row__why {
  flex: none;
  font-size: 15px;
  font-weight: 500;
  line-height: 1.4;
  text-align: right;
}
.online {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--online-line, #d3dcdc);
}
.online p {
  margin-bottom: 12px;
  font-size: 16px;
}

/* ---------- 沒有優惠券、讀取失敗 ---------- */
.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 72px 0 0;
  text-align: center;
  color: var(--text-2);
}
.empty svg {
  width: 96px;
  height: 72px;
  margin-bottom: 16px;
  color: #8fa3a9;
}
.empty strong {
  font-size: 18px;
  color: var(--ink);
}
.empty .cbtn {
  margin-top: 24px;
}

/* ---------- 確認視窗 ---------- */
.sheet-coupon {
  margin-bottom: 16px;
  padding: 14px 16px;
  font-weight: 500;
  color: var(--wax-ink);
  background: var(--wax);
  border-radius: var(--radius-md);
  overflow-wrap: anywhere;
}
.sheet-coupon strong {
  display: block;
  font: 700 32px/1.2 var(--font-display);
}
.sheet-text {
  margin-bottom: 20px;
  font-size: 17px;
  line-height: 1.6;
  color: var(--ink);
}
.cbtn + .cbtn--plain {
  margin-top: 10px;
}

/* ---------- 出示畫面 ---------- */
.show {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  min-height: 100dvh;
  color: var(--wax-ink);
  background: var(--wax);
}
.show__top {
  padding: 20px 16px 22px;
  text-align: center;
}
.show__top p {
  font-size: 18px;
  font-weight: 500;
}
.show__top strong {
  display: block;
  margin-top: 6px;
  font: 700 54px/1.2 var(--font-display);
  overflow-wrap: anywhere;
}
.show__top .show__value--long {
  font-size: 40px;
}
.show__main {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 20px max(16px, calc(50% - 220px)) calc(20px + env(safe-area-inset-bottom));
  text-align: center;
  color: var(--ink);
  background: var(--surface);
  border-radius: 16px 16px 0 0;
}
.show__label,
.show__facts dt,
.show__warn {
  color: var(--text-2);
}
.show__label {
  font-size: 16px;
}
.show__code {
  font-size: 50px;
  font-weight: 700;
  line-height: 1.15;
  overflow-wrap: anywhere;
}
.show__code--s {
  font-size: 62px;
}
.show__code--m {
  font-size: 32px;
}
.show__code--l {
  font-size: 24px;
}
.show__facts {
  margin: 18px 0 0;
  border-top: 1px solid var(--paper-dim);
}
.show__facts div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 2px;
  font-size: 18px;
  border-bottom: 1px solid var(--paper-dim);
}
.show__facts dt {
  flex: none;
}
.show__facts dd {
  min-width: 0;
  font-weight: 500;
  text-align: right;
  overflow-wrap: anywhere;
}
.show__live {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-top: auto;
  padding-top: 16px;
  font-size: 20px;
  font-variant-numeric: tabular-nums;
}
.show__pulse {
  width: 12px;
  height: 12px;
  background: #23895a;
  border-radius: 50%;
  animation: show-pulse 1s ease-in-out infinite;
}
@keyframes show-pulse {
  0%, 100% { transform: scale(0.8); opacity: 0.5; }
  50% { transform: scale(1.3); opacity: 1; }
}
.show__timer {
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 12px;
  margin-top: 10px;
  font-size: 18px;
}
.show__timer strong {
  font-size: 60px;
  line-height: 1.1;
  color: var(--count-red, #b23d34);
}
.show__warn {
  margin: 8px 0 16px;
  font-size: 15px;
}
.show .cbtn {
  flex: none;
  margin-top: auto;
}
.first,
.run,
.rows,
.show__facts,
.show__timer {
  font-variant-numeric: tabular-nums;
}

@media (max-width: 350px) {
  .lead h2 { font-size: 23px; }
  .first__value { font-size: 38px; }
  .first__value--long { font-size: 28px; }
  .row { gap: 10px; padding: 12px; }
  .row__value { font-size: 21px; }
  .row .cbtn { min-width: 64px; padding: 0 14px; }
  .show__top { padding: 14px 16px 16px; }
  .show__top strong { font-size: 46px; }
  .show__top .show__value--long { font-size: 32px; }
  .show__main { padding-top: 14px; }
  .show__code { font-size: 43px; }
  .show__code--s { font-size: 50px; }
  .show__code--m { font-size: 27px; }
  .show__code--l { font-size: 21px; }
  .show__facts { margin-top: 10px; }
  .show__facts div { padding: 7px 2px; }
  .show__timer strong { font-size: 46px; }
}

@media (min-width: 900px) {
  .page-container { margin-top: 36px; }
  .lead { margin-bottom: 24px; }
  .layout--two {
    display: grid;
    grid-template-columns: 360px minmax(0, 1fr);
    gap: 32px;
    align-items: start;
  }
  .off { margin-top: 20px; }
}
</style>

<!-- el-dialog 自己的外框不在這個元件的 scoped 範圍內 -->
<style>
.coupon-sheet.el-dialog {
  box-sizing: border-box;
  width: min(440px, calc(100% - 32px));
  padding: 24px;
  border-radius: 16px;
  --text-2: var(--text-2-dark, #55616a);
}
.coupon-sheet .el-dialog__header {
  padding: 0 0 14px;
}
.coupon-sheet .el-dialog__title {
  font: 700 23px/1.35 var(--font-display);
  color: var(--ink);
}
@media (max-width: 600px) {
  .coupon-sheet.el-dialog {
    position: absolute;
    right: 0;
    bottom: 0;
    left: 0;
    width: 100%;
    margin: 0;
    padding: 24px 16px calc(28px + env(safe-area-inset-bottom));
    border-radius: 16px 16px 0 0;
  }
}
.coupon-show.el-dialog {
  padding: 0;
  --text-2: var(--text-2-dark, #55616a);
}
.coupon-show .el-dialog__header {
  display: none;
}
.coupon-show .el-dialog__body {
  padding: 0;
}
.sheet-go {
  min-height: 48px;
  margin-bottom: 10px;
}
</style>
