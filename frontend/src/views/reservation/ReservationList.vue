<template>
  <div class="page-container">
    <h2>我的預約</h2>

    <!-- 狀態分類：勾選要顯示的類別 -->
    <div class="filter">
      <el-checkbox-group v-model="selectedFilters" @change="onFilterChange">
        <el-checkbox-button v-for="f in filters" :key="f.key" :value="f.key">{{ f.label }}</el-checkbox-button>
      </el-checkbox-group>
    </div>

    <!-- 換頁放在清單上方，手機不用滑到最底才能翻頁 -->
    <div v-if="total > 0" class="pager">
      <el-button :disabled="page <= 0 || loading" @click="goPage(page - 1)">‹ 上一頁</el-button>
      <span class="pager__info">第 {{ page + 1 }} / {{ totalPages }} 頁・共 {{ total }} 筆</span>
      <el-button :disabled="page + 1 >= totalPages || loading" @click="goPage(page + 1)">下一頁 ›</el-button>
    </div>

    <el-table :data="reservations" v-loading="loading" empty-text="目前沒有預約紀錄，點下方按鈕建立第一筆吧">
      <template #empty>
        <div class="empty-hint">
          <p>{{ selectedFilters.length ? '這個分類目前沒有預約紀錄' : '請至少勾選一個分類' }}</p>
          <el-button type="primary" @click="router.push('/reservations/create')">立即預約</el-button>
        </div>
      </template>
      <!-- 訂單編號放最前面（手機卡片的第一行）；日期與時段併成一欄，用 highlight-cell 加大加深 -->
      <el-table-column label="訂單編號" min-width="90" class-name="order-title-cell">
        <template #default="{ row }"><span class="order-no order-no--title">{{ row.orderNo }}</span></template>
      </el-table-column>
      <el-table-column label="日期時段" min-width="130" class-name="highlight-cell">
        <template #default="{ row }">
          <div>{{ row.reservationDate }}</div>
          <div>{{ timeRange(row) }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="serviceName" label="服務項目" />
      <el-table-column prop="plateNumber" label="車牌" />
      <el-table-column prop="zoneName" label="車位區" />
      <el-table-column prop="totalAmount" label="金額" />
      <el-table-column label="狀態">
        <template #default="{ row }">
          <el-tag :type="rowStatusTagType(row)">{{ rowStatusText(row) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="付款">
        <template #default="{ row }">
          <el-tag :type="paymentTagType(row.paymentStatus)" class="pay-tag">
            <div v-for="line in paymentLines(row)" :key="line">{{ line }}</div>
          </el-tag>
          <el-button v-if="row.status === 'PENDING'" type="primary" link @click="handlePay(row.id, 'CREDIT_CARD')">
            信用卡付款
          </el-button>
          <el-button v-if="row.status === 'PENDING'" type="success" link @click="handlePay(row.id, 'LINE_PAY')">
            LINE Pay 付款
          </el-button>
          <el-button
              v-if="row.status === 'PENDING' && row.paymentMethod !== 'CASH'"
              type="primary" link @click="handlePay(row.id, 'CASH')"
          >
            現場付現
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="操作">
        <template #default="{ row }">
          <el-button
              v-if="canSelfCancel(row)"
              type="danger" link
              @click="handleCancel(row)"
          >
            取消預約
          </el-button>
          <div v-else-if="isSelfCancelClosed(row)" class="cancel-closed">{{ selfCancelRuleText(row.selfCancelHours) }}</div>
          <template v-if="row.status === 'COMPLETED'">
            <el-button v-if="row.reviewed" type="success" link @click="router.push('/reviews')">已評價</el-button>
            <el-button v-else type="warning" link @click="router.push(`/reviews?reservationId=${row.id}`)">
              評價這筆訂單
            </el-button>
          </template>
          <el-button v-if="row.hasPhotos || row.staffMessage" type="primary" link @click="openPhotos(row)">
            {{ row.hasPhotos ? '洗車前照片' : '店家留言' }}
          </el-button>
          <div v-if="row.staffMessage" class="staff-message">店家留言：{{ row.staffMessage }}</div>
        </template>
      </el-table-column>
    </el-table>

    <!-- 洗車前照片與店家留言（唯讀） -->
    <el-dialog v-model="photoDialog.visible" :title="photoDialog.title" width="min(760px, 94vw)" top="6vh">
      <div v-loading="photoDialog.loading">
        <div v-if="photoDialog.message?.message" class="staff-message-box">
          <strong>店家留言</strong>
          <p>{{ photoDialog.message.message }}</p>
        </div>
        <section v-for="c in PHOTO_CATEGORIES" :key="c.code" class="photo-section">
          <strong>{{ c.label }}</strong>
          <div v-if="photosOf(c.code).length" class="photo-grid">
            <div v-for="(p, i) in photosOf(c.code)" :key="p.id" class="photo-item">
              <el-image
                  :src="p.url" fit="cover" class="photo-img"
                  :preview-src-list="photosOf(c.code).map((x) => x.url)"
                  :initial-index="i" preview-teleported
              />
              <span class="photo-label">{{ c.label }}{{ photoLabel(i) }}</span>
            </div>
          </div>
          <p v-else class="photo-empty">沒有{{ c.label }}照片</p>
        </section>
      </div>
    </el-dialog>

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
import { listReservationsByMember, cancelReservation } from '@/api/reservation'
import { getMyReservationPhotos } from '@/api/photo'
import { photoLabel } from '@/utils/photoLabel'
import { canSelfCancel, isSelfCancelClosed, selfCancelRuleText } from '@/utils/selfCancel'
import {
  payByNewebPay, payByLinePay, queryLinePay, getPendingLinePay, clearPendingLinePay,
  queryPendingNewebPayTrades, chooseCashPayment
} from '@/api/payment'
import { useAuthStore } from '@/store/auth'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const reservations = ref([])
const loading = ref(false)
const page = ref(0)
const size = ref(10)
const total = ref(0)

// 分類 → 對應的後端狀態；「服務中」併入「已確認」，避免有預約在分類裡找不到
const filters = [
  { key: 'PENDING', label: '待確認', statuses: ['PENDING'] },
  { key: 'CONFIRMED', label: '已確認', statuses: ['CONFIRMED', 'IN_PROGRESS'] },
  { key: 'COMPLETED', label: '已完成', statuses: ['COMPLETED'] },
  { key: 'CANCELLED', label: '已取消', statuses: ['CANCELLED'] }
]
// 預設只看待確認，其他分類要自己勾
const selectedFilters = ref(['PENDING'])

function onFilterChange() {
  page.value = 0
  fetchData()
}

const statusMap = {
  PENDING: { text: '待確認', type: 'info' },
  CONFIRMED: { text: '已確認', type: 'warning' },
  IN_PROGRESS: { text: '服務中', type: 'warning' },
  COMPLETED: { text: '已完成', type: 'success' },
  CANCELLED: { text: '已取消', type: 'danger' }
}
const statusText = (s) => statusMap[s]?.text || s
const statusTagType = (s) => statusMap[s]?.type || 'info'
const rowStatusText = (row) => statusText(row.status)
const rowStatusTagType = (row) => statusTagType(row.status)

// 時段顯示成「開始～結束」，例如 10:00～11:30
function timeRange(row) {
  const start = row.timeSlotStart?.slice(0, 5) || ''
  const end = row.timeSlotEnd?.slice(0, 5)
  return end ? `${start}～${end}` : start
}

const paymentMethodText = { CREDIT_CARD: '信用卡', ATM: 'ATM 轉帳', CASH: '現金', NEWEBPAY: '藍新', LINE_PAY: 'LINE Pay' }
const paymentTagMap = { PAID: 'success', REFUNDED: 'warning', UNPAID: 'info' }
const paymentTagType = (s) => paymentTagMap[s] || 'info'
function paymentText(row) {
  if (row.paymentStatus === 'PAID') {
    const method = paymentMethodText[row.paymentMethod] || row.paymentMethod
    return method ? `已付款（${method}）` : '已付款'
  }
  if (row.paymentStatus === 'REFUNDED') return '已退款'
  return row.paymentMethod === 'CASH' ? '未付款（現場付現）' : '未付款'
}

// 付款標籤分兩行：「未付款」換行再接「(現場付現)」，括號用半形
function paymentLines(row) {
  const m = paymentText(row).match(/^(.+?)(（.+）)$/)
  return m ? [m[1], m[2].replace('（', '(').replace('）', ')')] : [paymentText(row)]
}

async function fetchData() {
  const statuses = filters.filter((f) => selectedFilters.value.includes(f.key)).flatMap((f) => f.statuses)
  if (statuses.length === 0) {
    // 什麼分類都沒勾：不查詢，直接清空
    reservations.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const result = await listReservationsByMember(authStore.userId, page.value, size.value, statuses)
    reservations.value = result.content
    total.value = result.totalElements
  } finally {
    loading.value = false
  }
}

const totalPages = computed(() => Math.max(Math.ceil(total.value / size.value), 1))

function goPage(p) {
  page.value = p
  fetchData()
}

// 洗車前照片與店家留言
const PHOTO_CATEGORIES = [
  { code: 'EXTERIOR', label: '車外' },
  { code: 'INTERIOR', label: '車內' }
]
const photoDialog = ref({ visible: false, loading: false, title: '', message: null, photos: [] })
const photosOf = (code) => photoDialog.value.photos.filter((p) => p.category === code)

async function openPhotos(row) {
  photoDialog.value = {
    visible: true, loading: true, message: null, photos: [],
    title: `洗車前照片・${row.orderNo ? row.orderNo + '・' : ''}${row.reservationDate} ${timeRange(row)}`
  }
  try {
    const result = await getMyReservationPhotos(row.id)
    photoDialog.value.message = result.message
    photoDialog.value.photos = result.photos
  } catch {
    // 錯誤訊息已由 request 攔截器顯示
  } finally {
    photoDialog.value.loading = false
  }
}

async function handleCancel(row) {
  const paidByCard = row.paymentStatus === 'PAID' && row.paymentMethod === 'CREDIT_CARD'
  const paidByLinePay = row.paymentStatus === 'PAID' && row.paymentMethod === 'LINE_PAY'
  const paidOther = row.paymentStatus === 'PAID' && !paidByCard && !paidByLinePay
  let message = '確定要取消這筆預約嗎？'
  if (paidByCard) message = '確定要取消這筆預約嗎？取消後會自動退款至原信用卡。'
  if (paidByLinePay) message = '確定要取消這筆預約嗎？取消後會自動退款至 LINE Pay。'
  if (paidOther) message = '確定要取消這筆預約嗎？此筆款項無法線上退款，請聯絡店家處理退款。'
  message += `（${selfCancelRuleText(row.selfCancelHours)}）`
  await ElMessageBox.confirm(message, '取消預約', { type: 'warning' })
  try {
    await cancelReservation(row.id)
  } catch {
    // 原因已由 request 攔截器顯示（例如停在頁面上直到超過期限）；重新載入讓按鈕與狀態更新
    fetchData()
    return
  }
  if (paidByCard) ElMessage.success('已取消預約，款項將退回原信用卡')
  else if (paidByLinePay) ElMessage.success('已取消預約，款項將退回 LINE Pay')
  else ElMessage.success('已取消預約')
  fetchData()
}

async function handlePay(id, method) {
  if (method === 'CASH') {
    if (!(await chooseCashPayment(id))) return
    ElMessage.success('已選擇現場付現，請於到場時付款')
    fetchData()
    return
  }
  if (method === 'LINE_PAY') {
    if (await payByLinePay(id) === 'app') linePayWaiting.value = true
    return
  }
  await payByNewebPay(id, method)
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
  max-width: 1000px;
  margin: 24px auto;
  padding: 0 16px;
}
.filter {
  margin-bottom: 16px;
  overflow-x: auto;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 16px;
}
.pager .el-button {
  min-height: 44px;
  margin: 0;
}
.pager__info {
  flex: 1;
  text-align: center;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.pay-tag {
  height: auto;
  padding: 2px 8px;
  line-height: 1.4;
  white-space: normal;
  text-align: center;
}
.order-no--title {
  font-size: 16px;
  letter-spacing: 0.5px;
}
/* 手機卡片：訂單編號當標題，不顯示欄位名稱，放在卡片最上面 */
@media (max-width: 768px) {
  .page-container :deep(td.order-title-cell) {
    justify-content: flex-start;
    padding: 10px 14px 8px;
    margin-bottom: 4px;
    border-bottom: 2px solid var(--el-color-primary-light-7);
  }
  .page-container :deep(td.order-title-cell)::before {
    display: none;
  }
  .order-no--title {
    font-size: 24px;
    letter-spacing: 1px;
  }
}
.order-no {
  font-family: monospace;
  font-weight: 600;
  color: var(--el-color-primary);
}
.empty-hint {
  padding: 24px 0;
}
.line-pay-hint {
  margin: 0 0 8px;
}
.line-pay-hint--sub {
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.line-pay-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
}
.line-pay-actions .el-button {
  margin: 0;
}
.cancel-closed {
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.staff-message {
  margin-top: 4px;
  font-size: 13px;
  color: var(--ink-text-secondary);
  white-space: pre-wrap;
}
.staff-message-box {
  padding: 12px;
  margin-bottom: 16px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
}
.staff-message-box p {
  margin: 6px 0 0;
  white-space: pre-wrap;
}
.photo-section + .photo-section {
  margin-top: 16px;
}
.photo-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
  gap: 10px;
  margin-top: 8px;
}
.photo-item {
  position: relative;
}
.photo-label {
  position: absolute;
  top: 4px;
  left: 4px;
  padding: 2px 8px;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.65);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
  pointer-events: none;
}
.photo-img {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 6px;
  display: block;
}
.photo-empty {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--ink-text-secondary);
}
.empty-hint p {
  margin: 0 0 12px;
  color: var(--ink-text-secondary);
}
</style>
