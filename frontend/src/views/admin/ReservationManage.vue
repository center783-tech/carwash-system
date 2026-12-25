<template>
  <div>
  <AdminNav />
  <div class="page-container">
    <div class="header-row">
      <h2>預約管理</h2>
      <el-button type="primary" plain @click="openSearch">🔍 搜尋預約</el-button>
    </div>

    <div class="filter-panel">
      <el-radio-group v-model="quickRange" @change="onQuickChange">
        <el-radio-button value="today">今天</el-radio-button>
        <el-radio-button value="week">未來一週</el-radio-button>
      </el-radio-group>
      <span class="filter-label">自訂日期</span>
      <DateRangeSelects v-model="dateRange" inline @change="onCustomChange" />
    </div>

    <el-tabs v-model="category" class="category-tabs">
      <el-tab-pane v-for="c in categories" :key="c.key" :name="c.key">
        <template #label>{{ c.label }}<span class="cat-count">{{ categoryCount(c.key) }}</span></template>
      </el-tab-pane>
    </el-tabs>

    <!-- 分頁放在列表上方，不用捲到最底下才能換頁 -->
    <div class="desktop-only">
      <el-pagination
          v-if="filteredReservations.length > 0"
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="PAGE_SIZES"
          :total="filteredReservations.length"
          layout="total, sizes, prev, pager, next, jumper"
          background
          class="pager"
      />
    </div>
    <el-table :data="desktopPaged" v-loading="loading" class="desktop-only res-table" @sort-change="onSortChange">
      <el-table-column label="編號" width="84" sortable="custom" column-key="no">
        <template #default="{ row }"><span class="order-no">{{ orderNo(row) }}</span></template>
      </el-table-column>
      <el-table-column v-if="showBranch" prop="branchName" label="分店" width="80" />
      <el-table-column label="日期／時段" min-width="130" sortable="custom" column-key="time">
        <template #default="{ row }">
          <div class="cell-main">{{ row.reservationDate }}</div>
          <div class="cell-sub">{{ timeRange(row) }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="memberName" label="會員" min-width="80" sortable="custom" column-key="member" />
      <el-table-column label="車牌／車位區" min-width="110" sortable="custom" column-key="plate">
        <template #default="{ row }">
          <div class="cell-main plate">{{ row.plateNumber }}</div>
          <div class="cell-sub">{{ row.zoneName || '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="serviceName" label="服務項目" min-width="100" sortable="custom" column-key="service" />
      <el-table-column label="員工" min-width="90" sortable="custom" column-key="employee">
        <template #default="{ row }">
          <div v-if="row.employeeName" class="cell-main">{{ row.employeeName }}</div>
          <div v-else class="cell-sub">未指派</div>
          <el-button v-if="canAssign(row)" link type="primary" size="small" @click="openAssign(row)">
            {{ row.employeeName ? '改派' : '指派' }}
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="金額" width="80" align="right" sortable="custom" column-key="amount">
        <template #default="{ row }">{{ formatAmount(row.totalAmount) }}</template>
      </el-table-column>
      <el-table-column label="狀態／付款" min-width="130" sortable="custom" column-key="status">
        <template #default="{ row }">
          <div class="tag-stack">
            <el-tag size="small" :type="rowStatusTagType(row)">{{ rowStatusText(row) }}</el-tag>
            <el-tag size="small" :type="paymentTagType(row.paymentStatus)">{{ paymentText(row) }}</el-tag>
          </div>
          <div v-for="x in cancelRecord(row)" :key="x.label" class="cell-sub cancel-record">{{ x.label }}：{{ x.value }}</div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <div class="row-actions">
            <el-button v-if="row.status === 'PENDING'" size="small" type="primary" @click="handleConfirm(row.id)">
              確認
            </el-button>
            <el-button v-if="canCollectCash(row)" size="small" type="warning" plain @click="handleCollectCash(row)">
              現場收款
            </el-button>
            <el-button v-if="row.status === 'CONFIRMED'" size="small" type="success" @click="handleComplete(row)">
              標記完成
            </el-button>
            <el-button size="small" @click="openPhotos(row)">照片</el-button>
            <el-button
                v-if="canStoreCancel(adminAuth.role, row)" size="small" type="danger" plain
                :loading="cancellingId === row.id" :disabled="cancellingId != null" @click="storeCancel(row)"
            >
              取消預約
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>
    <!-- 手機版：精簡卡片 -->
    <div class="mobile-only" v-loading="loading">
      <div class="sort-bar">
        <span class="filter-label">排序</span>
        <el-select v-model="mobileSortKey" size="small" style="width: 120px">
          <el-option v-for="o in mobileSortOptions" :key="o.key" :value="o.key" :label="o.label" />
        </el-select>
        <el-button size="small" @click="mobileSortAsc = !mobileSortAsc">{{ mobileSortAsc ? '由小到大 ↑' : '由大到小 ↓' }}</el-button>
      </div>
      <el-pagination
          v-if="filteredReservations.length > 0"
          v-model:current-page="page"
          :page-size="pageSize"
          :total="filteredReservations.length"
          :pager-count="5"
          layout="prev, pager, next"
          size="small"
          background
          class="pager"
      />
      <div v-for="row in mobilePaged" :key="row.id" class="rcard">
        <div class="rcard-head">
          <span class="order-no">{{ orderNo(row) }}</span>
          <el-tag v-if="showBranch && row.branchName" size="small" type="info">{{ row.branchName }}</el-tag>
          <span class="rcard-time">{{ row.reservationDate.slice(5) }} {{ timeRange(row) }}</span>
          <el-tag size="small" :type="rowStatusTagType(row)">{{ rowStatusText(row) }}</el-tag>
        </div>
        <div class="rcard-main">{{ row.plateNumber }}・{{ row.serviceName }}</div>
        <div class="rcard-sub">
          {{ row.memberName }}・NT$ {{ formatAmount(row.totalAmount) }}・{{ paymentText(row) }}
        </div>
        <div class="rcard-sub">
          員工：<span v-if="row.employeeName">{{ row.employeeName }}</span><span v-else class="unassigned">未指派</span>
          <el-button v-if="canAssign(row)" link type="primary" @click="openAssign(row)">
            {{ row.employeeName ? '改派' : '指派' }}
          </el-button>
        </div>
        <div v-if="row.status === 'CANCELLED'" class="rcard-sub cancel-record">
          取消紀錄：<template v-for="(x, i) in cancelRecord(row)" :key="x.label">{{ i ? '・' : '' }}{{ x.label }} {{ x.value }}</template>
        </div>
        <div class="rcard-actions">
          <el-button v-if="row.status === 'PENDING'" size="small" type="primary" @click="handleConfirm(row.id)">確認</el-button>
          <el-button v-if="canCollectCash(row)" size="small" type="warning" @click="handleCollectCash(row)">現場收款</el-button>
          <el-button v-if="row.status === 'CONFIRMED'" size="small" type="success" @click="handleComplete(row)">標記完成</el-button>
          <el-button size="small" @click="openPhotos(row)">洗車前照片</el-button>
          <el-button
              v-if="canStoreCancel(adminAuth.role, row)" size="small" type="danger" plain
              :loading="cancellingId === row.id" :disabled="cancellingId != null" @click="storeCancel(row)"
          >
            取消預約
          </el-button>
        </div>
      </div>
    </div>

    <el-empty v-if="!loading && filteredReservations.length === 0" description="沒有符合的預約紀錄" />

    <!-- 搜尋預約：在全部預約裡找，輸入的每個關鍵字（空白隔開）都要出現在這筆預約的任何資訊中 -->
    <el-dialog v-model="searchVisible" title="搜尋預約" width="min(760px, 94vw)" top="6vh" @opened="focusSearch">
      <el-input
          ref="searchInput"
          v-model="keyword"
          placeholder="輸入任何字，例如：王、ABC、洗車、現金、待確認、備註…（多個關鍵字用空白隔開）"
          clearable
          size="large"
      />
      <p class="search-meta">
        <template v-if="searchLoading">載入全部預約中…</template>
        <template v-else-if="!keyword.trim()">共 {{ allReservations.length }} 筆預約，輸入關鍵字開始搜尋</template>
        <template v-else>找到 {{ searchResults.length }} 筆（共 {{ allReservations.length }} 筆）・點一筆可跳到該日的預約管理</template>
      </p>
      <div v-loading="searchLoading" class="search-results">
        <div v-for="row in searchShown" :key="row.id" class="search-item" @click="gotoReservation(row)">
          <div class="search-item__head">
            <span class="order-no"><MarkText :text="orderNoAll(row)" :words="words" /></span>
            <span><MarkText :text="`${row.reservationDate} ${timeRange(row)}`" :words="words" /></span>
            <el-tag size="small" :type="rowStatusTagType(row)">{{ rowStatusText(row) }}</el-tag>
          </div>
          <div class="search-item__line">
            <MarkText :text="`${row.memberName || ''}・${row.plateNumber}・${row.serviceName}`" :words="words" />
          </div>
          <div class="search-item__sub">
            <MarkText :text="`車位區：${row.zoneName || '無'}・員工：${row.employeeName || '未指派'}・NT$ ${formatAmount(row.totalAmount)}・${paymentText(row)}`" :words="words" />
          </div>
          <div v-if="row.couponCode || row.remark" class="search-item__sub">
            <MarkText :text="[row.couponCode && `優惠券：${row.couponCode}`, row.remark && `備註：${row.remark}`].filter(Boolean).join('・')" :words="words" />
          </div>
        </div>
        <el-empty v-if="!searchLoading && keyword.trim() && searchResults.length === 0" description="找不到符合的預約" />
        <p v-if="searchResults.length > searchShown.length" class="search-meta">
          只顯示前 {{ searchShown.length }} 筆，請輸入更多關鍵字縮小範圍
        </p>
      </div>
    </el-dialog>

    <!-- 指派員工：只列出此時段可指派的人（在職、會此服務、當天有班、時段不衝突） -->
    <el-dialog v-model="assignVisible" title="指派員工" width="420px">
      <p v-if="assignTarget" class="assign-info">
        {{ assignTarget.reservationDate }} {{ timeRange(assignTarget) }}・{{ assignTarget.serviceName }}
      </p>
      <el-select v-model="assignEmployeeId" placeholder="請選擇員工" clearable style="width: 100%"
                 :loading="assignLoading" no-data-text="這個時段沒有可指派的員工">
        <el-option v-for="e in assignable" :key="e.id" :value="e.id"
                   :label="e.title ? `${e.name}（${e.title}）` : e.name" />
      </el-select>
      <p class="assign-hint">清空選項後儲存，會取消目前的指派。</p>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="assigning" @click="handleAssign">儲存</el-button>
      </template>
    </el-dialog>

    <OrderPhotosDialog v-model="photosVisible" type="reservations" :order-id="photosTarget?.id" :title="photosTitle" />
  </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, nextTick, h } from 'vue'
import AdminNav from '@/components/AdminNav.vue'
import { formatAmount } from '@/utils/adminMoney'
import { useAdminAuthStore } from '@/store/auth'
import { getAdminBranchId } from '@/utils/branchContext'
import DateRangeSelects from '@/components/DateRangeSelects.vue'
// 總部看「全部分店」時列表要標示每筆是哪一間分店
const adminAuth = useAdminAuthStore()
const showBranch = adminAuth.isHeadquarters && getAdminBranchId() == null
import OrderPhotosDialog from '@/components/OrderPhotosDialog.vue'
import {
  listReservationsByDateRange, confirmReservation, completeReservation,
  assignEmployee, listAssignableEmployees
} from '@/api/reservation'
import { collectCashPayment } from '@/api/payment'
import { canStoreCancel, useStoreCancel } from '@/composables/useStoreCancel'
import { cancelRecord } from '@/utils/cancelRecord'

const reservations = ref([])
const loading = ref(false)

// 洗車前照片（車內／車外）
const photosVisible = ref(false)
const photosTarget = ref(null)
const photosTitle = computed(() =>
  photosTarget.value ? `${orderNo(photosTarget.value)} ${photosTarget.value.plateNumber}` : '')
function openPhotos(row) {
  photosTarget.value = row
  photosVisible.value = true
}

// 預約編號：星期字母（週一=A、週二=B…週日=G）＋ 當天流水號（001 起，依建立順序）
const WEEK_LETTERS = ['G', 'A', 'B', 'C', 'D', 'E', 'F'] // Date.getDay(): 0=週日
function buildOrderNoMap(list) {
  const byDate = {}
  for (const r of list) (byDate[r.reservationDate] ||= []).push(r)
  const map = {}
  for (const [date, group] of Object.entries(byDate)) {
    const [y, m, d] = date.split('-').map(Number)
    const letter = WEEK_LETTERS[new Date(y, m - 1, d).getDay()]
    ;[...group].sort((a, b) => a.id - b.id).forEach((r, i) => {
      map[r.id] = letter + String(i + 1).padStart(3, '0')
    })
  }
  return map
}
const orderNoMap = computed(() => buildOrderNoMap(reservations.value))
// 分類：依預約狀態／付款狀況篩選（已確認且已付款的歸在「已付款」）
const categories = [
  { key: 'ALL', label: '全部' },
  { key: 'PENDING', label: '待確認' },
  { key: 'PAID', label: '已付款' },
  { key: 'UNPAID', label: '未付款' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'CANCELLED', label: '已取消' }
]
const category = ref('ALL')
const inCategory = (row, key) => {
  switch (key) {
    case 'PENDING': return row.status === 'PENDING'
    case 'PAID': return row.status !== 'CANCELLED' && row.status !== 'COMPLETED' && row.paymentStatus === 'PAID'
    case 'UNPAID': return ['PENDING', 'CONFIRMED', 'IN_PROGRESS'].includes(row.status) && row.paymentStatus !== 'PAID'
    case 'COMPLETED': return row.status === 'COMPLETED'
    case 'CANCELLED': return row.status === 'CANCELLED'
    default: return true
  }
}
const categoryCount = (key) => reservations.value.filter((r) => inCategory(r, key)).length
const filteredReservations = computed(() => reservations.value.filter((r) => inCategory(r, category.value)))

// 時段顯示成「開始～結束」，例如 10:00～11:30
function timeRange(row) {
  const start = row.timeSlotStart?.slice(0, 5) || ''
  const end = row.timeSlotEnd?.slice(0, 5)
  return end ? `${start}～${end}` : start
}

const cmp = (a, b) => String(a).localeCompare(String(b), 'zh-Hant')

// 電腦版排序：改由這裡排全部資料再分頁，點表頭才會跨頁排序，不是只排目前這一頁
const sorters = {
  no: (a, b) => cmp(orderNo(a), orderNo(b)),
  member: (a, b) => cmp(a.memberName || '', b.memberName || ''),
  plate: (a, b) => cmp(a.plateNumber, b.plateNumber),
  service: (a, b) => cmp(a.serviceName, b.serviceName),
  employee: (a, b) => cmp(a.employeeName || '', b.employeeName || ''),
  time: (a, b) => cmp(`${a.reservationDate} ${a.timeSlotStart}`, `${b.reservationDate} ${b.timeSlotStart}`),
  amount: (a, b) => a.totalAmount - b.totalAmount,
  status: (a, b) => cmp(rowStatusText(a), rowStatusText(b))
}
const desktopSort = ref({ key: null, order: null })
function onSortChange({ column, order }) {
  desktopSort.value = { key: order ? column?.columnKey : null, order }
}
const desktopSorted = computed(() => {
  const { key, order } = desktopSort.value
  const fn = sorters[key]
  if (!fn) return filteredReservations.value
  const dir = order === 'descending' ? -1 : 1
  return [...filteredReservations.value].sort((a, b) => fn(a, b) * dir)
})

// 手機版沒有表頭可點，改用排序選單
const mobileSortOptions = [
  { key: 'time', label: '日期時段' },
  { key: 'no', label: '編號' },
  { key: 'amount', label: '金額' },
  { key: 'member', label: '會員' },
  { key: 'status', label: '狀態' }
]
const mobileSortKey = ref('time')
const mobileSortAsc = ref(true)
const sortValue = (r) => ({
  time: `${r.reservationDate} ${r.timeSlotStart}`,
  no: orderNo(r),
  amount: Number(r.totalAmount),
  member: r.memberName || '',
  status: rowStatusText(r)
}[mobileSortKey.value])
const mobileSorted = computed(() => {
  const dir = mobileSortAsc.value ? 1 : -1
  return [...filteredReservations.value].sort((a, b) => {
    const x = sortValue(a), y = sortValue(b)
    return (typeof x === 'number' ? x - y : cmp(x, y)) * dir
  })
})

const orderNo = (row) => orderNoMap.value[row.id] || ''

// ------- 分頁 -------
// 換日期、分類、排序或每頁筆數時回到第 1 頁；確認、收款等操作後重新載入則停在原頁
const PAGE_SIZES = [10, 20, 50, 100]
const page = ref(1)
const pageSize = ref(20)
const pageSlice = (list) => list.slice((page.value - 1) * pageSize.value, page.value * pageSize.value)
const desktopPaged = computed(() => pageSlice(desktopSorted.value))
const mobilePaged = computed(() => pageSlice(mobileSorted.value))

// 操作後筆數變少（例如在「待確認」確認掉最後一筆），目前頁數超過總頁數就退回最後一頁
watch(() => filteredReservations.value.length, (n) => {
  const last = Math.max(1, Math.ceil(n / pageSize.value))
  if (page.value > last) page.value = last
})

const statusMap = {
  PENDING: { text: '待確認', type: 'info' },
  CONFIRMED: { text: '已確認', type: 'warning' },
  IN_PROGRESS: { text: '服務中', type: 'warning' },
  COMPLETED: { text: '已完成', type: 'success' },
  CANCELLED: { text: '已取消', type: 'danger' }
}
const statusText = (s) => statusMap[s]?.text || s
const statusTagType = (s) => statusMap[s]?.type || 'info'
// 已確認且已付款的預約，狀態直接顯示「已付款」
const isPaidConfirmed = (row) => row.status === 'CONFIRMED' && row.paymentStatus === 'PAID'
const rowStatusText = (row) => (isPaidConfirmed(row) ? '已付款' : statusText(row.status))
const rowStatusTagType = (row) => (isPaidConfirmed(row) ? 'success' : statusTagType(row.status))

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

// 日期一律用「本地時區」組字串；toISOString() 是 UTC，台灣凌晨 0~8 點會變成前一天
function toDateString(date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function rangeFor(type) {
  const start = new Date()
  const end = new Date()
  if (type === 'week') end.setDate(end.getDate() + 6) // 今天起算一週（含今天共 7 天）
  return [toDateString(start), toDateString(end)]
}

// 快速選擇：今天／未來一週；選了就同步帶入下方的自訂日期欄位
// 自訂日期：自己選起訖日，這時快速選擇不再亮起
const quickRange = ref('week')
const dateRange = ref(rangeFor('week'))

function onQuickChange(type) {
  dateRange.value = rangeFor(type)
  fetchData()
}

function onCustomChange(value) {
  quickRange.value = null
  if (!value) return
  fetchData()
}

async function fetchData() {
  if (!dateRange.value || dateRange.value.length !== 2) return
  const [startDate, endDate] = dateRange.value
  loading.value = true
  try {
    reservations.value = await listReservationsByDateRange(startDate, endDate)
  } finally {
    loading.value = false
  }
}

// 分頁：換日期、分類、排序或每頁筆數時回到第 1 頁（放在 dateRange 宣告之後）
watch([category, dateRange, desktopSort, mobileSortKey, mobileSortAsc, pageSize], () => { page.value = 1 })

// 店家取消預約
const { cancellingId, storeCancel } = useStoreCancel({
  onCancelled: fetchData,
  onRowReloaded: (fresh) => {
    reservations.value = reservations.value.map((r) => (r.id === fresh.id ? fresh : r))
  }
})

// 還沒付款、也沒被取消/完成的預約才能現場收款
const canCollectCash = (row) =>
  row.paymentStatus !== 'PAID' && ['PENDING', 'CONFIRMED', 'IN_PROGRESS'].includes(row.status)

async function handleCollectCash(row) {
  await ElMessageBox.confirm(`確認已向會員收取現金 NT$ ${formatAmount(row.totalAmount)}？收款後預約會自動確認。`, '現場收款', {
    confirmButtonText: '已收款',
    cancelButtonText: '取消'
  })
  await collectCashPayment(row.id)
  ElMessage.success('已收款')
  fetchData()
}

// 指派員工
const canAssign = (row) => ['PENDING', 'CONFIRMED', 'IN_PROGRESS'].includes(row.status)
const assignVisible = ref(false)
const assignTarget = ref(null)
const assignEmployeeId = ref(null)
const assignable = ref([])
const assignLoading = ref(false)
const assigning = ref(false)

async function openAssign(row) {
  assignTarget.value = row
  assignEmployeeId.value = row.employeeId ?? null
  assignable.value = []
  assignVisible.value = true
  assignLoading.value = true
  try {
    assignable.value = await listAssignableEmployees(row.id)
  } finally {
    assignLoading.value = false
  }
}

async function handleAssign() {
  assigning.value = true
  try {
    await assignEmployee(assignTarget.value.id, assignEmployeeId.value ?? null)
    ElMessage.success(assignEmployeeId.value ? '已指派員工' : '已取消指派')
    assignVisible.value = false
    fetchData()
  } finally {
    assigning.value = false
  }
}

async function handleConfirm(id) {
  await confirmReservation(id)
  ElMessage.success('已確認預約')
  fetchData()
}

// 現場付現且尚未收款的預約：標記完成前先確認收款，收款後一併標記完成
async function handleComplete(row) {
  // 不是今天的預約：先提醒，確定才繼續
  if (row.reservationDate !== toDateString(new Date())) {
    await ElMessageBox.confirm(`這不是今天的預約（${row.reservationDate}），確定要改成已完成？`, '非當天預約', {
      confirmButtonText: '確定完成',
      cancelButtonText: '取消',
      type: 'warning'
    })
  }
  if (row.paymentMethod === 'CASH' && row.paymentStatus !== 'PAID') {
    await ElMessageBox.confirm(`這筆是現場收款，尚未收款。確認已向會員收取現金 NT$ ${formatAmount(row.totalAmount)}？收款後將一併標記完成。`, '現場收款', {
      confirmButtonText: '確認收款並完成',
      cancelButtonText: '取消'
    })
    await collectCashPayment(row.id)
  }
  await completeReservation(row.id)
  ElMessage.success('已標記完成')
  fetchData()
}

// ------- 搜尋預約 -------
// 搜尋範圍是「全部預約」，不受上面日期區間、分類限制；開啟時才一次載入
const searchVisible = ref(false)
const searchLoading = ref(false)
const searchInput = ref(null)
const keyword = ref('')
const allReservations = ref([])
const SEARCH_LIMIT = 50

const allOrderNoMap = computed(() => buildOrderNoMap(allReservations.value))
const orderNoAll = (row) => allOrderNoMap.value[row.id] || ''

// 一筆預約的所有可見資訊串成一段文字，關鍵字只要出現在其中任何位置就算符合（一個字也行）
function searchText(row) {
  return [
    orderNoAll(row), row.reservationDate, row.timeSlotStart?.slice(0, 5), row.timeSlotEnd?.slice(0, 5),
    row.memberName, row.plateNumber, row.serviceName, row.zoneName,
    row.employeeName || '未指派', rowStatusText(row), statusText(row.status), paymentText(row),
    row.totalAmount, formatAmount(row.totalAmount), row.couponCode, row.remark, row.createdAt?.slice(0, 16).replace('T', ' ')
  ].filter((v) => v != null && v !== '').join(' ').toLowerCase()
}

const words = computed(() => keyword.value.toLowerCase().split(/\s+/).filter(Boolean))
const searchResults = computed(() => {
  if (!words.value.length) return []
  return allReservations.value.filter((r) => {
    const text = searchText(r)
    return words.value.every((w) => text.includes(w))
  })
})
const searchShown = computed(() => searchResults.value.slice(0, SEARCH_LIMIT))

// 把命中的關鍵字標黃；用元件組出來，不用 v-html，避免備註裡的內容被當成 HTML
const MarkText = (props) => {
  const text = String(props.text ?? '')
  if (!props.words?.length) return text
  const escaped = props.words.map((w) => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
  const parts = text.split(new RegExp(`(${escaped.join('|')})`, 'i'))
  return parts.map((p, i) => (i % 2 ? h('mark', { class: 'hit' }, p) : p))
}
MarkText.props = ['text', 'words']

async function openSearch() {
  searchVisible.value = true
  searchLoading.value = true
  try {
    allReservations.value = await listReservationsByDateRange('2000-01-01', '2099-12-31')
  } finally {
    searchLoading.value = false
  }
}

function focusSearch() {
  nextTick(() => searchInput.value?.focus())
}

// 點搜尋結果：回到預約管理，顯示那一天的預約
function gotoReservation(row) {
  quickRange.value = null
  dateRange.value = [row.reservationDate, row.reservationDate]
  category.value = 'ALL'
  searchVisible.value = false
  fetchData()
}

onMounted(fetchData)
</script>

<style scoped>
.page-container {
  max-width: 1280px;
  margin: 24px auto;
  padding: 0 16px;
}
.filter-panel {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin: 8px 0 12px;
}
.filter-label {
  font-size: 13px;
  color: var(--ink-text-secondary);
  margin-left: 8px;
}
.res-table :deep(th .cell) { white-space: nowrap; }
.res-table :deep(td) { padding: 10px 0; }
.cell-main { line-height: 1.4; }
.cell-sub { font-size: 12px; line-height: 1.4; color: var(--ink-text-secondary); }
.plate { font-weight: 500; white-space: nowrap; }
.tag-stack { display: flex; flex-direction: column; align-items: flex-start; gap: 4px; }
.cancel-record { overflow-wrap: anywhere; }
.row-actions { display: flex; flex-wrap: wrap; gap: 6px; }
.row-actions .el-button { margin: 0; }
.unassigned {
  color: var(--ink-text-secondary);
}
.assign-info {
  margin: 0 0 12px;
  font-size: 14px;
}
.assign-hint {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.category-tabs :deep(.el-tabs__header) { margin-bottom: 12px; }
.cat-count {
  margin-left: 4px;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.sort-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.order-no {
  font-weight: 600;
  font-family: monospace;
  color: var(--el-color-primary);
}
.search-meta {
  margin: 8px 0;
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.search-results {
  max-height: 60vh;
  min-height: 40px;
  overflow-y: auto;
}
.search-item {
  padding: 10px 12px;
  margin-bottom: 8px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.search-item:hover {
  --ink-text-secondary: var(--el-color-info); /* 底色變深，小灰字跟著加深才看得清楚 */
  background: var(--el-color-primary-light-9);
}
.search-item__head { display: flex; align-items: center; gap: 10px; font-size: 13px; }
.search-item__line { margin-top: 6px; font-size: 15px; font-weight: 500; }
.search-item__sub { margin-top: 2px; font-size: 12px; color: var(--ink-text-secondary); }
.hit { background: var(--search-hit-bg, #ffe58f); color: inherit; border-radius: 2px; padding: 0 1px; }
.pager {
  margin-bottom: 12px;
  justify-content: flex-end;
  flex-wrap: wrap;
  row-gap: 8px;
}
.mobile-only { display: none; }
.rcard {
  padding: 10px 12px;
  margin-bottom: 8px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.rcard-head { display: flex; align-items: center; gap: 8px; }
.rcard-time { flex: 1; font-size: 13px; color: var(--ink-text-secondary); }
.rcard-main { margin-top: 6px; font-size: 15px; font-weight: 500; }
.rcard-sub { margin-top: 2px; font-size: 12px; color: var(--ink-text-secondary); }
.rcard-actions { margin-top: 8px; display: flex; gap: 8px; flex-wrap: wrap; }
.rcard-actions:empty { display: none; }
@media (max-width: 768px) {
  .desktop-only { display: none; }
  .mobile-only { display: block; }
  .page-container { margin: 12px auto; }
  .filter-label { margin-left: 0; }
}
.header-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
