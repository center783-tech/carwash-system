<template>
  <div class="page-container">
    <h2>我的預約</h2>

    <div class="toolbar">
      <!-- 狀態分類：勾選要顯示的類別 -->
      <fieldset class="filters">
        <legend>顯示哪些預約</legend>
        <label v-for="f in FILTERS" :key="f.key" class="filter">
          <input v-model="selectedFilters" type="checkbox" :value="f.key" @change="onFilterChange">
          <span>{{ f.label }}</span>
        </label>
      </fieldset>

      <!-- 換頁放在清單上方，手機不用滑到最底才能翻頁 -->
      <div v-if="total > 0" class="pager">
        <el-button :disabled="page <= 0 || loading" @click="goPage(page - 1)">‹ 上一頁</el-button>
        <span class="pager__info">第 {{ page + 1 }} / {{ totalPages }} 頁・共 {{ total }} 筆</span>
        <el-button :disabled="page + 1 >= totalPages || loading" @click="goPage(page + 1)">下一頁 ›</el-button>
      </div>
    </div>

    <div v-loading="loading" class="list" :aria-busy="loading">
      <section v-for="g in groups" :key="g.key" class="group" :aria-labelledby="`group-${g.key}`">
        <div class="group__head">
          <h3 :id="`group-${g.key}`">{{ g.title }}</h3>
          <span v-if="g.hint">{{ g.hint }}</span>
        </div>
        <ReservationCard
            v-for="r in g.rows" :key="r.id" :r="r" :data-reservation="r.id"
            :paying="payingId === r.id" :pay-locked="payingId != null" :cancelling="cancellingId === r.id"
            @pay="openPay(r)" @cancel="cancel(r)" @photos="openPhotos(r)" @review="goReview(r)"
        />
      </section>

      <div v-if="loadFailed" class="empty">
        <p>預約沒有讀取成功，請再試一次。</p>
        <el-button type="primary" @click="fetchData">重新載入</el-button>
      </div>
      <div v-else-if="loaded && !reservations.length" class="empty">
        <p>{{ selectedFilters.length ? '這個分類目前沒有預約紀錄' : '請至少勾選一個分類' }}</p>
        <el-button type="primary" @click="router.push('/reservations/create')">立即預約</el-button>
      </div>
    </div>

    <PayMethodDialog v-model="payVisible" :reservation="payTarget" @choose="choosePay" @closed="focusPayButton" />
    <ReservationPhotosDialog v-model="photosVisible" :reservation="photosTarget" />

    <!-- 手機開 LINE App 付款後，原本的分頁停在這裡等結果；切回來會自動查詢 -->
    <el-dialog
        v-model="linePayWaiting" title="LINE Pay 付款" width="min(420px, 92vw)"
        :close-on-click-modal="false" @closed="clearPendingLinePay()"
    >
      <p class="line-pay-hint">已開啟 LINE App，請在 LINE 完成付款，完成後回到這個頁面。</p>
      <p class="line-pay-hint line-pay-hint--sub">沒有自動開啟 LINE？可以改用網頁付款。</p>
      <div class="line-pay-actions">
        <el-button type="success" size="large" :loading="linePayChecking" @click="checkLinePay(true)">
          我已完成付款
        </el-button>
        <el-button size="large" @click="openLinePayWeb">改用網頁付款</el-button>
        <el-button size="large" text @click="linePayWaiting = false">關閉</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { listReservationsByMember } from '@/api/reservation'
import { queryLinePay, getPendingLinePay, clearPendingLinePay, queryPendingNewebPayTrades } from '@/api/payment'
import { useAuthStore } from '@/store/auth'
import { useReservationPay } from '@/composables/useReservationPay'
import { useReservationCancel } from '@/composables/useReservationCancel'
import { FILTERS, groupReservations, loadFilters, saveFilters, statusesOf } from '@/utils/reservationView'
import PayMethodDialog from '@/components/reservation/PayMethodDialog.vue'
import ReservationCard from '@/components/reservation/ReservationCard.vue'
import ReservationPhotosDialog from '@/components/reservation/ReservationPhotosDialog.vue'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const reservations = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadFailed = ref(false)
const page = ref(0)
const size = ref(10)
const total = ref(0)
const groups = computed(() => groupReservations(reservations.value))

// 預設看待確認與已確認；使用者改過的在同一次瀏覽中保留
const selectedFilters = ref(loadFilters(authStore.userId))

