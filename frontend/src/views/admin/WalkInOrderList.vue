<template>
  <div>
  <AdminNav />
  <div class="page-container">
    <h2>現場訂單</h2>

    <div class="filter-panel">
      <el-radio-group v-model="quickRange" @change="onQuickChange">
        <el-radio-button value="today">今天</el-radio-button>
        <el-radio-button value="week">近 7 天</el-radio-button>
        <el-radio-button value="month">本月</el-radio-button>
      </el-radio-group>
      <span class="filter-label">自訂日期</span>
      <DateRangeSelects v-model="dateRange" inline :years-forward="0" @change="onCustomChange" />
      <el-input v-model="keyword" placeholder="搜尋：車牌、電話、服務、員工" clearable class="search-input" />
    </div>

    <div class="summary">
      <div class="summary__item"><span>訂單數</span><strong>{{ rows.length }}</strong></div>
      <div class="summary__item"><span>已收款</span><strong>{{ paidCount }}</strong></div>
      <div class="summary__item"><span>實收現金</span><strong>NT$ {{ formatAmount(paidTotal) }}</strong></div>
    </div>

    <!-- 分頁放在列表上方，不用捲到最底下才能換頁 -->
    <div class="desktop-only">
      <el-pagination
          v-if="rows.length > 0"
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="PAGE_SIZES"
          :total="rows.length"
          layout="total, sizes, prev, pager, next, jumper"
          background
          class="pager"
      />
    </div>
    <el-table :data="paged" v-loading="loading" class="desktop-only res-table"
              :default-sort="{ prop: 'orderDate', order: 'descending' }" @sort-change="onSortChange">
      <el-table-column label="編號" width="84">
        <template #default="{ row }"><span class="order-no">W{{ row.id }}</span></template>
      </el-table-column>
      <el-table-column v-if="showBranch" prop="branchName" label="分店" width="80" />
      <el-table-column label="日期／時間" min-width="130" sortable="custom" column-key="date" prop="orderDate">
        <template #default="{ row }">
          <div class="cell-main">{{ row.orderDate }}</div>
          <div class="cell-sub">{{ row.orderTime?.slice(0, 5) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="車牌／電話" min-width="120" sortable="custom" column-key="plate" prop="plateNumber">
        <template #default="{ row }">
          <div class="cell-main plate">{{ row.plateNumber }}</div>
          <div class="cell-sub">{{ row.phone || '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="serviceName" label="服務項目" min-width="120" />
      <el-table-column label="員工／操作人" min-width="110">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName || '—' }}</div>
          <div class="cell-sub">{{ row.operatorName || '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="金額" width="100" align="right" sortable="custom" column-key="paid">
        <template #default="{ row }">
          <strong v-if="row.paidAmount != null">{{ formatAmount(row.paidAmount) }}</strong>
          <span v-else class="muted">應收 {{ formatAmount(row.payableAmount) }}</span>
          <div v-if="row.discountAmount > 0" class="cell-sub">折扣 -{{ formatAmount(row.discountAmount) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="狀態／付款" min-width="120">
        <template #default="{ row }">
          <div class="tag-stack">
            <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
            <el-tag size="small" :type="row.paidAt ? 'success' : 'info'">{{ row.paidAt ? '已收現金' : '未付款' }}</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="openPhotos(row)">照片</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 手機版：精簡卡片 -->
    <div class="mobile-only" v-loading="loading">
      <el-pagination
          v-if="rows.length > 0"
          v-model:current-page="page"
          :page-size="pageSize"
          :total="rows.length"
          :pager-count="5"
          layout="prev, pager, next"
          size="small"
          background
          class="pager"
      />
      <div v-for="row in paged" :key="row.id" class="rcard">
        <div class="rcard-head">
          <span class="order-no">W{{ row.id }}</span>
          <el-tag v-if="showBranch && row.branchName" size="small" type="info">{{ row.branchName }}</el-tag>
          <span class="rcard-time">{{ row.orderDate.slice(5) }} {{ row.orderTime?.slice(0, 5) }}</span>
          <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
        </div>
        <div class="rcard-main">{{ row.plateNumber }}・{{ row.serviceName }}</div>
        <div class="rcard-sub">
          <template v-if="row.paidAmount != null">實收 NT$ {{ formatAmount(row.paidAmount) }}（現金）</template>
          <template v-else>未付款・應收 NT$ {{ formatAmount(row.payableAmount) }}</template>
          <template v-if="row.discountAmount > 0">・折扣 {{ formatAmount(row.discountAmount) }}</template>
        </div>
        <div class="rcard-sub">
          員工：{{ row.employeeName || '—' }}・操作人：{{ row.operatorName || '—' }}
          <template v-if="row.phone">・{{ row.phone }}</template>
        </div>
        <div class="rcard-actions">
          <el-button size="small" @click="openPhotos(row)">洗車前照片</el-button>
        </div>
      </div>
    </div>

    <el-empty v-if="!loading && rows.length === 0" description="這段期間沒有現場訂單" />

    <OrderPhotosDialog
        v-model="photosVisible" type="walk-in-orders"
        :order-id="photosTarget?.id" :title="photosTitle" :has-member="photosTarget?.memberId != null"
    />
  </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import AdminNav from '@/components/AdminNav.vue'
import { formatAmount } from '@/utils/adminMoney'
import { useAdminAuthStore } from '@/store/auth'
import { getAdminBranchId } from '@/utils/branchContext'
import DateRangeSelects from '@/components/DateRangeSelects.vue'
// 總部看「全部分店」時列表要標示每筆是哪一間分店
const showBranch = useAdminAuthStore().isHeadquarters && getAdminBranchId() == null
import OrderPhotosDialog from '@/components/OrderPhotosDialog.vue'
import { listWalkInOrders } from '@/api/admin'

const loading = ref(false)

// 洗車前照片（車內／車外）
const photosVisible = ref(false)
const photosTarget = ref(null)
const photosTitle = computed(() =>
  photosTarget.value ? `W${photosTarget.value.id} ${photosTarget.value.plateNumber}` : '')
function openPhotos(row) {
  photosTarget.value = row
  photosVisible.value = true
}
const all = ref([])
const keyword = ref('')
const quickRange = ref('today')
const dateRange = ref([])

const pad = (n) => String(n).padStart(2, '0')
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

function quickDates(key) {
  const today = new Date()
  if (key === 'week') {
    const start = new Date(today)
    start.setDate(today.getDate() - 6)
    return [fmt(start), fmt(today)]
  }
  if (key === 'month') {
    return [fmt(new Date(today.getFullYear(), today.getMonth(), 1)), fmt(today)]
  }
  return [fmt(today), fmt(today)]
}

const statusMap = {
  CHECKED_IN: ['已報到', 'warning'],
  IN_PROGRESS: ['施工中', 'primary'],
  COMPLETED: ['已完成', 'success']
}
const statusText = (s) => statusMap[s]?.[0] || s
const statusTagType = (s) => statusMap[s]?.[1] || 'info'

// 每個關鍵字（空白隔開）都要出現在這筆訂單的任一欄位
const rows = computed(() => {
  const words = keyword.value.trim().toLowerCase().split(/\s+/).filter(Boolean)
  if (!words.length) return all.value
  return all.value.filter((r) => {
    const text = [r.plateNumber, r.phone, r.serviceName, r.employeeName, r.operatorName, statusText(r.status)]
      .filter(Boolean).join(' ').toLowerCase()
    return words.every((w) => text.includes(w))
  })
})
// 排序改由這裡排全部資料再分頁，點表頭才會跨頁排序；預設日期時間新的在前（手機版也用這個順序）
const cmp = (a, b) => String(a ?? '').localeCompare(String(b ?? ''), 'zh-Hant')
const sorters = {
  date: (a, b) => cmp(`${a.orderDate} ${a.orderTime}`, `${b.orderDate} ${b.orderTime}`),
  plate: (a, b) => cmp(a.plateNumber, b.plateNumber),
  paid: (a, b) => (a.paidAmount ?? 0) - (b.paidAmount ?? 0)
}
const sort = ref({ key: 'date', order: 'descending' })
function onSortChange({ column, order }) {
  sort.value = { key: order ? column?.columnKey : null, order }
}
const sorted = computed(() => {
  const fn = sorters[sort.value.key]
  if (!fn) return rows.value
  const dir = sort.value.order === 'descending' ? -1 : 1
  return [...rows.value].sort((a, b) => fn(a, b) * dir)
})

// ------- 分頁 -------
// 換日期、搜尋、排序或每頁筆數時回到第 1 頁
const PAGE_SIZES = [10, 20, 50, 100]
const page = ref(1)
const pageSize = ref(20)
const paged = computed(() => sorted.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))
watch([dateRange, keyword, sort, pageSize], () => { page.value = 1 })
watch(() => rows.value.length, (n) => {
  const last = Math.max(1, Math.ceil(n / pageSize.value))
  if (page.value > last) page.value = last
})

const paidRows = computed(() => rows.value.filter((r) => r.paidAt))
const paidCount = computed(() => paidRows.value.length)
const paidTotal = computed(() => paidRows.value.reduce((sum, r) => sum + Number(r.paidAmount || 0), 0))

async function fetchData() {
  const [start, end] = dateRange.value
  loading.value = true
  try {
    all.value = await listWalkInOrders(start, end)
  } catch {
    all.value = []
    ElMessage.error('載入現場訂單失敗')
  } finally {
    loading.value = false
  }
}

function onQuickChange(key) {
  dateRange.value = quickDates(key)
  fetchData()
}

function onCustomChange() {
  quickRange.value = ''
  fetchData()
}

onMounted(() => {
  dateRange.value = quickDates('today')
  fetchData()
})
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
  margin: 8px 0 16px;
}
.filter-label {
  font-size: 13px;
  color: var(--ink-text-secondary);
  margin-left: 8px;
}
.search-input { max-width: 260px; }
.res-table :deep(th .cell) { white-space: nowrap; }
.res-table :deep(td) { padding: 10px 0; }
.cell-main { line-height: 1.4; }
.cell-sub { font-size: 12px; line-height: 1.4; color: var(--ink-text-secondary); }
.plate { font-weight: 500; white-space: nowrap; }
.tag-stack { display: flex; flex-direction: column; align-items: flex-start; gap: 4px; }
.summary {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}
.summary__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 120px;
  padding: 10px 16px;
  background: var(--surface, #fff);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}
.summary__item span {
  font-size: 12px;
  color: var(--ink-text-secondary);
}
.summary__item strong {
  font-size: 20px;
}
.order-no {
  font-weight: 600;
  color: var(--rinse-deep);
}
.muted {
  color: var(--ink-text-secondary);
}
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
.rcard-actions { margin-top: 8px; display: flex; gap: 8px; }
@media (max-width: 768px) {
  .desktop-only { display: none; }
  .mobile-only { display: block; }
  .page-container { margin: 12px auto; }
  .filter-label { margin-left: 0; }
}
</style>