function onFilterChange() {
  saveFilters(authStore.userId, selectedFilters.value)
  page.value = 0
  fetchData()
}

let fetchSeq = 0
async function fetchData() {
  const seq = ++fetchSeq // 快速切換分類時，較早送出、較晚回來的結果不要蓋掉新的
  loadFailed.value = false
  const statuses = statusesOf(selectedFilters.value)
  if (statuses.length === 0) {
    // 什麼分類都沒勾：不查詢，直接清空
    reservations.value = []
    total.value = 0
    loading.value = false
    loaded.value = true
    return
  }
  loading.value = true
  try {
    const result = await listReservationsByMember(authStore.userId, page.value, size.value, statuses)
    if (seq !== fetchSeq) return
    if (!result.content.length && page.value > 0 && result.totalElements > 0) {
      // 取消或付款後筆數變少，目前這頁已經沒有資料：退到最後一頁
      goPage(Math.ceil(result.totalElements / size.value) - 1)
      return
    }
    reservations.value = result.content
    total.value = result.totalElements
    loaded.value = true
  } catch {
    // 原因已由 request 攔截器顯示
    if (seq === fetchSeq && !reservations.value.length) loadFailed.value = true
  } finally {
    if (seq === fetchSeq) loading.value = false
  }
}

const totalPages = computed(() => Math.max(Math.ceil(total.value / size.value), 1))

function goPage(p) {
  page.value = p
  fetchData()
}

function goReview(r) {
  router.push(r.reviewed ? '/reviews' : `/reviews?reservationId=${r.id}`)
}

// 洗車前照片與店家留言
const photosVisible = ref(false)
const photosTarget = ref(null)
function openPhotos(r) {
  photosTarget.value = r
  photosVisible.value = true
}

const { cancellingId, cancel } = useReservationCancel({ onDone: fetchData })
const { payTarget, payVisible, payingId, openPay, choosePay } = useReservationPay({
  onCashChosen: fetchData,
  onLineApp: () => { linePayWaiting.value = true },
  onFailed: fetchData
})

// 沒付款就關掉視窗：鍵盤焦點回到那一筆的付款按鈕（從付款前提醒返回時，視窗記得的位置已經不對）
function focusPayButton() {
  if (payingId.value != null || payVisible.value) return
  document.querySelector(`[data-reservation="${payTarget.value.id}"] .action`)?.focus()
}

// 手機開 LINE App 付款：等待視窗與切回頁面時的查詢
const linePayWaiting = ref(false)
const linePayChecking = ref(false)

// manual：使用者按「我已完成付款」，查不到結果時要提示；自動查詢則安靜地繼續等
async function checkLinePay(manual = false) {
  const pending = getPendingLinePay()
  if (!pending || linePayChecking.value) return
  linePayChecking.value = true
  try {
    const res = await queryLinePay(pending.paymentId)
    if (res.paymentStatus === 'PAID') {
      LINE_PAY_RESULT.success()
    } else if (res.paymentStatus === 'FAILED') {
      LINE_PAY_RESULT.cancel()
    } else {
      if (manual) ElMessage.info('還沒收到付款結果，請在 LINE 完成付款後再試一次')
      return
    }
    linePayWaiting.value = false
    clearPendingLinePay()
    fetchData()
  } catch {
    // 查詢失敗（例如網路不穩）就繼續等，使用者可再按一次
  } finally {
    linePayChecking.value = false
  }
}

function openLinePayWeb() {
  const pending = getPendingLinePay()
  clearPendingLinePay()
  if (pending?.paymentUrl) window.location.href = pending.paymentUrl
}

// 從 LINE App 切回瀏覽器時自動查一次
function onVisibilityChange() {
  if (document.visibilityState === 'visible' && linePayWaiting.value) checkLinePay()
}
document.addEventListener('visibilitychange', onVisibilityChange)
onBeforeUnmount(() => document.removeEventListener('visibilitychange', onVisibilityChange))

// 從 LINE Pay 導回：後端已在導回前完成扣款（或標記取消），這裡只顯示結果
const LINE_PAY_RESULT = {
  success: () => ElMessage.success('LINE Pay 付款成功，預約已確認'),
  cancel: () => ElMessage.info('已取消 LINE Pay 付款，可再按付款按鈕重新付款'),
  fail: () => ElMessage.warning('LINE Pay 付款未完成，請確認下方付款狀態，或重新付款')
}

onMounted(async () => {
  // 從藍新刷卡頁導回：NotifyURL 可能還沒到，先補查逾時未付款的交易再載入列表
  if (route.query.payment === 'newebpay') {
    try {
      await queryPendingNewebPayTrades()
    } catch {
      // 補查失敗不影響列表顯示
    }
    ElMessage.info('已回到本站，付款結果以下方付款狀態為準')
  }
  if (route.query.payment === 'linepay') {
    clearPendingLinePay() // 在同一個分頁付完導回，就不用再顯示等待視窗
    const showResult = LINE_PAY_RESULT[route.query.result] || LINE_PAY_RESULT.fail
    showResult()
    // 清掉網址參數，重新整理時才不會再跳一次提示
    router.replace({ path: route.path })
  } else if (getPendingLinePay()) {
    // 從預約頁開 LINE App 付款後切過來；若已經付完（例如在 LINE 裡導回過），查詢後就會關掉視窗
    linePayWaiting.value = true
    checkLinePay()
  }
  fetchData()
})
</script>

<style scoped>
.page-container {
  --text-soft: color-mix(in srgb, var(--ink) 72%, var(--surface));
  max-width: 1080px;
  margin: 24px auto;
  padding: 0 16px 32px;
}
.page-container > h2 {
  margin: 0 0 16px;
}
.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 24px;
  margin-bottom: 24px;
}
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  min-width: 0;
  margin: 0;
  padding: 0;
  border: 0;
}
.filters legend,
.filter input {
  position: absolute;
  width: 1px;
  height: 1px;
  margin: 0;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
.filter {
  position: relative;
  cursor: pointer;
}
.filter span {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding: 0 16px;
  box-sizing: border-box;
  font-size: 16px;
  font-weight: 500;
  color: var(--ink);
  background: var(--surface);
  border: 1px solid color-mix(in srgb, var(--ink) 45%, var(--surface));
  border-radius: 999px;
}
.filter input:checked + span {
  color: var(--rinse-deep);
  background: var(--el-color-primary-light-9);
  border-color: var(--rinse-deep);
}
.filter input:checked + span::before {
  content: '';
  width: 6px;
  height: 11px;
  border: solid;
  border-width: 0 2px 2px 0;
  transform: translateY(-1px) rotate(42deg);
}
.filter input:focus-visible + span {
  outline: 3px solid var(--rinse-deep);
  outline-offset: 2px;
}
.pager {
  display: flex;
  align-items: center;
  gap: 14px;
}
.pager .el-button {
  min-height: 44px;
  margin: 0;
  font-size: 15px;
}
.pager .el-button:focus-visible,
.empty .el-button:focus-visible,
.line-pay-actions .el-button:focus-visible {
  outline: 3px solid var(--rinse-deep);
  outline-offset: 2px;
}
.pager__info {
  font-size: 15px;
  white-space: nowrap;
  color: var(--text-soft);
}
.list {
  min-height: 160px;
}
.group + .group {
  margin-top: 32px;
}
.group__head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 2px 10px;
  margin-bottom: 12px;
}
.group__head h3 {
  margin: 0;
  font-size: 20px;
}
.group__head span {
  font-size: 15px;
  color: var(--text-soft);
}
.empty {
  padding: 48px 16px;
  text-align: center;
}
.empty p {
  margin: 0 0 16px;
  color: var(--text-soft);
}
.empty .el-button {
  min-height: 44px;
  font-size: 16px;
}
.line-pay-hint {
  margin: 0 0 8px;
}
.line-pay-hint--sub {
  font-size: 14px;
  color: color-mix(in srgb, var(--ink) 72%, var(--surface));
}
.line-pay-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
}
.line-pay-actions .el-button {
  min-height: 44px;
  margin: 0;
}

@media (max-width: 639px) {
  .filters {
    gap: 8px;
  }
  .filter span {
    gap: 6px;
    padding: 0 11px;
    font-size: 15px;
  }
  .pager {
    width: 100%;
    justify-content: space-between;
    gap: 6px;
  }
  .pager .el-button {
    padding: 8px 10px;
  }
  .pager__info {
    min-width: 0;
    text-align: center;
    white-space: normal;
  }
  .group__head {
    flex-direction: column;
  }
}
</style>
